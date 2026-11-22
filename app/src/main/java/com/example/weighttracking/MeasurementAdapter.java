/*
 * File:     MeasurementAdapter.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  2.0 (Enhancement One: software design and engineering).
 *           Version 1.0 written for CS 360, Mobile Architecture and
 *           Programming (August 2026).
 * Purpose:  Binds measurement records into the history grid.
 */
package com.example.weighttracking;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.weighttracking.data.MeasurementEntry;

import java.util.List;
import java.util.Locale;

/**
 * Binds dated measurement records into the history grid.
 *
 * Mirrors WeightAdapter deliberately: the same row shape, the same delete
 * affordance, the same signed change column. Repeating the pattern means a
 * user who has learned the weight grid already knows how this one works.
 */
public class MeasurementAdapter
        extends RecyclerView.Adapter<MeasurementAdapter.MeasurementViewHolder> {

    public interface OnDeleteClickListener {
        void onDeleteMeasurement(MeasurementEntry entry);
    }

    private final List<MeasurementEntry> entries;
    private final OnDeleteClickListener deleteListener;

    public MeasurementAdapter(List<MeasurementEntry> entries,
                              OnDeleteClickListener deleteListener) {
        this.entries = entries;
        this.deleteListener = deleteListener;
    }

    @NonNull
    @Override
    public MeasurementViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View row = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_measurement, parent, false);
        return new MeasurementViewHolder(row);
    }

    @Override
    public void onBindViewHolder(@NonNull MeasurementViewHolder holder, int position) {
        MeasurementEntry entry = entries.get(position);

        holder.date.setText(entry.getMeasureDate());
        holder.waist.setText(String.format(Locale.US, "%.1f", entry.getWaistInches()));
        holder.hip.setText(String.format(Locale.US, "%.1f", entry.getHipInches()));

        Double change = entry.getWaistChange();
        if (change == null) {
            holder.change.setText(R.string.placeholder_dash);
        } else {
            // Signed, so direction reads without perceiving color.
            holder.change.setText(String.format(Locale.US, "%+.1f", change));
        }

        holder.delete.setOnClickListener(v -> {
            if (deleteListener != null) {
                deleteListener.onDeleteMeasurement(entry);
            }
        });
    }

    @Override
    public int getItemCount() {
        return entries.size();
    }

    static class MeasurementViewHolder extends RecyclerView.ViewHolder {

        final TextView date;
        final TextView waist;
        final TextView hip;
        final TextView change;
        final ImageButton delete;

        MeasurementViewHolder(@NonNull View itemView) {
            super(itemView);
            date = itemView.findViewById(R.id.textMeasureDate);
            waist = itemView.findViewById(R.id.textMeasureWaist);
            hip = itemView.findViewById(R.id.textMeasureHip);
            change = itemView.findViewById(R.id.textMeasureChange);
            delete = itemView.findViewById(R.id.buttonDeleteMeasurement);
        }
    }
}
