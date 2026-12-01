/*
 * File:     UserProfile.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases).
 *           Earlier: 2.0 (Enhancement One) and 1.0 (CS 360, Mobile
 *           Architecture and Programming, August 2026).
 * Purpose:  Model for the user's profile: name, sex, birth date, training
 *           goal, and height.
 */
package com.example.weighttracking.data;

import java.util.Calendar;

/**
 * The person using the app: name, sex, date of birth, and training goal.
 *
 * The Project One proposal names three user types who read the same data for
 * different reasons. Asking which one someone is turns that analysis into
 * something the app can act on, and sex is needed to interpret waist-to-hip
 * ratio, whose risk thresholds differ.
 *
 * Backed by the profile table:
 * (id, user_id, display_name, sex, birth_year, birth_month, birth_day,
 * training_goal, height_inches). Height lives here because BMI is a
 * property of the profile rather than of any single measurement.
 *
 * Version 2.0 removed the phone number field. It existed only so the app
 * could text the user, and SMS was replaced with a local notification that
 * needs no personal contact data (data minimization).
 */
public class UserProfile {

    /** Sex as it affects waist-to-hip ratio thresholds. */
    public enum Sex {
        UNSPECIFIED,
        MALE,
        FEMALE
    }

    /** Training goal, drawn from the user types described in the proposal. */
    public enum TrainingGoal {
        LOSE_WEIGHT,
        BUILD_MUSCLE,
        TONE_UP,
        NEW_TO_TRAINING,
        RECOMPOSITION
    }

    /** Height used for BMI until the user enters their own. */
    public static final double DEFAULT_HEIGHT_INCHES = 70.0;

    private String displayName = "";
    private Sex sex = Sex.UNSPECIFIED;
    private TrainingGoal goal = TrainingGoal.LOSE_WEIGHT;

    /** -1 in any field means no date of birth has been entered. */
    private int birthYear = -1;
    private int birthMonth = -1;
    private int birthDay = -1;

    /** Used for BMI. Defaults to a plausible adult height so a first-time
     *  user without a saved profile still gets a BMI estimate. */
    private double heightInches = DEFAULT_HEIGHT_INCHES;

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName == null ? "" : displayName.trim();
    }

    public Sex getSex() {
        return sex;
    }

    public void setSex(Sex sex) {
        this.sex = sex;
    }

    public TrainingGoal getGoal() {
        return goal;
    }

    public void setGoal(TrainingGoal goal) {
        this.goal = goal;
    }

    public boolean hasBirthDate() {
        return birthYear > 0 && birthMonth >= 0 && birthDay > 0;
    }

    public int getBirthYear() {
        return birthYear;
    }

    public int getBirthMonth() {
        return birthMonth;
    }

    public int getBirthDay() {
        return birthDay;
    }

    public void setBirthDate(int year, int month, int day) {
        this.birthYear = year;
        this.birthMonth = month;
        this.birthDay = day;
    }

    /**
     * Whole years elapsed, decrementing when this year's birthday has not
     * arrived yet. Returns -1 when no date of birth is set.
     */
    public int getAgeYears() {
        if (!hasBirthDate()) {
            return -1;
        }
        Calendar today = Calendar.getInstance();
        int age = today.get(Calendar.YEAR) - birthYear;

        int monthNow = today.get(Calendar.MONTH);
        int dayNow = today.get(Calendar.DAY_OF_MONTH);
        if (monthNow < birthMonth || (monthNow == birthMonth && dayNow < birthDay)) {
            age--;
        }
        return Math.max(age, 0);
    }

    public double getHeightInches() {
        return heightInches;
    }

    public void setHeightInches(double heightInches) {
        this.heightInches = heightInches;
    }
}
