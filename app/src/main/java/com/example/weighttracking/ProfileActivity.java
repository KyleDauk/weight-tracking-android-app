/*
 * File:     ProfileActivity.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  2.0 (Enhancement One: software design and engineering).
 *           Version 1.0 written for CS 360, Mobile Architecture and
 *           Programming (August 2026).
 * Purpose:  Profile screen: name, sex, date of birth, and training goal
 *           (view layer only).
 */
package com.example.weighttracking;

import android.app.DatePickerDialog;
import android.os.Bundle;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import com.example.weighttracking.data.UserProfile;
import com.example.weighttracking.domain.DateFormats;
import com.example.weighttracking.viewmodel.ProfileViewModel;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;

import java.util.Calendar;

/**
 * Profile: name, sex, date of birth, and training goal.
 *
 * The training goal maps to the three user types in the CS 360 proposal and
 * changes the hint below the list, so the app names the number that matters
 * for each goal. Loading and saving moved to ProfileViewModel; the screen
 * now closes only after the save succeeds.
 */
public class ProfileActivity extends SecureActivity {

    private ProfileViewModel viewModel;
    private UserProfile profile;

    private final Calendar birthDate = Calendar.getInstance();
    private boolean birthDateSet = false;

    private TextInputEditText editDisplayName;
    private TextInputEditText editDateOfBirth;
    private TextView textAge;
    private TextView textGoalHint;
    private RadioGroup groupSex;
    private RadioGroup groupTrainingGoal;
    private MaterialButton buttonSave;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!ensureSignedIn()) {
            return;
        }
        setContentView(R.layout.activity_profile);
        viewModel = viewModel(ProfileViewModel.class);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        editDisplayName = findViewById(R.id.editDisplayName);
        editDateOfBirth = findViewById(R.id.editDateOfBirth);
        textAge = findViewById(R.id.textAge);
        textGoalHint = findViewById(R.id.textGoalHint);
        groupSex = findViewById(R.id.groupSex);
        groupTrainingGoal = findViewById(R.id.groupTrainingGoal);
        buttonSave = findViewById(R.id.buttonSaveProfile);

        editDateOfBirth.setOnClickListener(v -> openDatePicker());
        groupTrainingGoal.setOnCheckedChangeListener((group, checkedId) -> updateGoalHint());
        // Disabled until the stored profile arrives, so an empty form can
        // never overwrite saved data.
        buttonSave.setEnabled(false);
        buttonSave.setOnClickListener(v -> saveProfile());

        boolean firstCreate = savedInstanceState == null;
        viewModel.getProfile().observe(this, loaded -> {
            if (loaded == null) {
                return;
            }
            boolean firstFill = profile == null;
            profile = loaded;
            // After a rotation the widgets restore their own state, so the
            // form is filled from storage only on first creation.
            if (firstFill && firstCreate) {
                fillForm(loaded);
            }
            buttonSave.setEnabled(true);
        });
        viewModel.getSaved().observe(this, event -> {
            if (event != null && event.getIfNotHandled() != null) {
                Toast.makeText(this, R.string.toast_profile_saved, Toast.LENGTH_SHORT).show();
                finish();
            }
        });
        viewModel.getFailure().observe(this, event -> {
            Integer res = event == null ? null : event.getIfNotHandled();
            if (res != null) {
                Toast.makeText(this, res, Toast.LENGTH_LONG).show();
            }
        });

        viewModel.load();
    }

    /** Fills the form from the stored profile so it reads as an edit. */
    private void fillForm(UserProfile p) {
        editDisplayName.setText(p.getDisplayName());

        if (p.getSex() == UserProfile.Sex.MALE) {
            groupSex.check(R.id.radioMale);
        } else if (p.getSex() == UserProfile.Sex.FEMALE) {
            groupSex.check(R.id.radioFemale);
        } else {
            groupSex.check(R.id.radioSexUnspecified);
        }

        if (p.hasBirthDate()) {
            birthDate.set(p.getBirthYear(), p.getBirthMonth(), p.getBirthDay());
            birthDateSet = true;
            showBirthDate();
        }

        switch (p.getGoal()) {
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

    /** Copies the form into the loaded profile (keeping height) and saves it. */
    private void saveProfile() {
        if (profile == null) {
            return;
        }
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
        viewModel.save(profile);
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
        // A birth date in the future is not a real value.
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
        editDateOfBirth.setText(DateFormats.format(birthDate.getTime()));

        UserProfile preview = new UserProfile();
        preview.setBirthDate(
                birthDate.get(Calendar.YEAR),
                birthDate.get(Calendar.MONTH),
                birthDate.get(Calendar.DAY_OF_MONTH));
        textAge.setText(getString(R.string.age_years, preview.getAgeYears()));
    }
}
