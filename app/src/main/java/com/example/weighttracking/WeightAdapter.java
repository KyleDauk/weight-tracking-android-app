/*
 * File:     WeightAdapter.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  2.0 (Enhancement One: software design and engineering).
 *           Version 1.0 written for CS 360, Mobile Architecture and
 *           Programming (August 2026).
 * Purpose:  Binds weight entries into the rows of the main grid.
 */
package com.example.weighttracking;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.weighttracking.data.WeightEntry;

import java.util.List;
import java.util.Locale;

/**
 * Binds weight entries into the grid rows defined by item_weight.xml.
 *
 * A RecyclerView is used rather than a plain list so that a user with a year
 * of daily entries scrolls smoothly instead of inflating hundreds of views.
 */
public class WeightAdapter extends RecyclerView.Adapter<WeightAdapter.WeightViewHolder> {

    /** Lets the host activity react to a row's delete button. */
    public interface OnDeleteClickListener {
        void onDeleteClick(WeightEntry entry, int position);
    }

    /** Lets the host activity react to a tap on the row itself, which opens
     *  it in edit mode. This is the Update half of the Database criterion. */
    public interface OnRowClickListener {
        void onRowClick(WeightEntry entry);
    }

    private final List<WeightEntry> entries;
    private final OnDeleteClickListener deleteListener;
    private final OnRowClickListener rowClickListener;

    public WeightAdapter(List<WeightEntry> entries, OnDeleteClickListener deleteListener,
                         OnRowClickListener rowClickListener) {
        this.entries = entries;
        this.deleteListener = deleteListener;
        this.rowClickListener = rowClickListener;
    }

    @NonNull
    @Override
    public WeightViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View row = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_weight, parent, false);
        return new WeightViewHolder(row);
    }

    @Override
    public void onBindViewHolder(@NonNull WeightViewHolder holder, int position) {
        WeightEntry entry = entries.get(position);

        holder.date.setText(entry.getEntryDate());
        holder.weight.setText(String.format(Locale.US, "%.1f", entry.getWeightValue()));

        Double change = entry.getChangeFromPrevious();
        if (change == null) {
            holder.change.setText(R.string.placeholder_dash);
        } else {
            // The sign is always shown, so direction reads without color.
            holder.change.setText(String.format(Locale.US, "%+.1f", change));
        }

        holder.delete.setOnClickListener(v -> {
            if (deleteListener != null) {
                deleteListener.onDeleteClick(entry, holder.getBindingAdapterPosition());
            }
        });

        // Tapping the row (anywhere but the delete button) opens it for
        // editing. A plain tap is used rather than a long press so the
        // affordance is discoverable without relying on a gesture that
        // TalkBack users would have to learn separately.
        holder.itemView.setOnClickListener(v -> {
            if (rowClickListener != null) {
                rowClickListener.onRowClick(entry);
            }
        });
    }

    @Override
    public int getItemCount() {
        return entries.size();
    }

    static class WeightViewHolder extends RecyclerView.ViewHolder {

        final TextView date;
        final TextView weight;
        final TextView change;
        final ImageButton delete;

        WeightViewHolder(@NonNull View itemView) {
            super(itemView);
            date = itemView.findViewById(R.id.textRowDate);
            weight = itemView.findViewById(R.id.textRowWeight);
            change = itemView.findViewById(R.id.textRowChange);
            delete = itemView.findViewById(R.id.buttonDeleteRow);
        }
    }
}
