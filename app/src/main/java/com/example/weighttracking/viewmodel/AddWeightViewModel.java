/*
 * File:     AddWeightViewModel.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  2.0 (Enhancement One: software design and engineering)
 * Purpose:  Validation, save, delete, and goal check for the add and edit
 *           weight screen.
 */
package com.example.weighttracking.viewmodel;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.example.weighttracking.R;
import com.example.weighttracking.data.TrackerRepository;
import com.example.weighttracking.domain.Clock;
import com.example.weighttracking.domain.DateFormats;
import com.example.weighttracking.domain.GoalSummary;
import com.example.weighttracking.domain.InputValidator;

import java.util.Calendar;

/**
 * Saves a new or edited weight.
 *
 * Fixes from the code review:
 *   - Values are range-checked (50 to 1,000 lb) and future dates are
 *     rejected, using the shared InputValidator.
 *   - Version 1.0 ignored the result of the database write and always said
 *     "Weight saved". Now a failed write shows an error and keeps the
 *     screen open so nothing the user typed is lost.
 *   - The goal comparison uses GoalSummary.isGoalReached, the same rule
 *     the goal card uses, so the two can never disagree.
 */
public class AddWeightViewModel extends ViewModel {

    /** What happened after a successful action. */
    public enum Outcome {
        SAVED,
        GOAL_REACHED,
        DELETED
    }

    /** entryId value meaning "adding a new entry". */
    public static final long NEW_ENTRY = -1;

    private final TrackerRepository repository;
    private final long userId;
    private final Clock clock;

    private final MutableLiveData<Integer> weightError = new MutableLiveData<>(null);
    private final MutableLiveData<Integer> dateError = new MutableLiveData<>(null);
    private final MutableLiveData<Boolean> working = new MutableLiveData<>(false);
    private final MutableLiveData<Event<Outcome>> outcome = new MutableLiveData<>();
    private final MutableLiveData<Event<Integer>> failure = new MutableLiveData<>();

    public AddWeightViewModel(TrackerRepository repository, long userId, Clock clock) {
        this.repository = repository;
        this.userId = userId;
        this.clock = clock;
    }

    /** Message for the weight field, or null. */
    public LiveData<Integer> getWeightError() {
        return weightError;
    }

    /** Message for the date field, or null. */
    public LiveData<Integer> getDateError() {
        return dateError;
    }

    /** True while a write is in progress; the Save button is disabled. */
    public LiveData<Boolean> isWorking() {
        return working;
    }

    /** Fires once when a save or delete succeeds. */
    public LiveData<Event<Outcome>> getOutcome() {
        return outcome;
    }

    /** Fires once with an error message when a write fails. */
    public LiveData<Event<Integer>> getFailure() {
        return failure;
    }

    /**
     * Validates and saves.
     *
     * @param entryId    {@link #NEW_ENTRY} to add, otherwise the row to update
     * @param weightText the text in the weight field
     * @param date       the date chosen in the picker
     */
    public void save(long entryId, String weightText, Calendar date) {
        if (Boolean.TRUE.equals(working.getValue())) {
            return;
        }

        InputValidator.NumberResult weight = InputValidator.parseWeight(weightText);
        weightError.setValue(ErrorMessages.forProblem(weight.getProblem()));

        Calendar today = Calendar.getInstance();
        today.setTimeInMillis(clock.nowMillis());
        InputValidator.Problem dateProblem = InputValidator.checkNotInFuture(date, today);
        dateError.setValue(ErrorMessages.forProblem(dateProblem));

        if (!weight.isValid() || dateProblem != InputValidator.Problem.NONE) {
            return;
        }

        working.setValue(true);
        double value = weight.getValue();
        String dateText = DateFormats.format(date.getTime());

        if (entryId == NEW_ENTRY) {
            repository.addWeight(userId, dateText, value,
                    result -> afterWrite(result.isSuccess(), value));
        } else {
            repository.updateWeight(userId, entryId, dateText, value,
                    result -> afterWrite(result.isSuccess(), value));
        }
    }

    /** Deletes the entry being edited. */
    public void delete(long entryId) {
        if (entryId == NEW_ENTRY || Boolean.TRUE.equals(working.getValue())) {
            return;
        }
        working.setValue(true);
        repository.deleteWeight(userId, entryId, result -> {
            working.setValue(false);
            if (result.isSuccess()) {
                outcome.setValue(new Event<>(Outcome.DELETED));
            } else {
                failure.setValue(new Event<>(R.string.error_delete_failed));
            }
        });
    }

    private void afterWrite(boolean saved, double value) {
        if (!saved) {
            working.setValue(false);
            failure.setValue(new Event<>(R.string.error_save_failed));
            return;
        }
        // The save succeeded; a goal that cannot be read is treated as "no
        // goal" rather than turning a successful save into an error.
        repository.loadGoal(userId, goal -> {
            working.setValue(false);
            Double goalValue = goal.isSuccess() ? goal.getValue() : null;
            outcome.setValue(new Event<>(GoalSummary.isGoalReached(value, goalValue)
                    ? Outcome.GOAL_REACHED : Outcome.SAVED));
        });
    }
}
