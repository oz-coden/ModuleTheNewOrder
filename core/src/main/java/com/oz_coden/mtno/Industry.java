package com.oz_coden.mtno;

import java.util.*;
import java.util.function.ToLongFunction;

/** Portable process catalogue. Item keys are local names, fluids use mB, heat uses HU.
 * All amounts are per operation. No inventory or registry objects cross this boundary. */
public final class Industry {
    private Industry(){}
    public static final List<String> ORES=List.of("iron","copper","gold","tin","lead","silver","nickel","zinc","aluminum");
    private static final List<String> TRACES=List.of("nickel","gold","silver","iron","silver","lead","iron","copper","tin");
    public record Process(String machine,String feed,String product,int yieldSize,
                          String fluid,int millibuckets,int heat,String trace,int tier) {
        public Process {
            if(yieldSize<1||millibuckets<0||heat<0||tier<1||tier>7||fluid.isEmpty()!=(millibuckets==0))
                throw new IllegalArgumentException("Invalid process");
        }
        public int limit(int copies,int grade,long volume,long hu){
            return limit(copies,grade,volume,hu,heat);
        }
        public int limit(int copies,int grade,long volume,long hu,int heatPerOperation){
            if(grade<tier)return 0;
            if(millibuckets>0)copies=(int)Math.min(copies,volume/millibuckets);
            if(heatPerOperation>0)copies=(int)Math.min(copies,hu/heatPerOperation);
            return copies;
        }
    }
    public static List<Process> refining(){
        var all=new ArrayList<Process>();
        for(int i=0;i<ORES.size();i++){
            String id=ORES.get(i),washed="washed_"+id,ore="concentrate_"+id,oxide="oxide_"+id,dust=id+"_dust";
            all.add(new Process("washer","raw_"+id,washed,1,"water",250,0,"",1));
            all.add(new Process("centrifuge",washed,ore,1,"",0,0,TRACES.get(i)+"_dust",1));
            all.add(new Process("crusher",washed,dust,3,"",0,0,"",1));
            all.add(new Process("crusher",ore,dust,4,"",0,0,"",1));
            all.add(new Process("chemical_reactor",ore,oxide,1,"oxygen",50,0,"",1));
            all.add(new Process("chemical_reactor",oxide,dust,5,"hydrogen",100,0,"",1));
        }
        return List.copyOf(all);
    }
    public record Fraction(long output,int carry){}
    public static Fraction trace(int carry,int copies){
        if(carry<0||carry>=20||copies<0)throw new IllegalArgumentException();
        long units=(long)carry+copies;
        return new Fraction(units/20,(int)(units%20));
    }
    public record Flow(String input,int amount,int heat,Map<String,Integer> outputs){
        public Flow {
            outputs=Map.copyOf(outputs);
            if(amount<1||heat<0||outputs.isEmpty()||outputs.values().stream().anyMatch(n->n<1))
                throw new IllegalArgumentException();
        }
        /** Upper bound before exact cell placement. An infinite source releases no storage. */
        public int limit(int copies,long cap,long free,long hu,boolean infinite,ToLongFunction<String> stock){
            long n=Math.min(copies,stock.applyAsLong(input)/amount);
            if(heat>0)n=Math.min(n,hu/heat);
            long delta=infinite?0:-amount;
            for(var e:outputs.entrySet()){
                delta+=e.getValue();
                long room=Math.max(0,cap-stock.applyAsLong(e.getKey()));
                n=Math.min(n,room/e.getValue());
            }
            if(delta>0)n=Math.min(n,free/delta);
            return (int)n;
        }
    }
    public static final Flow DISTILL=new Flow("water",1000,640,Map.of("distilled_water",1000));
    public static final Flow STEAM=new Flow("water",1000,640,Map.of("steam",1000));
    public static final Flow SPLIT=new Flow("distilled_water",1000,0,Map.of("hydrogen",1000,"oxygen",500));
    public static final List<Long> CAPS=List.of(8000L,64000L,1024000L,Long.MAX_VALUE);
}
