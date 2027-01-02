package com.oz_coden.mtno;

import java.util.*;
import java.util.function.ToLongFunction;
import com.oz_coden.mtno.JobGraph.Step;

/** Finite-stock planning for recipes with co-products. All quantities use
 * their native units. Only the caller supplies routes, in preference order. */
public final class IndustrialPlan<K> {
    public record Quote<K>(Map<K,Integer> claim,List<Step<K>> steps,int made){}
    public record Gap<K>(K key,int missing){}
    private final Map<K,List<Step<K>>> routes=new HashMap<>();
    private final ToLongFunction<K> stock;
    private final K heat;
    private final boolean heater;
    private final int limit;
    private int attempts;
    private boolean limited;
    private Gap<K> gap;
    private int gapDepth;
    private final Map<K,Integer> claim=new LinkedHashMap<>(),extra=new HashMap<>();
    private final List<Step<K>> steps=new ArrayList<>();
    private final Set<K> path=new HashSet<>();

    public IndustrialPlan(ToLongFunction<K> stock,K heat,boolean heater,int limit){
        this.stock=stock;this.heat=heat;this.heater=heater;this.limit=limit;
    }
    public void add(Step<K> step){
        for(K product:step.outputs().keySet())
            routes.computeIfAbsent(product,k->new ArrayList<>()).add(step);
    }
    public Gap<K> gap(){return gap;}
    public boolean limited(){return limited;}
    private void reset(){
        steps.clear();claim.clear();extra.clear();path.clear();
        gap=null;gapDepth=0;attempts=0;limited=false;
    }
    /** Fund missing craft ingredients together, after protecting stock already
     * allocated to other slots. Do not dismantle an ancestor to pay for itself. */
    public Quote<K> supply(Map<K,Integer> needs,Map<K,Integer> reserved,Set<K> ancestors){
        reset();
        claim.putAll(reserved);
        path.addAll(ancestors);
        for(var e:needs.entrySet())if(!take(e.getKey(),e.getValue()))return null;
        return new Quote<>(Map.copyOf(claim),List.copyOf(steps),0);
    }
    public Quote<K> quote(K target,int n){
        reset();
        if(n<1||!make(target,n))return null;
        return new Quote<>(Map.copyOf(claim),List.copyOf(steps),extra.get(target));
    }
    private boolean take(K key,int n){
        if(path.contains(key))return false;
        int spare=extra.getOrDefault(key,0);
        int used=Math.min(spare,n);
        if(used>0)extra.put(key,spare-used);
        n-=used;
        if(n==0)return true;
        long available=stock.applyAsLong(key)-claim.getOrDefault(key,0);
        int held=(int)Math.min(Math.max(0,available),n);
        if(held>0)claim.merge(key,held,Math::addExact);
        n-=held;
        if(n==0)return true;
        if(!make(key,n))return false;
        extra.merge(key,-n,Math::addExact);
        return true;
    }
    private boolean make(K key,int n){
        if(path.size()>=24||++attempts>8192){limited=true;return false;}
        if(!path.add(key))return false;
        try{
            if(key.equals(heat)&&heater){
                if(steps.size()>=limit){limited=true;return false;}
                steps.add(new Step<>(Kind.HEATER,1,Map.of(),Map.of(heat,n)));
                extra.merge(heat,n,Math::addExact);
                return true;
            }
            for(var recipe:routes.getOrDefault(key,List.of())){
                if(++attempts>8192){limited=true;return false;}
                int runs=1+(n-1)/recipe.outputs().get(key);
                int start=steps.size();
                if(runs>limit-start){limited=true;continue;}
                var before=new LinkedHashMap<>(claim);
                var spare=new HashMap<>(extra);
                boolean ok=true;
                for(var input:recipe.inputs().entrySet()){
                    if(!take(input.getKey(),Math.multiplyExact(input.getValue(),runs))){
                        ok=false;break;
                    }
                }
                if(ok&&steps.size()+runs<=limit){
                    for(var out:recipe.outputs().entrySet())
                        extra.merge(out.getKey(),Math.multiplyExact(out.getValue(),runs),Math::addExact);
                    steps.addAll(Collections.nCopies(runs,recipe));
                    return true;
                }
                if(ok)limited=true;
                steps.subList(start,steps.size()).clear();
                claim.clear();claim.putAll(before);
                extra.clear();extra.putAll(spare);
            }
            if(path.size()>gapDepth){gapDepth=path.size();gap=new Gap<>(key,n);}
            return false;
        }finally{path.remove(key);}
    }
}
