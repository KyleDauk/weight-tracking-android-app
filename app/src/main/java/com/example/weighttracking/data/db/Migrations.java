/*
 * File:     Migrations.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases)
 * Purpose:  Non-destructive Room migrations from schema version 1 (CS 360)
 *           and version 2 (Enhancement One) to version 3.
 */
package com.example.weighttracking.data.db;

import android.database.Cursor;

import androidx.annotation.NonNull;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

import com.example.weighttracking.domain.DateFormats;
import com.example.weighttracking.domain.InputValidator;
import com.example.weighttracking.security.PasswordHasher;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Schema history:
 *   1  CS 360 release. Dates stored as display text ("Nov 5, 2026").
 *   2  Enhancement One: authentication columns added with ALTER TABLE.
 *   3  Enhancement Three: Room. ISO-8601 dates, enforced foreign keys with
 *      ON DELETE CASCADE, one weight per user per day, indexes, validation
 *      triggers, and no phone_number column.
 *
 * Room runs each migration inside one transaction. If any statement fails,
 * or the final foreign key check finds a problem, the transaction rolls
 * back and the old database is left exactly as it was. Version 1.0 instead
 * dropped every table on upgrade.
 *
 * There is deliberately no fallbackToDestructiveMigration() anywhere: a
 * missing migration must stop the app with an error, never wipe data.
 */
public final class Migrations {

    private Migrations() {
    }

