package com.endfield.fpsunlocker.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.view.Display;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.endfield.fpsunlocker.R;
import com.endfield.fpsunlocker.config.ModuleConfig;
import com.endfield.fpsunlocker.config.PrefsManager;

import java.util.Locale;

public final class Dialogs {
    private Dialogs() {
    }

    public static void showAboutDialog(Activity activity) {
        int pad = dp(activity, 20);
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, dp(activity, 16), pad, dp(activity, 8));

        TextView header = new TextView(activity);
        header.setText(R.string.about_header);
        header.setTextSize(17f);
        header.setTypeface(null, android.graphics.Typeface.BOLD);
        header.setTextColor(activity.getColor(R.color.text_primary));
        header.setGravity(Gravity.CENTER_HORIZONTAL);
        box.addView(header);

        TextView desc = new TextView(activity);
        desc.setText(R.string.about_desc);
        desc.setTextSize(13.5f);
        desc.setTextColor(activity.getColor(R.color.text_secondary));
        desc.setPadding(0, dp(activity, 12), 0, dp(activity, 10));
        box.addView(desc);

        addLink(activity, box, "https://github.com/hexstr/UnityFPSUnlocker");
        addLink(activity, box, "https://github.com/34736384/petitplanet-fps-unlock");

        new AlertDialog.Builder(activity)
                .setTitle(R.string.about_title)
                .setView(box)
                .setPositiveButton(R.string.btn_ok, null)
                .show();
    }

    public static void showStatusDialog(Activity activity) {
        ModuleConfig cfg = PrefsManager.load(activity);
        boolean active = PrefsManager.isModuleReady(activity);
        String cnVer = getInstalledVersion(activity, ModuleConfig.TARGET_PACKAGE_CN);
        String gpVer = getInstalledVersion(activity, ModuleConfig.TARGET_PACKAGE_GLOBAL);

        StringBuilder sb = new StringBuilder();
        sb.append("LSPosed: ")
                .append(active
                        ? activity.getString(R.string.status_lsposed_active)
                        : activity.getString(R.string.status_lsposed_inactive))
                .append("\n\n");

        sb.append(ModuleConfig.TARGET_PACKAGE_CN).append(": ")
                .append(cnVer != null ? "v" + cnVer : "Not Installed")
                .append("\n");
        sb.append(ModuleConfig.TARGET_PACKAGE_GLOBAL).append(": ")
                .append(gpVer != null ? "v" + gpVer : "Not Installed")
                .append("\n\n");

        sb.append("Active Config:\n");
        sb.append("• Enabled: ").append(cfg.enabled).append("\n");
        sb.append("• Target FPS: ").append(cfg.unlimited ? "Unlimited (1000)" : cfg.getClampedFps()).append("\n");
        sb.append("• Delay: ").append(cfg.getClampedDelay()).append(" s\n");
        sb.append("• Mode: ").append(cfg.modOpcode && !cfg.powerSave ? "Patch Opcode (RET)" : "Safe Poll (" + cfg.getClampedPollIntervalMs() + " ms)").append("\n");
        sb.append("• Disable V-Sync: ").append(cfg.disableVsync).append("\n");
        sb.append("• Power Save: ").append(cfg.powerSave).append("\n");
        sb.append("• Lock Window/Surface Hz: ").append(cfg.lockWindowRefresh).append("\n");
        sb.append("• Display Mode ID: ").append(cfg.displayModeId).append("\n");
        sb.append("• Resolution Scale: ").append(cfg.customScaleEnabled ? String.format(Locale.US, "%.2fx", cfg.scale) : "1.00x (native)").append("\n\n");

        Display display = DisplayModeHelper.getDisplay(activity);
        if (display != null && display.getSupportedModes() != null) {
            sb.append("Supported Display Modes:\n");
            for (Display.Mode m : display.getSupportedModes()) {
                sb.append(String.format(
                        Locale.US,
                        "• #%d: %dx%d @ %.2f Hz\n",
                        m.getModeId(),
                        m.getPhysicalWidth(),
                        m.getPhysicalHeight(),
                        m.getRefreshRate()));
            }
        }

        ScrollView scroll = new ScrollView(activity);
        TextView tv = new TextView(activity);
        int pad = dp(activity, 20);
        tv.setPadding(pad, dp(activity, 14), pad, dp(activity, 8));
        tv.setText(sb.toString().trim());
        tv.setTextSize(13f);
        tv.setTypeface(android.graphics.Typeface.MONOSPACE);
        tv.setTextColor(activity.getColor(R.color.text_primary));
        tv.setTextIsSelectable(true);
        scroll.addView(tv);

        new AlertDialog.Builder(activity)
                .setTitle(R.string.status_dialog_title)
                .setView(scroll)
                .setPositiveButton(R.string.btn_close, null)
                .show();
    }

    public static String getInstalledVersion(Activity activity, String pkgName) {
        try {
            PackageInfo info = activity.getPackageManager().getPackageInfo(pkgName, 0);
            return info.versionName != null ? info.versionName : String.valueOf(info.getLongVersionCode());
        } catch (PackageManager.NameNotFoundException ignored) {
            return null;
        }
    }

    private static void addLink(Activity activity, LinearLayout parent, String url) {
        TextView link = new TextView(activity);
        link.setText(url);
        link.setTextSize(12.5f);
        link.setTextColor(activity.getColor(R.color.accent));
        link.setGravity(Gravity.CENTER_HORIZONTAL);
        link.setPadding(0, dp(activity, 4), 0, dp(activity, 4));
        link.setOnClickListener(v -> {
            try {
                activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
            } catch (Throwable ignored) {
            }
        });
        parent.addView(link);
    }

    private static int dp(Activity activity, int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}
