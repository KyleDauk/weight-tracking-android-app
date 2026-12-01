/*
 * File:     Schema.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases)
 * Purpose:  The SQL for schema version 3 that Room cannot generate: the table definitions used by the migration, and the validation triggers.
 */
package com.example.weighttracking.data.db;

import androidx.annotation.NonNull;
import androidx.room.RoomDatabase;
import androidx.sqlite.db.SupportSQLiteDatabase;

import com.example.weighttracking.domain.InputValidator;

/**
 * Schema version 3 as SQL.
 *
 * The CREATE TABLE statements match what Room generates from the entity
 * classes, column for column. Room compares the migrated tables with the
 * entities every time it opens an upgraded database and refuses to open it
 * if they differ, so a mismatch here fails the migration tests instead of
 * reaching a user. The exported schema in app/schemas/.../3.json is the
 * reference these statements were checked against.
 *
 * Triggers: Room has no way to declare a CHECK constraint, so the range and
 * date-format rules are triggers. They are created by the migration for
 * upgraded databases and by {@link #CREATE_TRIGGERS_ON_CREATE} for new
 * installs, from the same SQL, so both paths end with the same rules.
 */
public final class Schema {

    private Schema() {
    }

    static final String CREATE_USERS = "CREATE TABLE IF NOT EXISTS `users` ("
            + "`_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
            + "`username` TEXT NOT NULL, "
            + "`password_hash` TEXT NOT NULL, "
            + "`salt` TEXT, "
            + "`hash_version` INTEGER NOT NULL, "
            + "`failed_attempts` INTEGER NOT NULL, "
            + "`locked_until` INTEGER NOT NULL)";

    static final String CREATE_WEIGHTS = "CREATE TABLE IF NOT EXISTS `weights` ("
            + "`_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
            + "`user_id` INTEGER NOT NULL, "
            + "`entry_date` TEXT NOT NULL, "
            + "`weight_value` REAL NOT NULL, "
            + "FOREIGN KEY(`user_id`) REFERENCES `users`(`_id`)"
            + " ON UPDATE NO ACTION ON DELETE CASCADE )";

    static final String CREATE_GOALS = "CREATE TABLE IF NOT EXISTS `goals` ("
            + "`_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
            + "`user_id` INTEGER NOT NULL, "
            + "`goal_weight` REAL NOT NULL, "
            + "FOREIGN KEY(`user_id`) REFERENCES `users`(`_id`)"
            + " ON UPDATE NO ACTION ON DELETE CASCADE )";

    static final String CREATE_MEASUREMENTS = "CREATE TABLE IF NOT EXISTS `measurements` ("
            + "`_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
            + "`user_id` INTEGER NOT NULL, "
            + "`waist_inches` REAL NOT NULL, "
            + "`hip_inches` REAL NOT NULL, "
            + "`measure_date` TEXT NOT NULL, "
            + "FOREIGN KEY(`user_id`) REFERENCES `users`(`_id`)"
            + " ON UPDATE NO ACTION ON DELETE CASCADE )";

    static final String CREATE_PROFILE = "CREATE TABLE IF NOT EXISTS `profile` ("
            + "`_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
            + "`user_id` INTEGER NOT NULL, "
            + "`display_name` TEXT, "
            + "`sex` TEXT, "
            + "`birth_year` INTEGER, "
            + "`birth_month` INTEGER, "
            + "`birth_day` INTEGER, "
            + "`training_goal` TEXT, "
            + "`height_inches` REAL, "
            + "FOREIGN KEY(`user_id`) REFERENCES `users`(`_id`)"
            + " ON UPDATE NO ACTION ON DELETE CASCADE )";

    static final String CREATE_QUARANTINE = "CREATE TABLE IF NOT EXISTS `migration_quarantine` ("
            + "`_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
            + "`source_table` TEXT NOT NULL, "
            + "`original_id` INTEGER, "
            + "`user_id` INTEGER, "
            + "`raw_date` TEXT, "
            + "`raw_value` REAL, "
            + "`reason` TEXT NOT NULL)";

    /** Indexes, created after the rebuilt tables are renamed into place. */
    static final String[] CREATE_INDEXES = {
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_users_username` ON `users` (`username`)",
            "CREATE UNIQUE INDEX IF NOT EXISTS `idx_weights_user_date`"
                    + " ON `weights` (`user_id`, `entry_date`)",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_goals_user_id` ON `goals` (`user_id`)",
            "CREATE INDEX IF NOT EXISTS `idx_measurements_user_date`"
                    + " ON `measurements` (`user_id`, `measure_date`)",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_profile_user_id` ON `profile` (`user_id`)",
            "CREATE INDEX IF NOT EXISTS `index_migration_quarantine_user_id`"
                    + " ON `migration_quarantine` (`user_id`)"
    };

    /** A date stored as yyyy-MM-dd. Anything else is rejected. */
    private static final String ISO_DATE_GLOB = "'[0-9][0-9][0-9][0-9]-[0-1][0-9]-[0-3][0-9]'";

    private static final String WEIGHT_RULE = "NEW.weight_value < " + InputValidator.MIN_WEIGHT_LB
            + " OR NEW.weight_value > " + InputValidator.MAX_WEIGHT_LB
            + " OR NEW.entry_date NOT GLOB " + ISO_DATE_GLOB;

    private static final String GOAL_RULE = "NEW.goal_weight < " + InputValidator.MIN_WEIGHT_LB
            + " OR NEW.goal_weight > " + InputValidator.MAX_WEIGHT_LB;

    private static final String MEASUREMENT_RULE = "NEW.measure_date NOT GLOB " + ISO_DATE_GLOB;

    /**
     * Database-level validation. The app validates input first and shows a
     * friendly message; these triggers are the last line of defense, so no
     * code path (an import, a future feature, a bug) can store a value the
     * app would never accept. RAISE(ABORT) rolls back the statement and
     * surfaces as a constraint exception.
     */
    static final String[] CREATE_TRIGGERS = {
            trigger("trg_weights_validate_insert", "INSERT", "weights", WEIGHT_RULE),
            trigger("trg_weights_validate_update", "UPDATE", "weights", WEIGHT_RULE),
            trigger("trg_goals_validate_insert", "INSERT", "goals", GOAL_RULE),
            trigger("trg_goals_validate_update", "UPDATE", "goals", GOAL_RULE),
            trigger("trg_measurements_validate_insert", "INSERT", "measurements",
                    MEASUREMENT_RULE),
            trigger("trg_measurements_validate_update", "UPDATE", "measurements",
                    MEASUREMENT_RULE)
    };

    private static String trigger(String name, String event, String table, String rule) {
        return "CREATE TRIGGER IF NOT EXISTS " + name + " BEFORE " + event + " ON " + table
                + " WHEN " + rule
                + " BEGIN SELECT RAISE(ABORT, '" + table + ": value rejected by schema rule'); END";
    }

    static void createTriggers(SupportSQLiteDatabase db) {
        for (String sql : CREATE_TRIGGERS) {
            db.execSQL(sql);
        }
    }

    /** Adds the triggers to a database Room has just created (a new install). */
    public static final RoomDatabase.Callback CREATE_TRIGGERS_ON_CREATE =
            new RoomDatabase.Callback() {
                @Override
                public void onCreate(@NonNull SupportSQLiteDatabase db) {
                    createTriggers(db);
                }
            };
}
