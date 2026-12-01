/*
 * File:     SecureActivity.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  3.0 (Enhancement Two: algorithms and data structures).
 *           Version 2.0 added this class in Enhancement One.
 * Purpose:  Base class for every screen that requires a signed-in user.
 */
package com.example.weighttracking;

import android.content.Intent;
import android.view.KeyEvent;
import android.view.MotionEvent;

import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import com.example.weighttracking.data.AppContainer;
import com.example.weighttracking.security.SessionManager;
import com.example.weighttracking.viewmodel.ViewModelFactory;

/**
 * Enforces the session on every protected screen.
 *
 * Subclasses call {@link #ensureSignedIn()} first in onCreate and return if
 * it is false. The check runs again in onResume, so returning to the app
 * after 15 idle minutes sends the user to the login screen instead of
 * showing their health data. Any touch counts as activity, and the session
 * is also checked at the start of every touch or key press, so a screen left
 * on past the limit cannot be used without logging in again.
 *
 * Putting this in one base class means a new screen is protected by
 * extending it, rather than by remembering to copy a check.
 */
public abstract class SecureActivity extends AppCompatActivity {

    /** The signed-in user's id, valid after ensureSignedIn() returns true. */
    protected long userId = SessionManager.NO_USER;

    /**
     * Confirms an active session. If there is none, opens the login screen,
     * finishes this one, and returns false.
     */
    protected final boolean ensureSignedIn() {
        SessionManager session = AppContainer.get(this).sessionManager();
        SessionManager.State state = session.check();
        if (state == SessionManager.State.ACTIVE) {
            userId = session.getUserId();
            return true;
        }
        returnToLogin(state == SessionManager.State.EXPIRED);
        return false;
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!isFinishing()) {
            ensureSignedIn();
        }
    }

    /**
     * Checks the session at the start of every touch. If the screen stayed on
     * past the inactivity limit, the touch is consumed and the user is sent
     * to the login screen, so the tap cannot press a button on a screen whose
     * session has already ended.
     */
    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        if (blockInputAfterSessionEnds(event.getActionMasked() == MotionEvent.ACTION_DOWN)) {
            return true;
        }
        return super.dispatchTouchEvent(event);
    }

    /** The same check for hardware keys, such as Enter on a keyboard. */
    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (blockInputAfterSessionEnds(event.getAction() == KeyEvent.ACTION_DOWN)) {
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    /** Every tap, swipe, or key press resets the inactivity timer. */
    @Override
    public void onUserInteraction() {
        super.onUserInteraction();
        AppContainer.get(this).sessionManager().touch();
    }

    /**
     * True when input must be ignored: the screen is already closing, or a
     * new gesture or key press starts after the session ended (in which case
     * ensureSignedIn() has opened the login screen).
     */
    private boolean blockInputAfterSessionEnds(boolean startOfInput) {
        if (isFinishing()) {
            return true;
        }
        return startOfInput && !ensureSignedIn();
    }

    /** Ends the session and clears every screen above the login screen. */
    protected void logOut() {
        AppContainer.get(this).sessionManager().end();
        returnToLogin(false);
    }

    /** Creates or reuses this screen's ViewModel with its dependencies. */
    protected <T extends ViewModel> T viewModel(Class<T> type) {
        ViewModelFactory factory = new ViewModelFactory(AppContainer.get(this), userId);
        return new ViewModelProvider(this, factory).get(type);
    }

    private void returnToLogin(boolean expired) {
        // Drop the cached weight history so no health data stays in memory
        // after logout or timeout.
        AppContainer.get(this).repository().clearCache();
        Intent intent = new Intent(this, LoginActivity.class);
        // CLEAR_TASK removes every screen from the back stack, so pressing
        // Back on the login screen cannot reveal the previous user's data.
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        intent.putExtra(Extras.SESSION_EXPIRED, expired);
        startActivity(intent);
        finish();
    }
}
