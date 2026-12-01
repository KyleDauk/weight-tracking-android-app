/*
 * File:     AddWeightActivity.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  3.0 (Enhancement Two: algorithms and data structures).
 *           Version 2.0 (Enhancement One) and version 1.0 (CS 360, Mobile
 *           Architecture and Programming, August 2026).
 * Purpose:  Add, edit, or delete one weight entry (view layer only).
 *           Version 3.0 adds the confirmation dialog for unusual values.
 */
package com.example.weighttracking;

import android.app.DatePickerDialog;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import com.example.weighttracking.domain.DateFormats;
import com.example.weighttracking.notify.GoalNotifier;
import com.example.weighttracking.viewmodel.AddWeightViewModel;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * Add a new weight reading, or edit or delete an existing one.
 *
 * The screen is in edit mode when the Intent carries Extras.ENTRY_ID.
 * Validation, saving, and the goal check moved to AddWeightViewModel.
 * When a save reaches the goal, this screen asks GoalNotifier to post a
 * local notification (version 1.0 sent an SMS from here).
 */
public class AddWeightActivity extends SecureActivity {

    private static final String STATE_DATE = "selected_date_millis";

    private AddWeightViewModel viewModel;

    /** {@link AddWeightViewModel#NEW_ENTRY} in add mode; otherwise the row being edited. */
    private long entryId = AddWeightViewModel.NEW_ENTRY;

    private final Calendar selectedDate = Calendar.getInstance();
    private MaterialToolbar toolbar;
    private TextInputEditText editWeight;
    private TextInputEditText editDate;
    private TextInputLayout layoutWeight;
    private TextInputLayout layoutDate;
    private MaterialButton buttonSave;
    private MaterialButton buttonDelete;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!ensureSignedIn()) {
            return;
        }
        setContentView(R.layout.activity_add_weight);
        viewModel = viewModel(AddWeightViewModel.class);

        toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        editWeight = findViewById(R.id.editWeight);
        editDate = findViewById(R.id.editDate);
        layoutWeight = (TextInputLayout) editWeight.getParent().getParent();
        layoutDate = (TextInputLayout) editDate.getParent().getParent();

        buttonSave = findViewById(R.id.buttonSaveWeight);
        buttonDelete = findViewById(R.id.buttonDeleteEntry);

        buttonSave.setOnClickListener(v -> viewModel.save(entryId, text(editWeight), selectedDate));
        buttonDelete.setOnClickListener(v -> viewModel.delete(entryId));
        editDate.setOnClickListener(v -> openDatePicker());

        loadEditModeIfPresent(savedInstanceState == null);
        if (savedInstanceState != null) {
            selectedDate.setTimeInMillis(savedInstanceState.getLong(STATE_DATE,
                    selectedDate.getTimeInMillis()));
        }
        showSelectedDate();
        observeViewModel();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putLong(STATE_DATE, selectedDate.getTimeInMillis());
    }

    private void observeViewModel() {
        viewModel.getWeightError().observe(this, res ->
                layoutWeight.setError(res == null ? null : getString(res)));
        viewModel.getDateError().observe(this, res ->
                layoutDate.setError(res == null ? null : getString(res)));
        viewModel.isWorking().observe(this, busy -> {
            boolean enabled = !Boolean.TRUE.equals(busy);
            buttonSave.setEnabled(enabled);
            buttonDelete.setEnabled(enabled);
        });

        viewModel.getFailure().observe(this, event -> {
            Integer res = event == null ? null : event.getIfNotHandled();
            if (res != null) {
                // Stay on the screen so the user can retry without retyping.
                Toast.makeText(this, res, Toast.LENGTH_LONG).show();
            }
        });

        // Version 3.0: a value far from recent history is confirmed, not
        // silently saved. "Edit" leaves the field focused for correction.
        viewModel.getConfirmUnusualValue().observe(this, event -> {
            Double value = event == null ? null : event.getIfNotHandled();
            if (value == null) {
                return;
            }
            new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.confirm_unusual_title)
                    .setMessage(getString(R.string.confirm_unusual_body,
                            String.format(Locale.US, "%.1f", value)))
                    .setPositiveButton(R.string.confirm_unusual_save, (d, which) ->
                            viewModel.save(entryId, text(editWeight), selectedDate, true))
                    .setNegativeButton(R.string.confirm_unusual_edit, (d, which) ->
                            editWeight.requestFocus())
                    .show();
        });

        viewModel.getOutcome().observe(this, event -> {
            AddWeightViewModel.Outcome outcome = event == null ? null : event.getIfNotHandled();
            if (outcome == null) {
                return;
            }
            switch (outcome) {
                case GOAL_REACHED:
                    boolean notified = GoalNotifier.notifyGoalReached(this);
                    Toast.makeText(this, notified
                                    ? R.string.toast_goal_reached_notified
                                    : R.string.toast_goal_reached,
                            Toast.LENGTH_LONG).show();
                    break;
                case DELETED:
                    Toast.makeText(this, R.string.entry_deleted, Toast.LENGTH_SHORT).show();
                    break;
                default:
                    Toast.makeText(this, R.string.toast_weight_saved, Toast.LENGTH_SHORT).show();
                    break;
            }
            finish();
        });
    }

    /**
     * Edit mode prefills the form and shows Delete; add mode hides Delete.
     *
     * @param prefill false after a rotation, when the fields already hold
     *                whatever the user has typed since
     */
    private void loadEditModeIfPresent(boolean prefill) {
        entryId = getIntent().getLongExtra(Extras.ENTRY_ID, AddWeightViewModel.NEW_ENTRY);
        boolean editing = entryId != AddWeightViewModel.NEW_ENTRY;
        buttonDelete.setVisibility(editing ? View.VISIBLE : View.GONE);
        if (!editing) {
            return;
        }
        toolbar.setTitle(R.string.edit_title);
        if (!prefill) {
            return;
        }
        double existingValue = getIntent().getDoubleExtra(Extras.ENTRY_VALUE, 0);
        editWeight.setText(String.format(Locale.US, "%.1f", existingValue));

        Date parsed = DateFormats.parse(getIntent().getStringExtra(Extras.ENTRY_DATE));
        if (parsed != null) {
            selectedDate.setTime(parsed);
        }
    }

    private void openDatePicker() {
        DatePickerDialog dialog = new DatePickerDialog(
                this,
                (view, year, month, dayOfMonth) -> {
                    selectedDate.set(year, month, dayOfMonth);
                    showSelectedDate();
                },
                selectedDate.get(Calendar.YEAR),
                selectedDate.get(Calendar.MONTH),
                selectedDate.get(Calendar.DAY_OF_MONTH));
        // Future dates cannot be picked; the ViewModel also rejects them.
        dialog.getDatePicker().setMaxDate(System.currentTimeMillis());
        dialog.show();
    }

    private void showSelectedDate() {
        editDate.setText(DateFormats.format(selectedDate.getTime()));
    }

    private static String text(TextInputEditText field) {
        return field.getText() == null ? "" : field.getText().toString();
    }
}
