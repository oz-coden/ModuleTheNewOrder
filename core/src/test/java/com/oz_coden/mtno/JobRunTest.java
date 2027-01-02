package com.oz_coden.mtno;

import java.util.*;
import com.oz_coden.mtno.JobGraph.Step;

public final class JobRunTest {
    private static void check(boolean value){
        if(!value)throw new AssertionError();
    }
    private static UUID token(long i){return new UUID(1,i);}
    private static final Step<String> SPLIT=new Step<>(Kind.ELECTROLYZER,1,
            Map.of("water",1_000_000),Map.of("H",1_000_000,"O",500_000));
    private static final Step<String> USE=new Step<>(Kind.REACTOR,1,
            Map.of("H",750_000,"O",375_000),Map.of("product",1));

    private static void large(){
        var steps=new ArrayList<Step<String>>();
        for(int i=0;i<128;i++)steps.addAll(List.of(SPLIT,SPLIT,SPLIT,USE,USE,USE,USE));
        var run=new JobRun<>(Map.of("water",384_000_000),steps);
        check(run.waiting()==384&&run.blocked()==512);
        check(run.assign(token(1),Kind.ELECTROLYZER,1,1)==1);
        check(run.assign(token(2),Kind.ELECTROLYZER,1,Integer.MAX_VALUE)==383);
        check(run.finish(token(2))&&!run.finish(token(2)));
        check(run.waiting()==510&&run.blocked()==2);
        check(run.assign(token(3),Kind.REACTOR,1,999)==510);
        check(run.finish(token(3))&&run.finish(token(1)));
        check(run.assign(token(4),Kind.REACTOR,1,999)==2&&run.finish(token(4)));
        check(run.finished()&&run.recover().equals(Map.of("product",512)));
        // Counts at the int boundary must not allocate a matching array.
        var max=new Step<>(Kind.ROLLER,1,Map.of("a",Integer.MAX_VALUE),Map.of("b",Integer.MAX_VALUE));
        var graph=new JobGraph<>(Map.of("a",Integer.MAX_VALUE),List.of(max));
        check(graph.complete(0)&&graph.recover().equals(Map.of("b",Integer.MAX_VALUE)));
        try{new JobGraph<>(Map.of("a",Integer.MAX_VALUE,"b",1),List.of(max));throw new AssertionError();}
        catch(ArithmeticException expected){}
    }

    private static void replay(){
        var initial=Map.of("water",3_000_000);
        var steps=List.of(SPLIT,SPLIT,SPLIT,USE,USE,USE,USE);
        var run=new JobRun<>(initial,steps);
        check(run.assign(token(0),Kind.REACTOR,1,1)==0);
        check(run.assign(token(1),Kind.ELECTROLYZER,1,2)==2);
        check(run.assign(token(1),Kind.ELECTROLYZER,1,1)==0);
        check(run.finish(token(1))&&run.waiting()==3&&run.blocked()==2);
        check(run.assign(token(2),Kind.REACTOR,1,4)==2);
        var restored=new JobRun<>(initial,steps,run.completed(),false);
        check(!restored.restore(token(9),new int[]{2,3})&&!restored.restore(token(9),new int[]{3,3}));
        check(!restored.restore(token(9),new int[]{0})&&!restored.restore(token(9),new int[]{6}));
        run.forEachLease((id,units)->{check(restored.restore(id,units));units[0]=0;});
        check(restored.active()==2&&restored.waiting()==1&&!restored.restore(token(9),new int[]{3}));
        check(!restored.retain(Set.of(token(2)))&&restored.retain(Set.of()));
        check(!restored.finish(token(2))&&restored.waiting()==3&&restored.firstWaiting()==2);
        check(restored.assign(token(3),Kind.REACTOR,1,2)==2&&restored.finish(token(3)));
        check(restored.assign(token(4),Kind.ELECTROLYZER,1,1)==1);
        restored.cancel();
        check(!restored.finish(token(4))&&restored.firstWaiting()==-1&&restored.returning());
        var refund=new JobRun<>(initial,steps,restored.completed(),true);
        check(refund.returning()&&refund.assign(token(5),Kind.ELECTROLYZER,1,1)==0);
        check(refund.recover().equals(Map.of("H",500000,"O",250000,"water",1000000,"product",2)));
        try{new JobRun<>(initial,steps,BitSet.valueOf(new long[]{8}),false);throw new AssertionError();}
        catch(IllegalArgumentException expected){}
    }

    private static void tiers(){
        var high=new Step<>(Kind.ASSEMBLER,7,Map.of("x",1),Map.of("y",1));
        var low=new Step<>(Kind.ASSEMBLER,1,Map.of("x",1),Map.of("z",1));
        var run=new JobRun<>(Map.of("x",4),List.of(high,low,high,low));
        check(run.next(Kind.ASSEMBLER,6)==1&&run.next(Kind.ASSEMBLER,7)==0);
        check(run.assign(token(0),Kind.ASSEMBLER,7,20)==2);
        check(run.assign(token(1),Kind.ASSEMBLER,1,20)==2);
        check(run.finish(token(1))&&run.finish(token(0)));
        check(run.recover().equals(Map.of("y",2,"z",2)));
    }

    public static void main(String[] args){
        large();replay();tiers();
        System.out.println("JobRun: 384,000,000 mB, multi-source batches, lease recovery, cancellation and tiers passed");
    }
}
