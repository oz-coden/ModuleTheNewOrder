package com.oz_coden.mtno.forge;

import com.oz_coden.mtno.Medium;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.*;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.fluids.FluidStack;

/** Plain vanilla buckets only. Fluid debits are staged until all item checks pass. */
final class BucketSupply {
    private final Grid grid;
    private Bank fluids;
    BucketSupply(Grid grid){this.grid=grid;}
    private Bank fluids(){
        if(fluids==null)fluids=new Bank(grid,Medium.FLUID);
        return fluids;
    }
    static boolean filled(Item item){return item==Items.WATER_BUCKET||item==Items.LAVA_BUCKET;}
    static CompoundTag key(Item item){
        if(!filled(item))throw new IllegalArgumentException();
        return Bank.key(new FluidStack(item==Items.WATER_BUCKET?Fluids.WATER:Fluids.LAVA,1));
    }
    long amount(Item item){return fluids().count(key(item));}
    boolean available(Item item,int used){
        return filled(item)&&fluids().count(key(item))>=1000L*(used+1);
    }
    boolean reserveAmount(Item item,long amount){
        return amount>0&&fluids().take(key(item),amount)==amount;
    }
    boolean reserve(Item item,int count,Order order){
        if(count==0)return true;
        var key=key(item);
        long amount=count*1000L;
        if(!reserveAmount(item,amount))return false;
        // Cancellation returns the original empty buckets plus finite fluid.
        if(order!=null&&!(item==Items.WATER_BUCKET&&fluids.waterSource))
            order.inputs.add(Rack.recoveryCell("t1_fluid_cell",key,amount));
        return true;
    }
    void commit(){if(fluids!=null)fluids.commit();}
}
