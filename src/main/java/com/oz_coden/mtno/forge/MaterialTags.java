package com.oz_coden.mtno.forge;

import com.oz_coden.mtno.Metal;
import java.util.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;

/** Match only specific metal and form tags. Resolve membership from the live
 * registry on each lookup, including after a data pack reload. */
final class MaterialTags {
    private MaterialTags(){}
    private static final Map<ResourceLocation,Item> TYPES=new HashMap<>();
    private static final Map<Item,ResourceLocation> FURNACE=new IdentityHashMap<>();
    private static final Set<Item> NATIVE=Collections.newSetFromMap(new IdentityHashMap<>());
    private static void register(String tag,Item target){
        TYPES.put(new ResourceLocation("forge",tag),target);
        NATIVE.add(target);
    }
    static {
        for(var m:Metal.values()){
            register("ingots/"+m.id,Foundry.ingot(m));
            for(var form:List.of("dust","plate","rod","wire")){
                Item target=MTNO.item(m.id+"_"+form);
                register(form+"s/"+m.id,target);
                if(form.equals("dust"))FURNACE.put(target,new ResourceLocation("mtno",m.id+"_ingot_from_smelting"));
            }
            if(m.ore||m.vanilla()){
                Item raw=switch(m){
                    case COPPER->Items.RAW_COPPER;
                    case IRON->Items.RAW_IRON;
                    case GOLD->Items.RAW_GOLD;
                    default->MTNO.item("raw_"+m.id);
                };
                register("raw_materials/"+m.id,raw);
                if(m.ore)FURNACE.put(raw,new ResourceLocation("mtno","raw_"+m.id+"_smelting"));
            }
        }
        register("dusts/coal",MTNO.item("coal_dust"));
    }
    static Item canonical(Item item){
        if(NATIVE.contains(item))return item;
        Item found=null;
        try(var tags=item.builtInRegistryHolder().tags()){
            var iter=tags.iterator();
            while(iter.hasNext()){
                var target=TYPES.get(iter.next().location());
                if(target==null)continue;
                if(found!=null&&found!=target)return item;
                found=target;
            }
        }
        return found==null?item:found;
    }
    static Item canonical(ItemStack stack){
        var original=stack.getItem();
        if(stack.isEmpty()||stack.hasTag())return original;
        Item result=canonical(original);
        return result!=original&&stack.serializeNBT().contains("ForgeCaps")?original:result;
    }
    static boolean matches(ItemStack stack,Item expected){
        return Processes.usable(stack)&&(stack.is(expected)||canonical(stack)==expected);
    }
    static ResourceLocation preferred(Item canonical){return FURNACE.get(canonical);}
}