    /**
     * Version 1 to 2: the same in-place change Enhancement One made through
     * SQLiteOpenHelper, now expressed as a Room migration so a phone still
     * on the CS 360 release can upgrade straight to version 4.0.
     */
    public static final Migration MIGRATION_1_2 = new Migration(1, 2) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE users ADD COLUMN salt TEXT");
            db.execSQL("ALTER TABLE users ADD COLUMN hash_version INTEGER NOT NULL DEFAULT "
                    + PasswordHasher.VERSION_LEGACY_SHA256);
            db.execSQL("ALTER TABLE users ADD COLUMN failed_attempts INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE users ADD COLUMN locked_until INTEGER NOT NULL DEFAULT 0");
            db.execSQL("UPDATE profile SET phone_number = NULL");
        }
    };

    /**
     * Version 2 to 3. SQLite cannot add a foreign key, an index-backed
     * uniqueness rule, or NOT NULL to an existing column, and API 26 cannot
     * drop a column, so every table is rebuilt: create the new table, copy
     * and convert the rows, drop the old table, rename the new one.
     */
    public static final Migration MIGRATION_2_3 = new Migration(2, 3) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL(Schema.CREATE_QUARANTINE);

            db.execSQL(Schema.CREATE_USERS.replace("`users`", "`users_new`"));
            db.execSQL("INSERT INTO users_new (_id, username, password_hash, salt,"
                    + " hash_version, failed_attempts, locked_until)"
                    + " SELECT _id, username, password_hash, salt, hash_version,"
                    + " failed_attempts, locked_until FROM users");
            Set<Long> users = readIds(db, "SELECT _id FROM users_new");

            db.execSQL(Schema.CREATE_WEIGHTS.replace("`weights` (", "`weights_new` ("));
            copyWeights(db, users);

            db.execSQL(Schema.CREATE_GOALS.replace("`goals` (", "`goals_new` ("));
            copyGoals(db, users);

            db.execSQL(Schema.CREATE_MEASUREMENTS.replace("`measurements` (", "`measurements_new` ("));
            copyMeasurements(db, users);

            db.execSQL(Schema.CREATE_PROFILE.replace("`profile` (", "`profile_new` ("));
            copyProfiles(db, users);

            // Children first, then the parent. Foreign keys are not enforced
            // while a migration runs, so the order is for readability.
            for (String table : new String[]{"profile", "measurements", "goals", "weights", "users"}) {
                db.execSQL("DROP TABLE " + table);
                db.execSQL("ALTER TABLE " + table + "_new RENAME TO " + table);
            }

            for (String sql : Schema.CREATE_INDEXES) {
                db.execSQL(sql);
            }
            Schema.createTriggers(db);
            requireNoForeignKeyViolations(db);
        }
    };

    // ---------- weights ----------

    /**
     * Converts each date to ISO-8601 and enforces the version 3 rules on the
     * way in. Rows are read oldest id first, so when one day has two
     * entries the later one (normally the user's correction) is kept and
     * the earlier one is quarantined.
     */
    private static void copyWeights(SupportSQLiteDatabase db, Set<Long> users) {
        Map<String, KeptRow> keptByUserAndDay = new HashMap<>();
        try (Cursor c = db.query("SELECT _id, user_id, entry_date, weight_value"
                + " FROM weights ORDER BY _id")) {
            while (c.moveToNext()) {
                long id = c.getLong(0);
                long userId = c.getLong(1);
                String rawDate = c.getString(2);
                double value = c.getDouble(3);

                if (!users.contains(userId)) {
                    quarantine(db, "weights", id, userId, rawDate, value, QuarantineEntity.NO_SUCH_USER);
                    continue;
                }
                LocalDate date = DateFormats.parseLocalDate(rawDate);
                if (date == null) {
                    quarantine(db, "weights", id, userId, rawDate, value,
                            QuarantineEntity.UNREADABLE_DATE);
                    continue;
                }
                if (value < InputValidator.MIN_WEIGHT_LB || value > InputValidator.MAX_WEIGHT_LB) {
                    quarantine(db, "weights", id, userId, rawDate, value, QuarantineEntity.OUT_OF_RANGE);
                    continue;
                }

                String key = userId + "|" + date;
                KeptRow earlier = keptByUserAndDay.get(key);
                if (earlier != null) {
                    db.execSQL("DELETE FROM weights_new WHERE _id = ?", new Object[]{earlier.id});
                    quarantine(db, "weights", earlier.id, userId, earlier.rawDate, earlier.value,
                            QuarantineEntity.DUPLICATE_DATE);
                }
                db.execSQL("INSERT INTO weights_new (_id, user_id, entry_date, weight_value)"
                        + " VALUES (?, ?, ?, ?)", new Object[]{id, userId, date.toString(), value});
                keptByUserAndDay.put(key, new KeptRow(id, rawDate, value));
            }
        }
    }

    /** The weight row currently kept for one user and day. */
    private static final class KeptRow {
        final long id;
        final String rawDate;
        final double value;

        KeptRow(long id, String rawDate, double value) {
            this.id = id;
            this.rawDate = rawDate;
            this.value = value;
        }
    }

    // ---------- goals ----------

    private static void copyGoals(SupportSQLiteDatabase db, Set<Long> users) {
        try (Cursor c = db.query("SELECT _id, user_id, goal_weight FROM goals ORDER BY _id")) {
            while (c.moveToNext()) {
                long id = c.getLong(0);
                long userId = c.getLong(1);
                double goal = c.getDouble(2);
                if (!users.contains(userId)) {
                    quarantine(db, "goals", id, userId, null, goal, QuarantineEntity.NO_SUCH_USER);
                } else if (goal < InputValidator.MIN_WEIGHT_LB || goal > InputValidator.MAX_WEIGHT_LB) {
                    quarantine(db, "goals", id, userId, null, goal, QuarantineEntity.OUT_OF_RANGE);
                } else {
                    db.execSQL("INSERT INTO goals_new (_id, user_id, goal_weight) VALUES (?, ?, ?)",
                            new Object[]{id, userId, goal});
                }
            }
        }
    }

    // ---------- measurements ----------

    private static void copyMeasurements(SupportSQLiteDatabase db, Set<Long> users) {
        try (Cursor c = db.query("SELECT _id, user_id, waist_inches, hip_inches, measure_date"
                + " FROM measurements ORDER BY _id")) {
            while (c.moveToNext()) {
                long id = c.getLong(0);
                long userId = c.getLong(1);
                double waist = c.getDouble(2);
                double hip = c.getDouble(3);
                String rawDate = c.getString(4);
                LocalDate date = DateFormats.parseLocalDate(rawDate);
                if (!users.contains(userId)) {
                    quarantine(db, "measurements", id, userId, rawDate, waist,
                            QuarantineEntity.NO_SUCH_USER);
                } else if (date == null) {
                    quarantine(db, "measurements", id, userId, rawDate, waist,
                            QuarantineEntity.UNREADABLE_DATE);
                } else {
                    db.execSQL("INSERT INTO measurements_new (_id, user_id, waist_inches,"
                                    + " hip_inches, measure_date) VALUES (?, ?, ?, ?, ?)",
                            new Object[]{id, userId, waist, hip, date.toString()});
                }
            }
        }
    }

    // ---------- profile ----------

    /** Copies every column except phone_number, which is dropped for good. */
    private static void copyProfiles(SupportSQLiteDatabase db, Set<Long> users) {
        db.execSQL("INSERT INTO profile_new (_id, user_id, display_name, sex, birth_year,"
                + " birth_month, birth_day, training_goal, height_inches)"
                + " SELECT _id, user_id, display_name, sex, birth_year, birth_month,"
                + " birth_day, training_goal, height_inches FROM profile"
                + " WHERE user_id IN (SELECT _id FROM users_new)");
        // An orphaned profile holds personal details for an account that no
        // longer exists, so only its ids are recorded.
        try (Cursor c = db.query("SELECT _id, user_id FROM profile"
                + " WHERE user_id NOT IN (SELECT _id FROM users_new)")) {
            while (c.moveToNext()) {
                quarantine(db, "profile", c.getLong(0), c.getLong(1), null, null,
                        QuarantineEntity.NO_SUCH_USER);
            }
        }
    }

    // ---------- helpers ----------

    private static void quarantine(SupportSQLiteDatabase db, String table, long originalId,
                                   long userId, String rawDate, Double rawValue, String reason) {
        db.execSQL("INSERT INTO migration_quarantine (source_table, original_id, user_id,"
                        + " raw_date, raw_value, reason) VALUES (?, ?, ?, ?, ?, ?)",
                new Object[]{table, originalId, userId, rawDate, rawValue, reason});
    }

    private static Set<Long> readIds(SupportSQLiteDatabase db, String sql) {
        Set<Long> ids = new HashSet<>();
        try (Cursor c = db.query(sql)) {
            while (c.moveToNext()) {
                ids.add(c.getLong(0));
            }
        }
        return ids;
    }

    /**
     * The last step before commit. Any row that still points at a missing
     * user throws, which rolls the whole migration back.
     */
    private static void requireNoForeignKeyViolations(SupportSQLiteDatabase db) {
        try (Cursor c = db.query("PRAGMA foreign_key_check")) {
            if (c.moveToFirst()) {
                throw new IllegalStateException("Migration to version 3 left "
                        + c.getCount() + " foreign key violation(s); rolled back");
            }
        }
    }
}
