package com.aarogyarekha;

import android.app.Application;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.os.Build;

public class AarogyaRekhaApp extends Application {

    public static final String CHANNEL_MEDICINE   = "medicine_reminders";
    public static final String CHANNEL_APPOINTMENT = "appointment_reminders";
    public static final String CHANNEL_FOLLOWUP   = "followup_reminders";

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannels();
    }

    private void createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager mgr = getSystemService(NotificationManager.class);

            mgr.createNotificationChannel(new NotificationChannel(
                    CHANNEL_MEDICINE, "Medicine Reminders",
                    NotificationManager.IMPORTANCE_HIGH));

            mgr.createNotificationChannel(new NotificationChannel(
                    CHANNEL_APPOINTMENT, "Appointment Reminders",
                    NotificationManager.IMPORTANCE_HIGH));

            mgr.createNotificationChannel(new NotificationChannel(
                    CHANNEL_FOLLOWUP, "Follow-up Reminders",
                    NotificationManager.IMPORTANCE_DEFAULT));
        }
    }
}
