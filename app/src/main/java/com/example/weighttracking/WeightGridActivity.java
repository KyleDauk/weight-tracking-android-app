/*
 * File:     WeightGridActivity.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases).
 *           Earlier: 3.0 (Enhancement Two), 2.0 (Enhancement One), and 1.0
 *           (CS 360, Mobile Architecture and Programming, August 2026).
 * Purpose:  Main screen: date-ordered weight grid, goal card, and trend
 *           card with date ranges (view layer only).
 */
package com.example.weighttracking;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.weighttracking.data.Dashboard;
import com.example.weighttracking.data.WeightEntry;
import com.example.weighttracking.domain.DateFormats;
import com.example.weighttracking.domain.GoalSummary;
import com.example.weighttracking.domain.analytics.TrendReport;
import com.example.weighttracking.viewmodel.WeightGridViewModel;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.snackbar.Snackbar;

import java.util.Locale;

/**
 * The hub screen: every recorded weight beside its date, with the goal and
 * trend cards above it.
 *
 * Version 2.0 moved all data access and the goal arithmetic into
 * WeightGridViewModel. Version 3.0 shows rows in date order (not insertion
 * order), adds the trend card and the 7, 30, 90-day and All range buttons,
 * and hands each new list to a DiffUtil-backed ListAdapter so only changed
 * rows are redrawn.
 */
