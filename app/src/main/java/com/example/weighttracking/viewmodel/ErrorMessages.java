/*
 * File:     ErrorMessages.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases).
 *           Version 2.0 added this class in Enhancement One.
 * Purpose:  Maps validation problems to the string resources shown to users.
 */
package com.example.weighttracking.viewmodel;

import androidx.annotation.StringRes;

import com.example.weighttracking.R;
import com.example.weighttracking.domain.InputValidator.Problem;
import com.example.weighttracking.domain.csv.WeightCsv;

/**
 * Turns an {@link Problem} into user-facing text.
 *
 * InputValidator stays free of Android types so it can be unit tested on the
 * JVM; this class is the boundary where a rule becomes a message. Keeping
 * all of the mappings in one switch means every screen words the same
 * problem the same way.
 */
public final class ErrorMessages {

    private ErrorMessages() {
    }

    /** @return a string resource id, or null when there is no problem */
    @StringRes
    public static Integer forProblem(Problem problem) {
        switch (problem) {
            case NONE:
                return null;
            case REQUIRED:
                return R.string.error_value_required;
            case NOT_A_NUMBER:
                return R.string.error_not_a_number;
            case WEIGHT_OUT_OF_RANGE:
                return R.string.error_weight_range;
            case WAIST_OUT_OF_RANGE:
                return R.string.error_waist_range;
            case HIP_OUT_OF_RANGE:
                return R.string.error_hip_range;
            case HEIGHT_OUT_OF_RANGE:
                return R.string.error_height_range;
            case FUTURE_DATE:
                return R.string.error_date_future;
            case USERNAME_FORMAT:
                return R.string.login_error_username_format;
            case PASSWORD_TOO_SHORT:
                return R.string.login_error_password_short;
            case PASSWORD_TOO_LONG:
                return R.string.login_error_password_long;
            case PASSWORD_NEEDS_LETTER_AND_DIGIT:
                return R.string.login_error_password_mix;
            default:
                return R.string.error_value_required;
        }
    }

    /** Version 4.0: why a whole CSV file was refused. */
    @StringRes
    public static int forFileProblem(WeightCsv.FileProblem problem) {
        switch (problem) {
            case EMPTY:
                return R.string.csv_file_empty;
            case MISSING_HEADER:
                return R.string.csv_file_no_header;
            case TOO_LARGE:
                return R.string.csv_file_too_large;
            case TOO_MANY_ROWS:
                return R.string.csv_file_too_many_rows;
            case NONE:
            default:
                return R.string.data_import_failed;
        }
    }

    /** Version 4.0: why one CSV row was skipped. */
    @StringRes
    public static int forRowProblem(WeightCsv.RowProblem problem) {
        switch (problem) {
            case WRONG_COLUMN_COUNT:
                return R.string.csv_row_columns;
            case BAD_DATE:
                return R.string.csv_row_bad_date;
            case FUTURE_DATE:
                return R.string.csv_row_future_date;
            case BAD_NUMBER:
                return R.string.csv_row_bad_number;
            case OUT_OF_RANGE:
                return R.string.csv_row_out_of_range;
            case DUPLICATE_IN_FILE:
                return R.string.csv_row_duplicate;
            case ALREADY_LOGGED:
            default:
                return R.string.csv_row_already_logged;
        }
    }
}
