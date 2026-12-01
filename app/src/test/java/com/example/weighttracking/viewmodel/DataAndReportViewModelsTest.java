/*
 * File:     DataAndReportViewModelsTest.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases)
 * Purpose:  JVM unit tests for ReportViewModel and DataViewModel against the
 *           in-memory fake repository.
 */
package com.example.weighttracking.viewmodel;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;

import com.example.weighttracking.FakeClock;
import com.example.weighttracking.R;
import com.example.weighttracking.data.ProgressReport;
import com.example.weighttracking.data.WeightEntry;
import com.example.weighttracking.data.db.PeriodSummary;
import com.example.weighttracking.domain.csv.WeightCsv;
import com.example.weighttracking.security.AuthService;
import com.example.weighttracking.security.InMemoryUserStore;
import com.example.weighttracking.security.PasswordHasher;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;

import java.io.StringReader;
import java.io.StringWriter;
import java.security.SecureRandom;
import java.util.Collections;
import java.util.concurrent.Executor;

public class DataAndReportViewModelsTest {

    @Rule
    public InstantTaskExecutorRule instantLiveData = new InstantTaskExecutorRule();

    private final Executor inline = Runnable::run;

    private FakeRepository repo;
    private FakeClock clock;
    private AuthService auth;
    private long user;

    @Before
    public void setUp() {
        repo = new FakeRepository();
        clock = new FakeClock();
        auth = new AuthService(new InMemoryUserStore(),
                new PasswordHasher(1_000, new SecureRandom()), clock);
        user = auth.register("JohnDoe", "Password1").userId;
    }

    private DataViewModel dataViewModel() {
        return new DataViewModel(repo, auth, user, inline, inline, clock);
    }

    private static ProgressReport oneWeek() {
        PeriodSummary s = new PeriodSummary();
        s.period = "2026-11-16";
        s.entries = 3;
        s.average = 200.0;
        s.minimum = 199.0;
        s.maximum = 201.0;
        return ProgressReport.from(ProgressReport.Period.WEEKLY,
                Collections.singletonList(s), 205.0, 199.0);
    }

    // ---------- ReportViewModel ----------

    @Test
    public void reportLoadsWeeklyFirstAndSwitchesToMonthly() {
        repo.report = oneWeek();
        ReportViewModel vm = new ReportViewModel(repo, user);
        vm.load();
        assertEquals(ProgressReport.Period.WEEKLY, repo.lastReportPeriod);
        assertEquals(1, vm.getReport().getValue().rows.size());
        assertEquals(-6.0, vm.getReport().getValue().totalChange, 1e-9);

        vm.select(ProgressReport.Period.MONTHLY);
        assertEquals(ProgressReport.Period.MONTHLY, repo.lastReportPeriod);
        assertEquals(ProgressReport.Period.MONTHLY, vm.getPeriod().getValue());
    }

    @Test
    public void reportFailureShowsAMessage() {
        repo.failReads = true;
        ReportViewModel vm = new ReportViewModel(repo, user);
        vm.load();
        assertEquals(Integer.valueOf(R.string.error_load_failed), vm.getFailure().getValue().peek());
        assertNull(vm.getReport().getValue());
    }

    // ---------- DataViewModel: export and import ----------

    @Test
    public void exportReportsTheRowCount() {
        repo.weights.add(new WeightEntry(1, "Nov 1, 2026", 205.0, null));
        StringWriter out = new StringWriter();
        DataViewModel vm = dataViewModel();
        vm.export(() -> out);
        assertEquals(Integer.valueOf(1), vm.getExported().getValue().peek());
        assertTrue(out.toString().startsWith(WeightCsv.HEADER));
        assertFalse(vm.isBusy().getValue());
    }

    @Test
    public void exportFailureShowsAMessage() {
        repo.failReads = true;
        DataViewModel vm = dataViewModel();
        vm.export(StringWriter::new);
        assertEquals(Integer.valueOf(R.string.data_export_failed), vm.getFailure().getValue().peek());
    }

    @Test
    public void importPublishesAcceptedAndRejectedRows() {
        DataViewModel vm = dataViewModel();
        vm.importFrom(() -> new StringReader("date,weight_lb\n2026-01-02,200\n2026-01-03,9\n"));
        WeightCsv.ParseResult r = vm.getImportResult().getValue();
        assertNotNull(r);
        assertEquals(1, r.accepted.size());
        assertEquals(WeightCsv.RowProblem.OUT_OF_RANGE, r.rejected.get(0).problem);
        assertEquals(1, repo.weights.size());
    }

    @Test
    public void everyCsvProblemHasAMessage() {
        for (WeightCsv.FileProblem p : WeightCsv.FileProblem.values()) {
            assertTrue(ErrorMessages.forFileProblem(p) != 0);
        }
        for (WeightCsv.RowProblem p : WeightCsv.RowProblem.values()) {
            assertTrue(ErrorMessages.forRowProblem(p) != 0);
        }
    }

    // ---------- DataViewModel: account deletion ----------

    @Test
    public void wrongPasswordKeepsTheAccount() {
        DataViewModel vm = dataViewModel();
        vm.deleteAccount("Wrong1234");
        assertEquals(Integer.valueOf(R.string.data_delete_wrong_password), vm.getDeleteError().getValue());
        assertFalse(repo.accountDeleted);
        assertNull(vm.getDeleted().getValue());
        assertFalse(vm.isBusy().getValue());
    }

    @Test
    public void emptyPasswordAsksForIt() {
        DataViewModel vm = dataViewModel();
        vm.deleteAccount("");
        assertEquals(Integer.valueOf(R.string.data_delete_password_required),
                vm.getDeleteError().getValue());
        assertFalse(repo.accountDeleted);
    }

    @Test
    public void repeatedWrongPasswordsLockDeletion() {
        DataViewModel vm = dataViewModel();
        for (int i = 0; i < AuthService.MAX_FAILED_ATTEMPTS; i++) {
            vm.deleteAccount("Wrong1234");
        }
        vm.deleteAccount("Password1");
        assertEquals(Integer.valueOf(R.string.data_delete_locked), vm.getDeleteError().getValue());
        assertFalse(repo.accountDeleted);
    }

    @Test
    public void correctPasswordDeletesTheAccount() {
        repo.weights.add(new WeightEntry(1, "Nov 1, 2026", 205.0, null));
        DataViewModel vm = dataViewModel();
        vm.deleteAccount("Password1");
        assertTrue(repo.accountDeleted);
        assertTrue(vm.getDeleted().getValue().peek());
        assertNull(vm.getDeleteError().getValue());
        assertTrue(repo.weights.isEmpty());
    }

    @Test
    public void deletionFailureIsReported() {
        repo.failWrites = true;
        DataViewModel vm = dataViewModel();
        vm.deleteAccount("Password1");
        assertEquals(Integer.valueOf(R.string.data_delete_failed), vm.getFailure().getValue().peek());
        assertNull(vm.getDeleted().getValue());
    }
}
