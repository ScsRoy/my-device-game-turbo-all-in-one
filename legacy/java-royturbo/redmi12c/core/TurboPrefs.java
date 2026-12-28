package com.royturbo.redmi12c.core;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.HashSet;
import java.util.Set;

/**
 * Manajemen preferensi lokal RoyTurbo 12C (mode boost, DND, kecerahan, firewall, game).
 */
public final class TurboPrefs {
    public static final String PREFS_NAME = "royturbo_12c_prefs";

    public static final int PROFILE_ECO = 0;
    public static final int PROFILE_BALANCED = 1;
    public static final int PROFILE_WILD = 2;

    private static final String KEY_PROFILE = "boost_profile";
    private static final String KEY_DND_ENABLED = "dnd_focus_enabled";
    private static final String KEY_LOCK_BRIGHTNESS = "lock_brightness_enabled";
    private static final String KEY_PREV_BRIGHTNESS_MODE = "prev_brightness_mode";
    private static final String KEY_BLOCKED_APPS = "firewall_blocked_apps";
    private static final String KEY_GAME_PACKAGES = "custom_game_packages";
    private static final String KEY_LAST_BOOST_TIME = "last_boost_time";

    private final SharedPreferences prefs;

    public TurboPrefs(Context context) {
        this.prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public int getProfile() {
        return prefs.getInt(KEY_PROFILE, PROFILE_BALANCED);
    }

    public void setProfile(int profile) {
        prefs.edit().putInt(KEY_PROFILE, profile).apply();
    }

    public boolean isDndEnabled() {
        return prefs.getBoolean(KEY_DND_ENABLED, false);
    }

    public void setDndEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_DND_ENABLED, enabled).apply();
    }

    public boolean isLockBrightnessEnabled() {
        return prefs.getBoolean(KEY_LOCK_BRIGHTNESS, false);
    }

    public void setLockBrightnessEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_LOCK_BRIGHTNESS, enabled).apply();
    }

    public int getPreviousBrightnessMode() {
        return prefs.getInt(KEY_PREV_BRIGHTNESS_MODE, -1);
    }

    public void setPreviousBrightnessMode(int mode) {
        prefs.edit().putInt(KEY_PREV_BRIGHTNESS_MODE, mode).apply();
    }

    public Set<String> getBlockedApps() {
        Set<String> saved = prefs.getStringSet(KEY_BLOCKED_APPS, null);
        return saved == null ? new HashSet<>() : new HashSet<>(saved);
    }

    public void setBlockedApps(Set<String> packages) {
        prefs.edit().putStringSet(KEY_BLOCKED_APPS, new HashSet<>(packages)).apply();
    }

    public Set<String> getSavedGamePackages() {
        Set<String> saved = prefs.getStringSet(KEY_GAME_PACKAGES, null);
        return saved == null ? new HashSet<>() : new HashSet<>(saved);
    }

    public void setSavedGamePackages(Set<String> packages) {
        prefs.edit().putStringSet(KEY_GAME_PACKAGES, new HashSet<>(packages)).apply();
    }

    public long getLastBoostTime() {
        return prefs.getLong(KEY_LAST_BOOST_TIME, 0L);
    }

    public void setLastBoostTime(long timestampMs) {
        prefs.edit().putLong(KEY_LAST_BOOST_TIME, timestampMs).apply();
    }
}
