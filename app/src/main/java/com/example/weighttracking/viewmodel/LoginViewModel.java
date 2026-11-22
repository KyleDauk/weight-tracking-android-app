/*
 * File:     LoginViewModel.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  2.0 (Enhancement One: software design and engineering)
 * Purpose:  State and actions for the login and create-account screen.
 */
package com.example.weighttracking.viewmodel;

import androidx.annotation.StringRes;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.example.weighttracking.R;
import com.example.weighttracking.domain.Clock;
import com.example.weighttracking.security.AuthService;
import com.example.weighttracking.security.SessionManager;

import java.util.concurrent.Executor;
import java.util.function.Supplier;

/**
 * Runs login and registration off the main thread and reports the outcome.
 *
 * PBKDF2 at 600,000 iterations takes on the order of a second on a phone.
 * Run on the main thread, as every query was in version 1.0, that second
 * would freeze the screen. Here the work goes to the io executor, a busy
 * flag disables the buttons so a double tap cannot start two attempts, and
 * the result comes back on the main executor.
 */
public class LoginViewModel extends ViewModel {

    /** A message to show: a string resource plus an optional number argument. */
    public static final class Message {
        @StringRes
        public final int textRes;
        /** Used by the lockout message ("try again in N minutes"); else 0. */
        public final long arg;

        Message(@StringRes int textRes, long arg) {
            this.textRes = textRes;
            this.arg = arg;
        }
    }

    private final AuthService auth;
    private final SessionManager session;
    private final Executor io;
    private final Executor main;
    private final Clock clock;

    private final MutableLiveData<Boolean> busy = new MutableLiveData<>(false);
    private final MutableLiveData<Message> error = new MutableLiveData<>(null);
    private final MutableLiveData<Event<Long>> signedIn = new MutableLiveData<>();

    public LoginViewModel(AuthService auth, SessionManager session,
                          Executor io, Executor main, Clock clock) {
        this.auth = auth;
        this.session = session;
        this.io = io;
        this.main = main;
        this.clock = clock;
    }

    /** True while a login or registration is running. */
    public LiveData<Boolean> isBusy() {
        return busy;
    }

    /** The current error, or null when none should be shown. */
    public LiveData<Message> getError() {
        return error;
    }

    /** Fires once with the user id after a successful login or sign-up. */
    public LiveData<Event<Long>> getSignedIn() {
        return signedIn;
    }

    public void logIn(String username, String password) {
        submit(() -> auth.logIn(username, password));
    }

    public void register(String username, String password) {
        submit(() -> auth.register(username, password));
    }

    /** Called when the user edits a field, so a stale error disappears. */
    public void clearError() {
        if (error.getValue() != null) {
            error.setValue(null);
        }
    }

    private void submit(Supplier<AuthService.Result> work) {
        if (Boolean.TRUE.equals(busy.getValue())) {
            return;
        }
        busy.setValue(true);
        error.setValue(null);

        io.execute(() -> {
            AuthService.Result result;
            try {
                result = work.get();
            } catch (RuntimeException e) {
                // A database error must not leave the buttons disabled
                // forever. null means "could not complete"; onResult shows
                // a generic message. Nothing is logged: the exception could
                // describe account data.
                result = null;
            }
            final AuthService.Result delivered = result;
            main.execute(() -> onResult(delivered));
        });
    }

    private void onResult(AuthService.Result result) {
        busy.setValue(false);
        if (result == null) {
            error.setValue(new Message(R.string.login_error_unavailable, 0));
            return;
        }
        if (result.status == AuthService.Status.SUCCESS) {
            session.start(result.userId);
            signedIn.setValue(new Event<>(result.userId));
            return;
        }
        error.setValue(toMessage(result));
    }

    private Message toMessage(AuthService.Result result) {
        switch (result.status) {
            case EMPTY_FIELDS:
                return new Message(R.string.login_error_empty, 0);
            case USERNAME_TAKEN:
                return new Message(R.string.login_error_taken, 0);
            case INVALID_USERNAME:
            case WEAK_PASSWORD:
                Integer res = ErrorMessages.forProblem(result.problem);
                return new Message(res == null ? R.string.login_error_invalid : res, 0);
            case LOCKED_OUT:
                return new Message(R.string.login_error_locked,
                        minutesUntil(result.lockedUntilMillis));
            case INVALID_CREDENTIALS:
            default:
                return new Message(R.string.login_error_invalid, 0);
        }
    }

    /** Whole minutes remaining, rounded up so "0 minutes" is never shown. */
    private long minutesUntil(long untilMillis) {
        long remaining = Math.max(0, untilMillis - clock.nowMillis());
        return Math.max(1, (remaining + 59_999) / 60_000);
    }
}
