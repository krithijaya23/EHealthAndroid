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

    /** Replaces a stored reminder in place (same id) — used by the edit flow. */
    public static void updateReminder(Context ctx, Reminder updated) {
        List<Reminder> list = getReminders(ctx);
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id == updated.id) { list.set(i, updated); break; }
        }
        save(ctx, list);
    }

    private static void save(Context ctx, List<Reminder> list) {
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit().putString(KEY, GSON.toJson(list)).apply();
    }
}
