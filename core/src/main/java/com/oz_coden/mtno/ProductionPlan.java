package com.oz_coden.mtno;

import java.util.*;

/**
 * One scheduling pass, independent of the world and inventory format.
 * Real stock can start jobs. In-flight stock can only satisfy forecasts.
 * Call request in priority order, using a fresh view at each dispatch.
 */
public final class ProductionPlan<T> {
    public enum State { READY, RUNNING, WAITING, MISSING, CYCLE, FULL, SIGNAL, PAUSED, POWER, NETWORK, BUSY, LIMIT }
    public record Result<T>(State state,T item) {}
    public record Recipe<T>(Map<T,Integer> inputs,int yieldSize) {
        public Recipe {
            inputs=Map.copyOf(inputs);
            if(yieldSize<=0||inputs.values().stream().anyMatch(n->n<=0))throw new IllegalArgumentException();
        }
    }
    public record Started(int batches,State state) {}
    public interface Dispatch<T> {
        Started start(T product,int batches,boolean intermediate);
    }
    private final Map<T,Recipe<T>> recipes;
    private final Map<T,Long> available,future;
    private final Dispatch<T> dispatch;
    private final Set<T> safe=new HashSet<>();
    private int visits;
    public ProductionPlan(Map<T,Recipe<T>> recipes,Map<T,Long> stock,Map<T,Long> pending,Dispatch<T> dispatch){
        this.recipes=recipes;available=new HashMap<>(stock);future=new HashMap<>(pending);this.dispatch=dispatch;
    }
    private long take(Map<T,Long> source,T item,long n){
        long have=source.getOrDefault(item,0L),used=Math.min(have,n);
        if(used>0)source.put(item,have-used);
        return n-used;
    }
    // Reject a cycle even when there is enough seed stock for the first round trip.
    private Result<T> validate(T item,Set<T> path){
        if(safe.contains(item)||!recipes.containsKey(item))return null;
        if(path.size()>=64)return new Result<>(State.LIMIT,item);
        if(!path.add(item))return new Result<>(State.CYCLE,item);
        for(T in:recipes.get(item).inputs.keySet()){
            var problem=validate(in,path);
            if(problem!=null)return problem;
        }
        path.remove(item);safe.add(item);return null;
    }
    public Result<T> request(T item,long goal){
        if(goal<=0)throw new IllegalArgumentException();
        var problem=validate(item,new HashSet<>());
        if(problem!=null)return problem;
        visits=0;
        return supply(item,goal,false);
    }
    private Result<T> supply(T item,long amount,boolean intermediate){
        if(++visits>4096)return new Result<>(State.LIMIT,item);
        long missing=take(available,item,amount);
        if(missing==0)return new Result<>(State.READY,item);
        missing=take(future,item,missing);
        if(missing==0)return new Result<>(State.RUNNING,item);
        var recipe=recipes.get(item);
        if(recipe==null)return new Result<>(State.MISSING,item);
        int unit=recipe.yieldSize;
        int wanted=(int)Math.min(Integer.MAX_VALUE,1+(missing-1)/unit);
        int possible=wanted;
        for(var cost:recipe.inputs.entrySet())
            possible=(int)Math.min(possible,available.getOrDefault(cost.getKey(),0L)/cost.getValue());
        var start=possible==0?new Started(0,State.WAITING):dispatch.start(item,possible,intermediate);
        if(start.batches<0||start.batches>possible)throw new IllegalStateException("Invalid batch");
        for(var cost:recipe.inputs.entrySet())
            take(available,cost.getKey(),(long)start.batches*cost.getValue());
        long extra=(long)start.batches*unit-missing;
        if(extra>0)future.put(item,extra);
        Result<T> result=new Result<>(start.batches>0?State.RUNNING:start.state,item);
        // Reserve prerequisites for unstarted batches. Higher priority goals
        // keep their share of ingredients even if another input is still missing.
        int rest=wanted-start.batches;
        if(rest>0)for(var cost:recipe.inputs.entrySet()){
            var child=supply(cost.getKey(),(long)rest*cost.getValue(),true);
            if(child.state==State.LIMIT)return child;
            if(possible==0&&child.state!=State.READY&&
                    (result.state==State.WAITING||result.state==State.RUNNING))result=child;
        }
        return result;
    }
}
