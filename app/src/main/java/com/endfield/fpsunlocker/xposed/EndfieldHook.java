package com.endfield.fpsunlocker.xposed;

import android.app.Activity;
import android.content.Context;
import android.os.Build;
import android.util.Log;
import android.view.Display;
import android.view.Surface;
import android.view.Window;
import android.view.WindowManager;

import com.endfield.fpsunlocker.config.ModuleConfig;
import com.endfield.fpsunlocker.config.PrefsManager;

import java.io.File;
import java.lang.reflect.Constructor;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.IXposedHookZygoteInit;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XC_MethodReplacement;
import de.robv.android.xposed.XSharedPreferences;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public final class EndfieldHook implements IXposedHookZygoteInit, IXposedHookLoadPackage {
    private static final String TAG = "EndfieldFPSUnlocker";
    private static final String NATIVE_LIB_NAME = "endfield_fps";

    private static volatile String sModulePath;
    private static volatile boolean sNativeLoaded = false;
    private static volatile int sResolvedModeId = 0;
    private static volatile float sResolvedRefreshRate = 0f;

    public static native void nativeStart(
            int delaySec,
            int targetFps,
            boolean unlimited,
            boolean modOpcode,
            boolean disableVsync,
            boolean powerSave,
            int pollIntervalMs,
            float scale,
            boolean verboseLog);

    public static native void nativeSetFocused(boolean focused);

    @Override
    public void initZygote(StartupParam startupParam) {
        sModulePath = startupParam.modulePath;
    }

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        final String pkg = lpparam.packageName;

        // Self-activation hook if user also checks our own module in LSPosed
        if (PrefsManager.MODULE_PACKAGE.equals(pkg)) {
            try {
                XposedHelpers.findAndHookMethod(
                        PrefsManager.class.getName(),
                        lpparam.classLoader,
                        "isXposedModuleActive",
                        XC_MethodReplacement.returnConstant(true));
            } catch (Throwable ignored) {
            }
            return;
        }

        // Target main application process (note: Endfield CN runs its main Unity process
        // under <application android:process=":com.ace.gshell.GP7Worker">!)
        if (!ModuleConfig.TARGET_PACKAGE_CN.equals(pkg)
                && !ModuleConfig.TARGET_PACKAGE_GLOBAL.equals(pkg)) {
            return;
        }
        String appMainProcess = (lpparam.appInfo != null && lpparam.appInfo.processName != null)
                ? lpparam.appInfo.processName
                : pkg;
        if (lpparam.processName != null
                && !lpparam.processName.equals(appMainProcess)
                && !lpparam.processName.equals(pkg)) {
            return;
        }

        ModuleConfig cfg = loadRemoteConfig();
        if (ModuleConfig.TARGET_PACKAGE_GLOBAL.equals(pkg) && !cfg.includeGlobal) {
            logI("Skipping global package (disabled in settings): " + pkg);
            return;
        }
        if (!cfg.enabled) {
            logI("Module disabled in settings; skipping hook for " + pkg);
            return;
        }

        logI("Hooking " + pkg + " (process=" + lpparam.processName + ")"
                + " | fps=" + (cfg.unlimited ? "Unlimited" : cfg.getClampedFps())
                + " | delay=" + cfg.getClampedDelay() + "s"
                + " | modOpcode=" + cfg.modOpcode
                + " | disableVsync=" + cfg.disableVsync
                + " | displayModeId=" + cfg.displayModeId
                + " | lockRefresh=" + cfg.lockWindowRefresh
                + " | powerSave=" + cfg.powerSave);

        hookUnityPlayerDisplayMode(lpparam.classLoader, cfg);
        hookActivityLifecycle(cfg);

        if (cfg.lockWindowRefresh) {
            hookWindowAttributes(cfg);
            hookSurfaceFrameRate(cfg);
            hookSwappyDisplayManager(lpparam.classLoader, cfg);
        }

        if (loadNativeLibrary()) {
            try {
                nativeStart(
                        cfg.getClampedDelay(),
                        cfg.getClampedFps(),
                        cfg.unlimited,
                        cfg.modOpcode,
                        cfg.disableVsync,
                        cfg.powerSave,
                        cfg.getClampedPollIntervalMs(),
                        cfg.getClampedScale(),
                        cfg.verboseLog);
            } catch (Throwable t) {
                logE("nativeStart failed", t);
            }
        }
    }

    private static ModuleConfig loadRemoteConfig() {
        try {
            XSharedPreferences xsp = new XSharedPreferences(
                    PrefsManager.MODULE_PACKAGE,
                    PrefsManager.PREFS_NAME);
            xsp.makeWorldReadable();
            xsp.reload();
            if (xsp.getFile().canRead()) {
                return PrefsManager.load(xsp);
            }
            logW("XSharedPreferences file not readable; using defaults (120 FPS)");
        } catch (Throwable t) {
            logW("Failed to read XSharedPreferences; using defaults: " + t.getMessage());
        }
        return new ModuleConfig();
    }

    private static void hookUnityPlayerDisplayMode(ClassLoader classLoader, final ModuleConfig cfg) {
        if (cfg.displayModeId == ModuleConfig.DISPLAY_MODE_UNCHANGED) {
            return;
        }

        String[] unityClasses = new String[] {
                "com.unity3d.player.UnityPlayer",
                "com.unity3d.player.UnityPlayerForActivityOrService"
        };

        for (String clsName : unityClasses) {
            try {
                Class<?> unityCls = Class.forName(clsName, false, classLoader);
                for (Constructor<?> ctor : unityCls.getDeclaredConstructors()) {
                    XposedBridge.hookMethod(ctor, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            if (param.args == null) {
                                return;
                            }
                            for (Object arg : param.args) {
                                if (arg instanceof Activity) {
                                    applyDisplayMode((Activity) arg, cfg);
                                    break;
                                }
                            }
                        }
                    });
                }
                logI("Hooked constructors of " + clsName);
            } catch (ClassNotFoundException ignored) {
            } catch (Throwable t) {
                logW("Could not hook " + clsName + ": " + t.getMessage());
            }
        }
    }

    private static void hookActivityLifecycle(final ModuleConfig cfg) {
        try {
            XposedHelpers.findAndHookMethod(Activity.class, "onResume", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    Activity activity = (Activity) param.thisObject;
                    if (cfg.displayModeId != ModuleConfig.DISPLAY_MODE_UNCHANGED) {
                        applyDisplayMode(activity, cfg);
                    }
                    if (sNativeLoaded) {
                        nativeSetFocused(true);
                    }
                }
            });

            XposedHelpers.findAndHookMethod(Activity.class, "onPause", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (sNativeLoaded) {
                        nativeSetFocused(false);
                    }
                }
            });

            XposedHelpers.findAndHookMethod(
                    Activity.class,
                    "onWindowFocusChanged",
                    boolean.class,
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            boolean hasFocus = (Boolean) param.args[0];
                            if (hasFocus && cfg.displayModeId != ModuleConfig.DISPLAY_MODE_UNCHANGED) {
                                applyDisplayMode((Activity) param.thisObject, cfg);
                            }
                            if (sNativeLoaded) {
                                nativeSetFocused(hasFocus);
                            }
                        }
                    });
        } catch (Throwable t) {
            logW("Failed to hook Activity lifecycle: " + t.getMessage());
        }
    }

    private static void hookWindowAttributes(final ModuleConfig cfg) {
        if (cfg.displayModeId == ModuleConfig.DISPLAY_MODE_UNCHANGED) {
            return;
        }
        try {
            XposedHelpers.findAndHookMethod(
                    Window.class,
                    "setAttributes",
                    WindowManager.LayoutParams.class,
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            WindowManager.LayoutParams lp = (WindowManager.LayoutParams) param.args[0];
                            if (lp == null) {
                                return;
                            }
                            int modeId = sResolvedModeId;
                            float hz = sResolvedRefreshRate;
                            if (modeId > 0) {
                                lp.preferredDisplayModeId = modeId;
                            }
                            if (hz > 60f) {
                                lp.preferredRefreshRate = hz;
                            }
                        }
                    });
        } catch (Throwable t) {
            logW("Failed to hook Window.setAttributes: " + t.getMessage());
        }
    }

    private static void hookSurfaceFrameRate(final ModuleConfig cfg) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return;
        }
        try {
            final float desiredFps = cfg.unlimited ? 1000f : (float) cfg.getClampedFps();
            XposedBridge.hookAllMethods(Surface.class, "setFrameRate", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (param.args == null || param.args.length < 1 || !(param.args[0] instanceof Float)) {
                        return;
                    }
                    float requested = (Float) param.args[0];
                    if (requested > 0f && requested < desiredFps) {
                        float target = sResolvedRefreshRate > 60f
                                ? Math.min(desiredFps, sResolvedRefreshRate)
                                : desiredFps;
                        if (target > requested) {
                            param.args[0] = target;
                            if (cfg.verboseLog) {
                                logI("Surface.setFrameRate overridden: " + requested + " -> " + target);
                            }
                        }
                    }
                }
            });
        } catch (Throwable t) {
            logW("Failed to hook Surface.setFrameRate: " + t.getMessage());
        }
    }

    private static void hookSwappyDisplayManager(ClassLoader classLoader, final ModuleConfig cfg) {
        if (cfg.displayModeId == ModuleConfig.DISPLAY_MODE_UNCHANGED) {
            return;
        }
        try {
            Class<?> swappyCls = Class.forName(
                    "com.google.androidgamesdk.SwappyDisplayManager", false, classLoader);
            XposedBridge.hookAllMethods(swappyCls, "setPreferredDisplayModeId", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    int targetId = sResolvedModeId;
                    if (targetId > 0 && param.args != null && param.args.length > 0 && param.args[0] instanceof Integer) {
                        int requested = (Integer) param.args[0];
                        if (requested != targetId) {
                            param.args[0] = targetId;
                            if (cfg.verboseLog) {
                                logI("SwappyDisplayManager.setPreferredDisplayModeId overridden: " + requested + " -> " + targetId);
                            }
                        }
                    }
                }
            });
            logI("Hooked SwappyDisplayManager.setPreferredDisplayModeId");
        } catch (ClassNotFoundException ignored) {
        } catch (Throwable t) {
            logW("Failed to hook SwappyDisplayManager: " + t.getMessage());
        }
    }

    private static void applyDisplayMode(Activity activity, ModuleConfig cfg) {
        if (activity == null) {
            return;
        }
        try {
            Display display = getDisplay(activity);
            if (display == null) {
                return;
            }
            Display.Mode current = display.getMode();
            Display.Mode[] modes = display.getSupportedModes();
            if (modes == null || modes.length == 0) {
                return;
            }

            Display.Mode chosen = null;
            if (cfg.displayModeId == ModuleConfig.DISPLAY_MODE_AUTO_HIGHEST) {
                int curW = current != null ? current.getPhysicalWidth() : 0;
                int curH = current != null ? current.getPhysicalHeight() : 0;
                for (Display.Mode m : modes) {
                    if (curW > 0 && (m.getPhysicalWidth() != curW || m.getPhysicalHeight() != curH)) {
                        continue;
                    }
                    if (chosen == null || m.getRefreshRate() > chosen.getRefreshRate()) {
                        chosen = m;
                    }
                }
                if (chosen == null) {
                    for (Display.Mode m : modes) {
                        if (chosen == null || m.getRefreshRate() > chosen.getRefreshRate()) {
                            chosen = m;
                        }
                    }
                }
            } else if (cfg.displayModeId > 0) {
                for (Display.Mode m : modes) {
                    if (m.getModeId() == cfg.displayModeId) {
                        chosen = m;
                        break;
                    }
                }
            }

            if (chosen == null) {
                return;
            }

            sResolvedModeId = chosen.getModeId();
            sResolvedRefreshRate = chosen.getRefreshRate();

            Window window = activity.getWindow();
            if (window != null) {
                WindowManager.LayoutParams lp = window.getAttributes();
                if (lp.preferredDisplayModeId != chosen.getModeId()
                        || lp.preferredRefreshRate != chosen.getRefreshRate()) {
                    lp.preferredDisplayModeId = chosen.getModeId();
                    lp.preferredRefreshRate = chosen.getRefreshRate();
                    window.setAttributes(lp);
                    logI("Applied Display.Mode #" + chosen.getModeId()
                            + " (" + chosen.getPhysicalWidth() + "x" + chosen.getPhysicalHeight()
                            + " @" + String.format("%.2f", chosen.getRefreshRate()) + "Hz)");
                }
            }
        } catch (Throwable t) {
            logW("applyDisplayMode failed: " + t.getMessage());
        }
    }

    @SuppressWarnings("deprecation")
    private static Display getDisplay(Activity activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Display d = activity.getDisplay();
            if (d != null) {
                return d;
            }
        }
        WindowManager wm = (WindowManager) activity.getSystemService(Context.WINDOW_SERVICE);
        return wm != null ? wm.getDefaultDisplay() : null;
    }

    private static boolean loadNativeLibrary() {
        if (sNativeLoaded) {
            return true;
        }
        // Strategy 1: standard module ClassLoader native library lookup
        try {
            System.loadLibrary(NATIVE_LIB_NAME);
            sNativeLoaded = true;
            logI("Loaded lib" + NATIVE_LIB_NAME + ".so via System.loadLibrary");
            return true;
        } catch (Throwable t1) {
            logW("System.loadLibrary failed (" + t1.getMessage() + "), trying fallback paths...");
        }

        if (sModulePath == null || sModulePath.isEmpty()) {
            logE("Module path unavailable for native library fallback", null);
            return false;
        }

        String abi = resolvePrimaryAbi();
        String extractedDirName = abi.equals("arm64-v8a") ? "arm64"
                : abi.equals("armeabi-v7a") ? "arm" : abi;

        // Strategy 2: extracted native lib directory next to base.apk
        try {
            File apkFile = new File(sModulePath);
            File parentDir = apkFile.getParentFile();
            if (parentDir != null) {
                File soFile = new File(parentDir, "lib/" + extractedDirName + "/lib" + NATIVE_LIB_NAME + ".so");
                if (soFile.exists()) {
                    System.load(soFile.getAbsolutePath());
                    sNativeLoaded = true;
                    logI("Loaded native library from extracted path: " + soFile.getAbsolutePath());
                    return true;
                }
            }
        } catch (Throwable t2) {
            logW("Extracted path load failed: " + t2.getMessage());
        }

        // Strategy 3: direct dlopen from uncompressed APK entry (API 23+)
        try {
            String zipSoPath = sModulePath + "!/lib/" + abi + "/lib" + NATIVE_LIB_NAME + ".so";
            System.load(zipSoPath);
            sNativeLoaded = true;
            logI("Loaded native library directly from APK: " + zipSoPath);
            return true;
        } catch (Throwable t3) {
            logE("All native library load strategies failed", t3);
            return false;
        }
    }

    private static String resolvePrimaryAbi() {
        String[] abis = Build.SUPPORTED_ABIS;
        if (abis != null && abis.length > 0) {
            return abis[0];
        }
        return "arm64-v8a";
    }

    private static void logI(String msg) {
        Log.i(TAG, msg);
        XposedBridge.log("[" + TAG + "] " + msg);
    }

    private static void logW(String msg) {
        Log.w(TAG, msg);
        XposedBridge.log("[" + TAG + "] WARN: " + msg);
    }

    private static void logE(String msg, Throwable t) {
        Log.e(TAG, msg, t);
        XposedBridge.log("[" + TAG + "] ERROR: " + msg);
        if (t != null) {
            XposedBridge.log(t);
        }
    }
}
