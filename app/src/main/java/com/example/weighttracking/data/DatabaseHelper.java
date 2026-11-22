/*
 * File:     DatabaseHelper.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  2.0 (Enhancement One: software design and engineering).
 *           Version 1.0 written for CS 360, Mobile Architecture and
 *           Programming (August 2026).
 * Purpose:  SQLite schema, versioned upgrade, and the low-level reads and
 *           writes behind the Repository and AuthService.
 */
package com.example.weighttracking.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import androidx.annotation.VisibleForTesting;

import com.example.weighttracking.security.PasswordHasher;
import com.example.weighttracking.security.UserStore;

import java.util.ArrayList;
import java.util.List;

/**
 * Owns the database file and every SQL statement in the app.
 *
 * Changes in version 2.0:
 *   - Activities no longer call this class. ViewModels go through
 *     TrackerRepository, which calls it on a background thread, and
 *     AuthService uses it through the {@link UserStore} interface.
 *     Password hashing moved out of this class into PasswordHasher.
 *   - One shared instance (getInstance) instead of one per Activity, so
 *     the background thread and the UI never hold separate connections.
 *   - Schema version 2 adds salt, hash_version, failed_attempts, and
 *     locked_until to users. onUpgrade now migrates in place with ALTER
 *     TABLE. Version 1.0 dropped every table on upgrade, which would have
 *     erased all user data.
 *   - The stored phone number is cleared on upgrade and no longer written.
 *   - Update and delete statements match on both the row id and the
 *     signed-in user id, so a wrong id can never change another user's row.
 *   - Writes report failure (a -1 id or 0 rows) so the Repository can show
 *     an error instead of a false "saved" message.
 *   - Cursors are closed with try-with-resources, so an exception while
 *     reading cannot leak a cursor.
 *   - An unknown sex or goal string in a profile row falls back to the
 *     default instead of crashing the screen.
 *
 * Still planned for Enhancement Three (databases): migrating to the Room
 * library and encrypting the database at rest.
 */
public class DatabaseHelper extends SQLiteOpenHelper implements UserStore {

    private static final String DATABASE_NAME = "weight_tracking.db";

    /** 1 = CS 360 release. 2 = Enhancement One authentication columns. */
    static final int DATABASE_VERSION = 2;

    // ---------- users ----------
    private static final String TABLE_USERS = "users";
    private static final String COL_USER_ID = "_id";
    private static final String COL_USERNAME = "username";
    private static final String COL_PASSWORD_HASH = "password_hash";
    private static final String COL_SALT = "salt";
    private static final String COL_HASH_VERSION = "hash_version";
    private static final String COL_FAILED_ATTEMPTS = "failed_attempts";
    private static final String COL_LOCKED_UNTIL = "locked_until";

    // ---------- weights ----------
    private static final String TABLE_WEIGHTS = "weights";
    private static final String COL_WEIGHT_ID = "_id";
    private static final String COL_WEIGHT_USER_ID = "user_id";
    private static final String COL_WEIGHT_VALUE = "weight_value";
    private static final String COL_WEIGHT_DATE = "entry_date";

    // ---------- goals ----------
    private static final String TABLE_GOALS = "goals";
    private static final String COL_GOAL_ID = "_id";
    private static final String COL_GOAL_USER_ID = "user_id";
    private static final String COL_GOAL_WEIGHT = "goal_weight";

    // ---------- measurements ----------
    private static final String TABLE_MEASUREMENTS = "measurements";
    private static final String COL_MEASURE_ID = "_id";
    private static final String COL_MEASURE_USER_ID = "user_id";
    private static final String COL_MEASURE_WAIST = "waist_inches";
    private static final String COL_MEASURE_HIP = "hip_inches";
    private static final String COL_MEASURE_DATE = "measure_date";

    // ---------- profile ----------
    private static final String TABLE_PROFILE = "profile";
    private static final String COL_PROFILE_ID = "_id";
    private static final String COL_PROFILE_USER_ID = "user_id";
    private static final String COL_PROFILE_NAME = "display_name";
    private static final String COL_PROFILE_SEX = "sex";
    private static final String COL_PROFILE_BIRTH_YEAR = "birth_year";
    private static final String COL_PROFILE_BIRTH_MONTH = "birth_month";
    private static final String COL_PROFILE_BIRTH_DAY = "birth_day";
    private static final String COL_PROFILE_TRAINING_GOAL = "training_goal";
    private static final String COL_PROFILE_HEIGHT = "height_inches";
    /** Version 1 column. Cleared by the version 2 upgrade, never read. */
    private static final String COL_PROFILE_PHONE_V1 = "phone_number";

