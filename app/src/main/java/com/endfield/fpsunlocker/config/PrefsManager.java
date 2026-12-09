package com.endfield.fpsunlocker.config;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;

public final class PrefsManager {
    public static final String MODULE_PACKAGE = "com.endfield.fpsunlocker";
    public static final String PREFS_NAME = "endfield_fps_prefs";

    public static final String KEY_ENABLED = "enabled";
    public static final String KEY_TARGET_FPS = "target_fps";
    public static final String KEY_UNLIMITED = "unlimited";
    public static final String KEY_AUTO_START = "auto_start";
    public static final String KEY_POWER_SAVE = "power_save";
    public static final String KEY_DISPLAY_MODE_ID = "display_mode_id";
    public static final String KEY_DISABLE_VSYNC = "disable_vsync";
    public static final String KEY_DELAY_SEC = "delay_sec";
    public static final String KEY_MOD_OPCODE = "mod_opcode";
    public static final String KEY_POLL_INTERVAL_MS = "poll_interval_ms";
    public static final String KEY_LOCK_WINDOW_REFRESH = "lock_window_refresh";
    public static final String KEY_CUSTOM_SCALE_ENABLED = "custom_scale_enabled";
    public static final String KEY_SCALE = "scale";
    public static final String KEY_INCLUDE_GLOBAL = "include_global";
    public static final String KEY_VERBOSE_LOG = "verbose_log";

    private PrefsManager() {
    }

    /**
     * Hooked by EndfieldHook if self-scope is enabled; also combined with
     * {@link #isWorldReadablePrefsAvailable(Context)} for accurate LSPosed status detection.
     */
    public static boolean isXposedModuleActive() {
        return false;
    }

    @SuppressLint("WorldReadableFiles")
    @SuppressWarnings("deprecation")
    public static boolean isWorldReadablePrefsAvailable(Context context) {
        try {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_WORLD_READABLE);
            return true;
        } catch (SecurityException ignored) {
            return false;
        }
    }

    public static boolean isModuleReady(Context context) {
        return isXposedModuleActive() || isWorldReadablePrefsAvailable(context);
    }

    @SuppressLint("WorldReadableFiles")
    @SuppressWarnings("deprecation")
    public static SharedPreferences getPrefs(Context context) {
        try {
            return context.getSharedPreferences(PREFS_NAME, Context.MODE_WORLD_READABLE);
        } catch (SecurityException ignored) {
            return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        }
    }

    public static ModuleConfig load(SharedPreferences prefs) {
        ModuleConfig cfg = new ModuleConfig();
        if (prefs == null) {
            return cfg;
        }
        cfg.enabled = prefs.getBoolean(KEY_ENABLED, true);
        cfg.targetFps = prefs.getInt(KEY_TARGET_FPS, ModuleConfig.DEFAULT_FPS);
        cfg.unlimited = prefs.getBoolean(KEY_UNLIMITED, false);
        cfg.autoStart = prefs.getBoolean(KEY_AUTO_START, false);
        cfg.powerSave = prefs.getBoolean(KEY_POWER_SAVE, false);
        cfg.displayModeId = prefs.getInt(KEY_DISPLAY_MODE_ID, ModuleConfig.DISPLAY_MODE_AUTO_HIGHEST);
        cfg.disableVsync = prefs.getBoolean(KEY_DISABLE_VSYNC, true);
        cfg.delaySec = prefs.getInt(KEY_DELAY_SEC, 8);
        cfg.modOpcode = prefs.getBoolean(KEY_MOD_OPCODE, true);
        cfg.pollIntervalMs = prefs.getInt(KEY_POLL_INTERVAL_MS, 1000);
        cfg.lockWindowRefresh = prefs.getBoolean(KEY_LOCK_WINDOW_REFRESH, true);
        cfg.customScaleEnabled = prefs.getBoolean(KEY_CUSTOM_SCALE_ENABLED, false);
        cfg.scale = prefs.getFloat(KEY_SCALE, 1.0f);
        cfg.includeGlobal = prefs.getBoolean(KEY_INCLUDE_GLOBAL, true);
        cfg.verboseLog = prefs.getBoolean(KEY_VERBOSE_LOG, false);
        return cfg;
    }

    public static ModuleConfig load(Context context) {
        return load(getPrefs(context));
    }

    public static void save(Context context, ModuleConfig cfg) {
        SharedPreferences.Editor editor = getPrefs(context).edit();
        editor.putBoolean(KEY_ENABLED, cfg.enabled);
        editor.putInt(KEY_TARGET_FPS, cfg.getClampedFps());
        editor.putBoolean(KEY_UNLIMITED, cfg.unlimited);
        editor.putBoolean(KEY_AUTO_START, cfg.autoStart);
        editor.putBoolean(KEY_POWER_SAVE, cfg.powerSave);
        editor.putInt(KEY_DISPLAY_MODE_ID, cfg.displayModeId);
        editor.putBoolean(KEY_DISABLE_VSYNC, cfg.disableVsync);
        editor.putInt(KEY_DELAY_SEC, cfg.getClampedDelay());
        editor.putBoolean(KEY_MOD_OPCODE, cfg.modOpcode);
        editor.putInt(KEY_POLL_INTERVAL_MS, cfg.getClampedPollIntervalMs());
        editor.putBoolean(KEY_LOCK_WINDOW_REFRESH, cfg.lockWindowRefresh);
        editor.putBoolean(KEY_CUSTOM_SCALE_ENABLED, cfg.customScaleEnabled);
        editor.putFloat(KEY_SCALE, cfg.scale);
        editor.putBoolean(KEY_INCLUDE_GLOBAL, cfg.includeGlobal);
        editor.putBoolean(KEY_VERBOSE_LOG, cfg.verboseLog);
        editor.apply();
    }

    public static void resetDefaults(Context context) {
        save(context, new ModuleConfig());
    }
}
