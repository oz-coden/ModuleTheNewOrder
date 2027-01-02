package com.oz_coden.mtno;

import java.util.*;

/**
 * Compile a serial recipe trace into independent operations. A source lot is
 * consumed in FIFO order at compile time. Execution only needs the edges,
 * not one marker per item, millibucket or heat unit.
 */
public final class JobGraph<K> {
    public record Step<K>(Kind machine,int tier,Map<K,Integer> inputs,Map<K,Integer> outputs) {
        public Step {
            Objects.requireNonNull(machine);
            inputs=Map.copyOf(inputs);
            outputs=Map.copyOf(outputs);
            if(tier<1||tier>7||inputs.isEmpty()&&machine!=Kind.HEATER||outputs.isEmpty()
                    ||inputs.values().stream().anyMatch(n->n<=0)||outputs.values().stream().anyMatch(n->n<=0))
                throw new IllegalArgumentException("Invalid step");
        }
    }

    private static final class Lot {
        final int source;
        int left;
        Lot(int source,int left){this.source=source;this.left=left;}
    }

    public final List<Step<K>> steps;
    private final Map<K,Integer> balance=new LinkedHashMap<>();
    private final List<List<Integer>> consumers=new ArrayList<>();
    private final int[] pending;
    private final BitSet done=new BitSet();
    private int completed;

    public JobGraph(Map<K,Integer> reserved,List<Step<K>> operations){
        steps=List.copyOf(operations);
        pending=new int[steps.size()];
        Map<K,Deque<Lot>> sources=new HashMap<>();
        reserved.forEach((key,n)->{
            if(n<=0)throw new IllegalArgumentException("Invalid reservation");
            balance.put(Objects.requireNonNull(key),n);
            sources.computeIfAbsent(key,k->new ArrayDeque<>()).add(new Lot(-1,n));
        });
        // Bound even the peak where independent producers all finish first.
        var peak=new HashMap<>(reserved);
        for(int i=0;i<steps.size();i++){
            var step=steps.get(i);
            consumers.add(new ArrayList<>());
            for(var input:step.inputs.entrySet()){
                var lots=sources.get(input.getKey());
                int need=input.getValue();
                while(need>0){
                    if(lots==null||lots.isEmpty())throw new IllegalArgumentException("Unfunded input");
                    Lot lot=lots.getFirst();
                    int used=Math.min(need,lot.left);
                    need-=used;
                    lot.left-=used;
                    if(lot.left==0)lots.removeFirst();
                    if(lot.source<0)continue;
                    // Multiple co-products of one operation form just one dependency.
                    var children=consumers.get(lot.source);
                    if(children.isEmpty()||children.get(children.size()-1)!=i){
                        children.add(i);
                        pending[i]++;
                    }
                }
            }
            for(var out:step.outputs.entrySet()){
                K key=out.getKey();
                int gain=out.getValue()-step.inputs.getOrDefault(key,0);
                if(gain>0)peak.merge(key,gain,Math::addExact);
                sources.computeIfAbsent(key,k->new ArrayDeque<>()).add(new Lot(i,out.getValue()));
            }
        }
    }

    public boolean ready(int i){return !done.get(i)&&pending[i]==0;}
    public boolean complete(int i){
        if(!ready(i))return false;
        finish(steps.get(i),1);
        unlock(i,n->{});
        return true;
    }

    // All indices in a lease are independent, ready and use the same rule.
    void completeBatch(int[] units,java.util.function.IntConsumer onReady){
        finish(steps.get(units[0]),units.length);
        for(int unit:units)unlock(unit,onReady);
    }
    private void finish(Step<K> step,int copies){
        step.inputs.forEach((key,n)->{
            if(balance.merge(key,-Math.multiplyExact(n,copies),Integer::sum)==0)balance.remove(key);
        });
        step.outputs.forEach((key,n)->balance.merge(key,Math.multiplyExact(n,copies),Math::addExact));
    }
    private void unlock(int i,java.util.function.IntConsumer onReady){
        done.set(i);
        completed++;
        for(int child:consumers.get(i))if(--pending[child]==0)onReady.accept(child);
    }
    public int count(){return completed;}
    public boolean finished(){return completed==steps.size();}
    public BitSet completed(){return (BitSet)done.clone();}
    public Map<K,Integer> recover(){return Map.copyOf(balance);}
}