    /** Height used for BMI until the user enters their own. */
    public static final double DEFAULT_HEIGHT_INCHES = 70.0;

    private static DatabaseHelper instance;

    /**
     * The app-wide helper. SQLiteOpenHelper serializes access to its single
     * connection, so sharing one instance is both safe and required once
     * reads and writes happen on a background thread.
     */
    public static synchronized DatabaseHelper getInstance(Context context) {
        if (instance == null) {
            // Application context: a helper that outlives one Activity must
            // not hold a reference to it.
            instance = new DatabaseHelper(context.getApplicationContext());
        }
        return instance;
    }

    /** Closes and forgets the shared instance so each test starts clean. */
    @VisibleForTesting
    static synchronized void resetInstanceForTesting() {
        if (instance != null) {
            instance.close();
            instance = null;
        }
    }

    private DatabaseHelper(Context appContext) {
        super(appContext, DATABASE_NAME, null, DATABASE_VERSION);
    }

    @Override
    public void onConfigure(SQLiteDatabase db) {
        super.onConfigure(db);
        // SQLite ignores FOREIGN KEY clauses unless this is switched on.
        db.setForeignKeyConstraintsEnabled(true);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE " + TABLE_USERS + " ("
                + COL_USER_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, "
                + COL_USERNAME + " TEXT UNIQUE NOT NULL, "
                + COL_PASSWORD_HASH + " TEXT NOT NULL, "
                + COL_SALT + " TEXT, "
                + COL_HASH_VERSION + " INTEGER NOT NULL DEFAULT "
                + PasswordHasher.VERSION_PBKDF2 + ", "
                + COL_FAILED_ATTEMPTS + " INTEGER NOT NULL DEFAULT 0, "
                + COL_LOCKED_UNTIL + " INTEGER NOT NULL DEFAULT 0)");

        db.execSQL("CREATE TABLE " + TABLE_WEIGHTS + " ("
                + COL_WEIGHT_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, "
                + COL_WEIGHT_USER_ID + " INTEGER NOT NULL, "
                + COL_WEIGHT_VALUE + " REAL NOT NULL, "
                + COL_WEIGHT_DATE + " TEXT NOT NULL, "
                + "FOREIGN KEY(" + COL_WEIGHT_USER_ID + ") REFERENCES "
                + TABLE_USERS + "(" + COL_USER_ID + "))");

        db.execSQL("CREATE TABLE " + TABLE_GOALS + " ("
                + COL_GOAL_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, "
                + COL_GOAL_USER_ID + " INTEGER UNIQUE NOT NULL, "
                + COL_GOAL_WEIGHT + " REAL NOT NULL, "
                + "FOREIGN KEY(" + COL_GOAL_USER_ID + ") REFERENCES "
                + TABLE_USERS + "(" + COL_USER_ID + "))");

        db.execSQL("CREATE TABLE " + TABLE_MEASUREMENTS + " ("
                + COL_MEASURE_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, "
                + COL_MEASURE_USER_ID + " INTEGER NOT NULL, "
                + COL_MEASURE_WAIST + " REAL NOT NULL, "
                + COL_MEASURE_HIP + " REAL NOT NULL, "
                + COL_MEASURE_DATE + " TEXT NOT NULL, "
                + "FOREIGN KEY(" + COL_MEASURE_USER_ID + ") REFERENCES "
                + TABLE_USERS + "(" + COL_USER_ID + "))");

        // A fresh install never creates the phone_number column at all.
        db.execSQL("CREATE TABLE " + TABLE_PROFILE + " ("
                + COL_PROFILE_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, "
                + COL_PROFILE_USER_ID + " INTEGER UNIQUE NOT NULL, "
                + COL_PROFILE_NAME + " TEXT, "
                + COL_PROFILE_SEX + " TEXT, "
                + COL_PROFILE_BIRTH_YEAR + " INTEGER, "
                + COL_PROFILE_BIRTH_MONTH + " INTEGER, "
                + COL_PROFILE_BIRTH_DAY + " INTEGER, "
                + COL_PROFILE_TRAINING_GOAL + " TEXT, "
                + COL_PROFILE_HEIGHT + " REAL, "
                + "FOREIGN KEY(" + COL_PROFILE_USER_ID + ") REFERENCES "
                + TABLE_USERS + "(" + COL_USER_ID + "))");
    }

