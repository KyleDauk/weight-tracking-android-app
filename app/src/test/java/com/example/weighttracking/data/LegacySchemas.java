/*
 * File:     LegacySchemas.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases)
 * Purpose:  Test fixture that recreates the database files left by earlier
 *           releases, so the Room migrations can be tested against them.
 */
package com.example.weighttracking.data;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;

import java.io.File;

/**
 * Builds databases exactly as earlier versions created them:
 *   version 1: the CS 360 release (DatabaseHelper.onCreate, August 2026)
 *   version 2: a fresh install of Enhancement One or Two (DatabaseHelper,
 *              schema version 2, November 2026)
 * The SQL is copied from those releases and must never be "fixed": the
 * point is to test against what is really on users' phones.
 */
public final class LegacySchemas {

    /** SHA-256 of "Password1", as version 1.0 stored it (no salt). */
    public static final String LEGACY_HASH =
            "19513fdc9da4fb72a4a05eb66917548d3c90ff94d5419e1f2363eea89dfee1dd";

    private LegacySchemas() {
    }

    public static SQLiteDatabase createFile(Context context, String name) {
        File file = context.getDatabasePath(name);
        file.getParentFile().mkdirs();
        return SQLiteDatabase.openOrCreateDatabase(file, null);
    }

    /** Schema version 1 with no rows. Caller adds rows and closes. */
    public static SQLiteDatabase versionOne(Context context, String name) {
        SQLiteDatabase db = createFile(context, name);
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
        db.setVersion(1);
        return db;
    }

    /** Schema version 2 as a fresh Enhancement One install created it. */
    public static SQLiteDatabase versionTwo(Context context, String name) {
        SQLiteDatabase db = createFile(context, name);
        db.execSQL("CREATE TABLE users (_id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "username TEXT UNIQUE NOT NULL, password_hash TEXT NOT NULL, salt TEXT, "
                + "hash_version INTEGER NOT NULL DEFAULT 2, "
                + "failed_attempts INTEGER NOT NULL DEFAULT 0, "
                + "locked_until INTEGER NOT NULL DEFAULT 0)");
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
                + "FOREIGN KEY(user_id) REFERENCES users(_id))");
        db.setVersion(2);
        return db;
    }
}
