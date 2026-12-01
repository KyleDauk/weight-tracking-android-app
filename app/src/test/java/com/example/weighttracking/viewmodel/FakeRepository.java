/*
 * File:     FakeRepository.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases).
 *           Version 2.0 added this test double in Enhancement One.
 * Purpose:  In-memory, synchronous TrackerRepository for ViewModel tests.
 *           Weight reads go through the real WeightHistory and
 *           TrendAnalyzer, so ViewModel tests exercise the same ordering
 *           and analytics as the app.
 */
package com.example.weighttracking.viewmodel;

import com.example.weighttracking.data.Dashboard;
import com.example.weighttracking.data.MeasurementEntry;
import com.example.weighttracking.data.ProgressReport;
import com.example.weighttracking.data.TrackerRepository;
import com.example.weighttracking.data.UserProfile;
import com.example.weighttracking.data.WeightEntry;

import com.example.weighttracking.domain.DateFormats;
import com.example.weighttracking.domain.GoalSummary;
import com.example.weighttracking.domain.analytics.OutlierDetector;
import com.example.weighttracking.domain.analytics.TrendAnalyzer;
import com.example.weighttracking.domain.analytics.WeightHistory;
import com.example.weighttracking.domain.csv.WeightCsv;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;
import java.util.ArrayList;
import java.util.List;

/**
 * Stores everything in lists and answers immediately on the calling thread.
 * Setting {@link #failWrites} or {@link #failReads} makes the matching calls
 * return a failed Result, which is how the error paths are tested.
 */
public class FakeRepository implements TrackerRepository {

    public boolean failWrites;
    public boolean failReads;

    public final List<WeightEntry> weights = new ArrayList<>();
    public final List<MeasurementEntry> measurements = new ArrayList<>();
    public Double goal;
    public UserProfile profile = new UserProfile();
    public int heightSaves;
    private long nextId = 1;

    private <T> void answer(boolean fail, T value, Callback<T> cb) {
        cb.onComplete(fail
                ? Result.failure(new IllegalStateException("simulated failure"))
                : Result.success(value));
    }

    public int clearCacheCalls;

    /** Rebuilds the real tree from the list; fine for test-sized data. */
    private WeightHistory history() {
        WeightHistory h = new WeightHistory();
        for (WeightEntry w : weights) {
            h.put(w.getId(), DateFormats.parseLocalDate(w.getEntryDate()), w.getWeightValue());
        }
        return h;
    }

    @Override
    public void loadWeights(long userId, Callback<List<WeightEntry>> cb) {
        answer(failReads, history().rowsNewestFirst(null, null), cb);
    }

    @Override
    public void loadDashboard(long userId, LocalDate today, int rangeDays,
                              Callback<Dashboard> cb) {
        if (failReads) {
            answer(true, null, cb);
            return;
        }
        WeightHistory h = history();
        WeightHistory.Point latest = h.latest();
        LocalDate from = rangeDays > 0 ? today.minusDays(rangeDays - 1L) : null;
        answer(false, new Dashboard(h.rowsNewestFirst(from, null),
                GoalSummary.of(latest == null ? null : latest.weight, goal),
                TrendAnalyzer.analyze(h, today, rangeDays, goal), h.size()), cb);
    }

    @Override
    public void checkEntry(long userId, long entryId, LocalDate date, double value,
                           Callback<EntryCheck> cb) {
        WeightHistory h = history();
        EntryCheck result = h.hasEntryOn(date, entryId) ? EntryCheck.DUPLICATE_DATE
                : OutlierDetector.isLikelyTypo(h, entryId, date, value)
                ? EntryCheck.LIKELY_TYPO : EntryCheck.OK;
        answer(failReads, result, cb);
    }

    @Override
    public void loadLatestWeight(long userId, Callback<Double> cb) {
        WeightHistory.Point latest = history().latest();
        answer(failReads, latest == null ? null : latest.weight, cb);
    }

    @Override
    public void clearCache() {
        clearCacheCalls++;
    }

    @Override
    public void addWeight(long userId, String date, double value, Callback<Long> cb) {
        if (!failWrites) {
            weights.add(0, new WeightEntry(nextId, date, value, null));
        }
        answer(failWrites, nextId++, cb);
    }

