/*
 * File:     DataActivity.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases)
 * Purpose:  "Your data" screen: CSV export and import through the system
 *           file picker, and account deletion (view layer only).
 */
package com.example.weighttracking;

import android.content.ContentResolver;
import android.content.res.Resources;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;

import com.example.weighttracking.domain.Clock;
import com.example.weighttracking.domain.DateFormats;
import com.example.weighttracking.domain.csv.WeightCsv;
import com.example.weighttracking.viewmodel.DataViewModel;
import com.example.weighttracking.viewmodel.ErrorMessages;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.io.FileNotFoundException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;

/**
 * Files go through the Storage Access Framework (the system "save to" and
 * "open" pickers). The user chooses the exact file, the app needs no
 * storage permission, and nothing is left in the app's own folders: the
 * exported file exists only where the user put it. That is why export does
 * not write a temporary copy for a share sheet, which the Module One plan
 * suggested.
 */
public class DataActivity extends SecureActivity {

    /** Show at most this many skipped lines; the rest are counted. */
    private static final int MAX_LISTED_REJECTIONS = 5;

    private DataViewModel viewModel;
    private AlertDialog deleteDialog;

    private final ActivityResultLauncher<String> exportLauncher = registerForActivityResult(
            new ActivityResultContracts.CreateDocument("text/csv"), this::onExportTarget);

    private final ActivityResultLauncher<String[]> importLauncher = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(), this::onImportSource);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!ensureSignedIn()) {
            return;
        }
        setContentView(R.layout.activity_data);
        viewModel = viewModel(DataViewModel.class);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        View progress = findViewById(R.id.progressData);
        View buttonExport = findViewById(R.id.buttonExport);
        View buttonImport = findViewById(R.id.buttonImport);
        View buttonDelete = findViewById(R.id.buttonDeleteAccount);
        TextView textImportResult = findViewById(R.id.textImportResult);

        buttonExport.setOnClickListener(v -> exportLauncher.launch("weight-history-"
                + DateFormats.today(Clock.SYSTEM) + ".csv"));
        buttonImport.setOnClickListener(v -> importLauncher.launch(new String[]{
                "text/csv", "text/comma-separated-values", "text/plain", "application/csv"}));
        buttonDelete.setOnClickListener(v -> showDeleteDialog());

        viewModel.isBusy().observe(this, busy -> {
            boolean running = Boolean.TRUE.equals(busy);
            progress.setVisibility(running ? View.VISIBLE : View.INVISIBLE);
            buttonExport.setEnabled(!running);
            buttonImport.setEnabled(!running);
            buttonDelete.setEnabled(!running);
        });
        viewModel.getExported().observe(this, event -> {
            Integer count = event == null ? null : event.getIfNotHandled();
            if (count != null) {
                Toast.makeText(this, getResources().getQuantityString(
                        R.plurals.data_exported, count, count), Toast.LENGTH_LONG).show();
            }
        });
        viewModel.getImportResult().observe(this, result -> {
            if (result != null) {
                textImportResult.setText(describe(result));
                textImportResult.setVisibility(View.VISIBLE);
            }
        });
        viewModel.getFailure().observe(this, event -> {
            Integer res = event == null ? null : event.getIfNotHandled();
            if (res != null) {
                Toast.makeText(this, res, Toast.LENGTH_LONG).show();
            }
        });
        viewModel.getDeleted().observe(this, event -> {
            if (event != null && event.getIfNotHandled() != null) {
                if (deleteDialog != null) {
                    deleteDialog.dismiss();
                }
                Toast.makeText(this, R.string.toast_account_deleted, Toast.LENGTH_LONG).show();
                logOut();
            }
        });
    }

    // ---------- export and import ----------

    private void onExportTarget(Uri uri) {
        // A result can arrive after a long time in the picker; the session
        // rules still apply before any data is written.
        if (uri == null || !ensureSignedIn()) {
            return;
        }
        ContentResolver resolver = getContentResolver();
        viewModel.export(() -> new OutputStreamWriter(
                openOutput(resolver, uri), StandardCharsets.UTF_8));
    }

    private void onImportSource(Uri uri) {
        if (uri == null || !ensureSignedIn()) {
            return;
        }
        ContentResolver resolver = getContentResolver();
        viewModel.importFrom(() -> new InputStreamReader(
                openInput(resolver, uri), StandardCharsets.UTF_8));
    }

    /** "wt" truncates, so exporting over an older file leaves no stale lines. */
    private static OutputStream openOutput(ContentResolver resolver, Uri uri)
            throws FileNotFoundException {
        OutputStream out = resolver.openOutputStream(uri, "wt");
        if (out == null) {
            throw new FileNotFoundException("No output stream");
        }
        return out;
    }

    private static InputStream openInput(ContentResolver resolver, Uri uri)
            throws FileNotFoundException {
        InputStream in = resolver.openInputStream(uri);
        if (in == null) {
            throw new FileNotFoundException("No input stream");
        }
        return in;
    }

    /** The import summary, listing the first few skipped lines and why. */
    private String describe(WeightCsv.ParseResult result) {
        Resources res = getResources();
        if (result.fileProblem != WeightCsv.FileProblem.NONE) {
            return getString(ErrorMessages.forFileProblem(result.fileProblem));
        }
        StringBuilder text = new StringBuilder(res.getQuantityString(
                R.plurals.data_imported, result.accepted.size(), result.accepted.size()));
        int skipped = result.rejected.size();
        if (skipped > 0) {
            text.append("\n\n").append(res.getQuantityString(
                    R.plurals.data_import_skipped, skipped, skipped));
            int listed = Math.min(skipped, MAX_LISTED_REJECTIONS);
            for (int i = 0; i < listed; i++) {
                WeightCsv.Rejection r = result.rejected.get(i);
                text.append('\n').append(getString(R.string.data_import_line, r.line,
                        getString(ErrorMessages.forRowProblem(r.problem))));
            }
            if (skipped > listed) {
                int more = skipped - listed;
                text.append('\n').append(res.getQuantityString(
                        R.plurals.data_import_more, more, more));
            }
        }
        return text.toString();
    }

    // ---------- delete account ----------

    private void showDeleteDialog() {
        View content = LayoutInflater.from(this).inflate(R.layout.dialog_confirm_password, null);
        TextInputLayout layout = content.findViewById(R.id.layoutConfirmPassword);
        TextInputEditText edit = content.findViewById(R.id.editConfirmPassword);

        deleteDialog = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.data_delete_confirm_title)
                .setMessage(R.string.data_delete_confirm_body)
                .setView(content)
                .setNegativeButton(R.string.action_cancel, null)
                // Replaced below so a wrong password keeps the dialog open.
                .setPositiveButton(R.string.action_delete, null)
                .create();
        deleteDialog.setOnShowListener(d -> deleteDialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> viewModel.deleteAccount(
                        edit.getText() == null ? "" : edit.getText().toString())));
        deleteDialog.setOnDismissListener(d -> {
            viewModel.clearDeleteError();
            viewModel.getDeleteError().removeObservers(this);
        });
        viewModel.getDeleteError().observe(this, error ->
                layout.setError(error == null ? null : getString(error)));
        deleteDialog.show();
    }
}
