package com.endfield.fpsunlocker.config;

public final class ModuleConfig {
    public static final String TARGET_PACKAGE_CN = "com.hypergryph.endfield";
    public static final String TARGET_PACKAGE_GLOBAL = "com.gryphline.endfield.gp";

    public static final int MIN_FPS = 10;
    public static final int MAX_FPS = 1000;
    public static final int DEFAULT_FPS = 120;

    public static final int DISPLAY_MODE_AUTO_HIGHEST = -2;
    public static final int DISPLAY_MODE_UNCHANGED = -1;

    public boolean enabled = true;
    public int targetFps = DEFAULT_FPS;
    public boolean unlimited = false;
    public boolean autoStart = false;

    // General tab (ref: petitplanet-fps-unlock & UnityFPSUnlocker)
    public boolean powerSave = false;
    public int displayModeId = DISPLAY_MODE_AUTO_HIGHEST;
    public boolean disableVsync = true;

    // Hook options tab (ref: UnityFPSUnlocker)
    public int delaySec = 8;
    public boolean modOpcode = true;
    public int pollIntervalMs = 1000;
    public boolean lockWindowRefresh = true;
    public boolean customScaleEnabled = false;
    public float scale = 1.0f;

    // Advanced tab
    public boolean includeGlobal = true;
    public boolean verboseLog = false;

    public int getClampedFps() {
        return Math.max(MIN_FPS, Math.min(MAX_FPS, targetFps));
    }

    public int getClampedDelay() {
        return Math.max(0, Math.min(120, delaySec));
    }

    public int getClampedPollIntervalMs() {
        return Math.max(200, Math.min(10000, pollIntervalMs));
    }

    public float getClampedScale() {
        if (!customScaleEnabled) {
            return 1.0f;
        }
        return Math.max(0.5f, Math.min(2.0f, scale));
    }
}
