/*
 * File:     AppFlowTest.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  2.0 (Enhancement One: software design and engineering)
 * Purpose:  End-to-end UI tests run on the JVM with Robolectric and
 *           Espresso: login, account creation, session protection, logout,
 *           and saving a weight that triggers the goal notification.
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
        context.deleteDatabase("weight_tracking.db");
    }

    @After
    public void tearDown() {
        AppContainer.resetForTesting();
        context.deleteDatabase("weight_tracking.db");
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
}
