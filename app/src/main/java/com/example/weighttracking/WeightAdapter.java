/*
 * File:     WeightAdapter.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  3.0 (Enhancement Two: algorithms and data structures).
 *           Version 1.0 written for CS 360, Mobile Architecture and
 *           Programming (August 2026).
 * Purpose:  Binds weight entries into the rows of the main grid, updating
 *           only the rows that changed (ListAdapter with DiffUtil).
 */
package com.example.weighttracking;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.example.weighttracking.data.WeightEntry;

import java.util.Locale;
import java.util.Objects;

/**
 * Binds weight entries into the grid rows defined by item_weight.xml.
 *
 * <h2>Version 3.0: incremental updates with DiffUtil</h2>
 * Version 2.0 replaced the whole list and called notifyDataSetChanged(),
 * which tells RecyclerView that every row may have changed, so every
 * visible row is re-bound and redrawn after any edit, even when one row
 * changed. This adapter extends {@link ListAdapter}. When a new list
 * arrives, DiffUtil compares it with the old one on a background thread
 * using Eugene Myers' difference algorithm, which runs in O(N + D^2) time,
 * where N is the total number of rows and D is the number of differences.
 * For the usual case of one added or deleted entry, D is small, so the
 * comparison is close to linear and only the affected rows (plus any rows
 * whose Change value moved) are re-bound and animated.
 *
 * Two questions drive the comparison (see {@link #DIFF}):
 * same item? (row id) and same contents? (date, weight, change).
 */
public class WeightAdapter extends ListAdapter<WeightEntry, WeightAdapter.WeightViewHolder> {

    /** Lets the host activity react to a row's delete button. */
    public interface OnDeleteClickListener {
        void onDeleteClick(WeightEntry entry, int position);
    }

    /** Lets the host activity react to a tap on the row itself, which opens
     *  it in edit mode. This is the Update half of the Database criterion. */
    public interface OnRowClickListener {
        void onRowClick(WeightEntry entry);
    }

    /**
     * Identity by database id; contents by every value the row displays.
     * Both checks are O(1), so the diff's cost is set by the algorithm,
     * not by the comparisons.
     */
    static final DiffUtil.ItemCallback<WeightEntry> DIFF =
            new DiffUtil.ItemCallback<WeightEntry>() {
                @Override
                public boolean areItemsTheSame(@NonNull WeightEntry a, @NonNull WeightEntry b) {
                    return a.getId() == b.getId();
                }

                @Override
                public boolean areContentsTheSame(@NonNull WeightEntry a, @NonNull WeightEntry b) {
                    return a.getWeightValue() == b.getWeightValue()
                            && Objects.equals(a.getEntryDate(), b.getEntryDate())
                            && Objects.equals(a.getChangeFromPrevious(), b.getChangeFromPrevious());
                }
            };

    private final OnDeleteClickListener deleteListener;
    private final OnRowClickListener rowClickListener;

    public WeightAdapter(OnDeleteClickListener deleteListener,
                         OnRowClickListener rowClickListener) {
        super(DIFF);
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
        WeightEntry entry = getItem(position);

        holder.date.setText(entry.getEntryDate());
        holder.weight.setText(String.format(Locale.US, "%.1f", entry.getWeightValue()));

        Double change = entry.getChangeFromPrevious();
        if (change == null) {
            holder.change.setText(R.string.placeholder_dash);
        } else {
            // The sign is always shown, so direction reads without color.
            holder.change.setText(String.format(Locale.US, "%+.1f", change));
        }

        // Listeners read the row's current item at click time, because a
        // diff can move a ViewHolder to a new position without re-binding it.
        holder.delete.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (deleteListener != null && pos != RecyclerView.NO_POSITION) {
                deleteListener.onDeleteClick(getItem(pos), pos);
            }
        });
        holder.itemView.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (rowClickListener != null && pos != RecyclerView.NO_POSITION) {
                rowClickListener.onRowClick(getItem(pos));
            }
        });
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
