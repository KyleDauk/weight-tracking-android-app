package com.example.weighttracking;

import android.os.Bundle;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.Locale;

/**
 * Set the goal weight the app measures against.
 *
 * The stored goal is displayed above the input so it is always clear what is
 * being replaced. Reads and writes go through DatabaseHelper.getGoal() and
 * DatabaseHelper.setGoal(), scoped to the signed-in user (Extras.USER_ID).
 */
public class GoalWeightActivity extends AppCompatActivity {

    private DatabaseHelper dbHelper;
    private long userId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_goal_weight);

        dbHelper = new DatabaseHelper(this);
        userId = getIntent().getLongExtra(Extras.USER_ID, -1);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        TextView textCurrentGoal = findViewById(R.id.textCurrentGoal);
        showCurrentGoal(textCurrentGoal);

        TextInputEditText editGoal = findViewById(R.id.editGoalWeight);
        TextInputLayout layoutGoal = (TextInputLayout) editGoal.getParent().getParent();
        MaterialButton buttonSaveGoal = findViewById(R.id.buttonSaveGoal);

        buttonSaveGoal.setOnClickListener(v -> {
            String entered = editGoal.getText() == null
                    ? "" : editGoal.getText().toString().trim();

            if (entered.isEmpty()) {
                layoutGoal.setError(getString(R.string.error_goal_required));
                return;
            }

            double value;
            try {
                value = Double.parseDouble(entered);
            } catch (NumberFormatException e) {
                layoutGoal.setError(getString(R.string.error_weight_invalid));
                return;
            }

            if (value <= 0) {
                layoutGoal.setError(getString(R.string.error_weight_invalid));
                return;
            }

            layoutGoal.setError(null);
            dbHelper.setGoal(userId, value);
            textCurrentGoal.setText(String.format(Locale.US, "%.1f", value));
            Toast.makeText(this, R.string.toast_goal_saved, Toast.LENGTH_SHORT).show();
            finish();
        });
    }

    /** -1 from getGoal() means nothing has been saved yet, so the card keeps
     *  its XML default text ("No goal set yet") instead of showing "-1.0". */
    private void showCurrentGoal(TextView textCurrentGoal) {
        double goal = dbHelper.getGoal(userId);
        if (goal >= 0) {
            textCurrentGoal.setText(String.format(Locale.US, "%.1f", goal));
        }
    }
}
