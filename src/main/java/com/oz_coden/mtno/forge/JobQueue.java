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
        final JobGraph<CompoundTag> graph;
        final Map<UUID,int[]> live=new LinkedHashMap<>();
        boolean cancelled;
        Job(TicketPlan plan){
            this.plan=plan;
            graph=new JobGraph<>(plan.reserved(),plan.steps());
        }
        boolean returning(){return cancelled||graph.finished();}
        CompoundTag save(){
            var tag=plan.save();
            tag.putLongArray("Done",graph.completed().toLongArray());
            tag.putBoolean("Cancel",cancelled);
            var list=new ListTag();
            live.forEach((id,units)->{
                var t=new CompoundTag();t.putUUID("Lease",id);t.putIntArray("Units",units);list.add(t);
            });
            tag.put("Live",list);return tag;
        }
        static Job load(CompoundTag tag){
            Job job=new Job(TicketPlan.load(tag));
            BitSet.valueOf(tag.getLongArray("Done")).stream().forEach(job.graph::complete);
            job.cancelled=tag.getBoolean("Cancel");
            var list=tag.getList("Live",10);
            for(int i=0;i<list.size();i++){
                var t=list.getCompound(i);job.live.put(t.getUUID("Lease"),t.getIntArray("Units"));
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
        return job!=null&&job.live.containsKey(lease);
    }
    void finish(UUID id,UUID lease){
        Job j=jobs.get(id);
        if(j==null)return;
        var indices=j.live.remove(lease);
        if(indices==null)return;
        for(int i:indices)j.graph.complete(i);
        node.setChanged();
    }
    String admit(Grid grid,TicketPlan plan,boolean commit){
        if(size()>=MAX)return "queueFull";
        if(!grid.valid()||grid.controller!=node)return "network";
        Job j=new Job(plan);
        if(plan.save().sizeInBytes()>262144)return "complex";
        Bank bank=new Bank(grid,Medium.ITEM);
        BucketSupply fluids=new BucketSupply(grid);
        for(var e:plan.reserved().entrySet()){
            int n=e.getValue();
            if(TicketPlan.fluid(e.getKey())){
                if(!fluids.reserve(TicketPlan.bucket(e.getKey()),n,null))return "lowFluid";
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
            bank.commit();fluids.commit();jobs.put(UUID.randomUUID(),j);node.setChanged();
        }
        return "ordered";
    }
    boolean cancel(Grid g,UUID id){
        Job j=jobs.get(id);
        if(j==null||!g.valid()||g.controller!=node)return false;
        j.cancelled=true;j.live.clear();
        for(var m:g.workers)m.revoke(id);
        if(deposit(g,j))jobs.remove(id);
        node.setChanged();return true;
    }
    private boolean deposit(Grid g,Job j){
        // Stage all item returns before writing any of them. If another
        // producer filled the drive, retain the entire balance and retry.
        var items=new Bank(g,Medium.ITEM);
        var holdings=j.graph.recover();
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
        long n=1000L*count;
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
        for(var j:jobs.values())j.graph.recover().forEach((k,n)->{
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
            if(j.returning()){
                if(deposit(g,j)){it.remove();node.setChanged();}
                continue;
            }
            if(j.live.keySet().retainAll(live))node.setChanged();
            if(free.isEmpty())continue;
            var busy=new BitSet();
            for(var lease:j.live.values())for(int unit:lease)busy.set(unit);
            Map<Kind,Integer> available=new EnumMap<>(Kind.class);
            for(var m:free)available.merge(m.kind(),m.grade.tier(),Math::max);
            for(int i=0;i<j.graph.steps.size()&&!free.isEmpty();i++){
                if(busy.get(i)||!j.graph.ready(i))continue;
                var step=j.graph.steps.get(i);
                if(available.getOrDefault(step.machine(),0)<step.tier())continue;
                var m=free.stream().filter(x->x.kind()==step.machine()&&x.grade.tier()>=step.tier()).findFirst().orElse(null);
                if(m==null){
                    available.put(step.machine(),step.tier()-1);continue;
                }
                int[] units=new int[Math.min(m.grade.copies(),j.graph.steps.size()-i)];
                int length=0;
                for(int u=i;u<j.graph.steps.size()&&length<units.length;u++){
                    if(!busy.get(u)&&j.graph.ready(u)&&step.equals(j.graph.steps.get(u))){
                        units[length++]=u;busy.set(u);
                    }
                }
                var ticket=new Order(Radio.Site.of(node),step.machine().ticks);
                ticket.job=entry.getKey();ticket.lease=UUID.randomUUID();ticket.copies=length;
                j.live.put(ticket.lease,Arrays.copyOf(units,length));
                m.start(ticket);free.remove(m);node.setChanged();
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
            String status=j.cancelled?"refund":j.graph.finished()?"deposit":j.live.isEmpty()?"queued":"running";
            var info=new ArrayList<Component>();
            info.add(jobText("summary",j.plan.requested(),j.plan.made(),j.plan.made()-j.plan.requested()));
            for(var m:grid.workers)if(m.lease()!=null&&j.live.containsKey(m.lease())){
                info.add(jobText("worker",MTNO.item(m.kind().key(m.grade.tier())).getDescription(),m.jobProgress(),
                        jobText(m.waitingPower()?"power":"running")));
                if(info.size()>=8)break;
            }
            info.add(jobText("held"));
            for(var e:j.graph.recover().entrySet()){
                if(info.size()>=15){info.add(Component.literal("…"));break;}
                info.add(jobText("item",TicketPlan.label(e.getKey()),e.getValue()));
            }
            out.add(new TerminalPackets.JobLine(id,TicketPlan.label(j.plan.target()),j.graph.count(),
                    j.graph.steps.size(),status,info));
        });
        return out;
    }
}
