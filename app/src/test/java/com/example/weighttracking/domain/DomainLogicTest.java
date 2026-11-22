/*
 * File:     DomainLogicTest.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  2.0 (Enhancement One: software design and engineering)
 * Purpose:  Unit tests for HealthMetrics, GoalSummary, and DateFormats.
 */
package com.example.weighttracking.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.weighttracking.R;
import com.example.weighttracking.data.UserProfile;
import com.example.weighttracking.data.WeightEntry;

import org.junit.Test;

import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;

public class DomainLogicTest {

    // ---------- HealthMetrics ----------

    @Test
    public void bmiUsesImperialFormula() {
        // 703 * 180 / 70^2 = 25.82...
        assertEquals(25.82, HealthMetrics.bmi(180, 70), 0.01);
        assertEquals(0, HealthMetrics.bmi(180, 0), 0);
    }

    @Test
    public void bmiCategoriesMatchCdcBoundaries() {
        assertEquals(R.string.bmi_underweight, HealthMetrics.bmiCategoryRes(18.49));
        assertEquals(R.string.bmi_healthy, HealthMetrics.bmiCategoryRes(18.5));
        assertEquals(R.string.bmi_healthy, HealthMetrics.bmiCategoryRes(24.99));
        assertEquals(R.string.bmi_overweight, HealthMetrics.bmiCategoryRes(25.0));
        assertEquals(R.string.bmi_obesity, HealthMetrics.bmiCategoryRes(30.0));
    }

    @Test
    public void waistToHipThresholdsDependOnSex() {
        assertEquals(0.875, HealthMetrics.waistToHipRatio(35, 40), 1e-9);
        assertEquals(R.string.whr_low, HealthMetrics.whrCategoryRes(0.875, UserProfile.Sex.MALE));
        assertEquals(R.string.whr_elevated,
                HealthMetrics.whrCategoryRes(0.875, UserProfile.Sex.FEMALE));
        assertEquals(R.string.whr_needs_sex,
                HealthMetrics.whrCategoryRes(0.875, UserProfile.Sex.UNSPECIFIED));
    }

    // ---------- GoalSummary ----------

    @Test
    public void goalSummaryStates() {
        assertEquals(GoalSummary.Status.NO_GOAL,
                GoalSummary.from(entries(200), null).status);
        assertEquals(GoalSummary.Status.NO_ENTRIES,
                GoalSummary.from(Collections.emptyList(), 180.0).status);

        GoalSummary remaining = GoalSummary.from(entries(205.6, 210), 180.0);
        assertEquals(GoalSummary.Status.REMAINING, remaining.status);
        assertEquals(25.6, remaining.remaining, 1e-9);
        assertEquals(205.6, remaining.latest, 1e-9);

        assertEquals(GoalSummary.Status.REACHED,
                GoalSummary.from(entries(180.0, 190), 180.0).status);
    }

    @Test
    public void goalReachedRule() {
        assertTrue(GoalSummary.isGoalReached(179.9, 180.0));
        assertTrue(GoalSummary.isGoalReached(180.0, 180.0));
        assertFalse(GoalSummary.isGoalReached(180.1, 180.0));
        assertFalse(GoalSummary.isGoalReached(150, null));
    }

    // ---------- DateFormats ----------

    @Test
    public void dateFormatRoundTrips() {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(2026, Calendar.JULY, 27);
        String text = DateFormats.format(c.getTime());
        assertEquals("Jul 27, 2026", text);
        Date parsed = DateFormats.parse(text);
        assertEquals(c.getTime(), parsed);
    }

    @Test
    public void dateParsingIsStrict() {
        assertNull(DateFormats.parse("Feb 30, 2026"));
        assertNull(DateFormats.parse("2026-07-27"));
        assertNull(DateFormats.parse(null));
    }

    /** Newest first, like the repository returns. */
    private static java.util.List<WeightEntry> entries(double... newestFirst) {
        WeightEntry[] out = new WeightEntry[newestFirst.length];
        for (int i = 0; i < newestFirst.length; i++) {
            out[i] = new WeightEntry(i + 1, "Nov 1, 2026", newestFirst[i], null);
        }
        return Arrays.asList(out);
    }
}
