package com.oz_coden.mtno;

import java.util.*;
import java.util.function.BiConsumer;
import com.oz_coden.mtno.JobGraph.Step;

/**
 * Server-side scheduler independent of blocks, inventories and clocks.
 * A worker only owns a revocable lease. All recoverable resources remain here.
 */
public final class JobRun<K> {
    private final JobGraph<K> graph;
    private final Map<UUID,int[]> leases=new LinkedHashMap<>();
    // One queue per exact recipe, indexed by its earliest ready operation.
    private final Map<Step<K>,NavigableSet<Integer>> groups=new HashMap<>();
    private final Map<Kind,Map<Integer,NavigableSet<Integer>>> heads=new EnumMap<>(Kind.class);
    private int waiting,active;
    private boolean cancelled;

    public JobRun(Map<K,Integer> reserved,List<Step<K>> steps){
        this(reserved,steps,new BitSet(),false);
    }

    public JobRun(Map<K,Integer> reserved,List<Step<K>> steps,BitSet completed,boolean cancelled){
        graph=new JobGraph<>(reserved,steps);
        if(completed.length()>steps.size())throw new IllegalArgumentException("Unknown completed operation");
        this.cancelled=cancelled;
        // Step order is topological, even when execution order was different.
        for(int i=0;i<steps.size();i++){
            if(completed.get(i)){
                if(!graph.complete(i))throw new IllegalArgumentException("Incomplete dependencies");
            }else if(!cancelled&&graph.ready(i))enqueue(i);
        }
    }

    private NavigableSet<Integer> index(Step<K> step){
        return heads.computeIfAbsent(step.machine(),k->new HashMap<>())
            .computeIfAbsent(step.tier(),k->new TreeSet<>());
    }
    private void enqueue(int i){
        var step=graph.steps.get(i);
        var group=groups.computeIfAbsent(step,k->new TreeSet<>());
        if(!group.isEmpty())index(step).remove(group.first());
        group.add(i);
        index(step).add(group.first());
        waiting++;
    }
    /** At most seven tier heads are examined, irrespective of the trace length. */
    public int next(Kind kind,int tier){
        return next(kind,tier,step->true);
    }
    public int next(Kind kind,int tier,java.util.function.Predicate<Step<K>> accepts){
        var tiers=heads.get(kind);
        if(tiers==null)return -1;
        int best=Integer.MAX_VALUE;
        for(int t=1;t<=Math.min(7,tier);t++){
            var queue=tiers.get(t);
            if(queue!=null)for(int i:queue){
                if(i>=best)break;
                if(accepts.test(graph.steps.get(i))){best=i;break;}
            }
        }
        return best==Integer.MAX_VALUE?-1:best;
    }
    public int firstWaiting(){
        int first=Integer.MAX_VALUE;
        for(Kind kind:heads.keySet()){
            int i=next(kind,7);
            if(i>=0)first=Math.min(first,i);
        }
        return first==Integer.MAX_VALUE?-1:first;
    }
    public int assign(UUID id,Kind kind,int tier,int capacity){
        return assignReady(id,next(kind,tier),capacity);
    }
    public int assignReady(UUID id,int first,int capacity){
        if(capacity<1||leases.containsKey(Objects.requireNonNull(id)))return 0;
        if(first<0)return 0;
        var step=graph.steps.get(first);
        var group=groups.get(step);
        if(group==null||first!=group.first())return 0;
        int[] units=new int[Math.min(group.size(),capacity)];
        index(step).remove(first);
        for(int i=0;i<units.length;i++)units[i]=group.pollFirst();
        register(id,units,step,group);
        return units.length;
    }

    /** Reject stale, overlapping or mixed leases without mutating the ready queues. */
    public boolean restore(UUID id,int[] units){
        if(units.length==0||units.length>waiting||leases.containsKey(Objects.requireNonNull(id)))return false;
        int first=units[0];
        if(first<0||first>=graph.steps.size())return false;
        var step=graph.steps.get(first);
        var group=groups.get(step);
        if(group==null)return false;
        int previous=-1;
        for(int unit:units){
            if(unit<=previous||!group.contains(unit))return false;
            previous=unit;
        }
        index(step).remove(group.first());
        for(int unit:units)group.remove(unit);
        register(id,units.clone(),step,group);
        return true;
    }
    private void register(UUID id,int[] units,Step<K> step,NavigableSet<Integer> group){
        if(group.isEmpty())groups.remove(step);
        else index(step).add(group.first());
        leases.put(id,units);
        waiting-=units.length;
        active+=units.length;
    }
    public Step<K> leasedStep(UUID id){
        var units=leases.get(id);
        return units==null?null:graph.steps.get(units[0]);
    }
    public int copies(UUID id){var units=leases.get(id);return units==null?0:units.length;}
    public boolean finish(UUID id){
        var units=leases.remove(id);
        if(units==null)return false;
        active-=units.length;
        graph.completeBatch(units,this::enqueue);
        return true;
    }
    public boolean retain(Set<UUID> connected){
        boolean changed=false;
        var it=leases.entrySet().iterator();
        while(it.hasNext()){
            var entry=it.next();
            if(connected.contains(entry.getKey()))continue;
            int[] units=entry.getValue();
            it.remove();
            active-=units.length;
            for(int unit:units)enqueue(unit);
            changed=true;
        }
        return changed;
    }
    public void cancel(){
        cancelled=true;
        leases.clear();groups.clear();heads.clear();
        active=waiting=0;
    }
    public void forEachLease(BiConsumer<UUID,int[]> sink){
        leases.forEach((id,units)->sink.accept(id,units.clone()));
    }
    public boolean owns(UUID lease){return leases.containsKey(lease);}
    public boolean cancelled(){return cancelled;}
    public boolean finished(){return graph.finished();}
    public boolean returning(){return cancelled||finished();}
    public int active(){return active;}
    public int waiting(){return waiting;}
    public int blocked(){return cancelled?0:graph.steps.size()-count()-active-waiting;}
    public int count(){return graph.count();}
    public BitSet completed(){return graph.completed();}
    public Map<K,Integer> recover(){return graph.recover();}
}
