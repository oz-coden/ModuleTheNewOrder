package com.oz_coden.mtno;

import java.util.*;

/** A configuration snapshot. No world, storage or clock access. */
public final class ModuleFlow {
    private ModuleFlow(){}
    public record Row<K>(Map<K,Integer> cost,K output,int amount,double operations){
        public Row {
            cost=Map.copyOf(cost);
            if(amount<1||!Double.isFinite(operations)||operations<=0||cost.values().stream().anyMatch(n->n<1))
                throw new IllegalArgumentException("invalid process");
        }
    }
    public record Recipe<K>(Map<K,Integer> inputs,K output,int count,List<Integer> runs){}

    /** Reduce surplus along the graph, never overclock a row. Bound convergence for forks. */
    public static <K> int[] balance(List<Row<K>> rows,Set<K> imports){
        int n=rows.size();
        double[] ratio=new double[n];
        Arrays.fill(ratio,1);
        for(int pass=0;pass<2*n;pass++){
            Map<K,Double> made=new HashMap<>(),used=new HashMap<>();
            for(int i=0;i<n;i++){
                var r=rows.get(i);
                double speed=r.operations*ratio[i];
                made.merge(r.output,speed*r.amount,Double::sum);
                r.cost.forEach((k,v)->used.merge(k,speed*v,Double::sum));
            }
            boolean stable=true;
            for(int i=0;i<n;i++){
                var r=rows.get(i);
                double factor=1;
                if(used.containsKey(r.output))factor=Math.min(factor,used.get(r.output)/made.get(r.output));
                for(K key:r.cost.keySet())if(!imports.contains(key)&&made.containsKey(key))
                    factor=Math.min(factor,made.get(key)/used.get(key));
                ratio[i]=Math.max(0.01,ratio[i]*factor);
                stable&=factor>=0.999999;
            }
            if(stable)break;
        }
        return Arrays.stream(ratio).mapToInt(v->(int)Math.round(100*v)).toArray();
    }

    /** Compile an exact single-output batch. All intermediate counts must cancel.
     * Reject ambiguous producers, cycles and disconnected graphs, without touching stock. */
    public static <K> Optional<Recipe<K>> compile(List<Row<K>> rows){
        Set<K> outputs=new LinkedHashSet<>(),used=new HashSet<>();
        for(var r:rows){
            if(!outputs.add(r.output)||r.cost.isEmpty())return Optional.empty();
            used.addAll(r.cost.keySet());
        }
        var finals=outputs.stream().filter(k->!used.contains(k)).toList();
        if(finals.size()!=1)return Optional.empty();
        K product=finals.get(0);
        var need=new LinkedHashMap<K,Integer>();
        need.put(product,1);
        int count=1;
        var runs=new Integer[rows.size()];
        Arrays.fill(runs,0);
        while(!outputs.isEmpty()){
            int i=0;
            for(;i<rows.size();i++){
                K key=rows.get(i).output;
                if(outputs.contains(key)&&need.containsKey(key)&&rows.stream().noneMatch(
                        r->outputs.contains(r.output)&&r.cost.containsKey(key)))break;
            }
            if(i==rows.size())return Optional.empty();
            var row=rows.get(i);
            int wanted=need.remove(row.output);
            int scale=row.amount/java.math.BigInteger.valueOf(wanted).gcd(java.math.BigInteger.valueOf(row.amount)).intValueExact();
            if(count>512/scale)return Optional.empty();
            count*=scale;
            for(int j=0;j<runs.length;j++){
                if(runs[j]>65536/scale)return Optional.empty();
                runs[j]*=scale;
            }
            for(var e:need.entrySet()){
                if(e.getValue()>65536/scale)return Optional.empty();
                e.setValue(e.getValue()*scale);
            }
            runs[i]=(int)((long)wanted*scale/row.amount);
            for(var e:row.cost.entrySet()){
                long units=need.getOrDefault(e.getKey(),0)+(long)e.getValue()*runs[i];
                if(units>65536)return Optional.empty();
                need.put(e.getKey(),(int)units);
            }
            outputs.remove(row.output);
        }
        return Optional.of(new Recipe<>(Map.copyOf(need),product,count,List.of(runs)));
    }
}
