/*
 * File:     TrendAnalyzer.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  3.0 (Enhancement Two: algorithms and data structures)
 * Purpose:  Trend analytics over a WeightHistory: a sliding-window moving
 *           average and a one-pass least-squares regression that projects
 *           the date the goal weight will be reached.
 *
 *           Complexity (k = entries in the window, w = window length):
 *             moving average ........ O(k) time, O(1) extra space
 *               (recomputing each window from scratch is O(k * w))
 *             regression ............ O(k) time, O(1) extra space
 *             goal projection ....... O(1) after the regression
 */
package com.example.weighttracking.domain.analytics;

import com.example.weighttracking.domain.analytics.WeightHistory.Point;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Turns raw readings into the numbers a user actually wants: "what is my
 * real weight once daily noise is smoothed out?" and "when will I reach my
 * goal at this pace?". Pure Java with no Android types, so every result is
 * checked by unit tests against hand-calculated values.
 */
public final class TrendAnalyzer {

    /** Days in the moving-average window (today plus the 6 days before). */
    public static final int AVERAGE_WINDOW_DAYS = 7;

    /**
     * Only the most recent 30 days feed the projection. Weight loss rarely
     * follows one straight line for months, so an older window would let
     * last season's pace distort this month's estimate.
     */
    public static final int PROJECTION_WINDOW_DAYS = 30;

    /** Slopes smaller than this (lb per day, about 0.07 lb per week) count as flat. */
    static final double FLAT_SLOPE_LB_PER_DAY = 0.01;

    /** Projections further out than this are reported as "not within 2 years". */
    static final long MAX_PROJECTION_DAYS = 730;

    private TrendAnalyzer() {
    }

    // ------------------------------------------------------------------
    // Sliding-window moving average
    // ------------------------------------------------------------------

    /**
     * Calendar-day moving average for each point: the mean of every reading
     * dated within {@code windowDays} days up to and including that point.
     *
     * <p>Algorithm (two-pointer sliding window): {@code right} walks every
     * reading once and adds it to a running sum; {@code left} marks the
     * oldest reading still inside the window and only ever moves forward,
     * subtracting each reading as it leaves. Each index advances at most k
     * times, so the whole series costs O(k) total, amortized O(1) per
     * point, with O(1) extra memory. Recomputing each window from scratch
     * touches up to w readings per point, O(k * w).
     *
     * <p>Optimization over the Module One plan: the plan used a deque to
     * hold the window. Because the input is already an indexed list in date
     * order, the window is exactly the slice [left, right], so a second
     * index replaces the deque. Time stays O(k); extra space drops from O(w)
     * to O(1), and there are no per-element queue operations.
     *
     * <p>The window is measured in calendar days, not entry counts, so a
     * week with only three weigh-ins averages those three instead of
     * reaching back into older weeks.
     *
     * <p>Rounding: subtracting from a running double sum can accumulate
     * error over long series. Weights have one decimal place, so the drift
     * stays far below the 0.1 lb display precision; a benchmark test checks
     * this method against the from-scratch version on 100,000 points.
     *
     * @param ascending  points in ascending date order, as WeightHistory returns
     * @param windowDays window length in days (at least 1)
     * @return moving averages, index-aligned with {@code ascending}
     */
    public static double[] movingAverage(List<Point> ascending, int windowDays) {
        if (windowDays < 1) {
            throw new IllegalArgumentException("windowDays must be at least 1");
        }
        double[] out = new double[ascending.size()];
        int left = 0;
        double runningSum = 0;

        for (int right = 0; right < ascending.size(); right++) {
            Point current = ascending.get(right);
            runningSum += current.weight;

            // Oldest day still inside the window, e.g. for 7 days ending on
            // Nov 19 the window is Nov 13 through Nov 19.
            LocalDate firstDayInWindow = current.date.minusDays(windowDays - 1L);
            while (ascending.get(left).date.isBefore(firstDayInWindow)) {
                runningSum -= ascending.get(left).weight;
                left++;
            }
            out[right] = runningSum / (right - left + 1);
        }
        return out;
    }

    // ------------------------------------------------------------------
    // One-pass least-squares regression
    // ------------------------------------------------------------------

    /** Fitted line weight = intercept + slope * x, where x = days since origin. */
    public static final class Line {
        /** Pounds per day; negative means losing. */
        public final double slope;
        /** Fitted weight on the origin date. */
        public final double intercept;
        /** Day 0 of the x axis. */
        public final LocalDate origin;
        /** Readings used. */
        public final int count;

        Line(double slope, double intercept, LocalDate origin, int count) {
            this.slope = slope;
            this.intercept = intercept;
            this.origin = origin;
            this.count = count;
        }

        /** Fitted weight on a given date. */
        public double valueOn(LocalDate date) {
            return intercept + slope * ChronoUnit.DAYS.between(origin, date);
        }
    }

