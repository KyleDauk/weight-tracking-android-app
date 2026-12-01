/*
 * File:     OutlierDetectorTest.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  3.0 (Enhancement Two: algorithms and data structures)
 * Purpose:  Tests both outlier rules, the standard deviation floor, and
 *           Welford's algorithm against a two-pass calculation.
 */
package com.example.weighttracking.domain.analytics;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.util.Random;

public class OutlierDetectorTest {

    private static LocalDate nov(int day) {
        return LocalDate.of(2026, 11, day);
    }

    @Test
    public void noHistoryNeverFlags() {
        assertFalse(OutlierDetector.isLikelyTypo(new WeightHistory(), -1, nov(1), 400));
    }

    @Test
    public void shortHistoryUsesFivePoundsPerDay() {
        WeightHistory h = new WeightHistory();
        h.put(1, nov(10), 200);
        assertTrue("6 lb in 1 day", OutlierDetector.isLikelyTypo(h, -1, nov(11), 206));
        assertFalse("4 lb in 1 day", OutlierDetector.isLikelyTypo(h, -1, nov(11), 204));
        assertFalse("12 lb over 3 days is within 15",
                OutlierDetector.isLikelyTypo(h, -1, nov(13), 212));
    }

    @Test
    public void longHistoryUsesThreeStandardDeviationsWithFloor() {
        // Seven readings: mean 200, sample SD = sqrt(4/6) = 0.816, which
        // the 1 lb floor raises to 1.0, so the limit is 200 +/- 3.0.
        WeightHistory h = new WeightHistory();
        double[] values = {200, 201, 199, 200, 201, 199, 200};
        for (int i = 0; i < values.length; i++) {
            h.put(i + 1, nov(i + 1), values[i]);
        }
        assertTrue(OutlierDetector.isLikelyTypo(h, -1, nov(10), 203.5));
        assertTrue(OutlierDetector.isLikelyTypo(h, -1, nov(10), 196.4));
        assertFalse(OutlierDetector.isLikelyTypo(h, -1, nov(10), 202.5));
        assertTrue("A slipped digit", OutlierDetector.isLikelyTypo(h, -1, nov(10), 20.0));
    }

    @Test
    public void editingExcludesTheRowFromItsOwnBaseline() {
        WeightHistory h = new WeightHistory();
        h.put(1, nov(1), 200);
        h.put(2, nov(2), 150);   // the typo being corrected
        // Correcting row 2 to 199 compares with row 1 only.
        assertFalse(OutlierDetector.isLikelyTypo(h, 2, nov(2), 199));
    }

    @Test
    public void welfordMatchesTwoPassFormula() {
        Random random = new Random(42);
        OutlierDetector.RunningStats stats = new OutlierDetector.RunningStats();
        double[] values = new double[10_000];
        for (int i = 0; i < values.length; i++) {
            values[i] = 180 + random.nextGaussian() * 4;
            stats.add(values[i]);
        }
        double mean = 0;
        for (double v : values) {
            mean += v;
        }
        mean /= values.length;
        double squares = 0;
        for (double v : values) {
            squares += (v - mean) * (v - mean);
        }
        double variance = squares / (values.length - 1);

        assertEquals(values.length, stats.count());
        assertEquals(mean, stats.mean(), 1e-9);
        assertEquals(variance, stats.variance(), 1e-9);
    }

    @Test
    public void welfordEdgeCases() {
        OutlierDetector.RunningStats stats = new OutlierDetector.RunningStats();
        assertEquals(0, stats.variance(), 0);
        stats.add(5);
        assertEquals(5, stats.mean(), 0);
        assertEquals("One value has no spread", 0, stats.variance(), 0);
    }
}