    @Override
    public void updateWeight(long userId, long entryId, String date, double value,
                             Callback<Void> cb) {
        if (!failWrites) {
            for (int i = 0; i < weights.size(); i++) {
                if (weights.get(i).getId() == entryId) {
                    weights.set(i, new WeightEntry(entryId, date, value, null));
                }
            }
        }
        answer(failWrites, null, cb);
    }

    @Override
    public void deleteWeight(long userId, long entryId, Callback<Void> cb) {
        if (!failWrites) {
            weights.removeIf(w -> w.getId() == entryId);
        }
        answer(failWrites, null, cb);
    }

    @Override
    public void loadGoal(long userId, Callback<Double> cb) {
        answer(failReads, goal, cb);
    }

    @Override
    public void saveGoal(long userId, double value, Callback<Void> cb) {
        if (!failWrites) {
            goal = value;
        }
        answer(failWrites, null, cb);
    }

    @Override
    public void loadMeasurements(long userId, Callback<List<MeasurementEntry>> cb) {
        answer(failReads, new ArrayList<>(measurements), cb);
    }

    @Override
    public void addMeasurement(long userId, String date, double waist, double hip,
                               Callback<Long> cb) {
        if (!failWrites) {
            measurements.add(0, new MeasurementEntry(nextId, date, waist, hip, null));
        }
        answer(failWrites, nextId++, cb);
    }

    @Override
    public void deleteMeasurement(long userId, long id, Callback<Void> cb) {
        if (!failWrites) {
            measurements.removeIf(m -> m.getId() == id);
        }
        answer(failWrites, null, cb);
    }

    @Override
    public void loadProfile(long userId, Callback<UserProfile> cb) {
        answer(failReads, profile, cb);
    }

    @Override
    public void saveProfile(long userId, UserProfile p, Callback<Void> cb) {
        if (!failWrites) {
            profile = p;
        }
        answer(failWrites, null, cb);
    }

    @Override
    public void saveHeight(long userId, double heightInches, Callback<Void> cb) {
        if (!failWrites) {
            profile.setHeightInches(heightInches);
            heightSaves++;
        }
        answer(failWrites, null, cb);
    }

    // ---------- version 4.0 ----------

    /** Answer for loadReport; tests set it directly. */
    public ProgressReport report;
    public ProgressReport.Period lastReportPeriod;
    public boolean accountDeleted;

    @Override
    public void loadReport(long userId, ProgressReport.Period period,
                           Callback<ProgressReport> cb) {
        lastReportPeriod = period;
        answer(failReads, report, cb);
    }

    @Override
    public void exportCsv(long userId, TextSink sink, Callback<Integer> cb) {
        if (failReads) {
            answer(true, null, cb);
            return;
        }
        List<WeightCsv.Row> rows = new ArrayList<>();
        for (WeightEntry w : weights) {
            rows.add(new WeightCsv.Row(DateFormats.parseLocalDate(w.getEntryDate()),
                    w.getWeightValue()));
        }
        try (Writer out = sink.open()) {
            WeightCsv.write(out, rows);
            answer(false, rows.size(), cb);
        } catch (IOException e) {
            cb.onComplete(Result.failure(e));
        }
    }

    @Override
    public void importCsv(long userId, TextSource source, LocalDate today,
                          Callback<WeightCsv.ParseResult> cb) {
        if (failWrites) {
            answer(true, null, cb);
            return;
        }
        Set<LocalDate> logged = new HashSet<>();
        for (WeightEntry w : weights) {
            logged.add(DateFormats.parseLocalDate(w.getEntryDate()));
        }
        try (Reader in = source.open()) {
            WeightCsv.ParseResult parsed = WeightCsv.read(in, today, logged);
            for (WeightCsv.Row r : parsed.accepted) {
                weights.add(0, new WeightEntry(nextId++, DateFormats.format(r.date),
                        r.weightLb, null));
            }
            answer(false, parsed, cb);
        } catch (IOException e) {
            cb.onComplete(Result.failure(e));
        }
    }

    @Override
    public void deleteAccount(long userId, Callback<Void> cb) {
        if (!failWrites) {
            accountDeleted = true;
            weights.clear();
            measurements.clear();
            goal = null;
        }
        answer(failWrites, null, cb);
    }
}
