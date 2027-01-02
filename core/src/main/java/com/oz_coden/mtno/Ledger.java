package com.oz_coden.mtno;

import java.math.BigInteger;
import java.util.*;
import java.util.function.Function;
import static java.math.BigInteger.*;

/**
 * One medium in a single-threaded storage transaction. The caller supplies
 * stable keys and free space in whole units, after accounting for other media.
 * Attach in placement order. Discard the ledger to abort, or persist dirty
 * pages at the transaction boundary. Infinite sources belong to the adapter.
 */
public final class Ledger<K> {
    private final List<Page<K>> pages = new ArrayList<>();
    private BigInteger used = ZERO, capacity = ZERO;

    // Physical room and quota room change independently. Quota room may
    // be negative when filled cells are connected or the limit is lowered.
    private BigInteger quotaRoom,sharedFree=ZERO;

    /** Call after attaching all dedicated pages followed by shared pages. */
    public void limitShared(int start,BigInteger units){
        if(start<0||start>pages.size()||units.signum()<0||quotaRoom!=null)
            throw new IllegalArgumentException("Invalid shared limit");
        quotaRoom=units;
        for(int i=start;i<pages.size();i++){
            var page=pages.get(i);
            if(page.recovery)continue;
            page.shared=true;
            quotaRoom=quotaRoom.subtract(page.used);
            sharedFree=sharedFree.add(page.remaining);
        }
    }

    public static final class Page<K> {
        private boolean shared;
        private final Map<K,BigInteger> contents = new LinkedHashMap<>();
        private final boolean recovery;
        private BigInteger used = ZERO, remaining;
        private boolean dirty;

        private Page(BigInteger free, boolean recovery) {
            this.recovery = recovery;
            if (free.signum() < 0) throw new IllegalArgumentException("negative space");
            remaining = recovery ? ZERO : free;
        }
        private void load(K key, BigInteger n) {
            contents.merge(Objects.requireNonNull(key), n, BigInteger::add);
            used = used.add(n);
        }
        public BigInteger used() { return used; }
        public boolean dirty() { return dirty; }
        public void persisted() { dirty = false; }
        public Map<K,BigInteger> entries() { return Collections.unmodifiableMap(contents); }
    }

    public Page<K> attach(Map<K,BigInteger> initial, BigInteger free, boolean recovery) {
        return attach(initial.entrySet(), Map.Entry::getKey, Map.Entry::getValue, free, recovery);
    }
    /** Decode entries directly into a single page. Duplicate rows add to the same balance. */
    public <R> Page<K> attach(Iterable<R> rows, Function<R,K> key, Function<R,BigInteger> amount,
                              BigInteger free, boolean recovery) {
        Page<K> page = new Page<>(free, recovery);
        for (R row : rows) {
            var n = amount.apply(row);
            if (n.signum() > 0) page.load(key.apply(row), n);
        }
        pages.add(page);
        used = used.add(page.used);
        capacity = capacity.add(page.used).add(page.remaining);
        return page;
    }
    public static long bounded(BigInteger n) { return n.min(valueOf(Long.MAX_VALUE)).longValue(); }
    public BigInteger used() { return used; }
    public BigInteger capacity() {
        if(quotaRoom==null)return capacity;
        return capacity.subtract(sharedFree).add(sharedFree.min(quotaRoom.max(ZERO)));
    }
    public long free() { return bounded(capacity().subtract(used)); }

    public long count(K key) {
        BigInteger n = ZERO;
        for (var p : pages) n = n.add(p.contents.getOrDefault(key, ZERO));
        return bounded(n);
    }
    public Map<K,BigInteger> totals() {
        Map<K,BigInteger> result = new LinkedHashMap<>();
        for (var p : pages) p.contents.forEach((k,n) -> result.merge(k,n,BigInteger::add));
        return result;
    }
    /** A take can be rolled back by insertion only if no drain-only page is touched. */
    public boolean reusable(K key, long amount) {
        for (var p : pages) {
            if (amount <= 0) break;
            long n = bounded(p.contents.getOrDefault(key, ZERO));
            if (n > 0 && (p.recovery || p.shared && quotaRoom.signum()<0)) return false;
            amount -= n;
        }
        return amount <= 0;
    }
    public long put(K key, long amount) {
        Objects.requireNonNull(key);
        long left = amount;
        for (var p : pages) {
            if (left <= 0) break;
            long move = Math.min(left, bounded(p.remaining));
            if(p.shared)move=Math.min(move,bounded(quotaRoom.max(ZERO)));
            if (move == 0) continue;
            BigInteger delta = valueOf(move);
            p.contents.merge(key, delta, BigInteger::add);
            p.used = p.used.add(delta);
            p.remaining = p.remaining.subtract(delta);
            if(p.shared){quotaRoom=quotaRoom.subtract(delta);sharedFree=sharedFree.subtract(delta);}
            used = used.add(delta);
            p.dirty = true;
            left -= move;
        }
        return amount - left;
    }
    public long take(K key, long amount) {
        long left = amount;
        for (var p : pages) {
            if (left <= 0) break;
            BigInteger count = p.contents.getOrDefault(key, ZERO);
            long move = Math.min(left, bounded(count));
            if (move == 0) continue;
            BigInteger delta = valueOf(move);
            if (count.equals(delta)) p.contents.remove(key);
            else p.contents.put(key, count.subtract(delta));
            p.used = p.used.subtract(delta);
            if (p.recovery) capacity = capacity.subtract(delta);
            else p.remaining = p.remaining.add(delta);
            if(p.shared){quotaRoom=quotaRoom.add(delta);sharedFree=sharedFree.add(delta);}
            used = used.subtract(delta);
            p.dirty = true;
            left -= move;
        }
        return amount - left;
    }
}
