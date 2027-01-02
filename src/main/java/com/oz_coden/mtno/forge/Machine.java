package com.oz_coden.mtno.forge;

import com.oz_coden.mtno.Kind;
import com.oz_coden.mtno.Medium;

import java.math.BigInteger;
import java.util.*;
import com.oz_coden.mtno.Tuning;
import com.oz_coden.mtno.Factory.Work;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraftforge.common.capabilities.*;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.*;
import net.minecraftforge.items.wrapper.*;
import static java.math.BigInteger.*;

final class Machine extends BaseContainerBlockEntity implements WorldlyContainer {
    static final int OUT=3;

    private static final int[] NO={}, SINGLE={0}, ASSEMBLY={0,1,2}, OUTPUT_ONLY={OUT};
    private static final int[] SINGLE_BOTH={0,OUT}, ASSEMBLY_BOTH={0,1,2,OUT};
    static final int SPEED=10,EFF=11;
    static final int[] GRID_BOTH={0,1,2,4,5,6,7,8,9,OUT};
    Grade grade=Grade.BASIC;
    boolean refitting,packing;
    final Byproducts trace=new Byproducts(this);
    final FluidWork fluidJob;
    private Processes.Rule inFlight;
    private boolean physicalFoundry(){return foundry!=null&&!link.direct()&&!link.orders()&&order==null;}
    boolean fluidEnabled(){return mode!=(kind()==Kind.DISTILLER?2:1);}
    final Foundry foundry;
    private LazyOptional<Foundry> melt=LazyOptional.of(this::meltTank);
    private Foundry meltTank(){return foundry;}
    Tuning.Drive industrialDrive(int count,double fraction){
        batch=count;
        var drive=tune(fraction);
        active=drive.active();return drive;
    }
    final Power plant=new Power();
    private LazyOptional<Power.Intake> intake=LazyOptional.of(()->new Power.Intake(this));
    private int batch=1,active,limit=8,ecoLimit=8;
    private boolean manual;
    private double credit,heatCredit;
    private final NonNullList<ItemStack> returns=NonNullList.withSize(9,ItemStack.EMPTY);
    private int ports=ItemPorts.DEFAULT;
    private int nextOutput;
    private static final Direction[] SIDES=Direction.values();
    private static final Work NONE=new Work(ZERO,ONE);
    private final NonNullList<ItemStack> inventory;
    private final NonNullList<ItemStack> held=NonNullList.withSize(10,ItemStack.EMPTY);
    private ItemStack result=ItemStack.EMPTY;
    private Work progress=NONE;
    private long visited=Long.MIN_VALUE;
    private int supply,demand;
    int status;
    double managedSpent;
    boolean waitingPower(){return status==3;}
    private float pendingXp;
    // Micro-XP avoid cumulative rounding error in small smelting recipes.
    private long storedXp;
    private LazyOptional<XpOutlet> xpOutlet=LazyOptional.of(()->new XpOutlet(this));
    private Order order;
    int mode;
    final Rack rack;
    final StockLink link=new StockLink(this);

