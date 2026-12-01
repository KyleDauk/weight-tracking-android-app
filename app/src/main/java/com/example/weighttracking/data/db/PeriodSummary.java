/*
 * File:     PeriodSummary.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases)
 * Purpose:  One row of a weekly or monthly report, as returned by SQL.
 */
package com.example.weighttracking.data.db;

/**
 * Room fills these fields from the columns of the same name in
 * ReportDao's queries.
 */
public class PeriodSummary {

    /** Monday of the week ("2026-11-16") or the month ("2026-11"). */
    public String period;
    public int entries;
    public double average;
    public double minimum;
    public double maximum;
}
