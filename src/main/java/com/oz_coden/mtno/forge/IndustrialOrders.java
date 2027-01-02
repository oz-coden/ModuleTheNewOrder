package com.oz_coden.mtno.forge;

import com.oz_coden.mtno.*;
import com.oz_coden.mtno.JobGraph.Step;
import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import static com.oz_coden.mtno.forge.TicketPlan.*;

/** Adapter from the live recipe book and connected machines to the portable planner. */
final class IndustrialOrders {
    static final String ITEM="mtno:auto/", FLUID="mtno:fluid/";
    static final int MAX_MB=512000;
    static boolean industrial(String path){return path.startsWith(ITEM)||path.startsWith(FLUID);}
    static String id(Item item){
        var key=ForgeAccess.id(item);
        return ITEM+key.getNamespace()+"/"+key.getPath();
    }
    static List<String> fluids(){
        var ids=new ArrayList<>(List.of("distilled_water","steam","hydrogen","oxygen"));
        for(Metal metal:Metal.values())ids.add("molten_"+metal.id);
        return ids;
    }
    static CompoundTag target(String path){
        if(path.startsWith(FLUID)){
            String name=path.substring(FLUID.length());
            return fluids().contains(name)?liquid(name):null;
        }
        if(!path.startsWith(ITEM))return null;
        var key=ResourceLocation.tryParse(path.substring(ITEM.length()).replaceFirst("/",":"));
        if(key==null||!ForgeAccess.hasItem(key))return null;
        var stack=new ItemStack(ForgeAccess.item(key));
        return Bank.allowed(stack)?Bank.key(stack):null;
    }
    static List<Item> products(Level level){
        Set<Item> out=new LinkedHashSet<>();
        for(Kind kind:Kind.values())if(ProcessOrder.supports(kind))
            for(var r:Processes.choices(kind))out.add(r.product().getItem());
        for(var recipe:level.getRecipeManager().getAllRecipesFor(RecipeType.SMELTING)){
            var result=recipe.getResultItem(level.registryAccess());
            if(Bank.allowed(result)&&!result.hasTag())out.add(result.getItem());
        }
        return List.copyOf(out);
    }

    private final Grid grid;

    private final EnumMap<Medium,Bank> banks=new EnumMap<>(Medium.class);
    private final Map<Kind,List<Machine>> workers=new EnumMap<>(Kind.class);
    private final IndustrialPlan<CompoundTag> planner;
    private final Map<Item,CompoundTag> keys=new IdentityHashMap<>();
    private final Map<CompoundTag,Long> stock=new HashMap<>();
    private final Map<CompoundTag,List<Step<CompoundTag>>> missing=new HashMap<>();
    private final Set<CompoundTag> feasible=new HashSet<>();
    private final List<Step<CompoundTag>> routes=new ArrayList<>();
    private final Map<CompoundTag,List<CompoundTag>> aliases=new HashMap<>();

