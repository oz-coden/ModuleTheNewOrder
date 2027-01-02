package com.oz_coden.mtno.forge;

import com.oz_coden.mtno.Medium;

import java.util.*;
import com.oz_coden.mtno.forge.Radio.Site;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import com.oz_coden.mtno.ProductionPlan;
import com.oz_coden.mtno.ProductionPlan.*;
import com.oz_coden.mtno.forge.Processes.Rule;

/** The controller stores intent. Only workers own work in progress.
 * Never persist inventory snapshots, references to loaded chunks or forecasts. */
final class FactoryControl {
    static final int MAX_GOALS=256,MAX_ROWS=1024;
    private record Goal(long target,int priority,boolean paused){}
    private record Station(Machine m,int row,Rule rule){
        boolean busy(){return row<0?m.link.busy():m.rack.working(row);}
        int copies(){return row<0?m.grade.copies():m.rack.copies(row);}
        State state(){
            if(row<0&&m.hasOrder())return State.BUSY;
            if(row<0?m.trace.blocked():m.rack.trace(row).blocked())return State.FULL;
            if(row>=0&&m.rack.stopped(row))return State.PAUSED;
            if(!m.link.allowed())return State.SIGNAL;
            if(!busy())return State.READY;
            if(row<0?m.link.waiting():m.rack.awaiting(row))return State.FULL;
            return m.waitingPower()?State.POWER:State.RUNNING;
        }
        void assign(int n,Site pos){
            if(row<0)m.link.assign(rule,n,pos);else m.rack.assign(row,rule,n,pos);
        }
    }
    private final Node node;
    private final Map<Item,Goal> goals=new LinkedHashMap<>();
    private final Map<Item,Result<Item>> results=new HashMap<>();
    private int revision=java.util.concurrent.ThreadLocalRandom.current().nextInt(1,Integer.MAX_VALUE);
    private long next;
    FactoryControl(Node node){this.node=node;}

    // Ten one-second buckets. Measured quantities are deliveries and withdrawals,
    // including intermediates. Admission estimates are never counted as production.
    private static final class Sample {
        final long second;
        final Map<Item,Long> made=new HashMap<>(),used=new HashMap<>();
        double power;
        Sample(long second){this.second=second;}
    }
    private final Sample[] samples=new Sample[10];
    private Sample sample(){
        long second=node.getLevel().getGameTime()/20;
        int i=Math.floorMod(second,10);
        if(samples[i]==null||samples[i].second!=second)samples[i]=new Sample(second);
        return samples[i];
    }
    void delivered(Item item,long amount){sample().made.merge(item,amount,Long::sum);}
    void save(CompoundTag root){
        ListTag list=new ListTag();
        goals.forEach((item,goal)->{
            CompoundTag row=new CompoundTag();
            row.putString("Item",ForgeAccess.id(item).toString());
            row.putLong("Target",goal.target);row.putInt("Priority",goal.priority);row.putBoolean("Paused",goal.paused);
            list.add(row);
        });
        root.put("FactoryGoals",list);
    }
    void load(CompoundTag root){
        goals.clear();results.clear();next=0;revision++;
        Arrays.fill(samples,null);
        for(Tag t:root.getList("FactoryGoals",Tag.TAG_COMPOUND)){
            CompoundTag row=(CompoundTag)t;
            var id=ResourceLocation.tryParse(row.getString("Item"));
            Item item=id==null?null:ForgeAccess.item(id);
            long n=row.getLong("Target");
            if(item!=null&&item!=Items.AIR&&n>0&&goals.size()<MAX_GOALS)
                goals.put(item,new Goal(n,Math.max(0,Math.min(2,row.getInt("Priority"))),row.getBoolean("Paused")));
        }
    }
    int revision(){return revision;}
    String edit(Grid grid,Item item,int action,String value){
        var old=goals.get(item);
        if(old==null&&action!=TerminalMenu.GOAL)return "changed";
        switch(action){
            case TerminalMenu.GOAL -> {
                if(old==null){
                    if(goals.size()>=MAX_GOALS)return "limit";
                    if(!new View(grid).sources.containsKey(item))return "changed";
                }
                long n;
                try{n=Long.parseLong(value);}catch(NumberFormatException e){return "amount";}
                if(n<=0)return "amount";
                goals.put(item,new Goal(n,old==null?1:old.priority,old!=null&&old.paused));
            }
            case TerminalMenu.PRIORITY -> goals.put(item,new Goal(old.target,(old.priority+1)%3,old.paused));
            case TerminalMenu.PAUSE -> goals.put(item,new Goal(old.target,old.priority,!old.paused));
            case TerminalMenu.DELETE -> goals.remove(item);
            default -> {return "changed";}
        }
        revision++;next=0;results.clear();node.setChanged();return "saved";
    }

