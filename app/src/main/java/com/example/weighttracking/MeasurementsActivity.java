package com.example.weighttracking;

import android.app.DatePickerDialog;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * Body measurements, BMI, and the dated measurement history.
 *
 * BMI is always shown with its plain-language category, because a user who
 * does not already know what 27.0 means learns nothing from the number alone.
 * Categories follow the CDC adult ranges.
 *
 * The history grid exists for the recomposition user in the Project One
 * proposal, who tracks how waist and hip shift across months rather than
 * watching the scale. All reads and writes are scoped to the signed-in user
 * (Extras.USER_ID) through DatabaseHelper.
 */
public class MeasurementsActivity extends AppCompatActivity
        implements MeasurementAdapter.OnDeleteClickListener {

    private DatabaseHelper dbHelper;
    private long userId;

    private final Calendar selectedDate = Calendar.getInstance();

    private TextInputEditText editHeight;
    private TextInputEditText editWaist;
    private TextInputEditText editHip;
    private TextInputEditText editMeasureDate;
    private TextInputLayout layoutWaist;
    private TextInputLayout layoutHip;
    private TextView textBmiScore;
    private TextView textBmiCategory;
    private TextView textWhrScore;
    private TextView textWhrCategory;
    private TextView textEmpty;

    private final List<MeasurementEntry> history = new ArrayList<>();
    private MeasurementAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_measurements);

        dbHelper = new DatabaseHelper(this);
        userId = getIntent().getLongExtra(Extras.USER_ID, -1);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        editHeight = findViewById(R.id.editHeight);
        editWaist = findViewById(R.id.editWaist);
        editHip = findViewById(R.id.editHip);
        editMeasureDate = findViewById(R.id.editMeasureDate);
        layoutWaist = findViewById(R.id.layoutWaist);
        layoutHip = findViewById(R.id.layoutHip);
        textBmiScore = findViewById(R.id.textBmiScore);
        textBmiCategory = findViewById(R.id.textBmiCategory);
        textWhrScore = findViewById(R.id.textWhrScore);
        textWhrCategory = findViewById(R.id.textWhrCategory);
        textEmpty = findViewById(R.id.textMeasurementsEmpty);

        // Height persists between visits, so BMI is available immediately
        editHeight.setText(String.format(Locale.US, "%.0f",
                dbHelper.getProfile(userId).getHeightInches()));

        showSelectedDate();
        editMeasureDate.setOnClickListener(v -> openDatePicker());

        RecyclerView recycler = findViewById(R.id.recyclerMeasurements);
        recycler.setLayoutManager(new LinearLayoutManager(this));
        adapter = new MeasurementAdapter(history, this);
        recycler.setAdapter(adapter);

        // Recalculates as the user types, so the result never looks stale
        editHeight.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                recalculateBmi();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        MaterialButton buttonSave = findViewById(R.id.buttonSaveMeasurements);
        buttonSave.setOnClickListener(v -> saveMeasurement());

        recalculateBmi();
        refreshHistory();
    }

    private void refreshHistory() {
        history.clear();
        history.addAll(dbHelper.getAllMeasurements(userId));
        adapter.notifyDataSetChanged();
        textEmpty.setVisibility(history.isEmpty() ? View.VISIBLE : View.GONE);
        updateWaistToHip();
    }

    /**
     * Waist-to-hip ratio from the most recent measurement. The category comes
     * from HealthMetrics, which applies the WHO threshold matching the sex on
     * the profile and declines to guess when none is recorded.
     */
    private void updateWaistToHip() {
        if (history.isEmpty()) {
            textWhrScore.setText(R.string.bmi_placeholder);
            textWhrCategory.setText(R.string.whr_needs_measurement);
            return;
        }

        MeasurementEntry latest = history.get(0);
        double ratio = HealthMetrics.waistToHipRatio(
                latest.getWaistInches(), latest.getHipInches());

        if (ratio <= 0) {
            textWhrScore.setText(R.string.bmi_placeholder);
            textWhrCategory.setText(R.string.whr_needs_measurement);
            return;
        }

        textWhrScore.setText(String.format(Locale.US, "%.2f", ratio));
        textWhrCategory.setText(HealthMetrics.whrCategoryRes(
                ratio, dbHelper.getProfile(userId).getSex()));
    }

    /** Stores a dated waist and hip pair, then reloads the history grid. */
    private void saveMeasurement() {
        String waistText = editWaist.getText() == null
                ? "" : editWaist.getText().toString().trim();
        String hipText = editHip.getText() == null
                ? "" : editHip.getText().toString().trim();

        if (waistText.isEmpty()) {
            layoutWaist.setError(getString(R.string.error_measurement_required));
            return;
        }
        if (hipText.isEmpty()) {
            layoutHip.setError(getString(R.string.error_measurement_required));
            return;
        }

        double waist;
        double hip;
        try {
            waist = Double.parseDouble(waistText);
            hip = Double.parseDouble(hipText);
        } catch (NumberFormatException e) {
            layoutWaist.setError(getString(R.string.error_weight_invalid));
            return;
        }

        if (waist <= 0 || hip <= 0) {
            layoutWaist.setError(getString(R.string.error_weight_invalid));
            return;
        }

        layoutWaist.setError(null);
        layoutHip.setError(null);

        String date = editMeasureDate.getText() == null
                ? "" : editMeasureDate.getText().toString();
        dbHelper.addMeasurement(userId, date, waist, hip);

        editWaist.setText("");
        editHip.setText("");

        refreshHistory();
        Toast.makeText(this, R.string.toast_measurement_saved, Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onDeleteMeasurement(MeasurementEntry entry) {
        dbHelper.deleteMeasurement(entry.getId());
        refreshHistory();
        Toast.makeText(this, R.string.toast_measurement_deleted, Toast.LENGTH_SHORT).show();
    }

    /**
     * Imperial BMI: 703 * pounds / inches^2, using the most recent weight.
     */
    private void recalculateBmi() {
        String heightText = editHeight.getText() == null
                ? "" : editHeight.getText().toString().trim();

        if (heightText.isEmpty()) {
            clearBmi(R.string.bmi_category_placeholder);
            return;
        }

        double heightInches;
        try {
            heightInches = Double.parseDouble(heightText);
        } catch (NumberFormatException e) {
            clearBmi(R.string.bmi_category_placeholder);
            return;
        }

        if (heightInches <= 0) {
            clearBmi(R.string.bmi_category_placeholder);
            return;
        }

        dbHelper.setHeight(userId, heightInches);

        if (!dbHelper.hasAnyWeights(userId)) {
            clearBmi(R.string.bmi_needs_weight);
            return;
        }

        double weightPounds = dbHelper.getLatestWeight(userId);
        double bmi = HealthMetrics.bmi(weightPounds, heightInches);

        textBmiScore.setText(String.format(Locale.US, "%.1f", bmi));
        textBmiCategory.setText(HealthMetrics.bmiCategoryRes(bmi));
    }

    private void clearBmi(int categoryRes) {
        textBmiScore.setText(R.string.bmi_placeholder);
        textBmiCategory.setText(categoryRes);
    }


    private void openDatePicker() {
        DatePickerDialog dialog = new DatePickerDialog(
                this,
                (view, year, month, dayOfMonth) -> {
                    selectedDate.set(Calendar.YEAR, year);
                    selectedDate.set(Calendar.MONTH, month);
                    selectedDate.set(Calendar.DAY_OF_MONTH, dayOfMonth);
                    showSelectedDate();
                },
                selectedDate.get(Calendar.YEAR),
                selectedDate.get(Calendar.MONTH),
                selectedDate.get(Calendar.DAY_OF_MONTH));
        dialog.show();
    }

    private void showSelectedDate() {
        SimpleDateFormat format = new SimpleDateFormat("MMM d, yyyy", Locale.US);
        editMeasureDate.setText(format.format(selectedDate.getTime()));
    }
}
