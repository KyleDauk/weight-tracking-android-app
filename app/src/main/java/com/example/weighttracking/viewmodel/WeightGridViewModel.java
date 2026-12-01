/*
 * File:     WeightGridViewModel.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  3.0 (Enhancement Two: algorithms and data structures).
 *           Version 2.0 added this class in Enhancement One.
 * Purpose:  State and actions for the main screen: the date-ordered weight
 *           grid, the selected date range, the goal card, and the trend card.
 */
package com.example.weighttracking.viewmodel;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.example.weighttracking.R;
import com.example.weighttracking.data.Dashboard;
import com.example.weighttracking.data.TrackerRepository;
import com.example.weighttracking.data.WeightEntry;
import com.example.weighttracking.domain.Clock;
import com.example.weighttracking.domain.DateFormats;

/**
 * Loads the main screen in a single repository call and handles deletes.
 *
 * Version 3.0 adds date ranges (7, 30, 90 days, or all). The range is
 * answered by WeightHistory.between, a red-black tree range query costing
 * O(log n + k) for k entries in the range, instead of filtering a full
 * list in O(n). The selected range survives rotation because it lives
 * here rather than in the Activity.
 */
public class WeightGridViewModel extends ViewModel {

    /** The ranges offered on screen, in days; 0 means all history. */
    public static final int RANGE_7 = 7;
    public static final int RANGE_30 = 30;
    public static final int RANGE_90 = 90;
    public static final int RANGE_ALL = 0;

    private final TrackerRepository repository;
    private final long userId;
    private final Clock clock;

    private final MutableLiveData<Dashboard> dashboard = new MutableLiveData<>();
    private final MutableLiveData<Integer> range = new MutableLiveData<>(RANGE_ALL);
    private final MutableLiveData<Event<Integer>> message = new MutableLiveData<>();

    /** Increases with every request so a slow, older result cannot
     *  overwrite a newer one when the user switches ranges quickly. */
    private int requestCounter;

    public WeightGridViewModel(TrackerRepository repository, long userId, Clock clock) {
        this.repository = repository;
        this.userId = userId;
        this.clock = clock;
    }

    /** Rows, goal card, and trend card for the selected range. */
    public LiveData<Dashboard> getDashboard() {
        return dashboard;
    }

    /** The selected range in days (0 = all). */
    public LiveData<Integer> getRange() {
        return range;
    }

    /** One-time messages for a snackbar, as string resource ids. */
    public LiveData<Event<Integer>> getMessage() {
        return message;
    }

    /** Changes the range and reloads; ignored if it is already selected. */
    public void selectRange(int days) {
        Integer current = range.getValue();
        if (current != null && current == days) {
            return;
        }
        range.setValue(days);
        refresh();
    }

    /**
     * Reloads the screen. Called whenever the screen returns to the
     * foreground. After the first load this is answered from the
     * repository's in-memory tree without a database query.
     */
    public void refresh() {
        final int request = ++requestCounter;
        Integer days = range.getValue();
        repository.loadDashboard(userId, DateFormats.today(clock),
                days == null ? RANGE_ALL : days, result -> {
                    if (request != requestCounter) {
                        return; // a newer request is on its way
                    }
                    if (result.isSuccess()) {
                        dashboard.setValue(result.getValue());
                    } else {
                        message.setValue(new Event<>(R.string.error_load_failed));
                    }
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
