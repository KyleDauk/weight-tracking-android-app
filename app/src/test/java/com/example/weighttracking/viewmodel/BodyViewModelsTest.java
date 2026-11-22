/*
 * File:     BodyViewModelsTest.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  2.0 (Enhancement One: software design and engineering)
 * Purpose:  Unit tests for the Measurements and Profile ViewModels.
 */
package com.example.weighttracking.viewmodel;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;

import com.example.weighttracking.FakeClock;
import com.example.weighttracking.R;
import com.example.weighttracking.data.UserProfile;
import com.example.weighttracking.data.WeightEntry;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;

import java.util.Calendar;

public class BodyViewModelsTest {

    @Rule
    public InstantTaskExecutorRule instantLiveData = new InstantTaskExecutorRule();

    private static final long USER = 7;

    private FakeRepository repo;
    private FakeClock clock;

    @Before
    public void setUp() {
        repo = new FakeRepository();
        clock = new FakeClock();
    }

    private Calendar today() {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(clock.nowMillis());
        return c;
    }

    // ---------- MeasurementsViewModel ----------

    @Test
    public void bmiUsesStoredHeightAndLatestWeight() {
        repo.profile.setHeightInches(70);
        repo.weights.add(new WeightEntry(1, "Nov 1, 2026", 180, null));

        MeasurementsViewModel vm = new MeasurementsViewModel(repo, USER, clock);
        vm.load();

        assertEquals(70.0, vm.getStoredHeight().getValue(), 1e-9);
        assertEquals(25.82, vm.getBmi().getValue().value, 0.01);
        assertEquals(R.string.bmi_overweight, vm.getBmi().getValue().labelRes);
    }

    @Test
    public void bmiAsksForAWeightWhenNoneLogged() {
        MeasurementsViewModel vm = new MeasurementsViewModel(repo, USER, clock);
        vm.load();
        assertNull(vm.getBmi().getValue().value);
        assertEquals(R.string.bmi_needs_weight, vm.getBmi().getValue().labelRes);
    }

    @Test
    public void partialHeightIsNotSaved() {
        repo.weights.add(new WeightEntry(1, "Nov 1, 2026", 180, null));
        MeasurementsViewModel vm = new MeasurementsViewModel(repo, USER, clock);
        vm.load();
        int before = repo.heightSaves;

        vm.onHeightChanged("7");   // on the way to typing 72
        assertEquals(before, repo.heightSaves);
        assertEquals(R.string.error_height_range, vm.getBmi().getValue().labelRes);

        vm.onHeightChanged("72");
        assertEquals(before + 1, repo.heightSaves);
        assertEquals(72.0, repo.profile.getHeightInches(), 1e-9);
    }

    @Test
    public void saveMeasurementUpdatesHistoryAndRatio() {
        repo.profile.setSex(UserProfile.Sex.MALE);
        MeasurementsViewModel vm = new MeasurementsViewModel(repo, USER, clock);
        vm.load();
        vm.save("34", "40", today());

        assertEquals(1, vm.getHistory().getValue().size());
        assertEquals(0.85, vm.getWaistToHip().getValue().value, 1e-9);
        assertEquals(R.string.whr_low, vm.getWaistToHip().getValue().labelRes);
        assertTrue(vm.getSaved().getValue().getIfNotHandled());
    }

    @Test
    public void invalidMeasurementsAreNotSaved() {
        MeasurementsViewModel vm = new MeasurementsViewModel(repo, USER, clock);
        vm.save("340", "", today());
        assertEquals(Integer.valueOf(R.string.error_waist_range), vm.getWaistError().getValue());
        assertEquals(Integer.valueOf(R.string.error_value_required), vm.getHipError().getValue());
        assertTrue(repo.measurements.isEmpty());
    }

    // ---------- ProfileViewModel ----------

    @Test
    public void profileSavePreservesHeight() {
        repo.profile.setHeightInches(72);
        ProfileViewModel vm = new ProfileViewModel(repo, USER);
        vm.load();

        UserProfile edited = vm.getProfile().getValue();
        edited.setDisplayName("John");
        edited.setGoal(UserProfile.TrainingGoal.RECOMPOSITION);
        vm.save(edited);

        assertEquals("John", repo.profile.getDisplayName());
        assertEquals(72.0, repo.profile.getHeightInches(), 1e-9);
        assertTrue(vm.getSaved().getValue().getIfNotHandled());
    }

    @Test
    public void profileSaveFailureKeepsScreenOpen() {
        ProfileViewModel vm = new ProfileViewModel(repo, USER);
        vm.load();
        repo.failWrites = true;
        vm.save(vm.getProfile().getValue());
        assertNull(vm.getSaved().getValue());
        assertEquals(Integer.valueOf(R.string.error_save_failed),
                vm.getFailure().getValue().getIfNotHandled());
    }
}
