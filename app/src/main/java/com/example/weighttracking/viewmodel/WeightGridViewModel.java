/*
 * File:     WeightGridViewModel.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  2.0 (Enhancement One: software design and engineering)
 * Purpose:  State and actions for the main weight list and goal card.
 */
package com.example.weighttracking.viewmodel;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.example.weighttracking.R;
import com.example.weighttracking.data.TrackerRepository;
import com.example.weighttracking.data.WeightEntry;
import com.example.weighttracking.domain.GoalSummary;

import java.util.Collections;
import java.util.List;

/**
 * Loads the weight history and goal for the signed-in user and handles row
 * deletes. WeightGridActivity only observes the LiveData values below and
 * forwards taps; it no longer touches the database.
 *
 * Because a ViewModel survives screen rotation, the loaded list is kept
 * across a rotation instead of being re-read from the database each time.
 */
public class WeightGridViewModel extends ViewModel {

    private final TrackerRepository repository;
    private final long userId;

    private final MutableLiveData<List<WeightEntry>> entries = new MutableLiveData<>();
    private final MutableLiveData<GoalSummary> summary = new MutableLiveData<>();
    private final MutableLiveData<Event<Integer>> message = new MutableLiveData<>();

    public WeightGridViewModel(TrackerRepository repository, long userId) {
        this.repository = repository;
        this.userId = userId;
    }

    /** Weight entries, most recent first. */
    public LiveData<List<WeightEntry>> getEntries() {
        return entries;
    }

    /** The goal card's content. */
    public LiveData<GoalSummary> getSummary() {
        return summary;
    }

    /** One-time messages for a snackbar, as string resource ids. */
    public LiveData<Event<Integer>> getMessage() {
        return message;
    }

    /**
     * Reloads entries, then the goal. Called when the screen returns to the
     * foreground so changes made on other screens appear.
     */
    public void refresh() {
        repository.loadWeights(userId, weights -> {
            if (!weights.isSuccess()) {
                message.setValue(new Event<>(R.string.error_load_failed));
                return;
            }
            List<WeightEntry> list = weights.getValue() == null
                    ? Collections.emptyList() : weights.getValue();
            entries.setValue(list);

            repository.loadGoal(userId, goal -> {
                // If only the goal fails to load, still show the weights.
                Double goalValue = goal.isSuccess() ? goal.getValue() : null;
                summary.setValue(GoalSummary.from(list, goalValue));
            });
        });
    }

    /** Deletes one entry, then reloads so the Change column is recalculated. */
    public void delete(WeightEntry entry) {
        repository.deleteWeight(userId, entry.getId(), result -> {
            if (result.isSuccess()) {
                message.setValue(new Event<>(R.string.entry_deleted));
                refresh();
            } else {
                message.setValue(new Event<>(R.string.error_delete_failed));
            }
        });
    }
}
