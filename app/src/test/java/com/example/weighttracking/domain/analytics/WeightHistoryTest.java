/*
 * File:     WeightHistoryTest.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  3.0 (Enhancement Two: algorithms and data structures)
 * Purpose:  Unit tests for the date-ordered index: ordering, range
 *           queries, duplicate detection, moves, removals, and the
 *           change column across range boundaries.
 */
package com.example.weighttracking.domain.analytics;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.weighttracking.data.WeightEntry;
import com.example.weighttracking.domain.analytics.WeightHistory.Point;

import org.junit.Test;

import java.time.LocalDate;
import java.util.List;

public class WeightHistoryTest {

    private static LocalDate nov(int day) {
        return LocalDate.of(2026, 11, day);
    }

    @Test
    public void emptyHistory() {
        WeightHistory h = new WeightHistory();
        assertTrue(h.isEmpty());
        assertNull(h.latest());
        assertNull(h.earliest());
        assertTrue(h.between(null, null).isEmpty());
        assertTrue(h.rowsNewestFirst(null, null).isEmpty());
        assertFalse(h.hasEntryOn(nov(1), -1));
    }

    @Test
    public void entriesStayInDateOrderWhateverTheInsertOrder() {
        WeightHistory h = new WeightHistory();
        h.put(1, nov(10), 202);
        h.put(2, nov(1), 207);   // back-dated
        h.put(3, nov(5), 204);

        List<Point> all = h.between(null, null);
        assertEquals(nov(1), all.get(0).date);
        assertEquals(nov(5), all.get(1).date);
        assertEquals(nov(10), all.get(2).date);
        assertEquals(1, h.latest().id);
        assertEquals(2, h.earliest().id);
    }

    @Test
    public void rangeQueryIsInclusiveOnBothEnds() {
        WeightHistory h = new WeightHistory();
        for (int d = 1; d <= 20; d++) {
            h.put(d, nov(d), 200 - d);
        }
        List<Point> range = h.between(nov(5), nov(9));
        assertEquals(5, range.size());
        assertEquals(nov(5), range.get(0).date);
        assertEquals(nov(9), range.get(4).date);

        assertEquals(20, h.between(null, null).size());
        assertEquals(4, h.between(null, nov(4)).size());
        assertEquals(2, h.between(nov(19), null).size());
        assertTrue("Reversed bounds give nothing", h.between(nov(9), nov(5)).isEmpty());
    }

    @Test
    public void duplicateDateDetectionExcludesTheRowBeingEdited() {
        WeightHistory h = new WeightHistory();
        h.put(7, nov(3), 200);
        assertTrue(h.hasEntryOn(nov(3), -1));
        assertFalse("Editing row 7 may keep its own date", h.hasEntryOn(nov(3), 7));
        assertFalse(h.hasEntryOn(nov(4), -1));
    }

    @Test
    public void legacySameDayEntriesAreBothKept() {
        // Version 1.0 allowed two readings on one date; neither may vanish.
        WeightHistory h = new WeightHistory();
        h.put(1, nov(3), 201);
        h.put(2, nov(3), 200);
        assertEquals(2, h.size());
        assertEquals("Ties break by id", 2, h.latest().id);
        assertTrue("Row 1 still sees row 2 on that date", h.hasEntryOn(nov(3), 1));
    }

    @Test
    public void putWithExistingIdMovesTheEntry() {
        WeightHistory h = new WeightHistory();
        h.put(1, nov(1), 205);
        h.put(2, nov(5), 203);
        h.put(1, nov(9), 201);     // edit: new date and value
        assertEquals(2, h.size());
        assertEquals(1, h.latest().id);
        assertEquals(201.0, h.latest().weight, 1e-9);
        assertFalse(h.hasEntryOn(nov(1), -1));
    }

    @Test
    public void removeById() {
        WeightHistory h = new WeightHistory();
        h.put(1, nov(1), 205);
        h.put(2, nov(2), 204);
        assertTrue(h.remove(2));
        assertFalse(h.remove(2));
        assertEquals(1, h.size());
        assertEquals(1, h.latest().id);
    }

    @Test
    public void recentBeforeIsNewestFirstAndStrictlyEarlier() {
        WeightHistory h = new WeightHistory();
        for (int d = 1; d <= 10; d++) {
            h.put(d, nov(d), 200 - d);
        }
        List<Point> recent = h.recentBefore(nov(8), 3, -1);
        assertEquals(3, recent.size());
        assertEquals(nov(7), recent.get(0).date);
        assertEquals(nov(5), recent.get(2).date);

        List<Point> skipping = h.recentBefore(nov(8), 3, 7);
        assertEquals(nov(6), skipping.get(0).date);
    }

    @Test
    public void rowsCarryChangeByDateEvenAcrossTheRangeStart() {
        WeightHistory h = new WeightHistory();
        h.put(1, nov(1), 210.0);
        h.put(2, nov(8), 206.5);
        h.put(3, nov(10), 205.0);

        List<WeightEntry> rows = h.rowsNewestFirst(nov(8), null);
        assertEquals(2, rows.size());
        assertEquals("Nov 10, 2026", rows.get(0).getEntryDate());
        assertEquals(-1.5, rows.get(0).getChangeFromPrevious(), 1e-9);
        // Nov 8 compares with Nov 1, which is outside the range.
        assertEquals(-3.5, rows.get(1).getChangeFromPrevious(), 1e-9);

        assertNull(h.rowsNewestFirst(null, null).get(2).getChangeFromPrevious());
    }
}
