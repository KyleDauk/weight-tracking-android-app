/*
 * File:     GoalWeightActivity.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  2.0 (Enhancement One: software design and engineering).
 *           Version 1.0 written for CS 360, Mobile Architecture and
 *           Programming (August 2026).
 * Purpose:  Set the goal weight (view layer only).
 */
package com.example.weighttracking;

import android.os.Bundle;
import android.widget.TextView;
import android.widget.Toast;

import com.example.weighttracking.viewmodel.GoalWeightViewModel;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.Locale;

/**
 * Set the goal weight the app measures against. The stored goal is shown
 * above the input so it is clear what is being replaced. Validation and
 * storage moved to GoalWeightViewModel.
 */
public class GoalWeightActivity extends SecureActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!ensureSignedIn()) {
            return;
        }
        setContentView(R.layout.activity_goal_weight);
        GoalWeightViewModel viewModel = viewModel(GoalWeightViewModel.class);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        TextView textCurrentGoal = findViewById(R.id.textCurrentGoal);
        TextInputEditText editGoal = findViewById(R.id.editGoalWeight);
        TextInputLayout layoutGoal = (TextInputLayout) editGoal.getParent().getParent();
        MaterialButton buttonSaveGoal = findViewById(R.id.buttonSaveGoal);

        buttonSaveGoal.setOnClickListener(v -> viewModel.save(
                editGoal.getText() == null ? "" : editGoal.getText().toString()));

        // Null means no goal yet, so the card keeps its XML default text.
        viewModel.getCurrentGoal().observe(this, goal -> {
            if (goal != null) {
                textCurrentGoal.setText(String.format(Locale.US, "%.1f", goal));
            }
        });
        viewModel.getGoalError().observe(this, res ->
                layoutGoal.setError(res == null ? null : getString(res)));
        viewModel.getFailure().observe(this, event -> {
            Integer res = event == null ? null : event.getIfNotHandled();
            if (res != null) {
                Toast.makeText(this, res, Toast.LENGTH_LONG).show();
            }
        });
        viewModel.getSaved().observe(this, event -> {
            if (event != null && event.getIfNotHandled() != null) {
                Toast.makeText(this, R.string.toast_goal_saved, Toast.LENGTH_SHORT).show();
                finish();
            }
        });

        viewModel.load();
    }
}
