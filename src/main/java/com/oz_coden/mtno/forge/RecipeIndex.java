package com.oz_coden.mtno.forge;

import com.oz_coden.mtno.Kind;
import com.oz_coden.mtno.GrowthCatalog;

import java.util.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import static com.oz_coden.mtno.forge.MTNO.item;

/** Display-only views. No client dependencies, injected crafting recipes
 * or changes to the server recipe manager. */
public final class RecipeIndex {
    public record Card(ResourceLocation id,String group,List<ItemStack> inputs,ItemStack result,String caption,
            com.oz_coden.mtno.Industry.Process process,com.oz_coden.mtno.Industry.Flow flow){}
    static List<Item> compressible(){
        List<Item> items=new ArrayList<>();
        for(Kind kind:Kind.values())if(kind!=Kind.MODULE)
            for(int t=1;t<=(kind.ticks==0?1:7);t++)items.add(item(kind.key(t)));
        for(int t=2;t<=7;t++)items.add(item("tier_"+t+"_kit"));
        return items;
    }
    static ItemStack packed(Item it,int c){
        ItemStack s=new ItemStack(it);
        return new Grade(Grade.of(s).tier(),c).variant(it);
    }
    private static Card card(String key,String group,List<ItemStack> in,ItemStack out,String caption){
        return new Card(new ResourceLocation("mtno","display/"+group+"/"+key),group,List.copyOf(in),out,caption,null,null);
    }
    public static List<Card> cards(){
        List<Card> cards=new ArrayList<>();
        for(Item it:compressible()){
            var base=new ItemStack(it);
            var grade=Grade.of(base);
            String key=ForgeAccess.id(it).getPath();
            for(int c=0;c<=9;c++){
                var here=packed(it,c);
                if(c<9){
                    ItemStack next=packed(it,c+1);
                    String suffix=key+"_"+c;
                    cards.add(card(suffix,"pack",Collections.nCopies(9,here),next,"C"+c+" → C"+(c+1)));
                    cards.add(card(suffix,"unpack",List.of(next),here.copyWithCount(9),"C"+(c+1)+" → C"+c));
                }
                if(Grade.machine(base)&&grade.tier()<7){
                    int t=grade.tier()+1;
                    ItemStack kit=packed(item("tier_"+t+"_kit"),c);
                    ItemStack out=new Grade(t,c).variant(it);
                    cards.add(card(key+"_"+c,"refit",List.of(here,kit),out,"T"+(t-1)+" → T"+t+"   C"+c));
                }
            }
        }
        for(Kind k:Kind.values()){
            int serial=0;
            for(var rule:Processes.rules(k)){
                List<ItemStack> inputs=new ArrayList<>();
                rule.cost().forEach((it,n)->inputs.add(new ItemStack(it,n)));
                inputs.sort(Comparator.comparing(s->s.getDescriptionId()));
                String mode=k==Kind.MELTER?"forge."+rule.mode():k==Kind.ASSEMBLER||k==Kind.CUTTER?k.id+"."+rule.mode():"jei.base";
                if(k==Kind.MELTER&&rule.mode()==0)
                    cards.add(card("liquid_"+serial,k.id,inputs,rule.product().copy(),"forge.0.liquid"));
                Card c=card(Integer.toString(serial++),k.id,inputs,rule.product().copy(),mode);
                cards.add(new Card(c.id,c.group,c.inputs,c.result,c.caption,rule.process(),null));
            }
        }
        addFlow(cards,Kind.DISTILLER,"distill",com.oz_coden.mtno.Industry.DISTILL);
        addFlow(cards,Kind.DISTILLER,"steam",com.oz_coden.mtno.Industry.STEAM);
        addFlow(cards,Kind.ELECTROLYZER,"split",com.oz_coden.mtno.Industry.SPLIT);
        for(var material:Foundry.METALS)
            cards.add(card("cast_"+material.id,"melter",List.of(),new ItemStack(Foundry.ingot(material)),"forge.2"));
        for(var entry:GrowthCatalog.values()){
            var core=new ItemStack(item(entry.key));
            var recipe=Objects.requireNonNull(Growth.rule(core),entry.key);
            cards.add(card(entry.output,"grower",List.of(core),recipe.product().copy(),"jei.core"));
        }
        return List.copyOf(cards);
    }
    private static void addFlow(List<Card> cards,Kind k,String name,com.oz_coden.mtno.Industry.Flow flow){
        cards.add(new Card(new ResourceLocation("mtno","display/"+k.id+"/"+name),k.id,List.of(),ItemStack.EMPTY,name,null,flow));
    }
    private RecipeIndex(){}
}
