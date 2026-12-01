/*
 * File:     AppFlowTest.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  4.0 (Enhancement Three: databases).
 *           Version 2.0 added this test class in Enhancement One.
 * Purpose:  End-to-end UI tests run on the JVM with Robolectric and
 *           Espresso: login, account creation, session protection, logout,
 *           saving a weight that triggers the goal notification, and
 *           (version 3.0) the trend card, date ordering, and the
 *           unusual-value confirmation dialog, and (version 4.0) the SQL
 *           progress report and password-confirmed account deletion.
 */
package com.example.weighttracking.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.typeText;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.app.Application;
import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.os.Looper;
import android.widget.EditText;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.example.weighttracking.AddWeightActivity;
import com.example.weighttracking.LoginActivity;
import com.example.weighttracking.R;
import com.example.weighttracking.WeightGridActivity;
import com.example.weighttracking.data.AppContainer;
import com.example.weighttracking.data.db.DatabaseProvider;
import com.example.weighttracking.security.AuthService;
import com.example.weighttracking.security.SessionManager;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;

import java.util.function.BooleanSupplier;

@RunWith(AndroidJUnit4.class)
// A full-size phone screen, so Espresso sees every button as displayed.
@Config(sdk = 34, qualifiers = "w411dp-h891dp-xxhdpi")
@LooperMode(LooperMode.Mode.PAUSED)
public class AppFlowTest {

    private Context context;

    @Before
    public void setUp() {
        context = ApplicationProvider.getApplicationContext();
        AppContainer.resetForTesting();
        context.deleteDatabase(DatabaseProvider.NAME);
    }

    @After
    public void tearDown() {
        AppContainer.resetForTesting();
        context.deleteDatabase(DatabaseProvider.NAME);
    }

