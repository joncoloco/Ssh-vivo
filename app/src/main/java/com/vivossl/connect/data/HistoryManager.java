package com.vivossl.connect.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.vivossl.connect.model.HistoryEntry;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;

public class HistoryManager {
    private static final String PREF_NAME = "vivo_ssl_history";
    private static final String KEY_ENTRIES = "history_json";
    private static final int MAX_ENTRIES = 200;

    private final SharedPreferences prefs;
    private final Gson gson = new Gson();

    public HistoryManager(Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public List<HistoryEntry> getAll() {
        String raw = prefs.getString(KEY_ENTRIES, "[]");
        try {
            Type listType = new TypeToken<ArrayList<HistoryEntry>>() {}.getType();
            List<HistoryEntry> list = gson.fromJson(raw, listType);
            return list != null ? list : new ArrayList<>();
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    public void add(HistoryEntry entry) {
        List<HistoryEntry> list = getAll();
        list.add(0, entry);
        if (list.size() > MAX_ENTRIES) {
            list = new ArrayList<>(list.subList(0, MAX_ENTRIES));
        }
        prefs.edit().putString(KEY_ENTRIES, gson.toJson(list)).apply();
    }

    public void clear() {
        prefs.edit().putString(KEY_ENTRIES, "[]").apply();
    }
}
