/*
 * File:     DatabaseProvider.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases)
 * Purpose:  Opens the one app-wide database: encrypted in the app, plain in JVM tests.
 */
package com.example.weighttracking.data.db;

import android.content.Context;

import androidx.annotation.VisibleForTesting;

import net.zetetic.database.sqlcipher.SupportOpenHelperFactory;

/**
 * The single place that decides how the database is opened.
 *
 * In the app: load SQLCipher, get the passphrase from the Keystore, encrypt
 * any database left by version 3.0 or earlier, then open the encrypted file
 * through Room. All of this runs on the first database call, which is
 * always on the background executor, so app start-up never waits for it.
 *
 * In Robolectric tests: SQLCipher's native library and the Android Keystore
 * do not exist on the JVM, so tests switch to the platform SQLite with
 * {@link #useUnencryptedForTesting()}. Everything above the open helper
 * (entities, DAOs, migrations, triggers, foreign keys, indexes) is the same
 * code in both cases. The encryption itself is covered by the instrumented
 * EncryptedDatabaseTest, which runs on an emulator or device.
 */
public final class DatabaseProvider {

    /** The unencrypted file used by versions 1.0 to 3.0. */
    public static final String PLAIN_NAME = "weight_tracking.db";
    /** The encrypted file used from version 4.0. */
    public static final String NAME = "weight_tracking_secure.db";

    private static AppDatabase instance;
    private static boolean unencryptedForTesting;

    private DatabaseProvider() {
    }

    /** Opens the database on first use. Call from a background thread. */
    public static synchronized AppDatabase get(Context context) {
        if (instance == null) {
            instance = open(context.getApplicationContext());
        }
        return instance;
    }

    private static AppDatabase open(Context app) {
        if (unencryptedForTesting) {
            return AppDatabase.build(app, NAME, null, true);
        }
        try {
            System.loadLibrary("sqlcipher");
            byte[] passphrase = KeystorePassphrase.getOrCreate(app);
            LegacyDatabaseEncryptor.encryptIfNeeded(app, PLAIN_NAME, NAME, passphrase);
            return AppDatabase.build(app, NAME, new SupportOpenHelperFactory(passphrase), false);
        } catch (Exception e) {
            // Fail closed: without its key the app must not fall back to an
            // unencrypted database. The repository reports this as an error.
            throw new IllegalStateException("Could not open the encrypted database", e);
        }
    }

    /** JVM tests: platform SQLite, main-thread queries allowed, fresh instance. */
    @VisibleForTesting
    public static synchronized void useUnencryptedForTesting() {
        closeForTesting();
        unencryptedForTesting = true;
    }

    @VisibleForTesting
    public static synchronized void closeForTesting() {
        if (instance != null) {
            instance.close();
            instance = null;
        }
    }
}
