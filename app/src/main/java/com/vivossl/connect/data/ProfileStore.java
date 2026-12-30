package com.vivossl.connect.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.vivossl.connect.model.ServerProfile;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;

public class ProfileStore {
    private static final String PREF_NAME = "vivo_ssl_profiles";
    private static final String KEY_LIST = "profiles_json";
    private static final String KEY_ACTIVE_ID = "active_profile_id";

    private final SharedPreferences prefs;
    private final Gson gson = new Gson();

    public ProfileStore(Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public List<ServerProfile> getAll() {
        String raw = prefs.getString(KEY_LIST, null);
        if (raw == null || raw.trim().isEmpty()) {
            List<ServerProfile> defaults = PresetProfiles.defaults();
            saveAll(defaults);
            if (!defaults.isEmpty()) {
                setActiveId(defaults.get(0).id);
            }
            return defaults;
        }
        try {
            Type listType = new TypeToken<ArrayList<ServerProfile>>() {}.getType();
            List<ServerProfile> list = gson.fromJson(raw, listType);
            return list != null ? list : new ArrayList<>();
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    public void saveAll(List<ServerProfile> profiles) {
        prefs.edit().putString(KEY_LIST, gson.toJson(profiles)).apply();
    }

    public void upsert(ServerProfile profile) {
        List<ServerProfile> list = getAll();
        profile.updatedAt = System.currentTimeMillis();
        boolean replaced = false;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id != null && list.get(i).id.equals(profile.id)) {
                list.set(i, profile);
                replaced = true;
                break;
            }
        }
        if (!replaced) {
            list.add(0, profile);
        }
        saveAll(list);
        setActiveId(profile.id);
    }

    public void delete(String id) {
        List<ServerProfile> list = getAll();
        list.removeIf(p -> p.id != null && p.id.equals(id));
        saveAll(list);
        if (id != null && id.equals(getActiveId())) {
            setActiveId(list.isEmpty() ? null : list.get(0).id);
        }
    }

    public String getActiveId() {
        return prefs.getString(KEY_ACTIVE_ID, null);
    }

    public void setActiveId(String id) {
        prefs.edit().putString(KEY_ACTIVE_ID, id).apply();
    }

    public ServerProfile getActiveOrFirst() {
        List<ServerProfile> list = getAll();
        String activeId = getActiveId();
        if (activeId != null) {
            for (ServerProfile p : list) {
                if (activeId.equals(p.id)) {
                    return p;
                }
            }
        }
        if (!list.isEmpty()) {
            return list.get(0);
        }
        ServerProfile fallback = new ServerProfile();
        fallback.name = "Meu Servidor SSL";
        fallback.mode = ServerProfile.MODE_SSH_SSL;
        fallback.host = "";
        fallback.port = 443;
        fallback.sshPort = 22;
        return fallback;
    }
}
