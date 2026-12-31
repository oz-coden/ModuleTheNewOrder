package mtno;

import java.math.BigInteger;
import java.util.*;
import static java.math.BigInteger.*;

/** One power bus. Each material has its own finite bin. */
public final class Factory {
    public enum Mode { REFERENCE, BATCH }
    public sealed interface Part permits Bank, Module {}
    public record Recipe(String input, String output, int yieldCount, int ticks, int power) {
        public Recipe {
            if (input.isBlank() || output.isBlank() || input.equals(output)
                    || yieldCount < 1 || ticks < 1 || power < 1)
                throw new IllegalArgumentException("Invalid recipe");
        }
    }
    public record Bank(Recipe recipe, int count) implements Part {
        public Bank {
            Objects.requireNonNull(recipe);
            if (count < 1) throw new IllegalArgumentException("Empty bank");
        }
    }
    /** Ordered children give stable logical IDs across module boundaries. */
    public record Module(int layer, List<Part> parts) implements Part {
        public Module {
            parts = List.copyOf(parts);
            if (layer < 1 || parts.isEmpty()) throw new IllegalArgumentException("Invalid module");
            for (Part part : parts)
                if (part instanceof Module m && m.layer >= layer)
                    throw new IllegalArgumentException("Child must be on a lower layer");
        }
    }

    public record Bin(BigInteger capacity, BigInteger stock, BigInteger reserved) {
        public Bin {
            if (stock.signum() < 0 || reserved.signum() < 0 || stock.add(reserved).compareTo(capacity) > 0)
                throw new IllegalArgumentException("Invalid bin");
        }
        public Bin(long capacity, long stock) { this(valueOf(capacity), valueOf(stock), ZERO); }
        BigInteger space() { return capacity.subtract(stock).subtract(reserved); }
    }

    // Work is measured in BE per machine. A reduced rational preserves partial ticks.
    public record Work(BigInteger n, BigInteger d) {
        public Work {
            if (n.signum() < 0 || d.signum() <= 0) throw new IllegalArgumentException("Invalid work");
            BigInteger g = n.gcd(d);
            n = n.divide(g);
            d = d.divide(g);
        }
        Work add(Work w) { return new Work(n.multiply(w.d).add(w.n.multiply(d)), d.multiply(w.d)); }
        Work times(long k) { return new Work(n.multiply(valueOf(k)), d); }
        Work left(BigInteger total) { return new Work(total.multiply(d).subtract(n), d); }
        boolean less(Work w) { return n.multiply(w.d).compareTo(w.n.multiply(d)) < 0; }
    }
    private static final Work NONE = new Work(ZERO, ONE);
    /** Null work means idle. Runs are contiguous in logical ID order. */
    public record Run(Bank bank, Work work) {
        BigInteger total() { return valueOf((long) bank.recipe.ticks * bank.recipe.power); }
        BigInteger output() { return valueOf((long) bank.count * bank.recipe.yieldCount); }
    }
    public record State(long tick, Work energy, Map<String,Bin> bins, List<Run> runs) {
        public State {
            bins = Map.copyOf(bins);
            runs = List.copyOf(runs);
        }
    }

