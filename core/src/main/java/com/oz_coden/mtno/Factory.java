package com.oz_coden.mtno;

import java.math.BigInteger;
import java.util.*;
import static java.math.BigInteger.*;

/** Ordered processing banks on one power bus, with a finite bin for each material. */
public final class Factory {
    public enum Mode { REFERENCE, BATCH }
    public sealed interface Part permits Bank, Module {}

    /** All ingredients are debited and all products reserved in one transaction.
     * A floor keeps some of an ingredient available for other recipes. */
    public record Recipe(Map<String,Integer> inputs, Map<String,Integer> outputs,
                         int ticks, int power, Map<String,Integer> floors) {
        public Recipe {
            inputs = checked(inputs);
            outputs = checked(outputs);
            floors = checked(floors);
            if (outputs.isEmpty() || ticks <= 0 || power <= 0 ||
                !Collections.disjoint(inputs.keySet(), outputs.keySet()) ||
                !inputs.keySet().containsAll(floors.keySet()))
                throw new IllegalArgumentException("Invalid recipe");
        }
        private static Map<String,Integer> checked(Map<String,Integer> values) {
            for (var e : values.entrySet()) {
                if (e.getKey().isBlank() || e.getValue() <= 0)
                    throw new IllegalArgumentException("Invalid quantity");
            }
            return Map.copyOf(values);
        }
        public Recipe(Map<String,Integer> in, Map<String,Integer> out, int ticks, int power) {
            this(in, out, ticks, power, Map.of());
        }
        public Recipe(String input, String output, int count, int ticks, int power) {
            this(Map.of(input,1), Map.of(output,count), ticks, power);
        }
    }
    /** A nonzero ID is stable across moves, packing and power interruptions. */
    public record Bank(Recipe recipe, int count, int id) implements Part {
        public Bank {
            Objects.requireNonNull(recipe);
            if (count < 1 || id < 0) throw new IllegalArgumentException("Invalid bank");
        }
        public Bank(Recipe recipe, int count) { this(recipe,count,0); }
        Bank sized(int n) { return n == count ? this : new Bank(recipe,n,id); }
    }
    public record Module(int layer, List<Part> parts) implements Part {
        public Module {
            parts = List.copyOf(parts);
            if (layer < 1 || layer > 3 || parts.isEmpty()) throw new IllegalArgumentException("Invalid module");
            int children = 0;
            for (Part part : parts)
                if (part instanceof Module m && (m.layer >= layer || ++children > 8))
                    throw new IllegalArgumentException("Invalid nested module");
        }
    }
    public record Bin(BigInteger capacity, BigInteger stock, BigInteger reserved) {
        public Bin {
            if (stock.signum() < 0 || reserved.signum() < 0 || stock.add(reserved).compareTo(capacity) > 0)
                throw new IllegalArgumentException("Invalid bin");
        }
        public Bin(long capacity, long stock) { this(valueOf(capacity), valueOf(stock), ZERO); }
        public BigInteger space() { return capacity.subtract(stock).subtract(reserved); }
    }
    /** Rational work per machine. The last step charges only outstanding work. */
    public record Work(BigInteger n, BigInteger d) {
        public Work {
            if (n.signum() < 0 || d.signum() <= 0) throw new IllegalArgumentException("Invalid work");
            if (!d.equals(ONE)) {
                BigInteger g = n.gcd(d);
                n = n.divide(g);
                d = d.divide(g);
            }
        }
        public Work add(Work w) {
            if (n.signum()==0) return w;
            if (d.equals(w.d)) return new Work(n.add(w.n),d);
            return new Work(n.multiply(w.d).add(w.n.multiply(d)),d.multiply(w.d));
        }
        public Work times(long k) { return k==1 ? this : new Work(n.multiply(valueOf(k)),d); }
        Work left(BigInteger total) { return new Work(total.multiply(d).subtract(n),d); }
        public boolean less(Work w) { return n.multiply(w.d).compareTo(w.n.multiply(d)) < 0; }
        public Work rescale(long oldTotal,long newTotal) {
            return new Work(n.multiply(valueOf(newTotal)), d.multiply(valueOf(oldTotal)));
        }
    }
    private static final Work NONE = new Work(ZERO, ONE);
    /** Null work means idle. Each run represents contiguous logical IDs in one state. */
    public record Run(Bank bank, Work work) {
        BigInteger total() { return valueOf((long) bank.recipe.ticks * bank.recipe.power); }
    }
    public record State(long tick, Work energy, Map<String,Bin> bins, List<Run> runs,
                        Map<String,BigInteger> produced) {
        public State {
            bins = Map.copyOf(bins);
            runs = List.copyOf(runs);
            produced = Map.copyOf(produced);
        }
        public State(long tick, Work energy, Map<String,Bin> bins, List<Run> runs) {
            this(tick,energy,bins,runs,Map.of());
        }
    }

