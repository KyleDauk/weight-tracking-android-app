/*
 * File:     QueryPlanTest.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases)
 * Purpose:  Evidence that idx_weights_user_date changes how SQLite runs the
 *           per-user queries: EXPLAIN QUERY PLAN before (schema version 2)
 *           and after (version 3), plus timings on the same 20,000 rows.
 */
package com.example.weighttracking.data;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.example.weighttracking.data.db.AppDatabase;
import com.example.weighttracking.domain.DateFormats;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Locale;

/**
 * Writes app/build/reports/query-plan/query-plan.md. The assertions check
 * the plans, which are deterministic; the timings are recorded, not
 * asserted, because they depend on the machine.
 */
@RunWith(AndroidJUnit4.class)
@Config(sdk = 34)
public class QueryPlanTest {

    private static final String DB_NAME = "query_plan_test.db";
    private static final int USERS = 20;
    private static final int DAYS_PER_USER = 1_000;
    private static final int RUNS = 200;

    /** The main screen's query in version 2.0, and the one Room runs in version 4.0. */
    private static final String V2_QUERY =
            "SELECT _id, entry_date, weight_value FROM weights WHERE user_id = ?";
    private static final String V3_QUERY =
            "SELECT * FROM weights WHERE user_id = ? ORDER BY entry_date";
    private static final String V3_REPORT =
            "SELECT strftime('%Y-%m', entry_date) AS period, COUNT(*), AVG(weight_value)"
                    + " FROM weights WHERE user_id = ? GROUP BY period";

    private Context context;

    @Before
    public void setUp() {
        context = ApplicationProvider.getApplicationContext();
        context.deleteDatabase(DB_NAME);
    }

    @After
    public void tearDown() {
        context.deleteDatabase(DB_NAME);
    }

    private static String plan(SQLiteDatabase db, String sql) {
        StringBuilder out = new StringBuilder();
        try (Cursor c = db.rawQuery("EXPLAIN QUERY PLAN " + sql, new String[]{"7"})) {
            int detail = c.getColumnIndexOrThrow("detail");
            while (c.moveToNext()) {
                out.append(c.getString(detail)).append('\n');
            }
        }
        return out.toString().trim();
    }

    /** Median microseconds to run the query for one user and read every row. */
    private static double medianMicros(SQLiteDatabase db, String sql) {
        long[] times = new long[RUNS];
        for (int i = 0; i < RUNS; i++) {
            long start = System.nanoTime();
            try (Cursor c = db.rawQuery(sql, new String[]{String.valueOf(1 + (i % USERS))})) {
                while (c.moveToNext()) {
                    c.getDouble(c.getColumnCount() - 1);
                }
            }
            times[i] = System.nanoTime() - start;
        }
        Arrays.sort(times);
        return times[RUNS / 2] / 1_000.0;
    }

    private static void seed(SQLiteDatabase db, boolean iso) {
        LocalDate start = LocalDate.of(2024, 1, 1);
        db.beginTransaction();
        try {
            for (int u = 1; u <= USERS; u++) {
                db.execSQL("INSERT INTO users (_id, username, password_hash, salt, hash_version,"
                        + " failed_attempts, locked_until) VALUES (?, ?, 'h', 's', 2, 0, 0)",
                        new Object[]{u, "user" + u});
            }
            // Interleaved by day, as real use would write them.
            for (int d = 0; d < DAYS_PER_USER; d++) {
                LocalDate day = start.plusDays(d);
                for (int u = 1; u <= USERS; u++) {
                    db.execSQL("INSERT INTO weights (user_id, entry_date, weight_value)"
                            + " VALUES (?, ?, ?)", new Object[]{u,
                            iso ? day.toString() : DateFormats.format(day), 150.0 + (d % 10)});
                }
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    @Test
    public void indexTurnsFullScansIntoIndexSearches() throws IOException {
        // Before: schema version 2, exactly as Enhancement One left it.
        SQLiteDatabase v2 = LegacySchemas.versionTwo(context, DB_NAME);
        seed(v2, false);
        String beforePlan = plan(v2, V2_QUERY);
        double beforeMicros = medianMicros(v2, V2_QUERY);
        v2.close();
        context.deleteDatabase(DB_NAME);

        // After: schema version 3, created by Room.
        AppDatabase room = AppDatabase.build(context, DB_NAME, null, true);
        room.getOpenHelper().getWritableDatabase();
        room.close();
        SQLiteDatabase v3 = SQLiteDatabase.openDatabase(
                context.getDatabasePath(DB_NAME).getPath(), null, SQLiteDatabase.OPEN_READWRITE);
        seed(v3, true);
        v3.execSQL("ANALYZE");
        String afterPlan = plan(v3, V3_QUERY);
        String reportPlan = plan(v3, V3_REPORT);
        double afterMicros = medianMicros(v3, V3_QUERY);
        v3.close();

        assertTrue("Version 2 scans the whole table:\n" + beforePlan, beforePlan.contains("SCAN"));
        assertFalse(beforePlan.contains("INDEX"));
        assertTrue("Version 3 searches the index:\n" + afterPlan,
                afterPlan.contains("SEARCH") && afterPlan.contains("idx_weights_user_date"));
        assertFalse("ORDER BY needs no separate sort:\n" + afterPlan,
                afterPlan.contains("TEMP B-TREE"));
        assertTrue("The report query also uses the index:\n" + reportPlan,
                reportPlan.contains("idx_weights_user_date"));

        File dir = new File("build/reports/query-plan");
        dir.mkdirs();
        try (FileWriter out = new FileWriter(new File(dir, "query-plan.md"))) {
            out.write("# Query plan: weights for one user\n\n");
            out.write(String.format(Locale.US, "%d users x %d days = %,d rows. Median of %d runs"
                    + " for one user (%,d rows returned).%n%n", USERS, DAYS_PER_USER,
                    USERS * DAYS_PER_USER, RUNS, DAYS_PER_USER));
            out.write("| | Version 2 (no index) | Version 3 (idx_weights_user_date) |\n");
            out.write("|---|---|---|\n");
            out.write("| Query | `" + V2_QUERY + "` | `" + V3_QUERY + "` |\n");
            out.write("| Plan | " + beforePlan.replace("\n", "; ") + " | "
                    + afterPlan.replace("\n", "; ") + " |\n");
            out.write(String.format(Locale.US, "| Median time | %.0f us | %.0f us |%n",
                    beforeMicros, afterMicros));
            out.write("\nMonthly report plan (version 3): " + reportPlan.replace("\n", "; ") + "\n");
        }
    }
}
