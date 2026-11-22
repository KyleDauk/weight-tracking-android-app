/*
 * File:     InputValidatorTest.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  2.0 (Enhancement One: software design and engineering)
 * Purpose:  Unit tests for every validation rule, including boundaries.
 */
package com.example.weighttracking.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.weighttracking.domain.InputValidator.Problem;

import org.junit.Test;

import java.util.Calendar;

public class InputValidatorTest {

    // ---------- weight ----------

    @Test
    public void weightAcceptsRangeBoundaries() {
        assertTrue(InputValidator.parseWeight("50").isValid());
        assertTrue(InputValidator.parseWeight("1000").isValid());
        assertEquals(205.6, InputValidator.parseWeight(" 205.6 ").getValue(), 1e-9);
    }

    @Test
    public void weightRejectsJustOutsideRange() {
        assertEquals(Problem.WEIGHT_OUT_OF_RANGE, InputValidator.parseWeight("49.9").getProblem());
        assertEquals(Problem.WEIGHT_OUT_OF_RANGE, InputValidator.parseWeight("1000.1").getProblem());
        assertEquals(Problem.WEIGHT_OUT_OF_RANGE, InputValidator.parseWeight("0").getProblem());
        assertEquals(Problem.WEIGHT_OUT_OF_RANGE, InputValidator.parseWeight("-180").getProblem());
    }

    @Test
    public void weightRejectsEmptyAndNonNumbers() {
        assertEquals(Problem.REQUIRED, InputValidator.parseWeight("").getProblem());
        assertEquals(Problem.REQUIRED, InputValidator.parseWeight("   ").getProblem());
        assertEquals(Problem.REQUIRED, InputValidator.parseWeight(null).getProblem());
        assertEquals(Problem.NOT_A_NUMBER, InputValidator.parseWeight("abc").getProblem());
        assertEquals(Problem.NOT_A_NUMBER, InputValidator.parseWeight("1.2.3").getProblem());
    }

    @Test
    public void weightRejectsNaNAndInfinity() {
        // Double.parseDouble accepts these strings, so they need explicit checks.
        assertEquals(Problem.NOT_A_NUMBER, InputValidator.parseWeight("NaN").getProblem());
        assertEquals(Problem.NOT_A_NUMBER, InputValidator.parseWeight("Infinity").getProblem());
    }

    @Test
    public void weightRejectsSqlInjectionText() {
        assertFalse(InputValidator.parseWeight("180); DROP TABLE weights;--").isValid());
    }

    // ---------- measurements and height ----------

    @Test
    public void measurementRanges() {
        assertTrue(InputValidator.parseWaist("34").isValid());
        assertEquals(Problem.WAIST_OUT_OF_RANGE, InputValidator.parseWaist("340").getProblem());
        assertTrue(InputValidator.parseHip("40").isValid());
        assertEquals(Problem.HIP_OUT_OF_RANGE, InputValidator.parseHip("4").getProblem());
        assertTrue(InputValidator.parseHeight("70").isValid());
        assertEquals(Problem.HEIGHT_OUT_OF_RANGE, InputValidator.parseHeight("7").getProblem());
    }

    // ---------- dates ----------

    @Test
    public void todayAndPastDatesAreAccepted() {
        Calendar today = day(2026, Calendar.NOVEMBER, 12);
        today.set(Calendar.HOUR_OF_DAY, 8);
        Calendar laterToday = day(2026, Calendar.NOVEMBER, 12);
        laterToday.set(Calendar.HOUR_OF_DAY, 23);
        assertEquals(Problem.NONE, InputValidator.checkNotInFuture(laterToday, today));
        assertEquals(Problem.NONE,
                InputValidator.checkNotInFuture(day(2025, Calendar.JANUARY, 1), today));
    }

    @Test
    public void futureDateIsRejected() {
        Calendar today = day(2026, Calendar.NOVEMBER, 12);
        assertEquals(Problem.FUTURE_DATE,
                InputValidator.checkNotInFuture(day(2026, Calendar.NOVEMBER, 13), today));
        assertEquals(Problem.FUTURE_DATE,
                InputValidator.checkNotInFuture(day(2027, Calendar.JANUARY, 1), today));
        assertEquals(Problem.REQUIRED, InputValidator.checkNotInFuture(null, today));
    }

    // ---------- account fields ----------

    @Test
    public void usernameFormat() {
        assertEquals(Problem.NONE, InputValidator.checkUsername("JohnDoe"));
        assertEquals(Problem.NONE, InputValidator.checkUsername("kyle.dauk_99"));
        assertEquals(Problem.USERNAME_FORMAT, InputValidator.checkUsername("jo"));
        assertEquals(Problem.USERNAME_FORMAT, InputValidator.checkUsername("john doe"));
        assertEquals(Problem.USERNAME_FORMAT, InputValidator.checkUsername("john';--"));
        assertEquals(Problem.REQUIRED, InputValidator.checkUsername(""));
    }

    @Test
    public void passwordPolicy() {
        assertEquals(Problem.NONE, InputValidator.checkNewPassword("Password1"));
        assertEquals(Problem.PASSWORD_TOO_SHORT, InputValidator.checkNewPassword("Pass1"));
        assertEquals(Problem.PASSWORD_NEEDS_LETTER_AND_DIGIT,
                InputValidator.checkNewPassword("Password"));
        assertEquals(Problem.PASSWORD_NEEDS_LETTER_AND_DIGIT,
                InputValidator.checkNewPassword("12345678"));
        assertEquals(Problem.REQUIRED, InputValidator.checkNewPassword(""));

        StringBuilder longPw = new StringBuilder("a1");
        while (longPw.length() <= InputValidator.MAX_PASSWORD_LENGTH) {
            longPw.append('x');
        }
        assertEquals(Problem.PASSWORD_TOO_LONG, InputValidator.checkNewPassword(longPw.toString()));
    }

    private static Calendar day(int year, int month, int dayOfMonth) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(year, month, dayOfMonth);
        return c;
    }
}
