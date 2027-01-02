package com.oz_coden.mtno;

import java.util.*;
import com.oz_coden.mtno.JobGraph.Step;
import static com.oz_coden.mtno.Kind.*;

public final class IndustrialPlanTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    static IndustrialPlan<String> plant(Map<String,Integer> stock,boolean heater){
        var plan=new IndustrialPlan<String>(k->stock.getOrDefault(k,0),"HU",heater,512);
        plan.add(new Step<>(ELECTROLYZER,1,Map.of("pure",1000),Industry.SPLIT.outputs()));
        plan.add(new Step<>(DISTILLER,1,Map.of("water",1000,"HU",640),Map.of("pure",1000)));
        plan.add(new Step<>(WASHER,1,Map.of("ore",1,"water",250),Map.of("washed",1)));
        plan.add(new Step<>(CENTRIFUGE,1,Map.of("washed",1),Map.of("rich",1)));
        plan.add(new Step<>(REACTOR,1,Map.of("rich",1,"oxygen",50),Map.of("oxide",1)));
        plan.add(new Step<>(REACTOR,1,Map.of("oxide",1,"hydrogen",100),Map.of("dust",5)));
        plan.add(new Step<>(CRUSHER,1,Map.of("rich",1),Map.of("dust",4)));
        plan.add(new Step<>(CRUSHER,1,Map.of("washed",1),Map.of("dust",3)));
        plan.add(new Step<>(CRUSHER,1,Map.of("ore",1),Map.of("dust",2)));
        plan.add(new Step<>(SMELTER,1,Map.of("dust",1),Map.of("ingot",1)));
        plan.add(new Step<>(CRUSHER,1,Map.of("ingot",1),Map.of("dust",1)));
        return plan;
    }
    static Map<String,Integer> run(IndustrialPlan.Quote<String> q){
        var graph=new JobGraph<>(q.claim(),q.steps());
        while(!graph.finished()){
            int done=graph.count();
            for(int i=q.steps().size()-1;i>=0;i--)graph.complete(i);
            check(graph.count()>done);
        }
        return graph.recover();
    }
    public static void main(String[] args){
        for(int i=1;i<=10;i++){
            var p=plant(Map.of("water",1000+i*250,"ore",i,"dust",10,"HU",21),true);
            var q=p.quote("dust",5*i-2);
            check(q.made()==5*i&&q.claim().equals(Map.of("water",1000+i*250,"ore",i,"HU",21)));
            check(q.steps().size()==4*i+3);
            var out=run(q);
            check(out.get("dust")==5*i&&out.getOrDefault("hydrogen",0)==1000-100*i
                    &&out.getOrDefault("oxygen",0)==500-50*i);
        }
        var p=plant(Map.of("ore",1,"water",1250),false);
        check(run(p.quote("dust",4)).equals(Map.of("dust",4)));
        check(p.quote("dust",5)==null);
        check(run(plant(Map.of("washed",1),false).quote("dust",3)).get("dust")==4);
        check(run(plant(Map.of("ore",1),false).quote("dust",2)).get("dust")==2);
        check(plant(Map.of("ingot",8),true).quote("ingot",1)==null);
        check(plant(Map.of("dust",8),true).quote("dust",1)==null);
        check(p.supply(Map.of("ingot",1),Map.of("ore",1),Set.of("bucket"))==null);
        check(p.supply(Map.of("ingot",1),Map.of(),Set.of("dust"))==null);
        check(run(p.supply(Map.of("ingot",3),Map.of(),Set.of("bucket"))).equals(Map.of("ingot",3,"dust",1)));
        check(p.quote("oxygen",512000)==null&&p.limited());
        var split=plant(Map.of("pure",1000),false).quote("oxygen",1);
        check(split.made()==500&&run(split).equals(Industry.SPLIT.outputs()));
        System.out.println("Industrial orders, co-products, heat, fallback, craft funding and cycle checks passed");
    }
}
