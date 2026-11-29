package com.example.appdt.repository;

import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;

/** Reads JSON array entries stored in SharedPreferences safely. */
final class JsonPrefs {
    private JsonPrefs() { }

    static JSONArray readArray(SharedPreferences preferences, String key) {
        String raw = preferences.getString(key, null);
        if (raw == null || raw.isEmpty()) return new JSONArray();
        try {
            return new JSONArray(raw);
        } catch (JSONException ignored) {
            return new JSONArray();
        }
    }
}
