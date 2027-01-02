package com.oz_coden.mtno.forge;

import com.oz_coden.mtno.Medium;

import com.oz_coden.mtno.Industry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.*;
import net.minecraft.world.entity.player.Player;

/** Per-station residue accounting and explicit routing. */
final class Byproducts {
    // Backpressure is local to the producing lane. A C9 batch is one pending
    // count, not a list of stacks. Routing never replays a completed yield.
    private final Machine owner;
    private int[] carry;
    private int route;
    private ItemStack sample=ItemStack.EMPTY;
    private long pending;
    Byproducts(Machine owner){this.owner=owner;}
    int mode(){return route;}
    boolean blocked(){return pending>0;}
    int icon(){return pending>0?Item.getId(sample.getItem()):0;}
    void cycle(){route=(route+1)%4;owner.setChanged();}
    boolean claim(Player player){
        if(pending==0)return false;
        int n=(int)Math.min(64,pending);var stack=sample.copyWithCount(n);
        player.getInventory().add(stack);
        pending-=n-stack.getCount();owner.setChanged();return true;
    }
    void finish(Processes.Rule r,int count){
        if(r==null||r.process()==null||r.process().trace().isEmpty())return;
        var p=r.process();
        int index=Industry.ORES.indexOf(p.product().substring("concentrate_".length()));
        if(carry==null)carry=new int[Industry.ORES.size()];
        var part=Industry.trace(carry[index],count);
        carry[index]=part.carry();
        if(part.output()>0&&route!=3){
            sample=new ItemStack(MTNO.item(p.trace()));pending=part.output();
        }
        owner.setChanged();
    }
    void collect(java.util.Map<CompoundTag,Integer> bonus){
        if(pending==0)return;
        bonus.merge(Bank.key(sample),Math.toIntExact(pending),Math::addExact);
        pending=0;owner.setChanged();
    }
    void flush(){
        if(pending<=0)return;
        long previous=pending;
        if(route==0){
            var out=owner.getItem(Machine.OUT);
            if(out.isEmpty()||ItemStack.isSameItemSameTags(out,sample)){
                int n=(int)Math.min(pending,sample.getMaxStackSize()-out.getCount());
                if(n>0){owner.setItem(Machine.OUT,sample.copyWithCount(out.getCount()+n));pending-=n;}
            }
        }else if(route!=3){
            var grid=owner.storage();
            if(grid!=null){
                var b=new Bank(grid,Medium.ITEM);
                long n=b.put(Bank.key(sample),pending);
                if(n>0){pending-=n;b.commit();}
                if(route==2)pending=0;
            }
        }else pending=0;
        if(previous!=pending)owner.setChanged();
    }
    void drop(){if(pending>0)Rack.refundUnits(owner,sample,pending);pending=0;}
    void save(CompoundTag tag){
        if(carry!=null)tag.putIntArray("TraceCarry",carry);
        tag.putInt("TraceMode",route);
        if(pending>0){tag.putLong("TracePending",pending);tag.put("TraceSample",sample.serializeNBT());}
    }
    void load(CompoundTag tag){
        var values=tag.getIntArray("TraceCarry");
        carry=values.length==0?null:new int[Industry.ORES.size()];
        if(carry!=null)for(int i=0;i<carry.length;i++)carry[i]=i<values.length?Math.floorMod(values[i],20):0;
        route=Math.floorMod(tag.getInt("TraceMode"),4);
        sample=tag.contains("TraceSample")?ItemStack.of(tag.getCompound("TraceSample")):ItemStack.EMPTY;
        pending=sample.isEmpty()?0:Math.max(0,tag.getLong("TracePending"));
    }
}
