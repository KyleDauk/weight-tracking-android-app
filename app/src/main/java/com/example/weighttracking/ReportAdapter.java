/*
 * File:     ReportAdapter.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases)
 * Purpose:  RecyclerView adapter for the Progress Report rows.
 */
package com.example.weighttracking;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.example.weighttracking.data.ProgressReport;

import java.util.Locale;

/**
 * Like WeightAdapter (version 3.0), a ListAdapter: switching between weekly
 * and monthly or reopening the screen redraws only the rows that changed.
 */
public class ReportAdapter extends ListAdapter<ProgressReport.Row, ReportAdapter.RowHolder> {

    private boolean weekly = true;

    public ReportAdapter() {
        super(DIFF);
    }

    /** Weekly rows are labeled "Week of ..."; monthly rows use the month name. */
    public void setWeekly(boolean weekly) {
        this.weekly = weekly;
    }

    private static final DiffUtil.ItemCallback<ProgressReport.Row> DIFF =
            new DiffUtil.ItemCallback<ProgressReport.Row>() {
                @Override
                public boolean areItemsTheSame(@NonNull ProgressReport.Row a,
                                               @NonNull ProgressReport.Row b) {
                    return a.label.equals(b.label);
                }

                @Override
                public boolean areContentsTheSame(@NonNull ProgressReport.Row a,
                                                  @NonNull ProgressReport.Row b) {
                    return a.entries == b.entries
                            && a.average == b.average
                            && a.minimum == b.minimum
                            && a.maximum == b.maximum
                            && (a.changeFromPrevious == null
                            ? b.changeFromPrevious == null
                            : a.changeFromPrevious.equals(b.changeFromPrevious));
                }
            };

    @NonNull
    @Override
    public RowHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_report_row, parent, false);
        return new RowHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull RowHolder holder, int position) {
        ProgressReport.Row row = getItem(position);
        android.content.res.Resources res = holder.itemView.getResources();

        holder.period.setText(weekly
                ? res.getString(R.string.report_week_of, row.label)
                : row.label);
        holder.average.setText(res.getString(R.string.report_average, oneDecimal(row.average)));
        holder.detail.setText(res.getQuantityString(R.plurals.report_entries, row.entries,
                row.entries) + ". " + res.getString(R.string.report_low_high,
                oneDecimal(row.minimum), oneDecimal(row.maximum)));
        holder.change.setText(row.changeFromPrevious == null
                ? res.getString(R.string.placeholder_dash)
                // Signed, so the direction reads without relying on color.
                : res.getString(R.string.report_change,
                String.format(Locale.US, "%+.1f", row.changeFromPrevious)));
    }

    private static String oneDecimal(double value) {
        return String.format(Locale.US, "%.1f", value);
    }

    static class RowHolder extends RecyclerView.ViewHolder {
        final TextView period;
        final TextView average;
        final TextView detail;
        final TextView change;

        RowHolder(@NonNull View itemView) {
            super(itemView);
            period = itemView.findViewById(R.id.textPeriod);
            average = itemView.findViewById(R.id.textAverage);
            detail = itemView.findViewById(R.id.textDetail);
            change = itemView.findViewById(R.id.textPeriodChange);
        }
    }
}
