package com.endfield.fpsunlocker.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.endfield.fpsunlocker.R;
import com.endfield.fpsunlocker.config.ModuleConfig;
import com.endfield.fpsunlocker.config.PrefsManager;

import java.util.Locale;

public final class Dialogs {
    private static final String REPO_URL = "https://github.com/INDEX1080/EndFieldFPSUnlocker";

    private Dialogs() {
    }

    public static void showAboutDialog(Activity activity) {
        ScrollView scroll = new ScrollView(activity);
        int pad = dp(activity, 20);
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, dp(activity, 16), pad, dp(activity, 8));

        // Title + version pill
        LinearLayout headerRow = new LinearLayout(activity);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(activity);
        title.setText(R.string.app_name);
        title.setTextSize(17.5f);
        title.setTypeface(null, Typeface.BOLD);
        title.setTextColor(activity.getColor(R.color.text_primary));
        headerRow.addView(title);

        String appVer = getInstalledVersion(activity, activity.getPackageName());
        TextView versionBadge = new TextView(activity);
        versionBadge.setText("v" + (appVer != null ? appVer : "1.0.3"));
        versionBadge.setTextSize(11.5f);
        versionBadge.setTypeface(null, Typeface.BOLD);
        versionBadge.setTextColor(activity.getColor(R.color.accent_text));
        versionBadge.setPadding(dp(activity, 8), dp(activity, 2), dp(activity, 8), dp(activity, 2));
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setColor(activity.getColor(R.color.bg_surface_alt));
        badgeBg.setCornerRadius(dp(activity, 4));
        versionBadge.setBackground(badgeBg);
        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        badgeLp.leftMargin = dp(activity, 8);
        headerRow.addView(versionBadge, badgeLp);
        box.addView(headerRow);

        TextView desc = new TextView(activity);
        desc.setText(R.string.about_desc);
        desc.setTextSize(13.5f);
        desc.setTextColor(activity.getColor(R.color.text_secondary));
        desc.setLineSpacing(dp(activity, 3), 1f);
        desc.setPadding(0, dp(activity, 10), 0, dp(activity, 14));
        box.addView(desc);

        // Project repository section
        addSectionLabel(activity, box, R.string.about_section_repo, 0);
        LinearLayout repoCard = createCard(activity);
        addLinkItem(activity, repoCard, "INDEX1080/EndFieldFPSUnlocker", REPO_URL, REPO_URL, true);
        box.addView(repoCard);

        // References section
        addSectionLabel(activity, box, R.string.about_section_refs, dp(activity, 14));
        LinearLayout refsCard = createCard(activity);
        addLinkItem(
                activity,
                refsCard,
                "hexstr/UnityFPSUnlocker",
                activity.getString(R.string.about_ref_ufps),
                "https://github.com/hexstr/UnityFPSUnlocker",
                false);
        addCardDivider(activity, refsCard);
        addLinkItem(
                activity,
                refsCard,
                "34736384/petitplanet-fps-unlock",
                activity.getString(R.string.about_ref_ui),
                "https://github.com/34736384/petitplanet-fps-unlock",
                false);
        addCardDivider(activity, refsCard);
        addLinkItem(
                activity,
                refsCard,
                "hexhacking/xDL",
                activity.getString(R.string.about_ref_xdl),
                "https://github.com/hexhacking/xDL",
                false);
        box.addView(refsCard);

        scroll.addView(box);

        new AlertDialog.Builder(activity)
                .setTitle(R.string.about_title)
                .setView(scroll)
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

    private static void addSectionLabel(Activity activity, LinearLayout parent, int textRes, int topMargin) {
        TextView label = new TextView(activity);
        label.setText(textRes);
        label.setTextSize(12f);
        label.setTypeface(null, Typeface.BOLD);
        label.setTextColor(activity.getColor(R.color.text_secondary));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = topMargin;
        lp.bottomMargin = dp(activity, 6);
        parent.addView(label, lp);
    }

    private static LinearLayout createCard(Activity activity) {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_card);
        return card;
    }

    private static void addCardDivider(Activity activity, LinearLayout card) {
        View divider = new View(activity);
        divider.setBackgroundColor(activity.getColor(R.color.border_subtle));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 1));
        lp.leftMargin = dp(activity, 14);
        lp.rightMargin = dp(activity, 14);
        card.addView(divider, lp);
    }

    private static void addLinkItem(
            Activity activity,
            LinearLayout parent,
            String titleText,
            String subtitleText,
            String url,
            boolean highlightTitle) {
        LinearLayout item = new LinearLayout(activity);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setPadding(dp(activity, 14), dp(activity, 10), dp(activity, 14), dp(activity, 10));

        LinearLayout topRow = new LinearLayout(activity);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(activity);
        title.setText(titleText);
        title.setTextSize(13.5f);
        title.setTypeface(null, highlightTitle ? Typeface.BOLD : Typeface.NORMAL);
        title.setTextColor(activity.getColor(highlightTitle ? R.color.accent_text : R.color.text_primary));
        topRow.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView arrow = new TextView(activity);
        arrow.setText("↗");
        arrow.setTextSize(13.5f);
        arrow.setTextColor(activity.getColor(R.color.accent_text));
        arrow.setPadding(dp(activity, 8), 0, 0, 0);
        topRow.addView(arrow);
        item.addView(topRow);

        TextView sub = new TextView(activity);
        sub.setText(subtitleText);
        sub.setTextSize(12f);
        sub.setTextColor(activity.getColor(R.color.text_secondary));
        sub.setPadding(0, dp(activity, 2), 0, 0);
        item.addView(sub);

        item.setClickable(true);
        item.setOnClickListener(v -> {
            try {
                activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
            } catch (Throwable ignored) {
            }
        });
        parent.addView(item);
    }

    private static int dp(Activity activity, int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}