    private Bank bank(Medium m){return banks.computeIfAbsent(m,k->new Bank(grid,k));}
    private CompoundTag key(Item item){return keys.computeIfAbsent(item,i->Bank.key(new ItemStack(i)));}
    private long count(CompoundTag key){
        return stock.computeIfAbsent(key,k->bank(medium(k)).count(material(k)));
    }
    IndustrialOrders(Grid grid,Level level){
        this.grid=grid;
        for(var m:grid.workers)if(ProcessOrder.supports(m.kind())&&grid.exclusive(m))
            workers.computeIfAbsent(m.kind(),k->new ArrayList<>()).add(m);
        bank(Medium.ITEM).totals().forEach((tag,n)->{
            var item=ItemStack.of(tag);
            if(item.hasTag()||tag.contains("ForgeCaps"))return;
            Item canonical=MaterialTags.canonical(item);
            if(canonical!=item.getItem())aliases.computeIfAbsent(key(canonical),k->new ArrayList<>()).add(tag);
        });
        planner=new IndustrialPlan<>(this::count,heat(),workers.getOrDefault(Kind.HEATER,List.of()).stream()
                .anyMatch(m->m.link.orders()||m.foundry.enabled()==0),TicketPlan.MAX_STEPS);
        for(var m:workers.getOrDefault(Kind.MODULE,List.of())){
            var module=m.rack.contract();
            if(module!=null)addStep(module.step());
        }
        addFlow(Kind.DISTILLER,Industry.DISTILL);
        addFlow(Kind.DISTILLER,Industry.STEAM);
        addFlow(Kind.ELECTROLYZER,Industry.SPLIT);
        // High-yield ore routes precede crushing raw ore and smelting it directly.
        for(Kind kind:List.of(Kind.REACTOR,Kind.CENTRIFUGE,Kind.WASHER,Kind.CRUSHER,Kind.ROLLER,
                Kind.CUTTER,Kind.COMPRESSOR,Kind.ASSEMBLER)){
            var rules=new ArrayList<>(Processes.rules(kind));
            rules.sort(Comparator.comparingInt((Processes.Rule r)->-r.product().getCount()));
            for(var rule:rules)addRule(rule,false);
        }
        var recipes=level.getRecipeManager().getAllRecipesFor(RecipeType.SMELTING);
        var inputs=new LinkedHashSet<Item>();
        for(var recipe:recipes)if(recipe instanceof SmeltingRecipe&&!recipe.getIngredients().isEmpty()){
            for(var s:recipe.getIngredients().get(0).getItems())
                if(Bank.allowed(s)&&!s.hasTag()&&MaterialTags.canonical(s)==s.getItem())inputs.add(s.getItem());
        }
        var smelts=new ArrayList<Processes.Rule>();
        for(Item input:inputs){
            if(!feasible.contains(key(input))&&count(key(input))==0&&!aliases.containsKey(key(input)))continue;
            var r=Processes.smelting(level,new ItemStack(input));
            if(r!=null&&Bank.allowed(r.product())&&!r.product().hasTag()&&!r.product().is(input))smelts.add(r);
        }
        smelts.sort(Comparator.comparingInt((Processes.Rule r)->{
            var input=r.cost().keySet().iterator().next();
            return ForgeAccess.id(input).getPath().endsWith("_dust")?0:1;
        }).thenComparing(r->ForgeAccess.id(r.cost().keySet().iterator().next())));
        for(var rule:smelts)addRule(rule,false);
        // Casting can consume existing molten stock without buying another melt.
        for(var rule:Processes.choices(Kind.MELTER))if(rule.mode()==2)addRule(rule,false);
        for(var rule:Processes.choices(Kind.MELTER))if(rule.mode()!=2)addRule(rule,false);
        for(var rule:Processes.rules(Kind.MELTER))addRule(rule,true);
        for(var step:routes)planner.add(step);
    }
    private void addFlow(Kind k,Industry.Flow flow){
        var in=new LinkedHashMap<CompoundTag,Integer>();
        in.put(liquid(flow.input()),flow.amount());
        if(flow.heat()>0)in.put(heat(),flow.heat());
        var out=new LinkedHashMap<CompoundTag,Integer>();
        flow.outputs().forEach((id,n)->out.put(liquid(id),n));
        addStep(new Step<>(k,1,in,out));
    }
    private void addRule(Processes.Rule rule,boolean molten){
        var in=new LinkedHashMap<CompoundTag,Integer>();
        rule.cost().forEach((item,n)->in.put(key(item),n));
        var cost=rule.process();
        int tier=cost==null?1:cost.tier();
        if(cost!=null){
            if(cost.millibuckets()>0)in.put(liquid(cost.fluid()),cost.millibuckets());
            if(cost.heat()>0)in.put(heat(),BatchMath.thermalCost(cost.heat(),tier));
        }
        CompoundTag product=key(rule.product().getItem());
        int n=rule.product().getCount();
        if(molten){
            var metal=Foundry.metal(rule.product().getItem());
            product=liquid("molten_"+metal.id);tier=metal.tier;
            in.put(heat(),BatchMath.thermalCost(640,tier));n*=Foundry.MB;
        }
        if(in.containsKey(product))return;
        addStep(new Step<>(rule.kind(),tier,in,Map.of(product,n)));
    }
    private void addStep(Step<CompoundTag> step){
        if(workers.getOrDefault(step.machine(),List.of()).stream().noneMatch(m->accepts(m,step))){
            for(var out:step.outputs().keySet())missing.computeIfAbsent(out,k->new ArrayList<>()).add(step);
            return;
        }
        feasible.addAll(step.outputs().keySet());
        var substitute=new LinkedHashMap<>(step.inputs());
        for(var entry:step.inputs().entrySet()){
            var k=entry.getKey();
            if(!aliases.containsKey(k))continue;
            for(var alias:aliases.get(k))if(count(alias)>=entry.getValue()){
                substitute.remove(k);substitute.put(alias,entry.getValue());break;
            }
        }
        if(!substitute.equals(step.inputs()))routes.add(new Step<>(step.machine(),step.tier(),substitute,step.outputs()));
        routes.add(step);
    }
    boolean provides(Item item){return feasible.contains(key(item));}
    IndustrialPlan.Quote<CompoundTag> supply(Map<CompoundTag,Integer> needs,Map<CompoundTag,Integer> reserved,Set<CompoundTag> ancestors){
        return planner.supply(needs,reserved,ancestors);
    }
    static boolean accepts(Machine worker,Step<CompoundTag> step){
        if(worker.kind()!=step.machine()||worker.grade.tier()<step.tier())return false;
        if(worker.rack!=null){
            var contract=worker.rack.contract();
            return contract!=null&&contract.matches(step);
        }
        if(worker.link.orders())return true;
        return switch(step.machine()){
            case DISTILLER -> worker.fluidEnabled()&&step.outputs().containsKey(liquid(worker.mode==1?"steam":"distilled_water"));
            case ELECTROLYZER -> worker.fluidEnabled();
            case HEATER -> worker.foundry.enabled()==0;
            case MELTER -> worker.foundry.matchesOutput(step.outputs().keySet().iterator().next())&&worker.mode==(step.inputs().keySet().stream().anyMatch(TicketPlan::fluid)?2:
                    step.inputs().keySet().stream().filter(k->medium(k)==Medium.ITEM).count()>1?0:1);
            case CUTTER -> step.outputs().keySet().stream().anyMatch(k->
                    ForgeAccess.id(ItemStack.of(k).getItem()).getPath().endsWith("_rod")== (worker.mode==1));
            default -> true;
        };
    }
    TicketPlan quote(CompoundTag target,int n,List<net.minecraft.network.chat.Component> notes){
        var result=planner.quote(target,n);
        if(result==null){
            var gap=planner.gap();
            if(gap!=null){
                notes.add(TerminalMenu.jobText("shortage",amount(gap.key(),gap.missing())));
                if(!feasible.contains(gap.key())&&missing.containsKey(gap.key())){
                    var step=missing.get(gap.key()).get(0);
                    notes.add(TerminalMenu.jobText("next",MTNO.item(step.machine().key(step.tier())).getDescription()));
                }
                if(gap.key().equals(heat()))notes.add(TerminalMenu.jobText("needHeater"));
            }
            if(planner.limited())notes.add(TerminalMenu.jobText("limit"));
            return null;
        }
        return new TicketPlan(n,target,result.made(),result.claim(),result.steps(),
                result.claim().containsKey(liquid("water"))&&bank(Medium.FLUID).waterSource);
    }
}
