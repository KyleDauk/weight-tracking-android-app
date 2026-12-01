/*
 * File:     WeightHistory.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  3.0 (Enhancement Two: algorithms and data structures)
 * Purpose:  A date-ordered index of one user's weight entries, built on a
 *           red-black tree (TreeMap) plus a hash index by row id.
 *
 *           Complexity (n = entries, k = entries returned):
 *             put / remove / move to a new date ...... O(log n)
 *             latest entry ........................... O(log n)
 *             duplicate-date check ................... O(log n)
 *             date-range query ....................... O(log n + k)
 *             full list with change column ........... O(n)
 *           Space: O(n).
 */
package com.example.weighttracking.domain.analytics;

import com.example.weighttracking.data.WeightEntry;
import com.example.weighttracking.domain.DateFormats;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/**
 * Keeps weight entries in chronological order at all times.
 *
 * <h2>Problem in version 2.0</h2>
 * Entries were read with ORDER BY _id DESC, which is insertion order. When
 * a user back-dated an entry (logging yesterday's weight today), it was
 * shown as the newest row, the Change column compared the wrong neighbors,
 * and the goal card reported the back-dated value as the "latest" weight.
 * Every screen resume also re-read and re-sorted the whole table.
 *
 * <h2>Data structure choice</h2>
 * Entries are keyed by (date, id) in a {@link TreeMap}, which Java
 * implements as a red-black tree, a self-balancing binary search tree. The
 * tree stays balanced, so its height is at most about 2 log2(n) and every
 * insert, delete, and lookup is O(log n) in the worst case, no matter what
 * order dates arrive in. Alternatives considered:
 * <ul>
 *   <li>ArrayList kept sorted: O(log n) to find a position with binary
 *       search, but O(n) to insert or delete because elements shift.</li>
 *   <li>ArrayList sorted on every read: O(n log n) per refresh.</li>
 *   <li>HashMap: O(1) average lookup, but no ordering, so every range
 *       query or ordered listing would cost O(n log n).</li>
 *   <li>Linked list: O(1) splice, but O(n) to find where to splice.</li>
 * </ul>
 * The tree is the only option that keeps both ordered traversal and fast
 * updates. Its cost is memory: each node holds three references and a
 * color bit, roughly 40 bytes more per entry than an array slot. At one
 * entry per day that is about 15 KB per year of data, which is negligible.
 *
 * <h2>Why the key includes the row id</h2>
 * Version 1.0 allowed more than one entry on the same date, and existing
 * databases may contain such pairs. Keying by date alone would silently
 * drop one of them. Breaking ties by row id keeps every row and keeps the
 * order deterministic. New entries are still limited to one per date by
 * {@link #hasEntryOn(LocalDate, long)}, checked before saving.
 *
 * <h2>Secondary index</h2>
 * Edits and deletes arrive with a row id, not a date. A HashMap from id to
 * tree key finds the node to remove in O(1) average time, so editing or
 * deleting stays O(log n) overall instead of an O(n) scan of the tree.
 *
 * This class is not thread-safe. The repository only touches it from its
 * single background thread.
 */
public final class WeightHistory {

    /** One stored reading with its parsed date. Immutable. */
    public static final class Point {
        public final long id;
        public final LocalDate date;
        public final double weight;

        public Point(long id, LocalDate date, double weight) {
            this.id = id;
            this.date = date;
            this.weight = weight;
        }
    }

    /** Tree key: chronological first, row id second (see class comment). */
    static final class Key implements Comparable<Key> {
        final LocalDate date;
        final long id;

        Key(LocalDate date, long id) {
            this.date = date;
            this.id = id;
        }

        @Override
        public int compareTo(Key other) {
            int byDate = date.compareTo(other.date);
            return byDate != 0 ? byDate : Long.compare(id, other.id);
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Key && compareTo((Key) o) == 0;
        }

        @Override
        public int hashCode() {
            return date.hashCode() * 31 + Long.hashCode(id);
        }
    }

    private final TreeMap<Key, Point> byDate = new TreeMap<>();
    private final Map<Long, Key> keyById = new HashMap<>();

    /** Number of entries. O(1). */
    public int size() {
        return byDate.size();
    }

    public boolean isEmpty() {
        return byDate.isEmpty();
    }

