/*
 * File:     RoomTrackerRepository.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases).
 *           Replaces SqliteTrackerRepository (versions 2.0 and 3.0).
 * Purpose:  TrackerRepository backed by the Room database, running every
 *           query on a background thread and returning results on the main
 *           thread, with the version 3.0 in-memory weight cache.
 */
package com.example.weighttracking.data;

import android.util.Log;

import com.example.weighttracking.data.db.AppDatabase;
import com.example.weighttracking.data.db.GoalEntity;
import com.example.weighttracking.data.db.MeasurementEntity;
import com.example.weighttracking.data.db.ProfileEntity;
import com.example.weighttracking.data.db.WeightEntity;
import com.example.weighttracking.domain.DateFormats;
import com.example.weighttracking.domain.GoalSummary;
import com.example.weighttracking.domain.analytics.OutlierDetector;
import com.example.weighttracking.domain.analytics.TrendAnalyzer;
import com.example.weighttracking.domain.analytics.WeightHistory;
import com.example.weighttracking.domain.csv.WeightCsv;

import java.io.Reader;
import java.io.Writer;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executor;
import java.util.function.Supplier;

/**
 * Production repository.
 *
 * What changed from version 3.0:
 *   - Every SQL statement now lives in a Room DAO and is checked against
 *     the schema when the app is compiled, instead of being assembled from
 *     strings in DatabaseHelper.
 *   - Dates cross this class as display text ("Nov 5, 2026") for the
 *     screens, but are stored as LocalDate (ISO-8601 text) in the database.
 *     A date that cannot be read is rejected here, before any SQL runs.
 *   - Multi-statement writes (goal and profile upserts, CSV import, account
 *     deletion) run in a single transaction, so they either complete fully
 *     or leave no trace. Version 1.0's goal and profile writes could stop
 *     half way.
 *   - New operations: SQL reports, CSV export and import, account deletion.
 *
 * Unchanged: the write-through WeightHistory cache, the single background
 * thread, and the rule that any exception becomes a failed Result instead
 * of a crash or a false "saved" message.
 */
public final class RoomTrackerRepository implements TrackerRepository {

    private static final String TAG = "TrackerRepository";

    private final Supplier<AppDatabase> database;
    private final Executor io;
    private final Executor main;

    /**
     * @param database supplies the open database; called only on io, so the
     *                 first call (which may decrypt the file) never blocks
     *                 the UI
     * @param io       runs database work (a single background thread in the app)
     * @param main     delivers results (posts to the main Looper in the app)
     */
    public RoomTrackerRepository(Supplier<AppDatabase> database, Executor io, Executor main) {
        this.database = database;
        this.io = io;
        this.main = main;
    }

    private AppDatabase db() {
        return database.get();
    }

    // ---------- weight cache (io thread only) ----------

    private WeightHistory history;
    private long historyUserId = -1;

    /** Builds the cache from one indexed, date-ordered read: O(n log n). */
    private WeightHistory historyFor(long userId) {
        if (history == null || historyUserId != userId) {
            WeightHistory built = new WeightHistory();
            for (WeightEntity row : db().weightDao().forUser(userId)) {
                built.put(row.id, row.entryDate, row.weightValue);
            }
            history = built;
            historyUserId = userId;
        }
        return history;
    }

    /** Display text from a screen to a LocalDate; rejects anything else. */
    private static LocalDate parseDisplayDate(String text) {
        LocalDate date = DateFormats.parseLocalDate(text);
        if (date == null) {
            throw new IllegalArgumentException("Unreadable date");
        }
        return date;
    }

    // ---------- weights and goal ----------

    @Override
    public void loadWeights(long userId, Callback<List<WeightEntry>> callback) {
        run(() -> historyFor(userId).rowsNewestFirst(null, null), callback);
    }

    @Override
    public void loadDashboard(long userId, LocalDate today, int rangeDays,
                              Callback<Dashboard> callback) {
        run(() -> {
            WeightHistory h = historyFor(userId);
            Double goal = db().goalDao().goalFor(userId);
            LocalDate from = rangeDays > 0 ? today.minusDays(rangeDays - 1L) : null;
            WeightHistory.Point latest = h.latest();
            return new Dashboard(
                    h.rowsNewestFirst(from, null),
                    GoalSummary.of(latest == null ? null : latest.weight, goal),
                    TrendAnalyzer.analyze(h, today, rangeDays, goal),
                    h.size());
        }, callback);
    }

    @Override
    public void checkEntry(long userId, long entryId, LocalDate date, double value,
                           Callback<EntryCheck> callback) {
        run(() -> {
            WeightHistory h = historyFor(userId);
            if (h.hasEntryOn(date, entryId)) {
                return EntryCheck.DUPLICATE_DATE;
            }
            return OutlierDetector.isLikelyTypo(h, entryId, date, value)
                    ? EntryCheck.LIKELY_TYPO : EntryCheck.OK;
        }, callback);
    }