    Machine(BlockPos pos,BlockState state){
        super(MTNO.TYPE.get(),pos,state);
        grade=((MachineBlock)state.getBlock()).grade;
        inventory=NonNullList.withSize(kind()==Kind.MODULE?4:12,ItemStack.EMPTY);
        fluidJob=kind().fluidProcess()||kind()==Kind.HEATER?new FluidWork(this):null;
        foundry=kind().industrial()?new Foundry(this):null;
        rack=kind()==Kind.MODULE?new Rack(this):null;
    }
    @Override public void setLevel(Level world){
        super.setLevel(world);
        if(rack!=null)rack.refresh();
    }
    Kind kind(){return ((MachineBlock)getBlockState().getBlock()).kind;}
    @Override protected Component getDefaultName(){return getBlockState().getBlock().getName();}
    @Override protected AbstractContainerMenu createMenu(int id,Inventory inv){return new MachineMenu(id,inv,this,values);}
    @Override public int getContainerSize(){return inventory.size();}
    @Override public boolean isEmpty(){return inventory.stream().allMatch(ItemStack::isEmpty);}
    @Override public ItemStack getItem(int slot){return inventory.get(slot);}
    @Override public ItemStack removeItem(int slot,int count){
        ItemStack stack=ContainerHelper.removeItem(inventory,slot,count);
        if(!stack.isEmpty()){
            if(slot==0&&kind()==Kind.GROWER)resetGrowth();
            setChanged();
        }
        return stack;
    }
    @Override public ItemStack removeItemNoUpdate(int slot){return ContainerHelper.takeItem(inventory,slot);}
    @Override public void setItem(int slot,ItemStack stack){
        if(slot==0&&kind()==Kind.GROWER&&!ItemStack.isSameItemSameTags(inventory.get(0),stack))resetGrowth();
        inventory.set(slot,stack);if(rack!=null)rack.invalidate();setChanged();
    }
    @Override public boolean stillValid(Player p){return Container.stillValidBlockEntity(this,p);}
    @Override public void clearContent(){inventory.clear();setChanged();}
    private Direction front(){
        return getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING);
    }
    private int access(Direction side){
        if(side==null||kind()==Kind.GENERATOR)return ItemPorts.CLOSED;
        return ItemPorts.mode(ports,ItemPorts.Face.of(front(),side));
    }
    boolean configure(int button){
        if(kind()==Kind.GENERATOR)return false;
        int updated=ItemPorts.update(ports,button);
        if(updated==ports)return false;
        ports=updated;
        nextOutput=0;
        setChanged();
        return true;
    }
    @Override public int[] getSlotsForFace(Direction side){
        if(link.direct()||link.orders()||order!=null)return NO;
        if(kind()==Kind.GROWER)return (access(side)&ItemPorts.OUTPUT)!=0?OUTPUT_ONLY:NO;
        if(gridMode())return switch(access(side)){
            case ItemPorts.INPUT -> Assembly.INPUT;
            case ItemPorts.OUTPUT -> OUTPUT_ONLY;
            case ItemPorts.BOTH -> GRID_BOTH;
            default -> NO;
        };
        return switch(access(side)){
            case ItemPorts.INPUT -> kind().slots()==3?ASSEMBLY:SINGLE;
            case ItemPorts.OUTPUT -> OUTPUT_ONLY;
            case ItemPorts.BOTH -> kind().slots()==3?ASSEMBLY_BOTH:SINGLE_BOTH;
            default -> NO;
        };
    }
    @Override public boolean canPlaceItem(int slot,ItemStack stack){
        if(kind().source())return slot==0&&Power.fuel(kind(),stack)>0;
        if(order!=null||link.orders()||link.direct()||link.managed()||kind()==Kind.GROWER)return false;
        if(gridMode())return slot>=0&&slot<10&&slot!=OUT&&!(stack.getItem() instanceof CellItem);
        return slot>=0&&slot<kind().slots()&&(rack!=null?rack.accepts(stack):Processes.accepts(level,kind(),mode,stack));
    }
    @Override public boolean canPlaceItemThroughFace(int index,ItemStack stack,Direction side){
        return (access(side)&ItemPorts.INPUT)!=0&&canPlaceItem(index,stack);
    }
    @Override public boolean canTakeItemThroughFace(int index,ItemStack stack,Direction side){
        return index==OUT&&(access(side)&ItemPorts.OUTPUT)!=0;
    }
    // Vanilla hoppers also use Forge item capabilities. Expose only one face's
    // slots to each wrapper so an extractor cannot pull unprocessed ingredients.
    private LazyOptional<IItemHandlerModifiable>[] handlers=SidedInvWrapper.create(this,SIDES);
    @Override public <T> LazyOptional<T> getCapability(Capability<T> cap,Direction side){
        if(cap==ForgeCapabilities.FLUID_HANDLER&&!isRemoved()&&kind()==Kind.MELTER)return melt.cast();
        if(cap==ForgeCapabilities.FLUID_HANDLER&&!isRemoved()&&kind().tank())return intake.cast();
        if(cap==ForgeCapabilities.FLUID_HANDLER&&!isRemoved()&&(kind()==Kind.SMELTER||rack!=null))return xpOutlet.cast();
        if(cap==ForgeCapabilities.ITEM_HANDLER&&side!=null&&!isRemoved()){
            return handlers[side.ordinal()].cast();
        }
        return super.getCapability(cap,side);
    }
    @Override protected IItemHandler createUnSidedHandler(){
        return new InvWrapper(this){
            @Override public ItemStack extractItem(int slot,int amount,boolean simulate){
                return slot==OUT?super.extractItem(slot,amount,simulate):ItemStack.EMPTY;
            }
        };
    }
    @Override public void invalidateCaps(){
        super.invalidateCaps();melt.invalidate();xpOutlet.invalidate();intake.invalidate();
        for(var h:handlers)h.invalidate();
    }
    @Override public void reviveCaps(){
        super.reviveCaps();melt=LazyOptional.of(this::meltTank);intake=LazyOptional.of(()->new Power.Intake(this));xpOutlet=LazyOptional.of(()->new XpOutlet(this));
        handlers=SidedInvWrapper.create(this,SIDES);
    }
    private final ContainerData values=new ContainerData(){
        public int get(int index){
            return switch(index){
                case 0 -> kind().ordinal();
                case 1 -> order==null&&kind().fluidProcess()?fluidJob.progress():physicalFoundry()?foundry.progress():kind().source()?plant.level:kind().ticks==0&&order==null?0:progress.n().multiply(valueOf(1000))
                        .divide(progress.d().multiply(valueOf(duration()))).intValue();
                case 2 -> Math.min(32767,supply);
                case 3 -> Math.min(32767,demand);
                case 4 -> status;
                case 5 -> kind()==Kind.HEATER?foundry.enabled():mode;
                case 6 -> order==null?(result.isEmpty()?0:1):order.finished?3:2;
                case 7 -> ports;
                case 8 -> front().get2DDataValue();
                case 9 -> kind().fluidProcess()?fluidJob.cap():kind()==Kind.CENTRIFUGE?trace.mode():foundry!=null?foundry.amount():kind().tank()?plant.tank:xpAvailable()&65535;
                case 10 -> kind()==Kind.CENTRIFUGE?trace.icon():foundry!=null?foundry.info():xpAvailable()>>>16;
                case 11 -> grade.code();
                case 12 -> active;
                case 13 -> limit+(manual?16:0);
                case 14 -> ecoLimit;
                case 15 -> Math.min(64,batch);
                default -> index<MachineMenu.DATA_COUNT?link.data(index-16):rack==null?0:rack.data(index-MachineMenu.DATA_COUNT);
            };
        }
        public void set(int index,int value){}
        public int getCount(){return MachineMenu.DATA_COUNT+(rack==null?0:Rack.DATA);}
    };
    int duration(){return kind()==Kind.GROWER?Growth.ticks(getItem(0)):order==null?kind().ticks:order.ticks;}
    // An unfinished growth cycle holds no materials. It may be discarded on a
    // core change, but a completed direct batch must still be delivered.
    void resetGrowth(){
        if(kind()!=Kind.GROWER||link.waiting())return;
        if(link.busy())link.cancel();
        result=ItemStack.EMPTY;
        resetLink();
    }
    boolean gridMode(){return kind()==Kind.ASSEMBLER&&mode==2;}
    boolean available(){
        if(rack!=null)return !hasOrder()&&link.orders()&&link.allowed()&&rack.canManage()&&rack.contract()!=null;
        if(trace.blocked()||foundry!=null&&(foundry.amount()>0||foundry.progress()>0)||!ProcessOrder.supports(kind())||link.busy()||link.enabled()&&!link.allowed()||hasOrder())return false;
        for(int i=0;i<10;i++)if(!getItem(i).isEmpty())return false;
        return true;
    }
    boolean acceptsStock(ItemStack tool){
        return grade.compression()>0&&kind().ticks>0&&tool.getItem() instanceof Grade.Kit kit
                &&kit.target==grade.tier()+1&&kit.compression==0&&!tool.hasTag();
    }
    long pendingOutput(ItemStack expected){
        long n=ItemStack.isSameItemSameTags(expected,result)?result.getCount():0;
        ItemStack out=getItem(OUT);
        return n+(ItemStack.isSameItemSameTags(expected,out)?out.getCount():0);
    }
    boolean hasOrder(){return order!=null||!result.isEmpty();}
    boolean linkIdle(){
        if(order!=null||!result.isEmpty()||foundry!=null&&(foundry.amount()>0||foundry.progress()>0))return false;
        if(rack==null)for(int i=0;i<10;i++)if(!getItem(i).isEmpty())return false;
        return true;
    }
    void resetLink(){progress=NONE;batch=1;setChanged();}
    private Bank stock(){
        Grid g=storage();return g==null?null:new Bank(g,Medium.ITEM);
    }
    // A second independent controller is ambiguous and must not be charged.
    Grid storage(){
        Grid found=null;
        for(Direction side:SIDES){
            var pos=worldPosition.relative(side);
            if(!Grid.loaded(level,pos))continue;
            var b=level.getBlockState(pos).getBlock();
            if(!(b instanceof StorageBlock)&&!Grid.line(b,Medium.ITEM))continue;
            var g=Grid.find(level,pos);
            if(g.controllers.size()>1)return null;
            if(!g.valid())continue;
            if(found!=null&&!g.controllers.get(0).equals(found.controllers.get(0)))return null;
            found=g;
        }
        return found;
    }
    int stockCount(ItemStack tool){
        if(!acceptsStock(tool))return -1;
        Bank b=stock();
        return b==null?0:(int)Math.min(Integer.MAX_VALUE,b.count(Bank.key(tool)));
    }
    boolean useStock(ItemStack tool){
        if(!acceptsStock(tool))return false;
        Bank b=stock();
        int need=grade.copies();
        if(b==null||b.take(Bank.key(tool),need)!=need)return false;
        if(!changeTier(grade.tier()+1))return false;
        b.commit();return true;
    }
    boolean changeTier(int target){
        if(rack!=null&&hasOrder()||kind().ticks==0&&rack==null||target<1||target>7||refitting)return false;
        BlockState old=getBlockState();
        BlockState next=net.minecraft.world.level.block.Block.byItem(MTNO.item(kind().key(target,grade.compression())))
                .withPropertiesOf(old);
        Grade previous=grade;
        grade=new Grade(target,previous.compression());
        if(old==next){setChanged();return true;}
        refitting=true;
        try{
            CompoundTag saved=saveWithoutMetadata();
            if(!level.setBlock(worldPosition,next,3)){grade=previous;return false;}
            if(level.getBlockEntity(worldPosition) instanceof Machine live){
                if(live!=this)live.load(saved);
                live.setChanged();return true;
            }
            throw new IllegalStateException("Missing machine after tier change");
        }finally{refitting=false;}
    }
    boolean control(int id){
        if(kind().ticks==0||kind().source())return false;
        switch(id){
            case 32 -> {
                if(link.enabled()||!gridMode()||order!=null||!result.isEmpty())return false;
                var job=Assembly.plan(this);
                if(job==null)return false;
                batch=job.count();
                for(int i=0;i<9;i++){
                    int slot=Assembly.INPUT[i];
                    if(!getItem(slot).isEmpty())held.set(slot,getItem(slot).split(batch));
                    returns.set(i,job.returns().get(i).copy());
                }
                result=job.product();progress=NONE;
            }
            case 33 -> manual=!manual;
            case 34 -> limit=Math.max(0,limit-1);
            case 35 -> limit=Math.min(8,limit+1);
            case 36 -> ecoLimit=Math.max(0,ecoLimit-1);
            case 37 -> ecoLimit=Math.min(8,ecoLimit+1);
            default -> {return false;}
        }
        setChanged();return true;
    }
    UUID lease(){return order==null?null:order.lease;}
    int jobProgress(){return values.get(1)/10;}
    void revoke(UUID id){
        if(order!=null&&id.equals(order.job)){order=null;resetLink();status=0;}
    }
    void start(Order request){order=request;batch=request.copies;progress=NONE;setChanged();}
    boolean changeMode(){
        if(order==null&&(link.direct()||link.orders()))return false;
        if(order!=null){
            if(order.job!=null){
                Grid g=storage();
                return g!=null&&g.valid()&&Radio.Site.of(g.controller).equals(order.controller)
                        &&g.controller.queue.cancel(g,order.job);
            }
            order.drop(level,worldPosition);
            order=null;progress=NONE;setChanged();return true;
        }
        if(!result.isEmpty()||(kind()!=Kind.CUTTER&&kind()!=Kind.ASSEMBLER))return false;
        if(gridMode())for(int i=4;i<10;i++)if(!getItem(i).isEmpty())return false;
        mode=kind()==Kind.ASSEMBLER?(mode+2)%3:1-mode;setChanged();return true;
    }
    @Override protected void saveAdditional(CompoundTag tag){
        super.saveAdditional(tag);
        if(kind().refining()){
            if(kind()==Kind.CENTRIFUGE)trace.save(tag);
            if(inFlight!=null)tag.putInt("TraceRule",Processes.rules(kind()).indexOf(inFlight));
        }
        if(kind().fluidProcess()||kind()==Kind.HEATER)fluidJob.save(tag);
        plant.save(tag);if(foundry!=null)foundry.save(tag);
        ContainerHelper.saveAllItems(tag,inventory);
        if(rack!=null)tag.put("Rack",rack.save());
        tag.put("StockLink",link.save());
        if(link.busy()){tag.putString("LinkN",progress.n().toString());tag.putString("LinkD",progress.d().toString());}
        tag.putInt("Mode",mode);
        tag.putBoolean("Manual",manual);
        tag.putInt("SpeedLimit",limit);tag.putInt("EcoLimit",ecoLimit);
        tag.putDouble("Credit",credit);tag.putDouble("HeatCredit",heatCredit);
        if(storedXp>0)tag.putLong("MicroXp",storedXp);
        if(order!=null)tag.put("Order",order.save());
        tag.putInt("ItemPorts",ports);
        if(order!=null){
            tag.putString("OrderN",progress.n().toString());tag.putString("OrderD",progress.d().toString());
        }
        if(!result.isEmpty()){
            CompoundTag work=new CompoundTag();
            ContainerHelper.saveAllItems(work,held);
            work.put("Output",result.save(new CompoundTag()));
            work.putFloat("Xp",pendingXp);
            work.putInt("Batch",batch);
            work.put("Returns",ContainerHelper.saveAllItems(new CompoundTag(),returns));
            work.putString("N",progress.n().toString());
            work.putString("D",progress.d().toString());
            tag.put("Processing",work);
        }
    }
    @Override public void load(CompoundTag tag){
        super.load(tag);
        inFlight=null;
        if(kind().refining()){
            if(kind()==Kind.CENTRIFUGE)trace.load(tag);
            if(tag.contains("TraceRule"))inFlight=Processes.rules(kind()).get(Math.floorMod(tag.getInt("TraceRule"),Processes.rules(kind()).size()));
        }
        if(kind().fluidProcess()||kind()==Kind.HEATER)fluidJob.load(tag);
        plant.load(tag);
        inventory.clear();held.clear();result=ItemStack.EMPTY;progress=NONE;
        ContainerHelper.loadAllItems(tag,inventory);
        if(rack!=null)rack.load(tag.getCompound("Rack"));
        link.load(tag.getCompound("StockLink"));
        storedXp=tag.getLong("MicroXp");
        pendingXp=0;
        order=tag.contains("Order")?Order.load(tag.getCompound("Order")):null;
        if(order!=null)progress=new Work(new BigInteger(tag.getString("OrderN")),new BigInteger(tag.getString("OrderD")));
        grade=((MachineBlock)getBlockState().getBlock()).grade;
        mode=tag.getInt("Mode")==2&&(kind()==Kind.ASSEMBLER||kind()==Kind.MELTER||kind()==Kind.DISTILLER)?2:tag.getInt("Mode")==1?1:0;
        if(foundry!=null)foundry.load(tag);
        manual=tag.getBoolean("Manual");
        limit=tag.contains("SpeedLimit")?Math.max(0,Math.min(8,tag.getInt("SpeedLimit"))):8;
        ecoLimit=tag.contains("EcoLimit")?Math.max(0,Math.min(8,tag.getInt("EcoLimit"))):8;
        credit=tag.getDouble("Credit");heatCredit=tag.getDouble("HeatCredit");
        batch=order==null?1:order.copies;returns.clear();
        if(link.busy()){batch=link.batch();progress=new Work(new BigInteger(tag.getString("LinkN")),new BigInteger(tag.getString("LinkD")));}
        // A pre-configuration save must not automatically drain its output.
        int saved=tag.getInt("ItemPorts");
        ports=tag.contains("ItemPorts",net.minecraft.nbt.Tag.TAG_INT)&&(saved&~ItemPorts.MASK)==0
                ?saved:ItemPorts.DEFAULT;
        nextOutput=0;
        if(tag.contains("Processing")){
            CompoundTag work=tag.getCompound("Processing");
            ContainerHelper.loadAllItems(work,held);
            result=ItemStack.of(work.getCompound("Output"));
            pendingXp=work.getFloat("Xp");
            batch=Math.max(1,Math.min(64,work.getInt("Batch")));
            ContainerHelper.loadAllItems(work.getCompound("Returns"),returns);
            progress=new Work(new BigInteger(work.getString("N")),new BigInteger(work.getString("D")));
        }
    }
    int xpAvailable(){return (int)Math.min(Integer.MAX_VALUE,storedXp/10000L);}
    void debitXp(int mb){
        if(mb<=0||mb>xpAvailable())throw new IllegalArgumentException("Invalid XP drain");
        storedXp-=10000L*mb;setChanged();
    }
    private void exportXp(Level world){
        if(xpAvailable()==0)return;
        for(Direction d:SIDES){
            BlockPos next=worldPosition.relative(d);
            if(!Grid.loaded(world,next)||!(Grid.line(world.getBlockState(next).getBlock(),Medium.FLUID)||Radio.relay(world.getBlockState(next).getBlock())))continue;
            Bank tank=new Bank(Grid.via(world,next,Medium.FLUID),Medium.FLUID);
            int sent=tank.put(Bank.xp(),xpAvailable());
            if(sent>0){tank.commit();debitXp(sent);}
            if(xpAvailable()==0)return;
        }
    }
    void releaseXp(net.minecraft.world.phys.Vec3 where){
        if(!(level instanceof net.minecraft.server.level.ServerLevel server)||storedXp<=0)return;
        int whole=(int)(storedXp/1_000_000L);
        if(level.random.nextInt(1_000_000)<storedXp%1_000_000L)whole++;
        storedXp=0;
        setChanged();
        if(whole>0)net.minecraft.world.entity.ExperienceOrb.award(server,where,whole);
    }
    void returnWork(Level world,BlockPos pos){
        Treatment.refund(this,inFlight,batch);inFlight=null;
        trace.drop();
        link.cancel();
        if(rack!=null)rack.dismantle();
        releaseXp(pos.getCenter());
        if(order!=null){order.drop(world,pos);order=null;}
        for(ItemStack stack:held)if(!stack.isEmpty())
            Containers.dropItemStack(world,pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5,stack);
        held.clear();result=ItemStack.EMPTY;progress=NONE;
    }
    private boolean room(ItemStack stack){
        ItemStack out=inventory.get(OUT);
        return out.isEmpty() || (ItemStack.isSameItemSameTags(out,stack)
                &&out.getCount()+stack.getCount()<=out.getMaxStackSize());
    }
    private Processes.Rule candidate;
    private boolean ready(boolean powered){
        if(kind()==Kind.GROWER&&!Growth.valid(getItem(0))&&!link.waiting()){
            if(link.busy()||!result.isEmpty())resetGrowth();
            status=0;return false;
        }
        if(trace.blocked()&&!link.waiting()){status=18;return false;}
        if(order==null&&link.direct()){
            int n=link.plan(powered,powered?batch:grade.copies());
            if(n==0){status=link.waiting()?2:0;return false;}
            batch=n;return true;
        }
        if(order!=null){
            if(order.job!=null){
                Node owner=order.controller.node(level);
                if(owner==null||owner.queue==null||!owner.queue.active(order.job,order.lease)){
                    revoke(order.job);return false;
                }
                if(link.enabled()&&!link.allowed()){status=8;return false;}
            }
            if(!order.finished)return true;
            if(level.getGameTime()%5!=0){status=2;return false;}
            if(order.deliver(this)){order=null;progress=NONE;batch=1;status=0;setChanged();}
            else status=2;
            return false;
        }
        if(!result.isEmpty()){
            if(!room(result)){status=2;return false;}
            return true;
        }
        if(gridMode()||link.orders()){status=0;return false;}
        // The second call reserves precisely the recipe evaluated by the first.
        var recipe=powered?candidate:Processes.find(this);
        candidate=null;
        if(recipe==null){status=0;return false;}
        var product=recipe.product().copy();
        if(!room(product)){status=2;return false;}
        if(!powered){
            batch=Math.min(grade.copies(),(product.getMaxStackSize()-getItem(OUT).getCount())/product.getCount());
            if(batch>1)for(var e:recipe.cost().entrySet()){
                int have=0;
                for(int i=0;i<kind().slots();i++)if(MaterialTags.matches(getItem(i),e.getKey()))have+=getItem(i).getCount();
                batch=Math.min(batch,have/e.getValue());
            }
            batch=Treatment.admit(this,recipe,grade,batch,false);
            if(batch<=0)return false;
            candidate=recipe;return true;
        }
        if(!Treatment.reserveExact(this,recipe,grade,batch))return false;
        if(kind().refining())inFlight=recipe;
        product.setCount(batch*product.getCount());
        // All counts and the output have been validated. Keep exact stacks for cancellation.
        for(var e:recipe.cost().entrySet()){
            int need=e.getValue()*batch;
            for(int i=0;i<kind().slots()&&need>0;i++){
                ItemStack stack=getItem(i);
                if(MaterialTags.matches(stack,e.getKey())){
                    ItemStack taken=stack.split(need);need-=taken.getCount();held.set(i,taken);
                }
            }
        }
        result=product;pendingXp=recipe.experience()*batch;progress=NONE;setChanged();
        return true;
    }
    void award(float xp){
        if(xp<=0)return;
        storedXp+=Math.max(0,Math.round((double)xp*1_000_000L));
        exportXp(level);
    }
    private void process(Work rate){
        progress=progress.add(rate);
        if(!progress.less(new Work(valueOf(duration()),ONE))){
            if(link.busy()){
                link.complete();
                if(link.waiting())status=2;
                return;
            }
            if(order!=null){
                order.finished=true;
                progress=new Work(valueOf(order.ticks),ONE);
                if(order.deliver(this)){order=null;progress=NONE;batch=1;}
                else status=2;
                setChanged();return;
            }
            ItemStack stack=inventory.get(OUT);
            if(stack.isEmpty())inventory.set(OUT,result);
            else stack.grow(result.getCount());
            if(inFlight!=null){trace.finish(inFlight,batch);inFlight=null;}
            award(pendingXp);pendingXp=0;
            result=ItemStack.EMPTY;held.clear();progress=NONE;batch=1;
            for(int i=0;i<9;i++){
                ItemStack back=returns.get(i);
                if(back.isEmpty())continue;
                int slot=Assembly.INPUT[i];
                if(getItem(slot).isEmpty())inventory.set(slot,back);
                else Containers.dropItemStack(level,worldPosition.getX()+.5,worldPosition.getY()+.5,worldPosition.getZ()+.5,back);
            }
            returns.clear();
        }
        setChanged();
    }

    /** Only push through an explicitly enabled face to its immediate neighbor.
     * A passive output can still be pulled by a hopper with auto-eject off. */
    private void transfer(Level level){
        if(storedXp>0&&level.getGameTime()%20==0)exportXp(level);
        if(physicalFoundry())foundry.transfer();
        if(trace.blocked())trace.flush();
        if(rack!=null)rack.flushTraces();
        if(order==null)link.transfer();
        if((ports&ItemPorts.AUTO)==0)return;
        ItemStack out=inventory.get(OUT);
        if(out.isEmpty())return;
        int start=nextOutput;
        for(int step=0;step<SIDES.length;step++){
            int index=(start+step)%SIDES.length;
            Direction side=SIDES[index];
            if((access(side)&ItemPorts.OUTPUT)==0)continue;
            BlockPos next=worldPosition.relative(side);
            if(!level.hasChunkAt(next)||!level.shouldTickBlocksAt(next))continue;
            var neighbor=level.getBlockEntity(next);
            if(neighbor==null||neighbor.isRemoved())continue;
            IItemHandler target=neighbor.getCapability(ForgeCapabilities.ITEM_HANDLER,side.getOpposite())
                    .resolve().orElse(null);
            if(target==null)continue;
            ItemStack left=ItemHandlerHelper.insertItemStacked(target,out.copy(),false);
            int moved=out.getCount()-left.getCount();
            if(moved<=0)continue;
            out.shrink(moved);
            if(rack!=null)rack.invalidate();
            nextOutput=(index+1)%SIDES.length;
            setChanged();
            if(out.isEmpty())return;
        }
    }
    static void tick(Level level,BlockPos pos,BlockState state,Machine root){
        long tick=level.getServer()==null?level.getGameTime():level.getServer().getTickCount();
        if(root.visited==tick)return;
        // Only the first ticker of the connected component schedules a step.
        List<Machine> group=new ArrayList<>();
        List<Grid> buffers=new ArrayList<>();
        Set<Grid.Point> visitedPos=new HashSet<>();
        ArrayDeque<Grid.Point> queue=new ArrayDeque<>();
        Map<Node,Grid> networks=new IdentityHashMap<>();
        Set<Node> counted=Collections.newSetFromMap(new IdentityHashMap<>());
        var seed=new Grid.Point(level,pos);
        queue.add(seed);visitedPos.add(seed);
        long power=0;
        while(!queue.isEmpty()){
            var here=queue.remove();
            var current=here.pos();var world=here.level();
            var block=world.getBlockState(current).getBlock();
            if(block instanceof MachineBlock){
                if(!(world.getBlockEntity(current) instanceof Machine m)||m.visited==tick)continue;
                m.visited=tick;group.add(m);
                if(m.kind()==Kind.SOLAR||m.kind()==Kind.WIND){
                    long sun=Power.environment(m);
                    m.plant.level=(int)(sun*1000/Power.rating(m.kind(),m.grade));
                    m.status=sun>0?4:m.kind()==Kind.WIND?12:9;
                    power+=sun;
                    // Irradiance heats the panel even if the electric buffer is full.
                    if(m.kind()==Kind.SOLAR&&sun>0)m.plant.recoverHeat(m,sun);
                }else if(m.kind()==Kind.GENERATOR){
                    boolean active=world.hasNeighborSignal(current);
                    m.status=active?4:5;
                    if(active)power+=Power.rating(m.kind(),m.grade);
                }
            }else if(Radio.anchor(block)&&world.getBlockEntity(current) instanceof Node anchor){
                Grid grid=networks.get(anchor);
                if(grid==null){
                    grid=Grid.find(world,current);
                    for(Node point:grid.anchors)networks.put(point,grid);
                }
                if(grid.valid()&&(anchor==grid.controller||anchor.uplink!=null&&anchor.uplink.resolve(world)==grid.controller)){
                    if(counted.add(grid.controller))buffers.add(grid);
                    for(Node peer:Radio.neighbors(anchor)){
                        var remote=Grid.Point.of(peer);
                        if(visitedPos.add(remote))queue.add(remote);
                    }
                }
            }
            for(Direction side:SIDES){
                var candidate=here.adjacent(side);
                BlockPos next=candidate.pos();
                if(!visitedPos.add(candidate)||!Grid.loaded(world,next))continue;
                var b=world.getBlockState(next).getBlock();
                if(b instanceof MachineBlock||Grid.line(b,Medium.POWER)||Radio.anchor(b))queue.add(candidate);
            }
        }
        group.sort(Comparator.comparing(Machine::getBlockPos));
        for(Machine m:group)m.transfer(m.level);
        runGroup(group,power,buffers);
        for(Machine m:group){
            boolean lit=m.status==1||m.status==4||m.status==6;
            BlockState current=m.getBlockState();
            if(current.getValue(BlockStateProperties.LIT)!=lit){
                m.level.setBlock(m.worldPosition,current.setValue(BlockStateProperties.LIT,lit),
                        net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
            }
        }
    }
    float moduleXp(){return order==null?0:order.moduleXp;}
    private Tuning.Drive tune(double fraction){
        if(order!=null&&rack!=null)return new Tuning.Drive(fraction,order.moduleEnergy/order.ticks,0);
        // Heater tickets measure work in HU, with a fixed 10 BE : 8 HU conversion.
        if(order!=null&&kind()==Kind.HEATER)
            return new Tuning.Drive(2.0*Tuning.quarters(grade.tier())*(grade.copies()/batch)*fraction,1.25*batch,0);
        int speed=Math.min(limit,getItem(SPEED).getCount()),eco=Math.min(ecoLimit,getItem(EFF).getCount());
        return Tuning.select(grade.tier(),speed,Upgrade.tier(getItem(SPEED)),eco,Upgrade.tier(getItem(EFF)),kind().power,batch,!manual,fraction);
    }
    // Only revisit real input stacks when a batch completes. A rack or device
    // never iterates over the number of machines represented by its grade.
    private double advance(double fraction){
        var drive=tune(fraction);
        active=drive.active();
        Work remaining=drive.advance(1);
        double used=0;
        int parallel=batch;
        while(remaining.n().signum()>0){
            Work needed=Tuning.difference(new Work(valueOf(duration()),ONE),progress);
            Work delta=remaining.less(needed)?remaining:needed;
            remaining=Tuning.difference(remaining,delta);
            boolean single=order!=null||gridMode()&&!link.direct();
            used+=Tuning.ticks(delta)*drive.cost()*batch/parallel;
            process(delta);
            if(single||link.waiting()||remaining.n().signum()==0||!ready(false))break;
            if(batch>parallel)batch=parallel;
            if(!ready(true))break;
        }
        return used;
    }
    private static int whole(double value){
        return (int)Math.min(Integer.MAX_VALUE,Math.max(0,Math.ceil(value-1e-9)));
    }
    private boolean heatAvailable(){
        if(kind()!=Kind.SMELTER||order!=null)return false;
        for(Direction side:SIDES){
            BlockPos pos=worldPosition.relative(side);
            if(!Grid.loaded(level,pos)||!(Grid.line(level.getBlockState(pos).getBlock(),Medium.HEAT)||Radio.relay(level.getBlockState(pos).getBlock())))continue;
            Bank heat=new Bank(Grid.via(level,pos,Medium.HEAT),Medium.HEAT);
            if(heat.used().doubleValue()+heatCredit+1e-9>=tune(1).demand()){
                if(!ready(true))return false;
                double cost=advance(1);
                long taken=heat.take(Bank.ENERGY,(long)Math.max(0,Math.ceil(cost-heatCredit-1e-9)));
                heatCredit=Math.max(0,heatCredit+taken-cost);
                heat.commit();setChanged();return true;
            }
        }
        return false;
    }
    private static void runGroup(List<Machine> group,long generation,List<Grid> buffers){
        for(Machine m:group)if(m.rack!=null)generation+=m.rack.passive();
        double demand=0,available=generation;
        for(Grid grid:buffers)available+=new Bank(grid,Medium.POWER).used().doubleValue();
        for(Machine m:group)available+=m.credit;
        boolean powered=available>0||group.stream().anyMatch(m->m.kind().fueled()&&m.plant.ready(m));
        for(Machine m:group){
            m.active=0;
            if(m.order==null&&m.link.orders()){m.status=0;continue;}
            if(m.order==null&&m.kind().fluidProcess()){
                if(!m.fluidEnabled()){m.status=8;continue;}
                double load=m.fluidJob.prepare(m.kind(),m.mode,m.grade,m::industrialDrive);
                demand+=load;
                m.status=load>0?(powered?1:3):m.fluidJob.state();
            }else if(m.physicalFoundry()){
                double load=m.foundry.prepare();
                demand+=load;
                if(load>0)m.status=powered?1:3;
            }else if(m.rack!=null&&m.order==null){
                double load=m.rack.prepare(powered);
                demand+=load;
                m.status=load==0?m.rack.idleState():powered?1:3;
            }else if(!m.kind().source()&&m.ready(false)){
                if(m.heatAvailable())m.status=6;
                else{
                    if(powered&&!m.ready(true))continue;
                    demand+=m.tune(1).demand();
                    m.status=powered?1:3;
                }
            }
        }
        // Dispatch fuel after free generation. Without demand or charge
        // headroom no new fuel is used and the prepaid balance stays intact.
        double need=demand-generation;
        for(Grid grid:buffers)need+=new Bank(grid,Medium.POWER).free();
        for(Machine m:group)if(m.kind().fueled()){
            long generated=m.plant.produce(m,need);
            generation+=generated;available+=generated;need-=generated;
        }
        for(Machine m:group)if(m.rack!=null){
            long generated=m.rack.dispatch(need);
            generation+=generated;available+=generated;need-=generated;
            if(m.status==0&&m.rack.generating())m.status=4;
        }
        // A rack can start from its own first unit of fuel, with no external grid.
        if(!powered&&available>0)for(Machine m:group)if(m.status==3){
            if(m.rack!=null&&m.order==null)m.rack.prepare(true);
            else if(!m.kind().fluidProcess()&&!m.physicalFoundry()&&!m.ready(true))continue;
            m.status=1;
        }
        double fraction=demand==0?0:Math.min(1,available/demand);
        double spent=0;
        for(Machine m:group){
            m.supply=whole(Math.max(generation,Math.min(available,demand)));
            m.demand=whole(demand);
            if(m.status==1){
                boolean tracked=m.link.managed()&&m.order==null;
                double cost=m.order==null&&m.kind().fluidProcess()?m.fluidJob.step(fraction,m::industrialDrive):m.physicalFoundry()?m.foundry.step(fraction):m.rack!=null&&m.order==null?m.rack.step(fraction):m.advance(fraction);
                spent+=cost;
                if(tracked)m.managedSpent+=cost;
            }
        }
        // Withdraw only work actually performed. Retain a sub-BE balance on
        // the local bus when taking an integral quantity from a storage cell.
        double deficit=spent-generation;
        for(Machine m:group)if(m.credit>0&&deficit>0){
            double n=Math.min(m.credit,deficit);
            deficit-=n;m.credit-=n;m.setChanged();
        }
        if(deficit<0&&!buffers.isEmpty()){
            // Combine an earlier fractional remainder with today's surplus
            // before writing whole BE. Overflow beyond cell capacity expires.
            for(Machine m:group)if(m.credit>0){deficit-=m.credit;m.credit=0;m.setChanged();}
            double tail=(-deficit)-Math.floor(-deficit);
            if(tail>1e-9&&buffers.stream().anyMatch(g->new Bank(g,Medium.POWER).free()>0)){
                Machine holder=group.get(0);
                holder.credit=tail;holder.setChanged();
            }
        }
        // Delivery and XP transfer may have consumed shared space during this tick.
        for(Grid grid:buffers){
            Bank bank=new Bank(grid,Medium.POWER);
            if(deficit>1e-9){
                deficit-=bank.take(Bank.ENERGY,(long)Math.ceil(deficit-1e-9));
                if(deficit<0){
                    Machine holder=group.get(0);
                    holder.credit-=deficit;holder.setChanged();deficit=0;
                }
            }else if(deficit<=-1)deficit+=bank.put(Bank.ENERGY,(long)Math.floor(-deficit));
            bank.commit();
        }
    }
}
