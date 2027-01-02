package com.oz_coden.mtno;

import java.util.*;
import static com.oz_coden.mtno.Industry.*;

/** Portable material-balance and scaling checks. No Forge bootstrap required. */
public final class IndustryTest {
    private static void require(boolean ok){if(!ok)throw new AssertionError();}
    private static ProcessLookup lookup(String machine,String input){
        var p=refining().stream().filter(x->x.machine().equals(machine)&&x.feed().equals(input)).findFirst().orElseThrow();
        return new ProcessLookup(p.product(),p.yieldSize(),p.millibuckets(),p.fluid());
    }
    private record ProcessLookup(String output,int count,int amount,String fluid){}
    public static void main(String[] args){
        require(refining().size()==54);
        for(String metal:ORES){
            var washed=lookup("washer","raw_"+metal);
            var concentrate=lookup("centrifuge",washed.output);
            var oxidation=lookup("chemical_reactor",concentrate.output);
            var reduced=lookup("chemical_reactor",oxidation.output);
            require(washed.fluid.equals("water")&&washed.amount==250);
            require(oxidation.fluid.equals("oxygen")&&oxidation.amount*10==SPLIT.outputs().get("oxygen"));
            require(reduced.fluid.equals("hydrogen")&&reduced.amount*10==SPLIT.outputs().get("hydrogen"));
            require(reduced.output.equals(metal+"_dust")&&reduced.count==5);
            require(lookup("crusher",washed.output).count==3&&lookup("crusher",concentrate.output).count==4);
            for(var p:refining())require(!p.feed().equals(reduced.output)&&!p.feed().equals(metal+"_ingot"));
        }
        int trials=0;
        for(int c=0,n=1;c<=9;c++,n*=9)for(int r=0;r<20;r++){
            var all=trace(r,n);
            var a=trace(r,n/3);var b=trace(a.carry(),n-n/3);
            require(all.output()==a.output()+b.output()&&all.carry()==b.carry());
            require(all.output()*20+all.carry()==(long)n+r);
            for(var p:refining()){
                long mb=(long)n*p.millibuckets();
                require(p.limit(n,1,mb,0)==n);
                if(mb>0)require(p.limit(n,1,mb-1,0)==n-1);
                trials++;
            }
        }
        for(int tier=1;tier<=7;tier++){
            int tw=Tuning.quarters(tier);
            require(BatchMath.thermalCost(640,tier)*(1<<(tier-1))==160*tw);
        }
        var drive=new Tuning.Drive(4,2,3);
        require(BatchMath.request(79,80,drive)==2);
        require(BatchMath.advance(79,80,100,drive).equals(new BatchMath.Step(80,2,3)));
        require(BatchMath.advance(70,80,3,drive).equals(new BatchMath.Step(71.5,3,3)));
        double carry=0,spent=0;long heat=0;
        for(int i=0;i<500;i++){
            var r=BatchMath.convert(carry,0.375,103-heat);
            carry=r.carry();spent+=r.debit();heat+=r.produced();
            require(heat<=103&&carry>=0&&carry<1&&Math.abs(spent*.8-heat-carry)<1e-8);
        }
        require(heat==103&&Math.abs(spent-128.75)<1e-8);
        Random random=new Random(20);
        for(int i=0;i<100000;i++){
            var f=List.of(DISTILL,STEAM,SPLIT).get(i%3);
            int n=random.nextInt(50)+1;
            long hu=random.nextInt(32001),room=random.nextInt(50001);
            boolean inf=f!=SPLIT&&random.nextBoolean();
            Map<String,Long> inventory=new HashMap<>();
            inventory.put(f.input(),inf?Long.MAX_VALUE:(long)random.nextInt(50001));
            for(String k:f.outputs().keySet())inventory.put(k,(long)random.nextInt(64000));
            int answer=0;
            for(int k=1;k<=n;k++){
                if(k*f.heat()>hu||inventory.get(f.input())<k*f.amount())break;
                long free=room+(inf?0:k*f.amount());
                boolean fits=true;
                for(var e:f.outputs().entrySet()){
                    long add=k*e.getValue();free-=add;
                    if(inventory.get(e.getKey())+add>64000)fits=false;
                }
                if(!fits||free<0)break;
                answer=k;
            }
            require(answer==f.limit(n,64000,room,hu,inf,inventory::get));trials++;
        }
        require(SPLIT.limit(387420489,Long.MAX_VALUE,Long.MAX_VALUE,0,false,k->k.equals("distilled_water")?387420489000L:0L)==387420489);
        System.out.println(trials+" process and fluid scenarios, nine material paths and C9 boundaries passed");
    }
}
