package com.aarogyarekha.utils;

import android.content.Context;
import android.content.SharedPreferences;

public class SessionManager {

    private static final String PREF_NAME  = "aarogyarekha_session";
    private static final String KEY_TOKEN  = "token";
    private static final String KEY_USER_ID   = "user_id";
    private static final String KEY_USER_NAME = "user_name";
    private static final String KEY_USER_EMAIL = "user_email";
    private static final String KEY_USER_ROLE  = "user_role";
    private static final String KEY_ACTIVE_PROFILE = "active_profile_id";
    private static final String KEY_LOGGED_IN  = "is_logged_in";

    private final SharedPreferences prefs;
    private static SessionManager instance;

    private SessionManager(Context context) {
        prefs = context.getApplicationContext()
                .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public static synchronized SessionManager getInstance(Context context) {
        if (instance == null) instance = new SessionManager(context);
        return instance;
    }

    public void saveSession(String token, String userId, String name,
                            String email, String role) {
        prefs.edit()
                .putString(KEY_TOKEN, token)
                .putString(KEY_USER_ID, userId)
                .putString(KEY_USER_NAME, name)
                .putString(KEY_USER_EMAIL, email)
                .putString(KEY_USER_ROLE, role)
                .putBoolean(KEY_LOGGED_IN, true)
                .apply();
    }

    public void setActiveProfile(String profileId) {
        if (profileId == null) {
            prefs.edit().remove(KEY_ACTIVE_PROFILE).apply();
        } else {
            prefs.edit().putString(KEY_ACTIVE_PROFILE, profileId).apply();
        }
    }

    public String getToken()       { return prefs.getString(KEY_TOKEN, null); }
    public String getUserId()      { return prefs.getString(KEY_USER_ID, null); }
    public String getUserName()    { return prefs.getString(KEY_USER_NAME, ""); }
    public String getUserEmail()   { return prefs.getString(KEY_USER_EMAIL, ""); }
    public String getUserRole()    { return prefs.getString(KEY_USER_ROLE, "patient"); }
    public String getActiveProfile() { return prefs.getString(KEY_ACTIVE_PROFILE, null); }
    public boolean isLoggedIn()    { return prefs.getBoolean(KEY_LOGGED_IN, false); }

    public String getBearerToken() {
        String t = getToken();
        return t != null ? "Bearer " + t : null;
    }

    public void clearSession() {
        prefs.edit().clear().apply();
    }
}
