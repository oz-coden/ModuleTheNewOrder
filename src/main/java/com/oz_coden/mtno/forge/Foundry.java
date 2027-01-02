package com.oz_coden.mtno.forge;

import com.oz_coden.mtno.Kind;
import com.oz_coden.mtno.Medium;
import com.oz_coden.mtno.Metal;

import com.oz_coden.mtno.BatchMath;


import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.*;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;

/** Molten volumes stay in integer mB. A machine processes at most one stack
 * per commit. No loop ever scales with the number of compressed copies. */
final class Foundry implements IFluidHandler {
    static final int CAP=16000, MB=144, LIQUID=4;
    static final Metal[] METALS=Metal.values();
    private static final int[] PER={1,1,2,4};
    private static final String[] FORMS={"ingot","plate","rod","wire"};
    private final Machine m;
    private int form,pick,volume;
    private Metal stored;
    private double work,heatFraction;
    private int current=-1,parallel=1;
    private double request;
    private boolean off;
    Foundry(Machine machine){m=machine;}
    static Item ingot(Metal metal){
        return switch(metal){
            case IRON->Items.IRON_INGOT;case GOLD->Items.GOLD_INGOT;case COPPER->Items.COPPER_INGOT;
            default->MTNO.item(metal.id+"_ingot");
        };
    }
    static Metal metal(Item bar){
        for(var material:METALS)if(ingot(material)==bar)return material;
        throw new IllegalArgumentException("Not a casting material: "+bar);
    }
    static int yieldFor(int form){return PER[form];}
    static Item product(Metal metal,int form){return form==0?ingot(metal):MTNO.item(metal.id+"_"+FORMS[form]);}
    private static Metal material(ItemStack output){
        for(var metal:METALS)for(int i=0;i<4;i++)if(output.is(product(metal,i)))return metal;
        throw new IllegalArgumentException("Unknown metal shape");
    }
    static long volume(ItemStack output){
        var metal=material(output);
        for(int i=0;i<4;i++)if(output.is(product(metal,i)))return (long)output.getCount()*MB/PER[i];
        throw new IllegalArgumentException();
    }
    static CompoundTag liquidKey(ItemStack output){return Bank.key(liquid(material(output),1));}
    static FluidStack liquid(Metal metal,int mb){return new FluidStack(MTNO.MOLTEN.get(metal).get(),mb);}
    private static Metal identify(FluidStack stack){
        if(!stack.isEmpty()&&!stack.hasTag())for(var k:METALS)if(stack.getFluid()==MTNO.MOLTEN.get(k).get())return k;
        return null;
    }
    private boolean live(){return !m.isRemoved()&&m.getLevel()!=null&&!m.getLevel().isClientSide;}
    public int getTanks(){return 1;}
    public int getTankCapacity(int index){return index==0?CAP:0;}
    public FluidStack getFluidInTank(int i){return i==0&&volume>0?liquid(stored,volume):FluidStack.EMPTY;}
    public boolean isFluidValid(int i,FluidStack stack){
        var k=identify(stack);
        return i==0&&k!=null&&k.tier<=m.grade.tier()&&(volume==0||k==stored);
    }
    public int fill(FluidStack stack,FluidAction action){
        if(!live()||m.mode!=2||!isFluidValid(0,stack))return 0;
        int n=Math.min(CAP-volume,stack.getAmount());
        if(n>0&&action.execute()){stored=identify(stack);volume+=n;m.setChanged();}
        return n;
    }
    public FluidStack drain(FluidStack stack,FluidAction action){
        return volume>0&&identify(stack)==stored?drain(stack.getAmount(),action):FluidStack.EMPTY;
    }
    public FluidStack drain(int n,FluidAction action){
        if(!live()||volume==0||n<=0)return FluidStack.EMPTY;
        int amount=Math.min(n,volume);
        var result=liquid(stored,amount);
        if(action.execute()){volume-=amount;if(volume==0)stored=null;m.setChanged();}
        return result;
    }
    private Bank bank(Medium medium){
        var grid=Utility.connection(m.getLevel(),m.getBlockPos(),medium);
        return grid==null?null:new Bank(grid,medium);
    }
    // Export only in liquid-output mode. Casting pulls only after the player
    // selects a metal, and never drains a different material into a partial tank.
    void transfer(){
        if(m.kind()!=Kind.MELTER)return;
        if(m.mode!=2&&form==LIQUID&&volume>0){
            var b=bank(Medium.FLUID);if(b==null)return;
            int n=b.put(Bank.key(getFluidInTank(0)),volume);
            if(n>0){b.commit();volume-=n;if(volume==0)stored=null;m.setChanged();}
        }else if(m.mode==2&&pick!=0&&volume<MB){
            var k=METALS[pick-1];
            if(k.tier>m.grade.tier()||volume>0&&stored!=k||!room(k,1))return;
            var b=bank(Medium.FLUID);if(b==null)return;
            var key=Bank.key(liquid(k,1));
            int need=MB-volume;
            if(b.take(key,need)==need){b.commit();volume+=need;stored=k;m.setChanged();}
        }
    }
    boolean matchesOutput(CompoundTag key){
        if(TicketPlan.fluid(key))return form==LIQUID;
        if(form==LIQUID)return false;
        var output=ItemStack.of(key);
        var metal=material(output);
        return output.is(product(metal,form))&&(m.mode!=2||pick==0||METALS[pick-1]==metal);
    }
    int info(){return form+8*pick+256*(volume>0?stored.ordinal()+1:0);}
    int amount(){return volume;}
    int progress(){return (int)(work*1000/80);}
    int enabled(){return off?1:0;}
    boolean configure(int id){
        if(m.kind()==Kind.HEATER){
            if(id!=0)return false;
            off=!off;
        }else if(id==0){
            m.mode=(m.mode+1)%3;
            if(m.mode==2&&form==LIQUID)form=0;
            work=0;current=-1;
        }else if(id==30){
            form=(form+1)%(m.mode==2?4:5);
            work=0;current=-1;
        }else if(id==31&&m.mode==2){
            pick=(pick+1)%(METALS.length+1);
        }else return false;
        m.setChanged();return true;
    }
    private boolean room(Metal k,int count){
        if(form==LIQUID)return (volume==0||stored==k)&&volume+MB*count<=CAP;
        var out=m.getItem(Machine.OUT);
        return (out.isEmpty()||out.is(product(k,form))&&!out.hasTag())&&out.getCount()+count*PER[form]<=64;
    }
    private record Plan(Processes.Rule recipe,Metal metal,int bars,int copies,int key){}
    private Plan plan(){
        boolean cast=m.mode==2;
        if(!cast&&m.getItem(0).isEmpty()&&m.getItem(1).isEmpty()&&m.getItem(2).isEmpty()){m.status=0;return null;}
        var rule=cast?null:Processes.find(m);
        if(cast?volume<MB:rule==null){m.status=0;return null;}
        var k=cast?stored:metal(rule.product().getItem());
        if(k.tier>m.grade.tier()){m.status=14;return null;}
        int bars=cast?1:rule.product().getCount();
        if(!room(k,bars)){m.status=2;return null;}
        int n=Math.min(m.grade.copies(),form==LIQUID?(CAP-volume)/(bars*MB):
                (64-m.getItem(Machine.OUT).getCount())/(bars*PER[form]));
        if(cast)n=Math.min(n,volume/MB);
        else for(var entry:rule.cost().entrySet()){
            int have=0;
            for(int i=0;i<3;i++){
                var s=m.getItem(i);
                if(MaterialTags.matches(s,entry.getKey()))have+=s.getCount();
            }
            n=Math.min(n,have/entry.getValue());
        }
        int key=cast?1000+k.ordinal():Processes.rules(Kind.MELTER).indexOf(rule);
        if(n<=0)return null;
        return new Plan(rule,k,bars,n,key);
    }
    private void finish(Plan p){
        if(p.recipe==null){
            volume-=MB*parallel;if(volume==0)stored=null;
        }else for(var e:p.recipe.cost().entrySet()){
            int remaining=e.getValue()*parallel;
            for(int i=0;i<3&&remaining>0;i++){
                var stack=m.getItem(i);
                if(MaterialTags.matches(stack,e.getKey())){
                    int taken=Math.min(remaining,stack.getCount());
                    stack.shrink(taken);remaining-=taken;
                }
            }
        }
        int bars=p.bars*parallel;
        if(form==LIQUID){stored=p.metal;volume+=bars*MB;}
        else{
            int n=bars*PER[form];var out=m.getItem(Machine.OUT);
            if(out.isEmpty())m.setItem(Machine.OUT,new ItemStack(product(p.metal,form),n));
            else out.grow(n);
        }
        work=0;current=-1;parallel=1;
    }
    private double heatBudget(){
        if(m.mode==2)return Double.POSITIVE_INFINITY;
        var b=bank(Medium.HEAT);
        return ((b==null?0:b.count(Bank.ENERGY))+heatFraction)/4;
    }
    double prepare(){
        request=0;
        if(m.kind()==Kind.HEATER){
            if(off){m.status=8;return 0;}
            request=m.fluidJob.prepare(Kind.HEATER,0,m.grade,m::industrialDrive);
            if(request<=0)m.status=m.fluidJob.state();
            return request;
        }
        Plan p=plan();if(p==null)return 0;
        if(p.key!=current||p.copies<parallel){work=0;current=p.key;parallel=p.copies;m.setChanged();}
        var drive=m.industrialDrive(parallel,1);
        request=Math.min(heatBudget(),BatchMath.request(work,80,drive));
        if(request<=0)m.status=13;
        return request;
    }
    double step(double fraction){
        double budget=request*fraction;
        if(budget<=0)return 0;
        if(m.kind()==Kind.HEATER)return m.fluidJob.step(fraction,m::industrialDrive);
        Plan p=plan();
        if(p==null||p.key!=current||p.copies<parallel)return 0;
        Bank heat=m.mode==2?null:bank(Medium.HEAT);
        if(m.mode!=2)budget=Math.min(budget,((heat==null?0:heat.count(Bank.ENERGY))+heatFraction)/4);
        var full=m.industrialDrive(parallel,1);
        if(budget<=0)return 0;
        var drive=m.industrialDrive(parallel,Math.min(1,budget/full.demand()));
        var step=BatchMath.advance(work,80,budget,drive);
        double cost=step.debit();
        if(m.mode!=2){
            long units=(long)Math.ceil(cost*4-heatFraction-1e-9);
            if(units>0){
                if(heat==null||heat.take(Bank.ENERGY,units)!=units)return 0;
                heat.commit();
            }
            heatFraction=Math.max(0,heatFraction+Math.max(0,units)-cost*4);
        }
        work=step.progress();
        if(work>=80-1e-9)finish(p);
        m.setChanged();return cost;
    }
    void save(CompoundTag t){
        t.putInt("Form",form);t.putInt("Pick",pick);t.putBoolean("Off",off);
        t.putDouble("HUCarry",heatFraction);
        if(volume>0){t.putString("Melt",stored.name());t.putInt("Volume",volume);}
        if(work>0){t.putInt("Run",current);t.putInt("Copies",parallel);t.putDouble("Work",work);}
    }
    void load(CompoundTag t){
        off=t.getBoolean("Off");heatFraction=t.getDouble("HUCarry");
        form=Math.floorMod(t.getInt("Form"),m.mode==2?4:5);pick=Math.floorMod(t.getInt("Pick"),METALS.length+1);
        volume=Math.min(CAP,Math.max(0,t.getInt("Volume")));stored=volume>0?Metal.valueOf(t.getString("Melt")):null;
        current=t.contains("Run")?t.getInt("Run"):-1;parallel=Math.max(1,t.getInt("Copies"));work=t.getDouble("Work");
    }
}
