package com.oz_coden.mtno.forge;

import com.oz_coden.mtno.*;
import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.world.Containers;
import net.minecraft.world.item.*;
import net.minecraft.network.chat.Component;
import static com.oz_coden.mtno.forge.TerminalMenu.jobText;

/** The controller is the sole owner of escrow. Worker tickets have no items
 * and no value once revoked, including after a move, reload or late delivery. */
final class JobQueue {
    static final int MAX=16;
    private static final class Job {
        final TicketPlan plan;
        final JobRun<CompoundTag> run;
        Job(TicketPlan plan){this(plan,new BitSet(),false);}
        Job(TicketPlan plan,BitSet done,boolean cancelled){
            this.plan=plan;
            run=new JobRun<>(plan.reserved(),plan.steps(),done,cancelled);
        }
        JobGraph.Step<CompoundTag> nextWaiting(){
            return plan.steps().get(run.firstWaiting());
        }
        CompoundTag save(){
            var tag=plan.save();
            tag.putLongArray("Done",run.completed().toLongArray());
            tag.putBoolean("Cancel",run.cancelled());
            var list=new ListTag();
            run.forEachLease((id,units)->{
                var t=new CompoundTag();t.putUUID("Lease",id);TicketPlan.sequence(t,"Units",units);list.add(t);
            });
            tag.put("Live",list);return tag;
        }
        static Job load(CompoundTag tag){
            Job job=new Job(TicketPlan.load(tag),BitSet.valueOf(tag.getLongArray("Done")),tag.getBoolean("Cancel"));
            var list=tag.getList("Live",10);
            for(int i=0;i<list.size();i++){
                var t=list.getCompound(i);job.run.restore(t.getUUID("Lease"),TicketPlan.sequence(t,"Units"));
            }
            return job;
        }
    }
    private final Node node;
    private final Map<UUID,Job> jobs=new LinkedHashMap<>();
    JobQueue(Node n){node=n;}
    int size(){return jobs.size();}
    boolean active(UUID id,UUID lease){
        var job=jobs.get(id);
        return job!=null&&job.run.owns(lease);
    }
    void finish(UUID id,UUID lease){
        Job j=jobs.get(id);
        if(j!=null&&j.run.finish(lease))node.setChanged();
    }
    String admit(Grid grid,TicketPlan plan,boolean commit){
        if(size()>=MAX)return "queueFull";
        if(!grid.valid()||grid.controller!=node)return "network";
        if(plan.save().sizeInBytes()>262144)return "complex";
        Bank bank=new Bank(grid,Medium.ITEM);
        BucketSupply fluids=new BucketSupply(grid);
        for(var e:plan.reserved().entrySet()){
            int n=e.getValue();
            if(TicketPlan.fluid(e.getKey())){
                if(!fluids.reserveAmount(TicketPlan.bucket(e.getKey()),n))return "lowFluid";
            }else if(bank.take(e.getKey(),n)!=n)return "missing";
        }
        long units=0;
        for(var s:plan.steps()){
            units+=s.outputs().values().stream().mapToInt(i->i).sum();
            units-=s.inputs().entrySet().stream().filter(e->!TicketPlan.fluid(e.getKey())).mapToInt(Map.Entry::getValue).sum();
        }
        for(var e:plan.reserved().entrySet())if(!TicketPlan.fluid(e.getKey()))units+=e.getValue();
        if(units>bank.free())return "full";
        if(commit){
            Job j=new Job(plan);
            bank.commit();fluids.commit();jobs.put(UUID.randomUUID(),j);node.setChanged();
        }
        return "ordered";
    }
    boolean cancel(Grid g,UUID id){
        Job j=jobs.get(id);
        if(j==null||!g.valid()||g.controller!=node)return false;
        j.run.cancel();
        for(var m:g.workers)m.revoke(id);
        if(deposit(g,j))jobs.remove(id);
        node.setChanged();return true;
    }
    private boolean deposit(Grid g,Job j){
        // Stage all item returns before writing any of them. If another
        // producer filled the drive, retain the entire balance and retry.
        var items=new Bank(g,Medium.ITEM);
        var holdings=j.run.recover();
        for(var e:holdings.entrySet())if(!TicketPlan.fluid(e.getKey())
                &&items.put(e.getKey(),e.getValue().intValue())!=e.getValue().intValue())return false;
        items.commit();
        for(var e:holdings.entrySet())if(TicketPlan.fluid(e.getKey()))refundFluid(j,e.getKey(),e.getValue(),g);
        return true;
    }
    private void refundFluid(Job j,CompoundTag key,int count,Grid g){
        Item bucket=TicketPlan.bucket(key);
        if(bucket==Items.WATER_BUCKET&&j.plan.infinite())return;
        var fluid=BucketSupply.key(bucket);
        long n=count;
        if(g!=null){
            var b=new Bank(g,Medium.FLUID);
            n-=b.put(fluid,n);b.commit();
        }
        if(n>0)drop(Rack.recoveryCell("t1_fluid_cell",fluid,n));
    }
    private void drop(ItemStack s){
        var p=node.getBlockPos().getCenter();
        Containers.dropItemStack(node.getLevel(),p.x,p.y,p.z,s);
    }
    void dismantle(){
        for(var j:jobs.values())j.run.recover().forEach((k,n)->{
            if(TicketPlan.fluid(k))refundFluid(j,k,n,null);
            else if(n>64||n>ItemStack.of(k).getMaxStackSize())drop(Rack.recoveryCell("t1_item_cell",k,n));
            else drop(ItemStack.of(k).copyWithCount(n));
        });
        jobs.clear();node.setChanged();
    }
    void tick(long now){
        if(jobs.isEmpty()||now%4!=0)return;
        Grid g=Grid.find(node.getLevel(),node.getBlockPos());
        if(!g.valid()||g.controller!=node)return;
        Set<UUID> live=new HashSet<>();
        List<Machine> free=new ArrayList<>();
        for(var m:g.workers){
            if(!ProcessOrder.supports(m.kind())||!g.exclusive(m))continue;
            if(m.lease()!=null)live.add(m.lease());
            else if(m.available())free.add(m);
        }
        free.sort(Comparator.comparingInt((Machine m)->m.link.orders()?0:m.link.enabled()?2:1)
                .thenComparingInt(m->-m.grade.tier()));
        var it=jobs.entrySet().iterator();
        while(it.hasNext()){
            var entry=it.next();Job j=entry.getValue();
            if(j.run.returning()){
                if(deposit(g,j)){it.remove();node.setChanged();}
                continue;
            }
            if(j.run.retain(live))node.setChanged();
            if(j.run.waiting()==0)continue;
            // Prefer order-only and high-tier workers. Do not scan the job trace.
            var workers=free.iterator();
            while(workers.hasNext()&&j.run.waiting()>0){
                var m=workers.next();
                if(j.run.next(m.kind(),m.grade.tier())<0)continue;
                var ticket=new Order(Radio.Site.of(node),m.kind().ticks);
                ticket.job=entry.getKey();
                ticket.lease=UUID.randomUUID();
                ticket.copies=j.run.assign(ticket.lease,m.kind(),m.grade.tier(),m.grade.copies());
                m.start(ticket);
                workers.remove();
                node.setChanged();
            }
        }
    }
    void save(CompoundTag tag){
        ListTag list=new ListTag();
        jobs.forEach((id,j)->{var t=j.save();t.putUUID("Id",id);list.add(t);});
        tag.put("Queue",list);
    }
    void load(CompoundTag tag){
        jobs.clear();var list=tag.getList("Queue",10);
        for(int i=0;i<list.size();i++){
            var t=list.getCompound(i);jobs.put(t.getUUID("Id"),Job.load(t));
        }
    }
    List<TerminalPackets.JobLine> lines(Grid grid){
        List<TerminalPackets.JobLine> out=new ArrayList<>();
        jobs.forEach((id,j)->{
            String status=j.run.cancelled()?"refund":j.run.finished()?"deposit":j.run.active()==0?"queued":"running";
            var info=new ArrayList<Component>();
            info.add(jobText("summary",j.plan.requested(),j.plan.made(),j.plan.made()-j.plan.requested()));
            if(!j.run.returning()){
                info.add(jobText("counts",j.run.active(),j.run.waiting(),j.run.blocked()));
                if(j.run.waiting()>0){
                    var next=j.nextWaiting();
                    info.add(jobText("next",MTNO.item(next.machine().key(next.tier())).getDescription()));
                }
            }
            for(var m:grid.workers)if(m.lease()!=null&&j.run.owns(m.lease())){
                info.add(jobText("worker",MTNO.item(m.kind().key(m.grade.tier())).getDescription(),m.jobProgress(),
                        jobText(m.waitingPower()?"power":"running")));
                if(info.size()>=8)break;
            }
            info.add(jobText("held"));
            for(var e:j.run.recover().entrySet()){
                if(info.size()>=15){info.add(Component.literal("…"));break;}
                info.add(jobText(TicketPlan.fluid(e.getKey())?"fluid":"item",TicketPlan.label(e.getKey()),e.getValue()));
            }
            out.add(new TerminalPackets.JobLine(id,TicketPlan.label(j.plan.target()),j.run.count(),
                    j.plan.steps().size(),status,info));
        });
        return out;
    }
}
