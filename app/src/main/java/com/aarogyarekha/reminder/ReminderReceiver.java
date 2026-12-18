package com.aarogyarekha.reminder;

import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import androidx.core.app.NotificationCompat;
import com.aarogyarekha.AarogyaRekhaApp;
import com.aarogyarekha.R;
import com.aarogyarekha.data.model.Reminder;
import com.aarogyarekha.ui.MainActivity;
import com.aarogyarekha.ui.doctor.DoctorMainActivity;
import com.aarogyarekha.utils.SessionManager;

public class ReminderReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        int    id    = intent.getIntExtra("id", 0);
        String title = intent.getStringExtra("title");
        String desc  = intent.getStringExtra("description");
        String type  = intent.getStringExtra("type");

        String channelId = AarogyaRekhaApp.CHANNEL_MEDICINE;
        if (Reminder.TYPE_APPOINTMENT.equals(type))
            channelId = AarogyaRekhaApp.CHANNEL_APPOINTMENT;
        else if (Reminder.TYPE_FOLLOWUP.equals(type))
            channelId = AarogyaRekhaApp.CHANNEL_FOLLOWUP;

        // Tap opens the interface matching the signed-in role (UI routing only)
        Class<?> landing = MainActivity.class;
        try {
            SessionManager s = SessionManager.getInstance(context);
            if (s.isLoggedIn()) {
                if (s.isPendingDoctor()) landing = com.aarogyarekha.ui.doctor.DoctorPendingActivity.class;
                else if (s.isVerifiedDoctor()) landing = DoctorMainActivity.class;
            }
        } catch (Exception ignored) {}

        Intent tapIntent = new Intent(context, landing);
        PendingIntent pi = PendingIntent.getActivity(context, 0, tapIntent,
                PendingIntent.FLAG_IMMUTABLE);

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title != null ? title : "AarogyaRekha Reminder")
                .setContentText(desc != null ? desc : "You have a reminder")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(pi);

        // Stable id per reminder: re-firing the same reminder replaces its
        // notification instead of stacking duplicates.
        int notifyId = id != 0 ? id : (int) System.currentTimeMillis();

        NotificationManager mgr = (NotificationManager)
                context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (mgr != null) mgr.notify(notifyId, builder.build());
    }
}
