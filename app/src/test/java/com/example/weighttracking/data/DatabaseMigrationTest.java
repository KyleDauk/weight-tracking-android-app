/*
 * File:     DatabaseMigrationTest.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  3.0 (Enhancement Two: algorithms and data structures).
 *           Version 2.0 added this test class in Enhancement One.
 * Purpose:  Robolectric tests proving the version 1 to 2 database upgrade
 *           keeps user data, clears phone numbers, and lets legacy accounts
 *           log in and be upgraded; also checks per-user write scoping.
 */
package com.example.weighttracking.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.example.weighttracking.FakeClock;
import com.example.weighttracking.security.AuthService;
import com.example.weighttracking.security.PasswordHasher;
import com.example.weighttracking.security.UserStore;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import java.io.File;
import java.security.SecureRandom;

@RunWith(AndroidJUnit4.class)
@Config(sdk = 34)
public class DatabaseMigrationTest {

    private static final String DB_NAME = "weight_tracking.db";
    private static final String LEGACY_HASH =
            "19513fdc9da4fb72a4a05eb66917548d3c90ff94d5419e1f2363eea89dfee1dd";

    private Context context;

    @Before
    public void setUp() {
        context = ApplicationProvider.getApplicationContext();
        DatabaseHelper.resetInstanceForTesting();
        context.deleteDatabase(DB_NAME);
    }

    @After
    public void tearDown() {
        DatabaseHelper.resetInstanceForTesting();
        context.deleteDatabase(DB_NAME);
    }

    /** Builds a database exactly as the CS 360 release (schema version 1) left it. */
    private void createVersionOneDatabase() {
        File file = context.getDatabasePath(DB_NAME);
        file.getParentFile().mkdirs();
        SQLiteDatabase db = SQLiteDatabase.openOrCreateDatabase(file, null);
        db.execSQL("CREATE TABLE users (_id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "username TEXT UNIQUE NOT NULL, password_hash TEXT NOT NULL)");
        db.execSQL("CREATE TABLE weights (_id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "user_id INTEGER NOT NULL, weight_value REAL NOT NULL, entry_date TEXT NOT NULL, "
                + "FOREIGN KEY(user_id) REFERENCES users(_id))");
        db.execSQL("CREATE TABLE goals (_id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "user_id INTEGER UNIQUE NOT NULL, goal_weight REAL NOT NULL, "
                + "FOREIGN KEY(user_id) REFERENCES users(_id))");
        db.execSQL("CREATE TABLE measurements (_id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "user_id INTEGER NOT NULL, waist_inches REAL NOT NULL, hip_inches REAL NOT NULL, "
                + "measure_date TEXT NOT NULL, FOREIGN KEY(user_id) REFERENCES users(_id))");
        db.execSQL("CREATE TABLE profile (_id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "user_id INTEGER UNIQUE NOT NULL, display_name TEXT, sex TEXT, birth_year INTEGER, "
                + "birth_month INTEGER, birth_day INTEGER, training_goal TEXT, height_inches REAL, "
                + "phone_number TEXT, FOREIGN KEY(user_id) REFERENCES users(_id))");

        db.execSQL("INSERT INTO users (username, password_hash) VALUES ('JohnDoe', '"
                + LEGACY_HASH + "')");
        db.execSQL("INSERT INTO weights (user_id, weight_value, entry_date) "
                + "VALUES (1, 210.0, 'Oct 31, 2026'), (1, 205.6, 'Nov 7, 2026')");
        db.execSQL("INSERT INTO goals (user_id, goal_weight) VALUES (1, 180.0)");
        db.execSQL("INSERT INTO profile (user_id, sex, training_goal, height_inches, phone_number) "
                + "VALUES (1, 'MALE', 'LOSE_WEIGHT', 70, '5551234567')");
        db.setVersion(1);
        db.close();
    }

    @Test
    public void upgradeKeepsDataAndAddsAuthColumns() {
        createVersionOneDatabase();
        DatabaseHelper helper = DatabaseHelper.getInstance(context);

        UserStore.UserRecord user = helper.findByUsername("JohnDoe");
        assertNotNull("Version 1.0 account survives the upgrade", user);
        assertEquals(PasswordHasher.VERSION_LEGACY_SHA256, user.hashVersion);
        assertEquals(LEGACY_HASH, user.passwordHash);
        assertEquals(0, user.failedAttempts);

        assertEquals(2, helper.getWeightRows(user.id).size());
        assertEquals(180.0, helper.getGoal(user.id), 1e-9);
        assertEquals(UserProfile.Sex.MALE, helper.getProfile(user.id).getSex());
        assertEquals(DatabaseHelper.DATABASE_VERSION, helper.getReadableDatabase().getVersion());
    }

    @Test
    public void upgradeErasesStoredPhoneNumbers() {
        createVersionOneDatabase();
        DatabaseHelper helper = DatabaseHelper.getInstance(context);
        try (Cursor c = helper.getReadableDatabase()
                .rawQuery("SELECT COUNT(*) FROM profile WHERE phone_number IS NOT NULL", null)) {
            c.moveToFirst();
            assertEquals(0, c.getInt(0));
        }
    }

    @Test
    public void legacyAccountLogsInAfterUpgradeAndIsRehashed() {
        createVersionOneDatabase();
        DatabaseHelper helper = DatabaseHelper.getInstance(context);
        AuthService auth = new AuthService(helper,
                new PasswordHasher(1_000, new SecureRandom()), new FakeClock());

        assertEquals(AuthService.Status.SUCCESS, auth.logIn("JohnDoe", "Password1").status);
        UserStore.UserRecord upgraded = helper.findByUsername("JohnDoe");
        assertEquals(PasswordHasher.VERSION_PBKDF2, upgraded.hashVersion);
        assertNotNull(upgraded.saltHex);
        assertEquals(AuthService.Status.SUCCESS, auth.logIn("JohnDoe", "Password1").status);
    }

    @Test
    public void freshInstallHasNoPhoneColumn() {
        DatabaseHelper helper = DatabaseHelper.getInstance(context);
        boolean found = false;
        try (Cursor c = helper.getReadableDatabase().rawQuery("PRAGMA table_info(profile)", null)) {
            while (c.moveToNext()) {
                if ("phone_number".equals(c.getString(c.getColumnIndexOrThrow("name")))) {
                    found = true;
                }
            }
        }
        assertFalse(found);
    }

    @Test
    public void writesAreScopedToTheSignedInUser() {
        DatabaseHelper helper = DatabaseHelper.getInstance(context);
        long alice = helper.insertUser("alice", "h", "s", PasswordHasher.VERSION_PBKDF2);
        long bob = helper.insertUser("bob", "h", "s", PasswordHasher.VERSION_PBKDF2);
        long aliceEntry = helper.addWeight(alice, "Nov 1, 2026", 150);

        assertEquals("Bob cannot edit Alice's row", 0,
                helper.updateWeight(bob, aliceEntry, "Nov 1, 2026", 999));
        assertEquals("Bob cannot delete Alice's row", 0, helper.deleteWeight(bob, aliceEntry));
        assertEquals(150.0, helper.getWeightRows(alice).get(0).getWeightValue(), 1e-9);
        assertEquals(1, helper.deleteWeight(alice, aliceEntry));
    }

    @Test
    public void duplicateUsernameReturnsMinusOne() {
        DatabaseHelper helper = DatabaseHelper.getInstance(context);
        assertTrue(helper.insertUser("alice", "h", "s", 2) > 0);
        assertEquals(-1, helper.insertUser("alice", "h", "s", 2));
    }
}
