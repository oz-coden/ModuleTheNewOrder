package com.oz_coden.mtno.forge;

import java.util.*;
import net.minecraft.core.NonNullList;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.RecipeType;

/** A recipe is looked up only on explicit start. All nine ingredients are
 * sampled before splitting any stack. The caller owns the reserved stacks. */
final class Assembly {
    static final int[] INPUT={0,1,2,4,5,6,7,8,9};
    private static class Listener extends AbstractContainerMenu {
        Listener(){super(null,0);}
        @Override public ItemStack quickMoveStack(Player player,int index){return ItemStack.EMPTY;}
        @Override public boolean stillValid(Player player){return false;}
    }
    record Batch(ItemStack product,NonNullList<ItemStack> returns,int count){}
    static Batch plan(Machine m){
        return plan(m.getLevel(),m,m.grade);
    }
    static Batch plan(net.minecraft.world.level.Level world,net.minecraft.world.Container m,Grade grade){
        var grid=new TransientCraftingContainer(new Listener(),3,3);
        int limit=grade.copies();
        for(int i=0;i<9;i++){
            ItemStack s=m.getItem(INPUT[i]);
            if(s.isEmpty())continue;
            limit=Math.min(limit,s.getCount());
            grid.setItem(i,s.copyWithCount(1));
        }
        if(grid.isEmpty())return null;
        var recipe=world.getRecipeManager().getRecipeFor(RecipeType.CRAFTING,grid,world).orElse(null);
        if(recipe==null||!Order.supported(recipe))return null;
        for(int slot:INPUT){
            ItemStack s=m.getItem(slot);
            if(s.isEmpty())continue;
            if(s.getItem() instanceof CellItem||s.serializeNBT().contains("ForgeCaps")
                    ||s.hasTag())return null;
        }
        var product=recipe.assemble(grid,world.registryAccess());
        if(product.isEmpty()||product.getCount()>product.getMaxStackSize())return null;
        ItemStack out=m.getItem(Machine.OUT);
        if(!out.isEmpty()&&!ItemStack.isSameItemSameTags(product,out))return null;
        limit=Math.min(limit,(product.getMaxStackSize()-out.getCount())/product.getCount());
        if(limit<=0)return null;
        var returns=recipe.getRemainingItems(grid);
        if(returns.size()!=9)return null;
        if(returns.stream().anyMatch(s->!s.isEmpty()))limit=1;
        return new Batch(product.copyWithCount(product.getCount()*limit),returns,limit);
    }
    private Assembly(){}
}
