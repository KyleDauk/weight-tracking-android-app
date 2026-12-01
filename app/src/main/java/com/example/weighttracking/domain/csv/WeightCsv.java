/*
 * File:     WeightCsv.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases)
 * Purpose:  Writes and validates the CSV file used to export and import
 *           weight history.
 */
package com.example.weighttracking.domain.csv;

import com.example.weighttracking.domain.InputValidator;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The export format is two columns with a header:
 * <pre>
 * date,weight_lb
 * 2026-11-05,205.6
 * </pre>
 *
 * An imported file comes from outside the app, so it is treated as
 * untrusted input and every cell is validated against an allow-list:
 *   - The whole file is limited in size and row count before any row is
 *     parsed, so a huge file cannot exhaust memory.
 *   - Dates must match yyyy-MM-dd exactly and be real calendar days that are
 *     not in the future.
 *   - Weights must be plain decimal numbers (no signs, exponents, "NaN", or
 *     "Infinity", all of which Double.parseDouble would accept) within the
 *     same 50 to 1,000 lb range as manual entry.
 *   - A date already logged, or repeated within the file, is reported, not
 *     overwritten.
 * Bad rows are rejected with their line number and reason, and the good
 * rows are still imported. Nothing is skipped silently.
 *
 * The class has no Android dependencies, so all of it is unit tested on
 * the JVM.
 */
public final class WeightCsv {

    public static final String HEADER = "date,weight_lb";
    /** About 13 years of daily entries. */
    public static final int MAX_ROWS = 5_000;
    /** Far above MAX_ROWS of valid lines; checked while reading. */
    public static final int MAX_CHARS = 200_000;

    /** U+FEFF, which some spreadsheet apps write at the start of a CSV file. */
    private static final char BYTE_ORDER_MARK = 0xFEFF;

    private static final Pattern DATE = Pattern.compile("\\d{4}-\\d{2}-\\d{2}");
    private static final Pattern WEIGHT = Pattern.compile("\\d{1,4}(\\.\\d{1,6})?");

    private WeightCsv() {
    }

    /** One weigh-in in the file. */
    public static final class Row {
        public final LocalDate date;
        public final double weightLb;

        public Row(LocalDate date, double weightLb) {
            this.date = date;
            this.weightLb = weightLb;
        }
    }

    /** A problem with the file as a whole; nothing is imported. */
    public enum FileProblem {
        NONE, EMPTY, MISSING_HEADER, TOO_LARGE, TOO_MANY_ROWS
    }

    /** Why one row was not imported. */
    public enum RowProblem {
        WRONG_COLUMN_COUNT, BAD_DATE, FUTURE_DATE, BAD_NUMBER, OUT_OF_RANGE,
        DUPLICATE_IN_FILE, ALREADY_LOGGED
    }

    public static final class Rejection {
        /** 1-based line number in the file, as a spreadsheet shows it. */
        public final int line;
        public final RowProblem problem;

        Rejection(int line, RowProblem problem) {
            this.line = line;
            this.problem = problem;
        }
    }

    public static final class ParseResult {
        public final FileProblem fileProblem;
        public final List<Row> accepted;
        public final List<Rejection> rejected;

        ParseResult(FileProblem fileProblem, List<Row> accepted, List<Rejection> rejected) {
            this.fileProblem = fileProblem;
            this.accepted = Collections.unmodifiableList(accepted);
            this.rejected = Collections.unmodifiableList(rejected);
        }

        static ParseResult of(FileProblem problem) {
            return new ParseResult(problem, new ArrayList<>(), new ArrayList<>());
        }
    }

    // ---------- export ----------

    /** Writes the header and one line per row, in the order given. */
    public static void write(Writer out, List<Row> rows) throws IOException {
        out.write(HEADER);
        out.write('\n');
        for (Row row : rows) {
            out.write(row.date.toString());
            out.write(',');
            out.write(formatWeight(row.weightLb));
            out.write('\n');
        }
        out.flush();
    }

