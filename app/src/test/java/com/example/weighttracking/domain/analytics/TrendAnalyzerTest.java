/*
 * File:     TrendAnalyzerTest.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  3.0 (Enhancement Two: algorithms and data structures)
 * Purpose:  Checks the moving average, regression, and goal projection
 *           against values calculated by hand, plus every report status.
 */
package com.example.weighttracking.domain.analytics;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import com.example.weighttracking.domain.analytics.TrendReport.Status;

import org.junit.Test;

import java.time.LocalDate;

public class TrendAnalyzerTest {

    private static LocalDate nov(int day) {
        return LocalDate.of(2026, 11, day);
    }

    // ---------- moving average ----------

    @Test
    public void movingAverageUsesCalendarDaysNotEntryCounts() {
        WeightHistory h = new WeightHistory();
        h.put(1, nov(1), 200);
        h.put(2, nov(2), 198);
        h.put(3, nov(4), 196);
        h.put(4, nov(8), 194);   // window Nov 2-8: Nov 1 drops out
        h.put(5, nov(9), 192);   // window Nov 3-9: Nov 2 drops out

        double[] avg = TrendAnalyzer.movingAverage(h.between(null, null), 7);
        // By hand: 200; (200+198)/2; (200+198+196)/3; (198+196+194)/3; (196+194+192)/3
        assertArrayEquals(new double[]{200, 199, 198, 196, 194}, avg, 1e-9);
    }

    @Test(expected = IllegalArgumentException.class)
    public void movingAverageRejectsZeroWindow() {
        TrendAnalyzer.movingAverage(new WeightHistory().between(null, null), 0);
    }

    // ---------- regression ----------

    @Test
    public void regressionMatchesHandCalculation() {
        // Days 0-3, weights 200, 202, 201, 205.
        // k=4, Sx=6, Sy=808, Sxx=14, Sxy=1219
        // slope = (4*1219 - 6*808) / (4*14 - 36) = 28/20 = 1.4
        // intercept = (808 - 1.4*6) / 4 = 199.9
        WeightHistory h = new WeightHistory();
        h.put(1, nov(1), 200);
        h.put(2, nov(2), 202);
        h.put(3, nov(3), 201);
        h.put(4, nov(4), 205);

        TrendAnalyzer.Line line = TrendAnalyzer.fitLine(h.between(null, null));
        assertEquals(1.4, line.slope, 1e-9);
        assertEquals(199.9, line.intercept, 1e-9);
        assertEquals(nov(1), line.origin);
        assertEquals(4, line.count);
        assertEquals(199.9 + 1.4 * 9, line.valueOn(nov(10)), 1e-9);
    }

    @Test
    public void regressionNeedsTwoDistinctDays() {
        WeightHistory one = new WeightHistory();
        one.put(1, nov(1), 200);
        assertNull(TrendAnalyzer.fitLine(one.between(null, null)));

        WeightHistory sameDay = new WeightHistory();
        sameDay.put(1, nov(1), 200);
        sameDay.put(2, nov(1), 199);
        assertNull("All x equal: slope undefined", TrendAnalyzer.fitLine(sameDay.between(null, null)));
    }

    // ---------- full analysis ----------

    /** 200 lb on Nov 1 falling 0.5 lb per day, logged every other day. */
    private static WeightHistory steadyLoss() {
        WeightHistory h = new WeightHistory();
        h.put(1, nov(1), 200.0);
        h.put(2, nov(3), 199.0);
        h.put(3, nov(5), 198.0);
        h.put(4, nov(7), 197.0);
        return h;
    }

    @Test
    public void projectsGoalDateOnAPerfectLine() {
        // goal = 200 - 0.5x  ->  x = 20 days after Nov 1 = Nov 21
        TrendReport r = TrendAnalyzer.analyze(steadyLoss(), nov(7), 0, 190.0);
        assertEquals(Status.ON_TRACK, r.status);
        assertEquals(nov(21), r.projectedGoalDate);
        assertEquals(-3.5, r.weeklyRate, 1e-9);
        assertEquals((200 + 199 + 198 + 197) / 4.0, r.movingAverage, 1e-9);
        assertEquals(4, r.entriesInRange);
    }

