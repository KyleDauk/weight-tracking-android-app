/*
 * File:     ReportViewModel.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases)
 * Purpose:  Screen state for the Progress Report: the selected period and
 *           the SQL-computed summary rows.
 */
package com.example.weighttracking.viewmodel;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.example.weighttracking.R;
import com.example.weighttracking.data.ProgressReport;
import com.example.weighttracking.data.TrackerRepository;

public class ReportViewModel extends ViewModel {

    private final TrackerRepository repository;
    private final long userId;

    private final MutableLiveData<ProgressReport.Period> period =
            new MutableLiveData<>(ProgressReport.Period.WEEKLY);
    private final MutableLiveData<ProgressReport> report = new MutableLiveData<>();
    private final MutableLiveData<Event<Integer>> failure = new MutableLiveData<>();

    public ReportViewModel(TrackerRepository repository, long userId) {
        this.repository = repository;
        this.userId = userId;
    }

    public LiveData<ProgressReport.Period> getPeriod() {
        return period;
    }

    /** The report for the selected period; null until the first load. */
    public LiveData<ProgressReport> getReport() {
        return report;
    }

    public LiveData<Event<Integer>> getFailure() {
        return failure;
    }

    /** Loads once; a rotation keeps the report already held. */
    public void load() {
        if (report.getValue() == null) {
            fetch(period.getValue());
        }
    }

    public void select(ProgressReport.Period selected) {
        if (selected == period.getValue() && report.getValue() != null) {
            return;
        }
        period.setValue(selected);
        fetch(selected);
    }

    private void fetch(ProgressReport.Period requested) {
        repository.loadReport(userId, requested, result -> {
            if (!result.isSuccess()) {
                failure.setValue(new Event<>(R.string.error_load_failed));
            } else if (requested == period.getValue()) {
                // Ignore a slower answer for a period the user already left.
                report.setValue(result.getValue());
            }
        });
    }
}
