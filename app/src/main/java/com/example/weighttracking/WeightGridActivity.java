/*
 * File:     WeightGridActivity.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  2.0 (Enhancement One: software design and engineering).
 *           Version 1.0 written for CS 360, Mobile Architecture and
 *           Programming (August 2026).
 * Purpose:  Main screen: weight history grid and goal card (view layer only).
 */
package com.example.weighttracking;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.weighttracking.data.WeightEntry;
import com.example.weighttracking.domain.GoalSummary;
import com.example.weighttracking.viewmodel.WeightGridViewModel;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.snackbar.Snackbar;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The hub screen: every recorded weight beside its date, with the goal
 * summary above it.
 *
 * Version 2.0 moves all data access and the goal arithmetic into
 * WeightGridViewModel. This class now only binds LiveData to views and
 * forwards taps. The toolbar menu gains Log out, and Text notifications
 * became Notifications.
 */
public class WeightGridActivity extends SecureActivity
        implements WeightAdapter.OnDeleteClickListener, WeightAdapter.OnRowClickListener {

    private WeightGridViewModel viewModel;

    private final List<WeightEntry> entries = new ArrayList<>();
    private WeightAdapter adapter;
    private RecyclerView recycler;
    private View layoutEmptyState;
    private TextView textLatestWeight;
    private TextView textGoalWeight;
    private TextView textGoalStatus;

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
            } else if (id == R.id.action_log_out) {
                logOut();
                return true;
            }
            return false;
        });

        layoutEmptyState = findViewById(R.id.layoutEmptyState);
        textLatestWeight = findViewById(R.id.textLatestWeight);
        textGoalWeight = findViewById(R.id.textGoalWeight);
        textGoalStatus = findViewById(R.id.textGoalStatus);

        recycler = findViewById(R.id.recyclerWeights);
        recycler.setLayoutManager(new LinearLayoutManager(this));
        adapter = new WeightAdapter(entries, this, this);
        recycler.setAdapter(adapter);

        findViewById(R.id.fabAddWeight).setOnClickListener(v ->
                startActivity(new Intent(this, AddWeightActivity.class)));

        MaterialButton buttonSetGoal = findViewById(R.id.buttonSetGoal);
        buttonSetGoal.setOnClickListener(v ->
                startActivity(new Intent(this, GoalWeightActivity.class)));

        observeViewModel();
    }

    private void observeViewModel() {
        viewModel.getEntries().observe(this, list -> {
            entries.clear();
            entries.addAll(list);
            // Replaced by DiffUtil-based updates in Enhancement Two.
            adapter.notifyDataSetChanged();
            boolean empty = list.isEmpty();
            layoutEmptyState.setVisibility(empty ? View.VISIBLE : View.GONE);
            recycler.setVisibility(empty ? View.GONE : View.VISIBLE);
        });

        viewModel.getSummary().observe(this, this::showSummary);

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

    /** Renders the goal card from the ViewModel's computed summary. */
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