    private final Mode mode;
    private final Map<String,Bin> bins;
    private final Map<String,BigInteger> produced = new HashMap<>();
    private List<Run> runs = new ArrayList<>();
    private long tick;
    private Work energy = NONE;
    private long steps;

    public Factory(Mode mode, Map<String,Bin> initial, List<Part> layout) {
        this.mode = Objects.requireNonNull(mode);
        bins = new HashMap<>(initial);
        for (Part part : layout) load(part);
        validate();
    }
    private void load(Part part) {
        if (part instanceof Module m) m.parts.forEach(this::load);
        else append(runs, new Run((Bank) part, null), mode);
    }
    private static void append(List<Run> list, Run run, Mode mode) {
        Bank b = run.bank;
        if (mode == Mode.REFERENCE) {
            if (list.size() > 100_000-b.count) throw new IllegalArgumentException("Reference layout too large");
            for (int i=0; i<b.count; i++) list.add(new Run(b.sized(1),run.work));
            return;
        }
        if (!list.isEmpty()) {
            Run last = list.get(list.size()-1);
            if (last.bank.id == b.id && last.bank.recipe.equals(b.recipe) &&
                    Objects.equals(last.work,run.work) && b.count <= Integer.MAX_VALUE-last.bank.count) {
                list.set(list.size()-1,new Run(b.sized(last.bank.count+b.count),run.work));
                return;
            }
        }
        list.add(run);
    }
    public State snapshot() {
        if (mode == Mode.BATCH) return new State(tick,energy,bins,runs,produced);
        List<Run> compact = new ArrayList<>();
        for (Run r : runs) append(compact,r,Mode.BATCH);
        return new State(tick,energy,bins,compact,produced);
    }
    public static Factory restore(Mode mode, State state) {
        Factory f = new Factory(mode,Map.of(),List.of());
        f.tick = state.tick;
        f.energy = Objects.requireNonNull(state.energy);
        f.bins.putAll(state.bins);
        f.produced.putAll(state.produced);
        for (Run r : state.runs) append(f.runs,r,mode);
        f.validate();
        return f;
    }
    private static BigInteger amount(int count, int units) { return valueOf((long)count * units); }
    private void validate() {
        if (tick < 0) throw new IllegalArgumentException("Invalid time");
        produced.forEach((k,n) -> {
            if (n.signum()<0 || !bins.containsKey(k)) throw new IllegalArgumentException("Invalid production counter");
        });
        Map<String,BigInteger> expected = new HashMap<>();
        for (Run r : runs) {
            Recipe p = r.bank.recipe;
            if (!bins.keySet().containsAll(p.inputs.keySet()) || !bins.keySet().containsAll(p.outputs.keySet()))
                throw new IllegalArgumentException("Missing bin");
            if (r.work != null) {
                if (r.work.n.compareTo(r.total().multiply(r.work.d)) >= 0)
                    throw new IllegalArgumentException("Already completed");
                p.outputs.forEach((k,v)->expected.merge(k,amount(r.bank.count,v),BigInteger::add));
            }
        }
        bins.forEach((k,v) -> {
            if (!v.reserved.equals(expected.getOrDefault(k,ZERO)))
                throw new IllegalArgumentException("Reservation mismatch");
        });
    }
    public void transfer(String key, BigInteger delta) {
        Bin b = Objects.requireNonNull(bins.get(key));
        bins.put(key,new Bin(b.capacity,b.stock.add(delta),b.reserved));
    }
    private boolean start(Set<Integer> paused) {
        boolean changed = false;
        List<Run> next = new ArrayList<>(runs.size());
        for (Run r : runs) {
            Bank b = r.bank;
            if (r.work != null || paused.contains(b.id)) { append(next,r,mode); continue; }
            Recipe p = b.recipe;
            int count = b.count;
            for (var e : p.inputs.entrySet()) {
                String k = e.getKey();
                BigInteger available = bins.get(k).stock.subtract(valueOf(p.floors.getOrDefault(k,0)));
                if (available.signum()<=0) { count=0; break; }
                count = available.divide(valueOf(e.getValue())).min(valueOf(count)).intValueExact();
            }
            if (count>0) for (var e : p.outputs.entrySet()) {
                count = bins.get(e.getKey()).space().divide(valueOf(e.getValue())).min(valueOf(count)).intValueExact();
            }
            if (count > 0) {
                changed = true;
                for (var e : p.inputs.entrySet()) transfer(e.getKey(), amount(count,e.getValue()).negate());
                for (var e : p.outputs.entrySet()) {
                    Bin out = bins.get(e.getKey());
                    bins.put(e.getKey(),new Bin(out.capacity,out.stock,out.reserved.add(amount(count,e.getValue()))));
                }
                append(next,new Run(b.sized(count),NONE),mode);
            }
            if (count < b.count) append(next,new Run(b.sized(b.count-count),null),mode);
        }
        runs = next;
        return changed;
    }
    private void complete(Bank bank) {
        for (var e : bank.recipe.outputs.entrySet()) {
            String k=e.getKey();
            BigInteger n=amount(bank.count,e.getValue());
            Bin out=bins.get(k);
            bins.put(k,new Bin(out.capacity,out.stock.add(n),out.reserved.subtract(n)));
            produced.merge(k,n,BigInteger::add);
        }
    }
    public static Work allocation(long supply, BigInteger demand) {
        if (supply<0 || demand.signum()<0) throw new IllegalArgumentException();
        return demand.signum()==0 ? NONE : new Work(demand.min(valueOf(supply)),demand);
    }
    public long steps() { return steps; }
    public void advance(long duration,long supply) { advance(duration,supply,Set.of()); }

