package com.oz_coden.mtno.forge;

import com.oz_coden.mtno.Medium;
import com.oz_coden.mtno.Metal;

import com.oz_coden.mtno.BatchMath;
import net.minecraft.nbt.CompoundTag;
import net.minecraftforge.fluids.FluidStack;
import net.minecraft.world.level.material.Fluid;

/** Bridge from portable resource costs to Forge inventories. Inputs are debited
 * once when a batch starts. A failed simulation never modifies a cell. */
final class Treatment {
    private Treatment(){}
    static Fluid fluid(String key){
        if(key.equals("water"))return net.minecraft.world.level.material.Fluids.WATER;
        if(key.startsWith("molten_"))return MTNO.MOLTEN.get(Metal.valueOf(key.substring(7).toUpperCase(java.util.Locale.ROOT))).get();
        return MTNO.CHEMICALS.get(key).get();
    }
    static CompoundTag key(String name){return Bank.key(new FluidStack(fluid(name),1));}
    static Bank store(Machine m,Medium medium){
        var grid=Utility.connection(m.getLevel(),m.getBlockPos(),medium);
        return grid==null?null:new Bank(grid,medium);
    }
    static void refund(Machine owner,Processes.Rule rule,int count){
        if(rule==null||rule.process()==null||count<=0)return;
        var cost=rule.process();
        if(cost.millibuckets()>0)
            Rack.recovery(owner,"t1_fluid_cell",key(cost.fluid()),(long)count*cost.millibuckets());
    }
    static int admit(Machine m,Processes.Rule rule,Grade grade,int n,boolean commit){
        return admit(m,rule,grade,n,commit,false);
    }
    // Never debit a partial batch when the caller has already reserved an exact item count.
    static boolean reserveExact(Machine m,Processes.Rule rule,Grade grade,int count){
        return count>0&&admit(m,rule,grade,count,true,true)==count;
    }
    private static int admit(Machine m,Processes.Rule rule,Grade grade,int n,boolean commit,boolean exact){
        if(n<=0||rule==null)return 0;
        int requested=n;
        var cost=rule.process();
        if(cost==null)return n;
        if(grade.tier()<cost.tier()){m.status=14;return 0;}
        var liquid=cost.millibuckets()==0?null:store(m,Medium.FLUID);
        var heat=cost.heat()==0?null:store(m,Medium.HEAT);
        var id=cost.fluid().isEmpty()?null:key(cost.fluid());
        long available=liquid==null?0:liquid.count(id);
        int per=BatchMath.thermalCost(cost.heat(),grade.tier());
        n=cost.limit(n,grade.tier(),available,heat==null?0:heat.count(Bank.ENERGY),per);
        if(n==0||exact&&n!=requested){m.status=available<(long)requested*cost.millibuckets()?16:13;return 0;}
        if(commit){
            long mb=(long)n*cost.millibuckets(),hu=(long)n*per;
            if(liquid!=null&&liquid.take(id,mb)!=mb)return 0;
            if(heat!=null&&heat.take(Bank.ENERGY,hu)!=hu)return 0;
            if(liquid!=null)liquid.commit();
            if(heat!=null)heat.commit();
        }
        return n;
    }
}