public class WeightGridActivity extends SecureActivity
        implements WeightAdapter.OnDeleteClickListener, WeightAdapter.OnRowClickListener {

    private WeightGridViewModel viewModel;

    private WeightAdapter adapter;
    private RecyclerView recycler;
    private View layoutEmptyState;
    private TextView textEmptyTitle;
    private TextView textEmptyBody;
    private TextView textLatestWeight;
    private TextView textGoalWeight;
    private TextView textGoalStatus;
    private TextView textMovingAverage;
    private TextView textWeeklyRate;
    private TextView textProjection;
    private MaterialButtonToggleGroup groupRange;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!ensureSignedIn()) {
            return;
        }
        setContentView(R.layout.activity_weight_grid);
        viewModel = viewModel(WeightGridViewModel.class);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == R.id.action_goal_weight) {
                startActivity(new Intent(this, GoalWeightActivity.class));
                return true;
            } else if (id == R.id.action_measurements) {
                startActivity(new Intent(this, MeasurementsActivity.class));
                return true;
            } else if (id == R.id.action_profile) {
                startActivity(new Intent(this, ProfileActivity.class));
                return true;
            } else if (id == R.id.action_notifications) {
                startActivity(new Intent(this, NotificationSettingsActivity.class));
                return true;
            } else if (id == R.id.action_report) {
                startActivity(new Intent(this, ReportActivity.class));
                return true;
            } else if (id == R.id.action_data) {
                startActivity(new Intent(this, DataActivity.class));
                return true;
            } else if (id == R.id.action_log_out) {
                logOut();
                return true;
            }
            return false;
        });

        layoutEmptyState = findViewById(R.id.layoutEmptyState);
        textEmptyTitle = findViewById(R.id.textEmptyTitle);
        textEmptyBody = findViewById(R.id.textEmptyBody);
        textLatestWeight = findViewById(R.id.textLatestWeight);
        textGoalWeight = findViewById(R.id.textGoalWeight);
        textGoalStatus = findViewById(R.id.textGoalStatus);
        textMovingAverage = findViewById(R.id.textMovingAverage);
        textWeeklyRate = findViewById(R.id.textWeeklyRate);
        textProjection = findViewById(R.id.textProjection);
        groupRange = findViewById(R.id.groupRange);

        recycler = findViewById(R.id.recyclerWeights);
        recycler.setLayoutManager(new LinearLayoutManager(this));
        adapter = new WeightAdapter(this, this);
        recycler.setAdapter(adapter);

        findViewById(R.id.fabAddWeight).setOnClickListener(v ->
                startActivity(new Intent(this, AddWeightActivity.class)));

        MaterialButton buttonSetGoal = findViewById(R.id.buttonSetGoal);
        buttonSetGoal.setOnClickListener(v ->
                startActivity(new Intent(this, GoalWeightActivity.class)));

        groupRange.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (isChecked) {
                viewModel.selectRange(rangeForButton(checkedId));
            }
        });

        observeViewModel();
    }

    private void observeViewModel() {
        viewModel.getRange().observe(this, days -> {
            int button = buttonForRange(days == null ? WeightGridViewModel.RANGE_ALL : days);
            if (groupRange.getCheckedButtonId() != button) {
                groupRange.check(button);
            }
        });

        viewModel.getDashboard().observe(this, this::showDashboard);

        viewModel.getMessage().observe(this, event -> {
            Integer res = event == null ? null : event.getIfNotHandled();
            if (res != null) {
                Snackbar.make(recycler, res, Snackbar.LENGTH_SHORT).show();
            }
        });
    }

    /** Re-reads data whenever the screen returns, so edits made elsewhere appear. */
    @Override
    protected void onResume() {
        super.onResume();
        if (!isFinishing() && viewModel != null) {
            viewModel.refresh();
        }
    }

    private void showDashboard(Dashboard d) {
        // ListAdapter diffs this list against the current one off the main
        // thread and redraws only the rows that changed.
        adapter.submitList(d.rows);

        boolean empty = d.rows.isEmpty();
        layoutEmptyState.setVisibility(empty ? View.VISIBLE : View.GONE);
        recycler.setVisibility(empty ? View.GONE : View.VISIBLE);
        boolean noDataAtAll = d.totalEntries == 0;
        textEmptyTitle.setText(noDataAtAll ? R.string.empty_grid_title : R.string.empty_range_title);
        textEmptyBody.setText(noDataAtAll ? R.string.empty_grid_body : R.string.empty_range_body);

        showSummary(d.summary);
        showTrend(d.trend);
    }

    /** Renders the goal card. */
    private void showSummary(GoalSummary summary) {
        textLatestWeight.setText(summary.latest == null
                ? getString(R.string.placeholder_dash)
                : String.format(Locale.US, "%.1f", summary.latest));

        textGoalWeight.setText(summary.goal == null
                ? getString(R.string.goal_card_none)
                : String.format(Locale.US, "%.1f", summary.goal));

        switch (summary.status) {
            case REACHED:
                textGoalStatus.setText(R.string.goal_reached);
                textGoalStatus.setTextColor(ContextCompat.getColor(this, R.color.status_success));
                break;
            case REMAINING:
                textGoalStatus.setText(getString(R.string.goal_remaining,
                        String.format(Locale.US, "%.1f", summary.remaining)));
                textGoalStatus.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
                break;
            default:
                textGoalStatus.setText("");
                break;
        }
    }

    /** Renders the trend card from TrendAnalyzer's report. */
    private void showTrend(TrendReport trend) {
        textMovingAverage.setText(trend.movingAverage == null
                ? getString(R.string.trend_average_none)
                : getString(R.string.trend_average,
                        String.format(Locale.US, "%.1f", trend.movingAverage)));

        textWeeklyRate.setText(trend.weeklyRate == null
                ? getString(R.string.trend_rate_none)
                : getString(R.string.trend_rate,
                        String.format(Locale.US, "%+.1f", trend.weeklyRate)));

        switch (trend.status) {
            case ON_TRACK:
                textProjection.setText(getString(R.string.trend_projected,
                        DateFormats.format(trend.projectedGoalDate)));
                break;
            case NO_GOAL:
                textProjection.setText(R.string.trend_no_goal);
                break;
            case GOAL_REACHED:
                textProjection.setText(R.string.trend_goal_reached);
                break;
            case FLAT:
                textProjection.setText(R.string.trend_flat);
                break;
            case MOVING_AWAY:
                textProjection.setText(R.string.trend_moving_away);
                break;
            case BEYOND_HORIZON:
                textProjection.setText(R.string.trend_beyond);
                break;
            default:
                textProjection.setText(R.string.trend_not_enough);
                break;
        }
    }

    private static int rangeForButton(int buttonId) {
        if (buttonId == R.id.buttonRange7) {
            return WeightGridViewModel.RANGE_7;
        } else if (buttonId == R.id.buttonRange30) {
            return WeightGridViewModel.RANGE_30;
        } else if (buttonId == R.id.buttonRange90) {
            return WeightGridViewModel.RANGE_90;
        }
        return WeightGridViewModel.RANGE_ALL;
    }

    private static int buttonForRange(int days) {
        switch (days) {
            case WeightGridViewModel.RANGE_7:
                return R.id.buttonRange7;
            case WeightGridViewModel.RANGE_30:
                return R.id.buttonRange30;
            case WeightGridViewModel.RANGE_90:
                return R.id.buttonRange90;
            default:
                return R.id.buttonRangeAll;
        }
    }

    @Override
    public void onDeleteClick(WeightEntry entry, int position) {
        viewModel.delete(entry);
    }

    /** Opens the tapped row in AddWeightActivity's edit mode. */
    @Override
    public void onRowClick(WeightEntry entry) {
        Intent intent = new Intent(this, AddWeightActivity.class);
        intent.putExtra(Extras.ENTRY_ID, entry.getId());
        intent.putExtra(Extras.ENTRY_DATE, entry.getEntryDate());
        intent.putExtra(Extras.ENTRY_VALUE, entry.getWeightValue());
        startActivity(intent);
    }
}
