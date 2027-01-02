package com.oz_coden.mtno.forge;

import java.util.List;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;

/** Portable, flat storage. The server owns all moves, including hotbar swaps. */
final class PartsBag extends Item {
    PartsBag(){super(new Properties().stacksTo(1));}
    @Override public boolean canFitInsideContainerItems(){return false;}
    @Override public void appendHoverText(ItemStack s,Level l,List<Component> text,TooltipFlag flag){
        text.add(Component.translatable("gui.mtno.bag.tip"));
    }
    @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand){
        var bag=player.getItemInHand(hand);
        if(!level.isClientSide&&!player.isSpectator())
            player.openMenu(new SimpleMenuProvider((id,inv,p)->new BagMenu(id,inv,hand,bag),bag.getHoverName()));
        return InteractionResultHolder.sidedSuccess(bag,level.isClientSide);
    }
    static boolean accepts(ItemStack s){
        return !s.isEmpty()&&!s.hasTag()&&s.getMaxStackSize()>1&&s.getItem().canFitInsideContainerItems()
            &&!(s.getItem() instanceof CellItem)&&!(s.getItem() instanceof PartsBag)
            &&!s.serializeNBT().contains("ForgeCaps");
    }
    private static final class BagMenu extends AbstractContainerMenu {
        private final Player owner;
        private final InteractionHand hand;
        private final ItemStack bag;
        private final int locked;
        BagMenu(int id,Inventory inv,InteractionHand hand,ItemStack bag){
            super(MenuType.GENERIC_9x3,id);
            this.hand=hand;this.bag=bag;owner=inv.player;
            locked=hand==InteractionHand.MAIN_HAND?inv.selected:40;
            var contents=new SimpleContainer(27);
            if(bag.hasTag()){
                var data=NonNullList.withSize(27,ItemStack.EMPTY);
                ContainerHelper.loadAllItems(bag.getTag(),data);
                for(int i=0;i<27;i++)contents.setItem(i,data.get(i));
            }
            contents.addListener(c->{
                var data=NonNullList.withSize(27,ItemStack.EMPTY);
                for(int i=0;i<27;i++)data.set(i,c.getItem(i));
                if(c.isEmpty())bag.removeTagKey("Items");
                else ContainerHelper.saveAllItems(bag.getOrCreateTag(),data);
                inv.setChanged();
            });
            for(int i=0;i<27;i++)addSlot(new Slot(contents,i,8+18*(i%9),18+18*(i/9)){
                @Override public boolean mayPlace(ItemStack stack){return accepts(stack);}
            });
            for(int i=0;i<36;i++){
                int inventoryIndex=(i+9)%36;
                addSlot(new Slot(inv,inventoryIndex,8+18*(i%9),i<27?85+18*(i/9):143){
                    @Override public boolean mayPickup(Player p){return inventoryIndex!=locked;}
                    @Override public boolean mayPlace(ItemStack s){return inventoryIndex!=locked;}
                });
            }
        }
        @Override public boolean stillValid(Player p){
            return p==owner&&p.isAlive()&&!p.isSpectator()&&p.getItemInHand(hand)==bag&&bag.getCount()==1;
        }
        @Override public void clicked(int slot,int button,ClickType type,Player p){
            if(!stillValid(p)||type==ClickType.SWAP&&button==locked)return;
            super.clicked(slot,button,type,p);
        }
        @Override public ItemStack quickMoveStack(Player p,int index){
            if(!stillValid(p)||index<0||index>=slots.size())return ItemStack.EMPTY;
            Slot slot=slots.get(index);
            if(!slot.hasItem()||!slot.mayPickup(p))return ItemStack.EMPTY;
            ItemStack stack=slot.getItem(),copy=stack.copy();
            if(index<27?!moveItemStackTo(stack,27,63,true):!accepts(stack)||!moveItemStackTo(stack,0,27,false))
                return ItemStack.EMPTY;
            if(stack.isEmpty())slot.setByPlayer(ItemStack.EMPTY);else slot.setChanged();
            slot.onTake(p,stack);
            return copy;
        }
    }
}
