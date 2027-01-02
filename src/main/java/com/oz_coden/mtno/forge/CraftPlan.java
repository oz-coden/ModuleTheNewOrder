package com.oz_coden.mtno.forge;

import com.oz_coden.mtno.Kind;

import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;

/** A bounded depth-first search over private ledgers. Only a complete plan
 * becomes an Order. A branch may never use an ancestor's output, even if
 * one happens to exist in stock. Sibling branches can share batch surplus. */
final class CraftPlan {
    private static final int MAX_DEPTH=16, MAX_CRAFTS=128, MAX_STEPS=8192, MAX_PENDING=512;
    private final Level level;
    private final TerminalMenu menu;
    private final BucketSupply buckets;
    private final Machine worker;
    private final Grid grid;
    private IndustrialOrders industrial;
    private int supplements;
    private Map<CompoundTag,Integer> reserved;
    private final Map<Item,List<Item>> aliases=new HashMap<>();
    private final Map<Item,Long> stock=new LinkedHashMap<>();
    private final Map<Item,CompoundTag> keys=new HashMap<>();
    private final Map<Item,List<CraftingRecipe>> producers=new HashMap<>();
    private final Map<CraftingRecipe,List<SlotNeed>> layouts=new HashMap<>();
    private boolean indexed,limited;
    private int steps;
    private Frame stalled;
    private final Map<Kind,Integer> grades=new EnumMap<>(Kind.class);
    private Kind absent;
    private int needed;
    private boolean supports(Kind k,int tier){
        if(grades.getOrDefault(k,0)>=tier)return true;
        if(absent==null){absent=k;needed=tier;}
        return false;
    }
    private record SlotNeed(int slot,Ingredient ingredient,List<Item> choices){}
    private record Frame(CraftingRecipe recipe,Item output,List<Item> path,List<SlotNeed> layout,
                         int next,Item[] filled,int fills,Frame parent){
        Frame with(Item item,boolean fill){
            Item[] items=filled.clone();
            items[layout.get(next).slot]=item;
            return new Frame(recipe,output,path,layout,next+1,items,fill?fills|(1<<layout.get(next).slot):fills,parent);
        }
    }
    private static final class State {
        final Map<Item,Integer> used=new LinkedHashMap<>(),extra=new LinkedHashMap<>();
        final List<ItemStack> results=new ArrayList<>();
        int crafts,remaining,water,lava;
        final List<com.oz_coden.mtno.JobGraph.Step<CompoundTag>> trace=new ArrayList<>();
        Frame frame;
        State(int count){remaining=count;}
        State copy(){
            State s=new State(remaining);
            s.trace.addAll(trace);s.used.putAll(used);s.extra.putAll(extra);s.results.addAll(results);
            s.frame=frame;s.crafts=crafts;s.water=water;s.lava=lava;return s;
        }
        void take(Item result,boolean fill){
            Item item=fill?Items.BUCKET:result;
            if(fill){
                if(result==Items.WATER_BUCKET)water++;else lava++;
            }
            if(extra.getOrDefault(item,0)>0)extra.merge(item,-1,Integer::sum);
            else used.merge(item,1,Integer::sum);
            frame=frame.with(result,fill);
        }
    }
    CraftPlan(Level level,TerminalMenu menu,Bank bank,Grid grid,Machine worker){
        this.worker=worker;this.grid=grid;
        if(worker==null)for(var m:grid.workers)if(ProcessOrder.supports(m.kind())&&grid.exclusive(m))
            grades.merge(m.kind(),m.grade.tier(),Math::max);
        buckets=new BucketSupply(grid);
        this.level=level;this.menu=menu;
        bank.totals().forEach((key,n)->{
            ItemStack stack=ItemStack.of(key);
            if(plain(stack)&&!key.contains("ForgeCaps")){
                keys.put(stack.getItem(),key);stock.put(stack.getItem(),Bank.bounded(n));
            }
        });
    }
    private static boolean plain(ItemStack s){
        return Bank.allowed(s)&&Processes.usable(s)&&!s.serializeNBT().contains("ForgeCaps");
    }
    private void index(){
        if(indexed)return;
        indexed=true;
        for(var r:ProcessOrder.all()){
            if(worker==null||r.rule.kind()==Kind.ASSEMBLER&&r.tier<=worker.grade.tier())
                producers.computeIfAbsent(r.rule.product().getItem(),key->new ArrayList<>()).add(r);
        }
        for(var r:level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)){
            if(ProcessOrder.get(r.getId())!=null)continue;
            if(!Order.supported(r))continue;
            ItemStack result=r.getResultItem(level.registryAccess());
            if(plain(result))producers.computeIfAbsent(result.getItem(),key->new ArrayList<>()).add(r);
        }
        producers.values().forEach(list->list.sort(Comparator.comparing(Recipe::getId)));
    }
    private List<SlotNeed> layout(CraftingRecipe r){
        int width=r instanceof ShapedRecipe shaped?shaped.getWidth():3;
        if(width<1||width>3)return List.of();
        List<SlotNeed> slots=new ArrayList<>();
        var all=r.getIngredients();
        for(int i=0;i<all.size();i++){
            Ingredient part=all.get(i);
            if(part.isEmpty())continue;
            int slot=(i/width)*3+i%width;
            if(slot>=9)return List.of();
            List<Item> candidates=Arrays.stream(part.getItems()).map(ItemStack::getItem).distinct()
                    .filter(item->!(item instanceof CellItem)&&part.test(new ItemStack(item))).toList();
            if(r instanceof ProcessOrder&&candidates.size()==1){
                Item expected=candidates.get(0);
                candidates=aliases.computeIfAbsent(expected,key->{
                    List<Item> options=new ArrayList<>();
                    options.add(key);
                    for(Item item:stock.keySet())if(item!=key&&MaterialTags.canonical(item)==key)options.add(item);
                    return List.copyOf(options);
                });
            }
            if(candidates.isEmpty())return List.of();
            slots.add(new SlotNeed(slot,part,candidates));
        }
        slots.sort(Comparator.comparingInt(slot->slot.choices.size()));
        return slots;
    }
    private Frame begin(CraftingRecipe recipe,Frame parent){
        var out=recipe.getResultItem(level.registryAccess());
        if(!Bank.allowed(out))return null;
        var path=parent==null?new ArrayList<Item>():new ArrayList<>(parent.path);
        if(path.contains(out.getItem()))return null;
        if(path.size()>=MAX_DEPTH){limited=true;return null;}
        path.add(out.getItem());
        var needs=layouts.computeIfAbsent(recipe,this::layout);
        return needs.isEmpty()?null:new Frame(recipe,out.getItem(),path,needs,0,new Item[9],0,parent);
    }
    private boolean finish(State state){
        Frame f=state.frame;
        if(++state.crafts>(worker==null?TicketPlan.MAX_STEPS:MAX_CRAFTS)){limited=true;return false;}
        ItemStack result;
        List<ItemStack> returns=List.of();
        if(f.recipe instanceof ProcessOrder p){
            if(worker!=null&&(p.rule.kind()!=worker.kind()||p.tier>worker.grade.tier())||!p.accepts(f.filled))return false;
            result=p.rule.product().copy();
        }else{
            if(worker!=null&&worker.kind()!=Kind.ASSEMBLER)return false;
            var craft=new TransientCraftingContainer(menu,3,3);
            for(var part:f.layout)craft.setItem(part.slot,new ItemStack(f.filled[part.slot]));
            if(!f.recipe.matches(craft,level))return false;
            result=f.recipe.assemble(craft,level.registryAccess());
            returns=f.recipe.getRemainingItems(craft);
        }
        if(!Bank.allowed(result)||!result.is(f.output)||result.getCount()>result.getMaxStackSize())return false;
        for(ItemStack rest:returns){
            if(rest.isEmpty())continue;
            if(!Bank.allowed(rest))return false;
            if(rest.is(Items.BUCKET)&&plain(rest))state.extra.merge(Items.BUCKET,rest.getCount(),Integer::sum);
            else state.results.add(rest.copy());
        }
        if(worker==null){
            ProcessOrder proc=f.recipe instanceof ProcessOrder p?p:null;
            state.trace.add(TicketPlan.step(proc==null?Kind.ASSEMBLER:proc.rule.kind(),proc==null?1:proc.tier,
                    f.filled,f.fills,result,returns));
        }
        if(f.parent==null){
            state.results.add(result.copy());state.remaining--;state.frame=null;
        }else{
            if(!plain(result)||!f.parent.layout.get(f.parent.next).ingredient.test(result.copyWithCount(1)))return false;
            if(result.getCount()>1)state.extra.merge(f.output,result.getCount()-1,Integer::sum);
            state.frame=f.parent.with(f.output,false);
        }
        return true;
    }
    private record Option(Item item,CraftingRecipe make,boolean fill){}
    private List<Option> choices(State s){
        var f=s.frame;
        var need=f.layout.get(f.next);
        List<Option> options=new ArrayList<>();
        for(Item item:need.choices){
            if(f.path.contains(item))continue;
            if(s.extra.getOrDefault(item,0)>0||stock.getOrDefault(item,0L)>s.used.getOrDefault(item,0))
                options.add(new Option(item,null,false));
        }
        if(!f.path.contains(Items.BUCKET)&&(s.extra.getOrDefault(Items.BUCKET,0)>0
                ||stock.getOrDefault(Items.BUCKET,0L)>s.used.getOrDefault(Items.BUCKET,0))){
            for(Item item:need.choices){
                if(!f.path.contains(item)&&buckets.available(item,item==Items.WATER_BUCKET?s.water:s.lava))
                    options.add(new Option(item,null,true));
            }
        }
        // Only pay the index cost if a component is missing. Try producing
        // components whose immediate ingredients are in stock first.
        if(!options.isEmpty()||worker!=null&&worker.kind()!=Kind.ASSEMBLER)return options;
        index();
        for(Item item:need.choices){
            if(f.path.contains(item))continue;
            for(var recipe:producers.getOrDefault(item,List.of())){
                if(worker==null&&!canUse(recipe))continue;
                options.add(new Option(item,recipe,false));
            }
        }
        options.sort(Comparator.comparingInt(o->missing(s,o.make)));
        // A missing part may require a fluid, heat or a furnace. Collect
        // deficits for the whole craft so one batch can cover multiple slots.
        if(worker==null&&grades.keySet().stream().anyMatch(k->k.refining()||k==Kind.SMELTER||k==Kind.MELTER)){
            if(industrial==null)industrial=new IndustrialOrders(grid,level);
            for(Item item:need.choices)if(!f.path.contains(item)&&industrial.provides(item))
                options.add(0,new Option(item,null,false));
        }
        return options;
    }
    private boolean fund(State state){
        var claim=new LinkedHashMap<CompoundTag,Integer>();
        var needs=new LinkedHashMap<CompoundTag,Integer>();
        state.used.forEach((item,n)->{
            int owned=(int)Math.min(stock.getOrDefault(item,0L),n);
            if(owned>0)claim.put(keys.get(item),owned);
            if(n>owned)needs.put(Bank.key(new ItemStack(item)),n-owned);
        });
        TicketPlan.add(claim,TicketPlan.liquid(Items.WATER_BUCKET),1000*state.water);
        TicketPlan.add(claim,TicketPlan.liquid(Items.LAVA_BUCKET),1000*state.lava);
        if(!needs.isEmpty()){
            if(++supplements>32){limited=true;return false;}
            Set<CompoundTag> ancestors=new HashSet<>();
            for(var step:state.trace)ancestors.addAll(step.outputs().keySet());
            var pre=industrial.supply(needs,claim,ancestors);
            if(pre==null)return false;
            if(pre.steps().size()+state.trace.size()>TicketPlan.MAX_STEPS){limited=true;return false;}
            state.trace.addAll(0,pre.steps());
            reserved=pre.claim();
        }else reserved=claim;
        return true;
    }
    private int missing(State s,CraftingRecipe recipe){
        int n=0;
        for(var part:layouts.computeIfAbsent(recipe,this::layout)){
            if(part.choices.stream().noneMatch(item->s.extra.getOrDefault(item,0)>0
                    ||stock.getOrDefault(item,0L)>s.used.getOrDefault(item,0)))n++;
        }
        return n;
    }
    private State solve(CraftingRecipe target,int count){
        Frame first=begin(target,null);
        if(first==null)return null;
        Deque<State> pending=new ArrayDeque<>();
        pending.push(new State(count));
        while(!pending.isEmpty()){
            State s=pending.pop();
            while(++steps<=MAX_STEPS){
                if(s.frame==null){
                    if(s.remaining==0){
                        if(worker!=null||fund(s))return s;
                        break;
                    }
                    s.frame=first;
                }
                if(s.frame.next==s.frame.layout.size()){
                    if(!finish(s))break;
                    continue;
                }
                var options=choices(s);
                if(options.isEmpty()){
                    if(stalled==null)stalled=s.frame;
                    break;
                }
                int end=Math.min(options.size(),MAX_PENDING-pending.size()+1);
                if(end<options.size())limited=true;
                for(int i=end-1;i>=0;i--){
                    var o=options.get(i);
                    State branch=i==0?s:s.copy();
                    if(o.make==null)branch.take(o.item,o.fill);
                    else branch.frame=begin(o.make,branch.frame);
                    if(i>0&&branch.frame!=null)pending.push(branch);
                }
                if(s.frame==null)break;
            }
            if(steps>MAX_STEPS){limited=true;break;}
        }
        return null;
    }
    private boolean canUse(CraftingRecipe recipe){
        if(!(recipe instanceof ProcessOrder p))return supports(Kind.ASSEMBLER,1);
        if(!supports(p.rule.kind(),p.tier))return false;
        return p.rule.kind()!=Kind.CUTTER||grid.workers.stream().anyMatch(m->m.kind()==Kind.CUTTER&&grid.exclusive(m)
                &&(m.link.orders()||m.mode==p.rule.mode()));

    }
    TicketPlan quote(CraftingRecipe recipe,int quantity,Grid grid){
        var result=recipe.getResultItem(level.registryAccess());
        if(!Bank.allowed(result)||result.getCount()<1||quantity<1||quantity>512)return null;
        int count=1+(quantity-1)/result.getCount();
        State s=canUse(recipe)?solve(recipe,count):null;
        if(s==null){
            if(absent!=null)menu.diagnostics.add(OrderHelp.text(grades.containsKey(absent)?"tier":"absent",
                    OrderHelp.name(MTNO.item(absent.key(needed)))));
            if(limited)menu.diagnostics.add(TerminalMenu.jobText("limit"));
            OrderHelp.materials(menu,level,recipe,count,stock,buckets,false);
            if(stalled!=null&&stalled.parent!=null){
                var slot=stalled.layout.get(stalled.next);
                slot.choices.stream().filter(i->!stalled.path.contains(i)).findFirst().ifPresent(i->
                    menu.diagnostics.add(OrderHelp.text("path",OrderHelp.name(stalled.output),OrderHelp.name(i))));
            }
            return null;
        }
        var claim=reserved;
        var key=Bank.key(result);
        int actual=s.results.stream().filter(x->Bank.key(x).equals(key)).mapToInt(ItemStack::getCount).sum();
        if(actual<quantity)return null;
        return new TicketPlan(quantity,key,actual,claim,s.trace,claim.containsKey(TicketPlan.liquid("water"))&&new Bank(grid,com.oz_coden.mtno.Medium.FLUID).waterSource);
    }
    String reserve(CraftingRecipe recipe,int count,Grid grid,Machine assembler,Bank bank){
        State s=solve(recipe,count);
        if(s==null){
            OrderHelp.materials(menu,level,recipe,count,stock,buckets,false);
            if(stalled!=null&&stalled.parent!=null){
                var slot=stalled.layout.get(stalled.next);
                slot.choices.stream().filter(i->!stalled.path.contains(i)).findFirst().ifPresent(i->
                        menu.diagnostics.add(OrderHelp.text("path",OrderHelp.name(stalled.output),OrderHelp.name(i))));
            }
            return limited?"complex":"missing";
        }
        Order order=new Order(grid.controllers.get(0),worker.kind().ticks*s.crafts);
        for(var e:s.used.entrySet()){
            int n=e.getValue();
            if(bank.take(keys.get(e.getKey()),n)!=n)return "missing";
            Order.add(order.inputs,new ItemStack(e.getKey(),n));
        }
        for(var stack:s.results)Order.add(order.products,stack);
        s.extra.forEach((item,n)->{if(n>0)Order.add(order.products,new ItemStack(item,n));});
        long space=order.products.stream().mapToLong(ItemStack::getCount).sum()-bank.free();
        if(space>0){menu.diagnostics.add(OrderHelp.text("space",space));return "full";}
        if(!buckets.reserve(Items.WATER_BUCKET,s.water,order)||!buckets.reserve(Items.LAVA_BUCKET,s.lava,order))return "lowFluid";
        bank.commit();buckets.commit();assembler.start(order);menu.lastCrafts=s.crafts;
        return "ordered";
    }
}
