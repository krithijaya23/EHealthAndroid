package com.aarogyarekha.reminder;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import com.aarogyarekha.data.model.Reminder;
import com.aarogyarekha.utils.ReminderScheduler;
import com.aarogyarekha.utils.ReminderStorage;
import java.util.List;

/**
 * Re-arms every future reminder after events that clear alarms:
 *   - device reboot            (ACTION_BOOT_COMPLETED)
 *   - manual clock change      (ACTION_TIME_CHANGED)
 *   - timezone change          (ACTION_TIMEZONE_CHANGED)
 *   - app updated/reinstalled  (ACTION_MY_PACKAGE_REPLACED)
 */
public class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent != null ? intent.getAction() : null;
        if (action == null) return;
        boolean relevant =
                Intent.ACTION_BOOT_COMPLETED.equals(action)
             || Intent.ACTION_TIME_CHANGED.equals(action)
             || Intent.ACTION_TIMEZONE_CHANGED.equals(action)
             || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action);
        if (!relevant) return;

        List<Reminder> reminders = ReminderStorage.getReminders(context);
        for (Reminder r : reminders) {
            // Future reminders are re-armed at their original instant.
            // Stale ones are cancelled outright so they never surprise-fire later.
            if (r.timeMillis > System.currentTimeMillis()) {
                ReminderScheduler.schedule(context, r);
            } else {
                ReminderScheduler.cancel(context, r.id);
                ReminderScheduler.cancelNotification(context, r.id);
            }
        }
    }
}
