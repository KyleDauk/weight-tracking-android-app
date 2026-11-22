/*
 * File:     ProfileViewModel.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  2.0 (Enhancement One: software design and engineering)
 * Purpose:  Loads and saves the user's profile.
 */
package com.example.weighttracking.viewmodel;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.example.weighttracking.R;
import com.example.weighttracking.data.TrackerRepository;
import com.example.weighttracking.data.UserProfile;

/**
 * Profile screen logic. The profile is loaded once and held here, so the
 * form survives rotation, and the whole object is written back on save,
 * which preserves the height set on the Measurements screen.
 */
public class ProfileViewModel extends ViewModel {

    private final TrackerRepository repository;
    private final long userId;

    private final MutableLiveData<UserProfile> profile = new MutableLiveData<>();
    private final MutableLiveData<Event<Boolean>> saved = new MutableLiveData<>();
    private final MutableLiveData<Event<Integer>> failure = new MutableLiveData<>();
    private boolean loaded;

    public ProfileViewModel(TrackerRepository repository, long userId) {
        this.repository = repository;
        this.userId = userId;
    }

    public LiveData<UserProfile> getProfile() {
        return profile;
    }

    public LiveData<Event<Boolean>> getSaved() {
        return saved;
    }

    public LiveData<Event<Integer>> getFailure() {
        return failure;
    }

    public void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        repository.loadProfile(userId, result -> {
            if (result.isSuccess()) {
                profile.setValue(result.getValue());
            } else {
                failure.setValue(new Event<>(R.string.error_load_failed));
            }
        });
    }

    /** Saves the edited profile; the screen closes only after it succeeds. */
    public void save(UserProfile edited) {
        repository.saveProfile(userId, edited, result -> {
            if (result.isSuccess()) {
                profile.setValue(edited);
                saved.setValue(new Event<>(true));
            } else {
                failure.setValue(new Event<>(R.string.error_save_failed));
            }
        });
    }
}
