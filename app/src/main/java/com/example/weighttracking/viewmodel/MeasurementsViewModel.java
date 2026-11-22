/*
 * File:     MeasurementsViewModel.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  2.0 (Enhancement One: software design and engineering)
 * Purpose:  BMI, waist-to-hip ratio, and measurement history for the
 *           Measurements screen.
 */
package com.example.weighttracking.viewmodel;

import androidx.annotation.StringRes;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.example.weighttracking.R;
import com.example.weighttracking.data.MeasurementEntry;
import com.example.weighttracking.data.TrackerRepository;
import com.example.weighttracking.data.UserProfile;
import com.example.weighttracking.domain.Clock;
import com.example.weighttracking.domain.DateFormats;
import com.example.weighttracking.domain.HealthMetrics;
import com.example.weighttracking.domain.InputValidator;

import java.util.Calendar;
import java.util.Collections;
import java.util.List;

/**
 * Measurements screen logic.
 *
 * Version 1.0 made three or four database calls on the main thread for every
 * character typed in the height field (save height, check for weights, read
 * the latest weight, and read the profile for the waist-to-hip label). This
 * ViewModel loads the latest weight and the profile once, keeps them in
 * memory, and recalculates BMI from those values as the user types. Height
 * is saved only once it is within the valid range, so the partial value "7"
 * on the way to typing "70" is never written.
 */
public class MeasurementsViewModel extends ViewModel {

    /** A computed metric: a value (or null) and a label explaining it. */
    public static final class Metric {
        /** Null when the metric cannot be calculated yet. */
        public final Double value;
        @StringRes
        public final int labelRes;

        Metric(Double value, @StringRes int labelRes) {
            this.value = value;
            this.labelRes = labelRes;
        }
    }

    private final TrackerRepository repository;
    private final long userId;
    private final Clock clock;

    private final MutableLiveData<Double> storedHeight = new MutableLiveData<>();
    private final MutableLiveData<List<MeasurementEntry>> history = new MutableLiveData<>();
    private final MutableLiveData<Metric> bmi = new MutableLiveData<>();
    private final MutableLiveData<Metric> waistToHip = new MutableLiveData<>();
    private final MutableLiveData<Integer> waistError = new MutableLiveData<>(null);
    private final MutableLiveData<Integer> hipError = new MutableLiveData<>(null);
    private final MutableLiveData<Integer> dateError = new MutableLiveData<>(null);
    private final MutableLiveData<Event<Integer>> message = new MutableLiveData<>();
    private final MutableLiveData<Event<Boolean>> saved = new MutableLiveData<>();

    // Cached inputs to the calculations, loaded once.
    private Double latestWeight;
    private Double heightInches;
    private UserProfile.Sex sex = UserProfile.Sex.UNSPECIFIED;
    private boolean loaded;

    public MeasurementsViewModel(TrackerRepository repository, long userId, Clock clock) {
        this.repository = repository;
        this.userId = userId;
        this.clock = clock;
    }

    /** The saved height, emitted once on load to prefill the field. */
    public LiveData<Double> getStoredHeight() {
        return storedHeight;
    }

    public LiveData<List<MeasurementEntry>> getHistory() {
        return history;
    }

    public LiveData<Metric> getBmi() {
        return bmi;
    }

    public LiveData<Metric> getWaistToHip() {
        return waistToHip;
    }

    public LiveData<Integer> getWaistError() {
        return waistError;
    }

    public LiveData<Integer> getHipError() {
        return hipError;
    }

    public LiveData<Integer> getDateError() {
        return dateError;
    }

    /** One-time confirmation or error text. */
    public LiveData<Event<Integer>> getMessage() {
        return message;
    }

    /** Fires once after a measurement is saved, so the form can be cleared. */
    public LiveData<Event<Boolean>> getSaved() {
        return saved;
    }

