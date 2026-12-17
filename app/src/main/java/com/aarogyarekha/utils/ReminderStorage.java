package com.aarogyarekha.utils;

import android.content.Context;
import android.content.SharedPreferences;
import com.aarogyarekha.data.model.Reminder;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;

public class ReminderStorage {

    private static final String PREF   = "reminders_pref";
    private static final String KEY    = "reminders_list";
    private static final Gson   GSON   = new Gson();

    public static List<Reminder> getReminders(Context ctx) {
        SharedPreferences prefs = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        String json = prefs.getString(KEY, null);
        if (json == null) return new ArrayList<>();
        Type type = new TypeToken<List<Reminder>>() {}.getType();
        List<Reminder> list = GSON.fromJson(json, type);
        return list != null ? list : new ArrayList<>();
    }

    public static void saveReminder(Context ctx, Reminder reminder) {
        List<Reminder> list = getReminders(ctx);
        list.add(reminder);
        save(ctx, list);
    }

    public static void removeReminder(Context ctx, int id) {
        List<Reminder> list = getReminders(ctx);
        list.removeIf(r -> r.id == id);
        save(ctx, list);
    }

    private static void save(Context ctx, List<Reminder> list) {
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit().putString(KEY, GSON.toJson(list)).apply();
    }
}
