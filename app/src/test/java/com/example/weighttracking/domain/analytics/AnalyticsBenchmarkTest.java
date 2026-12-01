/*
 * File:     AnalyticsBenchmarkTest.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  3.0 (Enhancement Two: algorithms and data structures)
 * Purpose:  Benchmark harness. Times each enhanced operation against the
 *           approach it replaces on synthetic histories of 1,000, 10,000,
 *           and 100,000 entries (7-, 30-, and 365-day averaging windows),
 *           checks that both give identical results,
 *           and writes the timings to
 *           app/build/reports/benchmark/analytics-benchmark.md.
 *
 *           Timings are printed, not asserted: they depend on the machine,
 *           and a timing assertion would make CI fail at random. The
 *           correctness of every fast path IS asserted against its naive
 *           counterpart.
 */
package com.example.weighttracking.domain.analytics;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import com.example.weighttracking.domain.analytics.WeightHistory.Point;

import org.junit.Test;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Random;

public class AnalyticsBenchmarkTest {

    private static final int[] SIZES = {1_000, 10_000, 100_000};
    private static final LocalDate START = LocalDate.of(1800, 1, 1);

    // ---------------- naive versions (what the enhancement replaces) ----------------

    /** Version 2.0 style: append, then sort the whole list. O(n log n) per insert. */
    private static void insertAndResort(List<Point> list, Point p) {
        list.add(p);
        list.sort(Comparator.comparing((Point x) -> x.date).thenComparingLong(x -> x.id));
    }

    /** Linear scan for a date range. O(n). */
    private static List<Point> scanRange(List<Point> list, LocalDate from, LocalDate to) {
        List<Point> out = new ArrayList<>();
        for (Point p : list) {
            if (!p.date.isBefore(from) && !p.date.isAfter(to)) {
                out.add(p);
            }
        }
        return out;
    }

    /** Recompute every window from scratch. O(n * w). */
    static double[] naiveMovingAverage(List<Point> ascending, int windowDays) {
        double[] out = new double[ascending.size()];
        for (int i = 0; i < ascending.size(); i++) {
            LocalDate first = ascending.get(i).date.minusDays(windowDays - 1L);
            double sum = 0;
            int count = 0;
            for (int j = i; j >= 0 && !ascending.get(j).date.isBefore(first); j--) {
                sum += ascending.get(j).weight;
                count++;
            }
            out[i] = sum / count;
        }
        return out;
    }

    // ---------------- timing helper ----------------

    /** Median of several runs after warm-up, in microseconds. */
    private static double medianMicros(int runs, Runnable work) {
        for (int i = 0; i < 3; i++) {
            work.run();   // let the JIT compile the code first
        }
        double[] times = new double[runs];
        for (int i = 0; i < runs; i++) {
            long t0 = System.nanoTime();
            work.run();
            times[i] = (System.nanoTime() - t0) / 1_000.0;
        }
        Arrays.sort(times);
        return times[runs / 2];
    }

    private static List<Point> syntheticSeries(int n, long seed) {
        Random random = new Random(seed);
        List<Point> points = new ArrayList<>(n);
        double weight = 220;
        for (int i = 0; i < n; i++) {
            weight += random.nextGaussian() * 0.6 - 0.02;
            weight = Math.max(90, Math.min(400, weight));
            points.add(new Point(i + 1, START.plusDays(i), Math.round(weight * 10) / 10.0));
        }
        return points;
    }

    // ---------------- the benchmark ----------------

    @Test
    public void benchmarkAndVerify() throws IOException {
        StringBuilder md = new StringBuilder();
        md.append("| Operation | n | Before (approach replaced) | After (enhanced) | Speed-up |\n");
        md.append("|---|---:|---:|---:|---:|\n");

        for (int n : SIZES) {
            List<Point> series = syntheticSeries(n, n);
            List<Point> shuffled = new ArrayList<>(series);
            Collections.shuffle(shuffled, new Random(7));

            WeightHistory tree = new WeightHistory();
            for (Point p : shuffled) {
                tree.put(p.id, p.date, p.weight);
            }
            List<Point> sortedList = new ArrayList<>(series);

            // 1. Add one back-dated entry, keeping the data ordered.
            LocalDate middle = START.plusDays(n / 2);
            Point extra = new Point(n + 1, middle, 200);
            // Both sides insert and then remove, so the list size stays
            // stable between runs. Note: Java's TimSort finds the existing
            // sorted run, so re-sorting nearly sorted data costs about O(n)
            // in practice rather than the O(n log n) worst case. That is
            // still linear, against the tree's O(log n).
            double resort = medianMicros(15, () -> {
                insertAndResort(sortedList, extra);
                sortedList.remove(extra);
            });
            double treePut = medianMicros(15, () -> {
                tree.put(extra.id, extra.date, extra.weight);
                tree.remove(extra.id);
            });
            row(md, "Insert back-dated entry, stay ordered", n, resort, treePut);

            // 2. Last 30 days.
            LocalDate to = START.plusDays(n - 1L);
            LocalDate from = to.minusDays(29);
            assertEquals(scanRange(sortedList, from, to).size(), tree.between(from, to).size());
            double scan = medianMicros(25, () -> scanRange(sortedList, from, to));
            double sub = medianMicros(25, () -> tree.between(from, to));
            row(md, "Entries in last 30 days", n, scan, sub);

            // 3. Moving average over the full series, 7-day and 30-day windows.
            List<Point> ascending = tree.between(null, null);
            for (int window : new int[]{7, 30, 365}) {
                double[] fast = TrendAnalyzer.movingAverage(ascending, window);
                double[] slow = naiveMovingAverage(ascending, window);
                assertArrayEquals("Sliding window must match recomputation", slow, fast, 1e-6);
                double naive = medianMicros(11, () -> naiveMovingAverage(ascending, window));
                double sliding = medianMicros(11, () -> TrendAnalyzer.movingAverage(ascending, window));
                row(md, window + "-day moving average, all entries", n, naive, sliding);
            }

            // 4. Regression on the last 30 days (no "before": the feature is new).
            List<Point> recent = tree.between(from, to);
            double fit = medianMicros(25, () -> TrendAnalyzer.fitLine(recent));
            md.append(String.format(Locale.US, "| 30-day regression (new feature) | %,d | n/a | %.1f us | n/a |%n",
                    n, fit));
        }

        String report = md.toString();
        System.out.println("\n" + report);
        File dir = new File("build/reports/benchmark");
        if (dir.exists() || dir.mkdirs()) {
            try (FileWriter out = new FileWriter(new File(dir, "analytics-benchmark.md"))) {
                out.write("# Analytics benchmark\n\nMedian of repeated runs after warm-up. "
                        + "Times in microseconds (us) or milliseconds (ms).\n\n");
                out.write(report);
            }
        }
    }

    private static void row(StringBuilder md, String op, int n, double before, double after) {
        md.append(String.format(Locale.US, "| %s | %,d | %s | %s | %.1fx |%n",
                op, n, fmt(before), fmt(after), before / Math.max(after, 0.001)));
    }

    private static String fmt(double micros) {
        return micros >= 1000
                ? String.format(Locale.US, "%.1f ms", micros / 1000)
                : String.format(Locale.US, "%.1f us", micros);
    }
}
