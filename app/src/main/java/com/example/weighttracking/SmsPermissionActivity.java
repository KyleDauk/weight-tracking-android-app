package com.example.weighttracking;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

/**
 * SMS permission prompt, phone number entry, and result display.
 *
 * Covers the SMS Notifications criterion:
 *   - Checks for SEND_SMS before any message would be sent.
 *   - Triggers a runtime permission request when the app does not hold it.
 *   - Reports the outcome, whether the user grants or denies.
 *   - Leaves the rest of the app fully usable on a denial.
 *
 * Granting permission alone is not enough to send a text: SmsManager also
 * needs a destination number, so this screen reveals a phone-number field
 * once permission is granted and persists it through
 * DatabaseHelper.setPhoneNumber(). AddWeightActivity reads that number back
 * when a saved weight reaches the goal.
 *
 * The manifest declares android.permission.SEND_SMS and the
 * android.hardware.telephony feature as required by the project directions.
 */
public class SmsPermissionActivity extends AppCompatActivity {

    /** Identifies this request in onRequestPermissionsResult. */
    private static final int REQUEST_SEND_SMS = 101;

    private DatabaseHelper dbHelper;
    private long userId;

    private TextView textSmsStatus;
    private MaterialButton buttonAllowSms;
    private View groupPhoneNumber;
    private TextInputEditText editPhoneNumber;
    private TextInputLayout layoutPhoneNumber;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_sms_permission);

        dbHelper = new DatabaseHelper(this);
        userId = getIntent().getLongExtra(Extras.USER_ID, -1);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        textSmsStatus = findViewById(R.id.textSmsStatus);
        buttonAllowSms = findViewById(R.id.buttonAllowSms);
        MaterialButton buttonSkipSms = findViewById(R.id.buttonSkipSms);

        groupPhoneNumber = findViewById(R.id.groupPhoneNumber);
        editPhoneNumber = findViewById(R.id.editPhoneNumber);
        layoutPhoneNumber = findViewById(R.id.layoutPhoneNumber);
        MaterialButton buttonSavePhone = findViewById(R.id.buttonSavePhone);

        editPhoneNumber.setText(dbHelper.getPhoneNumber(userId));
        buttonSavePhone.setOnClickListener(v -> savePhoneNumber());

        buttonAllowSms.setOnClickListener(v -> requestSmsPermission());

        // An explicit decline. The app keeps working; only notifications stop.
        buttonSkipSms.setOnClickListener(v -> {
            textSmsStatus.setText(R.string.sms_status_denied);
            textSmsStatus.setTextColor(ContextCompat.getColor(this, R.color.status_neutral));
        });

        showCurrentStatus();
    }

    private void savePhoneNumber() {
        String phone = editPhoneNumber.getText() == null
                ? "" : editPhoneNumber.getText().toString().trim();

        if (TextUtils.isEmpty(phone)) {
            layoutPhoneNumber.setError(getString(R.string.error_phone_required));
            return;
        }

        layoutPhoneNumber.setError(null);
        dbHelper.setPhoneNumber(userId, phone);
        Toast.makeText(this, R.string.toast_phone_saved, Toast.LENGTH_SHORT).show();
    }

    /**
     * Reflects the state the app is actually in each time the screen opens,
     * since the user may have changed the permission in system settings.
     */
    private void showCurrentStatus() {
        if (!deviceCanSendSms()) {
            textSmsStatus.setText(R.string.sms_status_no_telephony);
            textSmsStatus.setTextColor(ContextCompat.getColor(this, R.color.status_neutral));
            buttonAllowSms.setEnabled(false);
            groupPhoneNumber.setVisibility(View.GONE);
            return;
        }

        if (hasSmsPermission()) {
            textSmsStatus.setText(R.string.sms_status_granted);
            textSmsStatus.setTextColor(ContextCompat.getColor(this, R.color.status_success));
            buttonAllowSms.setEnabled(false);
            groupPhoneNumber.setVisibility(View.VISIBLE);
        } else {
            textSmsStatus.setText(R.string.sms_status_unknown);
            textSmsStatus.setTextColor(ContextCompat.getColor(this, R.color.status_neutral));
            buttonAllowSms.setEnabled(true);
            groupPhoneNumber.setVisibility(View.GONE);
        }
    }

    /** True when this hardware can send text messages at all. */
    private boolean deviceCanSendSms() {
        return getPackageManager().hasSystemFeature(PackageManager.FEATURE_TELEPHONY);
    }

    /**
     * The check the project directions require before sending any message.
     * AddWeightActivity calls the equivalent check immediately before
     * SmsManager.sendTextMessage().
     */
    private boolean hasSmsPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS)
                == PackageManager.PERMISSION_GRANTED;
    }

    /** Triggers the system permission dialog when the app lacks SEND_SMS. */
    private void requestSmsPermission() {
        if (hasSmsPermission()) {
            showCurrentStatus();
            return;
        }
        ActivityCompat.requestPermissions(
                this,
                new String[]{Manifest.permission.SEND_SMS},
                REQUEST_SEND_SMS);
    }

    /**
     * Handles the user's answer. Granting turns notifications on and reveals
     * the phone-number field; denying leaves every other feature untouched,
     * which is what the directions ask for when permission is refused.
     */
    @Override
    public void onRequestPermissionsResult(int requestCode,
                                           @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);

        if (requestCode != REQUEST_SEND_SMS) {
            return;
        }

        boolean granted = grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED;

        if (granted) {
            textSmsStatus.setText(R.string.sms_status_granted);
            textSmsStatus.setTextColor(ContextCompat.getColor(this, R.color.status_success));
            buttonAllowSms.setEnabled(false);
            groupPhoneNumber.setVisibility(View.VISIBLE);
        } else {
            textSmsStatus.setText(R.string.sms_status_denied);
            textSmsStatus.setTextColor(ContextCompat.getColor(this, R.color.status_neutral));
            buttonAllowSms.setEnabled(true);
            groupPhoneNumber.setVisibility(View.GONE);
        }
    }
}
