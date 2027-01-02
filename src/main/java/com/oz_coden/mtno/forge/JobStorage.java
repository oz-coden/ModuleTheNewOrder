package com.oz_coden.mtno.forge;

import com.oz_coden.mtno.Medium;
import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;

/** Stage every medium in the same detached cells. Later writes see the
 * remaining space in integrated cells. The live drive changes only at publish. */
final class JobStorage {
    private final Grid grid;
    private final SimpleContainer staged;
    JobStorage(Grid grid){
        this.grid=grid;
        staged=new SimpleContainer(grid.drives.size()*16);
        int i=0;
        for(var drive:grid.drives)for(int slot=0;slot<16;slot++)
            staged.setItem(i++,drive.cells.getItem(slot).copy());
    }
    boolean apply(Map<CompoundTag,Integer> amounts,boolean withdraw,boolean infinite){
        for(var medium:List.of(Medium.ITEM,Medium.FLUID,Medium.HEAT)){
            Bank bank=null;
            for(var e:amounts.entrySet()){
                var key=e.getKey();
                if(TicketPlan.medium(key)!=medium)continue;
                if(infinite&&TicketPlan.water(key))continue;
                if(bank==null)bank=Bank.staged(medium,staged,grid.controller);
                int n=e.getValue();
                var material=TicketPlan.material(key);
                if((withdraw?bank.take(material,n):bank.put(material,n))!=n)return false;
            }
            if(bank!=null)bank.commit();
        }
        return true;
    }
    void publish(){
        int i=0;
        for(var drive:grid.drives)for(int slot=0;slot<16;slot++){
            ItemStack after=staged.getItem(i++);
            if(!ItemStack.matches(drive.cells.getItem(slot),after))drive.cells.setItem(slot,after);
        }
        grid.controller.revision++;
    }
}
