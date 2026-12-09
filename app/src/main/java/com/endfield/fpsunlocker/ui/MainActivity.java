package com.endfield.fpsunlocker.ui;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import com.endfield.fpsunlocker.R;
import com.endfield.fpsunlocker.config.ModuleConfig;
import com.endfield.fpsunlocker.config.PrefsManager;

import java.util.Locale;

/**
 * Main UI modeled after github.com/34736384/petitplanet-fps-unlock MainForm:
 * Top Options menu -> FPS numeric stepper + Unlimited checkbox -> Synchronized FPS slider ->
 * Auto Start checkbox + Start Game button.
 */
public final class MainActivity extends Activity {
    private static final int[] FPS_PRESETS = {60, 90, 120, 144, 165, 240};

    private ModuleConfig config;
    private boolean updatingUi = false;
    private boolean autoStartHandled = false;

    private TextView tvStatusBanner;
    private TextView tvTargetInfo;
    private TextView tvDisplayHz;
    private Button btnMinus;
    private Button btnPlus;
    private EditText inputFps;
    private CheckBox cbUnlimited;
    private TextView tvUnlimitedHint;
    private SeekBar sliderFps;
    private LinearLayout presetRow;
    private Button[] presetButtons;
    private CheckBox cbAutoStart;
    private Button btnStartGame;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        config = PrefsManager.load(this);
        setContentView(buildContentView());
        syncUiFromConfig();
        refreshStatus();

        if (!autoStartHandled && config.autoStart) {
            autoStartHandled = true;
            launchEndfield();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        config = PrefsManager.load(this);
        syncUiFromConfig();
        refreshStatus();
    }

    private View buildContentView() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(getColor(R.color.bg_window));

