-keep class com.endfield.fpsunlocker.xposed.EndfieldHook { *; }
-keep class com.endfield.fpsunlocker.config.PrefsManager {
    public static boolean isXposedModuleActive();
}
