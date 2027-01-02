package com.oz_coden.mtno.forge;

import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

final class DriveMenu extends AbstractContainerMenu {
    private final DataSlot message=DataSlot.standalone();
    private final Player owner;
    int message(){return message.get();}
    private final Container drive;
    DriveMenu(int id,Inventory inv){this(id,inv,new SimpleContainer(16));}
    DriveMenu(int id,Inventory inv,Container drive){
        super(MTNO.DRIVE_MENU.get(),id);
        this.drive=drive;owner=inv.player;addDataSlot(message);
        for(int i=0;i<16;i++)addSlot(new Slot(drive,i,17+i%8*18,24+i/8*18){
            @Override public boolean mayPlace(ItemStack stack){return Utility.disk(stack);}
            @Override public int getMaxStackSize(){return 1;}
        });
        for(int i=0;i<27;i++)addSlot(new Slot(inv,i+9,8+i%9*18,84+i/9*18));
        for(int i=0;i<9;i++)addSlot(new Slot(inv,i,8+i*18,142));
    }
    @Override public boolean stillValid(Player player){return drive.stillValid(player);}
    @Override public boolean clickMenuButton(Player player,int button){
        if(player!=owner||player.isSpectator()||player.level().isClientSide||!stillValid(player)
                ||button<0||button>16)return false;
        var cursor=getCarried();
        if(button==0){
            if(!(cursor.getItem() instanceof CellItem)||cursor.getTagElement("MTNO")==null)message.set(1);
            else message.set(Bank.transfer(cursor,drive)?2:3);
        }else{
            var old=drive.getItem(button-1);
            if(cursor.getItem() instanceof Grade.Kit kit&&!cursor.hasTag()&&old.getCount()==1
                    &&old.getItem() instanceof CellItem spec&&!CellItem.recovery(old)
                    &&kit.target==spec.tier+1&&kit.compression==spec.compression){
                var next=new ItemStack(MTNO.item(CellItem.key(spec.medium,kit.target,kit.compression)));
                if(old.hasTag())next.setTag(old.getTag().copy());
                drive.setItem(button-1,next);
                cursor.shrink(1);
                message.set(4);
            }else message.set(5);
        }
        if(cursor.isEmpty())setCarried(ItemStack.EMPTY);
        broadcastChanges();
        return true;
    }
    @Override public ItemStack quickMoveStack(Player player,int i){
        if(i<0||i>=slots.size())return ItemStack.EMPTY;
        Slot slot=slots.get(i);
        ItemStack s=slot.getItem();
        if(s.isEmpty())return ItemStack.EMPTY;
        ItemStack copy=s.copy();
        if(i<16){
            if(!moveItemStackTo(s,16,52,true))return ItemStack.EMPTY;
        }else{
            if(!Utility.disk(s))return ItemStack.EMPTY;
            for(int j=0;j<16&&!s.isEmpty();j++)if(!getSlot(j).hasItem())getSlot(j).setByPlayer(s.split(1));
            if(s.getCount()==copy.getCount())return ItemStack.EMPTY;
        }
        if(s.isEmpty())slot.setByPlayer(ItemStack.EMPTY);else slot.setChanged();
        slot.onTake(player,s);
        return copy;
    }
}
