package com.aarogyarekha.reminder;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import com.aarogyarekha.data.model.Reminder;
import com.aarogyarekha.utils.ReminderStorage;
import java.util.List;

public class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) return;

        // Reschedule all saved reminders after device restart
        List<Reminder> reminders = ReminderStorage.getReminders(context);
        AlarmManager alarmManager = (AlarmManager)
                context.getSystemService(Context.ALARM_SERVICE);

        for (Reminder r : reminders) {
            if (r.timeMillis > System.currentTimeMillis()) {
                Intent alarmIntent = new Intent(context, ReminderReceiver.class);
                alarmIntent.putExtra("title",       r.title);
                alarmIntent.putExtra("description", r.description);
                alarmIntent.putExtra("type",        r.type);
                PendingIntent pi = PendingIntent.getBroadcast(context, r.id, alarmIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                if (alarmManager != null)
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,
                            r.timeMillis, pi);
            }
        }
    }
}
