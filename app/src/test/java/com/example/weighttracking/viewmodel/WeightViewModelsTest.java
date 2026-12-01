/*
 * File:     WeightViewModelsTest.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  3.0 (Enhancement Two: algorithms and data structures).
 *           Version 2.0 added this test class in Enhancement One.
 * Purpose:  Unit tests for the weight grid, add/edit weight, and goal
 *           ViewModels, including the failure paths.
 */
package com.example.weighttracking.viewmodel;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;

import com.example.weighttracking.FakeClock;
import com.example.weighttracking.R;
import com.example.weighttracking.data.Dashboard;
import com.example.weighttracking.data.WeightEntry;
import com.example.weighttracking.domain.GoalSummary;
import com.example.weighttracking.viewmodel.AddWeightViewModel.Outcome;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;

import java.util.Calendar;

public class WeightViewModelsTest {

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

    // ---------- WeightGridViewModel ----------

    @Test
    public void gridLoadsEntriesAndSummary() {
        repo.weights.add(new WeightEntry(2, "Nov 2, 2026", 205.6, null));
        repo.weights.add(new WeightEntry(1, "Nov 1, 2026", 210.0, null));
        repo.goal = 180.0;

        WeightGridViewModel vm = new WeightGridViewModel(repo, USER, clock);
        vm.refresh();

        Dashboard d = vm.getDashboard().getValue();
        assertEquals(2, d.rows.size());
        assertEquals(GoalSummary.Status.REMAINING, d.summary.status);
        assertEquals(25.6, d.summary.remaining, 1e-9);
    }

    @Test
    public void backDatedEntryIsOrderedByDateNotInsertion() {
        // Version 2.0 bug: id 3 was inserted last but is the oldest reading.
        repo.weights.add(new WeightEntry(1, "Nov 5, 2026", 204.0, null));
        repo.weights.add(new WeightEntry(2, "Nov 10, 2026", 202.0, null));
        repo.weights.add(new WeightEntry(3, "Nov 1, 2026", 207.0, null));

        WeightGridViewModel vm = new WeightGridViewModel(repo, USER, clock);
        vm.refresh();
        Dashboard d = vm.getDashboard().getValue();

        assertEquals("Newest by date first", 2, d.rows.get(0).getId());
        assertEquals(-2.0, d.rows.get(0).getChangeFromPrevious(), 1e-9);
        assertEquals(-3.0, d.rows.get(1).getChangeFromPrevious(), 1e-9);
        assertNull("Oldest row has nothing to compare with",
                d.rows.get(2).getChangeFromPrevious());
        assertEquals("Goal card uses the latest date, not the last insert",
                202.0, d.summary.latest, 1e-9);
    }

    @Test
    public void rangeSelectionFiltersRows() {
        repo.weights.add(new WeightEntry(1, "Sep 1, 2026", 215.0, null));
        repo.weights.add(new WeightEntry(2, "Nov 8, 2026", 205.0, null));
        repo.weights.add(new WeightEntry(3, "Nov 12, 2026", 204.0, null));

        WeightGridViewModel vm = new WeightGridViewModel(repo, USER, clock);
        vm.refresh();
        assertEquals(3, vm.getDashboard().getValue().rows.size());

        vm.selectRange(WeightGridViewModel.RANGE_7);   // Nov 6 to Nov 12
        Dashboard d = vm.getDashboard().getValue();
        assertEquals(2, d.rows.size());
        assertEquals("Total still counts all history", 3, d.totalEntries);
        // The first row in range still compares with the row before it.
        assertEquals(-10.0, d.rows.get(1).getChangeFromPrevious(), 1e-9);
    }

    @Test
    public void gridDeleteRefreshesAndConfirms() {
        repo.weights.add(new WeightEntry(1, "Nov 1, 2026", 210.0, null));
        WeightGridViewModel vm = new WeightGridViewModel(repo, USER, clock);
        vm.refresh();

        vm.delete(repo.weights.get(0));
        assertTrue(vm.getDashboard().getValue().rows.isEmpty());
        assertEquals(Integer.valueOf(R.string.entry_deleted),
                vm.getMessage().getValue().getIfNotHandled());
    }

    @Test
    public void gridReportsLoadFailure() {
        repo.failReads = true;
        WeightGridViewModel vm = new WeightGridViewModel(repo, USER, clock);
        vm.refresh();
        assertEquals(Integer.valueOf(R.string.error_load_failed),
                vm.getMessage().getValue().getIfNotHandled());
    }

    // ---------- AddWeightViewModel ----------

    @Test
    public void addSavesValidWeight() {
        AddWeightViewModel vm = new AddWeightViewModel(repo, USER, clock);
        vm.save(AddWeightViewModel.NEW_ENTRY, "205.6", today());

        assertNull(vm.getWeightError().getValue());
        assertEquals(1, repo.weights.size());
        assertEquals(205.6, repo.weights.get(0).getWeightValue(), 1e-9);
        assertEquals(Outcome.SAVED, vm.getOutcome().getValue().getIfNotHandled());
        assertFalse(vm.isWorking().getValue());
    }

    @Test
    public void addRejectsOutOfRangeWeightWithoutSaving() {
        AddWeightViewModel vm = new AddWeightViewModel(repo, USER, clock);
        vm.save(AddWeightViewModel.NEW_ENTRY, "2056", today());
        assertEquals(Integer.valueOf(R.string.error_weight_range), vm.getWeightError().getValue());
        assertTrue(repo.weights.isEmpty());
    }

