package com.oz_coden.mtno.forge;

import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;

/** One mB represents 0.01 XP. Each committed drain debits the same XP balance
 * used for manual pickup. Fractions smaller than one mB stay in the smelter. */
final class XpOutlet implements IFluidHandler {
    final Machine machine;
    XpOutlet(Machine machine){this.machine=machine;}
    @Override public int getTanks(){return 1;}
    @Override public FluidStack getFluidInTank(int i){
        int n=machine.xpAvailable();
        return i!=0||n<=0?FluidStack.EMPTY:new FluidStack(MTNO.XP.get(),n);
    }
    @Override public int getTankCapacity(int i){return Integer.MAX_VALUE;}
    @Override public boolean isFluidValid(int i,FluidStack f){return false;}
    @Override public int fill(FluidStack resource,FluidAction action){return 0;}
    @Override public FluidStack drain(FluidStack resource,FluidAction action){
        return resource.isEmpty()||resource.hasTag()||resource.getFluid()!=MTNO.XP.get()?
                FluidStack.EMPTY:drain(resource.getAmount(),action);
    }
    @Override public FluidStack drain(int limit,FluidAction action){
        int n=Math.min(limit,machine.xpAvailable());
        if(n<=0||machine.isRemoved()||machine.getLevel()==null||machine.getLevel().isClientSide)return FluidStack.EMPTY;
        if(action.execute())machine.debitXp(n);
        return new FluidStack(MTNO.XP.get(),n);
    }
}
