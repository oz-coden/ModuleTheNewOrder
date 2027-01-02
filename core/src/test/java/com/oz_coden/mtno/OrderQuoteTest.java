package com.oz_coden.mtno;

import static java.math.BigInteger.*;
import java.util.*;
import com.oz_coden.mtno.ProductionPlan.Recipe;
import static com.oz_coden.mtno.OrderQuote.Status.*;

public class OrderQuoteTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        var routes=Map.of("wire",new Recipe<>(Map.of("plate",1),4),
                "plate",new Recipe<>(Map.of("iron",1),1),
                "iron",new Recipe<String>(Map.of(),1));
        int checked=0;
        for(int n=1;n<=80;n++)for(int plate=0;plate<=20;plate++)for(int iron=0;iron<=20;iron++){
            var stock=Map.of("wire",valueOf(80),"plate",valueOf(plate),"iron",valueOf(iron));
            var q=OrderQuote.quote("wire",valueOf(n),stock,routes);
            int batches=(n+3)/4,raw=Math.max(0,batches-plate),gap=Math.max(0,raw-iron);
            check(q.status()==(gap==0?READY:MISSING));
            check(q.steps().size()==(raw==0?1:2));
            var end=q.steps().get(q.steps().size()-1);
            check(end.product().equals("wire")&&end.batches().intValueExact()==batches
                    &&end.output().intValueExact()==4*batches&&end.surplus().intValueExact()==4*batches-n);
            check(q.missing().getOrDefault("iron",ZERO).intValueExact()==gap);
            check(!q.requiredStock().containsKey("wire"));
            check(q.requiredStock().getOrDefault("iron",ZERO).intValueExact()==Math.min(raw,iron));
            check(q.requiredStock().getOrDefault("plate",ZERO).intValueExact()==Math.min(plate,batches));
            checked++;
        }
        check(OrderQuote.quote("iron",ONE,Map.of("iron",TEN),routes).status()==NO_RECIPE);
        var shared=Map.of("device",new Recipe<>(Map.of("a",1,"b",1),1),
                "a",new Recipe<>(Map.of("chip",3),1),"b",new Recipe<>(Map.of("chip",3),1),
                "chip",new Recipe<>(Map.of("copper",2,"blue",1),6));
        var q=OrderQuote.quote("device",ONE,Map.of("chip",ONE),shared);
        check(q.status()==MISSING&&q.steps().size()==4&&q.steps().get(0).surplus().equals(ONE));
        check(q.missing().equals(Map.of("copper",TWO,"blue",ONE))&&q.requiredStock().equals(Map.of("chip",ONE)));
        var cyclic=Map.of("a",new Recipe<>(Map.of("b",1),2),"b",new Recipe<>(Map.of("a",1),1));
        check(OrderQuote.quote("a",ONE,Map.of("b",ONE),cyclic).status()==CYCLE);
        var large=OrderQuote.quote("wire",valueOf(Long.MAX_VALUE),Map.of(),routes);
        check(large.steps().get(1).output().equals(ONE.shiftLeft(63)));
        var chain=new HashMap<Integer,Recipe<Integer>>();
        for(int i=0;i<70;i++)chain.put(i,new Recipe<>(Map.of(i+1,1),1));
        check(OrderQuote.quote(0,ONE,Map.of(),chain).status()==LIMIT);
        System.out.println(checked+" fixed-quantity quotes plus shared inputs, sources, cycle, limit and overflow passed");
    }
}