    /** Topology and supply are constant throughout this call. A disconnected bank
     * retains its inputs, reservations and partial work but draws no power. */
    public void advance(long duration, long supply, Set<Integer> paused) {
        if (duration < 0 || supply < 0) throw new IllegalArgumentException();
        long end = Math.addExact(tick,duration);
        while (tick < end) {
            steps++;
            boolean changed = start(paused);
            BigInteger demand = ZERO;
            boolean waiting = false;
            for (Run r : runs) if (!paused.contains(r.bank.id)) {
                if (r.work==null) waiting=true;
                else demand=demand.add(amount(r.bank.count,r.bank.recipe.power));
            }
            if (demand.signum() == 0 || supply == 0) {
                tick = changed && waiting ? tick + 1 : end;
                continue;
            }
            Work rate = allocation(supply,demand);
            long span = 1;
            // Starting a later machine may free capacity for an earlier one.
            if (mode == Mode.BATCH && (!changed || !waiting)) {
                span = end-tick;
                for (Run r : runs) {
                    if (r.work == null || paused.contains(r.bank.id)) continue;
                    Work left = r.work.left(r.total()), speed = rate.times(r.bank.recipe.power);
                    BigInteger a = left.n.multiply(speed.d), b = left.d.multiply(speed.n);
                    span = a.add(b).subtract(ONE).divide(b).min(valueOf(span)).longValueExact();
                }
            }
            List<Run> next = new ArrayList<>(runs.size());
            for (Run r : runs) {
                if (r.work == null || paused.contains(r.bank.id)) { append(next,r,mode); continue; }
                Work gain = rate.times(r.bank.recipe.power).times(span), left = r.work.left(r.total());
                boolean done = !gain.less(left);
                energy = energy.add((done ? left : gain).times(r.bank.count));
                if (done) complete(r.bank);
                append(next,new Run(r.bank,done ? null : r.work.add(gain)),mode);
            }
            runs = next;
            tick += span;
        }
    }
}
