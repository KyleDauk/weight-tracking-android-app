/*
 * File:     DataViewModel.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases)
 * Purpose:  Screen state for "Your data": CSV export and import, and
 *           password-confirmed account deletion.
 */
package com.example.weighttracking.viewmodel;

import androidx.annotation.StringRes;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.example.weighttracking.R;
import com.example.weighttracking.data.TrackerRepository;
import com.example.weighttracking.domain.Clock;
import com.example.weighttracking.domain.DateFormats;
import com.example.weighttracking.domain.csv.WeightCsv;
import com.example.weighttracking.security.AuthService;

import java.util.concurrent.Executor;

/**
 * Gives users control of their own data, which version 1.0 did not: they
 * can take it with them (export), bring it back (import), and remove it
 * entirely (delete account).
 *
 * Deleting an account requires the password again, even though the user is
 * signed in. A phone left unlocked on a table should not be enough to erase
 * someone's history, and the check uses AuthService's normal lockout rules.
 */
public class DataViewModel extends ViewModel {

    private final TrackerRepository repository;
    private final AuthService auth;
    private final long userId;
    private final Executor io;
    private final Executor main;
    private final Clock clock;

    private final MutableLiveData<Boolean> busy = new MutableLiveData<>(false);
    private final MutableLiveData<Event<Integer>> exported = new MutableLiveData<>();
    private final MutableLiveData<WeightCsv.ParseResult> importResult = new MutableLiveData<>();
    private final MutableLiveData<Integer> deleteError = new MutableLiveData<>(null);
    private final MutableLiveData<Event<Boolean>> deleted = new MutableLiveData<>();
    private final MutableLiveData<Event<Integer>> failure = new MutableLiveData<>();

    public DataViewModel(TrackerRepository repository, AuthService auth, long userId,
                         Executor io, Executor main, Clock clock) {
        this.repository = repository;
        this.auth = auth;
        this.userId = userId;
        this.io = io;
        this.main = main;
        this.clock = clock;
    }

    public LiveData<Boolean> isBusy() {
        return busy;
    }

    /** Fires once with the number of rows written. */
    public LiveData<Event<Integer>> getExported() {
        return exported;
    }

    /** The latest import's outcome; kept across rotation so it stays on screen. */
    public LiveData<WeightCsv.ParseResult> getImportResult() {
        return importResult;
    }

    /** Shown in the password dialog; null when there is no error. */
    public LiveData<Integer> getDeleteError() {
        return deleteError;
    }

    public LiveData<Event<Boolean>> getDeleted() {
        return deleted;
    }

    public LiveData<Event<Integer>> getFailure() {
        return failure;
    }

    public void export(TrackerRepository.TextSink sink) {
        if (!start()) {
            return;
        }
        repository.exportCsv(userId, sink, result -> {
            busy.setValue(false);
            if (result.isSuccess()) {
                exported.setValue(new Event<>(result.getValue()));
            } else {
                failure.setValue(new Event<>(R.string.data_export_failed));
            }
        });
    }

    public void importFrom(TrackerRepository.TextSource source) {
        if (!start()) {
            return;
        }
        repository.importCsv(userId, source, DateFormats.today(clock), result -> {
            busy.setValue(false);
            if (result.isSuccess()) {
                importResult.setValue(result.getValue());
            } else {
                failure.setValue(new Event<>(R.string.data_import_failed));
            }
        });
    }

    /** Confirms the password on the background thread, then deletes. */
    public void deleteAccount(String password) {
        if (!start()) {
            return;
        }
        deleteError.setValue(null);
        io.execute(() -> {
            AuthService.Result result;
            try {
                result = auth.confirmPassword(userId, password);
            } catch (RuntimeException e) {
                result = null;
            }
            final AuthService.Result checked = result;
            main.execute(() -> onPasswordChecked(checked));
        });
    }

    /** Called when the user edits the password, so a stale error disappears. */
    public void clearDeleteError() {
        if (deleteError.getValue() != null) {
            deleteError.setValue(null);
        }
    }

    private void onPasswordChecked(AuthService.Result result) {
        if (result == null || result.status != AuthService.Status.SUCCESS) {
            busy.setValue(false);
            deleteError.setValue(deleteErrorFor(result));
            return;
        }
        repository.deleteAccount(userId, deletion -> {
            busy.setValue(false);
            if (deletion.isSuccess()) {
                deleted.setValue(new Event<>(true));
            } else {
                failure.setValue(new Event<>(R.string.data_delete_failed));
            }
        });
    }

    @StringRes
    private static int deleteErrorFor(AuthService.Result result) {
        if (result == null) {
            return R.string.data_delete_failed;
        }
        switch (result.status) {
            case EMPTY_FIELDS:
                return R.string.data_delete_password_required;
            case LOCKED_OUT:
                return R.string.data_delete_locked;
            default:
                return R.string.data_delete_wrong_password;
        }
    }

    /** One operation at a time; false when one is already running. */
    private boolean start() {
        if (Boolean.TRUE.equals(busy.getValue())) {
            return false;
        }
        busy.setValue(true);
        return true;
    }
}
