package com.oz_coden.mtno.forge;

import com.oz_coden.mtno.Medium;

import net.minecraft.nbt.CompoundTag;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;

/** A fluid pipe exposes either a controller's shared tanks or the connected
 * smelters' drain-only balances. A pipe has no inventory of its own. */
final class Fluids implements IFluidHandler {
    private final Node node;
    Fluids(Node node){this.node=node;}
    private Grid grid(){
        return node.getLevel()==null||node.isRemoved()?new Grid():
                Grid.via(node.getLevel(),node.getBlockPos(),Medium.FLUID);
    }
    private boolean server(){
        return !node.isRemoved()&&node.getLevel()!=null&&!node.getLevel().isClientSide;
    }
    @Override public int getTanks(){
        Grid g=grid();
        if(!g.outlets.isEmpty())return g.waterSource?2:1;
        Bank bank=new Bank(g,Medium.FLUID);
        return bank.totals().size()+(bank.waterSource?2:1);
    }
    @Override public FluidStack getFluidInTank(int index){
        if(index<0)return FluidStack.EMPTY;
        Grid g=grid();
        Bank bank=new Bank(g,Medium.FLUID);
        if(bank.waterSource&&index--==0)return new FluidStack(net.minecraft.world.level.material.Fluids.WATER,Integer.MAX_VALUE);
        if(!g.outlets.isEmpty())return index==0?drawXp(g,Integer.MAX_VALUE,FluidAction.SIMULATE):FluidStack.EMPTY;
        for(var e:bank.totals().entrySet()){
            if(index--==0){
                var fluid=FluidStack.loadFluidStackFromNBT(e.getKey());
                if(!fluid.isEmpty())fluid.setAmount((int)Math.min(Integer.MAX_VALUE,Bank.bounded(e.getValue())));
                return fluid;
            }
        }
        return FluidStack.EMPTY;
    }
    @Override public int getTankCapacity(int index){
        Grid g=grid();
        Bank bank=new Bank(g,Medium.FLUID);
        if(index<0)return 0;
        if(bank.waterSource&&index--==0)return Integer.MAX_VALUE;
        if(!g.outlets.isEmpty())return index==0?Integer.MAX_VALUE:0;
        if(index>0&&index>bank.totals().size())return 0;
        return (int)Math.min(Integer.MAX_VALUE,Bank.bounded(bank.capacity()));
    }
    @Override public boolean isFluidValid(int index,FluidStack stack){
        if(index<0||stack.isEmpty())return false;
        Grid g=grid();
        if(!g.valid())return false;
        Bank bank=new Bank(g,Medium.FLUID);
        if(index==0&&bank.waterSource)return bank.waterSink&&Bank.water().equals(Bank.key(stack));
        return bank.capacity().signum()>0&&index<=bank.totals().size()+(bank.waterSource?1:0);
    }
    @Override public int fill(FluidStack resource,FluidAction action){
        if(resource.isEmpty()||!server())return 0;
        Bank b=new Bank(grid(),Medium.FLUID);
        int n=b.put(Bank.key(resource),resource.getAmount());
        if(action.execute()&&n>0)b.commit();
        return n;
    }
    @Override public FluidStack drain(FluidStack resource,FluidAction action){
        if(resource.isEmpty())return FluidStack.EMPTY;
        return drain(Bank.key(resource),resource.getAmount(),action);
    }
    @Override public FluidStack drain(int limit,FluidAction action){return drain(null,limit,action);}
    private FluidStack drain(CompoundTag key,int limit,FluidAction action){
        if(limit<=0||!server())return FluidStack.EMPTY;
        Grid g=grid();
        Bank b=new Bank(g,Medium.FLUID);
        if(b.waterSource&&(key==null||key.equals(Bank.water())))
            return new FluidStack(net.minecraft.world.level.material.Fluids.WATER,limit);
        if(!g.outlets.isEmpty()){
            if(key!=null&&!key.equals(Bank.xp()))return FluidStack.EMPTY;
            return drawXp(g,limit,action);
        }
        if(key==null)key=b.totals().keySet().stream().findFirst().orElse(null);
        if(key==null)return FluidStack.EMPTY;
        var stack=FluidStack.loadFluidStackFromNBT(key);
        if(stack.isEmpty())return FluidStack.EMPTY;
        int n=b.take(key,limit);
        if(n<=0)return FluidStack.EMPTY;
        stack.setAmount(n);
        if(action.execute())b.commit();
        return stack;
    }
    private FluidStack drawXp(Grid g,int limit,FluidAction action){
        int drawn=0;
        for(Machine m:g.outlets){
            int n=Math.min(m.xpAvailable(),limit-drawn);
            if(n>0&&action.execute())m.debitXp(n);
            drawn+=n;
            if(drawn==limit)break;
        }
        return drawn==0?FluidStack.EMPTY:new FluidStack(MTNO.XP.get(),drawn);
    }
}
