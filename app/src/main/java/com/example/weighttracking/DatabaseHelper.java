package com.example.weighttracking;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.io.UnsupportedEncodingException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;

/**
 * Single point of contact for every read and write the app makes.
 *
 * No Activity issues raw SQL directly; each one calls a method here, which
 * keeps the data layer separable from the UI layer as described in the
 * Project One proposal. onCreate() below issues the CREATE TABLE statements
 * for the four persistent tables the proposal specifies (users, weights,
 * goals, measurements) plus a fifth, profile, that holds the fields the
 * Profile screen collects and that Project Three adds a phone number to for
 * SMS delivery.
 */
public class DatabaseHelper extends SQLiteOpenHelper {

    private static final String DATABASE_NAME = "weight_tracking.db";
    private static final int DATABASE_VERSION = 1;

    // ---------- users ----------
    private static final String TABLE_USERS = "users";
    private static final String COL_USER_ID = "_id";
    private static final String COL_USERNAME = "username";
    private static final String COL_PASSWORD_HASH = "password_hash";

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
    private static final String COL_PROFILE_PHONE = "phone_number";

    public DatabaseHelper(Context context) {
        // getApplicationContext() avoids leaking whichever Activity happens
        // to construct the helper first.
        super(context.getApplicationContext(), DATABASE_NAME, null, DATABASE_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE " + TABLE_USERS + " ("
                + COL_USER_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, "
                + COL_USERNAME + " TEXT UNIQUE NOT NULL, "
                + COL_PASSWORD_HASH + " TEXT NOT NULL)");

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
                + COL_PROFILE_PHONE + " TEXT, "
                + "FOREIGN KEY(" + COL_PROFILE_USER_ID + ") REFERENCES "
                + TABLE_USERS + "(" + COL_USER_ID + "))");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_PROFILE);
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_MEASUREMENTS);
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_GOALS);
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_WEIGHTS);
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_USERS);
        onCreate(db);
    }

    // ==================== users ====================

    /**
     * Creates a new login. Returns the new user's row id, or -1 if the
     * username is already taken, which lets LoginActivity show an inline
     * error instead of failing silently or crashing on the UNIQUE
     * constraint.
     */
    public long addUser(String username, String password) {
        SQLiteDatabase db = getWritableDatabase();

        Cursor existing = db.query(TABLE_USERS, new String[]{COL_USER_ID},
                COL_USERNAME + " = ?", new String[]{username}, null, null, null);
        boolean taken = existing.getCount() > 0;
        existing.close();
        if (taken) {
            return -1;
        }

        ContentValues values = new ContentValues();
        values.put(COL_USERNAME, username);
        values.put(COL_PASSWORD_HASH, hash(password));
        return db.insert(TABLE_USERS, null, values);
    }

    /**
     * Checks a username and password against the stored hash. Returns the
     * matching user's row id, or -1 if the username does not exist or the
     * password does not match it.
     */
    public long validateUser(String username, String password) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.query(TABLE_USERS,
                new String[]{COL_USER_ID, COL_PASSWORD_HASH},
                COL_USERNAME + " = ?", new String[]{username}, null, null, null);

        long userId = -1;
        if (cursor.moveToFirst()) {
            String storedHash = cursor.getString(cursor.getColumnIndexOrThrow(COL_PASSWORD_HASH));
            if (storedHash.equals(hash(password))) {
                userId = cursor.getLong(cursor.getColumnIndexOrThrow(COL_USER_ID));
            }
        }
        cursor.close();
        return userId;
    }

    /**
     * SHA-256 of the raw password, so the password itself is never written
     * to disk. A production system would add a per-user salt (e.g., through
     * a library such as BCrypt); this keeps the two-column users table
     * (username, password_hash) the Project One proposal specifies while
     * still following the "do not store recoverable passwords" guidance it
     * cites.
     */
    private static String hash(String password) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(password.getBytes("UTF-8"));
            StringBuilder hex = new StringBuilder();
            for (byte b : bytes) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException | UnsupportedEncodingException e) {
            // SHA-256 and UTF-8 are both guaranteed present on every Android
            // device, so this can only happen if the platform itself is
            // broken.
            throw new RuntimeException("SHA-256/UTF-8 should always be available", e);
        }
    }

    // ==================== weights ====================

    public long addWeight(long userId, String date, double value) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COL_WEIGHT_USER_ID, userId);
        values.put(COL_WEIGHT_VALUE, value);
        values.put(COL_WEIGHT_DATE, date);
        return db.insert(TABLE_WEIGHTS, null, values);
    }

    public void deleteWeight(long id) {
        SQLiteDatabase db = getWritableDatabase();
        db.delete(TABLE_WEIGHTS, COL_WEIGHT_ID + " = ?", new String[]{String.valueOf(id)});
    }

    /**
     * Changes the date and value already stored for one weight entry. This
     * is the Update half of the Database criterion's Create/Read/Update/
     * Delete requirement: WeightGridActivity opens AddWeightActivity in edit
     * mode when a row is tapped, and saving there calls this instead of
     * addWeight().
     */
    public void updateWeight(long id, String date, double value) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COL_WEIGHT_VALUE, value);
        values.put(COL_WEIGHT_DATE, date);
        db.update(TABLE_WEIGHTS, values, COL_WEIGHT_ID + " = ?", new String[]{String.valueOf(id)});
    }

    /**
     * Most recently inserted first, with each row's change recalculated
     * against the row below it. Recomputing on every read keeps the Change
     * column correct after any add or delete rather than storing a value
     * that could go stale.
     */
    public List<WeightEntry> getAllWeights(long userId) {
        List<WeightEntry> result = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.query(TABLE_WEIGHTS,
                new String[]{COL_WEIGHT_ID, COL_WEIGHT_DATE, COL_WEIGHT_VALUE},
                COL_WEIGHT_USER_ID + " = ?", new String[]{String.valueOf(userId)},
                null, null, COL_WEIGHT_ID + " DESC");

        while (cursor.moveToNext()) {
            long id = cursor.getLong(cursor.getColumnIndexOrThrow(COL_WEIGHT_ID));
            String date = cursor.getString(cursor.getColumnIndexOrThrow(COL_WEIGHT_DATE));
            double value = cursor.getDouble(cursor.getColumnIndexOrThrow(COL_WEIGHT_VALUE));
            result.add(new WeightEntry(id, date, value, null));
        }
        cursor.close();

        for (int i = 0; i < result.size() - 1; i++) {
            WeightEntry current = result.get(i);
            WeightEntry previous = result.get(i + 1);
            double change = current.getWeightValue() - previous.getWeightValue();
            result.set(i, new WeightEntry(current.getId(), current.getEntryDate(),
                    current.getWeightValue(), change));
        }
        return result;
    }

    /** The value used to calculate BMI. Returns 0 if nothing has been logged yet. */
    public double getLatestWeight(long userId) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.query(TABLE_WEIGHTS, new String[]{COL_WEIGHT_VALUE},
                COL_WEIGHT_USER_ID + " = ?", new String[]{String.valueOf(userId)},
                null, null, COL_WEIGHT_ID + " DESC", "1");
        double value = 0;
        if (cursor.moveToFirst()) {
            value = cursor.getDouble(cursor.getColumnIndexOrThrow(COL_WEIGHT_VALUE));
        }
        cursor.close();
        return value;
    }

    public boolean hasAnyWeights(long userId) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.query(TABLE_WEIGHTS, new String[]{COL_WEIGHT_ID},
                COL_WEIGHT_USER_ID + " = ?", new String[]{String.valueOf(userId)},
                null, null, null);
        boolean any = cursor.getCount() > 0;
        cursor.close();
        return any;
    }

    // ==================== goal ====================

    /** Returns -1 when this user has never set a goal, so callers can tell
     *  "no goal yet" apart from a real goal weight. */
    public double getGoal(long userId) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.query(TABLE_GOALS, new String[]{COL_GOAL_WEIGHT},
                COL_GOAL_USER_ID + " = ?", new String[]{String.valueOf(userId)},
                null, null, null);
        double goal = -1;
        if (cursor.moveToFirst()) {
            goal = cursor.getDouble(cursor.getColumnIndexOrThrow(COL_GOAL_WEIGHT));
        }
        cursor.close();
        return goal;
    }

    /** Insert-or-update, since each user has at most one goal row. */
    public void setGoal(long userId, double value) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COL_GOAL_USER_ID, userId);
        values.put(COL_GOAL_WEIGHT, value);

        int rows = db.update(TABLE_GOALS, values,
                COL_GOAL_USER_ID + " = ?", new String[]{String.valueOf(userId)});
        if (rows == 0) {
            db.insert(TABLE_GOALS, null, values);
        }
    }

    // ==================== measurements ====================

    public long addMeasurement(long userId, String date, double waist, double hip) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COL_MEASURE_USER_ID, userId);
        values.put(COL_MEASURE_WAIST, waist);
        values.put(COL_MEASURE_HIP, hip);
        values.put(COL_MEASURE_DATE, date);
        return db.insert(TABLE_MEASUREMENTS, null, values);
    }

    public void deleteMeasurement(long id) {
        SQLiteDatabase db = getWritableDatabase();
        db.delete(TABLE_MEASUREMENTS, COL_MEASURE_ID + " = ?", new String[]{String.valueOf(id)});
    }

    /** Most recently inserted first, with waist change recalculated against
     *  the record below it, mirroring getAllWeights(). */
    public List<MeasurementEntry> getAllMeasurements(long userId) {
        List<MeasurementEntry> result = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.query(TABLE_MEASUREMENTS,
                new String[]{COL_MEASURE_ID, COL_MEASURE_DATE, COL_MEASURE_WAIST, COL_MEASURE_HIP},
                COL_MEASURE_USER_ID + " = ?", new String[]{String.valueOf(userId)},
                null, null, COL_MEASURE_ID + " DESC");

        while (cursor.moveToNext()) {
            long id = cursor.getLong(cursor.getColumnIndexOrThrow(COL_MEASURE_ID));
            String date = cursor.getString(cursor.getColumnIndexOrThrow(COL_MEASURE_DATE));
            double waist = cursor.getDouble(cursor.getColumnIndexOrThrow(COL_MEASURE_WAIST));
            double hip = cursor.getDouble(cursor.getColumnIndexOrThrow(COL_MEASURE_HIP));
            result.add(new MeasurementEntry(id, date, waist, hip, null));
        }
        cursor.close();

        for (int i = 0; i < result.size() - 1; i++) {
            MeasurementEntry current = result.get(i);
            MeasurementEntry previous = result.get(i + 1);
            double change = current.getWaistInches() - previous.getWaistInches();
            result.set(i, new MeasurementEntry(current.getId(), current.getMeasureDate(),
                    current.getWaistInches(), current.getHipInches(), change));
        }
        return result;
    }

    // ==================== profile ====================

    /**
     * Always returns a usable UserProfile, even for a brand-new user with no
     * profile row yet: height defaults to 70 inches (5'10") and every other
     * field falls back to UserProfile's own defaults, so the Profile and
     * Measurements screens see a sane blank form rather than needing a null
     * check.
     */
    public UserProfile getProfile(long userId) {
        UserProfile profile = new UserProfile();
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.query(TABLE_PROFILE, null,
                COL_PROFILE_USER_ID + " = ?", new String[]{String.valueOf(userId)},
                null, null, null);

        if (cursor.moveToFirst()) {
            profile.setDisplayName(
                    cursor.getString(cursor.getColumnIndexOrThrow(COL_PROFILE_NAME)));

            String sex = cursor.getString(cursor.getColumnIndexOrThrow(COL_PROFILE_SEX));
            if (sex != null) {
                profile.setSex(UserProfile.Sex.valueOf(sex));
            }

            int year = cursor.getInt(cursor.getColumnIndexOrThrow(COL_PROFILE_BIRTH_YEAR));
            int month = cursor.getInt(cursor.getColumnIndexOrThrow(COL_PROFILE_BIRTH_MONTH));
            int day = cursor.getInt(cursor.getColumnIndexOrThrow(COL_PROFILE_BIRTH_DAY));
            if (year > 0 && day > 0) {
                profile.setBirthDate(year, month, day);
            }

            String goal = cursor.getString(cursor.getColumnIndexOrThrow(COL_PROFILE_TRAINING_GOAL));
            if (goal != null) {
                profile.setGoal(UserProfile.TrainingGoal.valueOf(goal));
            }

            double height = cursor.getDouble(cursor.getColumnIndexOrThrow(COL_PROFILE_HEIGHT));
            profile.setHeightInches(height > 0 ? height : 70.0);

            String phone = cursor.getString(cursor.getColumnIndexOrThrow(COL_PROFILE_PHONE));
            profile.setPhoneNumber(phone == null ? "" : phone);
        } else {
            profile.setHeightInches(70.0);
        }
        cursor.close();
        return profile;
    }

    /**
     * Insert-or-update, since each user has at most one profile row. Writes
     * every field on the passed-in profile, so callers that only mean to
     * change one field (see setHeight() and setPhoneNumber() below) should
     * read the current profile first rather than build a new one.
     */
    public void saveProfile(long userId, UserProfile profile) {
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
        values.put(COL_PROFILE_PHONE, profile.getPhoneNumber());
        upsertProfileRow(userId, values);
    }

    /** Focused update used by the Measurements screen, which only ever
     *  changes height and should not overwrite name, sex, or goal. */
    public void setHeight(long userId, double heightInches) {
        ContentValues values = new ContentValues();
        values.put(COL_PROFILE_HEIGHT, heightInches);
        upsertProfileRow(userId, values);
    }

    /** Focused update used by the SMS Notifications screen, which only ever
     *  changes the phone number and should not overwrite the rest of the
     *  profile. */
    public void setPhoneNumber(long userId, String phoneNumber) {
        ContentValues values = new ContentValues();
        values.put(COL_PROFILE_PHONE, phoneNumber);
        upsertProfileRow(userId, values);
    }

    public String getPhoneNumber(long userId) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.query(TABLE_PROFILE, new String[]{COL_PROFILE_PHONE},
                COL_PROFILE_USER_ID + " = ?", new String[]{String.valueOf(userId)},
                null, null, null);
        String phone = "";
        if (cursor.moveToFirst()) {
            String stored = cursor.getString(cursor.getColumnIndexOrThrow(COL_PROFILE_PHONE));
            phone = stored == null ? "" : stored;
        }
        cursor.close();
        return phone;
    }

    /**
     * Shared insert-or-update used by every profile write. Updating first
     * and falling back to insert only when no row was updated avoids ever
     * needing to know in advance whether this user already has a row, and
     * a fresh insert fills the two NOT NULL columns (sex, training_goal)
     * with defaults so the row is never left invalid.
     */
    private void upsertProfileRow(long userId, ContentValues values) {
        SQLiteDatabase db = getWritableDatabase();
        int rows = db.update(TABLE_PROFILE, values,
                COL_PROFILE_USER_ID + " = ?", new String[]{String.valueOf(userId)});
        if (rows == 0) {
            values.put(COL_PROFILE_USER_ID, userId);
            if (!values.containsKey(COL_PROFILE_SEX)) {
                values.put(COL_PROFILE_SEX, UserProfile.Sex.UNSPECIFIED.name());
            }
            if (!values.containsKey(COL_PROFILE_TRAINING_GOAL)) {
                values.put(COL_PROFILE_TRAINING_GOAL, UserProfile.TrainingGoal.LOSE_WEIGHT.name());
            }
            db.insert(TABLE_PROFILE, null, values);
        }
    }
}
