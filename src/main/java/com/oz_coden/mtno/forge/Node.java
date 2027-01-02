package com.oz_coden.mtno.forge;

import com.oz_coden.mtno.Medium;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.*;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;

/** Drive inventory holds only portable cells. Pipes expose insertion, never cell slots. */
final class Node extends BlockEntity implements MenuProvider {
    final SimpleContainer upgrade=new SimpleContainer(1){
        @Override public int getMaxStackSize(){return 1;}
        @Override public void setChanged(){super.setChanged();Node.this.setChanged();}
    };
    long revision;
    private int[] limits;
    int limit(Medium type){return limits==null?100:limits[type.ordinal()];}
    void adjustLimit(Medium type,int delta){
        if(limits==null){limits=new int[Medium.values().length];Arrays.fill(limits,100);}
        limits[type.ordinal()]=Math.max(0,Math.min(100,limit(type)+delta));
        revision++;setChanged();
    }
    java.util.UUID radioId;
    Radio.Link uplink;
    @Override public void onLoad(){super.onLoad();Radio.attach(this);}
    @Override public void setRemoved(){Radio.detach(this);super.setRemoved();}
    @Override public void onChunkUnloaded(){Radio.detach(this);super.onChunkUnloaded();}
    final FactoryControl factory;
    final JobQueue queue;
    final SimpleContainer cells;
    private final Map<Direction,LazyOptional<IItemHandler>> imports=new EnumMap<>(Direction.class);
    private LazyOptional<Fluids> fluids=LazyOptional.of(()->new Fluids(this));

    Node(BlockPos pos,BlockState state){
        super(MTNO.NODE.get(),pos,state);
        factory=Grid.controller(state.getBlock())?new FactoryControl(this):null;
        queue=factory==null?null:new JobQueue(this);
        if(factory!=null)radioId=java.util.UUID.randomUUID();
        if(state.getBlock() instanceof StorageBlock s&&s.role==StorageBlock.Role.DRIVE){
            cells=new SimpleContainer(16){
                @Override public int getMaxStackSize(){return 1;}
                @Override public boolean stillValid(Player p){return Container.stillValidBlockEntity(Node.this,p);}
                @Override public boolean canPlaceItem(int slot,ItemStack stack){return Utility.disk(stack);}
                @Override public void setChanged(){super.setChanged();Node.this.setChanged();}
            };
        }else cells=null;
    }
    @Override public Component getDisplayName(){return getBlockState().getBlock().getName();}
    @Override public AbstractContainerMenu createMenu(int id,Inventory inv,Player player){
        if(!(getBlockState().getBlock() instanceof StorageBlock))return null;
        return cells==null?new TerminalMenu(id,inv,this):new DriveMenu(id,inv,cells);
    }
    @Override protected void saveAdditional(CompoundTag tag){
        if(!upgrade.isEmpty())tag.putBoolean("Workbench",true);
        super.saveAdditional(tag);
        if(factory!=null&&limits!=null)tag.putIntArray("SharedLimits",limits);
        if(factory!=null){factory.save(tag);queue.save(tag);tag.putUUID("RadioId",radioId);}
        if(uplink!=null)tag.put("Uplink",uplink.save());
        if(cells==null)return;
        var slots=NonNullList.withSize(16,ItemStack.EMPTY);
        for(int i=0;i<16;i++)slots.set(i,cells.getItem(i));
        ContainerHelper.saveAllItems(tag,slots);
    }
    @Override public void load(CompoundTag tag){
        if(tag.getBoolean("Workbench")&&getBlockState().getBlock() instanceof StorageBlock block
                &&(block.role==StorageBlock.Role.CONTROLLER||block.role==StorageBlock.Role.TERMINAL))
            upgrade.setItem(0,new ItemStack(MTNO.item("workbench_upgrade")));
        else upgrade.clearContent();
        super.load(tag);
        if(factory!=null){
            var saved=tag.getIntArray("SharedLimits");
            limits=saved.length==Medium.values().length&&Arrays.stream(saved).allMatch(n->n>=0&&n<=100)?saved:null;
            factory.load(tag);queue.load(tag);
            if(tag.hasUUID("RadioId"))radioId=tag.getUUID("RadioId");
        }
        if(Radio.relay(getBlockState().getBlock())){
            Radio.detach(this);uplink=Radio.Link.read(tag.getCompound("Uplink"));Radio.attach(this);
        }
        if(cells==null)return;
        var slots=NonNullList.withSize(16,ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag,slots);
        for(int i=0;i<16;i++)cells.setItem(i,slots.get(i));
    }
    @Override public <T> LazyOptional<T> getCapability(Capability<T> cap,Direction side){
        var b=getBlockState().getBlock();
        if(!isRemoved()&&cap==ForgeCapabilities.FLUID_HANDLER&&(Radio.anchor(b)||Utility.pump(b)||Grid.line(b,Medium.FLUID)))
            return fluids.cast();
        if(!isRemoved()&&side!=null&&cap==ForgeCapabilities.ITEM_HANDLER&&(Radio.anchor(b)||Grid.line(b,Medium.ITEM)))
            return imports.computeIfAbsent(side,d->LazyOptional.of(()->new Inlet(d))).cast();
        return super.getCapability(cap,side);
    }
    @Override public void invalidateCaps(){
        super.invalidateCaps();
        imports.values().forEach(LazyOptional::invalidate);
        imports.clear();fluids.invalidate();
    }
    @Override public void reviveCaps(){super.reviveCaps();fluids=LazyOptional.of(()->new Fluids(this));}

    private boolean routing;
    private final class Inlet implements IItemHandler {
        final Direction from;
        Inlet(Direction from){this.from=from;}
        public int getSlots(){return 1;}
        public int getSlotLimit(int i){return 64;}
        public ItemStack getStackInSlot(int i){return ItemStack.EMPTY;}
        public boolean isItemValid(int i,ItemStack stack){return i==0&&!stack.isEmpty();}
        public ItemStack extractItem(int i,int count,boolean simulate){return ItemStack.EMPTY;}
        public ItemStack insertItem(int i,ItemStack stack,boolean simulate){
            if(i!=0||level==null||level.isClientSide||isRemoved()||routing||stack.isEmpty())return stack;
            routing=true;
            try{
                return Grid.find(level,worldPosition).push(level,worldPosition.relative(from),stack,simulate);
            }finally{routing=false;}
        }
    }
}
