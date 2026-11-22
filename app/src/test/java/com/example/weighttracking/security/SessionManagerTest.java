/*
 * File:     SessionManagerTest.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  2.0 (Enhancement One: software design and engineering)
 * Purpose:  Unit tests for session start, inactivity timeout, and logout.
 */
package com.example.weighttracking.security;

import static org.junit.Assert.assertEquals;

import com.example.weighttracking.FakeClock;
import com.example.weighttracking.security.SessionManager.State;

import org.junit.Before;
import org.junit.Test;

public class SessionManagerTest {

    private FakeClock clock;
    private SessionManager session;

    @Before
    public void setUp() {
        clock = new FakeClock();
        session = new SessionManager(clock);
    }

    @Test
    public void startsSignedOut() {
        assertEquals(State.SIGNED_OUT, session.check());
        assertEquals(SessionManager.NO_USER, session.getUserId());
    }

    @Test
    public void startHoldsTheUser() {
        session.start(42);
        assertEquals(State.ACTIVE, session.check());
        assertEquals(42, session.getUserId());
    }

    @Test
    public void expiresAfterFifteenIdleMinutes() {
        session.start(42);
        clock.advanceMillis(SessionManager.TIMEOUT_MILLIS - 1);
        assertEquals(State.ACTIVE, session.check());

        clock.advanceMillis(1);
        assertEquals(State.EXPIRED, session.check());
        // Expiry ends the session, so the user id is gone.
        assertEquals(SessionManager.NO_USER, session.getUserId());
        assertEquals(State.SIGNED_OUT, session.check());
    }

    @Test
    public void activityPushesTheTimeoutBack() {
        session.start(42);
        clock.advanceMinutes(10);
        session.touch();
        clock.advanceMinutes(10);
        assertEquals("20 minutes total, but only 10 since the last touch",
                State.ACTIVE, session.check());
    }

    @Test
    public void checkingIsNotActivity() {
        session.start(42);
        clock.advanceMinutes(10);
        session.check();
        clock.advanceMinutes(5);
        assertEquals(State.EXPIRED, session.check());
    }

    @Test
    public void logoutEndsTheSession() {
        session.start(42);
        session.end();
        assertEquals(State.SIGNED_OUT, session.check());
    }

    @Test
    public void touchAfterTimeoutDoesNotReviveTheSession() {
        session.start(42);
        // The screen stayed on, so check() did not run before the next tap.
        clock.advanceMinutes(20);
        session.touch();
        assertEquals(State.EXPIRED, session.check());
        assertEquals(SessionManager.NO_USER, session.getUserId());
    }

    @Test
    public void touchWhileSignedOutDoesNotStartASession() {
        session.touch();
        assertEquals(State.SIGNED_OUT, session.check());
    }
}
