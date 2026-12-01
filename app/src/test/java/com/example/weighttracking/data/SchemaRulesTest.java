/*
 * File:     SchemaRulesTest.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases)
 * Purpose:  Robolectric tests proving the database itself enforces the
 *           version 3 rules (range, date format, one entry per day, foreign
 *           keys, cascading delete) on new installs and upgraded databases.
 */
package com.example.weighttracking.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.fail;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteConstraintException;
import android.database.sqlite.SQLiteDatabase;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.example.weighttracking.data.db.AppDatabase;
import com.example.weighttracking.data.db.GoalEntity;
import com.example.weighttracking.data.db.MeasurementEntity;
import com.example.weighttracking.data.db.ProfileEntity;
import com.example.weighttracking.data.db.UserEntity;
import com.example.weighttracking.data.db.WeightEntity;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import java.time.LocalDate;

@RunWith(AndroidJUnit4.class)
@Config(sdk = 34)
public class SchemaRulesTest {

    private static final String DB_NAME = "schema_rules_test.db";
    private static final LocalDate DAY = LocalDate.of(2026, 11, 5);

    private Context context;
    private AppDatabase db;

    @Before
    public void setUp() {
        context = ApplicationProvider.getApplicationContext();
        context.deleteDatabase(DB_NAME);
    }

    @After
    public void tearDown() {
        if (db != null) {
            db.close();
        }
        context.deleteDatabase(DB_NAME);
    }

    private AppDatabase freshInstall() {
        db = AppDatabase.build(context, DB_NAME, null, true);
        return db;
    }

    /** A version 2 file with one user, upgraded by Room. */
    private AppDatabase upgradedInstall() {
        SQLiteDatabase v2 = LegacySchemas.versionTwo(context, DB_NAME);
        v2.execSQL("INSERT INTO users (username, password_hash, salt, hash_version) "
                + "VALUES ('alice', 'h', 's', 2)");
        v2.close();
        db = AppDatabase.build(context, DB_NAME, null, true);
        return db;
    }

    private static long addUser(AppDatabase db, String name) {
        UserEntity u = new UserEntity();
        u.username = name;
        u.passwordHash = "h";
        u.salt = "s";
        u.hashVersion = 2;
        return db.userDao().insert(u);
    }

    private static void expectRejected(String rule, Runnable write) {
        try {
            write.run();
            fail("The database accepted a row that breaks: " + rule);
        } catch (SQLiteConstraintException expected) {
            // The rule is enforced by SQLite itself.
        }
    }

    private void checkAllRules(AppDatabase db, long user) {
        expectRejected("weight range (low)",
                () -> db.weightDao().insert(WeightEntity.of(user, DAY, 49.9)));
        expectRejected("weight range (high)",
                () -> db.weightDao().insert(WeightEntity.of(user, DAY, 1000.1)));
        expectRejected("weight NOT NULL (NaN)",
                () -> db.weightDao().insert(WeightEntity.of(user, DAY, Double.NaN)));
        expectRejected("foreign key", () -> db.weightDao().insert(WeightEntity.of(9999, DAY, 150)));
        expectRejected("ISO date format", () -> db.getOpenHelper().getWritableDatabase().execSQL(
                "INSERT INTO weights (user_id, entry_date, weight_value) VALUES (?, 'Nov 5, 2026', 150)",
                new Object[]{user}));

        long id = db.weightDao().insert(WeightEntity.of(user, DAY, 150));
        expectRejected("one entry per day",
                () -> db.weightDao().insert(WeightEntity.of(user, DAY, 151)));
        expectRejected("range on update",
                () -> db.weightDao().update(user, id, DAY, 2000));

        GoalEntity goal = new GoalEntity();
        goal.userId = user;
        goal.goalWeight = 10;
        expectRejected("goal range", () -> db.goalDao().insert(goal));
    }

    @Test
    public void freshInstallEnforcesEveryRule() {
        AppDatabase db = freshInstall();
        checkAllRules(db, addUser(db, "bob"));
    }

    @Test
    public void upgradedInstallEnforcesTheSameRules() {
        AppDatabase db = upgradedInstall();
        checkAllRules(db, 1);
    }

    @Test
    public void upgradedAndFreshSchemasHaveTheSameTriggersAndIndexes() {
        String query = "SELECT type || ':' || name FROM sqlite_master"
                + " WHERE type IN ('index', 'trigger') AND name NOT LIKE 'sqlite_autoindex%'"
                + " ORDER BY name";
        StringBuilder fresh = new StringBuilder();
        try (Cursor c = freshInstall().getOpenHelper().getWritableDatabase().query(query)) {
            while (c.moveToNext()) {
                fresh.append(c.getString(0)).append('\n');
            }
        }
        db.close();
        context.deleteDatabase(DB_NAME);

        StringBuilder upgraded = new StringBuilder();
        try (Cursor c = upgradedInstall().getOpenHelper().getWritableDatabase().query(query)) {
            while (c.moveToNext()) {
                upgraded.append(c.getString(0)).append('\n');
            }
        }
        assertEquals(fresh.toString(), upgraded.toString());
    }

    @Test
    public void deletingAUserCascadesToEveryChildTable() {
        AppDatabase db = freshInstall();
        long alice = addUser(db, "alice");
        long bob = addUser(db, "bob");
        db.weightDao().insert(WeightEntity.of(alice, DAY, 150));
        db.weightDao().insert(WeightEntity.of(bob, DAY, 220));
        GoalEntity goal = new GoalEntity();
        goal.userId = alice;
        goal.goalWeight = 140;
        db.goalDao().insert(goal);
        MeasurementEntity m = new MeasurementEntity();
        m.userId = alice;
        m.measureDate = DAY;
        m.waistInches = 30;
        m.hipInches = 38;
        db.measurementDao().insert(m);
        ProfileEntity p = new ProfileEntity();
        p.userId = alice;
        p.displayName = "Alice";
        db.profileDao().insert(p);

        assertEquals(1, db.userDao().delete(alice));

        assertEquals(0, db.weightDao().forUser(alice).size());
        assertNull(db.goalDao().goalFor(alice));
        assertEquals(0, db.measurementDao().forUserNewestFirst(alice).size());
        assertNull(db.profileDao().forUser(alice));
        assertEquals("Other users are untouched", 1, db.weightDao().forUser(bob).size());
    }

    @Test
    public void writesAreScopedToTheSignedInUser() {
        AppDatabase db = freshInstall();
        long alice = addUser(db, "alice");
        long bob = addUser(db, "bob");
        long aliceEntry = db.weightDao().insert(WeightEntity.of(alice, DAY, 150));

        assertEquals("Bob cannot edit Alice's row", 0,
                db.weightDao().update(bob, aliceEntry, DAY, 999));
        assertEquals("Bob cannot delete Alice's row", 0, db.weightDao().delete(bob, aliceEntry));
        assertEquals(150.0, db.weightDao().forUser(alice).get(0).weightValue, 1e-9);
    }

    @Test
    public void duplicateUsernameReturnsMinusOne() {
        AppDatabase db = freshInstall();
        RoomUserStore store = new RoomUserStore(() -> db);
        assertEquals(true, store.insertUser("alice", "h", "s", 2) > 0);
        assertEquals(-1, store.insertUser("alice", "h", "s", 2));
    }
}
