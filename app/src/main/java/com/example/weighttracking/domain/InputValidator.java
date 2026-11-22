/*
 * File:     InputValidator.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  2.0 (Enhancement One: software design and engineering)
 * Purpose:  Centralized validation rules for every value a user can enter.
 */
package com.example.weighttracking.domain;

import java.util.Calendar;
import java.util.regex.Pattern;

/**
 * Validation rules shared by every screen.
 *
 * In version 1.0 each Activity repeated its own "empty, then parse, then
 * greater than zero" checks, so a weight of 0.1 or 99,999 lb was accepted and
 * a future date could be saved. Every rule now lives here, returns a
 * {@link Problem} instead of a UI string, and is covered by unit tests. The
 * UI layer maps a Problem to a message (see ErrorMessages), which keeps this
 * class free of Android dependencies.
 *
 * Validating on input is also a security control: values reach SQLite only
 * after they have been parsed and range-checked, and every query still uses
 * bound parameters as a second layer.
 */
public final class InputValidator {

    /** What is wrong with a value, or NONE when it is acceptable. */
    public enum Problem {
        NONE,
        REQUIRED,
        NOT_A_NUMBER,
        WEIGHT_OUT_OF_RANGE,
        WAIST_OUT_OF_RANGE,
        HIP_OUT_OF_RANGE,
        HEIGHT_OUT_OF_RANGE,
        FUTURE_DATE,
        USERNAME_FORMAT,
        PASSWORD_TOO_SHORT,
        PASSWORD_TOO_LONG,
        PASSWORD_NEEDS_LETTER_AND_DIGIT
    }

    /** The outcome of parsing a number: either a value or a Problem. */
    public static final class NumberResult {
        private final Problem problem;
        private final double value;

        private NumberResult(Problem problem, double value) {
            this.problem = problem;
            this.value = value;
        }

        public boolean isValid() {
            return problem == Problem.NONE;
        }

        public Problem getProblem() {
            return problem;
        }

        /** Only meaningful when {@link #isValid()} is true. */
        public double getValue() {
            return value;
        }
    }

    // Plausible adult ranges. They reject typing mistakes (an extra zero,
    // a misplaced decimal point) without rejecting any real adult value.
    public static final double MIN_WEIGHT_LB = 50.0;
    public static final double MAX_WEIGHT_LB = 1000.0;
    public static final double MIN_WAIST_IN = 15.0;
    public static final double MAX_WAIST_IN = 100.0;
    public static final double MIN_HIP_IN = 20.0;
    public static final double MAX_HIP_IN = 100.0;
    public static final double MIN_HEIGHT_IN = 36.0;
    public static final double MAX_HEIGHT_IN = 96.0;

    public static final int MIN_PASSWORD_LENGTH = 8;

    /** Upper bound so a pasted multi-megabyte string cannot make the slow
     *  password hash run for an unbounded time (a denial-of-service guard). */
    public static final int MAX_PASSWORD_LENGTH = 128;

    /** 3 to 30 letters, digits, dots, underscores, or hyphens. */
    private static final Pattern USERNAME = Pattern.compile("^[A-Za-z0-9._-]{3,30}$");

    private static final Pattern HAS_LETTER = Pattern.compile(".*[A-Za-z].*");
    private static final Pattern HAS_DIGIT = Pattern.compile(".*[0-9].*");

    private InputValidator() {
    }

    /** Body weight or goal weight, in pounds. */
    public static NumberResult parseWeight(String text) {
        return parseInRange(text, MIN_WEIGHT_LB, MAX_WEIGHT_LB, Problem.WEIGHT_OUT_OF_RANGE);
    }

    /** Waist circumference, in inches. */
    public static NumberResult parseWaist(String text) {
        return parseInRange(text, MIN_WAIST_IN, MAX_WAIST_IN, Problem.WAIST_OUT_OF_RANGE);
    }

    /** Hip circumference, in inches. */
    public static NumberResult parseHip(String text) {
        return parseInRange(text, MIN_HIP_IN, MAX_HIP_IN, Problem.HIP_OUT_OF_RANGE);
    }

    /** Standing height, in inches. */
    public static NumberResult parseHeight(String text) {
        return parseInRange(text, MIN_HEIGHT_IN, MAX_HEIGHT_IN, Problem.HEIGHT_OUT_OF_RANGE);
    }

    /**
     * Rejects a date later than today. Comparison is by calendar day, so any
     * time on today's date is accepted.
     */
    public static Problem checkNotInFuture(Calendar date, Calendar today) {
        if (date == null) {
            return Problem.REQUIRED;
        }
        if (dayKey(date) > dayKey(today)) {
            return Problem.FUTURE_DATE;
        }
        return Problem.NONE;
    }

    /** Username format used when creating an account. */
    public static Problem checkUsername(String username) {
        if (username == null || username.trim().isEmpty()) {
            return Problem.REQUIRED;
        }
        return USERNAME.matcher(username).matches() ? Problem.NONE : Problem.USERNAME_FORMAT;
    }

    /**
     * Password policy for new accounts: 8 to 128 characters with at least one
     * letter and one digit. Existing accounts are not re-checked at login, so
     * tightening the policy never locks anyone out.
     */
    public static Problem checkNewPassword(String password) {
        if (password == null || password.isEmpty()) {
            return Problem.REQUIRED;
        }
        if (password.length() < MIN_PASSWORD_LENGTH) {
            return Problem.PASSWORD_TOO_SHORT;
        }
        if (password.length() > MAX_PASSWORD_LENGTH) {
            return Problem.PASSWORD_TOO_LONG;
        }
        if (!HAS_LETTER.matcher(password).matches() || !HAS_DIGIT.matcher(password).matches()) {
            return Problem.PASSWORD_NEEDS_LETTER_AND_DIGIT;
        }
        return Problem.NONE;
    }

    /**
     * Shared parse-then-range-check used by every numeric field. NaN and
     * infinity are rejected explicitly because Double.parseDouble accepts the
     * strings "NaN" and "Infinity".
     */
    private static NumberResult parseInRange(String text, double min, double max,
                                             Problem outOfRange) {
        if (text == null || text.trim().isEmpty()) {
            return new NumberResult(Problem.REQUIRED, 0);
        }
        double value;
        try {
            value = Double.parseDouble(text.trim());
        } catch (NumberFormatException e) {
            return new NumberResult(Problem.NOT_A_NUMBER, 0);
        }
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            return new NumberResult(Problem.NOT_A_NUMBER, 0);
        }
        if (value < min || value > max) {
            return new NumberResult(outOfRange, value);
        }
        return new NumberResult(Problem.NONE, value);
    }

    /** yyyymmdd as one comparable integer, ignoring the time of day. */
    private static int dayKey(Calendar c) {
        return c.get(Calendar.YEAR) * 10000
                + (c.get(Calendar.MONTH) + 1) * 100
                + c.get(Calendar.DAY_OF_MONTH);
    }
}
