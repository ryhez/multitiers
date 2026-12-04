package com.multitiers.client.nametag;

import java.util.Map;
import java.util.function.Supplier;

/**
 * Remembers a decorated label for a short time so names are not rebuilt every frame.
 * An entry is reused only while its dependency (the cached profile) is the same object and
 * it is younger than {@link #TTL_MILLIS}, so new tiers and changed settings show within that time.
 */
final class FrameMemo<V> {
    private static final long TTL_MILLIS = 250;
    private static final Object UNCHANGED = new Object();

    private record Entry(Object value, Object dependency, long createdAt) {}

    private final Map<Object, Entry> entries;
    private final int limit;

    FrameMemo(Map<Object, Entry> entries, int limit) {
        this.entries = entries;
        this.limit = limit;
    }

    static <V> FrameMemo<V> byEquality(int limit) {
        return new FrameMemo<>(new java.util.HashMap<>(), limit);
    }

    /** For keys without value equality (chat lines): weak, so dropped lines are freed. */
    static <V> FrameMemo<V> byIdentityWeak(int limit) {
        return new FrameMemo<>(new java.util.WeakHashMap<>(), limit);
    }

    /** {@code original} is returned as the same object when the computation left it unchanged. */
    @SuppressWarnings("unchecked")
    synchronized V get(Object key, V original, Object dependency, Supplier<V> compute) {
        long now = System.currentTimeMillis();
        Entry entry = entries.get(key);
        if (entry == null || entry.dependency() != dependency || now - entry.createdAt() >= TTL_MILLIS) {
            V value = compute.get();
            if (entries.size() >= limit) entries.clear(); // bounded: no growth over a long session
            entry = new Entry(value == original ? UNCHANGED : value, dependency, now);
            entries.put(key, entry);
        }
        return entry.value() == UNCHANGED ? original : (V) entry.value();
    }
}
