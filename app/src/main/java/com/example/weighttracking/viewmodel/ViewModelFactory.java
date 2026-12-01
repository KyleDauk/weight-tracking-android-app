/*
 * File:     ViewModelFactory.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases).
 *           Version 2.0 added this class in Enhancement One.
 * Purpose:  Builds each ViewModel with its dependencies.
 */
package com.example.weighttracking.viewmodel;

import androidx.annotation.NonNull;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import com.example.weighttracking.data.AppContainer;
import com.example.weighttracking.domain.Clock;

/**
 * Android creates ViewModels through ViewModelProvider, which by default can
 * only call a no-argument constructor. This factory lets each ViewModel
 * receive its repository, user id, and other dependencies through its
 * constructor, which is what makes them testable with fakes.
 */
public final class ViewModelFactory implements ViewModelProvider.Factory {

    private final AppContainer container;
    private final long userId;

    /**
     * @param userId the signed-in user, taken from SessionManager; ignored
     *               by LoginViewModel, which runs before anyone is signed in
     */
    public ViewModelFactory(AppContainer container, long userId) {
        this.container = container;
        this.userId = userId;
    }

    @NonNull
    @Override
    public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
        ViewModel vm;
        if (modelClass == LoginViewModel.class) {
            vm = new LoginViewModel(container.authService(), container.sessionManager(),
                    container.ioExecutor(), container.mainExecutor(), Clock.SYSTEM);
        } else if (modelClass == WeightGridViewModel.class) {
            vm = new WeightGridViewModel(container.repository(), userId, Clock.SYSTEM);
        } else if (modelClass == AddWeightViewModel.class) {
            vm = new AddWeightViewModel(container.repository(), userId, Clock.SYSTEM);
        } else if (modelClass == GoalWeightViewModel.class) {
            vm = new GoalWeightViewModel(container.repository(), userId);
        } else if (modelClass == MeasurementsViewModel.class) {
            vm = new MeasurementsViewModel(container.repository(), userId, Clock.SYSTEM);
        } else if (modelClass == ProfileViewModel.class) {
            vm = new ProfileViewModel(container.repository(), userId);
        } else if (modelClass == ReportViewModel.class) {
            vm = new ReportViewModel(container.repository(), userId);
        } else if (modelClass == DataViewModel.class) {
            vm = new DataViewModel(container.repository(), container.authService(), userId,
                    container.ioExecutor(), container.mainExecutor(), Clock.SYSTEM);
        } else {
            throw new IllegalArgumentException("Unknown ViewModel: " + modelClass.getName());
        }
        return modelClass.cast(vm);
    }
}
