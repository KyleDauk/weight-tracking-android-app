package com.example.weighttracking;

import android.app.DatePickerDialog;
import android.os.Bundle;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

/**
 * Profile: name, sex, date of birth, and training goal.
 *
 * The training goal maps onto the three user types in the Project One
 * proposal. Selecting one changes the hint under the list, so the app tells
 * the user which number to watch rather than presenting every metric as
 * equally important: someone recomposing should be reading measurements, not
 * being told a flat scale means failure.
 *
 * The profile is read once in onCreate and kept in the profile field for the
 * life of the screen; saveProfile() mutates that same object and writes it
 * back whole, which is what keeps height and phone number (edited on other
 * screens) from being overwritten here even though this screen never shows
 * either field.
 */
public class ProfileActivity extends AppCompatActivity {

    private DatabaseHelper dbHelper;
    private long userId;
    private UserProfile profile;

    private final Calendar birthDate = Calendar.getInstance();
    private boolean birthDateSet = false;

    private TextInputEditText editDisplayName;
    private TextInputEditText editDateOfBirth;
    private TextView textAge;
    private TextView textGoalHint;
    private RadioGroup groupSex;
    private RadioGroup groupTrainingGoal;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_profile);

        dbHelper = new DatabaseHelper(this);
        userId = getIntent().getLongExtra(Extras.USER_ID, -1);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        editDisplayName = findViewById(R.id.editDisplayName);
        editDateOfBirth = findViewById(R.id.editDateOfBirth);
        textAge = findViewById(R.id.textAge);
        textGoalHint = findViewById(R.id.textGoalHint);
        groupSex = findViewById(R.id.groupSex);
        groupTrainingGoal = findViewById(R.id.groupTrainingGoal);

        loadProfile();

        editDateOfBirth.setOnClickListener(v -> openDatePicker());
        groupTrainingGoal.setOnCheckedChangeListener((group, checkedId) -> updateGoalHint());

        MaterialButton buttonSave = findViewById(R.id.buttonSaveProfile);
        buttonSave.setOnClickListener(v -> saveProfile());
    }

    /** Fills the form from the stored profile so it reads as an edit, not a blank form. */
    private void loadProfile() {
        profile = dbHelper.getProfile(userId);

        editDisplayName.setText(profile.getDisplayName());

        if (profile.getSex() == UserProfile.Sex.MALE) {
            groupSex.check(R.id.radioMale);
        } else if (profile.getSex() == UserProfile.Sex.FEMALE) {
            groupSex.check(R.id.radioFemale);
        } else {
            groupSex.check(R.id.radioSexUnspecified);
        }

        if (profile.hasBirthDate()) {
            birthDate.set(profile.getBirthYear(), profile.getBirthMonth(), profile.getBirthDay());
            birthDateSet = true;
            showBirthDate();
        }

        switch (profile.getGoal()) {
            case BUILD_MUSCLE:
                groupTrainingGoal.check(R.id.radioBuildMuscle);
                break;
            case TONE_UP:
                groupTrainingGoal.check(R.id.radioToneUp);
                break;
            case NEW_TO_TRAINING:
                groupTrainingGoal.check(R.id.radioNewToTraining);
                break;
            case RECOMPOSITION:
                groupTrainingGoal.check(R.id.radioRecomposition);
                break;
            default:
                groupTrainingGoal.check(R.id.radioLoseWeight);
                break;
        }
        updateGoalHint();
    }

    private void saveProfile() {
        profile.setDisplayName(editDisplayName.getText() == null
                ? "" : editDisplayName.getText().toString());

        int sexId = groupSex.getCheckedRadioButtonId();
        if (sexId == R.id.radioMale) {
            profile.setSex(UserProfile.Sex.MALE);
        } else if (sexId == R.id.radioFemale) {
            profile.setSex(UserProfile.Sex.FEMALE);
        } else {
            profile.setSex(UserProfile.Sex.UNSPECIFIED);
        }

        if (birthDateSet) {
            profile.setBirthDate(
                    birthDate.get(Calendar.YEAR),
                    birthDate.get(Calendar.MONTH),
                    birthDate.get(Calendar.DAY_OF_MONTH));
        }

        profile.setGoal(selectedGoal());

        dbHelper.saveProfile(userId, profile);
        Toast.makeText(this, R.string.toast_profile_saved, Toast.LENGTH_SHORT).show();
        finish();
    }

    private UserProfile.TrainingGoal selectedGoal() {
        int id = groupTrainingGoal.getCheckedRadioButtonId();
        if (id == R.id.radioBuildMuscle) {
            return UserProfile.TrainingGoal.BUILD_MUSCLE;
        } else if (id == R.id.radioToneUp) {
            return UserProfile.TrainingGoal.TONE_UP;
        } else if (id == R.id.radioNewToTraining) {
            return UserProfile.TrainingGoal.NEW_TO_TRAINING;
        } else if (id == R.id.radioRecomposition) {
            return UserProfile.TrainingGoal.RECOMPOSITION;
        }
        return UserProfile.TrainingGoal.LOSE_WEIGHT;
    }

    /** Names the number that matters for the selected goal. */
    private void updateGoalHint() {
        switch (selectedGoal()) {
            case BUILD_MUSCLE:
                textGoalHint.setText(R.string.goal_hint_build_muscle);
                break;
            case TONE_UP:
                textGoalHint.setText(R.string.goal_hint_tone_up);
                break;
            case NEW_TO_TRAINING:
                textGoalHint.setText(R.string.goal_hint_new_to_training);
                break;
            case RECOMPOSITION:
                textGoalHint.setText(R.string.goal_hint_recomposition);
                break;
            default:
                textGoalHint.setText(R.string.goal_hint_lose_weight);
                break;
        }
    }

    private void openDatePicker() {
        Calendar start = birthDateSet ? birthDate : defaultBirthYear();
        DatePickerDialog dialog = new DatePickerDialog(
                this,
                (view, year, month, dayOfMonth) -> {
                    birthDate.set(year, month, dayOfMonth);
                    birthDateSet = true;
                    showBirthDate();
                },
                start.get(Calendar.YEAR),
                start.get(Calendar.MONTH),
                start.get(Calendar.DAY_OF_MONTH));

        // A birth date in the future is not a real value
        dialog.getDatePicker().setMaxDate(System.currentTimeMillis());
        dialog.show();
    }

    /** Opens the picker on a plausible adult year rather than today. */
    private Calendar defaultBirthYear() {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.YEAR, -30);
        return c;
    }

    private void showBirthDate() {
        SimpleDateFormat format = new SimpleDateFormat("MMM d, yyyy", Locale.US);
        editDateOfBirth.setText(format.format(birthDate.getTime()));

        UserProfile preview = new UserProfile();
        preview.setBirthDate(
                birthDate.get(Calendar.YEAR),
                birthDate.get(Calendar.MONTH),
                birthDate.get(Calendar.DAY_OF_MONTH));
        textAge.setText(getString(R.string.age_years, preview.getAgeYears()));
    }
}
