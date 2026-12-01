/*
 * File:     ReportActivity.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases)
 * Purpose:  Progress Report screen: weekly or monthly summaries computed in
 *           SQL (view layer only).
 */
package com.example.weighttracking;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.weighttracking.data.ProgressReport;
import com.example.weighttracking.viewmodel.ReportViewModel;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButtonToggleGroup;

import java.util.Locale;

public class ReportActivity extends SecureActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!ensureSignedIn()) {
            return;
        }
        setContentView(R.layout.activity_report);
        ReportViewModel viewModel = viewModel(ReportViewModel.class);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        TextView textTotal = findViewById(R.id.textTotalChange);
        TextView textEmpty = findViewById(R.id.textReportEmpty);
        RecyclerView recycler = findViewById(R.id.recyclerReport);
        ReportAdapter adapter = new ReportAdapter();
        recycler.setLayoutManager(new LinearLayoutManager(this));
        recycler.setAdapter(adapter);

        MaterialButtonToggleGroup group = findViewById(R.id.groupPeriod);
        group.addOnButtonCheckedListener((g, checkedId, isChecked) -> {
            if (isChecked) {
                viewModel.select(checkedId == R.id.buttonMonthly
                        ? ProgressReport.Period.MONTHLY : ProgressReport.Period.WEEKLY);
            }
        });
        viewModel.getPeriod().observe(this, period -> group.check(
                period == ProgressReport.Period.MONTHLY ? R.id.buttonMonthly : R.id.buttonWeekly));

        viewModel.getReport().observe(this, report -> {
            if (report == null) {
                return;
            }
            adapter.setWeekly(report.period == ProgressReport.Period.WEEKLY);
            adapter.submitList(report.rows);
            textEmpty.setVisibility(report.rows.isEmpty() ? View.VISIBLE : View.GONE);
            if (report.totalChange == null) {
                textTotal.setText(R.string.report_total_none);
            } else {
                textTotal.setText(getString(R.string.report_total_change,
                        String.format(Locale.US, "%+.1f", report.totalChange)));
            }
        });
        viewModel.getFailure().observe(this, event -> {
            Integer res = event == null ? null : event.getIfNotHandled();
            if (res != null) {
                Toast.makeText(this, res, Toast.LENGTH_LONG).show();
            }
        });

        viewModel.load();
    }
}
