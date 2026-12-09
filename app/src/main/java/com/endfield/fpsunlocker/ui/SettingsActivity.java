package com.endfield.fpsunlocker.ui;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import com.endfield.fpsunlocker.R;
import com.endfield.fpsunlocker.config.ModuleConfig;
import com.endfield.fpsunlocker.config.PrefsManager;

import java.util.List;
import java.util.Locale;

/**
 * Settings UI modeled after github.com/34736384/petitplanet-fps-unlock SettingsForm:
 * Bold "All settings will be saved automatically" banner + 3-tab panel (General / Hook Options / Advanced).
 */
public final class SettingsActivity extends Activity {
    private ModuleConfig config;
    private boolean updatingUi = false;

    private Button[] tabButtons;
    private View[] tabPanels;
    private int currentTab = 0;

    private CheckBox cbEnabled;
    private CheckBox cbPowerSave;
    private CheckBox cbDisableVsync;
    private Spinner spinnerDisplayMode;
    private List<DisplayModeHelper.ModeItem> displayModes;

    private EditText inputDelaySec;
    private CheckBox cbModOpcode;
    private EditText inputPollMs;
    private CheckBox cbLockWindowRefresh;
    private CheckBox cbCustomScale;
    private EditText inputScale;

    private CheckBox cbIncludeGlobal;
    private CheckBox cbVerboseLog;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        config = PrefsManager.load(this);
        displayModes = DisplayModeHelper.buildModeItems(this);
        setContentView(buildContentView());
        syncUiFromConfig();
        selectTab(0);
    }

    private View buildContentView() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(getColor(R.color.bg_window));

        root.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(0, insets.getSystemWindowInsetTop(), 0, insets.getSystemWindowInsetBottom());
            return insets;
        });

        // Header bar
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(12), dp(12), dp(16), dp(12));
        topBar.setBackgroundColor(getColor(R.color.bg_surface));

        Button btnBack = new Button(this);
        btnBack.setText("←");
        btnBack.setTextSize(18f);
        btnBack.setTextColor(getColor(R.color.text_primary));
        btnBack.setBackgroundResource(R.drawable.bg_btn_secondary);
        btnBack.setPadding(dp(10), dp(4), dp(10), dp(4));
        btnBack.setMinimumWidth(0);
        btnBack.setMinWidth(0);
        btnBack.setMinimumHeight(0);
        btnBack.setMinHeight(0);
        btnBack.setOnClickListener(v -> finish());
        topBar.addView(btnBack);

        TextView tvTitle = new TextView(this);
        tvTitle.setText(R.string.settings_title);
        tvTitle.setTextSize(18f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setTextColor(getColor(R.color.text_primary));
        tvTitle.setPadding(dp(12), 0, 0, 0);
        topBar.addView(tvTitle);

        root.addView(topBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        View topDiv = new View(this);
        topDiv.setBackgroundColor(getColor(R.color.border_subtle));
        root.addView(topDiv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(dp(16), dp(12), dp(16), dp(16));

        // Bold auto-save header (exact petitplanet-fps-unlock LabelAutoSave)
        TextView tvAutoSave = new TextView(this);
        tvAutoSave.setText(R.string.label_auto_save);
        tvAutoSave.setTextSize(13.5f);
        tvAutoSave.setTypeface(null, Typeface.BOLD);
        tvAutoSave.setTextColor(getColor(R.color.text_primary));
        tvAutoSave.setPadding(dp(2), 0, 0, dp(10));
        container.addView(tvAutoSave);

        // 3-Tab strip
        LinearLayout tabBar = new LinearLayout(this);
        tabBar.setOrientation(LinearLayout.HORIZONTAL);
        int[] tabLabels = {R.string.tab_general, R.string.tab_hook, R.string.tab_advanced};
        tabButtons = new Button[3];
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            Button tab = new Button(this);
            tab.setText(tabLabels[i]);
            tab.setAllCaps(false);
            tab.setTextSize(13.5f);
            tab.setPadding(dp(6), dp(8), dp(6), dp(8));
            tab.setMinimumHeight(0);
            tab.setMinHeight(0);
            tab.setOnClickListener(v -> selectTab(idx));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) {
                lp.setMarginStart(dp(6));
            }
            tabBar.addView(tab, lp);
            tabButtons[i] = tab;
        }
        LinearLayout.LayoutParams tabBarLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tabBarLp.bottomMargin = dp(12);
        container.addView(tabBar, tabBarLp);

        // Tab content card inside ScrollView
        ScrollView scroll = new ScrollView(this);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_card);
        card.setPadding(dp(16), dp(14), dp(16), dp(16));

        View generalPanel = buildGeneralTab();
        View hookPanel = buildHookTab();
        View advancedPanel = buildAdvancedTab();
        tabPanels = new View[] {generalPanel, hookPanel, advancedPanel};

        card.addView(generalPanel);
        card.addView(hookPanel);
        card.addView(advancedPanel);

        scroll.addView(card);
        container.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(container, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        return root;
    }

    private View buildGeneralTab() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);

        cbEnabled = addCheckWithDesc(panel, R.string.cb_enable_module, R.string.desc_enable_module, checked -> {
            config.enabled = checked;
            PrefsManager.save(this, config);
        });

        cbPowerSave = addCheckWithDesc(panel, R.string.cb_power_save, R.string.desc_power_save, checked -> {
            config.powerSave = checked;
            PrefsManager.save(this, config);
        });

        cbDisableVsync = addCheckWithDesc(panel, R.string.cb_disable_vsync, R.string.desc_disable_vsync, checked -> {
            config.disableVsync = checked;
            PrefsManager.save(this, config);
        });

        addSectionDivider(panel);

        TextView lblDisplay = new TextView(this);
        lblDisplay.setText(R.string.label_display_mode);
        lblDisplay.setTextSize(14f);
        lblDisplay.setTypeface(null, Typeface.BOLD);
        lblDisplay.setTextColor(getColor(R.color.text_primary));
        panel.addView(lblDisplay);

        spinnerDisplayMode = new Spinner(this);
        ArrayAdapter<DisplayModeHelper.ModeItem> adapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, displayModes);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerDisplayMode.setAdapter(adapter);
        spinnerDisplayMode.setBackgroundResource(R.drawable.bg_input);
        spinnerDisplayMode.setPadding(dp(8), dp(6), dp(8), dp(6));
        spinnerDisplayMode.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (updatingUi || position < 0 || position >= displayModes.size()) {
                    return;
                }
                config.displayModeId = displayModes.get(position).modeId;
                PrefsManager.save(SettingsActivity.this, config);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
        LinearLayout.LayoutParams spinLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        spinLp.topMargin = dp(6);
        panel.addView(spinnerDisplayMode, spinLp);

        addDescription(panel, R.string.desc_display_mode);

        return panel;
    }

    private View buildHookTab() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);

        // Injection delay
        inputDelaySec = addLabeledNumberInput(
                panel,
                R.string.label_delay_sec,
                R.string.desc_delay_sec,
                InputType.TYPE_CLASS_NUMBER,
                text -> {
                    try {
                        config.delaySec = Math.max(0, Math.min(120, Integer.parseInt(text)));
                        PrefsManager.save(this, config);
                    } catch (NumberFormatException ignored) {
                    }
                });

        addSectionDivider(panel);

        cbModOpcode = addCheckWithDesc(panel, R.string.cb_mod_opcode, R.string.desc_mod_opcode, checked -> {
            config.modOpcode = checked;
            PrefsManager.save(this, config);
        });

        inputPollMs = addLabeledNumberInput(
                panel,
                R.string.label_poll_interval,
                R.string.desc_poll_interval,
                InputType.TYPE_CLASS_NUMBER,
                text -> {
                    try {
                        config.pollIntervalMs = Math.max(200, Math.min(10000, Integer.parseInt(text)));
                        PrefsManager.save(this, config);
                    } catch (NumberFormatException ignored) {
                    }
                });

        addSectionDivider(panel);

        cbLockWindowRefresh = addCheckWithDesc(panel, R.string.cb_lock_window_refresh, R.string.desc_lock_window_refresh, checked -> {
            config.lockWindowRefresh = checked;
            PrefsManager.save(this, config);
        });

        addSectionDivider(panel);

        cbCustomScale = addCheckWithDesc(panel, R.string.cb_custom_scale, R.string.desc_custom_scale, checked -> {
            config.customScaleEnabled = checked;
            inputScale.setEnabled(checked);
            inputScale.setAlpha(checked ? 1.0f : 0.45f);
            PrefsManager.save(this, config);
        });

        inputScale = addLabeledNumberInput(
                panel,
                R.string.label_scale_factor,
                0,
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL,
                text -> {
                    try {
                        float val = Float.parseFloat(text);
                        if (val >= 0.5f && val <= 2.0f) {
                            config.scale = val;
                            PrefsManager.save(this, config);
                        }
                    } catch (NumberFormatException ignored) {
                    }
                });

        return panel;
    }

    private View buildAdvancedTab() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);

        TextView lblTarget = new TextView(this);
        lblTarget.setText(R.string.label_target_pkg);
        lblTarget.setTextSize(14f);
        lblTarget.setTypeface(null, Typeface.BOLD);
        lblTarget.setTextColor(getColor(R.color.text_primary));
        panel.addView(lblTarget);

        TextView tvPkg = new TextView(this);
        tvPkg.setText(ModuleConfig.TARGET_PACKAGE_CN);
        tvPkg.setTextSize(13.5f);
        tvPkg.setTypeface(Typeface.MONOSPACE);
        tvPkg.setTextColor(getColor(R.color.text_primary));
        tvPkg.setBackgroundResource(R.drawable.bg_input);
        tvPkg.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams pkgLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pkgLp.topMargin = dp(6);
        pkgLp.bottomMargin = dp(12);
        panel.addView(tvPkg, pkgLp);

        cbIncludeGlobal = addCheckWithDesc(panel, R.string.cb_include_global, 0, checked -> {
            config.includeGlobal = checked;
            PrefsManager.save(this, config);
        });

        cbVerboseLog = addCheckWithDesc(panel, R.string.cb_verbose_log, R.string.desc_verbose_log, checked -> {
            config.verboseLog = checked;
            PrefsManager.save(this, config);
        });

        addSectionDivider(panel);

        Button btnReset = new Button(this);
        btnReset.setText(R.string.btn_reset_defaults);
        btnReset.setAllCaps(false);
        btnReset.setTextSize(14f);
        btnReset.setTextColor(getColor(R.color.text_primary));
        btnReset.setBackgroundResource(R.drawable.bg_btn_secondary);
        btnReset.setPadding(dp(14), dp(10), dp(14), dp(10));
        btnReset.setOnClickListener(v -> {
            PrefsManager.resetDefaults(this);
            config = PrefsManager.load(this);
            syncUiFromConfig();
            Toast.makeText(this, R.string.toast_reset_done, Toast.LENGTH_SHORT).show();
        });
        LinearLayout.LayoutParams resetLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        resetLp.topMargin = dp(4);
        panel.addView(btnReset, resetLp);

        return panel;
    }

    private void selectTab(int index) {
        currentTab = index;
        for (int i = 0; i < 3; i++) {
            boolean selected = (i == index);
            tabPanels[i].setVisibility(selected ? View.VISIBLE : View.GONE);
            tabButtons[i].setBackgroundResource(selected ? R.drawable.bg_btn_primary : R.drawable.bg_btn_secondary);
            tabButtons[i].setTextColor(getColor(selected ? R.color.on_accent : R.color.text_primary));
            tabButtons[i].setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
        }
    }

    private void syncUiFromConfig() {
        updatingUi = true;
        cbEnabled.setChecked(config.enabled);
        cbPowerSave.setChecked(config.powerSave);
        cbDisableVsync.setChecked(config.disableVsync);

        int modePos = 0;
        for (int i = 0; i < displayModes.size(); i++) {
            if (displayModes.get(i).modeId == config.displayModeId) {
                modePos = i;
                break;
            }
        }
        spinnerDisplayMode.setSelection(modePos);

        inputDelaySec.setText(String.valueOf(config.getClampedDelay()));
        cbModOpcode.setChecked(config.modOpcode);
        inputPollMs.setText(String.valueOf(config.getClampedPollIntervalMs()));
        cbLockWindowRefresh.setChecked(config.lockWindowRefresh);
        cbCustomScale.setChecked(config.customScaleEnabled);
        inputScale.setText(String.format(Locale.US, "%.2f", config.scale));
        inputScale.setEnabled(config.customScaleEnabled);
        inputScale.setAlpha(config.customScaleEnabled ? 1.0f : 0.45f);

        cbIncludeGlobal.setChecked(config.includeGlobal);
        cbVerboseLog.setChecked(config.verboseLog);
        updatingUi = false;
    }

    private interface BoolConsumer {
        void accept(boolean value);
    }

    private interface TextConsumer {
        void accept(String value);
    }

    private CheckBox addCheckWithDesc(LinearLayout parent, int titleRes, int descRes, BoolConsumer onChange) {
        CheckBox cb = new CheckBox(this);
        cb.setText(titleRes);
        cb.setTextSize(14.5f);
        cb.setTextColor(getColor(R.color.text_primary));
        cb.setOnCheckedChangeListener((btn, checked) -> {
            if (!updatingUi) {
                onChange.accept(checked);
            }
        });
        parent.addView(cb);
        if (descRes != 0) {
            addDescription(parent, descRes);
        } else {
            View spacer = new View(this);
            parent.addView(spacer, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(8)));
        }
        return cb;
    }

    private EditText addLabeledNumberInput(
            LinearLayout parent,
            int labelRes,
            int descRes,
            int inputType,
            TextConsumer onChange) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        TextView label = new TextView(this);
        label.setText(labelRes);
        label.setTextSize(14f);
        label.setTextColor(getColor(R.color.text_primary));
        row.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        EditText edit = new EditText(this);
        edit.setInputType(inputType);
        edit.setSingleLine(true);
        edit.setGravity(Gravity.CENTER);
        edit.setTextSize(14f);
        edit.setTextColor(getColor(R.color.text_primary));
        edit.setBackgroundResource(R.drawable.bg_input);
        edit.setPadding(dp(10), dp(6), dp(10), dp(6));
        edit.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (!updatingUi) {
                    String txt = s.toString().trim();
                    if (!txt.isEmpty()) {
                        onChange.accept(txt);
                    }
                }
            }
        });
        row.addView(edit, new LinearLayout.LayoutParams(dp(96), dp(36)));
        parent.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        if (descRes != 0) {
            addDescription(parent, descRes);
        }
        return edit;
    }

    private void addDescription(LinearLayout parent, int descRes) {
        TextView tv = new TextView(this);
        tv.setText(descRes);
        tv.setTextSize(12f);
        tv.setTextColor(getColor(R.color.text_secondary));
        tv.setPadding(dp(4), dp(4), dp(4), dp(10));
        parent.addView(tv);
    }

    private void addSectionDivider(LinearLayout parent) {
        View div = new View(this);
        div.setBackgroundColor(getColor(R.color.border_subtle));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        lp.topMargin = dp(4);
        lp.bottomMargin = dp(12);
        parent.addView(div, lp);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
