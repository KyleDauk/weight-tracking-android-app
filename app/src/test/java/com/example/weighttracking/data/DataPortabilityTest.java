/*
 * File:     DataPortabilityTest.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases)
 * Purpose:  Robolectric tests for CSV export and import and for account
 *           deletion through the real repository and database.
 */
package com.example.weighttracking.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.example.weighttracking.data.db.AppDatabase;
import com.example.weighttracking.data.db.UserEntity;
import com.example.weighttracking.domain.csv.WeightCsv;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import java.io.StringReader;
import java.io.StringWriter;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

@RunWith(AndroidJUnit4.class)
@Config(sdk = 34)
public class DataPortabilityTest {

    private static final String DB_NAME = "data_portability_test.db";
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 22);

    private Context context;
    private AppDatabase db;
    private TrackerRepository repo;
    private long alice;
    private long bob;

    private final Executor inline = Runnable::run;

    @Before
    public void setUp() {
        context = ApplicationProvider.getApplicationContext();
        context.deleteDatabase(DB_NAME);
        db = AppDatabase.build(context, DB_NAME, null, true);
        repo = new RoomTrackerRepository(() -> db, inline, inline);
        alice = addUser("alice");
        bob = addUser("bob");
    }

    @After
    public void tearDown() {
        db.close();
        context.deleteDatabase(DB_NAME);
    }

    private long addUser(String name) {
        UserEntity u = new UserEntity();
        u.username = name;
        u.passwordHash = "h";
        return db.userDao().insert(u);
    }

    private static <T> T await(Consumer<TrackerRepository.Callback<T>> call) {
        final Object[] box = new Object[1];
        call.accept(result -> {
            if (!result.isSuccess()) {
                throw new AssertionError(result.getError());
            }
            box[0] = result.getValue();
        });
        @SuppressWarnings("unchecked")
        T value = (T) box[0];
        return value;
    }

    @Test
    public void exportWritesIsoDatesInDateOrder() {
        DataPortabilityTest.<Long>await(cb -> repo.addWeight(alice, "Nov 10, 2026", 202.4, cb));
        DataPortabilityTest.<Long>await(cb -> repo.addWeight(alice, "Nov 1, 2026", 205.0, cb));
        DataPortabilityTest.<Long>await(cb -> repo.addWeight(bob, "Nov 2, 2026", 230.0, cb));

        StringWriter out = new StringWriter();
        int rows = DataPortabilityTest.<Integer>await(cb -> repo.exportCsv(alice, () -> out, cb));
        assertEquals(2, rows);
        assertEquals("Only Alice's rows, oldest first",
                "date,weight_lb\n2026-11-01,205\n2026-11-10,202.4\n", out.toString());
    }

    @Test
    public void exportThenImportRoundTripsIntoAnotherAccount() {
        DataPortabilityTest.<Long>await(cb -> repo.addWeight(alice, "Nov 1, 2026", 205.0, cb));
        DataPortabilityTest.<Long>await(cb -> repo.addWeight(alice, "Nov 2, 2026", 204.6, cb));
        StringWriter out = new StringWriter();
        DataPortabilityTest.<Integer>await(cb -> repo.exportCsv(alice, () -> out, cb));

        WeightCsv.ParseResult result = DataPortabilityTest.<WeightCsv.ParseResult>await(cb ->
                repo.importCsv(bob, () -> new StringReader(out.toString()), TODAY, cb));
        assertEquals(2, result.accepted.size());
        List<WeightEntry> bobs = DataPortabilityTest.<List<WeightEntry>>await(cb -> repo.loadWeights(bob, cb));
        assertEquals(2, bobs.size());
        assertEquals("Nov 2, 2026", bobs.get(0).getEntryDate());
        assertEquals(204.6, bobs.get(0).getWeightValue(), 1e-9);
    }

    @Test
    public void importKeepsExistingDaysAndReportsBadLines() {
        DataPortabilityTest.<Long>await(cb -> repo.addWeight(alice, "Nov 1, 2026", 205.0, cb));
        // Load once so the cache exists; the import must refresh it.
        DataPortabilityTest.<List<WeightEntry>>await(cb -> repo.loadWeights(alice, cb));

        String csv = "date,weight_lb\n"
                + "2026-11-01,199\n"      // line 2: already logged, not overwritten
                + "2026-11-02,204.5\n"    // line 3: imported
                + "2026-11-03,abc\n"      // line 4: not a number
                + "2026-11-04,203.9\n";   // line 5: imported
        WeightCsv.ParseResult result = DataPortabilityTest.<WeightCsv.ParseResult>await(cb ->
                repo.importCsv(alice, () -> new StringReader(csv), TODAY, cb));

        assertEquals(2, result.accepted.size());
        assertEquals(2, result.rejected.size());
        assertEquals(2, result.rejected.get(0).line);
        assertEquals(WeightCsv.RowProblem.ALREADY_LOGGED, result.rejected.get(0).problem);
        assertEquals(4, result.rejected.get(1).line);

        List<WeightEntry> rows = DataPortabilityTest.<List<WeightEntry>>await(cb -> repo.loadWeights(alice, cb));
        assertEquals("The cache shows the imported rows", 3, rows.size());
        assertEquals(205.0, rows.get(2).getWeightValue(), 1e-9);
    }

    @Test
    public void aRejectedFileImportsNothing() {
        WeightCsv.ParseResult result = DataPortabilityTest.<WeightCsv.ParseResult>await(cb ->
                repo.importCsv(alice, () -> new StringReader("when,how much\n2026-11-02,204\n"),
                        TODAY, cb));
        assertEquals(WeightCsv.FileProblem.MISSING_HEADER, result.fileProblem);
        assertEquals(0, db.weightDao().forUser(alice).size());
    }

    @Test
    public void deletingAnAccountRemovesEveryRowIncludingQuarantine() {
        DataPortabilityTest.<Long>await(cb -> repo.addWeight(alice, "Nov 1, 2026", 205.0, cb));
        DataPortabilityTest.<Void>await(cb -> repo.saveGoal(alice, 180.0, cb));
        DataPortabilityTest.<Long>await(cb -> repo.addMeasurement(alice, "Nov 1, 2026", 34, 40, cb));
        DataPortabilityTest.<Void>await(cb -> repo.saveHeight(alice, 66, cb));
        DataPortabilityTest.<Long>await(cb -> repo.addWeight(bob, "Nov 1, 2026", 230.0, cb));
        db.getOpenHelper().getWritableDatabase().execSQL("INSERT INTO migration_quarantine"
                + " (source_table, user_id, reason) VALUES ('weights', ?, 'OUT_OF_RANGE')",
                new Object[]{alice});

        DataPortabilityTest.<Void>await(cb -> repo.deleteAccount(alice, cb));

        assertNull(db.userDao().findById(alice));
        assertEquals(0, db.weightDao().forUser(alice).size());
        assertNull(db.goalDao().goalFor(alice));
        assertEquals(0, db.measurementDao().forUserNewestFirst(alice).size());
        assertNull(db.profileDao().forUser(alice));
        assertEquals(0, db.quarantineDao().count());
        assertEquals("Bob keeps his data", 1, db.weightDao().forUser(bob).size());
        assertTrue(DataPortabilityTest.<List<WeightEntry>>await(cb -> repo.loadWeights(alice, cb)).isEmpty());
    }

    @Test
    public void measurementsAreListedByDateNotByEntryOrder() {
        DataPortabilityTest.<Long>await(cb -> repo.addMeasurement(alice, "Nov 10, 2026", 33, 40, cb));
        DataPortabilityTest.<Long>await(cb -> repo.addMeasurement(alice, "Nov 1, 2026", 35, 41, cb)); // back-dated
        List<MeasurementEntry> rows = DataPortabilityTest.<List<MeasurementEntry>>await(cb -> repo.loadMeasurements(alice, cb));
        assertEquals("Nov 10, 2026", rows.get(0).getMeasureDate());
        assertEquals(-2.0, rows.get(0).getWaistChange(), 1e-9);
    }
}