    @Override
    public void loadLatestWeight(long userId, Callback<Double> callback) {
        run(() -> {
            WeightHistory.Point latest = historyFor(userId).latest();
            return latest == null ? null : latest.weight;
        }, callback);
    }

    @Override
    public void addWeight(long userId, String date, double value, Callback<Long> callback) {
        run(() -> {
            LocalDate day = parseDisplayDate(date);
            long id = db().weightDao().insert(WeightEntity.of(userId, day, value));
            // Write-through: database first, then the tree, O(log n).
            historyFor(userId).put(id, day, value);
            return id;
        }, callback);
    }

    @Override
    public void updateWeight(long userId, long entryId, String date, double value,
                             Callback<Void> callback) {
        run(() -> {
            LocalDate day = parseDisplayDate(date);
            requireRow(db().weightDao().update(userId, entryId, day, value), "update weight");
            historyFor(userId).put(entryId, day, value);
            return null;
        }, callback);
    }

    @Override
    public void deleteWeight(long userId, long entryId, Callback<Void> callback) {
        run(() -> {
            requireRow(db().weightDao().delete(userId, entryId), "delete weight");
            historyFor(userId).remove(entryId);
            return null;
        }, callback);
    }

    @Override
    public void loadGoal(long userId, Callback<Double> callback) {
        run(() -> db().goalDao().goalFor(userId), callback);
    }

    /** Update-or-insert in one transaction, since each user has one goal row. */
    @Override
    public void saveGoal(long userId, double goal, Callback<Void> callback) {
        run(() -> {
            AppDatabase d = db();
            d.runInTransaction(() -> {
                if (d.goalDao().update(userId, goal) == 0) {
                    GoalEntity row = new GoalEntity();
                    row.userId = userId;
                    row.goalWeight = goal;
                    d.goalDao().insert(row);
                }
            });
            return null;
        }, callback);
    }

    // ---------- measurements ----------

    /** Newest first by date, with the waist change against the next older row. */
    @Override
    public void loadMeasurements(long userId, Callback<List<MeasurementEntry>> callback) {
        run(() -> {
            List<MeasurementEntity> rows = db().measurementDao().forUserNewestFirst(userId);
            List<MeasurementEntry> result = new ArrayList<>(rows.size());
            for (int i = 0; i < rows.size(); i++) {
                MeasurementEntity m = rows.get(i);
                Double change = i + 1 < rows.size()
                        ? m.waistInches - rows.get(i + 1).waistInches
                        : null;
                result.add(new MeasurementEntry(m.id, DateFormats.format(m.measureDate),
                        m.waistInches, m.hipInches, change));
            }
            return result;
        }, callback);
    }

    @Override
    public void addMeasurement(long userId, String date, double waist, double hip,
                               Callback<Long> callback) {
        run(() -> {
            MeasurementEntity m = new MeasurementEntity();
            m.userId = userId;
            m.measureDate = parseDisplayDate(date);
            m.waistInches = waist;
            m.hipInches = hip;
            return db().measurementDao().insert(m);
        }, callback);
    }

    @Override
    public void deleteMeasurement(long userId, long measurementId, Callback<Void> callback) {
        run(() -> requireRow(db().measurementDao().delete(userId, measurementId),
                "delete measurement"), callback);
    }

    // ---------- profile ----------

    /** Always returns a usable profile, even before the user saves one. */
    @Override
    public void loadProfile(long userId, Callback<UserProfile> callback) {
        run(() -> toProfile(db().profileDao().forUser(userId)), callback);
    }

    @Override
    public void saveProfile(long userId, UserProfile profile, Callback<Void> callback) {
        run(() -> {
            AppDatabase d = db();
            d.runInTransaction(() -> {
                ProfileEntity row = d.profileDao().forUser(userId);
                boolean exists = row != null;
                if (!exists) {
                    row = new ProfileEntity();
                    row.userId = userId;
                }
                row.displayName = profile.getDisplayName();
                row.sex = profile.getSex().name();
                if (profile.hasBirthDate()) {
                    row.birthYear = profile.getBirthYear();
                    row.birthMonth = profile.getBirthMonth();
                    row.birthDay = profile.getBirthDay();
                }
                row.trainingGoal = profile.getGoal().name();
                row.heightInches = profile.getHeightInches();
                if (exists) {
                    requireRow(d.profileDao().update(row), "save profile");
                } else {
                    d.profileDao().insert(row);
                }
            });
            return null;
        }, callback);
    }

