package com.oz_coden.mtno;

import java.util.*;
import com.oz_coden.mtno.JobGraph.Step;

public final class JobGraphTest {
    static void check(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args){
        var roll=new Step<>(Kind.ROLLER,1,Map.of("ingot",1),Map.of("plate",1));
        var cut=new Step<>(Kind.CUTTER,1,Map.of("plate",1),Map.of("wire",4));
        var product=new Step<>(Kind.ASSEMBLER,1,Map.of("wire",2,"plate",1),Map.of("coil",1));
        var random=new Random(7113);
        for(int count=1;count<=128;count++){
            var steps=new ArrayList<Step<String>>();
            for(int i=0;i<count;i++)steps.addAll(List.of(roll,cut,roll,product));
            var stock=Map.of("ingot",count*2);
            var job=new JobGraph<>(stock,steps);
            check(!job.complete(1));
            while(!job.finished()){
                var ready=new ArrayList<Integer>();
                for(int i=0;i<steps.size();i++)if(job.ready(i))ready.add(i);
                int i=ready.get(random.nextInt(ready.size()));
                check(job.complete(i)&&!job.complete(i));
                int conserved=0;
                for(var e:job.recover().entrySet()){
                    check(e.getValue()>0);
                    conserved+=e.getValue()*switch(e.getKey()){case "wire"->1;case "coil"->6;default->4;};
                }
                check(conserved==8*count);
                if(job.count()==count*2){
                    var restored=new JobGraph<>(stock,steps);
                    job.completed().stream().forEach(restored::complete);
                    check(restored.recover().equals(job.recover())&&restored.completed().equals(job.completed()));
                }
            }
            check(job.recover().equals(Map.of("coil",count,"wire",2*count)));
        }
        try{new JobGraph<>(Map.of("plate",1),List.of(cut,cut));throw new AssertionError("Double debit");}
        catch(IllegalArgumentException expected){}
        System.out.println("JobGraph: 128 shuffled schedules, partial recovery, replay, conservation passed");
    }
}
