package com.aarogyarekha.ui.reminder;

import android.app.AlarmManager;
import android.app.DatePickerDialog;
import android.app.PendingIntent;
import android.app.TimePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.aarogyarekha.R;
import com.aarogyarekha.data.model.Reminder;
import com.aarogyarekha.databinding.ActivityRemindersBinding;
import com.aarogyarekha.reminder.ReminderReceiver;
import com.aarogyarekha.utils.ReminderStorage;
import java.util.Calendar;
import java.util.List;

public class RemindersActivity extends AppCompatActivity {

    private ActivityRemindersBinding binding;
    private RemindersAdapter adapter;
    private Calendar selectedTime = Calendar.getInstance();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityRemindersBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        List<Reminder> reminders = ReminderStorage.getReminders(this);
        adapter = new RemindersAdapter(reminders, reminder -> {
            cancelAlarm(reminder);
            ReminderStorage.removeReminder(this, reminder.id);
            adapter.updateData(ReminderStorage.getReminders(this));
            Toast.makeText(this, "Reminder deleted", Toast.LENGTH_SHORT).show();
        });
        binding.rvReminders.setLayoutManager(new LinearLayoutManager(this));
        binding.rvReminders.setAdapter(adapter);

        binding.btnPickTime.setOnClickListener(v -> pickDateTime());
        binding.btnAddReminder.setOnClickListener(v -> addReminder());
    }

    private void pickDateTime() {
        Calendar now = Calendar.getInstance();
        new DatePickerDialog(this, (d, y, m, day) -> {
            selectedTime.set(y, m, day);
            new TimePickerDialog(this, (t, h, min) -> {
                selectedTime.set(Calendar.HOUR_OF_DAY, h);
                selectedTime.set(Calendar.MINUTE, min);
                binding.tvSelectedTime.setText(
                        String.format("%02d/%02d/%d %02d:%02d", day, m + 1, y, h, min));
                binding.tvSelectedTime.setVisibility(View.VISIBLE);
            }, now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE), true).show();
        }, now.get(Calendar.YEAR), now.get(Calendar.MONTH),
                now.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void addReminder() {
        String title = binding.etReminderTitle.getText().toString().trim();
        String desc  = binding.etReminderDesc.getText().toString().trim();
        if (title.isEmpty()) { binding.etReminderTitle.setError("Title required"); return; }

        String type = Reminder.TYPE_MEDICINE;
        if (binding.rbAppointment.isChecked()) type = Reminder.TYPE_APPOINTMENT;
        else if (binding.rbFollowup.isChecked()) type = Reminder.TYPE_FOLLOWUP;

        int id = (int) System.currentTimeMillis();
        Reminder reminder = new Reminder(id, title, desc, type,
                selectedTime.getTimeInMillis(), false);

        ReminderStorage.saveReminder(this, reminder);
        scheduleAlarm(reminder);
        adapter.updateData(ReminderStorage.getReminders(this));
        binding.etReminderTitle.setText("");
        binding.etReminderDesc.setText("");
        binding.tvSelectedTime.setVisibility(View.GONE);
        Toast.makeText(this, "Reminder set!", Toast.LENGTH_SHORT).show();
    }

    private void scheduleAlarm(Reminder reminder) {
        AlarmManager alarmManager = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
        Intent intent = new Intent(this, ReminderReceiver.class);
        intent.putExtra("title",       reminder.title);
        intent.putExtra("description", reminder.description);
        intent.putExtra("type",        reminder.type);
        PendingIntent pi = PendingIntent.getBroadcast(this, reminder.id, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (alarmManager != null)
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,
                    reminder.timeMillis, pi);
    }

    private void cancelAlarm(Reminder reminder) {
        AlarmManager alarmManager = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
        Intent intent = new Intent(this, ReminderReceiver.class);
        PendingIntent pi = PendingIntent.getBroadcast(this, reminder.id, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (alarmManager != null) alarmManager.cancel(pi);
    }

    @Override
    public boolean onSupportNavigateUp() { onBackPressed(); return true; }
}
