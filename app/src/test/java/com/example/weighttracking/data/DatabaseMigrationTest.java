/*
 * File:     DatabaseMigrationTest.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases).
 *           Version 2.0 added this test class in Enhancement One.
 * Purpose:  Robolectric tests proving the Room migrations from schema
 *           version 1 (CS 360) and version 2 (Enhancement One) to version 3
 *           keep user data, convert dates, enforce the new rules, set bad
 *           rows aside, and roll back completely on failure.
 */
package com.example.weighttracking.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.example.weighttracking.FakeClock;
import com.example.weighttracking.data.db.AppDatabase;
import com.example.weighttracking.data.db.QuarantineEntity;
import com.example.weighttracking.data.db.WeightEntity;
import com.example.weighttracking.security.AuthService;
import com.example.weighttracking.security.PasswordHasher;
import com.example.weighttracking.security.UserStore;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@RunWith(AndroidJUnit4.class)
@Config(sdk = 34)
public class DatabaseMigrationTest {

    private static final String DB_NAME = "migration_test.db";

    private Context context;
    private AppDatabase room;

    @Before
    public void setUp() {
        context = ApplicationProvider.getApplicationContext();
        context.deleteDatabase(DB_NAME);
    }

    @After
    public void tearDown() {
        if (room != null) {
            room.close();
        }
        context.deleteDatabase(DB_NAME);
    }

    /** Opens the file through Room, which runs any needed migrations. */
    private AppDatabase openWithRoom() {
        room = AppDatabase.build(context, DB_NAME, null, true);
        room.getOpenHelper().getWritableDatabase();
        return room;
    }

    private SupportSQLiteDatabase sql() {
        return room.getOpenHelper().getWritableDatabase();
    }

    private long count(String query) {
        try (Cursor c = sql().query(query)) {
            c.moveToFirst();
            return c.getLong(0);
        }
    }

    private List<String> column(String query) {
        List<String> out = new ArrayList<>();
        try (Cursor c = sql().query(query)) {
            while (c.moveToNext()) {
                out.add(c.getString(0));
            }
        }
        return out;
    }

    /** The CS 360 database from the code review: one user, two weights, a goal, a phone number. */
    private void createVersionOneDatabase() {
        SQLiteDatabase db = LegacySchemas.versionOne(context, DB_NAME);
        db.execSQL("INSERT INTO users (username, password_hash) VALUES ('JohnDoe', '"
                + LegacySchemas.LEGACY_HASH + "')");
        db.execSQL("INSERT INTO weights (user_id, weight_value, entry_date) "
                + "VALUES (1, 210.0, 'Oct 31, 2026'), (1, 205.6, 'Nov 7, 2026')");
        db.execSQL("INSERT INTO goals (user_id, goal_weight) VALUES (1, 180.0)");
        db.execSQL("INSERT INTO measurements (user_id, waist_inches, hip_inches, measure_date) "
                + "VALUES (1, 36.0, 34.0, 'Nov 1, 2026')");
        db.execSQL("INSERT INTO profile (user_id, sex, training_goal, height_inches, phone_number) "
                + "VALUES (1, 'MALE', 'LOSE_WEIGHT', 69, '5551234567')");
        db.close();
    }

    // ---------- version 1 to 3 ----------

