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
        final Map<CompoundTag,Integer> bonus=new LinkedHashMap<>();
        Map<CompoundTag,Integer> holdings(){
            if(bonus.isEmpty())return run.recover();
            var stock=new LinkedHashMap<>(run.recover());
            bonus.forEach((k,n)->stock.merge(k,n,Math::addExact));return stock;
        }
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
            tag.put("Bonus",TicketPlan.encode(bonus));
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
            job.bonus.putAll(TicketPlan.decode(tag.getList("Bonus",10),false));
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
    void finish(UUID id,UUID lease,Machine worker){
        Job j=jobs.get(id);
        if(j==null||!j.run.owns(lease))return;
        var step=j.run.leasedStep(lease);
        int copies=j.run.copies(lease);
        if(!j.run.finish(lease))return;
        if(step.machine()==Kind.CENTRIFUGE){
            for(var rule:Processes.rules(Kind.CENTRIFUGE)){
                if(!step.outputs().containsKey(Bank.key(rule.product())))continue;
                worker.trace.finish(rule,copies);
                if(worker.trace.mode()==2)worker.trace.flush();
                else worker.trace.collect(j.bonus);
                break;
            }
        }
        if(step.machine()==Kind.MODULE)worker.award(worker.moduleXp());
        if(step.machine()==Kind.SMELTER){
            var input=ItemStack.of(step.inputs().keySet().iterator().next());
            var recipe=Processes.smelting(worker.getLevel(),input);
            if(recipe!=null&&step.outputs().containsKey(Bank.key(recipe.product())))worker.award(recipe.experience()*copies);
        }
        node.setChanged();
    }
    String admit(Grid grid,TicketPlan plan,boolean commit){
        if(size()>=MAX)return "queueFull";
        if(!grid.valid()||grid.controller!=node)return "network";
        if(plan.save().sizeInBytes()>262144)return "complex";
        var staged=new JobStorage(grid);
        if(!staged.apply(plan.reserved(),true,plan.infinite()))return "missing";
        if(!commit){
            if(!staged.apply(plan.delivery(),false,false))return "full";
        }else{
            // Verify the final layout again without depositing unmade products.
            var check=new JobStorage(grid);
            if(!check.apply(plan.reserved(),true,plan.infinite())||!check.apply(plan.delivery(),false,false))return "full";
            Job job=new Job(plan);
            staged.publish();jobs.put(UUID.randomUUID(),job);node.setChanged();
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
        var staged=new JobStorage(g);
        if(!staged.apply(j.holdings(),false,j.plan.infinite()))return false;
        staged.publish();
        return true;
    }
    private void drop(ItemStack s){
        var p=node.getBlockPos().getCenter();
        Containers.dropItemStack(node.getLevel(),p.x,p.y,p.z,s);
    }
    void dismantle(){
        for(var j:jobs.values())j.holdings().forEach((k,n)->{
            if(j.plan.infinite()&&TicketPlan.water(k))return;
            if(TicketPlan.medium(k)!=Medium.ITEM)
                drop(Rack.recoveryCell(TicketPlan.fluid(k)?"t1_fluid_cell":"t1_heat_cell",TicketPlan.material(k),n));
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
                int next=j.run.next(m.kind(),m.grade.tier(),step->IndustrialOrders.accepts(m,step));
                if(next<0)continue;
                int ticks=m.kind()==Kind.HEATER?j.plan.steps().get(next).outputs().get(TicketPlan.heat()):m.kind().ticks;
                var contract=m.rack==null?null:m.rack.contract();
                if(m.rack!=null&&contract==null)continue;
                var ticket=new Order(Radio.Site.of(node),contract==null?ticks:contract.ticks());
                if(contract!=null){ticket.moduleEnergy=contract.energy();ticket.moduleXp=contract.xp();}
                ticket.job=entry.getKey();
                ticket.lease=UUID.randomUUID();
                ticket.copies=j.run.assignReady(ticket.lease,next,m.grade.copies());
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
            info.add(jobText(TicketPlan.fluid(j.plan.target())?"summaryMB":"summary",j.plan.requested(),j.plan.made(),j.plan.made()-j.plan.requested()));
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
            for(var e:j.holdings().entrySet()){
                if(info.size()>=15){info.add(Component.literal("…"));break;}
                info.add(TicketPlan.amount(e.getKey(),e.getValue()));
            }
            out.add(new TerminalPackets.JobLine(id,TicketPlan.label(j.plan.target()),j.run.count(),
                    j.plan.steps().size(),status,info));
        });
        return out;
    }
}
