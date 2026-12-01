/*
 * File:     EncryptedDatabaseTest.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases)
 * Purpose:  Instrumented tests for encryption at rest. They need SQLCipher's
 *           native library and the Android Keystore, so they run on an
 *           emulator or device (./gradlew connectedDebugAndroidTest), not on
 *           the JVM with the other tests.
 */
package com.example.weighttracking.data.db;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteException;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import net.zetetic.database.sqlcipher.SupportOpenHelperFactory;

import org.junit.After;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Arrays;

@RunWith(AndroidJUnit4.class)
public class EncryptedDatabaseTest {

    /** Test-only file names, so the app's own database is never touched. */
    private static final String PLAIN = "encryption_test_plain.db";
    private static final String ENCRYPTED = "encryption_test_secure.db";
    private static final byte[] SQLITE_HEADER =
            "SQLite format 3\0".getBytes(StandardCharsets.US_ASCII);

    private Context context;
    private AppDatabase db;

    @BeforeClass
    public static void loadSqlCipher() {
        System.loadLibrary("sqlcipher");
    }

    @Before
    public void setUp() {
        context = ApplicationProvider.getApplicationContext();
        context.deleteDatabase(PLAIN);
        context.deleteDatabase(ENCRYPTED);
    }

    @After
    public void tearDown() {
        if (db != null) {
            db.close();
        }
        context.deleteDatabase(PLAIN);
        context.deleteDatabase(ENCRYPTED);
    }

    private static byte[] firstBytes(File file) throws IOException {
        byte[] header = new byte[16];
        try (FileInputStream in = new FileInputStream(file)) {
            assertEquals(16, in.read(header));
        }
        return header;
    }

    @Test
    public void passphraseIsRandomHexAndStable() throws Exception {
        byte[] first = KeystorePassphrase.getOrCreate(context);
        byte[] second = KeystorePassphrase.getOrCreate(context);
        assertEquals(64, first.length);
        assertArrayEquals("Unwrapped from the Keystore the same way every launch", first, second);
    }

    @Test
    public void encryptedFileCannotBeReadWithoutTheKey() throws Exception {
        byte[] key = KeystorePassphrase.getOrCreate(context);
        db = AppDatabase.build(context, ENCRYPTED, new SupportOpenHelperFactory(key), true);
        UserEntity u = new UserEntity();
        u.username = "alice";
        u.passwordHash = "h";
        long id = db.userDao().insert(u);
        db.weightDao().insert(WeightEntity.of(id, LocalDate.of(2026, 11, 5), 150));
        db.close();
        db = null;

        File file = context.getDatabasePath(ENCRYPTED);
        assertFalse("No plain SQLite header on disk",
                Arrays.equals(SQLITE_HEADER, firstBytes(file)));
        try {
            SQLiteDatabase plain = SQLiteDatabase.openDatabase(file.getPath(), null,
                    SQLiteDatabase.OPEN_READONLY);
            plain.rawQuery("SELECT COUNT(*) FROM weights", null).close();
            plain.close();
            fail("The platform SQLite read an encrypted database");
        } catch (SQLiteException expected) {
            // "file is not a database"
        }

        byte[] wrong = "0000000000000000000000000000000000000000000000000000000000000000"
                .getBytes(StandardCharsets.US_ASCII);
        AppDatabase wrongKey = AppDatabase.build(context, ENCRYPTED,
                new SupportOpenHelperFactory(wrong), true);
        try {
            wrongKey.weightDao().forUser(id);
            fail("A wrong passphrase opened the database");
        } catch (RuntimeException expected) {
            // SQLCipher refuses the key.
        } finally {
            wrongKey.close();
        }

        db = AppDatabase.build(context, ENCRYPTED, new SupportOpenHelperFactory(key), true);
        assertEquals(1, db.weightDao().forUser(id).size());
    }

    @Test
    public void versionTwoPlainDatabaseIsEncryptedThenMigrated() throws Exception {
        File plainFile = context.getDatabasePath(PLAIN);
        plainFile.getParentFile().mkdirs();
        SQLiteDatabase v2 = SQLiteDatabase.openOrCreateDatabase(plainFile, null);
        v2.execSQL("CREATE TABLE users (_id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "username TEXT UNIQUE NOT NULL, password_hash TEXT NOT NULL, salt TEXT, "
                + "hash_version INTEGER NOT NULL DEFAULT 2, "
                + "failed_attempts INTEGER NOT NULL DEFAULT 0, "
                + "locked_until INTEGER NOT NULL DEFAULT 0)");
        v2.execSQL("CREATE TABLE weights (_id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "user_id INTEGER NOT NULL, weight_value REAL NOT NULL, entry_date TEXT NOT NULL, "
                + "FOREIGN KEY(user_id) REFERENCES users(_id))");
        v2.execSQL("CREATE TABLE goals (_id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "user_id INTEGER UNIQUE NOT NULL, goal_weight REAL NOT NULL, "
                + "FOREIGN KEY(user_id) REFERENCES users(_id))");
        v2.execSQL("CREATE TABLE measurements (_id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "user_id INTEGER NOT NULL, waist_inches REAL NOT NULL, hip_inches REAL NOT NULL, "
                + "measure_date TEXT NOT NULL, FOREIGN KEY(user_id) REFERENCES users(_id))");
        v2.execSQL("CREATE TABLE profile (_id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "user_id INTEGER UNIQUE NOT NULL, display_name TEXT, sex TEXT, birth_year INTEGER, "
                + "birth_month INTEGER, birth_day INTEGER, training_goal TEXT, height_inches REAL, "
                + "FOREIGN KEY(user_id) REFERENCES users(_id))");
        v2.execSQL("INSERT INTO users (username, password_hash, salt) VALUES ('alice', 'h', 's')");
        v2.execSQL("INSERT INTO weights (user_id, weight_value, entry_date) "
                + "VALUES (1, 150.0, 'Nov 3, 2026'), (1, 149.0, 'Nov 4, 2026')");
        v2.setVersion(2);
        v2.close();

        byte[] key = KeystorePassphrase.getOrCreate(context);
        LegacyDatabaseEncryptor.encryptIfNeeded(context, PLAIN, ENCRYPTED, key);

        File encryptedFile = context.getDatabasePath(ENCRYPTED);
        assertFalse("The plain file is deleted", plainFile.exists());
        assertTrue(encryptedFile.exists());
        assertFalse(Arrays.equals(SQLITE_HEADER, firstBytes(encryptedFile)));

        db = AppDatabase.build(context, ENCRYPTED, new SupportOpenHelperFactory(key), true);
        assertEquals(2, db.weightDao().forUser(1).size());
        assertEquals(LocalDate.of(2026, 11, 3), db.weightDao().forUser(1).get(0).entryDate);
        assertEquals(3, db.getOpenHelper().getReadableDatabase().getVersion());

        // Running the conversion again is a no-op once the encrypted file exists.
        LegacyDatabaseEncryptor.encryptIfNeeded(context, PLAIN, ENCRYPTED, key);
        assertEquals(2, db.weightDao().forUser(1).size());
    }
}
