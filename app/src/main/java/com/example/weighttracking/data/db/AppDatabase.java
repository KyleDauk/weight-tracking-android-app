/*
 * File:     AppDatabase.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases)
 * Purpose:  The Room database: entities, schema version, and DAOs.
 */
package com.example.weighttracking.data.db;

import android.content.Context;

import androidx.annotation.Nullable;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.TypeConverters;
import androidx.sqlite.db.SupportSQLiteOpenHelper;

/**
 * Schema version 3. Room generates the implementation of this class and of
 * every DAO at compile time, and checks each @Query against these entities
 * while it does, so a misspelled table or column fails the build.
 */
@Database(entities = {UserEntity.class, WeightEntity.class, GoalEntity.class,
        MeasurementEntity.class, ProfileEntity.class, QuarantineEntity.class},
        version = 3, exportSchema = true)
@TypeConverters(Converters.class)
public abstract class AppDatabase extends RoomDatabase {

    public abstract UserDao userDao();

    public abstract WeightDao weightDao();

    public abstract GoalDao goalDao();

    public abstract MeasurementDao measurementDao();

    public abstract ProfileDao profileDao();

    public abstract ReportDao reportDao();

    public abstract QuarantineDao quarantineDao();

    /**
     * Builds the database with every migration and the trigger callback.
     *
     * @param factory          SQLCipher's factory for the encrypted app
     *                         database, or null for the platform SQLite
     *                         (JVM tests, where SQLCipher's native library
     *                         cannot load)
     * @param allowMainThread  true only in tests; the app does all database
     *                         work on its background executor
     */
    public static AppDatabase build(Context context, String name,
                                    @Nullable SupportSQLiteOpenHelper.Factory factory,
                                    boolean allowMainThread) {
        RoomDatabase.Builder<AppDatabase> builder = Room
                .databaseBuilder(context.getApplicationContext(), AppDatabase.class, name)
                .addMigrations(Migrations.MIGRATION_1_2, Migrations.MIGRATION_2_3)
                .addCallback(Schema.CREATE_TRIGGERS_ON_CREATE);
        if (factory != null) {
            builder.openHelperFactory(factory);
        }
        if (allowMainThread) {
            builder.allowMainThreadQueries();
        }
        return builder.build();
    }
}
