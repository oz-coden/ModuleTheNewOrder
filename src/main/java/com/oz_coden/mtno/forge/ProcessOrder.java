package com.oz_coden.mtno.forge;

import com.oz_coden.mtno.Kind;
import com.oz_coden.mtno.Technology;
import java.util.*;
import net.minecraft.core.NonNullList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;

/**
 * Order-only view of item processing. Never registered with RecipeManager:
 * the workbench and JEI's crafting grid keep their original costs and yields.
 * Expand quantities into the planner's slots, then verify the machine costs
 * again against the actual selected materials.
 */
final class ProcessOrder extends ShapelessRecipe {
    final Processes.Rule rule;
    final int tier;
    private static final EnumSet<Kind> ENABLED=EnumSet.of(Kind.ASSEMBLER,Kind.ROLLER,Kind.CUTTER,Kind.CRUSHER,Kind.COMPRESSOR);
    static boolean supports(Kind kind){return kind==Kind.MODULE||ENABLED.contains(kind)||kind.refining()||kind.fluidProcess()||kind.industrial()||kind==Kind.SMELTER;}
    private ProcessOrder(ResourceLocation id,Processes.Rule rule,NonNullList<Ingredient> slots){
        super(id,"",CraftingBookCategory.MISC,rule.product().copy(),slots);
        this.rule=rule;
        tier=rule.process()==null?1:rule.process().tier();
    }
    boolean accepts(Item[] filled){
        Map<Item,Integer> costs=new HashMap<>();
        for(Item item:filled)if(item!=null)costs.merge(MaterialTags.canonical(item),1,Integer::sum);
        return costs.equals(rule.cost());
    }
    private static final class Book {
        static final Map<ResourceLocation,ProcessOrder> ENTRIES=entries();
        private static Map<ResourceLocation,ProcessOrder> entries(){
            Set<String> shared=new HashSet<>(List.of("basic_circuit","basic_gear"));
            for(var part:Technology.all())if(part.manual()>0)shared.add(part.id());
            Map<ResourceLocation,ProcessOrder> out=new LinkedHashMap<>();
            for(Kind kind:ENABLED)for(var rule:Processes.rules(kind)){
                var cost=rule.process();
                if(cost!=null&&(cost.millibuckets()!=0||cost.heat()!=0)||rule.experience()!=0)continue;
                var key=ForgeAccess.id(rule.product().getItem());
                // Dust and casing already have equivalent workbench recipes.
                if(kind==Kind.ASSEMBLER&&cost==null&&!shared.contains(key.getPath()))continue;
                var slots=NonNullList.<Ingredient>create();
                var items=rule.cost().keySet().stream().sorted(Comparator.comparing(ForgeAccess::id)).toList();
                for(var item:items){
                    Ingredient ingredient=Ingredient.of(item);
                    for(int i=0;i<rule.cost().get(item);i++)slots.add(ingredient);
                }
                if(slots.isEmpty()||slots.size()>9)throw new IllegalStateException("Order size for "+key);
                var id=kind==Kind.ASSEMBLER&&shared.contains(key.getPath())?key:
                        new ResourceLocation("mtno","process/"+kind.id+"/"+key.getPath()+"/"+ForgeAccess.id(items.get(0)).getPath());
                if(out.put(id,new ProcessOrder(id,rule,slots))!=null)throw new IllegalStateException("Duplicate order "+id);
            }
            return Collections.unmodifiableMap(out);
        }
    }
    static ProcessOrder get(ResourceLocation id){return Book.ENTRIES.get(id);}
    static Collection<ProcessOrder> all(){return Book.ENTRIES.values();}
}
