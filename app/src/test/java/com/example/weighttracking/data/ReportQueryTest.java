/*
 * File:     ReportQueryTest.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases)
 * Purpose:  Robolectric tests for the weekly and monthly SQL reports and the
 *           ProgressReport built from them.
 */
package com.example.weighttracking.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.example.weighttracking.data.db.AppDatabase;
import com.example.weighttracking.data.db.PeriodSummary;
import com.example.weighttracking.data.db.UserEntity;
import com.example.weighttracking.data.db.WeightEntity;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import java.time.LocalDate;
import java.util.List;

@RunWith(AndroidJUnit4.class)
@Config(sdk = 34)
public class ReportQueryTest {

    private static final String DB_NAME = "report_test.db";

    private Context context;
    private AppDatabase db;
    private long user;

    @Before
    public void setUp() {
        context = ApplicationProvider.getApplicationContext();
        context.deleteDatabase(DB_NAME);
        db = AppDatabase.build(context, DB_NAME, null, true);
        UserEntity u = new UserEntity();
        u.username = "JohnDoe";
        u.passwordHash = "h";
        user = db.userDao().insert(u);

        // Mon Oct 26 to Sun Nov 8, 2026, plus one entry a month earlier.
        add(2026, 9, 30, 210.0);   // Wed, September
        add(2026, 10, 26, 206.0);  // Mon, week of Oct 26
        add(2026, 10, 28, 205.0);  // Wed
        add(2026, 11, 1, 204.0);   // Sun, still week of Oct 26, but November
        add(2026, 11, 2, 203.0);   // Mon, week of Nov 2
        add(2026, 11, 8, 201.0);   // Sun, week of Nov 2
    }

    @After
    public void tearDown() {
        db.close();
        context.deleteDatabase(DB_NAME);
    }

    private void add(int y, int m, int d, double w) {
        db.weightDao().insert(WeightEntity.of(user, LocalDate.of(y, m, d), w));
    }

    @Test
    public void weeksStartOnMondayAndIncludeSunday() {
        List<PeriodSummary> weeks = db.reportDao().weekly(user);
        assertEquals(3, weeks.size());
        assertEquals("2026-11-02", weeks.get(0).period);
        assertEquals(2, weeks.get(0).entries);
        assertEquals(202.0, weeks.get(0).average, 1e-9);
        assertEquals(201.0, weeks.get(0).minimum, 1e-9);
        assertEquals(203.0, weeks.get(0).maximum, 1e-9);
        assertEquals("2026-10-26", weeks.get(1).period);
        assertEquals("Sunday Nov 1 belongs to the week of Oct 26", 3, weeks.get(1).entries);
        assertEquals(205.0, weeks.get(1).average, 1e-9);
        assertEquals("2026-09-28", weeks.get(2).period);
    }

    @Test
    public void monthsGroupByCalendarMonth() {
        List<PeriodSummary> months = db.reportDao().monthly(user);
        assertEquals(3, months.size());
        assertEquals("2026-11", months.get(0).period);
        assertEquals(3, months.get(0).entries);
        assertEquals(202.666666, months.get(0).average, 1e-5);
        assertEquals("2026-10", months.get(1).period);
        assertEquals(205.5, months.get(1).average, 1e-9);
        assertEquals("2026-09", months.get(2).period);
    }

    @Test
    public void progressReportAddsLabelsChangesAndTotal() {
        ProgressReport report = ProgressReport.from(ProgressReport.Period.MONTHLY,
                db.reportDao().monthly(user), db.reportDao().firstWeight(user),
                db.reportDao().latestWeight(user));
        assertEquals("November 2026", report.rows.get(0).label);
        assertEquals(202.666666 - 205.5, report.rows.get(0).changeFromPrevious, 1e-5);
        assertNull("The oldest period has nothing to compare with",
                report.rows.get(2).changeFromPrevious);
        assertEquals("Latest by date minus first by date", 201.0 - 210.0, report.totalChange, 1e-9);

        ProgressReport weekly = ProgressReport.from(ProgressReport.Period.WEEKLY,
                db.reportDao().weekly(user), 210.0, 201.0);
        assertEquals("Nov 2, 2026", weekly.rows.get(0).label);
    }

    @Test
    public void emptyHistoryGivesAnEmptyReport() {
        UserEntity u = new UserEntity();
        u.username = "Empty";
        u.passwordHash = "h";
        long empty = db.userDao().insert(u);
        ProgressReport report = ProgressReport.from(ProgressReport.Period.WEEKLY,
                db.reportDao().weekly(empty), db.reportDao().firstWeight(empty),
                db.reportDao().latestWeight(empty));
        assertEquals(0, report.rows.size());
        assertNull(report.totalChange);
    }
}
