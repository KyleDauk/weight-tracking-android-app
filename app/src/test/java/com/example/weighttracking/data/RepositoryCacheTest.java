/*
 * File:     RepositoryCacheTest.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases).
 *           Version 3.0 added this test class in Enhancement Two.
 * Purpose:  Robolectric tests proving the repository's in-memory
 *           WeightHistory always agrees with the database after adds, edits,
 *           deletes, back-dated entries, and cache clears.
 */
package com.example.weighttracking.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.example.weighttracking.data.db.AppDatabase;
import com.example.weighttracking.data.db.UserEntity;
import com.example.weighttracking.data.db.WeightEntity;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.Executor;

@RunWith(AndroidJUnit4.class)
@Config(sdk = 34)
public class RepositoryCacheTest {

    private static final String DB_NAME = "repository_cache_test.db";

    private Context context;
    private AppDatabase db;
    private long user;

    /** Runs "background" work inline so each call completes before the next line. */
    private final Executor inline = Runnable::run;

    @Before
    public void setUp() {
        context = ApplicationProvider.getApplicationContext();
        context.deleteDatabase(DB_NAME);
        db = AppDatabase.build(context, DB_NAME, null, true);
        UserEntity u = new UserEntity();
        u.username = "JohnDoe";
        u.passwordHash = "h";
        user = db.userDao().insert(u);
    }

    @After
    public void tearDown() {
        db.close();
        context.deleteDatabase(DB_NAME);
    }

    private static <T> T await(java.util.function.Consumer<TrackerRepository.Callback<T>> call) {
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

    /** What a brand-new repository (no cache) reads straight from SQLite. */
    private List<WeightEntry> freshFromDatabase() {
        TrackerRepository fresh = new RoomTrackerRepository(() -> db, inline, inline);
        return RepositoryCacheTest.<List<WeightEntry>>await(cb -> fresh.loadWeights(user, cb));
    }

    private static void assertSameRows(List<WeightEntry> expected, List<WeightEntry> actual) {
        assertEquals(expected.size(), actual.size());
        for (int i = 0; i < expected.size(); i++) {
            assertEquals(expected.get(i).getId(), actual.get(i).getId());
            assertEquals(expected.get(i).getEntryDate(), actual.get(i).getEntryDate());
            assertEquals(expected.get(i).getWeightValue(), actual.get(i).getWeightValue(), 1e-9);
        }
    }

    @Test
    public void cacheMatchesDatabaseThroughEveryKindOfWrite() {
        TrackerRepository repo = new RoomTrackerRepository(() -> db, inline, inline);

        long a = RepositoryCacheTest.<Long>await(cb -> repo.addWeight(user, "Nov 10, 2026", 202.0, cb));
        RepositoryCacheTest.<Long>await(cb -> repo.addWeight(user, "Nov 1, 2026", 207.0, cb));     // back-dated
        long c = RepositoryCacheTest.<Long>await(cb -> repo.addWeight(user, "Nov 5, 2026", 204.0, cb));
        assertSameRows(freshFromDatabase(), RepositoryCacheTest.<List<WeightEntry>>await(cb -> repo.loadWeights(user, cb)));

        RepositoryCacheTest.<Void>await(cb -> repo.updateWeight(user, c, "Nov 12, 2026", 201.0, cb)); // moves to newest
        RepositoryCacheTest.<Void>await(cb -> repo.deleteWeight(user, a, cb));
        List<WeightEntry> cached = RepositoryCacheTest.<List<WeightEntry>>await(cb -> repo.loadWeights(user, cb));
        assertSameRows(freshFromDatabase(), cached);

        assertEquals("Newest by date", c, cached.get(0).getId());
        assertEquals(-6.0, cached.get(0).getChangeFromPrevious(), 1e-9);
        assertEquals(201.0, RepositoryCacheTest.<Double>await(cb -> repo.loadLatestWeight(user, cb)), 1e-9);
    }

    @Test
    public void dashboardAndChecksUseTheTree() {
        TrackerRepository repo = new RoomTrackerRepository(() -> db, inline, inline);
        RepositoryCacheTest.<Long>await(cb -> repo.addWeight(user, "Nov 1, 2026", 200.0, cb));
        RepositoryCacheTest.<Long>await(cb -> repo.addWeight(user, "Nov 3, 2026", 199.0, cb));
        RepositoryCacheTest.<Void>await(cb -> repo.saveGoal(user, 190.0, cb));

        Dashboard d = RepositoryCacheTest.<Dashboard>await(cb -> repo.loadDashboard(user, LocalDate.of(2026, 11, 3), 0, cb));
        assertEquals(2, d.rows.size());
        assertNotNull(d.trend.projectedGoalDate);

        assertEquals(TrackerRepository.EntryCheck.DUPLICATE_DATE,
                RepositoryCacheTest.<TrackerRepository.EntryCheck>await(cb -> repo.checkEntry(user, -1, LocalDate.of(2026, 11, 3), 198.5, cb)));
        assertEquals(TrackerRepository.EntryCheck.LIKELY_TYPO,
                RepositoryCacheTest.<TrackerRepository.EntryCheck>await(cb -> repo.checkEntry(user, -1, LocalDate.of(2026, 11, 4), 150.0, cb)));
        assertEquals(TrackerRepository.EntryCheck.OK,
                RepositoryCacheTest.<TrackerRepository.EntryCheck>await(cb -> repo.checkEntry(user, -1, LocalDate.of(2026, 11, 4), 198.6, cb)));
    }

    @Test
    public void clearCacheRebuildsFromDatabaseOnNextRead() {
        TrackerRepository repo = new RoomTrackerRepository(() -> db, inline, inline);
        RepositoryCacheTest.<Long>await(cb -> repo.addWeight(user, "Nov 1, 2026", 200.0, cb));
        assertEquals(1, RepositoryCacheTest.<List<WeightEntry>>await(cb -> repo.loadWeights(user, cb)).size());

        // A write made behind the repository's back is only visible after
        // the cache is cleared, which proves reads come from the cache.
        db.weightDao().insert(WeightEntity.of(user, LocalDate.of(2026, 11, 2), 199.0));
        assertEquals(1, RepositoryCacheTest.<List<WeightEntry>>await(cb -> repo.loadWeights(user, cb)).size());
        repo.clearCache();
        assertEquals(2, RepositoryCacheTest.<List<WeightEntry>>await(cb -> repo.loadWeights(user, cb)).size());
    }
}
