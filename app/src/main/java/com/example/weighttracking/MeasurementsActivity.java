/*
 * File:     MeasurementsActivity.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  2.0 (Enhancement One: software design and engineering).
 *           Version 1.0 written for CS 360, Mobile Architecture and
 *           Programming (August 2026).
 * Purpose:  Body measurements, BMI, waist-to-hip ratio, and measurement
 *           history (view layer only).
 */
package com.example.weighttracking;

import android.app.DatePickerDialog;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.weighttracking.data.MeasurementEntry;
import com.example.weighttracking.domain.DateFormats;
import com.example.weighttracking.viewmodel.MeasurementsViewModel;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * Body measurements and the derived health metrics.
 *
 * BMI is always shown with its plain-language category (CDC adult ranges),
 * and the waist-to-hip ratio with the WHO threshold for the sex on the
 * profile. All calculations and data access moved to MeasurementsViewModel.
 */
public class MeasurementsActivity extends SecureActivity
        implements MeasurementAdapter.OnDeleteClickListener {

    private static final String STATE_DATE = "measure_date_millis";

    private MeasurementsViewModel viewModel;

    private final Calendar selectedDate = Calendar.getInstance();
    private final List<MeasurementEntry> history = new ArrayList<>();
    private MeasurementAdapter adapter;

    private TextInputEditText editHeight;
    private TextInputEditText editWaist;
    private TextInputEditText editHip;
    private TextInputEditText editMeasureDate;
    private TextInputLayout layoutWaist;
    private TextInputLayout layoutHip;
    private TextInputLayout layoutDate;
    private TextView textBmiScore;
    private TextView textBmiCategory;
    private TextView textWhrScore;
    private TextView textWhrCategory;
    private TextView textEmpty;

    /** True while the height field is filled from storage, so the text
     *  watcher does not treat that as the user typing. */
    private boolean fillingHeight;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!ensureSignedIn()) {
            return;
        }
        setContentView(R.layout.activity_measurements);
        viewModel = viewModel(MeasurementsViewModel.class);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        editHeight = findViewById(R.id.editHeight);
        editWaist = findViewById(R.id.editWaist);
        editHip = findViewById(R.id.editHip);
        editMeasureDate = findViewById(R.id.editMeasureDate);
        layoutWaist = findViewById(R.id.layoutWaist);
        layoutHip = findViewById(R.id.layoutHip);
        layoutDate = (TextInputLayout) editMeasureDate.getParent().getParent();
        textBmiScore = findViewById(R.id.textBmiScore);
        textBmiCategory = findViewById(R.id.textBmiCategory);
        textWhrScore = findViewById(R.id.textWhrScore);
        textWhrCategory = findViewById(R.id.textWhrCategory);
        textEmpty = findViewById(R.id.textMeasurementsEmpty);

        if (savedInstanceState != null) {
            selectedDate.setTimeInMillis(savedInstanceState.getLong(STATE_DATE,
                    selectedDate.getTimeInMillis()));
        }
        showSelectedDate();
        editMeasureDate.setOnClickListener(v -> openDatePicker());

        RecyclerView recycler = findViewById(R.id.recyclerMeasurements);
        recycler.setLayoutManager(new LinearLayoutManager(this));
        adapter = new MeasurementAdapter(history, this);
        recycler.setAdapter(adapter);

        editHeight.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (!fillingHeight) {
                    viewModel.onHeightChanged(s.toString());
                }
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        MaterialButton buttonSave = findViewById(R.id.buttonSaveMeasurements);
        buttonSave.setOnClickListener(v ->
                viewModel.save(text(editWaist), text(editHip), selectedDate));

        observeViewModel(savedInstanceState == null);
        viewModel.load();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putLong(STATE_DATE, selectedDate.getTimeInMillis());
    }

    private void observeViewModel(boolean firstCreate) {
        viewModel.getStoredHeight().observe(this, height -> {
            // After a rotation the field already holds what the user typed.
            if (height != null && firstCreate && text(editHeight).isEmpty()) {
                fillingHeight = true;
                editHeight.setText(String.format(Locale.US, "%.0f", height));
                fillingHeight = false;
            }
        });

        viewModel.getBmi().observe(this, metric -> {
            textBmiScore.setText(metric.value == null
                    ? getString(R.string.bmi_placeholder)
                    : String.format(Locale.US, "%.1f", metric.value));
            textBmiCategory.setText(metric.labelRes);
        });

        viewModel.getWaistToHip().observe(this, metric -> {
            textWhrScore.setText(metric.value == null
                    ? getString(R.string.bmi_placeholder)
                    : String.format(Locale.US, "%.2f", metric.value));
            textWhrCategory.setText(metric.labelRes);
        });

        viewModel.getHistory().observe(this, list -> {
            history.clear();
            history.addAll(list);
            adapter.notifyDataSetChanged();
            textEmpty.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
        });

        viewModel.getWaistError().observe(this, res ->
                layoutWaist.setError(res == null ? null : getString(res)));
        viewModel.getHipError().observe(this, res ->
                layoutHip.setError(res == null ? null : getString(res)));
        viewModel.getDateError().observe(this, res ->
                layoutDate.setError(res == null ? null : getString(res)));

        viewModel.getSaved().observe(this, event -> {
            if (event != null && event.getIfNotHandled() != null) {
                editWaist.setText("");
                editHip.setText("");
            }
        });

        viewModel.getMessage().observe(this, event -> {
            Integer res = event == null ? null : event.getIfNotHandled();
            if (res != null) {
                Toast.makeText(this, res, Toast.LENGTH_SHORT).show();
            }
        });
    }

    @Override
    public void onDeleteMeasurement(MeasurementEntry entry) {
        viewModel.delete(entry);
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
        dialog.getDatePicker().setMaxDate(System.currentTimeMillis());
        dialog.show();
    }

    private void showSelectedDate() {
        editMeasureDate.setText(DateFormats.format(selectedDate.getTime()));
    }

    private static String text(TextInputEditText field) {
        return field.getText() == null ? "" : field.getText().toString();
    }
}
