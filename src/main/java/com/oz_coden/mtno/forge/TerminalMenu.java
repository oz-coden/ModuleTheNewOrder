package com.oz_coden.mtno.forge;

import com.oz_coden.mtno.Medium;

import java.util.*;
import java.math.BigInteger;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.RecipeType;
import static com.oz_coden.mtno.forge.TerminalPackets.*;

public final class TerminalMenu extends AbstractContainerMenu {
    public static final int STACK=1,ONE=2,DEPOSIT=3,CRAFT=4,BATCH=5,HEAT=6,XP_IN=7,XP_OUT=8;
    public static final int WATCH=9,CLOSE_BOARD=10,GOAL=11,PRIORITY=12,PAUSE=13,DELETE=14;
    public static final int FILL_BUCKET=15,UNIFY=16;
    public static final int PLACE_RECIPE=17,PLACE_MAX=18,UPGRADE=46;
    public static final int CAP_DOWN=24,CAP_UP=25,CAP_DOWN_FAST=26,CAP_UP_FAST=27;
    public static final int QUOTE=19,CONFIRM=20,JOBS=21,CANCEL_JOB=22,CLOSE_JOBS=23;
    final JobDesk desk=new JobDesk(this);
    static net.minecraft.network.chat.Component jobText(String key,Object... args){
        return net.minecraft.network.chat.Component.translatable("gui.mtno.jobs."+key,args);
    }
    public int quoteToken(){return desk.view==null?0:desk.view.token();}
    public int queueSize(){return desk.board.jobs().size();}
    public String jobId(int i){return desk.board.jobs().get(i).id().toString();}
    public int jobDone(int i){return desk.board.jobs().get(i).done();}
    public String jobStatus(int i){return desk.board.jobs().get(i).status();}
    private final Container upgrade;
    boolean hideUpgrade,orderPage,factoryPage,showGrid;
    private final CraftingContainer matrix=new TransientCraftingContainer(this,3,3);
    private final ResultContainer result=new ResultContainer();
    boolean hideBench;
    boolean hasBench(){return upgrade.getItem(0).is(MTNO.item("workbench_upgrade"));}
    private boolean activeBench(){return hasBench()&&!hideBench;}
    private boolean canUseBench(Player p){return activeBench()&&stillValid(p)&&!p.isSpectator();}
    Board board;
    private Node watched;
    private boolean watching,forceBoard;
    private long nextBoard;
    public int factoryRevision(){return board.revision();}
    public String factoryState(net.minecraft.world.item.Item item){
        return board.rows().stream().filter(r->r.item()==item).map(r->r.state().name()).findFirst().orElse("");
    }
    private void updateBoard(Grid g,Bank items,ServerPlayer server){
        var old=board;
        var controller=g.valid()?g.controller:null;
        boolean replaced=watched!=controller;
        watched=controller;
        board=watched==null?Board.empty(containerId):watched.factory.board(containerId,g,items);
        if(server!=null&&(forceBoard||replaced||!old.equals(board)))send(server,board);
        forceBoard=false;
        nextBoard=owner.level().getGameTime()+10;
    }
    final List<Row> rows=new ArrayList<>();
    List<FluidRow> fluids=List.of();
    boolean infiniteWater;
    BigInteger[] stats=emptyStats();
    int revision;
    final List<net.minecraft.network.chat.Component> diagnostics=new ArrayList<>();
    public List<net.minecraft.network.chat.Component> orderDetails(){return List.copyOf(diagnostics);}
    int lastCrafts;
    public int plannedCrafts(){return lastCrafts;}
    private final Node node;
    private final net.minecraft.world.InteractionHand remote;
    private final ItemStack handset;
    private final Player owner;
    private List<CompoundTag> keys=List.of();
    private Map<CompoundTag,BigInteger> previous;
    private long nextScan;
    TerminalMenu(int id,Inventory inv,Node node){this(id,inv,node,null);}
    TerminalMenu(int id,Inventory inv,Node node,net.minecraft.world.InteractionHand remote){
        super(MTNO.TERMINAL_MENU.get(),id);
        this.node=node;board=Board.empty(id);
        owner=inv.player;this.remote=remote;
        handset=remote==null?ItemStack.EMPTY:owner.getItemInHand(remote);
        for(int i=0;i<27;i++)addSlot(new Slot(inv,i+9,8+i%9*18,132+i/9*18));
        for(int i=0;i<9;i++)addSlot(new Slot(inv,i,8+i*18,190));
        upgrade=node==null?new net.minecraft.world.SimpleContainer(1):node.upgrade;
        for(int i=0;i<9;i++)addSlot(new Slot(matrix,i,183+i%3*18,57+i/3*18){
            @Override public boolean isActive(){return activeBench();}
            @Override public boolean mayPlace(ItemStack stack){return activeBench();}
            @Override public boolean mayPickup(Player p){return canUseBench(p);}
        });
        addSlot(new ResultSlot(owner,matrix,result,0,263,75){
            @Override public boolean isActive(){return activeBench();}
            @Override public boolean mayPickup(Player p){return canUseBench(p)&&super.mayPickup(p);}
        });
        addSlot(new Slot(upgrade,0,272,192){
            @Override public boolean isActive(){return !hideUpgrade;}
            @Override public int getMaxStackSize(){return 1;}
            @Override public boolean mayPlace(ItemStack s){
                return s.is(MTNO.item("workbench_upgrade"))&&!s.hasTag()&&!s.serializeNBT().contains("ForgeCaps");
            }
            @Override public boolean mayPickup(Player p){return stillValid(p)&&!p.isSpectator();}
        });
    }
    @Override public void slotsChanged(Container inventory){
        if(inventory!=matrix||owner.level().isClientSide||!hasBench())return;
        var world=owner.level();
        var recipe=world.getRecipeManager().getRecipeFor(RecipeType.CRAFTING,matrix,world);
        ItemStack output=ItemStack.EMPTY;
        if(owner instanceof ServerPlayer server&&recipe.isPresent()&&result.setRecipeUsed(world,server,recipe.get())){
            var made=recipe.get().assemble(matrix,world.registryAccess());
            if(made.isItemEnabled(world.enabledFeatures()))output=made;
        }
        result.setItem(0,output);
    }
    @Override public boolean canTakeItemForPickAll(ItemStack stack,Slot slot){
        return slot.container!=result&&slot.container!=upgrade&&super.canTakeItemForPickAll(stack,slot);
    }
    @Override public void removed(Player p){
        super.removed(p);
        if(!p.level().isClientSide)clearContainer(p,matrix);
    }
    @Override public boolean stillValid(Player p){
        if(remote!=null){
            if(owner!=p||p.isSpectator()||!p.isAlive()||p.getItemInHand(remote)!=handset||
                    !handset.is(MTNO.item("wireless_terminal")))return false;
            var link=WirelessTerminal.link(handset);
            return link!=null&&link.resolve(p.level())==node;
        }
        return owner==p&&(node==null?p.level().isClientSide:Container.stillValidBlockEntity(node,p));
    }
    private Grid grid(){return Grid.find(node.getLevel(),node.getBlockPos());}
    @Override public void broadcastChanges(){
        if(node!=null&&!hasBench()){
            result.setItem(0,ItemStack.EMPTY);
            if(!matrix.isEmpty())clearContainer(owner,matrix);
        }
        super.broadcastChanges();
        if(node==null||!(owner instanceof ServerPlayer server)||!stillValid(server))return;
        long time=owner.level().getGameTime();
        if(time<nextScan)return;
        nextScan=time+5;
        refresh(server);
    }
    public int stockRevision(){return revision;}
    private void refresh(ServerPlayer server){
        Grid g=grid();
        if(desk.watching){
            var last=desk.board;desk.update(g);
            if(!desk.board.equals(last))send(server,desk.board);
        }
        BigInteger[] values=emptyStats();
        values[0]=BigInteger.valueOf(g.controllers.size());values[1]=BigInteger.valueOf(g.drives.size());
        values[2]=BigInteger.valueOf(g.assemblers.stream().filter(Machine::available).filter(g::exclusive).count());
        values[3]=BigInteger.valueOf(g.assemblers.size());
        Bank items=new Bank(g,Medium.ITEM);
        if(watching&&(forceBoard||owner.level().getGameTime()>=nextBoard))updateBoard(g,items,server);
        var types=new TreeMap<ResourceLocation,BigInteger>();
        boolean infinite=false;
        for(var type:Medium.values()){
            Bank b=type==Medium.ITEM?items:new Bank(g,type);
            values[13+type.ordinal()]=BigInteger.valueOf(g.valid()?g.controller.limit(type):100);
            values[4+type.ordinal()*2]=b.used();
            values[5+type.ordinal()*2]=b.capacity();
            if(type==Medium.FLUID){
                var contents=b.totals();
                values[12]=contents.getOrDefault(Bank.xp(),BigInteger.ZERO);
                infinite=b.waterSource;
                if(infinite)types.put(new ResourceLocation("minecraft","water"),BigInteger.ZERO);
                contents.forEach((key,amount)->{
                    var id=ResourceLocation.tryParse(key.getString("FluidName"));
                    if(id!=null)types.merge(id,amount,BigInteger::add);
                });
            }
        }
        var list=types.entrySet().stream().map(e->new FluidRow(e.getKey(),e.getValue())).toList();
        if(previous==null||!Arrays.equals(stats,values)||infiniteWater!=infinite||!list.equals(fluids)){
            stats=values;fluids=list;infiniteWater=infinite;
            send(server,new Stats(containerId,values,fluids,infiniteWater));
        }
        Map<CompoundTag,BigInteger> totals=items.totals();
        if(totals.equals(previous))return;
        // Counts change much more frequently than row identities. Keep indices
        // stable for open menus and avoid resending every item's NBT on each tick.
        if(previous!=null&&previous.keySet().equals(totals.keySet())){
            var updates=new ArrayList<Change>();
            for(int i=0;i<keys.size();i++){
                var key=keys.get(i);
                if(!previous.get(key).equals(totals.get(key)))updates.add(new Change(i,totals.get(key)));
                if(updates.size()==256){
                    send(server,new Counts(containerId,revision,updates));updates=new ArrayList<>();
                }
            }
            if(!updates.isEmpty())send(server,new Counts(containerId,revision,updates));
            previous=totals;
            return;
        }
        previous=totals;
        keys=new ArrayList<>(totals.keySet());
        revision++;
        List<Row> page=new ArrayList<>();
        boolean reset=true;
        for(var key:keys){
            page.add(new Row(ItemStack.of(key),totals.get(key)));
            if(page.size()==32){
                send(server,new Page(containerId,revision,reset,page));reset=false;page=new ArrayList<>();
            }
        }
        if(!page.isEmpty()||reset)send(server,new Page(containerId,revision,reset,page));
    }
    private int deposit(ItemStack stack){
        if(!Bank.allowed(stack))return 0;
        Bank b=new Bank(grid(),Medium.ITEM);
        int n=b.put(Bank.key(stack),stack.getCount());
        if(n>0)b.commit();
        return n;
    }
    @Override public ItemStack quickMoveStack(Player p,int index){
        if(node==null||p.isSpectator()||!stillValid(p)||index<0||index>=slots.size())return ItemStack.EMPTY;
        Slot slot=slots.get(index);
        ItemStack stack=slot.getItem();
        ItemStack copy=stack.copy();
        if(index==UPGRADE){
            if(!slot.mayPickup(p)||stack.isEmpty()||!moveItemStackTo(stack,0,36,true))return ItemStack.EMPTY;
            slot.setByPlayer(ItemStack.EMPTY);slot.onTake(p,copy);return copy;
        }
        if(index<36&&!hasBench()&&getSlot(UPGRADE).mayPlace(stack)){
            getSlot(UPGRADE).setByPlayer(stack.split(1));slot.setChanged();return copy;
        }
        if(index>=36){
            if(!canUseBench(p)||stack.isEmpty())return ItemStack.EMPTY;
            if(index==45){
                int room=0;
                for(int i=0;i<36;i++){
                    var other=slots.get(i).getItem();
                    if(other.isEmpty())room+=stack.getMaxStackSize();
                    else if(ItemStack.isSameItemSameTags(stack,other))room+=stack.getMaxStackSize()-other.getCount();
                }
                if(room<stack.getCount())return ItemStack.EMPTY;
            }
            if(!moveItemStackTo(stack,0,36,true))return ItemStack.EMPTY;
            if(index==45)slot.onQuickCraft(stack,copy);
            if(stack.isEmpty())slot.setByPlayer(ItemStack.EMPTY);else slot.setChanged();
            slot.onTake(p,stack);
            return copy;
        }
        int n=deposit(stack);
        if(n==0)return ItemStack.EMPTY;
        stack.shrink(n);
        if(stack.isEmpty())slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(p,stack);
        nextScan=0;
        return copy;
    }
    void act(ServerPlayer p,Action a){
        String feedback=execute(p,a.kind(),a.index(),a.revision(),a.recipe());
        if(a.kind()>=QUOTE&&a.kind()<=CLOSE_JOBS){
            if(desk.view!=null&&(a.kind()==QUOTE||a.kind()==CONFIRM))send(p,desk.view);
            if(desk.watching)send(p,desk.board);
        }
        if(feedback!=null)send(p,new Notice(containerId,feedback,lastCrafts,a.recipe(),orderDetails()));
        broadcastChanges();
    }
    public String execute(Player p,int kind,int index,int expectedRevision,String recipe){
        lastCrafts=0;diagnostics.clear();
        if(node==null||p.level().isClientSide||!stillValid(p)||p.isSpectator())return "network";
        // An action can arrive during the initial five-tick polling interval.
        // The next broadcast must include the new inventory and factory view.
        nextScan=0;
        var a=new Action(containerId,expectedRevision,kind,index,recipe);
        Grid g=grid();
        if(kind>=QUOTE&&kind<=CLOSE_JOBS)return desk.action(p,g,kind,index,recipe);
        if(kind>=CAP_DOWN&&kind<=CAP_UP_FAST){
            if(!g.valid()||index<0||index>=Medium.values().length)return "network";
            int delta=(kind==CAP_DOWN||kind==CAP_DOWN_FAST?-1:1)*(kind>=CAP_DOWN_FAST?25:5);
            g.controller.adjustLimit(Medium.values()[index],delta);
            return null;
        }
        if(kind==CLOSE_BOARD){watching=false;watched=null;return null;}
        if(kind==WATCH){
            watching=true;forceBoard=true;
            if(!(p instanceof ServerPlayer player)||player.containerMenu!=this)updateBoard(g,new Bank(g,Medium.ITEM),null);
            return null;
        }
        if(kind==PLACE_RECIPE||kind==PLACE_MAX){
            if(!canUseBench(p)||!getCarried().isEmpty())return "bench";
            var id=ResourceLocation.tryParse(recipe);
            if(id==null||!(owner.level().getRecipeManager().byKey(id).orElse(null)
                    instanceof net.minecraft.world.item.crafting.CraftingRecipe r)||!Order.supported(r))return "recipe";
            return new BenchTransfer(this,matrix,p,g).place(r,kind==PLACE_MAX);
        }
        if(!g.valid())return "network";
        if(kind>=GOAL&&kind<=DELETE){
            forceBoard=true;
            if(!watching||watched!=g.controller||expectedRevision!=watched.factory.revision()||
                    index<0)return "changed";
            var item=net.minecraft.world.item.Item.byId(index);
            if(board.rows().stream().noneMatch(r->r.item()==item))return "changed";
            String answer=watched.factory.edit(g,item,kind,recipe);
            if(!(p instanceof ServerPlayer player)||player.containerMenu!=this)updateBoard(g,new Bank(g,Medium.ITEM),null);
            return answer;
        }
        switch(a.kind()){
            case FILL_BUCKET -> {
                boolean water=a.recipe().equals("minecraft:water");
                if(!water&&!a.recipe().equals("minecraft:lava"))return "bucket";
                var carried=getCarried();
                boolean hand=!carried.isEmpty();
                if(hand&&(!carried.is(Items.BUCKET)||carried.getCount()!=1||carried.hasTag()
                        ||carried.serializeNBT().contains("ForgeCaps")))return "bucket";
                var liquid=new BucketSupply(g);
                if(!liquid.reserve(water?Items.WATER_BUCKET:Items.LAVA_BUCKET,1,null))return "lowFluid";
                if(!hand){
                    Bank items=new Bank(g,Medium.ITEM);
                    if(items.take(Bank.key(new ItemStack(Items.BUCKET)),1)!=1)return "bucket";
                    items.commit();
                }
                liquid.commit();
                setCarried(new ItemStack(water?Items.WATER_BUCKET:Items.LAVA_BUCKET));
            }
            case UNIFY -> {
                if(a.revision()!=revision||index<0||index>=keys.size())return "changed";
                var key=keys.get(index);
                ItemStack stack=ItemStack.of(key);
                if(stack.isEmpty())return "changed";
                var target=MaterialTags.canonical(stack);
                if(stack.is(target))return "same";
                Bank b=new Bank(g,Medium.ITEM);
                int n=b.take(key,stack.getMaxStackSize());
                if(n==0||b.put(Bank.key(new ItemStack(target)),n)!=n)return "changed";
                b.commit();
                return "unified";
            }
            case ONE,STACK -> {
                if(a.revision()!=revision||a.index()<0||a.index()>=keys.size())return "changed";
                CompoundTag key=keys.get(a.index());
                ItemStack item=ItemStack.of(key);
                if(item.isEmpty())return "changed";
                Bank b=new Bank(g,Medium.ITEM);
                int amount=b.take(key,a.kind()==ONE?1:item.getMaxStackSize());
                if(amount==0)return "changed";
                item.setCount(amount);
                // Inventory.add may discard overflow in creative. Insert explicitly.
                Inventory inv=p.getInventory();
                for(int pass=0;pass<2;pass++)for(int i=0;i<36&&!item.isEmpty();i++){
                    ItemStack current=inv.getItem(i);
                    if(pass==0&&!current.isEmpty()&&ItemStack.isSameItemSameTags(item,current)){
                        int n=Math.min(item.getCount(),current.getMaxStackSize()-current.getCount());
                        if(n>0){current.grow(n);item.shrink(n);}
                    }else if(pass==1&&current.isEmpty())inv.setItem(i,item.split(item.getCount()));
                }
                if(item.getCount()==amount)return "inventory";
                if(!item.isEmpty()){b=new Bank(g,Medium.ITEM);b.take(key,amount-item.getCount());}
                b.commit();inv.setChanged();
            }
            case DEPOSIT -> {
                ItemStack held=getCarried();
                int n=deposit(held);
                if(n==0)return "full";
                held.shrink(n);
                if(held.isEmpty())setCarried(ItemStack.EMPTY);
            }
            case CRAFT,BATCH -> {
                var id=ResourceLocation.tryParse(a.recipe());
                if(id==null)return "recipe";
                return Order.request(g,p.level(),this,id,a.kind()==BATCH?8:1);
            }
            case HEAT -> {return "heat";} // retired action, reject old requests
            case XP_IN,XP_OUT -> {
                Bank b=new Bank(g,Medium.FLUID);
                if(a.kind()==XP_IN){
                    if(p.experienceLevel<=0&&Math.round(p.experienceProgress*p.getXpNeededForNextLevel())<1)
                        return "xp";
                    if(b.put(Bank.xp(),100)!=100)return "full";
                    b.commit();p.giveExperiencePoints(-1);
                }else{
                    if(b.take(Bank.xp(),100)!=100)return "xp";
                    b.commit();p.giveExperiencePoints(1);
                }
            }
            default -> {return null;}
        }
        return null;
    }
}
