/*
 * Copyright (C) 2026 The LineageOS Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 */
package com.android.server.wm;

import android.content.ContentResolver;
import android.content.Context;
import android.database.ContentObserver;
import android.os.Handler;
import android.os.UserHandle;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Tracks user-selected apps in Settings.System.workingspace_app_list */
public class FocusListManager {

    public interface FocusListChangeListener {
        void onFocusListChanged();
    }

    private static final String FOCUS_LIST_KEY = "workingspace_app_list";

    private static FocusListManager sInstance;

    private final Context mContext;
    private final Map<String, String> mFocusList = Collections.synchronizedMap(new HashMap<>());
    private final List<FocusListChangeListener> mListeners = new ArrayList<>();

    FocusListManager(Context context) {
        mContext = context;
        loadFocusList();
    }

    public static FocusListManager getInstance(Context context) {
        if (sInstance == null) {
            sInstance = new FocusListManager(context);
        }
        return sInstance;
    }

    void loadFocusList() {
        String raw = Settings.System.getStringForUser(mContext.getContentResolver(),
                FOCUS_LIST_KEY, UserHandle.USER_CURRENT);
        Map<String, String> parsed = parseFocusList(raw);
        synchronized (mFocusList) {
            mFocusList.clear();
            mFocusList.putAll(parsed);
        }
        notifyListeners();
    }

    public boolean isListed(String packageName) {
        synchronized (mFocusList) {
            return mFocusList.containsKey(packageName);
        }
    }

    boolean isListedInPerfMode(String packageName) {
        synchronized (mFocusList) {
            return "2".equals(mFocusList.get(packageName));
        }
    }

    void registerFocusListObserver(Handler handler) {
        mContext.getContentResolver().registerContentObserver(
                Settings.System.getUriFor(FOCUS_LIST_KEY),
                false,
                new ContentObserver(handler) {
                    @Override
                    public void onChange(boolean selfChange) {
                        loadFocusList();
                    }
                },
                UserHandle.USER_ALL);
    }

    private Map<String, String> parseFocusList(String raw) {
        Map<String, String> map = new HashMap<>();
        if (raw == null || raw.isEmpty()) {
            return map;
        }
        for (String entry : raw.split(";")) {
            String[] parts = entry.split("=");
            if (parts.length == 2
                    && parts[0].matches("[a-zA-Z0-9_.]+")
                    && parts[1].matches("\\d+")) {
                map.put(parts[0].trim(), parts[1].trim());
            }
        }
        return map;
    }

    void addListedApp(String packageName) {
        updateFocusList(packageName, true);
    }

    void removeListedApp(String packageName) {
        updateFocusList(packageName, false);
    }

    private void updateFocusList(String packageName, boolean add) {
        ContentResolver cr = mContext.getContentResolver();
        String raw = Settings.System.getStringForUser(cr, FOCUS_LIST_KEY, UserHandle.USER_CURRENT);
        Map<String, String> map = parseFocusList(raw);

        boolean modified;
        if (add) {
            modified = !"2".equals(map.get(packageName));
            if (modified) {
                map.put(packageName, "2");
            }
        } else {
            modified = map.remove(packageName) != null;
        }

        if (modified) {
            StringBuilder sb = new StringBuilder();
            for (Map.Entry<String, String> e : map.entrySet()) {
                if (sb.length() > 0) {
                    sb.append(';');
                }
                sb.append(e.getKey()).append('=').append(e.getValue());
            }
            Settings.System.putStringForUser(cr, FOCUS_LIST_KEY, sb.toString(),
                    UserHandle.USER_CURRENT);
            synchronized (mFocusList) {
                if (add) {
                    mFocusList.put(packageName, "2");
                } else {
                    mFocusList.remove(packageName);
                }
            }
            notifyListeners();
        }
    }

    void addListener(FocusListChangeListener listener) {
        synchronized (mListeners) {
            mListeners.add(listener);
        }
    }

    private void notifyListeners() {
        synchronized (mListeners) {
            for (FocusListChangeListener listener : mListeners) {
                listener.onFocusListChanged();
            }
        }
    }
}