    /**
     * Ordinary least-squares line through the points in one pass.
     *
     * <p>Only four running sums are kept (sum of x, y, x squared, and xy),
     * so the fit costs O(k) time and O(1) extra space, and the readings
     * never need to be copied into arrays.
     *
     * <pre>
     *   slope     = (k*Sxy - Sx*Sy) / (k*Sxx - Sx^2)
     *   intercept = (Sy - slope*Sx) / k
     * </pre>
     *
     * <p>Numerical stability: x is measured in days from the first reading
     * in the window (0 to 29), not from 1970 (about 20,000). With x near
     * 20,000, Sxx and Sx^2 are both near 10^10 and their difference loses
     * several significant digits to cancellation; with x under 30 the
     * subtraction is exact in double precision.
     *
     * @param ascending points in ascending date order
     * @return the fitted line, or null with fewer than 2 points or when all
     *         points fall on one day (the slope is then undefined)
     */
    public static Line fitLine(List<Point> ascending) {
        int k = ascending.size();
        if (k < 2) {
            return null;
        }
        LocalDate origin = ascending.get(0).date;
        double sx = 0, sy = 0, sxx = 0, sxy = 0;
        for (Point p : ascending) {
            double x = ChronoUnit.DAYS.between(origin, p.date);
            double y = p.weight;
            sx += x;
            sy += y;
            sxx += x * x;
            sxy += x * y;
        }
        double denominator = k * sxx - sx * sx;
        if (denominator == 0) {
            return null;
        }
        double slope = (k * sxy - sx * sy) / denominator;
        double intercept = (sy - slope * sx) / k;
        return new Line(slope, intercept, origin, k);
    }

    // ------------------------------------------------------------------
    // Full analysis for the trend card
    // ------------------------------------------------------------------

    /**
     * Builds the trend card for the main screen.
     *
     * Cost: two range queries, O(log n + k) each, plus O(k) for the average
     * and the regression. Nothing here scans the full history.
     *
     * @param history   the user's entries
     * @param today     the current date (passed in so tests control it)
     * @param rangeDays the range selected on screen, or 0 for all history
     * @param goal      the goal weight, or null when none is set
     */
    public static TrendReport analyze(WeightHistory history, LocalDate today,
                                      int rangeDays, Double goal) {
        LocalDate rangeStart = rangeDays > 0 ? today.minusDays(rangeDays - 1L) : null;
        List<Point> inRange = history.between(rangeStart, today);

        Double average = null;
        if (!inRange.isEmpty()) {
            // Average for the newest reading, using readings from the 6 days
            // before it even if they fall outside the selected range.
            Point newest = inRange.get(inRange.size() - 1);
            List<Point> window = history.between(
                    newest.date.minusDays(AVERAGE_WINDOW_DAYS - 1L), newest.date);
            double[] averages = movingAverage(window, AVERAGE_WINDOW_DAYS);
            average = averages[averages.length - 1];
        }

        List<Point> recent = history.between(
                today.minusDays(PROJECTION_WINDOW_DAYS - 1L), today);
        Line line = fitLine(recent);
        Point latest = history.latest();

        if (line == null || latest == null) {
            return new TrendReport(inRange.size(), average, null, null,
                    TrendReport.Status.NOT_ENOUGH_DATA);
        }
        double weeklyRate = line.slope * 7;
        if (goal == null) {
            return new TrendReport(inRange.size(), average, weeklyRate, null,
                    TrendReport.Status.NO_GOAL);
        }
        if (latest.weight <= goal) {
            return new TrendReport(inRange.size(), average, weeklyRate, null,
                    TrendReport.Status.GOAL_REACHED);
        }
        if (Math.abs(line.slope) < FLAT_SLOPE_LB_PER_DAY) {
            return new TrendReport(inRange.size(), average, weeklyRate, null,
                    TrendReport.Status.FLAT);
        }
        if (line.slope > 0) {
            // Above the goal and gaining: the line never reaches it.
            return new TrendReport(inRange.size(), average, weeklyRate, null,
                    TrendReport.Status.MOVING_AWAY);
        }

        // Solve goal = intercept + slope * x for x, in days from the origin.
        double daysFromOrigin = (goal - line.intercept) / line.slope;
        LocalDate projected = line.origin.plusDays((long) Math.ceil(daysFromOrigin));
        if (projected.isBefore(today)) {
            // The fitted line passed the goal already but the latest reading
            // has not, so the honest estimate is "about now".
            projected = today;
        }
        if (ChronoUnit.DAYS.between(today, projected) > MAX_PROJECTION_DAYS) {
            return new TrendReport(inRange.size(), average, weeklyRate, null,
                    TrendReport.Status.BEYOND_HORIZON);
        }
        return new TrendReport(inRange.size(), average, weeklyRate, projected,
                TrendReport.Status.ON_TRACK);
    }
}