    @Test
    public void addRejectsFutureDate() {
        AddWeightViewModel vm = new AddWeightViewModel(repo, USER, clock);
        Calendar tomorrow = today();
        tomorrow.add(Calendar.DAY_OF_MONTH, 1);
        vm.save(AddWeightViewModel.NEW_ENTRY, "200", tomorrow);
        assertEquals(Integer.valueOf(R.string.error_date_future), vm.getDateError().getValue());
        assertTrue(repo.weights.isEmpty());
    }

    @Test
    public void addReportsGoalReached() {
        repo.goal = 180.0;
        AddWeightViewModel vm = new AddWeightViewModel(repo, USER, clock);
        vm.save(AddWeightViewModel.NEW_ENTRY, "179.5", today());
        assertEquals(Outcome.GOAL_REACHED, vm.getOutcome().getValue().getIfNotHandled());
    }

    @Test
    public void failedSaveShowsErrorInsteadOfSaved() {
        // Version 1.0 always said "Weight saved"; this is the fix.
        repo.failWrites = true;
        AddWeightViewModel vm = new AddWeightViewModel(repo, USER, clock);
        vm.save(AddWeightViewModel.NEW_ENTRY, "200", today());

        assertNull("No success outcome on failure", vm.getOutcome().getValue());
        assertEquals(Integer.valueOf(R.string.error_save_failed),
                vm.getFailure().getValue().getIfNotHandled());
        assertFalse("Save button re-enabled for retry", vm.isWorking().getValue());
    }

    @Test
    public void editUpdatesExistingRow() {
        repo.weights.add(new WeightEntry(5, "Oct 31, 2026", 210.0, null));
        AddWeightViewModel vm = new AddWeightViewModel(repo, USER, clock);
        vm.save(5, "208.2", today());
        assertEquals(1, repo.weights.size());
        assertEquals(208.2, repo.weights.get(0).getWeightValue(), 1e-9);
    }

    @Test
    public void deleteReportsOutcome() {
        repo.weights.add(new WeightEntry(5, "Oct 31, 2026", 210.0, null));
        AddWeightViewModel vm = new AddWeightViewModel(repo, USER, clock);
        vm.delete(5);
        assertTrue(repo.weights.isEmpty());
        assertEquals(Outcome.DELETED, vm.getOutcome().getValue().getIfNotHandled());
    }

    @Test
    public void secondEntryOnSameDateIsRefused() {
        AddWeightViewModel vm = new AddWeightViewModel(repo, USER, clock);
        vm.save(AddWeightViewModel.NEW_ENTRY, "200", today());
        assertEquals(1, repo.weights.size());

        AddWeightViewModel second = new AddWeightViewModel(repo, USER, clock);
        second.save(AddWeightViewModel.NEW_ENTRY, "199", today());
        assertEquals(Integer.valueOf(R.string.error_duplicate_date),
                second.getDateError().getValue());
        assertEquals(1, repo.weights.size());
        assertFalse(second.isWorking().getValue());
    }

    @Test
    public void unusualValueNeedsConfirmation() {
        // Ten steady days around 200 lb, then 158 typed instead of 198.
        for (int i = 1; i <= 10; i++) {
            repo.weights.add(new WeightEntry(i, "Nov " + i + ", 2026", 200 - i * 0.2, null));
        }
        AddWeightViewModel vm = new AddWeightViewModel(repo, USER, clock);
        vm.save(AddWeightViewModel.NEW_ENTRY, "158", today());

        assertEquals(158.0, vm.getConfirmUnusualValue().getValue().getIfNotHandled(), 1e-9);
        assertEquals("Nothing saved yet", 10, repo.weights.size());

        vm.save(AddWeightViewModel.NEW_ENTRY, "158", today(), true);
        assertEquals("Saved after the user confirmed", 11, repo.weights.size());
        assertEquals(Outcome.SAVED, vm.getOutcome().getValue().getIfNotHandled());
    }

    @Test
    public void eventIsDeliveredOnlyOnce() {
        AddWeightViewModel vm = new AddWeightViewModel(repo, USER, clock);
        vm.save(AddWeightViewModel.NEW_ENTRY, "200", today());
        Event<Outcome> event = vm.getOutcome().getValue();
        assertEquals(Outcome.SAVED, event.getIfNotHandled());
        assertNull("A rotation must not repeat the toast", event.getIfNotHandled());
    }

    // ---------- GoalWeightViewModel ----------

    @Test
    public void goalLoadsAndSaves() {
        repo.goal = 190.0;
        GoalWeightViewModel vm = new GoalWeightViewModel(repo, USER);
        vm.load();
        assertEquals(190.0, vm.getCurrentGoal().getValue(), 1e-9);

        vm.save("180");
        assertEquals(180.0, repo.goal, 1e-9);
        assertTrue(vm.getSaved().getValue().getIfNotHandled());
    }

    @Test
    public void goalUsesWeightRange() {
        GoalWeightViewModel vm = new GoalWeightViewModel(repo, USER);
        vm.save("5");
        assertEquals(Integer.valueOf(R.string.error_weight_range), vm.getGoalError().getValue());
        assertNull(repo.goal);
    }

    @Test
    public void goalSaveFailureIsReported() {
        repo.failWrites = true;
        GoalWeightViewModel vm = new GoalWeightViewModel(repo, USER);
        vm.save("180");
        assertNull(vm.getSaved().getValue());
        assertEquals(Integer.valueOf(R.string.error_save_failed),
                vm.getFailure().getValue().getIfNotHandled());
    }
}
