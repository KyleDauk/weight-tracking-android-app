/*
 * File:     GoalNotifier.java
 * Author:   Kyle Dauk
 * Course:   CS 499 Computer Science Capstone, SNHU
 * Date:     November 2026
 * Version:  2.0 (Enhancement One: software design and engineering)
 * Purpose:  Posts the local "goal reached" notification that replaced SMS.
 */
package com.example.weighttracking.notify;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.example.weighttracking.LoginActivity;
import com.example.weighttracking.R;

/**
 * Goal-reached alerts.
 *
 * Version 1.0 sent an SMS with SmsManager. That needed the SEND_SMS
 * permission, which Google Play restricts to default messaging apps, and a
 * stored phone number, which is personal data the app did not otherwise
 * need. It also sent health information over the carrier network to a
 * number that might not be the user's. A local notification reaches the
 * same person on the same device with none of those costs.
 *
 * Privacy on the lock screen: the notification is marked VISIBILITY_PRIVATE
 * and supplies a generic public version, so a locked phone shows only
 * "Weight Tracking update" and not the user's progress. No weight value is
 * ever included in the text.
 */
public final class GoalNotifier {

    static final String CHANNEL_ID = "goal_alerts";
    private static final int NOTIFICATION_ID = 1001;

    private GoalNotifier() {
    }

    /**
     * True when a notification can be shown: on Android 13 and later the
     * runtime POST_NOTIFICATIONS permission must be granted, and on every
     * version the user must not have blocked the app's notifications.
     */
    public static boolean canNotify(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(context,
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled();
    }

    /** True when this Android version requires a runtime permission prompt. */
    public static boolean needsRuntimePermission() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU;
    }

    /**
     * Shows the goal-reached notification if allowed.
     *
     * @return true if it was posted; false if permission is missing, in
     *         which case the save that triggered it is unaffected
     */
    public static boolean notifyGoalReached(Context context) {
        Context app = context.getApplicationContext();
        if (!canNotify(app)) {
            return false;
        }
        createChannel(app);

        // Opening the notification goes through the login screen, so it
        // can never bypass authentication. FLAG_IMMUTABLE stops another app
        // from altering this intent (required for apps targeting API 31+).
        Intent open = new Intent(app, LoginActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent tap = PendingIntent.getActivity(app, 0, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        android.app.Notification publicVersion = new NotificationCompat.Builder(app, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notifications)
                .setContentTitle(app.getString(R.string.app_name))
                .setContentText(app.getString(R.string.notification_public_text))
                .build();

        NotificationCompat.Builder builder = new NotificationCompat.Builder(app, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notifications)
                .setContentTitle(app.getString(R.string.notification_goal_title))
                .setContentText(app.getString(R.string.notification_goal_text))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(publicVersion)
                .setContentIntent(tap)
                .setAutoCancel(true);

        try {
            NotificationManagerCompat.from(app).notify(NOTIFICATION_ID, builder.build());
            return true;
        } catch (SecurityException e) {
            // Permission revoked between the check and the post.
            return false;
        }
    }

    /** Channels are required on Android 8.0 (API 26), the new minSdk. Safe to call repeatedly. */
    private static void createChannel(Context context) {
        NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
                context.getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT);
        channel.setDescription(context.getString(R.string.notification_channel_description));
        channel.setLockscreenVisibility(android.app.Notification.VISIBILITY_PRIVATE);
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager != null) {
            manager.createNotificationChannel(channel);
        }
    }
}
