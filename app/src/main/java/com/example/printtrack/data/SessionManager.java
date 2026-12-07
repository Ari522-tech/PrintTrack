package com.example.printtrack.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.example.printtrack.model.User;

/**
 * Persists the signed-in user session and Bearer token.
 */
public class SessionManager {

    private static final String PREFS_NAME = "printtrack_session";
    private static final String KEY_TOKEN = "auth_token";
    private static final String KEY_USER_ID = "user_id";
    private static final String KEY_FULL_NAME = "full_name";
    private static final String KEY_USERNAME = "username";
    private static final String KEY_ROLE = "role";

    private final SharedPreferences prefs;

    public SessionManager(Context context) {
        this.prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public void saveSession(String token, User user) {
        prefs.edit()
                .putString(KEY_TOKEN, token)
                .putInt(KEY_USER_ID, user.getUserId())
                .putString(KEY_FULL_NAME, user.getFullName())
                .putString(KEY_USERNAME, user.getUsername())
                .putString(KEY_ROLE, user.getRole())
                .apply();
    }

    public String getToken() {
        return prefs.getString(KEY_TOKEN, null);
    }

    public boolean isLoggedIn() {
        String token = getToken();
        return token != null && !token.isEmpty() && getUser().getUserId() > 0;
    }

    public User getUser() {
        return new User(
                prefs.getInt(KEY_USER_ID, 0),
                prefs.getString(KEY_FULL_NAME, ""),
                prefs.getString(KEY_USERNAME, ""),
                prefs.getString(KEY_ROLE, "")
        );
    }

    public void clearSession() {
        prefs.edit().clear().apply();
    }
}
