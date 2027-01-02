package com.oz_coden.mtno;
import java.util.*;
import com.oz_coden.mtno.ModuleFlow.Row;
public class ModuleFlowTest{
    private static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        var a=new Row<>(Map.of("ore",1),"dust",2,1);
        var b=new Row<>(Map.of("dust",1),"ingot",1,4);
        var c=new Row<>(Map.of("ingot",3,"flux",1),"alloy",2,2);
        var d=new Row<>(Map.of("alloy",1,"ingot",1),"gear",1,1);
        var rows=List.of(c,b,a);
        check(Arrays.equals(ModuleFlow.balance(rows,Set.of()),new int[]{33,50,100}));
        check(Arrays.equals(ModuleFlow.balance(rows,Set.of("dust")),new int[]{67,100,100}));
        var job=ModuleFlow.compile(rows).orElseThrow();
        check(job.count()==4&&job.inputs().equals(Map.of("ore",3,"flux",2))&&job.runs().equals(List.of(2,6,3)));
        check(ModuleFlow.compile(List.of(d,c,b,a)).orElseThrow().runs().equals(List.of(4,2,10,5)));
        check(ModuleFlow.compile(List.of(a,a)).isEmpty());
        check(ModuleFlow.compile(List.of(a,c)).isEmpty());
        check(ModuleFlow.compile(List.of(a,new Row<>(Map.of("dust",1),"ore",1,1))).isEmpty());
        System.out.println("ModuleFlowTest passed");
    }
}
