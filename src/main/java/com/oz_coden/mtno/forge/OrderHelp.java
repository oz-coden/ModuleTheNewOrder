package com.oz_coden.mtno.forge;

import java.util.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;

/** Explain an unsuccessful request without executing any part of it.
 * Direct ingredient gaps are relative to stock at submission time. They
 * are not a promise that all substitutions or recursive routes will work. */
final class OrderHelp {
    private OrderHelp(){}
    static Component text(String key,Object... args){
        return Component.translatable("gui.mtno.need."+key,args);
    }
    static Component name(Item item){return new ItemStack(item).getHoverName();}
    static void materials(TerminalMenu menu,Level level,CraftingRecipe recipe,int count,
                          Map<Item,? extends Number> stock,BucketSupply buckets,boolean bench){
        Map<Item,Long> free=new LinkedHashMap<>();
        stock.forEach((k,v)->free.put(k,v.longValue()));
        Map<List<Item>,Integer> costs=new LinkedHashMap<>();
        for(var ingredient:recipe.getIngredients()){
            if(ingredient.isEmpty())continue;
            List<Item> choices=Arrays.stream(ingredient.getItems()).map(ItemStack::getItem).distinct()
                    .filter(i->ingredient.test(new ItemStack(i))).toList();
            if(choices.isEmpty())continue;
            if(recipe instanceof ProcessOrder&&choices.size()==1){
                Item item=choices.get(0);
                List<Item> aliases=new ArrayList<>(choices);
                for(Item key:stock.keySet())if(key!=item&&MaterialTags.canonical(key)==item)aliases.add(key);
                choices=List.copyOf(aliases);
            }
            costs.merge(choices,count,Integer::sum);
        }
        var gaps=new ArrayList<Component>();
        var groups=new ArrayList<>(costs.keySet());
        groups.sort(Comparator.comparingInt(List::size));
        for(var group:groups){
            int missing=costs.get(group);
            for(Item item:group){
                long have=free.getOrDefault(item,0L);
                int take=(int)Math.min(missing,have);
                free.put(item,have-take);
                missing-=take;
                if(missing==0)break;
            }
            if(missing==0)continue;
            Item item=group.get(0);
            if(group.size()==1&&BucketSupply.filled(item)){
                long shortfall=Math.max(0,missing*1000L-buckets.amount(item));
                int empty=(int)Math.min(free.getOrDefault(Items.BUCKET,0L),missing);
                free.put(Items.BUCKET,free.getOrDefault(Items.BUCKET,0L)-empty);
                if(shortfall>0)gaps.add(text("fluid",name(item),shortfall));
                // A recipe may return its buckets for the following batch.
                int slots=bench?missing:Math.min(missing,costs.get(group)/count);
                if(empty<slots)gaps.add(text("bucket",slots-empty));
                continue;
            }
            gaps.add(text(group.size()>1?"alternative":"item",name(item),missing));
        }
        List<Component> details=menu.diagnostics;
        details.clear();
        details.add(text("target",recipe.getResultItem(level.registryAccess()).getHoverName(),count));
        if(!gaps.isEmpty()){
            details.add(text(bench?"bench":"stock"));
            details.addAll(gaps);
        }
    }
}
