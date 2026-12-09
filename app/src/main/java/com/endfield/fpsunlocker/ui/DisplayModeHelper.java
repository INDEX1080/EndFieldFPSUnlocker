package com.endfield.fpsunlocker.ui;

import android.app.Activity;
import android.content.Context;
import android.os.Build;
import android.view.Display;
import android.view.WindowManager;

import com.endfield.fpsunlocker.R;
import com.endfield.fpsunlocker.config.ModuleConfig;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class DisplayModeHelper {
    public static final class ModeItem {
        public final int modeId;
        public final String label;
        public final float refreshRate;

        public ModeItem(int modeId, String label, float refreshRate) {
            this.modeId = modeId;
            this.label = label;
            this.refreshRate = refreshRate;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private DisplayModeHelper() {
    }

    @SuppressWarnings("deprecation")
    public static Display getDisplay(Activity activity) {
        if (activity == null) {
            return null;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Display d = activity.getDisplay();
            if (d != null) {
                return d;
            }
        }
        WindowManager wm = (WindowManager) activity.getSystemService(Context.WINDOW_SERVICE);
        return wm != null ? wm.getDefaultDisplay() : null;
    }

    public static float getMaxRefreshRate(Activity activity) {
        Display display = getDisplay(activity);
        if (display == null) {
            return 60f;
        }
        float maxHz = 60f;
        Display.Mode[] modes = display.getSupportedModes();
        if (modes != null) {
            for (Display.Mode m : modes) {
                if (m.getRefreshRate() > maxHz) {
                    maxHz = m.getRefreshRate();
                }
            }
        }
        return maxHz;
    }

    public static List<ModeItem> buildModeItems(Activity activity) {
        List<ModeItem> items = new ArrayList<>();
        items.add(new ModeItem(
                ModuleConfig.DISPLAY_MODE_AUTO_HIGHEST,
                activity.getString(R.string.display_mode_auto_highest),
                getMaxRefreshRate(activity)));
        items.add(new ModeItem(
                ModuleConfig.DISPLAY_MODE_UNCHANGED,
                activity.getString(R.string.display_mode_unchanged),
                0f));

        Display display = getDisplay(activity);
        if (display != null) {
            Display.Mode[] modes = display.getSupportedModes();
            if (modes != null) {
                for (Display.Mode m : modes) {
                    String label = String.format(
                            Locale.US,
                            "%dx%d @ %.2f Hz (#%d)",
                            m.getPhysicalWidth(),
                            m.getPhysicalHeight(),
                            m.getRefreshRate(),
                            m.getModeId());
                    items.add(new ModeItem(m.getModeId(), label, m.getRefreshRate()));
                }
            }
        }
        return items;
    }
}
