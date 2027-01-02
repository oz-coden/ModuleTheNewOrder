package com.oz_coden.mtno.forge;

import com.oz_coden.mtno.Medium;

import com.oz_coden.mtno.Ledger;
import java.util.*;
import java.math.BigInteger;
import static java.math.BigInteger.*;
import net.minecraft.nbt.*;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

/** A server-thread transaction. All writes stay in local maps until commit.
 * Keys contain a single unit, including its tag and serialized capabilities. */
final class Bank {
    static final CompoundTag ENERGY=new CompoundTag();
    boolean waterSource,waterSink;
    static CompoundTag water(){return key(new FluidStack(net.minecraft.world.level.material.Fluids.WATER,1));}
    static CompoundTag xp(){return key(new FluidStack(MTNO.XP.get(),1));}

    static CompoundTag key(ItemStack stack){
        return stack.copyWithCount(1).save(new CompoundTag());
    }
    static CompoundTag key(FluidStack fluid){
        FluidStack copy=fluid.copy();
        copy.setAmount(1);
        return copy.writeToNBT(new CompoundTag());
    }
    static boolean allowed(ItemStack stack){
        return !stack.isEmpty()&&!(stack.getItem() instanceof CellItem);
    }

    private final class Disk {
        final Container drive;
        final ItemStack cell;
        final CellItem spec;
        final Ledger.Page<CompoundTag> page;
        final boolean recovery;
        Disk(Container drive,ItemStack cell,CellItem spec){
            this.drive=drive;this.cell=cell;this.spec=spec;recovery=CellItem.recovery(cell);
            CompoundTag section=spec.section(cell,type);
            Iterable<Tag> rows=section==null?List.of():section.getList("Entries",Tag.TAG_COMPOUND);
            page=ledger.attach(rows,row->((CompoundTag)row).getCompound("Key"),
                    row->CellItem.number((CompoundTag)row,"Amount"),spec.space(cell).divide(type.cost),recovery);
        }
        void write(){
            BigInteger used=page.used();
            CompoundTag root=cell.getOrCreateTagElement("MTNO");
            if(used.signum()==0){
                if(spec.medium==null)root.remove(type.name());
                if(recovery)cell.setCount(0);
                else if(spec.medium!=null||root.isEmpty())cell.removeTagKey("MTNO");
            }else{
                ListTag entries=new ListTag();
                page.entries().forEach((key,count)->{
                    CompoundTag row=new CompoundTag();
                    row.put("Key",key);
                    CellItem.write(row,"Amount",count);
                    entries.add(row);
                });
                CompoundTag section=spec.medium==null?new CompoundTag():root;
                section.put("Entries",entries);
                CellItem.write(section,"Used",used);
                if(spec.medium==null)root.put(type.name(),section);
            }
            drive.setChanged();page.persisted();
        }
    }
    private final List<Disk> disks=new ArrayList<>();
    Node controller;
    final Medium type;
    private final Ledger<CompoundTag> ledger=new Ledger<>();
    Bank(Grid grid,Medium type){
        this.type=type;
        waterSource=type==Medium.FLUID&&grid.waterSource;
        if(!grid.valid())return;
        controller=grid.controller;
        // Fill dedicated cells before drawing on shared space.
        for(boolean shared:new boolean[]{false,true})
            for(Node drive:grid.drives)attach(drive.cells,0,16,shared);
        applyLimit(controller);
    }
    private void applyLimit(Node owner){
        int percent=owner.limit(type);
        if(percent==100)return;
        BigInteger total=ZERO;
        int start=disks.size();
        for(int i=0;i<disks.size();i++){
            Disk d=disks.get(i);
            if(d.spec.medium!=null||d.recovery)continue;
            start=Math.min(start,i);
            total=total.add(d.spec.limit);
        }
        if(start<disks.size())ledger.limitShared(start,total.multiply(valueOf(percent)).divide(valueOf(100)).divide(type.cost));
    }
    static Bank staged(Medium type,Container target,Node owner){
        var bank=new Bank(type,target);
        bank.applyLimit(owner);
        if(type==Medium.FLUID)for(int i=0;i<target.getContainerSize();i++)
            if(target.getItem(i).getItem() instanceof Utility.WaterCell)bank.waterSink=true;
        return bank;
    }
    private Bank(Medium type,Container target){
        this.type=type;
        attach(target,0,target.getContainerSize(),false);
        attach(target,0,target.getContainerSize(),true);
        waterSource=waterSink=false;
    }
    // Stage each medium on detached cells, so subsequent media see the actual
    // remaining shared space. Publish only after the whole source fits.
    static boolean transfer(ItemStack source,Container drive){
        if(!(source.getItem() instanceof CellItem spec)||source.getCount()!=1)return false;
        var root=source.getTagElement("MTNO");
        if(root==null)return false;
        var staged=new net.minecraft.world.SimpleContainer(drive.getContainerSize());
        for(int i=0;i<drive.getContainerSize();i++){
            ItemStack target=drive.getItem(i);
            if(target==source)return false;
            if(target.getItem() instanceof CellItem&&!CellItem.recovery(target))staged.setItem(i,target.copy());
        }
        boolean moved=false;
        for(Medium type:Medium.values()){
            if(!spec.accepts(type))continue;
            var section=spec.section(source,type);
            var rows=section.getList("Entries",Tag.TAG_COMPOUND);
            if(section.contains("Entries")&&!section.contains("Entries",Tag.TAG_LIST))return false;
            if(rows.size()!=(section.get("Entries") instanceof ListTag list?list.size():0))return false;
            var dest=new Bank(type,staged);
            BigInteger sum=ZERO;
            for(int i=0;i<rows.size();i++){
                var row=rows.getCompound(i);
                if(!row.contains("Key",Tag.TAG_COMPOUND))return false;
                var key=row.getCompound("Key");
                var n=CellItem.number(row,"Amount");
                if(n.signum()<=0||n.compareTo(dest.capacity().subtract(dest.used()))>0)return false;
                sum=sum.add(n);
                while(n.signum()>0){
                    long chunk=bounded(n);
                    if(dest.put(key,chunk)!=chunk)return false;
                    n=n.subtract(valueOf(chunk));
                }
                moved=true;
            }
            if(!sum.equals(spec.amount(source,type)))return false;
            dest.commit();
        }
        if(!moved)return false;
        for(int i=0;i<drive.getContainerSize();i++){
            ItemStack next=staged.getItem(i);
            if(!next.isEmpty()&&!ItemStack.matches(next,drive.getItem(i)))drive.setItem(i,next);
        }
        if(CellItem.recovery(source))source.shrink(1);
        else source.removeTagKey("MTNO");
        drive.setChanged();
        return true;
    }
    Bank(Container rack,Medium type){
        this.type=type;
        attach(rack,12,13,false);
        attach(rack,4,12,false);
        attach(rack,4,12,true);
    }
    private void attach(Container inventory,int start,int end,boolean shared){
        for(int i=start;i<end;i++){
            ItemStack cell=inventory.getItem(i);
            if(type==Medium.FLUID&&cell.getItem() instanceof Utility.WaterCell)waterSource=waterSink=true;
            if(cell.getCount()==1&&cell.getItem() instanceof CellItem c&&c.accepts(type)&&(c.medium==null)==shared){
                disks.add(new Disk(inventory,cell,c));
            }
        }
    }
    static long bounded(BigInteger n){return Ledger.bounded(n);}
    BigInteger used(){return ledger.used();}
    BigInteger capacity(){return ledger.capacity();}
    long free(){return ledger.free();}
    long count(CompoundTag key){
        return waterSource&&water().equals(key)?Long.MAX_VALUE:ledger.count(key);
    }
    boolean reusable(CompoundTag key,long wanted){return ledger.reusable(key,wanted);}
    Map<CompoundTag,BigInteger> totals(){return ledger.totals();}
    int put(CompoundTag key,int n){return (int)put(key,(long)n);}
    long put(CompoundTag key,long n){
        return waterSink&&water().equals(key)?Math.max(0,n):ledger.put(key,n);
    }
    int take(CompoundTag key,int n){return (int)take(key,(long)n);}
    long take(CompoundTag key,long n){
        return waterSource&&water().equals(key)?Math.max(0,n):ledger.take(key,n);
    }
    void commit(){
        boolean changed=false;
        for(Disk d:disks)if(d.page.dirty()){d.write();changed=true;}
        if(changed&&controller!=null&&type==Medium.ITEM)controller.revision++;
    }
}
