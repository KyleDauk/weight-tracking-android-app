/*
 * File:     AppContainer.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  2.0 (Enhancement One: software design and engineering)
 * Purpose:  Creates and holds the app's shared objects (manual dependency
 *           injection).
 */
package com.example.weighttracking.data;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.VisibleForTesting;

import com.example.weighttracking.domain.Clock;
import com.example.weighttracking.security.AuthService;
import com.example.weighttracking.security.PasswordHasher;
import com.example.weighttracking.security.SessionManager;

import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The one place that decides which concrete classes the app uses.
 *
 * Each class receives its dependencies through its constructor instead of
 * creating them, so tests can pass fakes. This container does that wiring
 * for the real app. It is a small, hand-written alternative to a dependency
 * injection framework such as Hilt, which would be overkill at this size.
 */
public final class AppContainer {

    private static AppContainer instance;

    /** One background thread: SQLite allows one writer at a time anyway, and
     *  a single thread keeps writes in the order the user made them. */
    private final ExecutorService io = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "weight-tracking-io");
        t.setDaemon(true);
        return t;
    });

    private final Executor main;
    private final TrackerRepository repository;
    private final AuthService authService;

    public static synchronized AppContainer get(Context context) {
        if (instance == null) {
            instance = new AppContainer(context.getApplicationContext());
        }
        return instance;
    }

    /**
     * Discards the shared container, its database connection, and any
     * session, so each Robolectric test starts from a clean app.
     */
    @VisibleForTesting
    public static synchronized void resetForTesting() {
        if (instance != null) {
            instance.io.shutdownNow();
            instance = null;
        }
        DatabaseHelper.resetInstanceForTesting();
        SessionManager.getInstance().end();
    }

    private AppContainer(Context appContext) {
        Handler mainHandler = new Handler(Looper.getMainLooper());
        main = mainHandler::post;

        DatabaseHelper db = DatabaseHelper.getInstance(appContext);
        repository = new SqliteTrackerRepository(db, io, main);
        authService = new AuthService(db, new PasswordHasher(), Clock.SYSTEM);
    }

    public TrackerRepository repository() {
        return repository;
    }

    public AuthService authService() {
        return authService;
    }

    public SessionManager sessionManager() {
        return SessionManager.getInstance();
    }

    /** Background executor for work that is not a repository call (login). */
    public Executor ioExecutor() {
        return io;
    }

    public Executor mainExecutor() {
        return main;
    }
}