    @Test
    public void versionOneUpgradesToThreeAndKeepsEveryRow() {
        createVersionOneDatabase();
        AppDatabase db = openWithRoom();

        assertEquals(3, sql().getVersion());
        UserStore.UserRecord user = new RoomUserStore(() -> db).findByUsername("JohnDoe");
        assertNotNull("Version 1.0 account survives", user);
        assertEquals(PasswordHasher.VERSION_LEGACY_SHA256, user.hashVersion);
        assertEquals(LegacySchemas.LEGACY_HASH, user.passwordHash);

        List<WeightEntity> weights = db.weightDao().forUser(user.id);
        assertEquals(2, weights.size());
        assertEquals(LocalDate.of(2026, 10, 31), weights.get(0).entryDate);
        assertEquals(LocalDate.of(2026, 11, 7), weights.get(1).entryDate);
        assertEquals(180.0, db.goalDao().goalFor(user.id), 1e-9);
        assertEquals(1, db.measurementDao().forUserNewestFirst(user.id).size());
        assertEquals("MALE", db.profileDao().forUser(user.id).sex);
        assertEquals(69.0, db.profileDao().forUser(user.id).heightInches, 1e-9);
        assertEquals(0, db.quarantineDao().count());
    }

    @Test
    public void datesAreStoredAsIsoText() {
        createVersionOneDatabase();
        openWithRoom();
        assertEquals(List.of("2026-10-31", "2026-11-07"),
                column("SELECT entry_date FROM weights ORDER BY entry_date"));
        assertEquals(List.of("2026-11-01"), column("SELECT measure_date FROM measurements"));
    }

    @Test
    public void phoneNumberColumnIsGone() {
        createVersionOneDatabase();
        openWithRoom();
        assertFalse(column("SELECT name FROM pragma_table_info('profile')").contains("phone_number"));
    }

    @Test
    public void legacyAccountLogsInAfterUpgradeAndIsRehashed() {
        createVersionOneDatabase();
        AppDatabase db = openWithRoom();
        RoomUserStore store = new RoomUserStore(() -> db);
        AuthService auth = new AuthService(store,
                new PasswordHasher(1_000, new SecureRandom()), new FakeClock());

        assertEquals(AuthService.Status.SUCCESS, auth.logIn("JohnDoe", "Password1").status);
        UserStore.UserRecord upgraded = store.findByUsername("JohnDoe");
        assertEquals(PasswordHasher.VERSION_PBKDF2, upgraded.hashVersion);
        assertNotNull(upgraded.saltHex);
        assertEquals(AuthService.Status.SUCCESS, auth.logIn("JohnDoe", "Password1").status);
    }

    // ---------- version 2 to 3 ----------

    @Test
    public void versionTwoUpgradesToThreeAndKeepsEveryRow() {
        SQLiteDatabase v2 = LegacySchemas.versionTwo(context, DB_NAME);
        v2.execSQL("INSERT INTO users (username, password_hash, salt, hash_version) "
                + "VALUES ('alice', 'hash', 'salt', 2), ('bob', 'hash2', 'salt2', 2)");
        v2.execSQL("INSERT INTO weights (user_id, weight_value, entry_date) VALUES "
                + "(1, 150.0, 'Nov 3, 2026'), (1, 149.5, 'Nov 10, 2026'), (2, 220.0, 'Nov 3, 2026')");
        v2.execSQL("INSERT INTO goals (user_id, goal_weight) VALUES (1, 140.0)");
        v2.execSQL("INSERT INTO profile (user_id, display_name, sex, training_goal, height_inches) "
                + "VALUES (2, 'Bob', 'MALE', 'BUILD_MUSCLE', 72)");
        v2.close();

        AppDatabase db = openWithRoom();
        assertEquals(3, sql().getVersion());
        assertEquals(2, db.weightDao().forUser(1).size());
        assertEquals(1, db.weightDao().forUser(2).size());
        assertEquals(140.0, db.goalDao().goalFor(1), 1e-9);
        assertEquals("Bob", db.profileDao().forUser(2).displayName);
        assertEquals("salt", db.userDao().findById(1).salt);
        assertEquals(0, db.quarantineDao().count());
    }

    // ---------- rows that break the new rules ----------

