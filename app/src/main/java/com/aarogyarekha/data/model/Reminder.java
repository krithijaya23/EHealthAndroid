package com.aarogyarekha.data.model;

public class Reminder {
    public static final String TYPE_MEDICINE    = "MEDICINE";
    public static final String TYPE_APPOINTMENT = "APPOINTMENT";
    public static final String TYPE_FOLLOWUP    = "FOLLOWUP";

    public int    id;
    public String title;
    public String description;
    public String type;
    public long   timeMillis;
    public boolean repeating;

    public Reminder() {}

    public Reminder(int id, String title, String description,
                    String type, long timeMillis, boolean repeating) {
        this.id          = id;
        this.title       = title;
        this.description = description;
        this.type        = type;
        this.timeMillis  = timeMillis;
        this.repeating   = repeating;
    }
}