    /**
     * Migrates an existing database forward one version at a time without
     * losing data. SQLiteOpenHelper runs this inside a transaction, so a
     * failure part way through rolls the whole upgrade back.
     */
    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            upgradeToVersion2(db);
        }
    }

    /**
     * Version 1 to 2. Existing users keep their SHA-256 hash and are marked
     * hash_version 1; AuthService replaces it with PBKDF2 at their next
     * successful login. The phone number is wiped because the feature that
     * needed it was removed. SQLite on API 26 cannot DROP COLUMN (added in
     * SQLite 3.35), so the empty column stays until the Room migration in
     * Enhancement Three rebuilds the table.
     */
    private static void upgradeToVersion2(SQLiteDatabase db) {
        db.execSQL("ALTER TABLE " + TABLE_USERS + " ADD COLUMN " + COL_SALT + " TEXT");
        db.execSQL("ALTER TABLE " + TABLE_USERS + " ADD COLUMN " + COL_HASH_VERSION
                + " INTEGER NOT NULL DEFAULT " + PasswordHasher.VERSION_LEGACY_SHA256);
        db.execSQL("ALTER TABLE " + TABLE_USERS + " ADD COLUMN " + COL_FAILED_ATTEMPTS
                + " INTEGER NOT NULL DEFAULT 0");
        db.execSQL("ALTER TABLE " + TABLE_USERS + " ADD COLUMN " + COL_LOCKED_UNTIL
                + " INTEGER NOT NULL DEFAULT 0");
        db.execSQL("UPDATE " + TABLE_PROFILE + " SET " + COL_PROFILE_PHONE_V1 + " = NULL");
    }

    // ==================== users (UserStore) ====================

    @Override
    public UserRecord findByUsername(String username) {
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.query(TABLE_USERS,
                new String[]{COL_USER_ID, COL_USERNAME, COL_PASSWORD_HASH, COL_SALT,
                        COL_HASH_VERSION, COL_FAILED_ATTEMPTS, COL_LOCKED_UNTIL},
                COL_USERNAME + " = ?", new String[]{username}, null, null, null)) {
            if (!c.moveToFirst()) {
                return null;
            }
            return new UserRecord(
                    c.getLong(0), c.getString(1), c.getString(2),
                    c.isNull(3) ? null : c.getString(3),
                    c.getInt(4), c.getInt(5), c.getLong(6));
        }
    }

    /** Returns -1 when the username is taken (the UNIQUE constraint). */
    @Override
    public long insertUser(String username, String passwordHash, String saltHex, int hashVersion) {
        ContentValues values = new ContentValues();
        values.put(COL_USERNAME, username);
        values.put(COL_PASSWORD_HASH, passwordHash);
        values.put(COL_SALT, saltHex);
        values.put(COL_HASH_VERSION, hashVersion);
        // insert() returns -1 on a constraint violation instead of throwing,
        // which also closes the check-then-insert race in version 1.0.
        return getWritableDatabase().insert(TABLE_USERS, null, values);
    }

    @Override
    public void updatePasswordHash(long userId, String passwordHash, String saltHex,
                                   int hashVersion) {
        ContentValues values = new ContentValues();
        values.put(COL_PASSWORD_HASH, passwordHash);
        values.put(COL_SALT, saltHex);
        values.put(COL_HASH_VERSION, hashVersion);
        getWritableDatabase().update(TABLE_USERS, values, COL_USER_ID + " = ?", args(userId));
    }

    @Override
    public void recordFailedAttempts(long userId, int failedAttempts, long lockedUntilMillis) {
        ContentValues values = new ContentValues();
        values.put(COL_FAILED_ATTEMPTS, failedAttempts);
        values.put(COL_LOCKED_UNTIL, lockedUntilMillis);
        getWritableDatabase().update(TABLE_USERS, values, COL_USER_ID + " = ?", args(userId));
    }

    @Override
    public void clearFailedAttempts(long userId) {
        recordFailedAttempts(userId, 0, 0);
    }

    // ==================== weights ====================

    /** @return the new row id, or -1 on failure */
    public long addWeight(long userId, String date, double value) {
        ContentValues values = new ContentValues();
        values.put(COL_WEIGHT_USER_ID, userId);
        values.put(COL_WEIGHT_VALUE, value);
        values.put(COL_WEIGHT_DATE, date);
        return getWritableDatabase().insert(TABLE_WEIGHTS, null, values);
    }

    /** @return rows deleted: 1 on success, 0 if the row is not this user's */
    public int deleteWeight(long userId, long entryId) {
        return getWritableDatabase().delete(TABLE_WEIGHTS,
                COL_WEIGHT_ID + " = ? AND " + COL_WEIGHT_USER_ID + " = ?",
                args(entryId, userId));
    }

    /** @return rows updated: 1 on success, 0 if the row is not this user's */
    public int updateWeight(long userId, long entryId, String date, double value) {
        ContentValues values = new ContentValues();
        values.put(COL_WEIGHT_VALUE, value);
        values.put(COL_WEIGHT_DATE, date);
        return getWritableDatabase().update(TABLE_WEIGHTS, values,
                COL_WEIGHT_ID + " = ? AND " + COL_WEIGHT_USER_ID + " = ?",
                args(entryId, userId));
    }

    /**
     * Most recently inserted first, with each row's change recalculated
     * against the row below it. (Ordering by date instead of insertion is
     * part of Enhancement Two.)
     */
    public List<WeightEntry> getAllWeights(long userId) {
        List<WeightEntry> rows = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query(TABLE_WEIGHTS,
                new String[]{COL_WEIGHT_ID, COL_WEIGHT_DATE, COL_WEIGHT_VALUE},
                COL_WEIGHT_USER_ID + " = ?", args(userId),
                null, null, COL_WEIGHT_ID + " DESC")) {
            while (c.moveToNext()) {
                rows.add(new WeightEntry(c.getLong(0), c.getString(1), c.getDouble(2), null));
            }
        }

        // One pass builds the final list, instead of building it and then
        // replacing each element as version 1.0 did.
        List<WeightEntry> result = new ArrayList<>(rows.size());
        for (int i = 0; i < rows.size(); i++) {
            WeightEntry current = rows.get(i);
            Double change = (i + 1 < rows.size())
                    ? current.getWeightValue() - rows.get(i + 1).getWeightValue()
                    : null;
            result.add(new WeightEntry(current.getId(), current.getEntryDate(),
                    current.getWeightValue(), change));
        }
        return result;
    }

    /** The most recent weight, or null when nothing has been logged yet. */
    public Double getLatestWeight(long userId) {
        try (Cursor c = getReadableDatabase().query(TABLE_WEIGHTS,
                new String[]{COL_WEIGHT_VALUE},
                COL_WEIGHT_USER_ID + " = ?", args(userId),
                null, null, COL_WEIGHT_ID + " DESC", "1")) {
            return c.moveToFirst() ? c.getDouble(0) : null;
        }
    }

    // ==================== goal ====================

    /** The goal weight, or null when this user has never set one. */
    public Double getGoal(long userId) {
        try (Cursor c = getReadableDatabase().query(TABLE_GOALS,
                new String[]{COL_GOAL_WEIGHT},
                COL_GOAL_USER_ID + " = ?", args(userId), null, null, null)) {
            return c.moveToFirst() ? c.getDouble(0) : null;
        }
    }

    /** Insert-or-update, since each user has at most one goal row. */
    public boolean setGoal(long userId, double value) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COL_GOAL_USER_ID, userId);
        values.put(COL_GOAL_WEIGHT, value);

        int rows = db.update(TABLE_GOALS, values, COL_GOAL_USER_ID + " = ?", args(userId));
        return rows > 0 || db.insert(TABLE_GOALS, null, values) != -1;
    }

    // ==================== measurements ====================

    /** @return the new row id, or -1 on failure */
    public long addMeasurement(long userId, String date, double waist, double hip) {
        ContentValues values = new ContentValues();
        values.put(COL_MEASURE_USER_ID, userId);
        values.put(COL_MEASURE_WAIST, waist);
        values.put(COL_MEASURE_HIP, hip);
        values.put(COL_MEASURE_DATE, date);
        return getWritableDatabase().insert(TABLE_MEASUREMENTS, null, values);
    }

    /** @return rows deleted: 1 on success, 0 if the row is not this user's */
    public int deleteMeasurement(long userId, long measurementId) {
        return getWritableDatabase().delete(TABLE_MEASUREMENTS,
                COL_MEASURE_ID + " = ? AND " + COL_MEASURE_USER_ID + " = ?",
                args(measurementId, userId));
    }

    /** Most recently inserted first, with waist change against the record below. */
    public List<MeasurementEntry> getAllMeasurements(long userId) {
        List<MeasurementEntry> rows = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query(TABLE_MEASUREMENTS,
                new String[]{COL_MEASURE_ID, COL_MEASURE_DATE, COL_MEASURE_WAIST, COL_MEASURE_HIP},
                COL_MEASURE_USER_ID + " = ?", args(userId),
                null, null, COL_MEASURE_ID + " DESC")) {
            while (c.moveToNext()) {
                rows.add(new MeasurementEntry(c.getLong(0), c.getString(1),
                        c.getDouble(2), c.getDouble(3), null));
            }
        }

        List<MeasurementEntry> result = new ArrayList<>(rows.size());
        for (int i = 0; i < rows.size(); i++) {
            MeasurementEntry current = rows.get(i);
            Double change = (i + 1 < rows.size())
                    ? current.getWaistInches() - rows.get(i + 1).getWaistInches()
                    : null;
            result.add(new MeasurementEntry(current.getId(), current.getMeasureDate(),
                    current.getWaistInches(), current.getHipInches(), change));
        }
        return result;
    }

    // ==================== profile ====================

    /**
     * Always returns a usable profile, even for a new user with no row yet,
     * so screens never need a null check.
     */
    public UserProfile getProfile(long userId) {
        UserProfile profile = new UserProfile();
        profile.setHeightInches(DEFAULT_HEIGHT_INCHES);

        try (Cursor c = getReadableDatabase().query(TABLE_PROFILE,
                new String[]{COL_PROFILE_NAME, COL_PROFILE_SEX, COL_PROFILE_BIRTH_YEAR,
                        COL_PROFILE_BIRTH_MONTH, COL_PROFILE_BIRTH_DAY,
                        COL_PROFILE_TRAINING_GOAL, COL_PROFILE_HEIGHT},
                COL_PROFILE_USER_ID + " = ?", args(userId), null, null, null)) {
            if (!c.moveToFirst()) {
                return profile;
            }
            profile.setDisplayName(c.getString(0));
            profile.setSex(parseEnum(UserProfile.Sex.class, c.getString(1),
                    UserProfile.Sex.UNSPECIFIED));

            int year = c.getInt(2);
            int month = c.getInt(3);
            int day = c.getInt(4);
            if (year > 0 && day > 0) {
                profile.setBirthDate(year, month, day);
            }

            profile.setGoal(parseEnum(UserProfile.TrainingGoal.class, c.getString(5),
                    UserProfile.TrainingGoal.LOSE_WEIGHT));

            double height = c.getDouble(6);
            if (height > 0) {
                profile.setHeightInches(height);
            }
        }
        return profile;
    }

    /** Writes every field on the profile (insert-or-update). */
    public boolean saveProfile(long userId, UserProfile profile) {
        ContentValues values = new ContentValues();
        values.put(COL_PROFILE_NAME, profile.getDisplayName());
        values.put(COL_PROFILE_SEX, profile.getSex().name());
        if (profile.hasBirthDate()) {
            values.put(COL_PROFILE_BIRTH_YEAR, profile.getBirthYear());
            values.put(COL_PROFILE_BIRTH_MONTH, profile.getBirthMonth());
            values.put(COL_PROFILE_BIRTH_DAY, profile.getBirthDay());
        }
        values.put(COL_PROFILE_TRAINING_GOAL, profile.getGoal().name());
        values.put(COL_PROFILE_HEIGHT, profile.getHeightInches());
        return upsertProfileRow(userId, values);
    }

    /** Height only, so the Measurements screen cannot overwrite other fields. */
    public boolean setHeight(long userId, double heightInches) {
        ContentValues values = new ContentValues();
        values.put(COL_PROFILE_HEIGHT, heightInches);
        return upsertProfileRow(userId, values);
    }

    /**
     * Update first, insert only if no row exists. A new row gets default sex
     * and goal values so it is never half-filled.
     */
    private boolean upsertProfileRow(long userId, ContentValues values) {
        SQLiteDatabase db = getWritableDatabase();
        int rows = db.update(TABLE_PROFILE, values, COL_PROFILE_USER_ID + " = ?", args(userId));
        if (rows > 0) {
            return true;
        }
        values.put(COL_PROFILE_USER_ID, userId);
        if (!values.containsKey(COL_PROFILE_SEX)) {
            values.put(COL_PROFILE_SEX, UserProfile.Sex.UNSPECIFIED.name());
        }
        if (!values.containsKey(COL_PROFILE_TRAINING_GOAL)) {
            values.put(COL_PROFILE_TRAINING_GOAL, UserProfile.TrainingGoal.LOSE_WEIGHT.name());
        }
        return db.insert(TABLE_PROFILE, null, values) != -1;
    }

    // ==================== helpers ====================

    /** Bound-parameter arguments; values are never concatenated into SQL. */
    private static String[] args(long... ids) {
        String[] out = new String[ids.length];
        for (int i = 0; i < ids.length; i++) {
            out[i] = String.valueOf(ids[i]);
        }
        return out;
    }

    /** Enum.valueOf that returns a fallback instead of throwing. */
    private static <E extends Enum<E>> E parseEnum(Class<E> type, String name, E fallback) {
        if (name == null) {
            return fallback;
        }
        try {
            return Enum.valueOf(type, name);
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }
}