    /**
     * Adds an entry, or moves an existing one when its date or value changed.
     * O(log n): one hash lookup, at most one tree delete, one tree insert.
     */
    public void put(long id, LocalDate date, double weight) {
        Key old = keyById.remove(id);
        if (old != null) {
            byDate.remove(old);
        }
        Key key = new Key(date, id);
        byDate.put(key, new Point(id, date, weight));
        keyById.put(id, key);
    }

    /**
     * Removes an entry by row id. O(log n).
     *
     * @return true if the id was present
     */
    public boolean remove(long id) {
        Key key = keyById.remove(id);
        if (key == null) {
            return false;
        }
        byDate.remove(key);
        return true;
    }

    /** The chronologically latest entry, or null when empty. O(log n). */
    public Point latest() {
        Map.Entry<Key, Point> last = byDate.lastEntry();
        return last == null ? null : last.getValue();
    }

    /** The earliest entry, or null when empty. O(log n). */
    public Point earliest() {
        Map.Entry<Key, Point> first = byDate.firstEntry();
        return first == null ? null : first.getValue();
    }

    /**
     * True when another entry already exists on this date. O(log n): one
     * ceiling search lands on the first key for the date, and at most a
     * constant number of same-date keys are inspected after it.
     *
     * @param excludeId the row being edited, which may keep its own date;
     *                  pass -1 when adding
     */
    public boolean hasEntryOn(LocalDate date, long excludeId) {
        for (Map.Entry<Key, Point> e = byDate.ceilingEntry(new Key(date, Long.MIN_VALUE));
             e != null && e.getKey().date.equals(date);
             e = byDate.higherEntry(e.getKey())) {
            if (e.getKey().id != excludeId) {
                return true;
            }
        }
        return false;
    }

    /**
     * Entries with from &lt;= date &lt;= to, oldest first.
     *
     * subMap is a view, not a copy: finding its two ends costs O(log n), and
     * iterating visits only the k entries inside, so the total is
     * O(log n + k). A plain list would scan all n entries, O(n).
     *
     * @param from first date to include, or null for "from the beginning"
     * @param to   last date to include, or null for "through the end"
     */
    public List<Point> between(LocalDate from, LocalDate to) {
        if (byDate.isEmpty()) {
            return Collections.emptyList();
        }
        Key low = new Key(from == null ? LocalDate.MIN : from, Long.MIN_VALUE);
        Key high = new Key(to == null ? LocalDate.MAX : to, Long.MAX_VALUE);
        if (low.compareTo(high) > 0) {
            return Collections.emptyList();
        }
        return new ArrayList<>(byDate.subMap(low, true, high, true).values());
    }

    /**
     * Up to {@code limit} entries dated strictly before {@code date}, newest
     * first, skipping {@code excludeId}. Used by the outlier check, so a new
     * value is compared only with history that came before it.
     * O(log n + limit).
     */
    public List<Point> recentBefore(LocalDate date, int limit, long excludeId) {
        List<Point> out = new ArrayList<>(Math.min(limit, byDate.size()));
        NavigableMap<Key, Point> earlier =
                byDate.headMap(new Key(date, Long.MIN_VALUE), false).descendingMap();
        for (Point p : earlier.values()) {
            if (out.size() >= limit) {
                break;
            }
            if (p.id != excludeId) {
                out.add(p);
            }
        }
        return out;
    }

    /**
     * Grid rows for a date range, newest first, each with its change from
     * the entry immediately before it by date.
     *
     * The first entry in the range is compared with the entry just before
     * the range (found with lowerEntry, O(log n)), so the Change column is
     * the same whichever range is selected. Total O(log n + k).
     *
     * @param from first date to include, or null for all history
     * @param to   last date to include, or null for all history
     */
    public List<WeightEntry> rowsNewestFirst(LocalDate from, LocalDate to) {
        List<Point> range = between(from, to);
        if (range.isEmpty()) {
            return Collections.emptyList();
        }
        Point first = range.get(0);
        Map.Entry<Key, Point> before = byDate.lowerEntry(new Key(first.date, first.id));
        Double previous = before == null ? null : before.getValue().weight;

        // Build oldest to newest so each change uses the row just before
        // it, then reverse once: O(k), versus O(k) inserts at index 0,
        // which would be O(k^2) on an ArrayList.
        List<WeightEntry> rows = new ArrayList<>(range.size());
        for (Point p : range) {
            Double change = previous == null ? null : p.weight - previous;
            rows.add(new WeightEntry(p.id, DateFormats.format(p.date), p.weight, change));
            previous = p.weight;
        }
        Collections.reverse(rows);
        return rows;
    }
}
