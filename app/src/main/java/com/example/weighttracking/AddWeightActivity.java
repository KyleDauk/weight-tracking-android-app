package com.example.weighttracking;

import android.Manifest;
import android.app.DatePickerDialog;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.telephony.SmsManager;
import android.text.TextUtils;
import android.view.View;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

/**
 * Add a new weight reading, or edit and delete an existing one.
 *
 * The screen opens in add mode unless the Intent carries Extras.ENTRY_ID, in
 * which case it prefills the form from Extras.ENTRY_DATE/ENTRY_VALUE and
 * switches Save and Delete to act on that row. This one screen is how the
 * app satisfies all four Database criterion verbs: WeightGridActivity
 * covers Read (the grid) and, via its row delete icon, Delete; this screen
 * covers Create (add mode) and Update (edit mode), plus a second path to
 * Delete for a row already open for editing.
 *
 * The date defaults to today in add mode so the common case, logging this
 * morning's number, requires typing a single value. Saving writes to the
 * database and then checks the new value against the goal; if the goal is
 * reached and the app holds SMS permission with a phone number on file,
 * SmsManager sends the goal-reached text at that point.
 */
public class AddWeightActivity extends AppCompatActivity {

    private DatabaseHelper dbHelper;
    private long userId;

    /** -1 means this screen is in add mode; any other value is the row being edited. */
    private long entryId = -1;

    private final Calendar selectedDate = Calendar.getInstance();
    private MaterialToolbar toolbar;
    private TextInputEditText editWeight;
    private TextInputEditText editDate;
    private TextInputLayout layoutWeight;
    private MaterialButton buttonDelete;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_add_weight);

        dbHelper = new DatabaseHelper(this);
        userId = getIntent().getLongExtra(Extras.USER_ID, -1);

        toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        editWeight = findViewById(R.id.editWeight);
        editDate = findViewById(R.id.editDate);
        layoutWeight = (TextInputLayout) editWeight.getParent().getParent();

        MaterialButton buttonSave = findViewById(R.id.buttonSaveWeight);
        buttonDelete = findViewById(R.id.buttonDeleteEntry);

        buttonSave.setOnClickListener(v -> saveWeight());
        buttonDelete.setOnClickListener(v -> deleteEntry());

        editDate.setOnClickListener(v -> openDatePicker());

        loadEditModeIfPresent();
        showSelectedDate();
    }

    /**
     * Switches the screen to edit mode when the Intent carries an entry id,
     * prefilling the form and toolbar title, and revealing Delete. Add mode
     * hides Delete, since there is nothing yet to remove.
     */
    private void loadEditModeIfPresent() {
        entryId = getIntent().getLongExtra(Extras.ENTRY_ID, -1);
        boolean editing = entryId != -1;

        buttonDelete.setVisibility(editing ? View.VISIBLE : View.GONE);

        if (!editing) {
            return;
        }

        toolbar.setTitle(R.string.edit_title);

        double existingValue = getIntent().getDoubleExtra(Extras.ENTRY_VALUE, 0);
        editWeight.setText(String.format(Locale.US, "%.1f", existingValue));

        String existingDate = getIntent().getStringExtra(Extras.ENTRY_DATE);
        if (existingDate != null) {
            parseIntoSelectedDate(existingDate);
        }
    }

    /**
     * Validates the entry, writes it, and reports the result. An empty or
     * unparseable value shows an inline error on the field rather than
     * silently doing nothing.
     */
    private void saveWeight() {
        String entered = editWeight.getText() == null
                ? "" : editWeight.getText().toString().trim();

        if (entered.isEmpty()) {
            layoutWeight.setError(getString(R.string.error_weight_required));
            return;
        }

        double value;
        try {
            value = Double.parseDouble(entered);
        } catch (NumberFormatException e) {
            layoutWeight.setError(getString(R.string.error_weight_invalid));
            return;
        }

        if (value <= 0) {
            layoutWeight.setError(getString(R.string.error_weight_invalid));
            return;
        }

        layoutWeight.setError(null);

        String date = editDate.getText() == null
                ? "" : editDate.getText().toString();

        if (entryId == -1) {
            dbHelper.addWeight(userId, date, value);
        } else {
            dbHelper.updateWeight(entryId, date, value);
        }

        reportGoalStatus(value);
        finish();
    }

    private void deleteEntry() {
        if (entryId != -1) {
            dbHelper.deleteWeight(entryId);
        }
        finish();
    }

    /**
     * Compares the value just saved against the user's goal, per the design
     * in the Project One proposal: the comparison happens at the point of
     * data entry rather than on a background timer. When the goal is
     * reached, this is also where the SMS Notifications criterion's message
     * actually gets sent.
     */
    private void reportGoalStatus(double savedValue) {
        double goal = dbHelper.getGoal(userId);
        boolean goalReached = goal >= 0 && savedValue <= goal;

        if (!goalReached) {
            Toast.makeText(this, R.string.toast_weight_saved, Toast.LENGTH_SHORT).show();
            return;
        }

        boolean smsSent = trySendGoalReachedSms();
        Toast.makeText(this,
                smsSent ? R.string.toast_goal_reached_sms_sent : R.string.toast_goal_reached,
                Toast.LENGTH_LONG).show();
    }

    /**
     * Sends the goal-reached text only when both conditions the SMS
     * Notifications criterion requires are met: the app currently holds
     * SEND_SMS permission, and the user has saved a phone number to send
     * to. Either one missing means the rest of the app - including this
     * save - still completes normally; only the text message is skipped.
     */
    private boolean trySendGoalReachedSms() {
        boolean hasPermission = ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS)
                == PackageManager.PERMISSION_GRANTED;
        if (!hasPermission) {
            return false;
        }

        String phoneNumber = dbHelper.getPhoneNumber(userId);
        if (TextUtils.isEmpty(phoneNumber)) {
            return false;
        }

        try {
            SmsManager smsManager = SmsManager.getDefault();
            String message = getString(R.string.sms_goal_reached_message);
            smsManager.sendTextMessage(phoneNumber, null, message, null, null);
            return true;
        } catch (RuntimeException e) {
            // A malformed number or a device with no active radio (common on
            // emulators without a configured SIM) should not crash the save
            // that already succeeded.
            return false;
        }
    }

    private void openDatePicker() {
        DatePickerDialog dialog = new DatePickerDialog(
                this,
                (view, year, month, dayOfMonth) -> {
                    selectedDate.set(Calendar.YEAR, year);
                    selectedDate.set(Calendar.MONTH, month);
                    selectedDate.set(Calendar.DAY_OF_MONTH, dayOfMonth);
                    showSelectedDate();
                },
                selectedDate.get(Calendar.YEAR),
                selectedDate.get(Calendar.MONTH),
                selectedDate.get(Calendar.DAY_OF_MONTH));
        dialog.show();
    }

    private void showSelectedDate() {
        SimpleDateFormat format = new SimpleDateFormat("MMM d, yyyy", Locale.US);
        editDate.setText(format.format(selectedDate.getTime()));
    }

    /** Reads a date formatted like "Jul 27, 2026" back into selectedDate.
     *  Falls back to today, silently, if the stored text cannot be parsed -
     *  it always was produced by showSelectedDate() in the first place, so
     *  this is only a defensive guard against a corrupted extra. */
    private void parseIntoSelectedDate(String formatted) {
        SimpleDateFormat format = new SimpleDateFormat("MMM d, yyyy", Locale.US);
        try {
            selectedDate.setTime(format.parse(formatted));
        } catch (ParseException e) {
            selectedDate.setTime(Calendar.getInstance().getTime());
        }
    }
}
