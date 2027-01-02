package com.oz_coden.mtno.forge;

import com.oz_coden.mtno.Medium;
import java.util.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;

/** Resolve the server's actual recipe, including shaped gaps and overlapping tags.
 * No item, count or stack data sent by the recipe viewer is trusted. */
final class BenchTransfer {
    private final TerminalMenu menu;
    private final CraftingContainer grid;
    private final Player owner;
    private final Bank items;
    private final BucketSupply buckets;
    private final Map<Item,Integer> pool=new LinkedHashMap<>();
    private final ItemStack[] inputs=new ItemStack[45];
    private final ItemStack[] output=new ItemStack[9];
    private final List<Need> needs=new ArrayList<>();
    private record Need(int slot,List<Item> variants){}
    private int water,lava,steps;
    BenchTransfer(TerminalMenu menu,CraftingContainer grid,Player owner,Grid network){
        this.menu=menu;this.grid=grid;this.owner=owner;
        items=new Bank(network,Medium.ITEM);
        buckets=new BucketSupply(network);
        Arrays.fill(output,ItemStack.EMPTY);
        // Reuse placed components first, then personal inventory and finally the network.
        for(int i=0;i<inputs.length;i++){
            var stack=i<9?grid.getItem(i):owner.getInventory().getItem(i-9);
            inputs[i]=stack.copy();
            if(plain(stack))pool.merge(stack.getItem(),stack.getCount(),Integer::sum);
        }
        items.totals().forEach((key,n)->{
            var stack=ItemStack.of(key);
            if(plain(stack)&&key.equals(Bank.key(stack)))
                pool.merge(stack.getItem(),n.min(java.math.BigInteger.valueOf(576)).intValue(),Integer::sum);
        });
    }
    private static boolean plain(ItemStack s){
        return !s.isEmpty()&&!s.hasTag()&&!s.serializeNBT().contains("ForgeCaps");
    }
    private boolean choose(int index,int count){
        if(index==needs.size())return true;
        Need need=needs.get(index);
        for(int pass=0;pass<2;pass++)for(Item item:need.variants){
            if(++steps>32768)return false;
            boolean fill=pass==1;
            if(fill&&(!BucketSupply.filled(item)||count!=1))continue;
            Item consume=fill?Items.BUCKET:item;
            int n=pool.getOrDefault(consume,0);
            if(n<count)continue;
            ItemStack stack=new ItemStack(item,count);
            if(stack.getMaxStackSize()<count)continue;
            if(fill){
                if(!buckets.available(item,item==Items.WATER_BUCKET?water:lava))continue;
                if(item==Items.WATER_BUCKET)water++;else lava++;
            }
            pool.put(consume,n-count);
            output[need.slot]=stack;
            if(choose(index+1,count))return true;
            output[need.slot]=ItemStack.EMPTY;
            pool.put(consume,n);
            if(fill){if(item==Items.WATER_BUCKET)water--;else lava--;}
        }
        return false;
    }
    private boolean giveBack(ItemStack stack){
        for(int pass=0;pass<2;pass++)for(int i=9;i<inputs.length&&!stack.isEmpty();i++){
            var old=inputs[i];
            if(pass==0&&ItemStack.isSameItemSameTags(old,stack)){
                int n=Math.min(stack.getCount(),old.getMaxStackSize()-old.getCount());
                if(n>0){old.grow(n);stack.shrink(n);}
            }else if(pass==1&&old.isEmpty())inputs[i]=stack.split(stack.getCount());
        }
        return stack.isEmpty();
    }
    String place(CraftingRecipe recipe,boolean max){
        String result=transfer(recipe,max);
        if("missing".equals(result))OrderHelp.materials(menu,owner.level(),recipe,1,pool,buckets,true);
        return result;
    }
    private String transfer(CraftingRecipe recipe,boolean max){
        int width=recipe instanceof ShapedRecipe r?r.getWidth():3;
        if(width<1||width>3)return "recipe";
        for(int i=0;i<recipe.getIngredients().size();i++){
            var ingredient=recipe.getIngredients().get(i);
            if(ingredient.isEmpty())continue;
            int slot=i/width*3+i%width;
            if(slot>=9)return "recipe";
            var variants=Arrays.stream(ingredient.getItems()).map(ItemStack::getItem).distinct()
                .filter(x->pool.containsKey(x)||BucketSupply.filled(x))
                .filter(x->ingredient.test(new ItemStack(x))).toList();
            if(variants.isEmpty())return "missing";
            needs.add(new Need(slot,variants));
        }
        if(needs.isEmpty())return "recipe";
        needs.sort(Comparator.comparingInt(a->a.variants.size()));
        var initial=new LinkedHashMap<>(pool);
        int n=max?64:1;
        while(n>0&&!choose(0,n)){
            if(steps>32768)return "complex";
            n--;
        }
        if(n==0)return "missing";
        var preview=new TransientCraftingContainer(menu,3,3);
        for(int i=0;i<9;i++)preview.setItem(i,output[i].copy());
        var level=owner.level();
        var selected=level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING,preview,level).orElse(null);
        if(selected==null||!recipe.matches(preview,level)
                ||!ItemStack.matches(selected.assemble(preview,level.registryAccess()),recipe.assemble(preview,level.registryAccess())))return "recipe";
        for(var e:initial.entrySet()){
            Item item=e.getKey();
            int need=e.getValue()-pool.get(item);
            if(need<=0)continue;
            for(ItemStack s:inputs){
                if(need==0)break;
                if(s.is(item)&&plain(s)){
                    int take=Math.min(need,s.getCount());
                    s.shrink(take);need-=take;
                }
            }
            if(need>0&&items.take(Bank.key(new ItemStack(item)),need)!=need)return "changed";
        }
        for(int i=0;i<9;i++)if(!giveBack(inputs[i]))return "inventory";
        if(!buckets.reserve(Items.WATER_BUCKET,water,null)||!buckets.reserve(Items.LAVA_BUCKET,lava,null))return "lowFluid";
        items.commit();buckets.commit();
        var inv=owner.getInventory();
        for(int i=0;i<36;i++)if(!ItemStack.matches(inv.getItem(i),inputs[i+9]))inv.setItem(i,inputs[i+9]);
        inv.setChanged();
        for(int i=0;i<9;i++)grid.setItem(i,output[i]);
        menu.slotsChanged(grid);
        return "placed";
    }
}