    /** Loads profile, latest weight, and history. Runs once per ViewModel. */
    public void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        repository.loadProfile(userId, profile -> {
            if (profile.isSuccess() && profile.getValue() != null) {
                sex = profile.getValue().getSex();
                heightInches = profile.getValue().getHeightInches();
                storedHeight.setValue(heightInches);
            }
            repository.loadLatestWeight(userId, weight -> {
                latestWeight = weight.isSuccess() ? weight.getValue() : null;
                recalculateBmi();
                loadHistory();
            });
        });
    }

    /** Called for each change to the height field. */
    public void onHeightChanged(String heightText) {
        InputValidator.NumberResult height = InputValidator.parseHeight(heightText);
        if (!height.isValid()) {
            heightInches = null;
            bmi.setValue(new Metric(null,
                    height.getProblem() == InputValidator.Problem.HEIGHT_OUT_OF_RANGE
                            ? R.string.error_height_range
                            : R.string.bmi_category_placeholder));
            return;
        }
        boolean changed = heightInches == null || heightInches != height.getValue();
        heightInches = height.getValue();
        recalculateBmi();
        if (changed) {
            repository.saveHeight(userId, heightInches, result -> {
                if (!result.isSuccess()) {
                    message.setValue(new Event<>(R.string.error_save_failed));
                }
            });
        }
    }

    /** Validates and saves one dated waist and hip pair. */
    public void save(String waistText, String hipText, Calendar date) {
        InputValidator.NumberResult waist = InputValidator.parseWaist(waistText);
        InputValidator.NumberResult hip = InputValidator.parseHip(hipText);
        Calendar today = Calendar.getInstance();
        today.setTimeInMillis(clock.nowMillis());
        InputValidator.Problem dateProblem = InputValidator.checkNotInFuture(date, today);

        waistError.setValue(ErrorMessages.forProblem(waist.getProblem()));
        hipError.setValue(ErrorMessages.forProblem(hip.getProblem()));
        dateError.setValue(ErrorMessages.forProblem(dateProblem));

        if (!waist.isValid() || !hip.isValid() || dateProblem != InputValidator.Problem.NONE) {
            return;
        }

        repository.addMeasurement(userId, DateFormats.format(date.getTime()),
                waist.getValue(), hip.getValue(), result -> {
                    if (result.isSuccess()) {
                        message.setValue(new Event<>(R.string.toast_measurement_saved));
                        saved.setValue(new Event<>(true));
                        loadHistory();
                    } else {
                        message.setValue(new Event<>(R.string.error_save_failed));
                    }
                });
    }

    public void delete(MeasurementEntry entry) {
        repository.deleteMeasurement(userId, entry.getId(), result -> {
            if (result.isSuccess()) {
                message.setValue(new Event<>(R.string.toast_measurement_deleted));
                loadHistory();
            } else {
                message.setValue(new Event<>(R.string.error_delete_failed));
            }
        });
    }

    private void loadHistory() {
        repository.loadMeasurements(userId, result -> {
            if (!result.isSuccess()) {
                message.setValue(new Event<>(R.string.error_load_failed));
                return;
            }
            List<MeasurementEntry> list = result.getValue() == null
                    ? Collections.emptyList() : result.getValue();
            history.setValue(list);
            waistToHip.setValue(waistToHipFor(list));
        });
    }

    private void recalculateBmi() {
        if (heightInches == null) {
            bmi.setValue(new Metric(null, R.string.bmi_category_placeholder));
        } else if (latestWeight == null) {
            bmi.setValue(new Metric(null, R.string.bmi_needs_weight));
        } else {
            double value = HealthMetrics.bmi(latestWeight, heightInches);
            bmi.setValue(new Metric(value, HealthMetrics.bmiCategoryRes(value)));
        }
    }

    /** Ratio from the most recent measurement, labeled for the user's sex. */
    private Metric waistToHipFor(List<MeasurementEntry> list) {
        if (list.isEmpty()) {
            return new Metric(null, R.string.whr_needs_measurement);
        }
        MeasurementEntry latest = list.get(0);
        double ratio = HealthMetrics.waistToHipRatio(latest.getWaistInches(), latest.getHipInches());
        if (ratio <= 0) {
            return new Metric(null, R.string.whr_needs_measurement);
        }
        return new Metric(ratio, HealthMetrics.whrCategoryRes(ratio, sex));
    }
}
