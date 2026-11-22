/*
 * File:     SessionManager.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  2.0 (Enhancement One: software design and engineering)
 * Purpose:  Holds the signed-in user and ends the session after 15 minutes
 *           of inactivity or on explicit logout.
 */
package com.example.weighttracking.security;

import com.example.weighttracking.domain.Clock;

/**
 * The single source of truth for who is signed in.
 *
 * In version 1.0 the user id was copied from screen to screen in Intent
 * extras, there was no logout, and a session never ended. A phone left
 * unlocked on the health data screen stayed there indefinitely.
 *
 * Now LoginActivity starts a session, every protected screen (see
 * SecureActivity) checks it when it is created or resumed, user touches
 * refresh it, and it expires after {@link #TIMEOUT_MILLIS} without
 * interaction. The session is held in memory only, so it also ends when
 * Android stops the app's process; a fresh launch always requires a login.
 *
 * Methods are synchronized because the session can be read from the main
 * thread while a background login is starting it.
 */
public final class SessionManager {

    /** Inactivity limit before the user must log in again. */
    public static final long TIMEOUT_MILLIS = 15L * 60L * 1000L;

    public static final long NO_USER = -1;

    /** What a protected screen should do. */
    public enum State {
        /** Signed in and within the inactivity limit. */
        ACTIVE,
        /** Was signed in, but the inactivity limit passed. */
        EXPIRED,
        /** Nobody is signed in. */
        SIGNED_OUT
    }

    private static SessionManager instance;

    private final Clock clock;
    private long userId = NO_USER;
    private long lastActivityMillis;

    /** The app-wide session. */
    public static synchronized SessionManager getInstance() {
        if (instance == null) {
            instance = new SessionManager(Clock.SYSTEM);
        }
        return instance;
    }

    /** Separate instances with a fake clock are used by unit tests. */
    public SessionManager(Clock clock) {
        this.clock = clock;
    }

    /** Begins a session for a user who has just authenticated. */
    public synchronized void start(long userId) {
        this.userId = userId;
        this.lastActivityMillis = clock.nowMillis();
    }

    /**
     * Reports the session state, ending the session first if it has timed
     * out. Checking does not count as activity; only {@link #touch()} does.
     */
    public synchronized State check() {
        if (userId == NO_USER) {
            return State.SIGNED_OUT;
        }
        if (clock.nowMillis() - lastActivityMillis >= TIMEOUT_MILLIS) {
            end();
            return State.EXPIRED;
        }
        return State.ACTIVE;
    }

    /**
     * Records user activity, pushing the timeout back. Ignored when signed
     * out, and ignored once the timeout has passed: a tap after 15 idle
     * minutes must not revive a session that has already expired, even if
     * the screen stayed on and check() has not run yet.
     */
    public synchronized void touch() {
        if (userId == NO_USER) {
            return;
        }
        long now = clock.nowMillis();
        if (now - lastActivityMillis < TIMEOUT_MILLIS) {
            lastActivityMillis = now;
        }
    }

    /** The signed-in user's id, or {@link #NO_USER}. Call check() first. */
    public synchronized long getUserId() {
        return userId;
    }

    /** Logs out. Safe to call when already signed out. */
    public synchronized void end() {
        userId = NO_USER;
        lastActivityMillis = 0;
    }
}