    @Test
    public void rowsThatBreakVersionThreeRulesAreQuarantinedNotLost() {
        SQLiteDatabase v1 = LegacySchemas.versionOne(context, DB_NAME);
        v1.execSQL("INSERT INTO users (username, password_hash) VALUES ('JohnDoe', 'h')");
        v1.execSQL("INSERT INTO weights (user_id, weight_value, entry_date) VALUES "
                + "(1, 200.0, 'Nov 1, 2026'), "   // 1: kept
                + "(1, 201.0, 'Nov 2, 2026'), "   // 2: replaced by row 3 (same day)
                + "(1, 199.0, 'Nov 2, 2026'), "   // 3: kept, the later entry for Nov 2
                + "(1, 0.1, 'Nov 3, 2026'), "     // 4: out of range (version 1.0 allowed it)
                + "(1, 99999, 'Nov 4, 2026'), "   // 5: out of range
                + "(1, 198.0, '11/05/2026'), "    // 6: unreadable date
                + "(99, 180.0, 'Nov 6, 2026')");  // 7: no such user
        v1.execSQL("INSERT INTO goals (user_id, goal_weight) VALUES (1, 5000)");
        v1.close();

        AppDatabase db = openWithRoom();
        List<WeightEntity> kept = db.weightDao().forUser(1);
        assertEquals(2, kept.size());
        assertEquals(1, kept.get(0).id);
        assertEquals("The later entry for the day wins", 3, kept.get(1).id);
        assertEquals(199.0, kept.get(1).weightValue, 1e-9);

        assertEquals(1, db.quarantineDao().countWithReason(QuarantineEntity.DUPLICATE_DATE));
        assertEquals(3, db.quarantineDao().countWithReason(QuarantineEntity.OUT_OF_RANGE));
        assertEquals(1, db.quarantineDao().countWithReason(QuarantineEntity.UNREADABLE_DATE));
        assertEquals(1, db.quarantineDao().countWithReason(QuarantineEntity.NO_SUCH_USER));
        assertEquals("Every original weight and goal row is accounted for",
                8, kept.size() + db.quarantineDao().count() + (db.goalDao().goalFor(1) == null ? 0 : 1));
        assertNull("An out-of-range goal is not carried forward", db.goalDao().goalFor(1));
        assertEquals("11/05/2026",
                column("SELECT raw_date FROM migration_quarantine WHERE reason = 'UNREADABLE_DATE'").get(0));
    }

    // ---------- rollback ----------

    @Test
    public void aFailedMigrationRollsBackAndLeavesVersionTwoUntouched() {
        SQLiteDatabase v2 = LegacySchemas.versionTwo(context, DB_NAME);
        v2.execSQL("INSERT INTO users (username, password_hash, salt, hash_version) "
                + "VALUES ('alice', 'hash', 'salt', 2)");
        v2.execSQL("INSERT INTO weights (user_id, weight_value, entry_date) "
                + "VALUES (1, 150.0, 'Nov 3, 2026')");
        // Damage the file so the migration fails part way, after it has
        // already rebuilt users and weights.
        v2.execSQL("DROP TABLE measurements");
        v2.close();

        try {
            openWithRoom();
            fail("Migration should have failed");
        } catch (RuntimeException expected) {
            // Room reports the failed migration.
        }
        room.close();
        room = null;

        SQLiteDatabase after = SQLiteDatabase.openDatabase(
                context.getDatabasePath(DB_NAME).getPath(), null, SQLiteDatabase.OPEN_READWRITE);
        try {
            assertEquals("Still version 2", 2, after.getVersion());
            try (Cursor c = after.rawQuery("SELECT entry_date FROM weights", null)) {
                assertTrue(c.moveToFirst());
                assertEquals("Original row and date format intact", "Nov 3, 2026", c.getString(0));
            }
            try (Cursor c = after.rawQuery("SELECT COUNT(*) FROM sqlite_master WHERE name IN "
                    + "('users_new', 'weights_new', 'migration_quarantine')", null)) {
                c.moveToFirst();
                assertEquals("No half-built tables left behind", 0, c.getInt(0));
            }
        } finally {
            after.close();
        }
    }
}
