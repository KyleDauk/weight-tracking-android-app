/*
 * File:     LoginViewModelTest.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  2.0 (Enhancement One: software design and engineering)
 * Purpose:  Unit tests for LoginViewModel state, messages, and session start.
 */
package com.example.weighttracking.viewmodel;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;

import com.example.weighttracking.FakeClock;
import com.example.weighttracking.R;
import com.example.weighttracking.security.AuthService;
import com.example.weighttracking.security.InMemoryUserStore;
import com.example.weighttracking.security.PasswordHasher;
import com.example.weighttracking.security.SessionManager;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;

public class LoginViewModelTest {

    /** Makes LiveData deliver immediately on the test thread. */
    @Rule
    public InstantTaskExecutorRule instantLiveData = new InstantTaskExecutorRule();

    private FakeClock clock;
    private SessionManager session;
    private LoginViewModel viewModel;

    /** Holds background work until the test releases it, to observe "busy". */
    private final List<Runnable> pendingIo = new ArrayList<>();

    @Before
    public void setUp() {
        clock = new FakeClock();
        session = new SessionManager(clock);
        AuthService auth = new AuthService(new InMemoryUserStore(),
                new PasswordHasher(1_000, new SecureRandom()), clock);
        Executor queuedIo = pendingIo::add;
        Executor main = Runnable::run;
        viewModel = new LoginViewModel(auth, session, queuedIo, main, clock);
    }

    private void runIo() {
        while (!pendingIo.isEmpty()) {
            pendingIo.remove(0).run();
        }
    }

    @Test
    public void registerSignsInAndStartsSession() {
        viewModel.register("JohnDoe", "Password1");
        assertTrue("Buttons disabled while hashing", viewModel.isBusy().getValue());

        runIo();
        assertFalse(viewModel.isBusy().getValue());
        Long id = viewModel.getSignedIn().getValue().getIfNotHandled();
        assertEquals(Long.valueOf(1), id);
        assertEquals(SessionManager.State.ACTIVE, session.check());
        assertEquals(1, session.getUserId());
    }

    @Test
    public void secondTapWhileBusyIsIgnored() {
        viewModel.register("JohnDoe", "Password1");
        viewModel.register("JohnDoe", "Password1");
        assertEquals(1, pendingIo.size());
    }

    @Test
    public void wrongPasswordShowsGenericMessage() {
        viewModel.register("JohnDoe", "Password1");
        runIo();
        session.end();

        viewModel.logIn("JohnDoe", "Wrong1234");
        runIo();
        assertEquals(R.string.login_error_invalid, viewModel.getError().getValue().textRes);
        assertEquals(SessionManager.State.SIGNED_OUT, session.check());
    }

    @Test
    public void weakPasswordShowsTheSpecificRule() {
        viewModel.register("JohnDoe", "Password");
        runIo();
        assertEquals(R.string.login_error_password_mix, viewModel.getError().getValue().textRes);
    }

    @Test
    public void lockoutMessageIncludesMinutesRemaining() {
        viewModel.register("JohnDoe", "Password1");
        runIo();
        for (int i = 0; i < 5; i++) {
            viewModel.logIn("JohnDoe", "Wrong1234");
            runIo();
        }
        LoginViewModel.Message m = viewModel.getError().getValue();
        assertEquals(R.string.login_error_locked, m.textRes);
        assertEquals(15, m.arg);
    }

    @Test
    public void clearErrorRemovesMessage() {
        viewModel.logIn("", "");
        runIo();
        assertEquals(R.string.login_error_empty, viewModel.getError().getValue().textRes);
        viewModel.clearError();
        assertNull(viewModel.getError().getValue());
    }
}
