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

public class ReminderReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        String title = intent.getStringExtra("title");
        String desc  = intent.getStringExtra("description");
        String type  = intent.getStringExtra("type");

        String channelId = AarogyaRekhaApp.CHANNEL_MEDICINE;
        if (Reminder.TYPE_APPOINTMENT.equals(type))
            channelId = AarogyaRekhaApp.CHANNEL_APPOINTMENT;
        else if (Reminder.TYPE_FOLLOWUP.equals(type))
            channelId = AarogyaRekhaApp.CHANNEL_FOLLOWUP;

        Intent tapIntent = new Intent(context, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(context, 0, tapIntent,
                PendingIntent.FLAG_IMMUTABLE);

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title != null ? title : "AarogyaRekha Reminder")
                .setContentText(desc != null ? desc : "You have a reminder")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pi);

        NotificationManager mgr = (NotificationManager)
                context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (mgr != null)
            mgr.notify((int) System.currentTimeMillis(), builder.build());
    }
}
