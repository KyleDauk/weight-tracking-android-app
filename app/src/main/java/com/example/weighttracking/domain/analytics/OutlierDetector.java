/*
 * File:     OutlierDetector.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  3.0 (Enhancement Two: algorithms and data structures)
 * Purpose:  Flags a new weight that is probably a typing mistake, using
 *           Welford's online mean and variance (O(1) per reading).
 *
 *           Complexity (m = readings compared, at most 30):
 *             check ......... O(log n + m) time, O(1) extra space
 */
package com.example.weighttracking.domain.analytics;

import com.example.weighttracking.domain.analytics.WeightHistory.Point;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Catches values such as 1850 instead of 185.0 before they are saved.
 *
 * InputValidator already rejects anything outside 50 to 1,000 lb, but a
 * slip such as 158 for 185 passes that check and would distort the moving
 * average and the projected goal date. This check compares the new value
 * with the user's own recent history and asks for confirmation when it is
 * unusual. It never blocks a real reading: the user can always confirm.
 *
 * Rules:
 * <ul>
 *   <li>With at least 7 earlier readings: flag a value more than 3 standard
 *       deviations from the mean of the last 30. For a normal distribution
 *       that is about 0.3% of genuine readings.</li>
 *   <li>The standard deviation is given a floor of 1 lb. Someone whose last
 *       readings were all exactly 200.0 has a deviation of 0, and without a
 *       floor any change at all would be flagged.</li>
 *   <li>With fewer than 7 earlier readings, a standard deviation is not
 *       meaningful, so the value is compared with the nearest earlier
 *       reading and flagged if it moved more than 5 lb per day elapsed.</li>
 * </ul>
 */
public final class OutlierDetector {

    public static final int MIN_HISTORY_FOR_STATS = 7;
    public static final int LOOKBACK_READINGS = 30;
    public static final double SIGMA_LIMIT = 3.0;
    public static final double MIN_STD_DEV_LB = 1.0;
    public static final double MAX_DAILY_CHANGE_LB = 5.0;

    private OutlierDetector() {
    }

    /**
     * Welford's online algorithm for mean and variance.
     *
     * The textbook formula, variance = (sum of squares - n * mean^2) / (n-1),
     * subtracts two large, nearly equal numbers. For weights around 200 lb
     * that cancels most significant digits. Welford updates the mean and the
     * sum of squared differences (m2) incrementally, which stays accurate,
     * needs one pass, and uses O(1) memory and O(1) time per value.
     */
    public static final class RunningStats {
        private long count;
        private double mean;
        private double m2;

        /** Adds one value. O(1). */
        public void add(double value) {
            count++;
            double delta = value - mean;
            mean += delta / count;
            m2 += delta * (value - mean);
        }

        public long count() {
            return count;
        }

        public double mean() {
            return mean;
        }

        /** Sample variance (n - 1 denominator); 0 for fewer than 2 values. */
        public double variance() {
            return count < 2 ? 0 : m2 / (count - 1);
        }

        public double standardDeviation() {
            return Math.sqrt(variance());
        }
    }

    /**
     * Decides whether a value should be confirmed before saving.
     *
     * @param history   the user's existing readings
     * @param entryId   the row being edited (excluded from its own baseline),
     *                  or -1 when adding
     * @param date      the date of the new value
     * @param value     the new value in pounds
     * @return true if the value looks like a typing mistake
     */
    public static boolean isLikelyTypo(WeightHistory history, long entryId,
                                       LocalDate date, double value) {
        List<Point> earlier = history.recentBefore(date, LOOKBACK_READINGS, entryId);
        if (earlier.isEmpty()) {
            return false;
        }

        if (earlier.size() >= MIN_HISTORY_FOR_STATS) {
            RunningStats stats = new RunningStats();
            for (Point p : earlier) {
                stats.add(p.weight);
            }
            double sigma = Math.max(stats.standardDeviation(), MIN_STD_DEV_LB);
            return Math.abs(value - stats.mean()) > SIGMA_LIMIT * sigma;
        }

        // Too little history for statistics: compare with the nearest
        // earlier reading (earlier is newest first).
        Point previous = earlier.get(0);
        long days = Math.max(1, ChronoUnit.DAYS.between(previous.date, date));
        return Math.abs(value - previous.weight) > MAX_DAILY_CHANGE_LB * days;
    }
}