    /** Shortest exact form: 205.6, not 205.60000000000002 or 2.056E2. */
    static String formatWeight(double weight) {
        return BigDecimal.valueOf(weight).stripTrailingZeros().toPlainString();
    }

    // ---------- import ----------

    /**
     * Reads and validates a file.
     *
     * @param today         the latest date allowed
     * @param alreadyLogged dates this user already has, which are not
     *                      overwritten
     */
    public static ParseResult read(Reader in, LocalDate today, Set<LocalDate> alreadyLogged)
            throws IOException {
        StringBuilder text = new StringBuilder();
        char[] buffer = new char[8192];
        int n;
        while ((n = in.read(buffer)) != -1) {
            text.append(buffer, 0, n);
            if (text.length() > MAX_CHARS) {
                return ParseResult.of(FileProblem.TOO_LARGE);
            }
        }
        if (text.length() > 0 && text.charAt(0) == BYTE_ORDER_MARK) {
            text.deleteCharAt(0);
        }

        String[] lines = text.toString().split("\r\n|\n|\r", -1);
        int header = 0;
        while (header < lines.length && lines[header].trim().isEmpty()) {
            header++;
        }
        if (header == lines.length) {
            return ParseResult.of(FileProblem.EMPTY);
        }
        if (!HEADER.equalsIgnoreCase(lines[header].replace(" ", "").trim())) {
            return ParseResult.of(FileProblem.MISSING_HEADER);
        }

        int dataRows = 0;
        for (int i = header + 1; i < lines.length; i++) {
            if (!lines[i].trim().isEmpty()) {
                dataRows++;
            }
        }
        if (dataRows > MAX_ROWS) {
            return ParseResult.of(FileProblem.TOO_MANY_ROWS);
        }

        List<Row> accepted = new ArrayList<>();
        List<Rejection> rejected = new ArrayList<>();
        Set<LocalDate> seenInFile = new HashSet<>();
        for (int i = header + 1; i < lines.length; i++) {
            if (lines[i].trim().isEmpty()) {
                continue;
            }
            int lineNumber = i + 1;
            RowProblem problem = null;
            Row row = null;

            String[] cells = lines[i].split(",", -1);
            if (cells.length != 2) {
                problem = RowProblem.WRONG_COLUMN_COUNT;
            } else {
                LocalDate date = parseDate(unquote(cells[0]));
                String weightText = unquote(cells[1]);
                if (date == null) {
                    problem = RowProblem.BAD_DATE;
                } else if (date.isAfter(today)) {
                    problem = RowProblem.FUTURE_DATE;
                } else if (!WEIGHT.matcher(weightText).matches()) {
                    problem = RowProblem.BAD_NUMBER;
                } else {
                    double weight = Double.parseDouble(weightText);
                    if (weight < InputValidator.MIN_WEIGHT_LB
                            || weight > InputValidator.MAX_WEIGHT_LB) {
                        problem = RowProblem.OUT_OF_RANGE;
                    } else if (alreadyLogged.contains(date)) {
                        problem = RowProblem.ALREADY_LOGGED;
                    } else if (!seenInFile.add(date)) {
                        problem = RowProblem.DUPLICATE_IN_FILE;
                    } else {
                        row = new Row(date, weight);
                    }
                }
            }

            if (row != null) {
                accepted.add(row);
            } else {
                rejected.add(new Rejection(lineNumber, problem));
            }
        }
        return new ParseResult(FileProblem.NONE, accepted, rejected);
    }

    /** Spreadsheet apps sometimes wrap cells in double quotes. */
    private static String unquote(String cell) {
        String t = cell.trim();
        if (t.length() >= 2 && t.charAt(0) == '"' && t.charAt(t.length() - 1) == '"') {
            t = t.substring(1, t.length() - 1).trim();
        }
        return t;
    }

    /** Strict yyyy-MM-dd; rejects impossible days such as 2026-02-30. */
    private static LocalDate parseDate(String text) {
        if (!DATE.matcher(text).matches()) {
            return null;
        }
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
