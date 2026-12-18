package com.aarogyarekha.utils;

import android.content.Context;
import android.content.SharedPreferences;

public class SessionManager {

    private static final String PREF_NAME           = "aarogyarekha_session";
    private static final String KEY_TOKEN           = "token";
    private static final String KEY_USER_ID         = "user_id";
    private static final String KEY_USER_NAME       = "user_name";
    private static final String KEY_USER_EMAIL      = "user_email";
    private static final String KEY_USER_ROLE       = "user_role";
    // verificationStatus — UI routing only. Backend enforces the real check.
    private static final String KEY_VERIFICATION    = "verification_status";
    private static final String KEY_ACTIVE_PROFILE  = "active_profile_id";
    private static final String KEY_LOGGED_IN       = "is_logged_in";

    // Role constants — mirrors backend enum
    public static final String ROLE_PATIENT = "patient";
    public static final String ROLE_DOCTOR  = "doctor";

    // Verification status constants — mirrors backend enum
    public static final String VERIFICATION_VERIFIED = "verified";
    public static final String VERIFICATION_PENDING  = "pending";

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

    /** Full session save including verificationStatus. */
    public void saveSession(String token, String userId, String name,
                            String email, String role, String verificationStatus) {
        prefs.edit()
                .putString(KEY_TOKEN,        token)
                .putString(KEY_USER_ID,      userId)
                .putString(KEY_USER_NAME,    name)
                .putString(KEY_USER_EMAIL,   email)
                .putString(KEY_USER_ROLE,    role)
                .putString(KEY_VERIFICATION, verificationStatus != null
                        ? verificationStatus
                        : (ROLE_DOCTOR.equals(role) ? VERIFICATION_PENDING : VERIFICATION_VERIFIED))
                .putBoolean(KEY_LOGGED_IN, true)
                .apply();
    }

    /** Legacy overload — keeps existing callers compiling. verificationStatus
     *  defaults safely based on role. */
    public void saveSession(String token, String userId, String name,
                            String email, String role) {
        saveSession(token, userId, name, email, role, null);
    }

    public void setActiveProfile(String profileId) {
        if (profileId == null) {
            prefs.edit().remove(KEY_ACTIVE_PROFILE).apply();
        } else {
            prefs.edit().putString(KEY_ACTIVE_PROFILE, profileId).apply();
        }
    }

    public String  getToken()              { return prefs.getString(KEY_TOKEN, null); }
    public String  getUserId()             { return prefs.getString(KEY_USER_ID, null); }
    public String  getUserName()           { return prefs.getString(KEY_USER_NAME, ""); }
    public String  getUserEmail()          { return prefs.getString(KEY_USER_EMAIL, ""); }
    public String  getUserRole()           { return prefs.getString(KEY_USER_ROLE, ROLE_PATIENT); }
    public String  getVerificationStatus() { return prefs.getString(KEY_VERIFICATION, VERIFICATION_VERIFIED); }
    public String  getActiveProfile()      { return prefs.getString(KEY_ACTIVE_PROFILE, null); }
    public boolean isLoggedIn()            { return prefs.getBoolean(KEY_LOGGED_IN, false); }

    /** True when the signed-in user has the doctor role. UI-routing only — not an auth check. */
    public boolean isDoctor()   { return ROLE_DOCTOR.equals(getUserRole()); }

    /** True when the signed-in user has the patient role. UI-routing only. */
    public boolean isPatient()  { return ROLE_PATIENT.equals(getUserRole()); }

    /** True when a doctor account is awaiting admin verification. UI-routing only. */
    public boolean isPendingDoctor() {
        return isDoctor() && VERIFICATION_PENDING.equals(getVerificationStatus());
    }

    /** True when a doctor account has been verified by admin. UI-routing only. */
    public boolean isVerifiedDoctor() {
        return isDoctor() && VERIFICATION_VERIFIED.equals(getVerificationStatus());
    }

    public String getBearerToken() {
        String t = getToken();
        return t != null ? "Bearer " + t : null;
    }

    public void clearSession() {
        prefs.edit().clear().apply();
    }
}
