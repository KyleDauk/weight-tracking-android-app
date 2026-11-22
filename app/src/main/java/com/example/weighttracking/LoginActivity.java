package com.example.weighttracking;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;

/**
 * Login and account creation from a single screen, as specified in the
 * Project One proposal.
 *
 * Log in calls {@link DatabaseHelper#validateUser}; Create account calls
 * {@link DatabaseHelper#addUser}, which returns -1 when the username is
 * already taken so this screen can show an inline error instead of letting
 * the table's UNIQUE constraint fail loudly. Either path that succeeds
 * forwards the resulting user id to WeightGridActivity as an Intent extra
 * (Extras.USER_ID); every other screen in the app receives that same extra
 * from whichever screen launched it, so all reads and writes stay scoped to
 * one signed-in user.
 */
public class LoginActivity extends AppCompatActivity {

    /** Matches the "At least 8 characters" helper text under the password field. */
    private static final int MIN_PASSWORD_LENGTH = 8;

    private DatabaseHelper dbHelper;

    private TextInputEditText editUsername;
    private TextInputEditText editPassword;
    private TextView textLoginError;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

        dbHelper = new DatabaseHelper(this);

        editUsername = findViewById(R.id.editUsername);
        editPassword = findViewById(R.id.editPassword);
        textLoginError = findViewById(R.id.textLoginError);

        MaterialButton buttonLogIn = findViewById(R.id.buttonLogIn);
        MaterialButton buttonCreateAccount = findViewById(R.id.buttonCreateAccount);

        buttonLogIn.setOnClickListener(v -> attemptLogIn());
        buttonCreateAccount.setOnClickListener(v -> attemptCreateAccount());

        // Clears the error as soon as the user starts fixing it, so the
        // message never contradicts what is on screen.
        TextWatcher clearError = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                textLoginError.setVisibility(View.GONE);
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        };
        editUsername.addTextChangedListener(clearError);
        editPassword.addTextChangedListener(clearError);
    }

    /** Checks the typed credentials against the users table. */
    private void attemptLogIn() {
        String username = trimmedText(editUsername);
        String password = rawText(editPassword);

        if (TextUtils.isEmpty(username) || TextUtils.isEmpty(password)) {
            showError(R.string.login_error_empty);
            return;
        }

        long userId = dbHelper.validateUser(username, password);
        if (userId == -1) {
            showError(R.string.login_error_invalid);
            return;
        }

        goToGrid(userId);
    }

    /**
     * Inserts a new login. A short password is rejected here, before it
     * ever reaches the database, since the helper text already promises an
     * 8-character minimum.
     */
    private void attemptCreateAccount() {
        String username = trimmedText(editUsername);
        String password = rawText(editPassword);

        if (TextUtils.isEmpty(username) || TextUtils.isEmpty(password)) {
            showError(R.string.login_error_empty);
            return;
        }
        if (password.length() < MIN_PASSWORD_LENGTH) {
            showError(R.string.login_error_password_short);
            return;
        }

        long userId = dbHelper.addUser(username, password);
        if (userId == -1) {
            showError(R.string.login_error_taken);
            return;
        }

        goToGrid(userId);
    }

    private void goToGrid(long userId) {
        textLoginError.setVisibility(View.GONE);
        Intent intent = new Intent(this, WeightGridActivity.class);
        intent.putExtra(Extras.USER_ID, userId);
        startActivity(intent);
        finish();
    }

    private void showError(int messageRes) {
        textLoginError.setText(messageRes);
        textLoginError.setVisibility(View.VISIBLE);
    }

    private static String trimmedText(TextInputEditText field) {
        return field.getText() == null ? "" : field.getText().toString().trim();
    }

    /** Password is read as typed, with no trim, so leading or trailing
     *  spaces the user intentionally typed are still part of the credential. */
    private static String rawText(TextInputEditText field) {
        return field.getText() == null ? "" : field.getText().toString();
    }
}
