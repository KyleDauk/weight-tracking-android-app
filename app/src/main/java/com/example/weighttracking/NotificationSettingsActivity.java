/*
 * File:     NotificationSettingsActivity.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  2.0 (Enhancement One: software design and engineering).
 *           Replaces SmsPermissionActivity from version 1.0 (CS 360,
 *           Mobile Architecture and Programming, August 2026).
 * Purpose:  Explains goal notifications and requests the Android 13
 *           POST_NOTIFICATIONS permission.
 */
package com.example.weighttracking;

import android.Manifest;
import android.os.Build;
import android.os.Bundle;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.ContextCompat;

import com.example.weighttracking.notify.GoalNotifier;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;

/**
 * Goal notification permission screen.
 *
 * Keeps the behavior the CS 360 rubric asked of the SMS screen: explain
 * the purpose before asking, request the permission at runtime, report the
 * result, and keep the rest of the app fully usable if the user declines.
 * What changed is the permission: SEND_SMS and the phone number field are
 * gone, replaced by POST_NOTIFICATIONS, which Android 13 and later require
 * for any notification. On older versions notifications are allowed by
 * default, so the screen just reports their state.
 *
 * This screen has no stored data, so it has no ViewModel; its only state is
 * the platform permission, which is read fresh each time it resumes.
 */
public class NotificationSettingsActivity extends SecureActivity {

    private TextView textStatus;
    private MaterialButton buttonAllow;

    /** The modern replacement for onRequestPermissionsResult. */
    private final ActivityResultLauncher<String> permissionRequest =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(),
                    granted -> showStatus());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!ensureSignedIn()) {
            return;
        }
        setContentView(R.layout.activity_notification_settings);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        textStatus = findViewById(R.id.textNotificationStatus);
        buttonAllow = findViewById(R.id.buttonAllowNotifications);
        MaterialButton buttonSkip = findViewById(R.id.buttonSkipNotifications);

        buttonAllow.setOnClickListener(v -> requestPermission());
        // An explicit decline. The app keeps working; only alerts stop.
        buttonSkip.setOnClickListener(v -> {
            textStatus.setText(R.string.notifications_status_off);
            textStatus.setTextColor(ContextCompat.getColor(this, R.color.status_neutral));
        });
    }

    /** The user may have changed the setting in system settings, so re-check. */
    @Override
    protected void onResume() {
        super.onResume();
        if (!isFinishing() && textStatus != null) {
            showStatus();
        }
    }

    private void requestPermission() {
        if (GoalNotifier.canNotify(this)) {
            showStatus();
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissionRequest.launch(Manifest.permission.POST_NOTIFICATIONS);
        } else {
            // Before Android 13 there is no runtime prompt; notifications
            // were turned off in system settings, which only the user can undo.
            showStatus();
        }
    }

    private void showStatus() {
        if (GoalNotifier.canNotify(this)) {
            textStatus.setText(R.string.notifications_status_on);
            textStatus.setTextColor(ContextCompat.getColor(this, R.color.status_success));
            buttonAllow.setEnabled(false);
        } else if (GoalNotifier.needsRuntimePermission()) {
            textStatus.setText(R.string.notifications_status_not_set);
            textStatus.setTextColor(ContextCompat.getColor(this, R.color.status_neutral));
            buttonAllow.setEnabled(true);
        } else {
            textStatus.setText(R.string.notifications_status_blocked);
            textStatus.setTextColor(ContextCompat.getColor(this, R.color.status_neutral));
            buttonAllow.setEnabled(false);
        }
    }
}
