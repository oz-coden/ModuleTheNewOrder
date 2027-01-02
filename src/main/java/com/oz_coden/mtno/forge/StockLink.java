package com.oz_coden.mtno.forge;

import com.oz_coden.mtno.Kind;
import com.oz_coden.mtno.Medium;

import java.util.*;
import com.oz_coden.mtno.forge.Radio.Site;
import net.minecraft.nbt.*;
import net.minecraft.world.item.*;
import com.oz_coden.mtno.forge.Processes.Rule;

/** Explicit opt-in stock work. A running batch owns its inputs, never an inventory reference. */
final class StockLink {
    static final int DATA=24,ORDER_ONLY=52,MANAGE=53,NEXT=54,PREV=55,MODE=56,SIGNAL=57,LESS=58,MORE=59,
            KEEP_LESS=60,KEEP_MORE=61,STEP=62,STEP_BACK=63,CANCEL=64;
    private static final Item[] FURNACE={Items.SAND,Items.RAW_IRON,Items.RAW_COPPER,Items.RAW_GOLD,Items.COBBLESTONE,Items.POTATO,Items.OAK_LOG};
    private final Machine owner;
    private int selection,mode,signal,state,digit;
    private long target,keep;
    private Item sample;
    private Rule display;
    private Site source;
    private int count;
    private ItemStack product=ItemStack.EMPTY;
    private float xp;
    private final List<ItemStack> inputs=new ArrayList<>();
    private boolean done;
    private long retry;
    private Site watching;
    private long revision;
    StockLink(Machine owner){this.owner=owner;}
    static final int ORDERS=6;
    boolean orders(){return mode==ORDERS;}
    boolean managed(){return mode==5;}
    boolean direct(){return mode==1||busy()||managed()&&owner.rack==null;}
    boolean allowed(){return gate();}
    Rule configured(){return recipe();}
    long queued(Site pos){return busy()&&pos.equals(source)?(long)count*product.getCount():0;}
    ItemStack queuedProduct(){return product;}
    void assign(Rule r,int n,Site pos){
        if(!managed()||busy())throw new IllegalStateException();
        for(var e:r.cost().entrySet())inputs.add(new ItemStack(e.getKey(),e.getValue()));
        count=n;product=r.product().copy();xp=r.experience();source=pos;state=8;retry=0;
        owner.resetLink();
    }
    boolean enabled(){return mode!=0||busy();}
    boolean busy(){return count>0;}
    boolean waiting(){return done;}
    int batch(){return count;}
    private Rule recipe(){
        Kind kind=owner.kind();
        if(kind==Kind.GROWER)return Growth.rule(owner.getItem(0));
        if(kind==Kind.MODULE)return owner.rack.rule(Math.floorMod(selection,owner.rack.capacity()));
        if(kind==Kind.SMELTER)return Processes.smelting(owner.getLevel(),new ItemStack(
                sample!=null?sample:FURNACE[Math.floorMod(selection,FURNACE.length)]));
        var rules=Processes.choices(kind);
        return rules.isEmpty()?null:rules.get(Math.floorMod(selection,rules.size()));
    }
    private static final Item[] SOLID={Items.COAL,Items.CHARCOAL,Items.COAL_BLOCK,Items.LAVA_BUCKET,Items.OAK_LOG};
    private static final Item[] CROPS={Items.WHEAT,Items.CARROT,Items.POTATO,Items.SUGAR_CANE,Items.ROTTEN_FLESH,Items.WHEAT_SEEDS};
    ItemStack sampleFuel(){
        var choices=owner.kind()==Kind.FIRE?SOLID:CROPS;
        return new ItemStack(sample!=null?sample:choices[Math.floorMod(selection,choices.length)]);
    }
    /** No prefetch. A simulation and a later commit each re-resolve the live bank. */
    long request(Medium medium,CompoundTag key,long wanted,boolean commit){
        if(mode!=2&&mode!=4)return 0;
        if(!gate()){state=6;return 0;}
        Grid g=medium==Medium.ITEM?owner.storage():Utility.connection(owner.getLevel(),owner.getBlockPos(),medium);
        if(g==null){state=2;return 0;}
        Bank b=new Bank(g,medium);
        long n=Math.min(wanted,Math.max(0,b.count(key)-keep));
        state=n>0?1:4;
        if(commit&&n>0){
            if(b.take(key,n)!=n)return 0;
            b.commit();
        }
        return n;
    }
    private boolean select(int delta,ItemStack stack){
        if(owner.kind().source()){
            if(!owner.kind().burn())return false;
            if(stack.isEmpty()){selection+=delta;sample=null;return true;}
            if(stack.hasTag()||Power.fuel(owner.kind(),stack)<=0)return false;
            sample=stack.getItem();return true;
        }
        if(busy()||owner.kind()==Kind.GROWER)return false;
        if(owner.rack!=null){selection=Math.floorMod(selection+delta,owner.rack.capacity());return true;}
        if(stack.isEmpty()){selection+=delta;sample=null;return true;}
        if(!Processes.usable(stack)||stack.getItem() instanceof CellItem)return false;
        if(owner.kind()==Kind.SMELTER){
            if(Processes.smelting(owner.getLevel(),stack)==null)return false;
            sample=stack.getItem();return true;
        }
        int match=Processes.sampleIndex(owner.kind(),stack.getItem());
        if(match<0)return false;
        selection=match;return true;
    }
    boolean button(int id,ItemStack stack){
        if(orders()&&id!=MODE&&id!=SIGNAL&&id!=CANCEL&&id!=MANAGE&&id!=ORDER_ONLY)return false;
        if(owner.kind()==Kind.MELTER&&id==MODE){
            if(busy()||!owner.linkIdle()||owner.foundry.amount()>0)return false;
            mode=mode==0?1:mode==1?5:0;
            display=null;retry=0;state=0;owner.setChanged();return true;
        }
        if(owner.kind()==Kind.MELTER&&id==MANAGE&&owner.foundry.amount()>0)return false;
        if(owner.kind().source()&&(!owner.kind().fueled()||id==MANAGE||id==MORE||id==LESS))return false;
        long step=1;for(int i=0;i<digit;i++)step*=10;
        switch(id){
            case NEXT,PREV -> {if(!select(id==NEXT?1:-1,stack))return false;}
            case ORDER_ONLY -> {
                if(!ProcessOrder.supports(owner.kind())||busy()||!owner.linkIdle()||owner.rack!=null&&!owner.rack.canManage())return false;
                mode=orders()?0:ORDERS;
            }
            case MANAGE -> {
                if(managed())return true;
                if(busy()||owner.rack!=null&&!owner.rack.canManage())return false;
                if(owner.kind()==Kind.GROWER)owner.resetGrowth();
                else if(!owner.linkIdle())return false;
                mode=5;
            }
            case MODE -> {
                if(owner.kind().fueled()){
                    mode=mode==0?2:mode==2&&owner.kind().slots()>0?4:0;
                    break;
                }
                if(owner.kind()==Kind.GROWER){
                    if(waiting()||managed()&&busy())return false;
                    owner.resetGrowth();
                    mode=mode==0?1:mode==1?3:mode==3?5:0;
                    break;
                }
                if(busy()||owner.hasOrder())return false;
                int next=(mode+1)%(ProcessOrder.supports(owner.kind())?7:6);
                if((next==5||next==ORDERS)&&(!owner.linkIdle()||owner.rack!=null&&!owner.rack.canManage()))return false;
                if(managed()&&owner.rack!=null&&owner.rack.hasJobs())return false;
                if(next==1&&(owner.rack!=null||!owner.linkIdle()))next=2;
                mode=next;
            }
            case SIGNAL -> signal=(signal+1)%3;
            case LESS -> target=Math.max(0,target-step);
            case MORE -> target=add(target,step);
            case KEEP_LESS -> keep=Math.max(0,keep-step);
            case KEEP_MORE -> keep=add(keep,step);
            case STEP,STEP_BACK -> digit=Math.floorMod(digit+(id==STEP?1:-1),19);
            case CANCEL -> {if(managed()&&owner.rack!=null&&owner.rack.hasJobs())return false;if(busy()){cancel();owner.resetLink();}mode=0;}
            default -> {return false;}
        }
        display=null;retry=0;state=0;if(owner.rack!=null)owner.rack.invalidate();owner.setChanged();return true;
    }
    private static long add(long n,long step){return n>Long.MAX_VALUE-step?Long.MAX_VALUE:n+step;}
    private boolean gate(){
        return signal==0||owner.getLevel().hasNeighborSignal(owner.getBlockPos())==(signal==1);
    }
    private boolean due(){
        if(!gate()){state=6;retry=0;return false;}
        var w=owner.getLevel();
        if(w.getGameTime()>=retry)return true;
        Node node=watching==null?null:watching.node(w);
        return node!=null&&node.revision!=revision;
    }
    private Grid network(){
        Grid g=owner.storage();
        watching=g==null?null:g.controllers.get(0);
        retry=owner.getLevel().getGameTime()+20;
        if(watching==null){state=2;return null;}
        revision=g.controller.revision;
        return g;
    }
    private static boolean cyclic(Grid grid,Machine start,Rule rule){
        var graph=new HashMap<Item,Set<Item>>();
        for(Machine m:grid.workers){
            if(!m.link.enabled()||m.link.orders()||m.link.mode==3)continue;
            for(int row=0;row<(m.rack==null?1:m.rack.capacity());row++){
                Rule r=m.rack!=null?m.rack.rule(row):m==start?rule:m.link.recipe();
                if(r==null)continue;
                for(var in:r.cost().keySet())graph.computeIfAbsent(in,k->new HashSet<>()).add(r.product().getItem());
            }
        }
        var seen=new HashSet<Item>();
        var queue=new ArrayDeque<Item>();queue.add(rule.product().getItem());
        while(!queue.isEmpty()){
            Item next=queue.remove();
            if(rule.cost().containsKey(next))return true;
            if(seen.add(next))queue.addAll(graph.getOrDefault(next,Set.of()));
        }
        return false;
    }
    private long room(Grid g,Bank b,ItemStack out){
        if(target==0)return Long.MAX_VALUE;
        long left=target-b.count(Bank.key(out));
        for(Machine m:g.workers){
            if(left<=0)break;
            StockLink other=m.link;
            if(other.busy()&&g.controllers.get(0).equals(other.source)&&ItemStack.isSameItemSameTags(out,other.product))
                left-=(long)other.count*other.product.getCount();
        }
        return Math.max(0,left);
    }
    long spillRoom(Grid g,Bank b,ItemStack out){
        if(mode>=3)return gate()?Math.min(b.free(),room(g,b,out)):0;
        return b.free();
    }
    private static CompoundTag key(Item item){return Bank.key(new ItemStack(item));}
    private static long net(Rule r){return r.product().getCount()-r.cost().values().stream().mapToLong(Integer::longValue).sum();}
    // Called first for the power estimate, then immediately with reserve=true.
    int plan(boolean reserve,int max){
        if(busy()){
            if(done){if(due())deliver();return 0;}
            if(!gate()){state=6;return 0;}
            state=8;return count;
        }
        if(managed()){state=0;return 0;}
        if(!due())return 0;
        Rule r=recipe();
        if(r==null||!Bank.allowed(r.product())){state=9;return 0;}
        Grid g=network();
        if(g==null)return 0;
        if(!r.cost().isEmpty()&&cyclic(g,owner,r)){state=7;return 0;}
        Bank b=new Bank(g,Medium.ITEM);
        long n=Math.min(max,room(g,b,r.product())/r.product().getCount());
        if(n==0){state=3;return 0;}
        for(var e:r.cost().entrySet()){
            long spare=Math.max(0,b.count(key(e.getKey()))-keep);
            n=Math.min(n,spare/e.getValue());
        }
        if(n==0){state=4;return 0;}
        if(net(r)>0)n=Math.min(n,b.free()/net(r));
        if(n==0){state=5;return 0;}
        n=Treatment.admit(owner,r,owner.grade,(int)n,false);
        if(n==0){state=4;return 0;}
        state=1;retry=0;
        if(!reserve)return (int)n;
        for(var e:r.cost().entrySet()){
            long need=n*e.getValue();
            if(b.take(key(e.getKey()),need)!=need)return 0;
        }
        if(b.free()<n*r.product().getCount()){state=5;return 0;}
        if(!Treatment.reserveExact(owner,r,owner.grade,(int)n))return 0;
        b.commit();
        for(var e:r.cost().entrySet())inputs.add(new ItemStack(e.getKey(),e.getValue()));
        count=(int)n;product=r.product().copy();xp=r.experience();source=watching;state=8;
        owner.setChanged();return count;
    }
    void complete(){
        if(owner.kind()==Kind.CENTRIFUGE)owner.trace.finish(recipe(),count);
        done=true;inputs.clear();owner.setChanged();
        owner.award(xp*count);xp=0;deliver();
    }
    private void deliver(){
        Grid g=network();
        if(g==null||!source.equals(watching)){state=2;return;}
        Bank b=new Bank(g,Medium.ITEM);
        long n=(long)product.getCount()*count;
        if(b.put(Bank.key(product),n)!=n){state=5;return;}
        b.commit();if(managed())g.controller.factory.delivered(product.getItem(),n);clear();owner.resetLink();owner.setChanged();
    }
    private void clear(){
        inputs.clear();count=0;done=false;source=null;product=ItemStack.EMPTY;xp=0;retry=0;state=0;
    }
    void cancel(){
        if(!busy())return;
        if(done)Rack.refundMany(owner,product,count);
        else{
            if(owner.kind().refining()||owner.kind()==Kind.MELTER)Treatment.refund(owner,recipe(),count);
            for(ItemStack stack:inputs)Rack.refundMany(owner,stack,count);
        }
        clear();
    }
    // Stage whole recipes. Do not withdraw a partial set of ingredients, fill a
    // stopped module, or repeatedly queue the same work before the first output.
    private boolean supply(Grid g,Bank bank,Rule rule){
        int slots=owner.kind().slots();
        for(int i=0;i<slots;i++)if(!owner.getItem(i).isEmpty()){state=1;return false;}
        Rack rack=owner.rack;
        if(rack!=null&&!rack.supplyReady(Math.floorMod(selection,owner.rack.capacity()))){state=0;return false;}
        var out=rule.product();
        long room=room(g,bank,out);
        Bank local=rack==null?null:new Bank(rack,Medium.ITEM);
        if(target!=0){
            room=Math.max(0,room-owner.pendingOutput(out));
            if(local!=null)room=Math.max(0,room-rack.pendingOutput(out)-local.count(Bank.key(out)));
        }
        long batches=Math.min(64,room/out.getCount());
        if(batches==0){state=3;return false;}
        int slot=0,total=0;
        for(var e:rule.cost().entrySet()){
            ItemStack unit=new ItemStack(e.getKey());
            if(slot>=slots||!owner.canPlaceItem(slot++,unit)){state=10;return false;}
            if(local!=null&&local.count(key(e.getKey()))>=e.getValue()){state=1;return false;}
            long spare=Math.max(0,bank.count(key(e.getKey()))-keep);
            batches=Math.min(batches,Math.min(unit.getMaxStackSize(),spare)/e.getValue());
            total+=e.getValue();
        }
        if(batches==0){state=4;return false;}
        if(total==0)return false;
        if(local!=null)batches=Math.min(batches,rack.inputSpace(local)/total);
        if(batches==0){state=5;return false;}
        slot=0;
        for(var e:rule.cost().entrySet()){
            int n=(int)batches*e.getValue();
            bank.take(key(e.getKey()),n);
            owner.setItem(slot++,new ItemStack(e.getKey(),n));
        }
        return true;
    }
    /** With no stock target, feed all external arguments, including mixed
     * recipes that already have some ingredients in their private bank. */
    private boolean feedModule(Grid g,Bank bank){
        var rack=owner.rack;
        for(int i=0;i<3;i++)if(!owner.getItem(i).isEmpty())return false;
        var local=new Bank(rack,Medium.ITEM);
        long space=rack.inputSpace(local);
        int slot=0;
        var selected=new HashSet<Item>();
        for(int j=0;j<rack.capacity()&&slot<3&&space>0;j++){
            int row=Math.floorMod(selection+j,rack.capacity());
            var r=rack.rule(row);
            if(rack.stopped(row)||rack.working(row))continue;
            if(r!=null&&cyclic(g,owner,r)){state=7;continue;}
            var cost=r==null?rack.defaultFuel(row):r.cost();
            for(var e:cost.entrySet()){
                if(slot==3||space==0)break;
                var item=e.getKey();
                if(!selected.add(item)||!owner.canPlaceItem(slot,new ItemStack(item)))continue;
                long wanted=(long)e.getValue()*rack.copies(row)-local.count(key(item));
                if(wanted<=0)continue;
                int n=(int)Math.min(Math.min(space,wanted),Math.min(item.getMaxStackSize(),Math.max(0,bank.count(key(item))-keep)));
                if(n==0)continue;
                bank.take(key(item),n);
                owner.setItem(slot++,new ItemStack(item,n));
                space-=n;
            }
        }
        if(slot==0&&state!=7)state=4;
        return slot!=0;
    }
    /** Optional physical routing. Never scans arbitrary adjacent inventories. */
    void transfer(){
        if(owner.kind().source()){
            if(mode!=4||owner.getItem(Machine.OUT).isEmpty()||!due())return;
            Grid grid=network();if(grid==null)return;
            Bank bank=new Bank(grid,Medium.ITEM);
            var out=owner.getItem(Machine.OUT);
            int n=bank.put(Bank.key(out),out.getCount());
            if(n>0){owner.removeItem(Machine.OUT,n);bank.commit();state=1;retry=0;}
            else state=5;
            return;
        }
        if(mode<2||orders()||managed()||!due())return;
        Grid g=network();if(g==null)return;
        Bank b=new Bank(g,Medium.ITEM);
        boolean moved=false;
        if(mode>=3){
            var out=owner.getItem(Machine.OUT);
            if(Bank.allowed(out)){
                int n=b.put(Bank.key(out),(int)Math.min(out.getCount(),room(g,b,out)));
                if(n>0){owner.removeItem(Machine.OUT,n);moved=true;}
            }
        }
        if(mode!=3&&owner.rack!=null&&target==0)moved|=feedModule(g,b);
        else if(mode!=3){
            Rule r=recipe();
            if(r==null||!Bank.allowed(r.product()))state=9;
            else if(r.kind()==Kind.GROWER)state=1;
            else if(cyclic(g,owner,r))state=7;
            else if(owner.rack==null&&owner.mode!=r.mode())state=10;
            else moved|=supply(g,b,r);
        }else state=1;
        if(moved){b.commit();owner.setChanged();state=1;}
        retry=owner.getLevel().getGameTime()+5;
    }
    int data(int i){
        if(i==0)return mode;
        if(i==1)return orders()?(owner.hasOrder()?11:!gate()?6:12):state;
        if(i==2)return signal;
        if(i==3)return digit;
        if(i<12)return (int)((i<8?target:keep) >>> (16*(i%4)))&65535;
        if(i==20)return owner.rack==null?0:Math.floorMod(selection,owner.rack.capacity());
        if(i==22)return count&65535;
        if(i==23)return count>>>16;
        if(i==21)return busy()?done?2:1:0;
        if(owner.kind().source()){
            if(i==12&&owner.kind().burn())return Item.getId(sampleFuel().getItem());
            if(i==13&&owner.kind().burn())return 1;
            return 0;
        }
        if(orders())return 0;
        if(i==12||display==null)display=recipe();
        if(i==12&&display!=null&&display.kind()==Kind.GROWER){
            var core=owner.rack==null?owner.getItem(0):owner.rack.cores.getItem(Math.floorMod(selection,owner.rack.capacity()));
            return Item.getId(core.getItem());
        }
        if(i==13&&display!=null&&display.kind()==Kind.GROWER)return 1;
        if(display==null)return 0;
        int part=(i-12)/2;
        if(part==3)return i%2==0?Item.getId(display.product().getItem()):display.product().getCount();
        for(var e:display.cost().entrySet())if(part--==0)return i%2==0?Item.getId(e.getKey()):e.getValue();
        return 0;
    }
    CompoundTag save(){
        CompoundTag t=new CompoundTag();
        t.putInt("Mode",mode);t.putInt("Signal",signal);t.putInt("Select",selection);t.putInt("Digit",digit);
        t.putLong("Target",target);t.putLong("Keep",keep);
        if(sample!=null)t.put("Sample",new ItemStack(sample).serializeNBT());
        if(busy()){
            t.putInt("Count",count);t.putBoolean("Done",done);t.putFloat("Xp",xp);source.save(t,"Source");
            t.put("Product",product.serializeNBT());
            var held=new ListTag();for(var s:inputs)held.add(s.serializeNBT());t.put("Inputs",held);
        }
        return t;
    }
    void load(CompoundTag t){
        clear();display=null;
        mode=Math.floorMod(t.getInt("Mode"),ProcessOrder.supports(owner.kind())?7:6);signal=Math.floorMod(t.getInt("Signal"),3);
        digit=Math.floorMod(t.getInt("Digit"),19);selection=t.getInt("Select");
        keep=Math.max(0,t.getLong("Keep"));target=Math.max(0,t.getLong("Target"));
        sample=t.contains("Sample")?ItemStack.of(t.getCompound("Sample")).getItem():null;
        if(t.getInt("Count")>0){
            count=t.getInt("Count");done=t.getBoolean("Done");xp=t.getFloat("Xp");source=Site.read(t,"Source");
            product=ItemStack.of(t.getCompound("Product"));
            for(Tag row:t.getList("Inputs",10))inputs.add(ItemStack.of((CompoundTag)row));
        }
    }
}