    /** Height only, so the Measurements screen cannot overwrite other fields. */
    @Override
    public void saveHeight(long userId, double heightInches, Callback<Void> callback) {
        run(() -> {
            AppDatabase d = db();
            d.runInTransaction(() -> {
                if (d.profileDao().updateHeight(userId, heightInches) == 0) {
                    ProfileEntity row = new ProfileEntity();
                    row.userId = userId;
                    row.sex = UserProfile.Sex.UNSPECIFIED.name();
                    row.trainingGoal = UserProfile.TrainingGoal.LOSE_WEIGHT.name();
                    row.heightInches = heightInches;
                    d.profileDao().insert(row);
                }
            });
            return null;
        }, callback);
    }

    private static UserProfile toProfile(ProfileEntity row) {
        UserProfile profile = new UserProfile();
        profile.setHeightInches(UserProfile.DEFAULT_HEIGHT_INCHES);
        if (row == null) {
            return profile;
        }
        profile.setDisplayName(row.displayName);
        profile.setSex(parseEnum(UserProfile.Sex.class, row.sex, UserProfile.Sex.UNSPECIFIED));
        if (row.birthYear != null && row.birthMonth != null && row.birthDay != null
                && row.birthYear > 0 && row.birthDay > 0) {
            profile.setBirthDate(row.birthYear, row.birthMonth, row.birthDay);
        }
        profile.setGoal(parseEnum(UserProfile.TrainingGoal.class, row.trainingGoal,
                UserProfile.TrainingGoal.LOSE_WEIGHT));
        if (row.heightInches != null && row.heightInches > 0) {
            profile.setHeightInches(row.heightInches);
        }
        return profile;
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

    // ---------- reports, export, import, account (version 4.0) ----------

    @Override
    public void loadReport(long userId, ProgressReport.Period period,
                           Callback<ProgressReport> callback) {
        run(() -> {
            AppDatabase d = db();
            return ProgressReport.from(period,
                    period == ProgressReport.Period.WEEKLY
                            ? d.reportDao().weekly(userId)
                            : d.reportDao().monthly(userId),
                    d.reportDao().firstWeight(userId),
                    d.reportDao().latestWeight(userId));
        }, callback);
    }

    @Override
    public void exportCsv(long userId, TextSink sink, Callback<Integer> callback) {
        run(() -> {
            List<WeightCsv.Row> rows = new ArrayList<>();
            for (WeightEntity w : db().weightDao().forUser(userId)) {
                rows.add(new WeightCsv.Row(w.entryDate, w.weightValue));
            }
            try (Writer out = sink.open()) {
                WeightCsv.write(out, rows);
            }
            return rows.size();
        }, callback);
    }

    @Override
    public void importCsv(long userId, TextSource source, LocalDate today,
                          Callback<WeightCsv.ParseResult> callback) {
        run(() -> {
            AppDatabase d = db();
            WeightCsv.ParseResult parsed;
            try (Reader in = source.open()) {
                parsed = WeightCsv.read(in, today,
                        new HashSet<>(d.weightDao().datesForUser(userId)));
            }
            if (parsed.accepted.isEmpty()) {
                return parsed;
            }
            List<WeightEntity> rows = new ArrayList<>(parsed.accepted.size());
            for (WeightCsv.Row r : parsed.accepted) {
                rows.add(WeightEntity.of(userId, r.date, r.weightLb));
            }
            // All accepted rows or none: a failure part way through rolls
            // back, so the user never ends up with half an import.
            d.runInTransaction(() -> d.weightDao().insertAll(rows));
            // Rebuild the cache from the database on the next read.
            history = null;
            historyUserId = -1;
            return parsed;
        }, callback);
    }

    @Override
    public void deleteAccount(long userId, Callback<Void> callback) {
        run(() -> {
            AppDatabase d = db();
            d.runInTransaction(() -> {
                d.quarantineDao().deleteForUser(userId);
                // ON DELETE CASCADE removes weights, goal, measurements, and
                // profile in the same statement.
                requireRow(d.userDao().delete(userId), "delete account");
            });
            history = null;
            historyUserId = -1;
            return null;
        }, callback);
    }

    @Override
    public void clearCache() {
        io.execute(() -> {
            history = null;
            historyUserId = -1;
        });
    }

    // ---------- threading and error handling ----------

    /**
     * Runs work on the io executor and delivers the outcome on the main
     * executor. Any exception (a constraint violation, an unreadable file,
     * a database that cannot be opened) becomes a failed Result.
     */
    private <T> void run(Callable<T> work, Callback<T> callback) {
        io.execute(() -> {
            Result<T> result;
            try {
                result = Result.success(work.call());
            } catch (Exception e) {
                // Log the operation, not the data: values may be health data.
                Log.e(TAG, "Repository operation failed", e);
                result = Result.failure(e);
            }
            final Result<T> delivered = result;
            main.execute(() -> callback.onComplete(delivered));
        });
    }

    private static Void requireRow(int rows, String operation) {
        if (rows < 1) {
            throw new IllegalStateException(operation + " matched no row for this user");
        }
        return null;
    }
}
