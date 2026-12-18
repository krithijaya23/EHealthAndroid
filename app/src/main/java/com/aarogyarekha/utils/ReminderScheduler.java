package com.aarogyarekha.utils;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import com.aarogyarekha.data.model.Reminder;
import com.aarogyarekha.reminder.ReminderReceiver;

/**
 * Single source of truth for scheduling reminder alarms.
 * Used by RemindersActivity (add/edit/delete) and BootReceiver (reboot,
 * time/timezone change, app update) so the PendingIntent identity always
 * matches — cancel() and re-schedule() therefore always hit the right alarm.
 */
public final class ReminderScheduler {

    public static final String SCHEME = "aarogyarekha";
    public static final String AUTH   = "reminder";

    private ReminderScheduler() {}

    private static Intent buildIntent(Context ctx, Reminder r) {
        Intent i = new Intent(ctx, ReminderReceiver.class);
        i.setAction("com.aarogyarekha.reminder.FIRE");
        // Unique data URI makes every reminder's PendingIntent distinct
        i.setData(Uri.parse(SCHEME + "://" + AUTH + "/" + r.id));
        i.putExtra("id",          r.id);
        i.putExtra("title",       r.title);
        i.putExtra("description", r.description);
        i.putExtra("type",        r.type);
        return i;
    }

    private static PendingIntent pi(Context ctx, Reminder r) {
        return PendingIntent.getBroadcast(ctx, r.id, buildIntent(ctx, r),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** True when exact alarms are permitted (API 31+ special permission). */
    public static boolean canScheduleExact(Context ctx) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return false;
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true;
        return am.canScheduleExactAlarms();
    }

    /**
     * Schedules (or re-schedules) the alarm for one reminder.
     * Exact delivery when permitted; graceful inexact fallback otherwise so the
     * reminder still fires (possibly deferred by Doze) instead of crashing.
     */
    public static void schedule(Context ctx, Reminder r) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent pi = pi(ctx, r);
        if (r.timeMillis <= System.currentTimeMillis()) return; // never fire stale alarms

        if (canScheduleExact(ctx)) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, r.timeMillis, pi);
        } else {
            // Inexact fallback — exact permission may have been revoked by the user
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, r.timeMillis, pi);
        }
    }

    /** Cancels a reminder's alarm. Intent matches by action+data+requestCode. */
    public static void cancel(Context ctx, int reminderId) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        Intent i = new Intent(ctx, ReminderReceiver.class);
        i.setAction("com.aarogyarekha.reminder.FIRE");
        i.setData(Uri.parse(SCHEME + "://" + AUTH + "/" + reminderId));
        PendingIntent pi = PendingIntent.getBroadcast(ctx, reminderId, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        am.cancel(pi);
        pi.cancel();
    }

    /** Cancels the pending notification with the same stable id (prevents dupes). */
    public static void cancelNotification(Context ctx, int reminderId) {
        android.app.NotificationManager nm =
                (android.app.NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.cancel(reminderId);
    }

    /** Opens the system screen where the user can grant exact-alarm permission. */
    public static void requestExactPermission(Context ctx) {
        try {
            Intent i = new Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    Uri.parse("package:" + ctx.getPackageName()));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
        } catch (Exception ignored) {}
    }
}
