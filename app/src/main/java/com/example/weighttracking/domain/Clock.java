/*
 * File:     Clock.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  2.0 (Enhancement One: software design and engineering)
 * Purpose:  A replaceable source of the current time.
 */
package com.example.weighttracking.domain;

/**
 * Supplies the current time in epoch milliseconds.
 *
 * Login lockout, session timeout, and the "no future dates" rule all depend
 * on the current time. Reading it through this interface instead of calling
 * System.currentTimeMillis() directly lets unit tests move time forward
 * deterministically (for example, to prove a lockout expires after exactly
 * 15 minutes) without sleeping.
 */
public interface Clock {

    /** The production clock, backed by the system wall clock. */
    Clock SYSTEM = System::currentTimeMillis;

    /** Current time in milliseconds since the Unix epoch. */
    long nowMillis();
}
