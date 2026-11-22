package com.example.weighttracking;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.snackbar.Snackbar;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The hub screen: every recorded weight beside the date it was entered,
 * with the goal summary above it.
 *
 * Satisfies the Database criterion: a labeled grid backed by SQLite, a
 * control to add rows, and a delete control on each row. All reads and
 * writes go through DatabaseHelper, scoped to the signed-in user's id
 * (Extras.USER_ID), which every activity launched from here also receives
 * so the whole app stays scoped to one user's data.
 */
public class WeightGridActivity extends AppCompatActivity
        implements WeightAdapter.OnDeleteClickListener, WeightAdapter.OnRowClickListener {

    private DatabaseHelper dbHelper;
    private long userId;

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
        setContentView(R.layout.activity_weight_grid);

        dbHelper = new DatabaseHelper(this);
        userId = getIntent().getLongExtra(Extras.USER_ID, -1);
        if (userId == -1) {
            // Reachable only via a broken deep link, since every normal path
            // here comes through LoginActivity with a valid id attached.
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == R.id.action_goal_weight) {
                startActivity(withUser(new Intent(this, GoalWeightActivity.class)));
                return true;
            } else if (id == R.id.action_measurements) {
                startActivity(withUser(new Intent(this, MeasurementsActivity.class)));
                return true;
            } else if (id == R.id.action_profile) {
                startActivity(withUser(new Intent(this, ProfileActivity.class)));
                return true;
            } else if (id == R.id.action_notifications) {
                startActivity(withUser(new Intent(this, SmsPermissionActivity.class)));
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
                startActivity(withUser(new Intent(this, AddWeightActivity.class))));

        MaterialButton buttonSetGoal = findViewById(R.id.buttonSetGoal);
        buttonSetGoal.setOnClickListener(v ->
                startActivity(withUser(new Intent(this, GoalWeightActivity.class))));
    }

    /** Attaches the signed-in user's id so the destination activity reads
     *  and writes the same person's data. */
    private Intent withUser(Intent intent) {
        intent.putExtra(Extras.USER_ID, userId);
        return intent;
    }

    /**
     * Re-reads the database every time the screen returns to the
     * foreground, so a weight added or a goal changed on another screen
     * appears here without a manual refresh.
     */
    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        entries.clear();
        entries.addAll(dbHelper.getAllWeights(userId));
        adapter.notifyDataSetChanged();
        updateSummary();
        updateEmptyState();
    }

    /**
     * Fills the goal card. The remaining-to-goal line is the one number all
     * three user types in the proposal check first, so it sits at the top of
     * the screen rather than behind a tap.
     */
    private void updateSummary() {
        double goal = dbHelper.getGoal(userId);

        if (entries.isEmpty()) {
            textLatestWeight.setText(R.string.placeholder_dash);
        } else {
            double latest = entries.get(0).getWeightValue();
            textLatestWeight.setText(String.format(Locale.US, "%.1f", latest));
        }

        if (goal < 0) {
            // No goal saved yet: nothing to compare the latest weight against.
            textGoalWeight.setText(R.string.goal_card_none);
            textGoalStatus.setText("");
            return;
        }

        textGoalWeight.setText(String.format(Locale.US, "%.1f", goal));

        if (entries.isEmpty()) {
            textGoalStatus.setText("");
            return;
        }

        double latest = entries.get(0).getWeightValue();
        if (latest <= goal) {
            textGoalStatus.setText(R.string.goal_reached);
            textGoalStatus.setTextColor(ContextCompat.getColor(this, R.color.status_success));
        } else {
            String remaining = String.format(Locale.US, "%.1f", latest - goal);
            textGoalStatus.setText(getString(R.string.goal_remaining, remaining));
            textGoalStatus.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
        }
    }

    private void updateEmptyState() {
        boolean empty = entries.isEmpty();
        layoutEmptyState.setVisibility(empty ? View.VISIBLE : View.GONE);
        recycler.setVisibility(empty ? View.GONE : View.VISIBLE);
    }

    /**
     * Row delete. Removes from the database, then rebuilds the list so the
     * Change column recalculates against the rows that remain.
     */
    @Override
    public void onDeleteClick(WeightEntry entry, int position) {
        dbHelper.deleteWeight(entry.getId());
        refresh();
        Snackbar.make(recycler, getString(R.string.entry_deleted), Snackbar.LENGTH_SHORT).show();
    }

    /** Opens the tapped row in AddWeightActivity's edit mode. */
    @Override
    public void onRowClick(WeightEntry entry) {
        Intent intent = withUser(new Intent(this, AddWeightActivity.class));
        intent.putExtra(Extras.ENTRY_ID, entry.getId());
        intent.putExtra(Extras.ENTRY_DATE, entry.getEntryDate());
        intent.putExtra(Extras.ENTRY_VALUE, entry.getWeightValue());
        startActivity(intent);
    }
}
