/*
 * File:     GoalWeightViewModel.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  2.0 (Enhancement One: software design and engineering)
 * Purpose:  Loads and saves the user's goal weight.
 */
package com.example.weighttracking.viewmodel;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.example.weighttracking.R;
import com.example.weighttracking.data.TrackerRepository;
import com.example.weighttracking.domain.InputValidator;

/**
 * Goal weight screen logic. The goal uses the same 50 to 1,000 lb rule as a
 * weight entry, so a goal can never be set that no entry could reach.
 */
public class GoalWeightViewModel extends ViewModel {

    private final TrackerRepository repository;
    private final long userId;

    private final MutableLiveData<Double> currentGoal = new MutableLiveData<>();
    private final MutableLiveData<Integer> goalError = new MutableLiveData<>(null);
    private final MutableLiveData<Event<Boolean>> saved = new MutableLiveData<>();
    private final MutableLiveData<Event<Integer>> failure = new MutableLiveData<>();
    private boolean loaded;

    public GoalWeightViewModel(TrackerRepository repository, long userId) {
        this.repository = repository;
        this.userId = userId;
    }

    /** The stored goal, or null when none is set. */
    public LiveData<Double> getCurrentGoal() {
        return currentGoal;
    }

    public LiveData<Integer> getGoalError() {
        return goalError;
    }

    public LiveData<Event<Boolean>> getSaved() {
        return saved;
    }

    public LiveData<Event<Integer>> getFailure() {
        return failure;
    }

    /** Loads once; a rotation reuses the value already held. */
    public void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        repository.loadGoal(userId, result -> {
            if (result.isSuccess()) {
                currentGoal.setValue(result.getValue());
            } else {
                failure.setValue(new Event<>(R.string.error_load_failed));
            }
        });
    }

    public void save(String goalText) {
        InputValidator.NumberResult goal = InputValidator.parseWeight(goalText);
        goalError.setValue(ErrorMessages.forProblem(goal.getProblem()));
        if (!goal.isValid()) {
            return;
        }
        repository.saveGoal(userId, goal.getValue(), result -> {
            if (result.isSuccess()) {
                currentGoal.setValue(goal.getValue());
                saved.setValue(new Event<>(true));
            } else {
                failure.setValue(new Event<>(R.string.error_save_failed));
            }
        });
    }
}
