/*
 * File:     LegacyDatabaseEncryptor.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases)
 * Purpose:  One-time conversion of an existing unencrypted database into an encrypted SQLCipher file.
 */
package com.example.weighttracking.data.db;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import androidx.annotation.NonNull;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.sqlite.db.SupportSQLiteOpenHelper;

import net.zetetic.database.sqlcipher.SupportOpenHelperFactory;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Encrypts the database that versions 1.0 to 3.0 left on the phone.
 *
 * Steps, each safe to interrupt:
 *   1. If the encrypted file already exists, the conversion finished
 *      earlier; delete any leftover plain file and stop.
 *   2. Checkpoint the plain database so every committed change is in the
 *      main file, and read its schema version.
 *   3. Open it with SQLCipher and no key (plain mode), ATTACH a new
 *      temporary file with the key, and copy everything with
 *      sqlcipher_export(), including the schema version.
 *   4. Rename the temporary file into place. A rename on the same
 *      file system is atomic, so the encrypted file is either complete or
 *      absent, never half written.
 *   5. Delete the plain file and its journal files.
 * Room then opens the encrypted file and migrates it from version 1 or 2 to
 * version 3 as usual. If the app stops before step 4, the next launch
 * starts again from the untouched plain file.
 */
final class LegacyDatabaseEncryptor {

    private LegacyDatabaseEncryptor() {
    }

    static void encryptIfNeeded(Context context, String plainName, String encryptedName,
                                byte[] passphrase) throws IOException {
        File plain = context.getDatabasePath(plainName);
        File encrypted = context.getDatabasePath(encryptedName);
        if (encrypted.exists()) {
            if (plain.exists()) {
                context.deleteDatabase(plainName);
            }
            return;
        }
        if (!plain.exists()) {
            return;
        }

        int version = checkpointAndReadVersion(plain);
        String tempName = encryptedName + ".tmp";
        File temp = context.getDatabasePath(tempName);
        context.deleteDatabase(tempName);

        SupportSQLiteOpenHelper helper = new SupportOpenHelperFactory(new byte[0]).create(
                SupportSQLiteOpenHelper.Configuration.builder(context)
                        .name(plainName)
                        .callback(new UnchangedVersion(version))
                        .build());
        try {
            SupportSQLiteDatabase db = helper.getWritableDatabase();
            db.execSQL("ATTACH DATABASE ? AS encrypted KEY ?", new Object[]{
                    temp.getAbsolutePath(), new String(passphrase, StandardCharsets.US_ASCII)});
            try (Cursor c = db.query("SELECT sqlcipher_export('encrypted')")) {
                c.moveToFirst();
            }
            db.execSQL("PRAGMA encrypted.user_version = " + version);
            db.execSQL("DETACH DATABASE encrypted");
        } finally {
            helper.close();
        }

        if (!temp.renameTo(encrypted)) {
            context.deleteDatabase(tempName);
            throw new IOException("Could not move the encrypted database into place");
        }
        context.deleteDatabase(tempName);
        context.deleteDatabase(plainName);
    }

    /** Writes any WAL content into the main file and returns user_version. */
    private static int checkpointAndReadVersion(File plain) {
        try (SQLiteDatabase db = SQLiteDatabase.openDatabase(plain.getPath(), null,
                SQLiteDatabase.OPEN_READWRITE)) {
            try (Cursor c = db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null)) {
                c.moveToFirst();
            }
            return db.getVersion();
        }
    }

    /** Opens the plain file at its own version, so nothing is upgraded here. */
    private static final class UnchangedVersion extends SupportSQLiteOpenHelper.Callback {
        UnchangedVersion(int version) {
            super(version);
        }

        @Override
        public void onCreate(@NonNull SupportSQLiteDatabase db) {
            // The file already exists; never called.
        }

        @Override
        public void onUpgrade(@NonNull SupportSQLiteDatabase db, int oldVersion, int newVersion) {
            // Same version on both sides; never called.
        }
    }
}