        // Handle system bars cleanly on Android 10-16
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int top = insets.getSystemWindowInsetTop();
            int bottom = insets.getSystemWindowInsetBottom();
            v.setPadding(0, top, 0, bottom);
            return insets;
        });

        // 1. Top menu strip (mirroring petitplanet-fps-unlock OptionsMenuStrip)
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(16), dp(12), dp(12), dp(12));
        topBar.setBackgroundColor(getColor(R.color.bg_surface));

        TextView tvTitle = new TextView(this);
        tvTitle.setText(R.string.app_name);
        tvTitle.setTextSize(18f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setTextColor(getColor(R.color.text_primary));
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        topBar.addView(tvTitle, titleLp);

        Button btnOptions = new Button(this);
        btnOptions.setText(getString(R.string.menu_options) + " ▾");
        btnOptions.setAllCaps(false);
        btnOptions.setTextSize(13.5f);
        btnOptions.setTextColor(getColor(R.color.text_primary));
        btnOptions.setBackgroundResource(R.drawable.bg_btn_secondary);
        btnOptions.setPadding(dp(12), dp(6), dp(12), dp(6));
        btnOptions.setMinimumHeight(0);
        btnOptions.setMinHeight(0);
        btnOptions.setOnClickListener(this::showOptionsMenu);
        topBar.addView(btnOptions);

        root.addView(topBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        View topDivider = new View(this);
        topDivider.setBackgroundColor(getColor(R.color.accent));
        root.addView(topDivider, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(2)));

        // Scrollable body
        ScrollView scroll = new ScrollView(this);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), dp(16), dp(16), dp(20));

        // 2. Compact LSPosed & target status banner
        tvStatusBanner = new TextView(this);
        tvStatusBanner.setTextSize(13f);
        tvStatusBanner.setTypeface(null, Typeface.BOLD);
        tvStatusBanner.setPadding(dp(14), dp(10), dp(14), dp(10));
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        statusLp.bottomMargin = dp(12);
        body.addView(tvStatusBanner, statusLp);

        // 3. Main Control Card (faithful to petitplanet-fps-unlock MainForm)
        LinearLayout mainCard = new LinearLayout(this);
        mainCard.setOrientation(LinearLayout.VERTICAL);
        mainCard.setBackgroundResource(R.drawable.bg_card);
        mainCard.setPadding(dp(16), dp(16), dp(16), dp(16));

        // Row 1: "FPS:" + [-][InputFPS][+] + [x] Unlimited
        LinearLayout fpsRow = new LinearLayout(this);
        fpsRow.setOrientation(LinearLayout.HORIZONTAL);
        fpsRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView lblFps = new TextView(this);
        lblFps.setText(R.string.label_fps);
        lblFps.setTextSize(15f);
        lblFps.setTypeface(null, Typeface.BOLD);
        lblFps.setTextColor(getColor(R.color.text_primary));
        lblFps.setPadding(0, 0, dp(10), 0);
        fpsRow.addView(lblFps);

        btnMinus = createStepButton("-");
        btnMinus.setOnClickListener(v -> adjustFps(-10));
        fpsRow.addView(btnMinus, new LinearLayout.LayoutParams(dp(38), dp(38)));

        inputFps = new EditText(this);
        inputFps.setInputType(InputType.TYPE_CLASS_NUMBER);
        inputFps.setGravity(Gravity.CENTER);
        inputFps.setSingleLine(true);
        inputFps.setTextSize(15f);
        inputFps.setTypeface(null, Typeface.BOLD);
        inputFps.setTextColor(getColor(R.color.text_primary));
        inputFps.setBackgroundResource(R.drawable.bg_input);
        inputFps.setPadding(dp(8), dp(6), dp(8), dp(6));
        LinearLayout.LayoutParams inputLp = new LinearLayout.LayoutParams(0, dp(38), 1f);
        inputLp.setMarginStart(dp(6));
        inputLp.setMarginEnd(dp(6));
        fpsRow.addView(inputFps, inputLp);

        btnPlus = createStepButton("+");
        btnPlus.setOnClickListener(v -> adjustFps(10));
        fpsRow.addView(btnPlus, new LinearLayout.LayoutParams(dp(38), dp(38)));

        cbUnlimited = new CheckBox(this);
        cbUnlimited.setText(R.string.cb_unlimited);
        cbUnlimited.setTextSize(14f);
        cbUnlimited.setTextColor(getColor(R.color.text_primary));
        LinearLayout.LayoutParams unlimLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        unlimLp.setMarginStart(dp(10));
        fpsRow.addView(cbUnlimited, unlimLp);

        mainCard.addView(fpsRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        tvUnlimitedHint = new TextView(this);
        tvUnlimitedHint.setText(R.string.hint_unlimited);
        tvUnlimitedHint.setTextSize(12f);
        tvUnlimitedHint.setTextColor(getColor(R.color.text_secondary));
        tvUnlimitedHint.setPadding(0, dp(6), 0, 0);
        mainCard.addView(tvUnlimitedHint);

        // Row 2: Synchronized SliderFPS (10..1000)
        sliderFps = new SeekBar(this);
        sliderFps.setMax(ModuleConfig.MAX_FPS - ModuleConfig.MIN_FPS);
        LinearLayout.LayoutParams sliderLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sliderLp.topMargin = dp(14);
        sliderLp.bottomMargin = dp(10);
        mainCard.addView(sliderFps, sliderLp);

        // Quick FPS preset chips for easy mobile selection
        presetRow = new LinearLayout(this);
        presetRow.setOrientation(LinearLayout.HORIZONTAL);
        presetButtons = new Button[FPS_PRESETS.length];
        for (int i = 0; i < FPS_PRESETS.length; i++) {
            final int preset = FPS_PRESETS[i];
            Button chip = new Button(this);
            chip.setText(String.valueOf(preset));
            chip.setAllCaps(false);
            chip.setTextSize(12.5f);
            chip.setTextColor(getColor(R.color.text_primary));
            chip.setBackgroundResource(R.drawable.bg_btn_secondary);
            chip.setPadding(0, dp(6), 0, dp(6));
            chip.setMinimumHeight(0);
            chip.setMinHeight(0);
            chip.setMinimumWidth(0);
            chip.setMinWidth(0);
            chip.setOnClickListener(v -> {
                config.unlimited = false;
                config.targetFps = preset;
                saveAndSync();
            });
            LinearLayout.LayoutParams chipLp = new LinearLayout.LayoutParams(0, dp(34), 1f);
            if (i > 0) {
                chipLp.setMarginStart(dp(6));
            }
            presetRow.addView(chip, chipLp);
            presetButtons[i] = chip;
        }
        LinearLayout.LayoutParams presetLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        presetLp.bottomMargin = dp(14);
        mainCard.addView(presetRow, presetLp);

        View cardDivider = new View(this);
        cardDivider.setBackgroundColor(getColor(R.color.border_subtle));
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        divLp.bottomMargin = dp(14);
        mainCard.addView(cardDivider, divLp);

        // Row 3: CBAutoStart + BtnStartGame (exact MainForm bottom layout)
        LinearLayout actionRow = new LinearLayout(this);
        actionRow.setOrientation(LinearLayout.HORIZONTAL);
        actionRow.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout autoStartCol = new LinearLayout(this);
        autoStartCol.setOrientation(LinearLayout.VERTICAL);

        cbAutoStart = new CheckBox(this);
        cbAutoStart.setText(R.string.cb_auto_start);
        cbAutoStart.setTextSize(14f);
        cbAutoStart.setTextColor(getColor(R.color.text_primary));
        autoStartCol.addView(cbAutoStart);

        TextView tvAutoHint = new TextView(this);
        tvAutoHint.setText(R.string.hint_auto_start);
        tvAutoHint.setTextSize(11.5f);
        tvAutoHint.setTextColor(getColor(R.color.text_secondary));
        tvAutoHint.setPadding(dp(32), 0, 0, 0);
        autoStartCol.addView(tvAutoHint);

        actionRow.addView(autoStartCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        btnStartGame = new Button(this);
        btnStartGame.setText(R.string.btn_start_game);
        btnStartGame.setAllCaps(false);
        btnStartGame.setTextSize(14.5f);
        btnStartGame.setTypeface(null, Typeface.BOLD);
        btnStartGame.setTextColor(getColor(R.color.on_accent));
        btnStartGame.setBackgroundResource(R.drawable.bg_btn_primary);
        btnStartGame.setPadding(dp(18), dp(10), dp(18), dp(10));
        btnStartGame.setMinimumHeight(0);
        btnStartGame.setMinHeight(0);
        btnStartGame.setOnClickListener(v -> launchEndfield());
        actionRow.addView(btnStartGame);

        mainCard.addView(actionRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.bottomMargin = dp(12);
        body.addView(mainCard, cardLp);

        // 4. Compact Environment Info Card
        LinearLayout infoCard = new LinearLayout(this);
        infoCard.setOrientation(LinearLayout.VERTICAL);
        infoCard.setBackgroundResource(R.drawable.bg_card);
        infoCard.setPadding(dp(14), dp(12), dp(14), dp(12));

        tvTargetInfo = new TextView(this);
        tvTargetInfo.setTextSize(13f);
        tvTargetInfo.setTextColor(getColor(R.color.text_primary));
        infoCard.addView(tvTargetInfo);

        tvDisplayHz = new TextView(this);
        tvDisplayHz.setTextSize(12.5f);
        tvDisplayHz.setTextColor(getColor(R.color.text_secondary));
        tvDisplayHz.setPadding(0, dp(4), 0, 0);
        infoCard.addView(tvDisplayHz);

        body.addView(infoCard, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        bindEvents();
        return root;
    }

    private void bindEvents() {
        inputFps.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (updatingUi) {
                    return;
                }
                String txt = s.toString().trim();
                if (txt.isEmpty()) {
                    return;
                }
                try {
                    int val = Integer.parseInt(txt);
                    int clamped = Math.max(ModuleConfig.MIN_FPS, Math.min(ModuleConfig.MAX_FPS, val));
                    config.targetFps = clamped;
                    updatingUi = true;
                    sliderFps.setProgress(clamped - ModuleConfig.MIN_FPS);
                    updatePresetSelection();
                    updatingUi = false;
                    PrefsManager.save(MainActivity.this, config);
                } catch (NumberFormatException ignored) {
                }
            }
        });

        sliderFps.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser || updatingUi) {
                    return;
                }
                int fps = progress + ModuleConfig.MIN_FPS;
                config.targetFps = fps;
                updatingUi = true;
                inputFps.setText(String.valueOf(fps));
                inputFps.setSelection(inputFps.getText().length());
                updatePresetSelection();
                updatingUi = false;
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                PrefsManager.save(MainActivity.this, config);
            }
        });

        cbUnlimited.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (updatingUi) {
                return;
            }
            config.unlimited = isChecked;
            updateFpsControlsEnabled();
            PrefsManager.save(MainActivity.this, config);
        });

        cbAutoStart.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (updatingUi) {
                return;
            }
            config.autoStart = isChecked;
            PrefsManager.save(MainActivity.this, config);
        });
    }

    private void adjustFps(int delta) {
        if (config.unlimited) {
            return;
        }
        int next = Math.max(ModuleConfig.MIN_FPS, Math.min(ModuleConfig.MAX_FPS, config.getClampedFps() + delta));
        config.targetFps = next;
        saveAndSync();
    }

    private void saveAndSync() {
        PrefsManager.save(this, config);
        syncUiFromConfig();
    }

    private void syncUiFromConfig() {
        updatingUi = true;
        int fps = config.getClampedFps();
        inputFps.setText(String.valueOf(fps));
        sliderFps.setProgress(fps - ModuleConfig.MIN_FPS);
        cbUnlimited.setChecked(config.unlimited);
        cbAutoStart.setChecked(config.autoStart);
        updateFpsControlsEnabled();
        updatePresetSelection();
        updatingUi = false;
    }

    private void updatePresetSelection() {
        if (presetButtons == null) {
            return;
        }
        int currentFps = config.getClampedFps();
        for (int i = 0; i < FPS_PRESETS.length; i++) {
            boolean active = !config.unlimited && FPS_PRESETS[i] == currentFps;
            presetButtons[i].setBackgroundResource(active ? R.drawable.bg_btn_primary : R.drawable.bg_btn_secondary);
            presetButtons[i].setTextColor(getColor(active ? R.color.on_accent : R.color.text_primary));
            presetButtons[i].setTypeface(null, active ? Typeface.BOLD : Typeface.NORMAL);
        }
    }

    private void updateFpsControlsEnabled() {
        boolean enabled = !config.unlimited;
        inputFps.setEnabled(enabled);
        sliderFps.setEnabled(enabled);
        btnMinus.setEnabled(enabled);
        btnPlus.setEnabled(enabled);
        float alpha = enabled ? 1.0f : 0.45f;
        inputFps.setAlpha(alpha);
        sliderFps.setAlpha(alpha);
        btnMinus.setAlpha(alpha);
        btnPlus.setAlpha(alpha);
        tvUnlimitedHint.setVisibility(config.unlimited ? View.VISIBLE : View.GONE);
        updatePresetSelection();
    }

    private void refreshStatus() {
        boolean active = PrefsManager.isModuleReady(this);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(6));
        if (active) {
            bg.setColor(getColor(R.color.status_ok_bg));
            bg.setStroke(dp(1), getColor(R.color.status_ok_fg));
            tvStatusBanner.setText("● " + getString(R.string.status_lsposed_active));
            tvStatusBanner.setTextColor(getColor(R.color.status_ok_fg));
        } else {
            bg.setColor(getColor(R.color.status_warn_bg));
            bg.setStroke(dp(1), getColor(R.color.status_warn_fg));
            tvStatusBanner.setText("▲ " + getString(R.string.status_lsposed_inactive));
            tvStatusBanner.setTextColor(getColor(R.color.status_warn_fg));
        }
        tvStatusBanner.setBackground(bg);

        String cnVer = Dialogs.getInstalledVersion(this, ModuleConfig.TARGET_PACKAGE_CN);
        if (cnVer != null) {
            tvTargetInfo.setText(getString(R.string.status_target_installed, ModuleConfig.TARGET_PACKAGE_CN, cnVer));
        } else {
            String gpVer = Dialogs.getInstalledVersion(this, ModuleConfig.TARGET_PACKAGE_GLOBAL);
            if (gpVer != null && config.includeGlobal) {
                tvTargetInfo.setText(getString(R.string.status_target_installed, ModuleConfig.TARGET_PACKAGE_GLOBAL, gpVer));
            } else {
                tvTargetInfo.setText(getString(R.string.status_target_missing, ModuleConfig.TARGET_PACKAGE_CN));
            }
        }

        float maxHz = DisplayModeHelper.getMaxRefreshRate(this);
        tvDisplayHz.setText(String.format(Locale.US, getString(R.string.status_display_hz), maxHz));
    }

    private void showOptionsMenu(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        menu.getMenu().add(0, 1, 0, R.string.menu_settings);
        menu.getMenu().add(0, 2, 1, R.string.menu_status);
        menu.getMenu().add(0, 3, 2, R.string.menu_about);
        menu.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == 1) {
                startActivity(new Intent(this, SettingsActivity.class));
                return true;
            } else if (id == 2) {
                Dialogs.showStatusDialog(this);
                return true;
            } else if (id == 3) {
                Dialogs.showAboutDialog(this);
                return true;
            }
            return false;
        });
        menu.show();
    }

    private void launchEndfield() {
        PrefsManager.save(this, config);
        if (!config.enabled) {
            Toast.makeText(this, R.string.toast_module_disabled, Toast.LENGTH_SHORT).show();
        }
        Intent launch = getPackageManager().getLaunchIntentForPackage(ModuleConfig.TARGET_PACKAGE_CN);
        if (launch == null && config.includeGlobal) {
            launch = getPackageManager().getLaunchIntentForPackage(ModuleConfig.TARGET_PACKAGE_GLOBAL);
        }
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(launch);
        } else {
            Toast.makeText(this, R.string.toast_game_not_installed, Toast.LENGTH_LONG).show();
        }
    }

    private Button createStepButton(String symbol) {
        Button btn = new Button(this);
        btn.setText(symbol);
        btn.setTextSize(16f);
        btn.setTypeface(null, Typeface.BOLD);
        btn.setTextColor(getColor(R.color.text_primary));
        btn.setBackgroundResource(R.drawable.bg_btn_secondary);
        btn.setPadding(0, 0, 0, 0);
        btn.setMinimumHeight(0);
        btn.setMinHeight(0);
        btn.setMinimumWidth(0);
        btn.setMinWidth(0);
        return btn;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