    private final class View {
        final Grid grid;
        final Map<Item,List<Station>> sources=new LinkedHashMap<>();
        final Map<Item,Long> pending=new HashMap<>();
        final Map<Item,State> waits=new HashMap<>();
        final Map<Machine,Boolean> connected=new IdentityHashMap<>();
        int running,total;
        long reserved;
        View(Grid grid){
            this.grid=grid;
            grid.workers.sort(Comparator.comparing(Machine::getBlockPos));
            for(Machine m:grid.workers){
                boolean managed=m.link.managed();
                if(m.rack==null){
                    long n=m.link.queued(Site.of(node));
                    if(n>0)reserve(m.link.queuedProduct(),n);
                    if(managed)register(new Station(m,-1,m.link.configured()),n);
                }else if(managed){
                    for(int i=0;i<m.rack.capacity();i++){
                        Rule r=m.rack.rule(i);
                        long n=m.rack.queued(i,Site.of(node));
                        if(n>0)reserve(m.rack.queuedProduct(i),n);
                        register(new Station(m,i,r),n);
                    }
                }
            }
        }
        private void reserve(ItemStack product,long count){
            reserved=plus(reserved,count);
            if(plain(product))pending.merge(product.getItem(),count,FactoryControl::plus);
        }
        private void register(Station station,long n){
            if(station.rule==null||!plain(station.rule.product()))return;
            Item item=station.rule.product().getItem();
            sources.computeIfAbsent(item,k->new ArrayList<>()).add(station);
            total++;
            if(station.busy()){
                running++;
                State s=n==0?State.NETWORK:station.state();
                if(s!=State.RUNNING)waits.put(item,s);
            }
        }
        boolean connected(Machine m){
            return connected.computeIfAbsent(m,grid::exclusive);
        }
    }
    private static long plus(long a,long b){return Long.MAX_VALUE-a<b?Long.MAX_VALUE:a+b;}
    private static boolean plain(ItemStack stack){
        return Bank.allowed(stack)&&!stack.hasTag()&&!stack.serializeNBT().contains("ForgeCaps");
    }
    private static CompoundTag key(Item item){return Bank.key(new ItemStack(item));}

