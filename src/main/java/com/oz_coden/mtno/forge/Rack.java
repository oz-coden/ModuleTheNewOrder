package com.oz_coden.mtno.forge;

import com.oz_coden.mtno.Kind;
import com.oz_coden.mtno.Medium;
import com.oz_coden.mtno.BufferLimit;

import java.math.BigInteger;
import java.util.*;
import com.oz_coden.mtno.Factory.Work;
import com.oz_coden.mtno.Tuning;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.*;
import net.minecraft.world.*;
import net.minecraft.world.item.*;
import com.oz_coden.mtno.forge.Processes.Rule;

/** One L1 block schedules four independent recipes. The slots contain items,
 * never block entities or simulated levels. Only the shared bank trades with
 * the three input ports and one result port on the containing machine. */
final class Rack extends SimpleContainer {
    static final int LANES=RackControls.ROWS, BASE=12, DATA=126, BUFFER=65, END=89;
    static final int NEXT=RackControls.NEXT,PREV=RackControls.PREV,ROUTE=RackControls.ROUTE,PAUSE=25,RECOVER=26,CANCEL=27;
    private static final Work ZERO=new Work(BigInteger.ZERO,BigInteger.ONE);
    private static final List<Item> FURNACE=List.of(Items.RAW_IRON,Items.RAW_COPPER,Items.RAW_GOLD,
            Items.SAND,Items.COBBLESTONE,Items.OAK_LOG,Items.POTATO);
    static final int SWITCH=40, RUN=41, AUTO=45, LOCK=49;
    final SimpleContainer cores=new SimpleContainer(LANES){
        @Override public int getMaxStackSize(){return 1;}
        @Override public void setChanged(){super.setChanged();Rack.this.setChanged();}
    };
    final SimpleContainer cards=new SimpleContainer(8){
        @Override public int getMaxStackSize(){return 8;}
        @Override public void setChanged(){super.setChanged();Rack.this.setChanged();}
    };
    private final Machine owner;
    private final Lane[] lanes=new Lane[LANES];
    private boolean changed=true,paused,blocked;
    private int route,exportCursor;
    private int lastOut=-1,lastIn=-1;
    private boolean lastPower;
    private double power;
    private final class Lane {
        Kind kind;
        Grade grade=Grade.BASIC;
        int count=1;
        final int row;
        boolean disabled,fixed,locked,liquid;
        int active;
        final BufferLimit limit=new BufferLimit();
        long remaining,local;
        Radio.Site target;
        final Byproducts trace=new Byproducts(owner);
        final FluidWork fluid=new FluidWork(owner);
        boolean service(){return kind!=null&&(kind.fluidProcess()||kind==Kind.HEATER);}
        double request;
        Lane(int row){this.row=row;}
        Tuning.Drive serviceDrive(int batch,double share){
            count=batch;var d=drive(share);active=d.active();return d;
        }
        Tuning.Drive drive(double fraction){
            var speed=cards.getItem(row*2);
            var eco=cards.getItem(row*2+1);
            return Tuning.select(grade.tier(),speed.getCount(),Upgrade.tier(speed),eco.getCount(),Upgrade.tier(eco),
                    kind.power,count,!fixed,fraction);
        }
        Rule rule;
        int selection;
        Item sample;
        Work work;
        final List<ItemStack> held=new ArrayList<>();
        ItemStack product=ItemStack.EMPTY;
        float xp;
        int duration(){return kind==Kind.GROWER?Growth.ticks(cores.getItem(row)):kind.ticks;}
        boolean busy(){return work!=null;}
        boolean complete(){return busy()&&!work.less(new Work(BigInteger.valueOf(duration()),BigInteger.ONE));}
        void clear(){
            remaining=local=0;target=null;
            held.clear();product=ItemStack.EMPTY;work=null;xp=0;
        }
    }
    Rack(Machine owner){
        super(BASE+1);
        this.owner=owner;
        for(int i=0;i<4;i++)lanes[i]=new Lane(i);
        // The built-in buffer retains 4,096 SU and is never removable.
        setItem(BASE,new ItemStack(MTNO.item("t3_item_cell")));
    }
    static Kind kindOf(ItemStack s){
        if(s.getItem() instanceof BlockItem b&&b.getBlock() instanceof MachineBlock m
                &&m.kind!=Kind.MODULE&&!m.kind.source()&&!Packed.has(s))return m.kind;
        return null;
    }
    static boolean fits(int i,ItemStack s){
        if(i<4)return kindOf(s)!=null;
        return s.getItem() instanceof CellItem c&&c.accepts(Medium.ITEM);
    }
    @Override public void setChanged(){
        super.setChanged();
        changed=true;
        if(owner!=null)owner.setChanged();
    }
    @Override public int getMaxStackSize(){return 1;}
    private List<Item> furnaceInputs(){
        var items=new ArrayList<Item>();
        for(String key:List.of("iron_dust","copper_dust","gold_dust"))items.add(MTNO.item(key));
        items.addAll(FURNACE);
        return items;
    }
    private void select(Lane l){
        l.rule=null;
        if(l.kind==null)return;
        if(l.kind==Kind.GROWER){l.rule=Growth.rule(cores.getItem(l.row));return;}
        if(l.kind==Kind.SMELTER){
            if(owner.getLevel()==null)return;
            var options=furnaceInputs();
            int n=Math.floorMod(l.selection,options.size());
            Item input=l.sample==null?options.get(n):l.sample;
            l.rule=Processes.smelting(owner.getLevel(),new ItemStack(input));
        }else{
            List<Rule> options=Processes.choices(l.kind);
            if(!options.isEmpty())l.rule=options.get(Math.floorMod(l.selection,options.size()));
        }
    }
    private void sync(){
        for(int i=0;i<4;i++){
            var l=lanes[i];
            Kind kind=kindOf(getItem(i));
            l.grade=Grade.of(getItem(i));
            if(kind!=l.kind&&!l.busy()){
                l.fluid.reset();l.liquid=false;l.kind=kind;l.sample=null;l.selection=0;l.locked=false;
                if(kind!=null&&kind!=Kind.SMELTER&&kind!=Kind.MELTER){
                    var options=Processes.choices(kind);
                    for(int j=0;j<options.size();j++){
                        var r=options.get(j);
                        if(r.cost().containsKey(Items.RAW_IRON)||r.cost().containsKey(Items.IRON_INGOT)
                                ||r.cost().containsKey(MTNO.item("iron_plate"))||r.product().is(MTNO.item("basic_circuit"))){
                            l.selection=j;break;
                        }
                    }
                }
                select(l);
            }
            if(l.kind==Kind.GROWER){
                var next=Growth.rule(cores.getItem(i));
                if(l.rule!=next){
                    if(l.busy())l.clear();
                    l.rule=next;
                }
            }
        }
    }
    boolean accepts(ItemStack s){
        if(!Processes.usable(s)||s.serializeNBT().contains("ForgeCaps"))return false;
        sync();
        return ingredient(s.getItem())||ingredient(MaterialTags.canonical(s));
    }
    private boolean ingredient(Item item){
        for(var l:lanes)if(l.rule!=null&&l.rule.cost().containsKey(item))return true;
        return false;
    }
    private boolean loop(Item output,Item current,int visited){
        for(int i=0;i<4;i++){
            Rule r=lanes[i].rule;
            if(r==null||(visited&(1<<i))!=0||!r.product().is(current))continue;
            for(Item item:r.cost().keySet())
                if(item==output||loop(output,item,visited|(1<<i)))return true;
        }
        return false;
    }
    private boolean cyclic(){
        for(var l:lanes)if(l.rule!=null){
            Item item=l.rule.product().getItem();
            if(loop(item,item,0))return true;
        }
        return false;
    }
    Rule rule(int slot){sync();return lanes[slot].rule;}
    boolean hasJobs(){
        for(var l:lanes)if(l.busy())return true;
        return false;
    }
    boolean toggleLiquid(int row){
        sync();var l=lanes[row];
        if(l.kind!=Kind.MELTER||l.busy()||l.locked||owner.link.managed()||l.rule==null||l.rule.mode()==2)return false;
        l.liquid=!l.liquid;setChanged();return true;
    }
    boolean canManage(){
        for(var l:lanes)if(l.liquid)return false;
        return !hasJobs()&&owner.isEmpty()&&new Bank(this,Medium.ITEM).used().signum()==0;
    }
    boolean stopped(int row){return paused||lanes[row].disabled;}
    int copies(int row){return lanes[row].grade.copies();}
    Byproducts trace(int row){return lanes[row].trace;}
    void flushTraces(){
        for(var l:lanes)if(l.trace.blocked()){l.trace.flush();changed=true;}
    }
    boolean working(int row){return lanes[row].busy();}
    boolean awaiting(int row){return lanes[row].complete();}
    long queued(int row,Radio.Site pos){
        var l=lanes[row];
        return l.busy()&&pos.equals(l.target)?l.remaining:0;
    }
    ItemStack queuedProduct(int row){return lanes[row].product;}
    void assign(int row,Rule r,int count,Radio.Site pos){
        var l=lanes[row];
        if(!owner.link.managed()||l.busy())throw new IllegalStateException();
        l.count=count;l.work=ZERO;l.product=r.product().copy();l.xp=r.experience();
        l.remaining=(long)count*l.product.getCount();l.local=0;l.target=pos;
        for(var e:r.cost().entrySet())l.held.add(new ItemStack(e.getKey(),e.getValue()));
        setChanged();
    }
    // A managed lane uses the controller's cells and the usual work counter.
    // A delivery belongs to the original address even if the cable is moved.
    private void managedDelivery(Lane l){
        scheduleRetry=true;
        var g=owner.storage();
        if(g==null||!g.controllers.get(0).equals(l.target))return;
        var dest=new Bank(g,Medium.ITEM);
        if(dest.put(Bank.key(l.product),l.remaining)!=l.remaining)return;
        dest.commit();g.controller.factory.delivered(l.product.getItem(),l.remaining);
        owner.award(l.xp*l.count);l.clear();owner.setChanged();
    }
    boolean supplyReady(int slot){
        return !paused&&!lanes[slot].disabled&&!cyclic();
    }
    long pendingOutput(ItemStack expected){
        long n=0;
        for(var l:lanes)if(l.busy()&&ItemStack.isSameItemSameTags(expected,l.product))
            n+=l.remaining;
        return n;
    }
    boolean busy(int slot){
        return slot<4&&(lanes[slot].trace.blocked()||lanes[slot].busy()||!cores.getItem(slot).isEmpty());
    }
    boolean coreLocked(int row){
        var l=lanes[row];
        return l.locked||l.busy()&&l.complete();
    }
    boolean button(int id,ItemStack sample){
        sync();
        if(id>=BUFFER&&id<END){
            var l=lanes[(id-BUFFER)%LANES];

            l.limit.adjust((id-BUFFER)/LANES);
        }else if(id>=RUN&&id<LOCK+LANES){
            var l=lanes[(id-RUN)%LANES];
            if(id<AUTO)l.disabled=!l.disabled;
            else if(id<LOCK)l.fixed=!l.fixed;
            else if(l.kind!=null)l.locked=!l.locked;
            else return false;
        }else if(RackControls.lane(id)>=0){
            var l=lanes[RackControls.lane(id)];
            if(l.kind==Kind.GROWER||l.busy()||l.locked||l.kind==null)return false;
            if(l.service()){
                if(!sample.isEmpty()||l.kind==Kind.HEATER)return false;
                if(id>=PREV||l.kind==Kind.ELECTROLYZER)l.fluid.nextCap();
                else {l.selection=1-(l.selection&1);l.fluid.reset();}
                setChanged();return true;
            }
            if(!sample.isEmpty()){
                if(!Processes.usable(sample))return false;
                if(l.kind==Kind.SMELTER){
                    if(Processes.smelting(owner.getLevel(),sample)==null)return false;
                    l.sample=sample.getItem();
                }else{
                    int match=Processes.sampleIndex(l.kind,sample.getItem());
                    if(match<0)return false;
                    l.selection=match;
                }
            }else{
                l.sample=null;
                l.selection+=id<PREV?1:-1;
            }
            select(l);
            if(l.rule==null||l.rule.mode()==2)l.liquid=false;
        }else if(id==ROUTE)route=(route+1)%6;
        else if(id==PAUSE)paused=!paused;
        else if(id==RECOVER){
            Bank b=new Bank(this,Medium.ITEM);
            if(b.used().signum()==0||!owner.getItem(Machine.OUT).isEmpty())return false;
            extract(b,b.totals().keySet().iterator().next());b.commit();
        }else if(id==CANCEL){
            paused=true;
            for(var l:lanes){if(l.busy())refund(l);l.fluid.reset();}
        }else return false;
        setChanged();return true;
    }
    private void extract(Bank bank,CompoundTag key){
        ItemStack item=ItemStack.of(key),out=owner.getItem(Machine.OUT);
        if(item.isEmpty()||(!out.isEmpty()&&!ItemStack.isSameItemSameTags(out,item)))return;
        int n=bank.take(key,item.getMaxStackSize()-out.getCount());
        if(n>0)owner.setItem(Machine.OUT,item.copyWithCount(n+out.getCount()));
    }
    private void export(Bank bank){
        int previous=owner.getItem(Machine.OUT).getCount();
        for(int offset=0;offset<LANES;offset++){
            int i=(exportCursor+offset)%LANES;
            Rule r=lanes[i].rule;
            int mode=lanes[i].limit.delivery;
            if(r==null||lanes[i].liquid||mode==2||mode==3)continue;
            if(mode!=4&&(route!=0?route!=i+1:ingredient(r.product().getItem())))continue;
            extract(bank,Bank.key(r.product()));
            if(owner.getItem(Machine.OUT).getCount()>previous){
                exportCursor=(i+1)%LANES;
                return;
            }
        }
    }
    // Reservations live in the four lanes. They're derived from actual work, never from a
    // persistent inventory pointer. A virtual batch may exceed a physical stack.
    private long reserved(Lane except,ItemStack product){
        long n=0;
        for(var l:lanes)if(l!=except&&l.busy()&&(product==null||ItemStack.isSameItemSameTags(product,l.product)))n+=l.local;
        return n;
    }
    private boolean hasServices;
    private boolean scheduleRetry;
    private long retryAt;
    private void updateCaps(Bank bank){
        int rows=0;
        for(var l:lanes)if(l.rule!=null||l.busy())rows++;
        for(var l:lanes)l.limit.update(Bank.bounded(bank.capacity()),rows);
    }
    private void snapshot(Bank b){
        for(var l:lanes){
            var product=l.busy()?l.product:l.rule==null?ItemStack.EMPTY:l.rule.product();
            l.limit.stored=product.isEmpty()?0:b.count(Bank.key(product));
        }
    }
    // Keep space for at least one expanding recipe of another stage. Its outputs
    // already on hand or reserved serve as the cushion until the next stage consumes them.
    private long headroom(Bank b,Lane except){
        long n=0;
        for(var l:lanes)if(l!=except&&l.rule!=null&&!l.busy()&&l.kind!=Kind.GROWER){
            var r=l.rule;
            int extra=r.product().getCount();
            for(int cost:r.cost().values())extra-=cost;
            if(extra>0&&b.count(Bank.key(r.product()))==0)n+=extra;
        }
        return n;
    }
    long inputSpace(Bank b){
        return BufferLimit.remaining(b.free(),reserved(null,null),headroom(b,null));
    }
    private void ingest(Bank bank){
        for(int i=0;i<3;i++){
            ItemStack input=owner.getItem(i);
            if(!input.isEmpty()&&accepts(input)){
                ItemStack accepted=ingredient(input.getItem())?input:new ItemStack(MaterialTags.canonical(input));
                long room=inputSpace(bank);
                for(var l:lanes)if(l.rule!=null&&ItemStack.isSameItemSameTags(accepted,l.rule.product()))
                    room=Math.min(room,BufferLimit.remaining(l.limit.ceiling,bank.count(Bank.key(accepted)),reserved(null,input)));
                // External inputs of a multi-ingredient recipe must not starve each other.
                for(var l:lanes)if(l.rule!=null)for(var e:l.rule.cost().entrySet()){
                    if(accepted.is(e.getKey()))continue;
                    long have=bank.count(Bank.key(new ItemStack(e.getKey())));
                    room-=Math.max(0,e.getValue()-have);
                }
                if(room<=0)continue;
                int n=bank.put(Bank.key(accepted),(int)Math.min(input.getCount(),room));
                if(n>0){input.shrink(n);owner.setChanged();}
            }
        }
    }
    private long quotaRoom(Lane l,Bank b,ItemStack product){
        if(l.limit.delivery==2)return 0;
        return BufferLimit.remaining(l.limit.ceiling,b.count(Bank.key(product)),reserved(l,product));
    }
    // Re-open the controller on every commit. In particular XP and power operations
    // can change available unified capacity between planning and completion.
    private long spill(Lane lane,ItemStack output,long wanted,boolean commit){
        if(wanted<=0||!lane.limit.spill||!Bank.allowed(output))return 0;
        scheduleRetry=true;
        Grid g=owner.storage();
        if(g==null)return 0;
        var pos=g.controllers.get(0);
        if(lane.target!=null&&!lane.target.equals(pos))return 0;
        Bank dest=new Bank(g,Medium.ITEM);
        long room=owner.link.spillRoom(g,dest,output);
        if(!commit){
            for(var l:lanes)if(l!=lane&&l.busy()&&pos.equals(l.target))
                room=Math.max(0,room-(l.remaining-l.local));
            if(room>0)lane.target=pos;
            return Math.min(wanted,room);
        }
        long moved=dest.put(Bank.key(output),Math.min(wanted,room));
        if(moved>0)dest.commit();
        return moved;
    }
    private void drainExcess(Bank bank){
        for(var l:lanes)if(l.limit.delivery==1&&l.rule!=null&&!l.disabled&&!paused){
            ItemStack out=l.rule.product();
            long cap=l.limit.ceiling;
            for(var other:lanes)if(other!=l&&other.rule!=null&&ItemStack.isSameItemSameTags(other.rule.product(),out))
                cap=Math.max(cap,other.limit.ceiling);
            var key=Bank.key(out);
            long n=bank.count(key)-cap;
            if(n>0){
                long moved=spill(l,out,n,true);
                if(moved>0)bank.take(key,moved);
                if(moved<n)l.limit.waiting=true;
            }
        }
    }
    private boolean start(Lane lane,Bank bank,boolean powered,int limit){
        if(lane.trace.blocked())return false;
        var rule=lane.rule;
        var cost=rule.cost();
        var out=rule.product();
        int unit=out.getCount(),count=limit;
        for(var e:cost.entrySet())count=(int)Math.min(count,bank.count(Bank.key(new ItemStack(e.getKey())))/e.getValue());
        if(count<=0)return false;
        if(lane.liquid){
            var b=Treatment.store(owner,Medium.FLUID);
            long mb=Foundry.volume(out);
            count=b==null?0:(int)Math.min(count,b.free()/mb);
            if(count<=0){lane.limit.waiting=true;scheduleRetry=true;return false;}
        }
        long room=quotaRoom(lane,bank,out);
        long free=BufferLimit.remaining(bank.free(),reserved(null,null),headroom(bank,lane));
        // Recovery cells are withdrawal-only and cannot contribute reusable space.
        int net=unit;
        for(var e:cost.entrySet())if(bank.reusable(Bank.key(new ItemStack(e.getKey())),(long)count*e.getValue()))
            net-=e.getValue();
        long local=Math.min(room,(long)unit*count);
        lane.target=null;
        long need=Math.max((long)count*unit-local,(long)count*net-free);
        long external=spill(lane,out,need,false);
        count=(int)Math.min(count,(local+external)/unit);
        if(net>0)count=(int)Math.min(count,(Math.min(free,(long)limit*unit)+external)/net);
        if(count<=0){lane.limit.waiting=true;lane.target=null;return false;}
        if(lane.liquid)lane.target=null;
        count=Treatment.admit(owner,rule,lane.grade,count,powered);
        if(count==0){lane.target=null;lane.limit.waiting=true;scheduleRetry=true;return false;}
        lane.count=count;
        if(!powered){lane.target=null;return true;}
        for(var e:cost.entrySet()){
            ItemStack stack=new ItemStack(e.getKey(),e.getValue());
            bank.take(Bank.key(stack),(long)stack.getCount()*count);lane.held.add(stack);
        }
        lane.remaining=(long)unit*count;
        // Use the same pre-withdrawal budget as the admission check. Taking the last
        // dust can activate the crusher's expansion margin. That margin must never
        // claim the slot just released by the smelter for its own ingot.
        long released=(long)(unit-net)*count;
        long budget=Math.min(free,lane.remaining)+released;
        lane.local=Math.min(lane.remaining,Math.min(local,budget));
        if(lane.local==lane.remaining)lane.target=null;
        lane.work=ZERO;lane.product=out.copy();lane.xp=rule.experience();
        owner.setChanged();
        return true;
    }
    private void deliver(Lane lane,Bank b){
        if(lane.liquid){
            var dest=Treatment.store(owner,Medium.FLUID);
            long mb=Foundry.volume(lane.product)*lane.count;
            if(dest==null||dest.put(Foundry.liquidKey(lane.product),mb)!=mb){
                scheduleRetry=true;lane.limit.waiting=true;return;
            }
            dest.commit();lane.clear();owner.setChanged();return;
        }
        if(owner.link.managed()){managedDelivery(lane);return;}
        long space=Math.max(0,b.free()-reserved(lane,null));
        // Only the unreserved portion of a delivery must yield to the expansion margin.
        space=Math.max(Math.min(space,lane.local),space-headroom(b,lane));
        long local=Math.min(lane.remaining,Math.min(space,quotaRoom(lane,b,lane.product)));
        if(local>0){
            long moved=b.put(Bank.key(lane.product),local);
            lane.remaining-=moved;lane.local=Math.max(0,lane.local-moved);
        }
        if(lane.remaining>0){
            lane.remaining-=spill(lane,lane.product,lane.remaining,true);
            lane.local=Math.min(lane.local,lane.remaining);
        }
        if(lane.remaining>0){
            lane.limit.waiting=true;owner.setChanged();return;
        }
        owner.award(lane.xp*lane.count);
        lane.clear();owner.setChanged();
    }
    // A running job needs only its rational progress counter until completion.
    // Re-evaluate shared stock on an actual inventory or scheduling event.
    double prepare(boolean powered){
        int out=owner.getItem(Machine.OUT).getCount();
        int in=owner.getItem(0).getCount()+owner.getItem(1).getCount()+owner.getItem(2).getCount();
        long now=owner.getLevel().getGameTime();
        if(owner.link.managed()&&!owner.link.allowed()){changed=true;return 0;}
        if(!changed&&!hasServices&&(!scheduleRetry||now<retryAt)&&out==lastOut&&lastPower==powered&&lastIn==in)return power;
        lastPower=powered;lastIn=in;
        scheduleRetry=false;retryAt=now+20;
        for(var l:lanes)l.limit.waiting=false;
        sync();
        blocked=cyclic();
        Bank bank=new Bank(this,Medium.ITEM);
        updateCaps(bank);
        boolean managed=owner.link.managed();
        if(!managed)drainExcess(bank);
        if(!managed)export(bank);
        for(var l:lanes)if(l.complete())deliver(l,bank);
        if(!managed)export(bank);
        if(!managed&&!paused&&!blocked&&in>0)ingest(bank);
        power=0;hasServices=false;
        for(var l:lanes){
            l.active=0;l.request=0;
            if(l.service()){
                hasServices=true;
                if(!paused&&!l.disabled&&!blocked){
                    l.request=l.fluid.prepare(l.kind,l.selection&1,l.grade,l::serviceDrive);
                    power+=l.request;
                }
                continue;
            }
            if(l.disabled)continue;
            if(!managed&&!l.busy()&&!paused&&!blocked&&l.rule!=null&&start(l,bank,powered,l.grade.copies())&&!powered)
                power+=l.drive(1).demand();
            if(l.busy()&&!l.complete())power+=l.drive(1).demand();
        }
        snapshot(bank);bank.commit();lastOut=owner.getItem(Machine.OUT).getCount();
        changed=false;
        return power;
    }
    void invalidate(){changed=true;}
    int idleState(){
        if(blocked)return 7;
        if(paused)return 8;
        for(var lane:lanes)if(lane.complete())return 2;
        return 0;
    }
    double step(double fraction){
        Bank bank=null;
        double spent=0;
        for(var l:lanes)if(l.service()&&l.request>0)spent+=l.fluid.step(fraction,l::serviceDrive);
        for(var l:lanes)if(!l.disabled&&l.busy()&&!l.complete()){
            var drive=l.drive(fraction);l.active=drive.active();
            Work remaining=drive.advance(1);
            int parallel=l.count;
            while(remaining.n().signum()>0){
                Work need=Tuning.difference(new Work(BigInteger.valueOf(l.duration()),BigInteger.ONE),l.work);
                Work delta=remaining.less(need)?remaining:need;
                spent+=Tuning.ticks(delta)*drive.cost()*l.count/parallel;
                l.work=l.work.add(delta);
                if(!l.complete())break;
                l.trace.finish(l.rule,l.count);
                remaining=Tuning.difference(remaining,delta);
                if(bank==null)bank=new Bank(this,Medium.ITEM);
                deliver(l,bank);
                if(owner.link.managed()||l.busy()||paused||blocked||remaining.n().signum()==0||!start(l,bank,true,parallel))break;
            }
        }
        if(bank!=null){if(!owner.link.managed())export(bank);snapshot(bank);bank.commit();changed=true;}
        owner.setChanged();return spent;
    }
    private void refundMany(ItemStack stack,int count){refundMany(owner,stack,count);}
    static void refundMany(Machine owner,ItemStack stack,int count){
        refundUnits(owner,stack,(long)count*stack.getCount());
    }
    static void recovery(Machine owner,String id,CompoundTag key,long n){
        drop(owner,recoveryCell(id,key,n));
    }
    static ItemStack recoveryCell(String id,CompoundTag key,long n){
        // A cancelled batch must fit in one drop even at C9. Recovery cells
        // refuse deposits, disappear when drained and cannot be crafted with.
        ItemStack cell=new ItemStack(MTNO.item(id));
        CompoundTag data=cell.getOrCreateTagElement("MTNO"),row=new CompoundTag();
        ListTag entries=new ListTag();
        row.put("Key",key);row.putLong("Amount",n);entries.add(row);
        data.put("Entries",entries);data.putLong("Used",n);data.putBoolean("Recovery",true);
        return cell;
    }
    static void refundUnits(Machine owner,ItemStack stack,long n){
        if(n>4096){recovery(owner,"t1_item_cell",Bank.key(stack),n);return;}
        for(;n>0;n-=stack.getMaxStackSize())drop(owner,stack.copyWithCount((int)Math.min(n,stack.getMaxStackSize())));
    }
    private void drop(ItemStack stack){drop(owner,stack);}
    private static void drop(Machine owner,ItemStack stack){
        var p=owner.getBlockPos();
        Containers.dropItemStack(owner.getLevel(),p.getX()+.5,p.getY()+.5,p.getZ()+.5,stack);
    }
    private void refund(Lane lane){
        if(lane.complete()){
            refundUnits(owner,lane.product,lane.remaining);owner.award(lane.xp*lane.count);
        }else{
            Treatment.refund(owner,lane.rule,lane.count);
            lane.held.forEach(s->refundMany(s,lane.count));
        }
        lane.clear();
    }
    void dismantle(){
        for(var l:lanes)l.trace.drop();
        for(var l:lanes)if(l.busy())refund(l);
        for(int i=0;i<LANES;i++)if(!cores.getItem(i).isEmpty())drop(cores.removeItemNoUpdate(i));
        for(int i=0;i<cards.getContainerSize();i++)if(!cards.getItem(i).isEmpty())drop(cards.removeItemNoUpdate(i));
        for(int i=0;i<BASE;i++)if(!getItem(i).isEmpty())drop(removeItemNoUpdate(i));
        new Bank(this,Medium.ITEM).totals().forEach((key,n)->{
            ItemStack s=ItemStack.of(key);
            for(long left=n.longValueExact();left>0;left-=s.getMaxStackSize())drop(s.copyWithCount((int)Math.min(left,s.getMaxStackSize())));
        });
        clearContent();
    }
    int data(int i){
        if(i==0)return route;
        if(i==1)return paused?1:0;
        if(i>=110){
            var l=lanes[(i-110)/4];
            return switch((i-110)%4){
                case 0->l.trace.mode();case 1->l.trace.icon();
                case 2->l.liquid?9:l.service()?l.fluid.cap()+4*(l.selection&1):l.rule!=null&&l.rule.mode()==2&&l.kind==Kind.MELTER?8:0;
                default->l.service()?l.fluid.state():l.limit.waiting?2:0;
            };
        }
        if(i>=58){
            int part=(i-58)%13;
            var l=lanes[(i-58)/13];
            if(part==0)return l.limit.flags();
            long n=part<=4?l.limit.ceiling:part<=8?l.limit.stored:l.remaining;
            return (int)(n >>> (16*((part-1)%4)))&65535;
        }
        if(i>=54){
            var l=lanes[i-54];
            return (l.disabled?1:0)|(l.fixed?2:0)|(l.locked?4:0)|(l.active<<3);
        }
        if(i>=46){
            long value=0;
            for(int j=4;j<=BASE;j++){
                ItemStack s=getItem(j);
                if(s.getItem() instanceof CellItem cell){
                    value+=cell.amount(s,Medium.ITEM).longValueExact();
                    if(i>=50)value+=cell.space(s).divide(CellItem.K).longValueExact();
                }
            }
            return (int)(value >>> (16*((i-46)%4)))&65535;
        }
        if(i==2||i==3)return 0;
        if(i==4){
            int cells=1;for(int j=4;j<BASE;j++)if(!getItem(j).isEmpty())cells++;
            return cells;
        }
        if(i==5)return blocked?1:0;
        var l=lanes[(i-6)/10];
        int k=(i-6)%10;
        if(l.service()&&k>=8)return k==8?l.fluid.progress():l.request>0?1:0;
        if(k==8)return !l.busy()?0:Math.min(1000,l.work.n().multiply(BigInteger.valueOf(1000))
                .divide(l.work.d().multiply(BigInteger.valueOf(l.duration()))).intValue());
        if(k==9)return l.busy()?1:0;
        if(l.rule==null)return 0;
        if(k==6)return Item.getId(l.rule.product().getItem());
        if(k==7)return l.rule.product().getCount();
        int offset=k/2;
        for(var e:l.rule.cost().entrySet())if(offset--==0)return k%2==0?Item.getId(e.getKey()):e.getValue();
        return 0;
    }
    CompoundTag save(){
        sync();
        CompoundTag t=new CompoundTag();
        var all=NonNullList.withSize(BASE+1,ItemStack.EMPTY);
        for(int i=0;i<=BASE;i++)all.set(i,getItem(i));
        ContainerHelper.saveAllItems(t,all);
        var seeds=NonNullList.withSize(LANES,ItemStack.EMPTY);
        for(int i=0;i<LANES;i++)seeds.set(i,cores.getItem(i));
        t.put("Cores",ContainerHelper.saveAllItems(new CompoundTag(),seeds));
        var upgrades=NonNullList.withSize(8,ItemStack.EMPTY);
        for(int i=0;i<8;i++)upgrades.set(i,cards.getItem(i));
        t.put("Cards",ContainerHelper.saveAllItems(new CompoundTag(),upgrades));
        t.putInt("Route",route);t.putBoolean("Paused",paused);
        for(int i=0;i<4;i++){
            Lane l=lanes[i];CompoundTag n=new CompoundTag();
            n.putBoolean("Disabled",l.disabled);n.putBoolean("Fixed",l.fixed);n.putBoolean("Locked",l.locked);
            n.putLong("Quota",l.limit.setting);n.putBoolean("Spill",l.limit.spill);n.putInt("Delivery",l.limit.delivery);
            n.putBoolean("Liquid",l.liquid);
            l.trace.save(n);if(l.service())l.fluid.save(n);
            n.putInt("Selection",l.selection);
            if(l.sample!=null)n.put("Sample",new ItemStack(l.sample).serializeNBT());
            if(l.busy()){
                n.putLong("Remaining",l.remaining);n.putLong("Reserved",l.local);
                if(l.target!=null)l.target.save(n,"SpillTo");
                n.putInt("Parallel",l.count);n.putString("N",l.work.n().toString());n.putString("D",l.work.d().toString());
                n.put("Output",l.product.serializeNBT());n.putFloat("Xp",l.xp);
                var held=new ListTag();for(var s:l.held)held.add(s.serializeNBT());n.put("Held",held);
            }
            t.put("Lane"+i,n);
        }
        return t;
    }
    void load(CompoundTag t){
        if(t.isEmpty())return;
        var all=NonNullList.withSize(BASE+1,ItemStack.EMPTY);
        ContainerHelper.loadAllItems(t,all);
        for(int i=0;i<=BASE;i++)setItem(i,all.get(i));
        var seeds=NonNullList.withSize(LANES,ItemStack.EMPTY);
        ContainerHelper.loadAllItems(t.getCompound("Cores"),seeds);
        for(int i=0;i<LANES;i++)cores.setItem(i,seeds.get(i));
        var upgrades=NonNullList.withSize(8,ItemStack.EMPTY);
        ContainerHelper.loadAllItems(t.getCompound("Cards"),upgrades);
        for(int i=0;i<8;i++)cards.setItem(i,upgrades.get(i));
        route=t.getInt("Route");paused=t.getBoolean("Paused");
        for(int i=0;i<4;i++){
            var l=lanes[i];l.clear();l.kind=kindOf(getItem(i));l.grade=Grade.of(getItem(i));
            var n=t.getCompound("Lane"+i);l.selection=n.getInt("Selection");
            l.liquid=l.kind==Kind.MELTER&&n.getBoolean("Liquid");
            l.trace.load(n);l.fluid.load(n);
            l.limit.setting=Math.max(-1,Math.min(BufferLimit.MAX,n.getLong("Quota")));
            l.limit.route(n.contains("Delivery")?n.getInt("Delivery"):n.getBoolean("Spill")?1:0);
            l.disabled=n.getBoolean("Disabled");l.fixed=n.getBoolean("Fixed");l.locked=n.getBoolean("Locked");l.active=0;
            l.sample=n.contains("Sample")?ItemStack.of(n.getCompound("Sample")).getItem():null;
            select(l);
            if(n.contains("Output")&&l.kind!=null){
                l.count=Math.max(1,Math.min(l.grade.copies(),n.getInt("Parallel")));l.product=ItemStack.of(n.getCompound("Output"));l.xp=n.getFloat("Xp");
                long total=(long)l.count*l.product.getCount();
                l.remaining=n.contains("Remaining")?Math.max(0,Math.min(total,n.getLong("Remaining"))):total;
                l.local=n.contains("Reserved")?Math.max(0,Math.min(l.remaining,n.getLong("Reserved"))):l.remaining;
                if(n.contains("SpillTo"))l.target=Radio.Site.read(n,"SpillTo");
                l.work=new Work(new BigInteger(n.getString("N")),new BigInteger(n.getString("D")));
                for(Tag row:n.getList("Held",Tag.TAG_COMPOUND))l.held.add(ItemStack.of((CompoundTag)row));
            }
        }
        changed=true;
    }
    void refresh(){for(var l:lanes)select(l);changed=true;}
}
