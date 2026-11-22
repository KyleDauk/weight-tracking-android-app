/*
 * File:     HealthMetrics.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  2.0 (Enhancement One: software design and engineering).
 *           Version 1.0 written for CS 360, Mobile Architecture and
 *           Programming (August 2026).
 * Purpose:  BMI and waist-to-hip ratio formulas and their category thresholds.
 */
package com.example.weighttracking.domain;

import com.example.weighttracking.R;
import com.example.weighttracking.data.UserProfile;

/**
 * Body metric calculations, kept out of the activities so the formulas and
 * their thresholds sit in one reviewable place.
 */
public final class HealthMetrics {

    private HealthMetrics() {
    }

    /** Imperial BMI: 703 * pounds / inches squared. */
    public static double bmi(double weightPounds, double heightInches) {
        if (heightInches <= 0) {
            return 0;
        }
        return 703.0 * weightPounds / (heightInches * heightInches);
    }

    /**
     * CDC adult BMI ranges. These do not vary by sex or age: an adult BMI of
     * 27 falls in the same category regardless of who it belongs to. Sex
     * affects waist-to-hip thresholds, not this.
     */
    public static int bmiCategoryRes(double bmi) {
        if (bmi < 18.5) {
            return R.string.bmi_underweight;
        } else if (bmi < 25.0) {
            return R.string.bmi_healthy;
        } else if (bmi < 30.0) {
            return R.string.bmi_overweight;
        } else {
            return R.string.bmi_obesity;
        }
    }

    /** Waist circumference divided by hip circumference. */
    public static double waistToHipRatio(double waistInches, double hipInches) {
        if (hipInches <= 0) {
            return 0;
        }
        return waistInches / hipInches;
    }

    /**
     * Waist-to-hip ratio bands from the World Health Organization, which set
     * different thresholds for men and women: substantially increased risk
     * begins at 0.90 for men and 0.85 for women.
     *
     * With no sex recorded the app returns a neutral label rather than
     * guessing, since applying the wrong threshold would misreport the result.
     */
    public static int whrCategoryRes(double ratio, UserProfile.Sex sex) {
        if (sex == UserProfile.Sex.MALE) {
            return ratio >= 0.90 ? R.string.whr_elevated : R.string.whr_low;
        } else if (sex == UserProfile.Sex.FEMALE) {
            return ratio >= 0.85 ? R.string.whr_elevated : R.string.whr_low;
        }
        return R.string.whr_needs_sex;
    }
}