    @Test
    public void rangeLimitsRowsButAverageLooksBackAFullWeek() {
        // 3-day range (Nov 5-7) holds two entries, but the 7-day average
        // at Nov 7 still includes Nov 1 and Nov 3.
        TrendReport r = TrendAnalyzer.analyze(steadyLoss(), nov(7), 3, 190.0);
        assertEquals(2, r.entriesInRange);
        assertEquals(198.5, r.movingAverage, 1e-9);
    }

    @Test
    public void onlyTheLastThirtyDaysDriveTheProjection() {
        WeightHistory h = steadyLoss();
        // Months-old gain must not cancel this month's loss.
        h.put(10, LocalDate.of(2026, 8, 1), 180);
        h.put(11, LocalDate.of(2026, 8, 15), 185);
        TrendReport r = TrendAnalyzer.analyze(h, nov(7), 0, 190.0);
        assertEquals(Status.ON_TRACK, r.status);
        assertEquals(nov(21), r.projectedGoalDate);
    }

    @Test
    public void statusesForEveryCase() {
        assertEquals(Status.NO_GOAL,
                TrendAnalyzer.analyze(steadyLoss(), nov(7), 0, null).status);
        assertEquals(Status.GOAL_REACHED,
                TrendAnalyzer.analyze(steadyLoss(), nov(7), 0, 197.0).status);

        WeightHistory flat = new WeightHistory();
        flat.put(1, nov(1), 200);
        flat.put(2, nov(7), 200);
        assertEquals(Status.FLAT, TrendAnalyzer.analyze(flat, nov(7), 0, 190.0).status);

        WeightHistory gaining = new WeightHistory();
        gaining.put(1, nov(1), 200);
        gaining.put(2, nov(7), 203);
        assertEquals(Status.MOVING_AWAY,
                TrendAnalyzer.analyze(gaining, nov(7), 0, 190.0).status);

        WeightHistory slow = new WeightHistory();     // -0.02 lb per day
        slow.put(1, nov(1), 300.0);
        slow.put(2, nov(11), 299.8);
        TrendReport far = TrendAnalyzer.analyze(slow, nov(11), 0, 150.0);
        assertEquals(Status.BEYOND_HORIZON, far.status);
        assertNull(far.projectedGoalDate);

        WeightHistory single = new WeightHistory();
        single.put(1, nov(7), 200);
        TrendReport one = TrendAnalyzer.analyze(single, nov(7), 0, 190.0);
        assertEquals(Status.NOT_ENOUGH_DATA, one.status);
        assertEquals(200.0, one.movingAverage, 1e-9);
        assertNull(one.weeklyRate);

        TrendReport none = TrendAnalyzer.analyze(new WeightHistory(), nov(7), 30, 190.0);
        assertEquals(Status.NOT_ENOUGH_DATA, none.status);
        assertNull(none.movingAverage);
        assertEquals(0, none.entriesInRange);
    }

    @Test
    public void projectionNeverLandsInThePast() {
        // By hand: slope = -0.41, intercept = 199.88, so the fitted line
        // reaches 197.5 at x = 5.8 days (Nov 7). On Nov 9 the newest
        // reading (197.6) is still above the goal, so the estimate is today.
        WeightHistory h = new WeightHistory();
        h.put(1, nov(1), 200.0);
        h.put(2, nov(3), 199.0);
        h.put(3, nov(5), 198.0);
        h.put(4, nov(7), 197.6);
        TrendReport r = TrendAnalyzer.analyze(h, nov(9), 0, 197.5);
        assertEquals(Status.ON_TRACK, r.status);
        assertEquals(nov(9), r.projectedGoalDate);
    }
}
