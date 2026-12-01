/*
 * File:     WeightCsvTest.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases)
 * Purpose:  JVM unit tests for CSV export formatting and for the import
 *           validation rules, including hostile and malformed files.
 */
package com.example.weighttracking.domain.csv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

public class WeightCsvTest {

    private static final String BOM = String.valueOf((char) 0xFEFF);
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 22);

    private static WeightCsv.ParseResult read(String text) throws IOException {
        return read(text, Collections.emptySet());
    }

    private static WeightCsv.ParseResult read(String text, Set<LocalDate> logged)
            throws IOException {
        return WeightCsv.read(new StringReader(text), TODAY, logged);
    }

    private static WeightCsv.RowProblem onlyProblem(String row) throws IOException {
        WeightCsv.ParseResult r = read("date,weight_lb\n" + row + "\n");
        assertEquals(0, r.accepted.size());
        assertEquals(1, r.rejected.size());
        return r.rejected.get(0).problem;
    }

    @Test
    public void writesHeaderAndShortestExactNumbers() throws IOException {
        StringWriter out = new StringWriter();
        WeightCsv.write(out, Arrays.asList(
                new WeightCsv.Row(LocalDate.of(2026, 11, 1), 205.0),
                new WeightCsv.Row(LocalDate.of(2026, 11, 2), 204.6)));
        assertEquals("date,weight_lb\n2026-11-01,205\n2026-11-02,204.6\n", out.toString());
    }

    @Test
    public void exportedFileReadsBackUnchanged() throws IOException {
        StringWriter out = new StringWriter();
        WeightCsv.write(out, Arrays.asList(
                new WeightCsv.Row(LocalDate.of(2026, 1, 31), 199.95),
                new WeightCsv.Row(LocalDate.of(2026, 2, 1), 1000.0),
                new WeightCsv.Row(LocalDate.of(2026, 2, 2), 50.0)));
        WeightCsv.ParseResult back = read(out.toString());
        assertEquals(3, back.accepted.size());
        assertEquals(199.95, back.accepted.get(0).weightLb, 0.0);
        assertEquals(LocalDate.of(2026, 2, 1), back.accepted.get(1).date);
    }

    @Test
    public void acceptsSpreadsheetVariations() throws IOException {
        WeightCsv.ParseResult r = read(BOM + "Date, Weight_LB\r\n\"2026-11-01\",\"205.5\"\r\n\r\n 2026-11-02 , 204 \r\n");
        assertEquals(WeightCsv.FileProblem.NONE, r.fileProblem);
        assertEquals(2, r.accepted.size());
        assertEquals(0, r.rejected.size());
    }

    @Test
    public void refusesFilesWithoutTheHeader() throws IOException {
        assertEquals(WeightCsv.FileProblem.MISSING_HEADER, read("2026-11-01,205\n").fileProblem);
        assertEquals(WeightCsv.FileProblem.EMPTY, read("\n\n").fileProblem);
        assertEquals(WeightCsv.FileProblem.EMPTY, read("").fileProblem);
    }

    @Test
    public void refusesOversizedFilesBeforeParsingRows() throws IOException {
        StringBuilder big = new StringBuilder("date,weight_lb\n");
        while (big.length() <= WeightCsv.MAX_CHARS) {
            big.append("2026-11-01,205\n");
        }
        assertEquals(WeightCsv.FileProblem.TOO_LARGE, read(big.toString()).fileProblem);

        StringBuilder many = new StringBuilder("date,weight_lb\n");
        LocalDate day = LocalDate.of(2000, 1, 1);
        for (int i = 0; i <= WeightCsv.MAX_ROWS; i++) {
            many.append(day.plusDays(i)).append(",150\n");
        }
        assertEquals(WeightCsv.FileProblem.TOO_MANY_ROWS, read(many.toString()).fileProblem);
    }

    @Test
    public void rejectsBadDates() throws IOException {
        assertEquals(WeightCsv.RowProblem.BAD_DATE, onlyProblem("Nov 1 2026,205"));
        assertEquals(WeightCsv.RowProblem.BAD_DATE, onlyProblem("11/01/2026,205"));
        assertEquals(WeightCsv.RowProblem.BAD_DATE, onlyProblem("2026-02-30,205"));
        assertEquals(WeightCsv.RowProblem.BAD_DATE, onlyProblem("2026-1-5,205"));
        assertEquals(WeightCsv.RowProblem.FUTURE_DATE, onlyProblem("2026-11-23,205"));
    }

    @Test
    public void rejectsAnythingButAPlainNumberInRange() throws IOException {
        for (String bad : new String[]{"abc", "", "NaN", "Infinity", "-205", "+205", "2.05e2",
                "205d", "0x1p8", "=1+1", "@SUM(A1)", "205.5.5", "1,000"}) {
            WeightCsv.RowProblem p = onlyProblem("2026-11-01," + bad);
            assertTrue(bad + " gave " + p, p == WeightCsv.RowProblem.BAD_NUMBER
                    || p == WeightCsv.RowProblem.WRONG_COLUMN_COUNT);
        }
        assertEquals(WeightCsv.RowProblem.OUT_OF_RANGE, onlyProblem("2026-11-01,49.9"));
        assertEquals(WeightCsv.RowProblem.OUT_OF_RANGE, onlyProblem("2026-11-01,1000.1"));
        assertEquals(WeightCsv.RowProblem.WRONG_COLUMN_COUNT, onlyProblem("2026-11-01,205,extra"));
        assertEquals(WeightCsv.RowProblem.WRONG_COLUMN_COUNT, onlyProblem("2026-11-01"));
    }

    @Test
    public void neverOverwritesOrDuplicatesADay() throws IOException {
        Set<LocalDate> logged = new HashSet<>(Collections.singletonList(LocalDate.of(2026, 11, 1)));
        WeightCsv.ParseResult r = read("date,weight_lb\n2026-11-01,190\n2026-11-02,204\n"
                + "2026-11-02,203\n", logged);
        assertEquals(1, r.accepted.size());
        assertEquals(204.0, r.accepted.get(0).weightLb, 0.0);
        assertEquals(WeightCsv.RowProblem.ALREADY_LOGGED, r.rejected.get(0).problem);
        assertEquals(2, r.rejected.get(0).line);
        assertEquals(WeightCsv.RowProblem.DUPLICATE_IN_FILE, r.rejected.get(1).problem);
        assertEquals(4, r.rejected.get(1).line);
    }

    @Test
    public void lineNumbersMatchTheFileEvenWithBlankLines() throws IOException {
        WeightCsv.ParseResult r = read("\ndate,weight_lb\n\n2026-11-01,205\n\nbad,row\n");
        assertEquals(1, r.accepted.size());
        assertEquals(6, r.rejected.get(0).line);
    }
}
