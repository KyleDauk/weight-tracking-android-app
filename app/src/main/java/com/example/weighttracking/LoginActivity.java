/*
 * File:     LoginActivity.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  2.0 (Enhancement One: software design and engineering).
 *           Version 1.0 written for CS 360, Mobile Architecture and
 *           Programming (August 2026).
 * Purpose:  Login and account creation screen (view layer only).
 */
package com.example.weighttracking;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import com.example.weighttracking.data.AppContainer;
import com.example.weighttracking.security.SessionManager;
import com.example.weighttracking.viewmodel.LoginViewModel;
import com.example.weighttracking.viewmodel.ViewModelFactory;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;

/**
 * Login and account creation from a single screen.
 *
 * In version 1.0 this Activity validated input, hashed passwords through
 * DatabaseHelper on the main thread, and passed the user id forward in an
 * Intent. It now only reads the fields, forwards taps to LoginViewModel,
 * and renders the state the ViewModel publishes. Hashing, lockout, and the
 * session all live in the security package.
 */
public class LoginActivity extends AppCompatActivity {

    private LoginViewModel viewModel;

    private TextInputEditText editUsername;
    private TextInputEditText editPassword;
    private TextView textLoginError;
    private MaterialButton buttonLogIn;
    private MaterialButton buttonCreateAccount;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Still signed in (the process stayed alive and the session has not
        // timed out): skip the form and go straight to the data.
        AppContainer container = AppContainer.get(this);
        if (container.sessionManager().check() == SessionManager.State.ACTIVE) {
            goToGrid();
            return;
        }

        setContentView(R.layout.activity_login);

        editUsername = findViewById(R.id.editUsername);
        editPassword = findViewById(R.id.editPassword);
        textLoginError = findViewById(R.id.textLoginError);
        buttonLogIn = findViewById(R.id.buttonLogIn);
        buttonCreateAccount = findViewById(R.id.buttonCreateAccount);

        viewModel = new ViewModelProvider(this,
                new ViewModelFactory(container, SessionManager.NO_USER))
                .get(LoginViewModel.class);

        buttonLogIn.setOnClickListener(v ->
                viewModel.logIn(trimmedText(editUsername), rawText(editPassword)));
        buttonCreateAccount.setOnClickListener(v ->
                viewModel.register(trimmedText(editUsername), rawText(editPassword)));

        // Clears the error as soon as the user starts fixing it.
        TextWatcher clearError = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                viewModel.clearError();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        };
        editUsername.addTextChangedListener(clearError);
        editPassword.addTextChangedListener(clearError);

        observeViewModel();

        if (savedInstanceState == null
                && getIntent().getBooleanExtra(Extras.SESSION_EXPIRED, false)) {
            showMessage(getString(R.string.session_expired));
        }
    }

    private void observeViewModel() {
        viewModel.isBusy().observe(this, busy -> {
            boolean enabled = !Boolean.TRUE.equals(busy);
            buttonLogIn.setEnabled(enabled);
            buttonCreateAccount.setEnabled(enabled);
        });

        viewModel.getError().observe(this, message -> {
            if (message == null) {
                textLoginError.setVisibility(View.GONE);
            } else if (message.textRes == R.string.login_error_locked) {
                showMessage(getString(message.textRes, message.arg));
            } else {
                showMessage(getString(message.textRes));
            }
        });

        viewModel.getSignedIn().observe(this, event -> {
            Long id = event == null ? null : event.getIfNotHandled();
            if (id != null) {
                // The password field is cleared so it is not kept in memory
                // by a screen that is about to be destroyed.
                editPassword.setText("");
                goToGrid();
            }
        });
    }

    private void goToGrid() {
        Intent intent = new Intent(this, WeightGridActivity.class);
        startActivity(intent);
        finish();
    }

    private void showMessage(String text) {
        textLoginError.setText(text);
        textLoginError.setVisibility(View.VISIBLE);
    }

    private static String trimmedText(TextInputEditText field) {
        return field.getText() == null ? "" : field.getText().toString().trim();
    }

    /** Password is read exactly as typed, with no trim. */
    private static String rawText(TextInputEditText field) {
        return field.getText() == null ? "" : field.getText().toString();
    }
}
