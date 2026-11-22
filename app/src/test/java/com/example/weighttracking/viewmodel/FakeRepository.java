/*
 * File:     FakeRepository.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  2.0 (Enhancement One: software design and engineering)
 * Purpose:  In-memory, synchronous TrackerRepository for ViewModel tests.
 */
package com.example.weighttracking.viewmodel;

import com.example.weighttracking.data.MeasurementEntry;
import com.example.weighttracking.data.TrackerRepository;
import com.example.weighttracking.data.UserProfile;
import com.example.weighttracking.data.WeightEntry;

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

    @Override
    public void loadWeights(long userId, Callback<List<WeightEntry>> cb) {
        answer(failReads, new ArrayList<>(weights), cb);
    }

    @Override
    public void loadLatestWeight(long userId, Callback<Double> cb) {
        answer(failReads, weights.isEmpty() ? null : weights.get(0).getWeightValue(), cb);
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
}
