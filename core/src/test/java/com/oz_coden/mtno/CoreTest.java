package com.oz_coden.mtno;

import java.math.BigInteger;
import java.util.*;
import static java.math.BigInteger.*;

/** Deterministic model checks using ordinary keys, without any loader classes. */
public final class CoreTest {
    private static void check(boolean ok) {
        if (!ok) throw new AssertionError();
    }

    private static void storage() {
        var ledger = new Ledger<String>();
        var recovered = ledger.attach(Map.of("iron",valueOf(4)),TEN,true);
        var dedicated = ledger.attach(Map.of(),TEN,false);
        var shared = ledger.attach(Map.of(),valueOf(40),false);
        check(!ledger.reusable("iron",1) && ledger.free()==50);
        check(ledger.take("iron",4)==4 && recovered.dirty() && ledger.free()==50);
        check(ledger.put("iron",11)==11 && dedicated.used().equals(TEN) && shared.used().equals(ONE));
        check(ledger.reusable("iron",11) && ledger.take("iron",11)==11);
        dedicated.persisted();
        check(ledger.put("iron",-1)==0 && ledger.take("iron",0)==0 && !dedicated.dirty());
        var random = new Random(22);
        int[] stock = new int[6];
        int total=0;
        for(int i=0;i<50000;i++){
            int k=random.nextInt(stock.length), n=random.nextInt(128);
            String key="tag:"+k;
            boolean add=random.nextBoolean();
            int delta=add?Math.min(n,50-total):-Math.min(n,stock[k]);
            check((add?ledger.put(key,n):-ledger.take(key,n))==delta);
            total+=delta;
            stock[k]+=delta;
            check(ledger.free()==50-total && ledger.used().intValueExact()==total);
            check(ledger.count(key)==stock[k] && recovered.used().equals(ZERO));
            if(i%100==0)check(ledger.totals().values().stream().reduce(ZERO,BigInteger::add).equals(ledger.used()));
        }
        var huge = new Ledger<String>();
        var two63 = ONE.shiftLeft(63);
        huge.attach(Map.of("x",two63),two63,false);
        check(huge.count("x")==Long.MAX_VALUE && huge.free()==Long.MAX_VALUE);
        check(huge.take("x",Long.MAX_VALUE)==Long.MAX_VALUE && huge.count("x")==1);
        check(huge.put("x",Long.MAX_VALUE)==Long.MAX_VALUE && huge.used().equals(two63));
    }

    private static void machines() {
        for(int t=1;t<=7;t++)for(int c=0;c<=9;c++){
            long copies=BigInteger.valueOf(9).pow(c).longValueExact();
            check(Scale.copies(c)==copies && Scale.cellUnits(true,t,c)==4*Scale.cellUnits(false,t,c));
            for(Kind k:Kind.values()){
                long peak=Scale.rating(k,t,c);
                check((peak>0)==k.source());
                check(peak==Scale.rating(k,t,0)*copies);
                if(k==Kind.WIND)check(Scale.environment(k,peak,512,true,false,true,true)==peak);
                if(k==Kind.SOLAR)check(Scale.environment(k,peak,64,true,true,false,true)==peak/4);
            }
        }
        var parts=Technology.all();
        check(parts.size()==77 && parts.stream().filter(p->p.manual()>0).count()==36);
        check(Metal.values().length==14 && GrowthCatalog.values().length==108);
        for(var family:GrowthCatalog.Family.values()){
            check(java.util.Arrays.stream(GrowthCatalog.values()).filter(c->c.family==family).count()==36);
        }
        for(var c:GrowthCatalog.values())check(c.baseEnergy()==4*c.ticks&&c.ticks%20==0);
        for(var part:parts)check(Arrays.stream(Kind.values()).anyMatch(k->k.id.equals(part.process().machine())));
    }

    private static void factory() {
        var k=Kind.CRUSHER;
        var recipe=new Factory.Recipe("raw_iron","iron_dust",2,k.ticks,k.power);
        var bins=Map.of("raw_iron",new Factory.Bin(64,8),"iron_dust",new Factory.Bin(64,0));
        var line=List.<Factory.Part>of(new Factory.Bank(recipe,2));
        var reference=new Factory(Factory.Mode.REFERENCE,bins,line);
        var batch=new Factory(Factory.Mode.BATCH,bins,line);
        long supply=Scale.rating(Kind.GENERATOR,1,0);
        for(int duration:new int[]{1,39,39,1,80,160}){
            reference.advance(duration,supply);
            batch.advance(duration,supply);
            check(reference.snapshot().equals(batch.snapshot()));
            batch=Factory.restore(Factory.Mode.BATCH,batch.snapshot());
        }
        check(batch.snapshot().bins().get("iron_dust").stock().intValueExact()==16);
    }

    private static void sharedLimits() {
        for(int limit=0;limit<=100;limit+=5)for(int held=0;held<=100;held++){
            var ledger=new Ledger<String>();
            var dedicated=ledger.attach(Map.of(),TEN,false);
            ledger.attach(Map.of("stock",valueOf(held)),valueOf(100-held),false);
            ledger.attach(Map.of(),valueOf(20),false);
            ledger.limitShared(1,valueOf(limit));
            int allowed=Math.max(0,limit-held);
            check(ledger.free()==10+allowed && ledger.count("stock")==held);
            check(ledger.put("new",150)==10+allowed && dedicated.used().equals(TEN));
            check(ledger.free()==0 && ledger.put("more",1)==0);
            check(ledger.take("stock",held)==held && ledger.free()==Math.min(limit,held));
            check(ledger.take("new",150)==10+allowed && ledger.free()==10+limit);
        }
        var large=new Ledger<String>();
        BigInteger huge=ONE.shiftLeft(80);
        large.attach(Map.of("power",huge),huge,false);
        large.limitShared(0,huge.add(TEN));
        check(large.free()==10 && large.put("power",Long.MAX_VALUE)==10 && large.free()==0);
    }

    public static void main(String[] args) {
        sharedLimits();
        storage();
        machines();
        factory();
        System.out.println("50,000 storage operations, grade tables, catalogues and interrupted line passed");
    }
}
