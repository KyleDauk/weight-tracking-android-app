/*
 * File:     LoginActivityTest.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  2.0 (Enhancement One: software design and engineering)
 * Purpose:  Espresso smoke test of the login screen on a real device or
 *           emulator (run with ./gradlew connectedAndroidTest). The same
 *           checks also run on the JVM in CI through Robolectric
 *           (see app/src/test/.../ui/AppFlowTest).
 */
package com.example.weighttracking;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.action.ViewActions.typeText;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.isEnabled;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;

import android.os.SystemClock;

import androidx.test.ext.junit.rules.ActivityScenarioRule;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class LoginActivityTest {

    @Rule
    public ActivityScenarioRule<LoginActivity> rule =
            new ActivityScenarioRule<>(LoginActivity.class);

    @Test
    public void loginScreenShowsBothActions() {
        onView(withId(R.id.buttonLogIn)).perform(scrollTo()).check(matches(isDisplayed()));
        onView(withId(R.id.buttonCreateAccount)).check(matches(isEnabled()));
    }

    @Test
    public void emptyFieldsShowAnError() {
        onView(withId(R.id.buttonLogIn)).perform(scrollTo(), click());
        // The check runs on a background thread; give it a moment to report.
        SystemClock.sleep(500);
        onView(withId(R.id.textLoginError))
                .check(matches(isDisplayed()))
                .check(matches(withText(R.string.login_error_empty)));
    }

    @Test
    public void weakPasswordIsRejected() {
        onView(withId(R.id.editUsername)).perform(typeText("EspressoUser"), closeSoftKeyboard());
        onView(withId(R.id.editPassword)).perform(typeText("password"), closeSoftKeyboard());
        onView(withId(R.id.buttonCreateAccount)).perform(scrollTo(), click());
        SystemClock.sleep(500);
        onView(withId(R.id.textLoginError))
                .check(matches(withText(R.string.login_error_password_mix)));
    }
}
