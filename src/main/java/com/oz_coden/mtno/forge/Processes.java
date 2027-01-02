package com.oz_coden.mtno.forge;

import com.oz_coden.mtno.Kind;
import com.oz_coden.mtno.Metal;

import java.util.*;
import net.minecraft.world.item.*;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.crafting.RecipeType;
import static com.oz_coden.mtno.Kind.*;
import static com.oz_coden.mtno.forge.MTNO.item;

/** Small fixed recipe set. No tag-based substitution of stacks with custom data. */
final class Processes {
    record Rule(Kind kind,int mode,Map<Item,Integer> cost,ItemStack product,float experience,com.oz_coden.mtno.Industry.Process process) {
        Rule(Kind kind,int mode,Map<Item,Integer> cost,ItemStack product,float experience){
            this(kind,mode,cost,product,experience,null);
        }
        Rule(Kind kind,int mode,Map<Item,Integer> cost,Item output,int count){
            this(kind,mode,cost,new ItemStack(output,count),0f);
        }
        boolean matches(Machine m){
            if(m.mode!=mode)return false;
            for(var e:cost.entrySet()){
                int left=e.getValue();
                for(int i=0;i<kind.slots();i++){
                    ItemStack stack=m.getItem(i);
                    if(MaterialTags.matches(stack,e.getKey()))left-=stack.getCount();
                }
                if(left>0)return false;
            }
            return true;
        }
    }
    private static final class Book {
        static final Map<Kind,List<Rule>> RULES=build();
    }
    private static Map<Kind,List<Rule>> build(){
        List<Rule> list=new ArrayList<>();
        metal(list,"copper",Items.RAW_COPPER,Items.COPPER_INGOT,Items.COPPER_BLOCK);
        metal(list,"iron",Items.RAW_IRON,Items.IRON_INGOT,Items.IRON_BLOCK);
        metal(list,"gold",Items.RAW_GOLD,Items.GOLD_INGOT,Items.GOLD_BLOCK);
        Item blue=item("bluestone_dust");
        list.add(new Rule(COMPRESSOR,0,Map.of(blue,9),item("bluestone_block"),1));
        list.add(new Rule(CRUSHER,0,Map.of(item("bluestone_block"),1),blue,9));
        list.add(new Rule(ASSEMBLER,0,Map.of(Items.REDSTONE,2,Items.LAPIS_LAZULI,1),blue,3));
        list.add(new Rule(ASSEMBLER,0,Map.of(Items.COPPER_INGOT,2,blue,1),item("basic_circuit"),6));
        list.add(new Rule(ASSEMBLER,0,Map.of(Items.COPPER_INGOT,1,Items.COBBLESTONE,4),item("basic_gear"),4));
        list.add(new Rule(ASSEMBLER,1,Map.of(Items.COPPER_INGOT,1,Items.COBBLESTONE,4,Items.OAK_PLANKS,4),item("basic_casing"),1));
        list.add(new Rule(CRUSHER,0,Map.of(Items.COAL,1),item("coal_dust"),1));
        for(Metal m:Metal.values()){
            Item bar=Foundry.ingot(m);
            if(!m.vanilla())metal(list,m.id,m.ore?item("raw_"+m.id):null,bar,null);
            for(Item in:List.of(bar,item(m.id+"_dust")))
                list.add(new Rule(MELTER,1,Map.of(in,1),bar,1));
        }
        list.add(new Rule(MELTER,0,Map.of(Items.COPPER_INGOT,3,item("tin_ingot"),1),item("bronze_ingot"),4));
        list.add(new Rule(MELTER,0,Map.of(Items.COPPER_INGOT,3,item("zinc_ingot"),1),item("brass_ingot"),4));
        list.add(new Rule(MELTER,0,Map.of(Items.IRON_INGOT,1,item("coal_dust"),1),item("steel_ingot"),1));
        list.add(new Rule(MELTER,0,Map.of(Items.IRON_INGOT,2,item("nickel_ingot"),1),item("invar_ingot"),3));
        list.add(new Rule(MELTER,0,Map.of(Items.GOLD_INGOT,1,item("silver_ingot"),1),item("electrum_ingot"),2));
        for(var p:com.oz_coden.mtno.Industry.refining()){
            var kind=Arrays.stream(Kind.values()).filter(k->k.id.equals(p.machine())).findFirst().orElseThrow();
            var feed=switch(p.feed()){
                case "raw_iron"->Items.RAW_IRON;case "raw_copper"->Items.RAW_COPPER;case "raw_gold"->Items.RAW_GOLD;
                default->item(p.feed());
            };
            list.add(new Rule(kind,0,Map.of(feed,1),new ItemStack(item(p.product()),p.yieldSize()),0,p));
        }
        for(var component:com.oz_coden.mtno.Technology.all()){
            var p=component.process();
            Kind kind=Arrays.stream(Kind.values()).filter(k->k.id.equals(p.machine())).findFirst().orElseThrow();
            Map<Item,Integer> costs=new LinkedHashMap<>();
            component.inputs().forEach((key,n)->{
                var input=MTNO.PARTS.containsKey(key)?item(key):ForgeAccess.item(new net.minecraft.resources.ResourceLocation("minecraft",key));
                if(input==null||input==Items.AIR)throw new IllegalArgumentException("Unknown component input "+key);
                costs.put(input,n);
            });
            list.add(new Rule(kind,0,Collections.unmodifiableMap(costs),
                    new ItemStack(item(p.product()),p.yieldSize()),0,p));
        }
        list.add(new Rule(CUTTER,0,Map.of(Items.WHEAT,1),Items.STRING,1));
        Map<Kind,List<Rule>> result=new EnumMap<>(Kind.class);
        for(Kind kind:Kind.values())result.put(kind,list.stream().filter(r->r.kind==kind).toList());
        return result;
    }
    private static void metal(List<Rule> list,String id,Item raw,Item bar,Item block){
        Item dust=item(id+"_dust"),plate=item(id+"_plate");
        if(raw!=null)list.add(new Rule(CRUSHER,0,Map.of(raw,1),dust,2));
        list.add(new Rule(CRUSHER,0,Map.of(bar,1),dust,1));
        list.add(new Rule(ROLLER,0,Map.of(bar,1),plate,1));
        list.add(new Rule(CUTTER,0,Map.of(plate,1),item(id+"_wire"),4));
        list.add(new Rule(CUTTER,1,Map.of(plate,1),item(id+"_rod"),2));
        if(block!=null)list.add(new Rule(COMPRESSOR,0,Map.of(bar,9),block,1));
    }
    static boolean usable(ItemStack stack){return !stack.isEmpty()&&!stack.hasTag();}
    // Resolve our registered recipes first for metal dust and raw inputs only.
    // Assembly runs on a one-item copy, never on the real inventory.
    static Rule smelting(Level level,ItemStack stack){
        if(level==null||!usable(stack))return null;
        Item material=MaterialTags.canonical(stack);
        var preferred=MaterialTags.preferred(material);
        if(preferred!=null&&level.getRecipeManager().byKey(preferred).orElse(null)
                instanceof net.minecraft.world.item.crafting.SmeltingRecipe local){
            var canonical=new SimpleContainer(new ItemStack(material));
            if(local.matches(canonical,level)){
                var out=local.assemble(canonical,level.registryAccess());
                if(!out.isEmpty()&&out.getCount()<=out.getMaxStackSize())
                    return new Rule(SMELTER,0,Map.of(stack.getItem(),1),out,local.getExperience());
            }
        }
        var input=new SimpleContainer(stack.copyWithCount(1));
        var recipe=level.getRecipeManager().getRecipeFor(RecipeType.SMELTING,input,level).orElse(null);
        if(recipe==null)return null;
        var product=recipe.assemble(input,level.registryAccess());
        if(product.isEmpty()||product.getCount()>product.getMaxStackSize())return null;
        return new Rule(SMELTER,0,Map.of(stack.getItem(),1),product,recipe.getExperience());
    }
    static List<Rule> rules(Kind kind){return Book.RULES.get(kind);}
    private static final class Virtual {
        static final List<Rule> METAL=foundry();
        private static List<Rule> foundry(){
            var result=new ArrayList<Rule>();
            for(var rule:rules(MELTER).stream().sorted(Comparator.comparingInt(Rule::mode)).toList()){
                var metal=Foundry.metal(rule.product().getItem());
                for(int form=0;form<4;form++){
                    var product=Foundry.product(metal,form);
                    if(rule.cost().containsKey(product))continue;
                    int n=rule.product().getCount()*Foundry.yieldFor(form);
                    result.add(new Rule(MELTER,rule.mode(),rule.cost(),new ItemStack(product,n),0,
                        new com.oz_coden.mtno.Industry.Process("melter","","",n,"",0,640,"",metal.tier)));
                }
            }
            for(var metal:Foundry.METALS)for(int form=0;form<4;form++){
                int n=Foundry.yieldFor(form);
                result.add(new Rule(MELTER,2,Map.of(),new ItemStack(Foundry.product(metal,form),n),0,
                    new com.oz_coden.mtno.Industry.Process("melter","","",n,"molten_"+metal.id,Foundry.MB,0,"",metal.tier)));
            }
            return List.copyOf(result);
        }
    }
    static List<Rule> choices(Kind kind){return kind==MELTER?Virtual.METAL:rules(kind);}
    static int sampleIndex(Kind kind,Item item){
        item=MaterialTags.canonical(item);
        var options=choices(kind);
        if(kind==MELTER||kind==ASSEMBLER)for(int i=0;i<options.size();i++)if(options.get(i).product().is(item))return i;
        for(int i=0;i<options.size();i++){
            var rule=options.get(i);
            if(rule.product().is(item)||rule.cost().containsKey(item))return i;
        }
        return -1;
    }
    static boolean sampleMatches(Level level,Kind kind,ItemStack stack){
        if(!usable(stack))return false;
        if(kind.burn())return Power.fuel(kind,stack)>0;
        if(stack.getItem() instanceof CellItem)return false;
        if(kind==SMELTER)return smelting(level,stack)!=null;
        return sampleIndex(kind,stack.getItem())>=0;
    }
    static boolean accepts(Level level,Kind kind,int mode,ItemStack stack){
        if(!usable(stack))return false;
        if(kind==SMELTER)return smelting(level,stack)!=null;
        Item material=MaterialTags.canonical(stack);
        for(var r:Book.RULES.get(kind))if(r.mode==mode&&r.cost.containsKey(material))return true;
        return false;
    }
    static Rule find(Machine m){
        if(m.kind()==GROWER)return Growth.rule(m.getItem(0));
        if(m.kind()==SMELTER)return smelting(m.getLevel(),m.getItem(0));
        for(var r:Book.RULES.get(m.kind()))if(r.matches(m))return r;
        return null;
    }
    private Processes(){}
}
