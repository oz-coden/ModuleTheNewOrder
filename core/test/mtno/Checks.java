package mtno;

import java.util.*;
import mtno.Factory.*;
import mtno.Factory.Module;
import static java.math.BigInteger.*;

public final class Checks {
    static final Recipe CRUSH = new Recipe("ore","dust",2,4,10);
    static final Recipe SMELT = new Recipe("dust","metal",1,2,10);
    enum Layout { SINGLE, COMPRESSED, MODULE }
    static Factory make(Mode mode, Layout layout, int machines, int ore, int space, boolean line) {
        List<Part> parts = new ArrayList<>();
        if (layout == Layout.SINGLE) {
            for (int i=0; i<machines; i++) parts.add(new Bank(CRUSH,1));
        } else parts.add(new Bank(CRUSH,machines));
        if (line) parts.add(new Bank(SMELT,1));
        if (layout == Layout.MODULE) parts = List.of(new Module(2,List.of(new Module(1,parts))));
        return new Factory(mode,Map.of("ore",new Bin(100,ore),"dust",new Bin(space,0),
                "metal",new Bin(100,0)),parts);
    }
    static void eq(Object actual, Object expected) {
        if (!actual.equals(expected)) throw new AssertionError(actual+" != "+expected);
    }
    static void stock(Factory f,String key,long count) {
        eq(f.snapshot().bins().get(key).stock(),valueOf(count));
    }
    static void energy(Factory f,long n) { eq(f.snapshot().energy(),new Work(valueOf(n),ONE)); }
    static void acceptance(Mode m,Layout l) throws Exception {
        for (int speed : new int[]{1,2}) {
            Factory f = make(m,l,1,1,2,true);
            int supply = 10/speed;
            f.advance(4*speed,supply);
            stock(f,"dust",2);
            stock(f,"metal",0);
            f.advance(2*speed,supply);
            stock(f,"metal",1);
            f.advance(2*speed,supply);
            stock(f,"metal",2);
            energy(f,80);
        }
        Factory f = make(m,l,1,1,2,false);
        f.advance(2,10);
        f.advance(4,0);
        energy(f,20);
        eq(f.snapshot().runs().get(0).work(),new Work(valueOf(20),ONE));
        f.advance(2,10);
        stock(f,"dust",2);
        energy(f,40);

        f = make(m,l,1,1,2,false);
        f.transfer("dust",ONE);
        f.advance(10,10);
        stock(f,"ore",1);
        energy(f,0);
        f.transfer("dust",ONE.negate());
        f.advance(4,10);
        stock(f,"dust",2);

        f = make(m,l,9,3,6,false);
        f.advance(4,30);
        stock(f,"dust",6);
        energy(f,120);

        f = make(m,l,1,1,2,true);
        f.advance(3,5);
        eq(f.snapshot().runs().get(0).work(),new Work(valueOf(15),ONE));
        eq(f.snapshot().bins().get("dust").reserved(),TWO);
        Factory copy = Checkpoint.decode(m,Checkpoint.encode(f.snapshot()));
        eq(copy.snapshot(),f.snapshot());
        for (int i=0; i<13; i++) {
            f.advance(1,5);
            copy.advance(1,5);
            eq(copy.snapshot(),f.snapshot());
        }
        stock(copy,"metal",2);
        energy(copy,80);
    }
    public static void main(String[] args) throws Exception {
        for (Mode m : Mode.values()) for (Layout l : Layout.values()) acceptance(m,l);
        System.out.println("6 cases x 3 layouts x 2 modes passed");
        for (Mode mode : Mode.values()) {
            Factory f = make(mode,Layout.COMPRESSED,9,9,4,false);
            f.advance(1,20);
            stock(f,"ore",7);
            eq(f.snapshot().bins().get("dust").reserved(),valueOf(4));
            State before = f.snapshot();
            try {
                f.transfer("dust",ONE);
                throw new AssertionError("Reserved space was reused");
            } catch (IllegalArgumentException expected) { eq(f.snapshot(),before); }
            f.advance(3,20);
            stock(f,"dust",4);
            energy(f,80);
            f = make(mode,Layout.MODULE,1,1,2,true);
            f.transfer("dust",ONE);
            f.advance(5,0);
            stock(f,"ore",0);
            eq(f.snapshot().bins().get("dust").reserved(),TWO);
            energy(f,0);
        }
        try {
            new Module(1,List.of(new Module(1,List.of(new Bank(CRUSH,1)))));
            throw new AssertionError("Same-layer nesting accepted");
        } catch (IllegalArgumentException expected) { /* rejected */ }
        System.out.println("Reservations, stalled starts and module ordering passed");
        Random random = new Random(20261231);
        for (int i=0; i<100; i++) {
            int n=1+random.nextInt(12), ore=random.nextInt(60), cap=2+random.nextInt(12);
            Factory ref=make(Mode.REFERENCE,Layout.SINGLE,n,ore,cap,true);
            Factory batch=make(Mode.BATCH,Layout.MODULE,n,ore,cap,true);
            for (int j=0; j<20; j++) {
                int dt=1+random.nextInt(18), power=random.nextInt(80);
                ref.advance(dt,power);
                batch.advance(dt,power);
                eq(batch.snapshot(),ref.snapshot());
            }
        }
        System.out.println("2000 differential checkpoints passed");
        Factory huge = new Factory(Mode.BATCH,Map.of("ore",new Bin(1000000,1000000),
                "dust",new Bin(2000000,0)),List.of(new Bank(CRUSH,1000000)));
        huge.advance(40000000,1);
        stock(huge,"dust",2000000);
        energy(huge,40000000);
        eq(huge.steps(),1L);
        System.out.println("1M synchronous machines, 40M ticks, 1 batch passed");
    }
}