    /**
     * Repository and login work runs on a real background thread, which
     * Espresso does not wait for, so tests poll: run queued main-thread
     * work, check the condition, and repeat until a 30-second limit.
     */
    private static void waitUntil(String what, BooleanSupplier condition) {
        long deadline = System.currentTimeMillis() + 30_000;
        while (true) {
            shadowOf(Looper.getMainLooper()).idle();
            if (condition.getAsBoolean()) {
                return;
            }
            if (System.currentTimeMillis() > deadline) {
                fail("Timed out waiting for: " + what);
            }
            try {
                Thread.sleep(25);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    /** Registers an account directly and starts a session for it. */
    private long signInTestUser() {
        AuthService.Result r = AppContainer.get(context).authService()
                .register("JohnDoe", "Password1");
        assertEquals(AuthService.Status.SUCCESS, r.status);
        SessionManager.getInstance().start(r.userId);
        return r.userId;
    }

    @Test
    public void emptyLoginShowsErrorMessage() {
        try (ActivityScenario<LoginActivity> ignored = ActivityScenario.launch(LoginActivity.class)) {
            onView(withId(R.id.buttonLogIn)).perform(click());
            waitUntil("error shown", () -> {
                final boolean[] visible = {false};
                ignored.onActivity(a -> visible[0] =
                        a.findViewById(R.id.textLoginError).getVisibility() == android.view.View.VISIBLE);
                return visible[0];
            });
            onView(withId(R.id.textLoginError))
                    .check(matches(isDisplayed()))
                    .check(matches(withText(R.string.login_error_empty)));
        }
    }

    @Test
    public void weakPasswordIsRejectedOnCreateAccount() {
        try (ActivityScenario<LoginActivity> scenario = ActivityScenario.launch(LoginActivity.class)) {
            onView(withId(R.id.editUsername)).perform(typeText("JohnDoe"), closeSoftKeyboard());
            onView(withId(R.id.editPassword)).perform(typeText("password"), closeSoftKeyboard());
            onView(withId(R.id.buttonCreateAccount)).perform(click());
            waitUntil("weak password message", () -> {
                final String[] text = {""};
                scenario.onActivity(a -> text[0] =
                        ((android.widget.TextView) a.findViewById(R.id.textLoginError))
                                .getText().toString());
                return text[0].equals(context.getString(R.string.login_error_password_mix));
            });
        }
    }

    @Test
    public void createAccountOpensTheWeightGrid() {
        ActivityController<LoginActivity> controller =
                Robolectric.buildActivity(LoginActivity.class).setup();
        LoginActivity activity = controller.get();
        ((EditText) activity.findViewById(R.id.editUsername)).setText("JohnDoe");
        ((EditText) activity.findViewById(R.id.editPassword)).setText("Password1");
        activity.findViewById(R.id.buttonCreateAccount).performClick();

        // Real PBKDF2 at 600,000 iterations runs here, off the main thread.
        waitUntil("grid opened", () -> shadowOf(activity).peekNextStartedActivity() != null);
        Intent next = shadowOf(activity).getNextStartedActivity();
        assertEquals(WeightGridActivity.class.getName(), next.getComponent().getClassName());
        assertEquals(SessionManager.State.ACTIVE, SessionManager.getInstance().check());
        controller.pause().stop().destroy();
    }

    @Test
    public void protectedScreenWithoutSessionRedirectsToLogin() {
        ActivityController<WeightGridActivity> controller =
                Robolectric.buildActivity(WeightGridActivity.class).create();
        WeightGridActivity activity = controller.get();
        assertTrue(activity.isFinishing());
        Intent next = shadowOf(activity).getNextStartedActivity();
        assertEquals(LoginActivity.class.getName(), next.getComponent().getClassName());
        assertTrue("Back stack is cleared",
                (next.getFlags() & Intent.FLAG_ACTIVITY_CLEAR_TASK) != 0);
    }

    @Test
    public void logOutEndsSessionAndReturnsToLogin() {
        signInTestUser();
        ActivityController<WeightGridActivity> controller =
                Robolectric.buildActivity(WeightGridActivity.class).setup();
        WeightGridActivity activity = controller.get();

        com.google.android.material.appbar.MaterialToolbar toolbar =
                activity.findViewById(R.id.toolbar);
        toolbar.getMenu().performIdentifierAction(R.id.action_log_out, 0);
        assertEquals(SessionManager.State.SIGNED_OUT, SessionManager.getInstance().check());
        Intent next = shadowOf(activity).getNextStartedActivity();
        assertEquals(LoginActivity.class.getName(), next.getComponent().getClassName());
    }

    @Test
    public void savingAWeightThatReachesGoalPostsPrivateNotification() {
        long userId = signInTestUser();
        AppContainer container = AppContainer.get(context);
        final boolean[] goalSaved = {false};
        container.repository().saveGoal(userId, 210.0, r -> goalSaved[0] = r.isSuccess());
        waitUntil("goal saved", () -> goalSaved[0]);

        Application app = (Application) context;
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS);

        ActivityController<AddWeightActivity> controller =
                Robolectric.buildActivity(AddWeightActivity.class).setup();
        AddWeightActivity activity = controller.get();
        ((EditText) activity.findViewById(R.id.editWeight)).setText("205.6");
        activity.findViewById(R.id.buttonSaveWeight).performClick();

        waitUntil("screen closes after save", activity::isFinishing);

        NotificationManager nm = context.getSystemService(NotificationManager.class);
        assertEquals(1, shadowOf(nm).getAllNotifications().size());
        Notification n = shadowOf(nm).getAllNotifications().get(0);
        assertEquals(Notification.VISIBILITY_PRIVATE, n.visibility);
        assertNotNull("Lock screen shows a generic public version", n.publicVersion);

        final int[] count = {-1};
        container.repository().loadWeights(userId, r -> count[0] = r.getValue().size());
        waitUntil("weights loaded", () -> count[0] >= 0);
        assertEquals(1, count[0]);
    }

    @Test
    public void outOfRangeWeightShowsFieldError() {
        signInTestUser();
        ActivityController<AddWeightActivity> controller =
                Robolectric.buildActivity(AddWeightActivity.class).setup();
        AddWeightActivity activity = controller.get();
        ((EditText) activity.findViewById(R.id.editWeight)).setText("2056");
        activity.findViewById(R.id.buttonSaveWeight).performClick();
        shadowOf(Looper.getMainLooper()).idle();

        com.google.android.material.textfield.TextInputLayout layout =
                (com.google.android.material.textfield.TextInputLayout)
                        activity.findViewById(R.id.editWeight).getParent().getParent();
        assertEquals(context.getString(R.string.error_weight_range), layout.getError().toString());
        assertTrue(!activity.isFinishing());
    }

    /** Saves weights through the real repository and waits for each write. */
    private void seed(long userId, String date, double value) {
        final boolean[] done = {false};
        AppContainer.get(context).repository().addWeight(userId, date, value, r -> done[0] = true);
        waitUntil("seeded " + date, () -> done[0]);
    }

    @Test
    public void mainScreenShowsDateOrderAndTrendCard() {
        long userId = signInTestUser();
        java.time.LocalDate today = java.time.LocalDate.now();
        // Inserted out of order on purpose: the oldest date goes in last.
        seed(userId, com.example.weighttracking.domain.DateFormats.format(today.minusDays(2)), 199.0);
        seed(userId, com.example.weighttracking.domain.DateFormats.format(today), 198.0);
        seed(userId, com.example.weighttracking.domain.DateFormats.format(today.minusDays(4)), 200.0);
        final boolean[] goalSaved = {false};
        AppContainer.get(context).repository().saveGoal(userId, 190.0, r -> goalSaved[0] = r.isSuccess());
        waitUntil("goal saved", () -> goalSaved[0]);

        ActivityController<WeightGridActivity> controller =
                Robolectric.buildActivity(WeightGridActivity.class).setup();
        WeightGridActivity activity = controller.get();
        android.widget.TextView projection = activity.findViewById(R.id.textProjection);
        waitUntil("trend card filled", () -> projection.getText().toString().startsWith("At this pace"));

        android.widget.TextView average = activity.findViewById(R.id.textMovingAverage);
        assertEquals("7-day average: 199.0 lb", average.getText().toString());
        android.widget.TextView rate = activity.findViewById(R.id.textWeeklyRate);
        assertEquals("30-day trend: -3.5 lb per week", rate.getText().toString());

        androidx.recyclerview.widget.RecyclerView list = activity.findViewById(R.id.recyclerWeights);
        waitUntil("rows bound", () -> list.getAdapter() != null && list.getAdapter().getItemCount() == 3);
        list.measure(0, 0);
        list.layout(0, 0, 1080, 2000);
        android.widget.TextView firstRowWeight =
                list.getChildAt(0).findViewById(R.id.textRowWeight);
        assertEquals("Newest date first", "198.0", firstRowWeight.getText().toString());

        // 7-day range still shows all three (they are within 5 days).
        activity.findViewById(R.id.buttonRange7).performClick();
        waitUntil("range applied", () -> list.getAdapter().getItemCount() == 3);
    }

    @Test
    public void unusualWeightAsksForConfirmation() {
        long userId = signInTestUser();
        java.time.LocalDate today = java.time.LocalDate.now();
        seed(userId, com.example.weighttracking.domain.DateFormats.format(today.minusDays(1)), 185.0);

        ActivityController<AddWeightActivity> controller =
                Robolectric.buildActivity(AddWeightActivity.class).setup();
        AddWeightActivity activity = controller.get();
        ((EditText) activity.findViewById(R.id.editWeight)).setText("158");
        activity.findViewById(R.id.buttonSaveWeight).performClick();

        waitUntil("dialog shown", () -> org.robolectric.shadows.ShadowDialog.getLatestDialog() != null
                && org.robolectric.shadows.ShadowDialog.getLatestDialog().isShowing());
        assertTrue("Nothing saved before confirming", !activity.isFinishing());

        androidx.appcompat.app.AlertDialog dialog =
                (androidx.appcompat.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog();
        dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick();
        waitUntil("saved after confirming", activity::isFinishing);
    }

    // ---------- version 4.0 (Enhancement Three) ----------

    @Test
    public void progressReportShowsSqlAveragesForEachPeriod() {
        long userId = signInTestUser();
        java.time.LocalDate today = java.time.LocalDate.now();
        seed(userId, com.example.weighttracking.domain.DateFormats.format(today), 200.0);

        ActivityController<com.example.weighttracking.ReportActivity> controller =
                Robolectric.buildActivity(com.example.weighttracking.ReportActivity.class).setup();
        com.example.weighttracking.ReportActivity activity = controller.get();
        androidx.recyclerview.widget.RecyclerView list = activity.findViewById(R.id.recyclerReport);
        waitUntil("weekly row", () -> list.getAdapter() != null && list.getAdapter().getItemCount() == 1);
        list.measure(0, 0);
        list.layout(0, 0, 1080, 2000);
        android.widget.TextView average = list.getChildAt(0).findViewById(R.id.textAverage);
        assertEquals("200.0 lb average", average.getText().toString());
        android.widget.TextView total = activity.findViewById(R.id.textTotalChange);
        assertEquals("+0.0 lb", total.getText().toString());

        activity.findViewById(R.id.buttonMonthly).performClick();
        String month = today.format(java.time.format.DateTimeFormatter.ofPattern("MMMM uuuu",
                java.util.Locale.US));
        waitUntil("monthly row", () -> {
            list.measure(0, 0);
            list.layout(0, 0, 1080, 2000);
            return list.getChildCount() == 1 && month.equals(((android.widget.TextView)
                    list.getChildAt(0).findViewById(R.id.textPeriod)).getText().toString());
        });
    }

    @Test
    public void deletingTheAccountNeedsThePasswordAndErasesIt() {
        long userId = signInTestUser();
        seed(userId, com.example.weighttracking.domain.DateFormats.format(java.time.LocalDate.now()), 200.0);

        ActivityController<com.example.weighttracking.DataActivity> controller =
                Robolectric.buildActivity(com.example.weighttracking.DataActivity.class).setup();
        com.example.weighttracking.DataActivity activity = controller.get();
        activity.findViewById(R.id.buttonDeleteAccount).performClick();
        shadowOf(Looper.getMainLooper()).idle();

        androidx.appcompat.app.AlertDialog dialog =
                (androidx.appcompat.app.AlertDialog) org.robolectric.shadows.ShadowDialog.getLatestDialog();
        EditText password = dialog.findViewById(R.id.editConfirmPassword);
        com.google.android.material.textfield.TextInputLayout layout =
                dialog.findViewById(R.id.layoutConfirmPassword);

        password.setText("Wrong1234");
        dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick();
        waitUntil("wrong password rejected", () -> layout.getError() != null);
        assertEquals(context.getString(R.string.data_delete_wrong_password), layout.getError().toString());
        assertTrue("Dialog stays open", dialog.isShowing());

        password.setText("Password1");
        dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick();
        waitUntil("returned to login", activity::isFinishing);
        assertEquals(SessionManager.State.SIGNED_OUT, SessionManager.getInstance().check());
        Intent next = shadowOf(activity).getNextStartedActivity();
        assertEquals(LoginActivity.class.getName(), next.getComponent().getClassName());

        assertEquals("The account no longer exists", AuthService.Status.INVALID_CREDENTIALS,
                AppContainer.get(context).authService().logIn("JohnDoe", "Password1").status);
    }
}
