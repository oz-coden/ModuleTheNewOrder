package com.oz_coden.mtno;

import com.oz_coden.mtno.ProductionPlan.*;
import java.util.*;

/** No Minecraft classes or recipes are required. */
public final class ProductionPlanTest {
    private static void check(boolean ok){if(!ok)throw new AssertionError();}
    private static Recipe<String> make(String ingredient,int n,int yield){
        return new Recipe<>(Map.of(ingredient,n),yield);
    }
    private static final Map<String,Recipe<String>> chain=Map.of(
        "wire",make("plate",1,4),"plate",make("bar",1,1),"bar",make("dust",1,1),
        "dust",make("raw",1,2),"raw",new Recipe<>(Map.of(),1));
    public static void main(String[] args){
        int checks=0;
        for(int goal=1;goal<=80;goal++)for(int have=0;have<=40;have++)
            for(int pending=0;pending<=12;pending++)for(int dust=0;dust<4;dust++){
                Map<String,Integer> started=new HashMap<>();
                var plan=new ProductionPlan<>(chain,Map.of("wire",(long)have,"dust",(long)dust),
                    Map.of("wire",(long)pending),(item,n,mid)->{
                        started.merge(item,n,Integer::sum);
                        return new Started(n,State.RUNNING);
                    });
                plan.request("wire",goal);
                int plates=(Math.max(0,goal-have-pending)+3)/4;
                check(started.getOrDefault("bar",0)==Math.min(plates,dust));
                check(started.getOrDefault("raw",0)==(Math.max(0,plates-dust)+1)/2);
                check(!started.containsKey("wire"));checks++;
            }
        var loop=new ProductionPlan<>(Map.of("a",make("b",1,1),"b",make("a",1,1)),Map.of("b",99L),
                Map.of(),(item,n,mid)->{throw new AssertionError("Cycle");});
        check(loop.request("a",1).state()==State.CYCLE);
        var large=new ProductionPlan<>(chain,Map.of(),Map.of(),(item,n,mid)->{
            check(item.equals("raw")&&n==1073741824);return new Started(9,State.RUNNING);
        });
        check(large.request("wire",Long.MAX_VALUE).state()==State.RUNNING);
        var priority=new ProductionPlan<>(chain,Map.of("plate",4L),Map.of(),(item,n,mid)->{
            if(item.equals("wire"))check(n==1);return new Started(n,State.RUNNING);
        });
        check(priority.request("plate",3).state()==State.READY);
        priority.request("wire",16);
        System.out.println(checks+" stock scenarios plus cycle, priority and long target passed");
    }
}
