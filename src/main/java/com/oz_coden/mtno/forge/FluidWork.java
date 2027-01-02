package com.oz_coden.mtno.forge;

import com.oz_coden.mtno.Kind;
import com.oz_coden.mtno.Medium;

import com.oz_coden.mtno.BatchMath;

import com.oz_coden.mtno.Industry;
import com.oz_coden.mtno.Tuning;
import net.minecraft.nbt.CompoundTag;
import java.util.function.BiFunction;

/** A fluid-only worker shared by blocks and module lanes. The batch is an
 * energy credit until all inputs and outputs can commit in the same tick. */
final class FluidWork {
    private final Machine owner;
    private int copies,cap;
    private double progress;
    private double demand;
    private int state;
    private long retry;
    private Industry.Flow flow;
    private boolean heater;
    FluidWork(Machine owner){this.owner=owner;}
    int progress(){return (int)(progress*1000/80);}
    int state(){return state;}
    int cap(){return cap;}
    void nextCap(){retry=0;cap=(cap+1)%Industry.CAPS.size();owner.setChanged();}
    void reset(){retry=0;progress=0;copies=0;demand=0;state=0;owner.setChanged();}
    void save(CompoundTag n){
        n.putDouble("FluidWork",progress);n.putInt("FluidBatch",copies);n.putInt("CapIndex",cap);
    }
    void load(CompoundTag n){
        retry=0;progress=n.getDouble("FluidWork");copies=n.getInt("FluidBatch");cap=Math.floorMod(n.getInt("CapIndex"),Industry.CAPS.size());
    }
    private int capacity(int max,Bank b,Bank hu){
        if(b==null||flow.heat()>0&&hu==null){state=19;return 0;}
        if(flow.heat()>0&&hu.count(Bank.ENERGY)<flow.heat()){state=13;return 0;}
        if(b.count(Treatment.key(flow.input()))<flow.amount()){state=16;return 0;}
        int n=flow.limit(max,Industry.CAPS.get(cap),b.free(),hu==null?0:hu.count(Bank.ENERGY),
                b.waterSource&&flow.input().equals("water"),name->b.count(Treatment.key(name)));
        if(n==0)state=flow.outputs().entrySet().stream().anyMatch(e->
                b.count(Treatment.key(e.getKey()))>Industry.CAPS.get(cap)-e.getValue())?17:2;
        return n;
    }
    double prepare(Kind kind,int mode,Grade grade,BiFunction<Integer,Double,Tuning.Drive> tune){
        demand=0;
        long now=owner.getLevel().getGameTime();
        if(now<retry)return 0;
        state=1;
        heater=kind==Kind.HEATER;
        if(heater){
            Bank b=Treatment.store(owner,Medium.HEAT);
            if(b==null||b.free()==0){retry=now+5;state=b==null?19:15;return 0;}
            return demand=Math.min((b.free()-progress)*1.25,2.5*Tuning.quarters(grade.tier())*grade.copies());
        }
        flow=kind==Kind.ELECTROLYZER?Industry.SPLIT:mode==1?Industry.STEAM:Industry.DISTILL;
        var b=Treatment.store(owner,Medium.FLUID);
        var hu=flow.heat()==0?null:Treatment.store(owner,Medium.HEAT);
        int n=capacity(grade.copies(),b,hu);
        if(n==0){retry=now+5;return 0;}
        if(copies==0)copies=n;
        if(n<copies){copies=n;owner.setChanged();}
        if(progress>=80-1e-9){complete(b,hu);return 0;}
        var d=tune.apply(copies,1.0);
        return demand=BatchMath.request(progress,80,d);
    }
    private void complete(Bank b,Bank hu){
        if(copies<=0||capacity(copies,b,hu)<copies)return;
        long input=(long)flow.amount()*copies,heat=(long)flow.heat()*copies;
        if(b.take(Treatment.key(flow.input()),input)!=input)return;
        for(var e:flow.outputs().entrySet()){
            long out=(long)e.getValue()*copies;
            if(b.put(Treatment.key(e.getKey()),out)!=out){state=2;return;}
        }
        if(heat>0&&hu.take(Bank.ENERGY,heat)!=heat)return;
        b.commit();if(heat>0)hu.commit();reset();
    }
    double step(double fraction,BiFunction<Integer,Double,Tuning.Drive> tune){
        if(demand<=0||fraction<=0)return 0;
        double budget=demand*fraction;
        if(heater){
            var b=Treatment.store(owner,Medium.HEAT);
            if(b==null||b.free()==0)return 0;
            var result=BatchMath.convert(progress,budget,b.free());
            if(b.put(Bank.ENERGY,result.produced())!=result.produced())return 0;
            b.commit();progress=result.carry();owner.setChanged();return result.debit();
        }
        if(copies==0)return 0;
        var d=tune.apply(copies,Math.min(1,budget/tune.apply(copies,1.0).demand()));
        var step=BatchMath.advance(progress,80,budget,d);
        progress=step.progress();owner.setChanged();
        if(progress>=80-1e-9)complete(Treatment.store(owner,Medium.FLUID),
                flow.heat()==0?null:Treatment.store(owner,Medium.HEAT));
        return step.debit();
    }
}