    private final class Pass implements Dispatch<Item> {
        final View view;
        final Bank bank;
        final Map<Item,Recipe<Item>> recipes=new HashMap<>();
        final Map<Item,Long> stock=new HashMap<>();
        final Set<Item> inputs=new HashSet<>();
        int margin;
        Pass(Grid grid){
            view=new View(grid);bank=new Bank(grid,Medium.ITEM);
            for(var pair:view.sources.entrySet()){
                var stations=pair.getValue();
                // Prefer an available route, then fewer missing inputs. Parallel
                // providers must agree about both ingredients and yield.
                stations.sort(Comparator.comparingInt((Station s)->s.state()==State.READY?0:1)
                        .thenComparingLong(s->s.rule.cost().entrySet().stream()
                                .filter(e->bank.count(key(e.getKey()))<e.getValue()).count())
                        .thenComparingInt(s->s.rule.cost().size()));
                Rule r=stations.get(0).rule;
                inputs.addAll(r.cost().keySet());
                recipes.put(pair.getKey(),new Recipe<>(r.cost(),r.product().getCount()));
                int extra=r.product().getCount()-r.cost().values().stream().mapToInt(Integer::intValue).sum();
                margin+=Math.max(0,extra);
            }
            for(Item item:inputs)stock.put(item,bank.count(key(item)));
            for(Item item:goals.keySet())stock.putIfAbsent(item,bank.count(key(item)));
        }
        @Override public Started start(Item item,int requested,boolean intermediate){
            var recipe=recipes.get(item);
            int started=0;
            State state=State.BUSY;
            for(Station s:view.sources.get(item)){
                if(started==requested)break;
                if(!recipe.inputs().equals(s.rule.cost())||recipe.yieldSize()!=s.rule.product().getCount())continue;
                if(s.state()!=State.READY){state=s.state();continue;}
                if(!view.connected(s.m)){state=State.NETWORK;continue;}
                int n=Math.min(requested-started,s.copies());
                int unit=recipe.yieldSize(),net=unit;
                for(var entry:recipe.inputs().entrySet()){
                    var key=key(entry.getKey());
                    n=(int)Math.min(n,bank.count(key)/entry.getValue());
                    if(bank.reusable(key,(long)n*entry.getValue()))net-=entry.getValue();
                }
                long free=Math.max(0,bank.free()-view.reserved);
                if(net>0){
                    // Leave room for downstream expanding recipes. Limit upstream
                    // bursts so another ingredient can still enter a small cell.
                    if(intermediate){
                        int extra=unit-recipe.inputs().values().stream().mapToInt(Integer::intValue).sum();
                        free=Math.max(0,free-Math.max(0,margin-Math.max(0,extra)));
                        long cap=Math.max(64,Bank.bounded(bank.capacity())/Math.max(2,inputs.size()));
                        long held=plus(bank.count(key(item)),view.pending.getOrDefault(item,0L));
                        n=(int)Math.min(n,Math.max(0,cap-held)/unit);
                    }
                    n=(int)Math.min(n,free/net);
                }
                if(n==0){state=State.FULL;continue;}
                Grade grade=s.row<0?s.m.grade:Grade.of(s.m.rack.device(s.row));
                n=Treatment.admit(s.m,s.rule,grade,n,true);
                if(n==0){state=State.MISSING;continue;}
                for(var entry:recipe.inputs().entrySet()){
                    long take=(long)n*entry.getValue();
                    bank.take(key(entry.getKey()),take);sample().used.merge(entry.getKey(),take,Long::sum);
                }
                s.assign(n,Site.of(node));
                view.reserve(s.rule.product(),(long)n*unit);
                started+=n;
            }
            return new Started(started,state);
        }
        void run(){
            var plan=new ProductionPlan<>(recipes,stock,view.pending,this);
            results.clear();
            var ordered=new ArrayList<>(goals.entrySet());
            ordered.sort(Comparator.comparingInt(e->-e.getValue().priority));
            for(var entry:ordered){
                var goal=entry.getValue();Item item=entry.getKey();
                if(goal.paused)continue;
                results.put(item,plan.request(item,goal.target));
            }
            bank.commit();
        }
    }
    void tick(long time){
        if(goals.isEmpty()||time<next)return;
        next=time+10;
        if(goals.values().stream().allMatch(Goal::paused))return;
        Grid g=Grid.find(node.getLevel(),node.getBlockPos());
        if(!g.valid()||g.controller!=node)return;
        for(var machine:g.workers)if(machine.link.managed()){
            sample().power+=machine.managedSpent;machine.managedSpent=0;
        }
        new Pass(g).run();
    }
    TerminalPackets.Board board(int window,Grid grid,Bank bank){
        View v=new View(grid);
        var rows=new ArrayList<TerminalPackets.FactoryRow>();
        var items=new LinkedHashSet<>(goals.keySet());
        items.addAll(v.sources.keySet());
        Map<Item,Long> made=new HashMap<>(),used=new HashMap<>();
        long second=node.getLevel().getGameTime()/20;
        double power=0;
        for(var s:samples)if(s!=null&&s.second>second-10&&s.second<=second){
            s.made.forEach((k,n)->made.merge(k,n,Long::sum));
            s.used.forEach((k,n)->used.merge(k,n,Long::sum));power+=s.power;
        }
        for(var item:items){
            if(rows.size()==MAX_ROWS)break;
            var goal=goals.get(item);
            long stock=bank.count(key(item)),pending=v.pending.getOrDefault(item,0L);
            var result=results.get(item);
            var providers=v.sources.getOrDefault(item,List.of());
            State state=result==null?State.READY:result.state();
            Item reason=result==null?item:result.item();
            if(goal==null)state=providers.isEmpty()?State.MISSING:providers.get(0).state();
            else if(goal.paused)state=State.PAUSED;
            else if(stock>=goal.target)state=State.READY;
            else if(providers.isEmpty())state=State.MISSING;
            else if(state==State.READY)state=State.WAITING;
            if(state==State.RUNNING||state==State.WAITING)state=v.waits.getOrDefault(reason,state);
            if(state==State.RUNNING&&pending>0&&providers.isEmpty())state=State.NETWORK;
            rows.add(new TerminalPackets.FactoryRow(item,stock,pending,goal==null?0:goal.target,
                    goal==null?1:goal.priority,goal!=null&&goal.paused,state,reason,providers.size(),
                    made.getOrDefault(item,0L),used.getOrDefault(item,0L)));
        }
        return new TerminalPackets.Board(window,revision,Math.round(power/200),v.running,v.total,rows);
    }
}
