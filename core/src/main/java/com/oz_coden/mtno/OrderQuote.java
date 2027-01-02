package com.oz_coden.mtno;

import java.math.BigInteger;
import java.util.*;
import com.oz_coden.mtno.ProductionPlan.Recipe;
import static java.math.BigInteger.*;

/**
 * Read-only quote for a new production order. The caller selects one recipe
 * per product and passes only currently unreserved stock. No incoming stock,
 * growth estimates or inventory mutations enter this calculation.
 */
public final class OrderQuote {
    private OrderQuote(){}
    public enum Status { READY, MISSING, NO_RECIPE, CYCLE, LIMIT }
    public record Step<K>(K product, BigInteger batches, BigInteger output, BigInteger surplus){}
    public record Result<K>(Status status, List<Step<K>> steps, Map<K,BigInteger> requiredStock,
                            Map<K,BigInteger> missing, K blockedAt) {
        public Result {
            steps=List.copyOf(steps);
            requiredStock=Map.copyOf(requiredStock);
            missing=Map.copyOf(missing);
        }
    }
    private static final class Graph<K> {
        final Map<K,Recipe<K>> routes;
        final Set<K> active=new HashSet<>();
        final Set<K> done=new HashSet<>();
        final List<K> order=new ArrayList<>();
        int remaining=8192;
        Graph(Map<K,Recipe<K>> routes){this.routes=routes;}
        Result<K> visit(K item){
            if(--remaining<0||active.size()>=64)return failed(Status.LIMIT,item);
            if(done.contains(item))return null;
            if(!active.add(item))return failed(Status.CYCLE,item);
            Recipe<K> recipe=routes.get(item);
            if(recipe!=null)for(K in:recipe.inputs().keySet()){
                Result<K> error=visit(in);
                if(error!=null)return error;
            }
            active.remove(item);
            done.add(item);
            order.add(item);
            return null;
        }
    }
    private static <K> Result<K> failed(Status status,K item){
        return new Result<>(status,List.of(),Map.of(),Map.of(),item);
    }
    public static <K> Result<K> quote(K product, BigInteger requested, Map<K,BigInteger> available,
                                      Map<K,Recipe<K>> routes){
        Objects.requireNonNull(product);
        if(requested.signum()<=0)throw new IllegalArgumentException("Positive quantity required");
        Recipe<K> root=routes.get(product);
        // Source recipes with no inputs (such as growers) are not dispatchable.
        if(root==null||root.inputs().isEmpty())return failed(Status.NO_RECIPE,product);
        Graph<K> graph=new Graph<>(routes);
        Result<K> invalid=graph.visit(product);
        if(invalid!=null)return invalid;
        Map<K,BigInteger> need=new HashMap<>(), take=new HashMap<>(), missing=new HashMap<>();
        List<Step<K>> steps=new ArrayList<>();
        need.put(product,requested);
        // Visit all consumers before their inputs. Siblings then share a single
        // rounded batch and cannot independently spend the same stock.
        for(int i=graph.order.size()-1;i>=0;i--){
            K key=graph.order.get(i);
            BigInteger amount=need.getOrDefault(key,ZERO);
            if(amount.signum()==0)continue;
            if(!product.equals(key)){
                BigInteger stock=available.getOrDefault(key,ZERO);
                if(stock.signum()<0)throw new IllegalArgumentException("Negative stock");
                BigInteger n=stock.min(amount);
                if(n.signum()>0)take.put(key,n);
                amount=amount.subtract(n);
            }
            if(amount.signum()==0)continue;
            Recipe<K> recipe=routes.get(key);
            if(recipe==null||recipe.inputs().isEmpty()){
                missing.put(key,amount);
                continue;
            }
            BigInteger unit=valueOf(recipe.yieldSize());
            BigInteger batches=amount.subtract(ONE).divide(unit).add(ONE);
            BigInteger output=batches.multiply(unit);
            steps.add(new Step<>(key,batches,output,output.subtract(amount)));
            recipe.inputs().forEach((k,n)->need.merge(k,batches.multiply(valueOf(n)),BigInteger::add));
        }
        Collections.reverse(steps);
        return new Result<>(missing.isEmpty()?Status.READY:Status.MISSING,steps,take,missing,null);
    }
}
