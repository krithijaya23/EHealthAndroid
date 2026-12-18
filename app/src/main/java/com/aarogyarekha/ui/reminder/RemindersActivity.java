package com.aarogyarekha.ui.reminder;

import android.Manifest;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.aarogyarekha.R;
import com.aarogyarekha.data.model.Reminder;
import com.aarogyarekha.databinding.ActivityRemindersBinding;
import com.aarogyarekha.utils.ReminderScheduler;
import com.aarogyarekha.utils.ReminderStorage;
import java.util.Calendar;
import java.util.List;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class RemindersActivity extends AppCompatActivity {

    private ActivityRemindersBinding binding;
    private RemindersAdapter adapter;
    private Calendar selectedTime = Calendar.getInstance();

    private final ActivityResultLauncher<String> notifPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (!granted) Toast.makeText(this,
                        "Notifications are blocked for AarogyaRekha. Enable them in Settings to see reminders.",
                        Toast.LENGTH_LONG).show();
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityRemindersBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        requestNotificationPermissionIfNeeded();

        adapter = new RemindersAdapter(
                ReminderStorage.getReminders(this),
                // Delete — cancels alarm + notification + storage entry
                reminder -> {
                    ReminderScheduler.cancel(this, reminder.id);
                    ReminderScheduler.cancelNotification(this, reminder.id);
                    ReminderStorage.removeReminder(this, reminder.id);
                    adapter.updateData(ReminderStorage.getReminders(this));
                    Toast.makeText(this, "Reminder deleted", Toast.LENGTH_SHORT).show();
                },
                // Edit — pre-filled dialog; saving updates storage and re-arms the alarm
                this::showEditDialog);
        binding.rvReminders.setLayoutManager(new LinearLayoutManager(this));
        binding.rvReminders.setAdapter(adapter);

        binding.btnPickTime.setOnClickListener(v -> pickDateTime());
        binding.btnAddReminder.setOnClickListener(v -> addReminder());
    }

    // ── Runtime notification permission (Android 13+) ─────────────────────────
    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
            }
        }
    }

    // ── Shared date/time picker for both add and edit ──────────────────────────
    interface OnDateTimePicked { void onPicked(Calendar c); }

    private void pickDateTime(Calendar start, OnDateTimePicked cb) {
        Calendar now = Calendar.getInstance();
        Calendar base = start != null ? (Calendar) start.clone() : (Calendar) now.clone();
        new DatePickerDialog(this, (d, y, m, day) -> {
            base.set(y, m, day);
            new TimePickerDialog(this, (t, h, min) -> {
                base.set(Calendar.HOUR_OF_DAY, h);
                base.set(Calendar.MINUTE, min);
                base.set(Calendar.SECOND, 0);
                cb.onPicked(base);
            }, base.get(Calendar.HOUR_OF_DAY), base.get(Calendar.MINUTE), true).show();
        }, base.get(Calendar.YEAR), base.get(Calendar.MONTH),
                base.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void pickDateTime() {
        pickDateTime(selectedTime, c -> {
            selectedTime = c;
            binding.tvSelectedTime.setText(format(c));
            binding.tvSelectedTime.setVisibility(View.VISIBLE);
        });
    }

    private static String format(Calendar c) {
        return new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(c.getTime());
    }

    // ── Add ─────────────────────────────────────────────────────────────────────
    private void addReminder() {
        String title = binding.etReminderTitle.getText().toString().trim();
        String desc  = binding.etReminderDesc.getText().toString().trim();
        if (title.isEmpty()) { binding.etReminderTitle.setError("Title required"); return; }

        if (selectedTime.getTimeInMillis() <= System.currentTimeMillis()) {
            Toast.makeText(this, "Pick a future date and time first", Toast.LENGTH_LONG).show();
            return;
        }

        String type = Reminder.TYPE_MEDICINE;
        if (binding.rbAppointment.isChecked()) type = Reminder.TYPE_APPOINTMENT;
        else if (binding.rbFollowup.isChecked()) type = Reminder.TYPE_FOLLOWUP;

        warnIfExactAlarmsUnavailable();

        int id = (int) System.currentTimeMillis();
        Reminder reminder = new Reminder(id, title, desc, type,
                selectedTime.getTimeInMillis(), false);

        ReminderStorage.saveReminder(this, reminder);
        ReminderScheduler.schedule(this, reminder);
        adapter.updateData(ReminderStorage.getReminders(this));

        Toast.makeText(this, "✓ Reminder set for " + format(selectedTime), Toast.LENGTH_SHORT).show();

        binding.etReminderTitle.setText("");
        binding.etReminderDesc.setText("");
        binding.tvSelectedTime.setVisibility(View.GONE);
        selectedTime = Calendar.getInstance();
    }

    // ── Edit ─────────────────────────────────────────────────────────────────────
    private void showEditDialog(Reminder r) {
        View view = getLayoutInflater().inflate(R.layout.dialog_edit_reminder, null);
        com.google.android.material.textfield.TextInputEditText etTitle =
                view.findViewById(R.id.et_edit_title);
        com.google.android.material.textfield.TextInputEditText etDesc =
                view.findViewById(R.id.et_edit_desc);
        android.widget.TextView tvPreview = view.findViewById(R.id.tv_edit_time_preview);

        etTitle.setText(r.title != null ? r.title : "");
        etDesc.setText(r.description != null ? r.description : "");

        final Calendar[] newTime = { null };
        tvPreview.setText("Current: " + new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
                .format(new Date(r.timeMillis)));

        view.findViewById(R.id.btn_edit_pick_time).setOnClickListener(v ->
                pickDateTime(null, c -> {
                    newTime[0] = c;
                    tvPreview.setText("New: " + format(c));
                }));

        new AlertDialog.Builder(this)
                .setView(view)
                .setPositiveButton("Save", (d, w) -> {
                    String title = etTitle.getText().toString().trim();
                    if (title.isEmpty()) {
                        Toast.makeText(this, "Title cannot be empty", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    long time = newTime[0] != null ? newTime[0].getTimeInMillis() : r.timeMillis;
                    if (time <= System.currentTimeMillis()) {
                        Toast.makeText(this, "New time must be in the future", Toast.LENGTH_LONG).show();
                        return;
                    }
                    Reminder updated = new Reminder(r.id, title,
                            etDesc.getText().toString().trim(), r.type, time, r.repeating);

                    ReminderStorage.updateReminder(this, updated);
                    // Same PendingIntent identity → re-scheduling replaces the old alarm
                    ReminderScheduler.cancel(this, updated.id);
                    ReminderScheduler.schedule(this, updated);
                    adapter.updateData(ReminderStorage.getReminders(this));
                    Toast.makeText(this, "Reminder updated", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ── Exact-alarm capability notice ──────────────────────────────────────────
    /** Never claims exact delivery when the OS denies it — informs the user instead. */
    private void warnIfExactAlarmsUnavailable() {
        if (!ReminderScheduler.canScheduleExact(this)) {
            new AlertDialog.Builder(this)
                    .setTitle("Exact alarms disabled")
                    .setMessage("Android is currently blocking exact alarms for this app. " +
                            "Your reminder will still be delivered, but it may be slightly delayed " +
                            "by battery-optimisation (Doze). You can allow exact alarms in system settings.")
                    .setPositiveButton("Open Settings", (d, w) ->
                            ReminderScheduler.requestExactPermission(this))
                    .setNegativeButton("Continue", null)
                    .show();
        }
    }

    @Override
    public boolean onSupportNavigateUp() { onBackPressed(); return true; }
}
