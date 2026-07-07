package com.example.myfrouta.util;

import android.content.Context;
import android.content.SharedPreferences;

public final class SessionManager {

    private static final String PREFS_NAME = "auth_session";
    private static final String KEY_PLAYER_ID = "player_id";
    private static final String KEY_USERNAME = "username";

    private SessionManager() {
    }

    public static void saveSession(Context context, String playerId, String username) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_PLAYER_ID, playerId)
                .putString(KEY_USERNAME, username)
                .apply();
    }

    public static String getPlayerId(Context context) {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_PLAYER_ID, null);
    }

    public static String getUsername(Context context) {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_USERNAME, null);
    }

    public static void clearSession(Context context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .clear()
                .apply();
    }
}