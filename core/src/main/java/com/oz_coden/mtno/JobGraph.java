package com.oz_coden.mtno;

import java.util.*;

/**
 * Compile a validated, serial crafting trace to independent work units.
 * Each unit of stock belongs to exactly one consumer. A later consumer
 * cannot starve an earlier one even if workers finish in reverse order.
 * Only completed conversions change the recoverable balance.
 */
public final class JobGraph<K> {
    public record Step<K>(Kind machine,int tier,Map<K,Integer> inputs,Map<K,Integer> outputs) {
        public Step {
            inputs=Map.copyOf(inputs);
            outputs=Map.copyOf(outputs);
            if(tier<1||tier>7||inputs.isEmpty()||outputs.isEmpty()
                    ||inputs.values().stream().anyMatch(n->n<=0)||outputs.values().stream().anyMatch(n->n<=0))
                throw new IllegalArgumentException("Invalid step");
        }
    }
    public final List<Step<K>> steps;
    private final Map<K,Integer> balance=new LinkedHashMap<>();
    private final List<BitSet> requires=new ArrayList<>();
    private final BitSet done=new BitSet();
    public JobGraph(Map<K,Integer> reserved,List<Step<K>> operations){
        steps=List.copyOf(operations);
        balance.putAll(reserved);
        Map<K,Deque<Integer>> sources=new HashMap<>();
        reserved.forEach((key,n)->sources.put(key,new ArrayDeque<>(Collections.nCopies(n,-1))));
        for(int i=0;i<steps.size();i++){
            Step<K> step=steps.get(i);
            BitSet deps=new BitSet();
            for(var input:step.inputs.entrySet()){
                var q=sources.get(input.getKey());
                if(q==null||q.size()<input.getValue())throw new IllegalArgumentException("Unfunded input");
                for(int n=input.getValue();n>0;n--){
                    int from=q.removeFirst();
                    if(from>=0)deps.set(from);
                }
            }
            requires.add(deps);
            for(var out:step.outputs.entrySet())
                sources.computeIfAbsent(out.getKey(),k->new ArrayDeque<>()).addAll(Collections.nCopies(out.getValue(),i));
        }
    }
    public boolean ready(int i){
        if(done.get(i))return false;
        var targets=requires.get(i);
        for(int j=targets.nextSetBit(0);j>=0;j=targets.nextSetBit(j+1))if(!done.get(j))return false;
        return true;
    }
    public boolean complete(int i){
        if(!ready(i))return false;
        Step<K> step=steps.get(i);
        step.inputs.forEach((key,n)->{
            if(balance.merge(key,-n,Integer::sum)==0)balance.remove(key);
        });
        step.outputs.forEach((key,n)->balance.merge(key,n,Integer::sum));
        done.set(i);
        return true;
    }
    public int count(){return done.cardinality();}
    public boolean finished(){return count()==steps.size();}
    public BitSet completed(){return (BitSet)done.clone();}
    public Map<K,Integer> recover(){return Map.copyOf(balance);}
}