    private final Mode mode;
    private final Map<String,Bin> bins;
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
            for (int i=0; i<b.count; i++) list.add(new Run(new Bank(b.recipe,1),run.work));
            return;
        }
        if (!list.isEmpty()) {
            Run last = list.get(list.size()-1);
            if (last.bank.recipe.equals(b.recipe) && Objects.equals(last.work,run.work)
                    && b.count <= Integer.MAX_VALUE - last.bank.count) {
                list.set(list.size()-1,new Run(new Bank(b.recipe,last.bank.count+b.count),run.work));
                return;
            }
        }
        list.add(run);
    }
    public State snapshot() {
        List<Run> compact = new ArrayList<>();
        for (Run r : runs) append(compact,r,Mode.BATCH);
        return new State(tick,energy,bins,compact);
    }
    public static Factory restore(Mode mode, State state) {
        Factory f = new Factory(mode,Map.of(),List.of());
        f.tick = state.tick;
        f.energy = Objects.requireNonNull(state.energy);
        f.bins.putAll(state.bins);
        for (Run r : state.runs) append(f.runs,r,mode);
        f.validate();
        return f;
    }
    private void validate() {
        if (tick < 0) throw new IllegalArgumentException("Invalid time");
        Map<String,BigInteger> expected = new HashMap<>();
        for (Run r : runs) {
            Recipe p = r.bank.recipe;
            if (!bins.containsKey(p.input) || !bins.containsKey(p.output))
                throw new IllegalArgumentException("Missing bin");
            if (r.work != null) {
                if (r.work.n.compareTo(r.total().multiply(r.work.d)) >= 0)
                    throw new IllegalArgumentException("Already completed");
                expected.merge(p.output,r.output(),BigInteger::add);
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
    private boolean start() {
        boolean changed = false;
        List<Run> next = new ArrayList<>();
        for (Run r : runs) {
            if (r.work != null) { append(next,r,mode); continue; }
            Recipe p = r.bank.recipe;
            Bin in = bins.get(p.input), out = bins.get(p.output);
            int count = in.stock.min(valueOf(r.bank.count))
                    .min(out.space().divide(valueOf(p.yieldCount))).intValueExact();
            if (count > 0) {
                changed = true;
                Run active = new Run(new Bank(p,count),NONE);
                Bin debit = new Bin(in.capacity,in.stock.subtract(valueOf(count)),in.reserved);
                Bin hold = new Bin(out.capacity,out.stock,out.reserved.add(active.output()));
                bins.put(p.input,debit);
                bins.put(p.output,hold);
                append(next,active,mode);
            }
            if (count < r.bank.count)
                append(next,new Run(new Bank(p,r.bank.count-count),null),mode);
        }
        runs = next;
        return changed;
    }

    public long steps() { return steps; }
    /** Caller splits at every external input or power change. */
    public void advance(long duration, long supply) {
        if (duration < 0 || supply < 0) throw new IllegalArgumentException();
        long end = Math.addExact(tick,duration);
        while (tick < end) {
            steps++;
            boolean changed = start();
            BigInteger demand = ZERO;
            for (Run r : runs) if (r.work != null)
                demand = demand.add(valueOf((long) r.bank.count * r.bank.recipe.power));
            if (demand.signum() == 0 || supply == 0) {
                tick = changed ? tick + 1 : end;
                continue;
            }
            Work rate = new Work(demand.min(valueOf(supply)),demand);
            long span = 1;
            // A start may free a bin needed by an earlier ID on the next tick.
            if (mode == Mode.BATCH && (!changed || runs.stream().allMatch(r -> r.work != null))) {
                span = end-tick;
                for (Run r : runs) {
                    if (r.work == null) continue;
                    Work left = r.work.left(r.total()), speed = rate.times(r.bank.recipe.power);
                    BigInteger a = left.n.multiply(speed.d), b = left.d.multiply(speed.n);
                    span = a.add(b).subtract(ONE).divide(b).min(valueOf(span)).longValueExact();
                }
            }
            List<Run> next = new ArrayList<>();
            for (Run r : runs) {
                if (r.work == null) { append(next,r,mode); continue; }
                Recipe p = r.bank.recipe;
                Work gain = rate.times(p.power).times(span), left = r.work.left(r.total());
                boolean done = !gain.less(left);
                energy = energy.add((done ? left : gain).times(r.bank.count));
                if (done) {
                    Bin out = bins.get(p.output);
                    bins.put(p.output,new Bin(out.capacity,out.stock.add(r.output()),
                            out.reserved.subtract(r.output())));
                }
                append(next,new Run(r.bank,done ? null : r.work.add(gain)),mode);
            }
            runs = next;
            tick += span;
        }
    }
}
