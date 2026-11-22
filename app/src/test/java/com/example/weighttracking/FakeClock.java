/*
 * File:     FakeClock.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  2.0 (Enhancement One: software design and engineering)
 * Purpose:  A clock tests can set and advance.
 */
package com.example.weighttracking;

import com.example.weighttracking.domain.Clock;

/** Starts at a fixed instant (Nov 12, 2026 12:00 UTC) and moves only when told. */
public class FakeClock implements Clock {

    public static final long START = 1_794_484_800_000L;

    private long now = START;

    @Override
    public long nowMillis() {
        return now;
    }

    public void advanceMinutes(long minutes) {
        now += minutes * 60_000L;
    }

    public void advanceMillis(long millis) {
        now += millis;
    }
}
