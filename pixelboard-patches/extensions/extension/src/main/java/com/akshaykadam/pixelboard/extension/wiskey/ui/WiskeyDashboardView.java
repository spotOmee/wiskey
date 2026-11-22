package com.akshaykadam.pixelboard.extension.wiskey.ui;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import com.akshaykadam.pixelboard.extension.wiskey.accessibility.VoiceAccessibilityService;
import com.akshaykadam.pixelboard.extension.wiskey.bubble.WisBubbleService;
import com.akshaykadam.pixelboard.extension.wiskey.haptics.WiskeyHapticFeedback;
import com.akshaykadam.pixelboard.extension.wiskey.theme.WiskeyThemeManager;

/**
 * Dedicated Whisper Settings Screen.
 *
 * Implements exactly the requested 8 controls in order:
 * 1. Bubble ON/OFF switch
 * 2. Display over other apps permission row
 * 3. Accessibility permission row
 * 4. Battery optimisation permission row
 * 5. Opacity slider
 * 6. Size slider
 * 7. Shape slider
 * 8. Physical Keyboard ON/OFF switch + function-key dropdown (F1-F12) + Custom key capture
 *
 * Adheres strictly to Wiskey settings background, typography, and styling.
 * Preserves the existing keyboard baseline completely.
 *
 * Author: MD Hamee Ali (Wiskey Developer)
 */
public final class WiskeyDashboardView extends FrameLayout {

    private static final String TAG = "WiskeyDashboardView";

    private final Activity activity;
    private final View keyExistingContent;
    private final float density;

    private Switch masterBubbleSwitch;
    private View permissionRowsContainer;
    private TextView micStatusLabel;
    private TextView overlayStatusLabel;
    private TextView accessStatusLabel;
    private TextView batteryStatusLabel;

    private SeekBar opacitySeekBar;
    private SeekBar sizeSeekBar;
    private SeekBar shapeSeekBar;

    private Switch physicalSwitch;
    private LinearLayout physicalDropdownContainer;
    private Spinner physicalSpinner;
    private TextView physicalSelectedLabel;

    private final String[] FUNCTION_KEY_OPTIONS = {
            "F1", "F2", "F3", "F4", "F5", "F6", "F7", "F8", "F9", "F10", "F11", "F12", "Custom..."
    };
    private final int[] FUNCTION_KEY_CODES = {
            KeyEvent.KEYCODE_F1, KeyEvent.KEYCODE_F2, KeyEvent.KEYCODE_F3,
            KeyEvent.KEYCODE_F4, KeyEvent.KEYCODE_F5, KeyEvent.KEYCODE_F6,
            KeyEvent.KEYCODE_F7, KeyEvent.KEYCODE_F8, KeyEvent.KEYCODE_F9,
            KeyEvent.KEYCODE_F10, KeyEvent.KEYCODE_F11, KeyEvent.KEYCODE_F12
    };

    public WiskeyDashboardView(Activity activity, View keyExistingContent) {
        super(activity);
        this.activity = activity;
        this.keyExistingContent = keyExistingContent;
        this.density = getResources().getDisplayMetrics().density;

        setBackgroundColor(WiskeyThemeManager.COLOR_CANVAS_OLED);
        setLayoutParams(new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        initViews();
    }

    private int dp(int value) {
        return (int) (value * density);
    }

    private void initViews() {
        ScrollView scrollView = new ScrollView(activity);
        scrollView.setLayoutParams(new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        scrollView.setFillViewport(true);
        scrollView.setClipToPadding(false);

        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(12), dp(16), dp(32));
        content.setLayoutParams(new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN) {
            content.setLayoutTransition(new android.animation.LayoutTransition());
        }

        // 1. Header: WISPER with subtle small muted grey "NEW" label
        content.addView(buildHeader());
        content.addView(buildSpacing(14));

        // 2. Control A: Bubble Switch
        content.addView(buildBubbleSwitchRow());

        // 3. Control B: Permission Rows (Display over other apps, Accessibility, Battery optimisation)
        permissionRowsContainer = buildPermissionRows();
        content.addView(permissionRowsContainer);

        // 4. Control C: Opacity Slider
        content.addView(buildOpacitySlider());
        content.addView(buildSpacing(14));

        // 5. Control D: Size Slider
        content.addView(buildSizeSlider());
        content.addView(buildSpacing(14));

        // 6. Control E: Shape Slider
        content.addView(buildShapeSlider());
        content.addView(buildSpacing(14));

        // 7. Control F: Physical Keyboard Switch & Dropdown & Custom Dialog
        content.addView(buildPhysicalKeyboardSection());

        scrollView.addView(content);
        addView(scrollView);

        // Initial sync of live permission states
        refreshWisStatus();
    }

    private View buildSpacing(int dpVal) {
        View v = new View(activity);
        v.setLayoutParams(new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(dpVal)));
        return v;
    }

    // =========================================================================
    // Header: WISPER + subtle small grey "NEW" badge
    // =========================================================================

    private View buildHeader() {
        LinearLayout headerLayout = new LinearLayout(activity);
        headerLayout.setOrientation(LinearLayout.HORIZONTAL);
        headerLayout.setGravity(Gravity.CENTER_VERTICAL);
        headerLayout.setPadding(0, dp(4), 0, dp(8));

        TextView titleView = new TextView(activity);
        titleView.setText("WISPER");
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f);
        titleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        titleView.setTextColor(WiskeyThemeManager.COLOR_TEXT_PRIMARY);

        TextView newLabel = new TextView(activity);
        newLabel.setText("NEW");
        newLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        newLabel.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        newLabel.setTextColor(0xFF8E8E93); // Subtle small muted grey

        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setColor(0x228E8E93);
        badgeBg.setCornerRadius(dp(4));
        newLabel.setBackground(badgeBg);
        newLabel.setPadding(dp(6), dp(2), dp(6), dp(2));

        LinearLayout.LayoutParams newParams = new LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        newParams.leftMargin = dp(8);
        newLabel.setLayoutParams(newParams);

        headerLayout.addView(titleView);
        headerLayout.addView(newLabel);
        return headerLayout;
    }

    // =========================================================================
    // Control A: Bubble ON/OFF switch
    // =========================================================================

    private View buildBubbleSwitchRow() {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(14), dp(16), dp(14));
        row.setSoundEffectsEnabled(false);

        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        rowParams.bottomMargin = dp(14);
        row.setLayoutParams(rowParams);

        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(14));
        bg.setColor(WiskeyThemeManager.COLOR_SURFACE_VARIANT);
        row.setBackground(bg);

        TextView label = new TextView(activity);
        label.setText("Bubble");
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
        label.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        label.setTextColor(WiskeyThemeManager.COLOR_TEXT_PRIMARY);

        masterBubbleSwitch = new Switch(activity);
        styleSwitch(masterBubbleSwitch);
        boolean isEnabled = WiskeyThemeManager.isBubbleEnabled(activity);
        masterBubbleSwitch.setChecked(isEnabled);

        masterBubbleSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            WiskeyHapticFeedback.selectionTick(activity);
            WiskeyThemeManager.setBubbleEnabled(activity, isChecked);
            updatePermissionRowsVisibility(isChecked, true);
            if (isChecked) {
                // If permissions are ready, start service; otherwise guide user
                if (hasRequiredPermissions()) {
                    startBubbleService();
                } else if (checkOverlayPermission()) {
                    startBubbleService();
                }
            } else {
                stopBubbleService();
            }
            refreshWisStatus();
        });

        row.addView(label, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1.0f));
        row.addView(masterBubbleSwitch, new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        return row;
    }

    // =========================================================================
    // Control B: Permission rows (Microphone, Display over other apps, Accessibility, Battery)
    // =========================================================================

    private View buildPermissionRows() {
        LinearLayout container = new LinearLayout(activity);
        container.setOrientation(LinearLayout.VERTICAL);

        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(14));
        bg.setColor(WiskeyThemeManager.COLOR_SURFACE_VARIANT);
        container.setBackground(bg);

        // 1. Microphone (RECORD_AUDIO)
        View micRow = createPermissionRow(
                "Microphone",
                v -> requestMicrophonePermission(),
                label -> micStatusLabel = label
        );
        container.addView(micRow);
        container.addView(createDivider());

        // 2. Display over other apps
        View overlayRow = createPermissionRow(
                "Display over other apps",
                v -> launchOverlaySettings(),
                label -> overlayStatusLabel = label
        );
        container.addView(overlayRow);
        container.addView(createDivider());

        // 3. Accessibility (Tier 2 Fallback Text Injection)
        View accessRow = createPermissionRow(
                "Accessibility",
                v -> launchAccessibilitySettings(),
                label -> accessStatusLabel = label
        );
        container.addView(accessRow);
        container.addView(createDivider());

        // 4. Battery optimisation
        View batteryRow = createPermissionRow(
                "Battery optimisation",
                v -> launchBatterySettings(),
                label -> batteryStatusLabel = label
        );
        container.addView(batteryRow);

        LinearLayout.LayoutParams permParams = new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        permParams.topMargin = 0;
        permParams.bottomMargin = dp(14);
        container.setLayoutParams(permParams);

        boolean isBubbleOn = WiskeyThemeManager.isBubbleEnabled(activity);
        container.setVisibility(isBubbleOn ? View.VISIBLE : View.GONE);
        container.setAlpha(isBubbleOn ? 1.0f : 0.0f);

        return container;
    }

    private void updatePermissionRowsVisibility(boolean show, boolean animate) {
        if (permissionRowsContainer == null) return;
        if (!animate) {
            permissionRowsContainer.setVisibility(show ? View.VISIBLE : View.GONE);
            permissionRowsContainer.setAlpha(show ? 1f : 0f);
            permissionRowsContainer.setTranslationY(0f);
            return;
        }
        if (show) {
            permissionRowsContainer.setVisibility(View.VISIBLE);
            permissionRowsContainer.setAlpha(0f);
            permissionRowsContainer.setTranslationY(0f);
            permissionRowsContainer.animate()
                    .alpha(1f)
                    .setDuration(220)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator())
                    .setListener(null)
                    .start();
        } else {
            permissionRowsContainer.animate()
                    .alpha(0f)
                    .setDuration(180)
                    .setInterpolator(new android.view.animation.AccelerateInterpolator())
                    .withEndAction(() -> {
                        permissionRowsContainer.setVisibility(View.GONE);
                        permissionRowsContainer.setTranslationY(0f);
                    })
                    .start();
        }
    }

    private View createPermissionRow(String title, OnClickListener onClick, LabelReceiver receiver) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(12), dp(16), dp(12));
        row.setSoundEffectsEnabled(false);
        row.setOnClickListener(v -> {
            WiskeyHapticFeedback.selectionTick(activity);
            onClick.onClick(v);
        });

        TextView titleView = new TextView(activity);
        titleView.setText(title);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        titleView.setTextColor(WiskeyThemeManager.COLOR_TEXT_PRIMARY);

        TextView statusView = new TextView(activity);
        statusView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        statusView.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        statusView.setGravity(Gravity.CENTER);
        statusView.setSoundEffectsEnabled(false);
        statusView.setOnClickListener(v -> {
            WiskeyHapticFeedback.selectionTick(activity);
            onClick.onClick(v);
        });
        receiver.receive(statusView);

        row.addView(titleView, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1.0f));
        row.addView(statusView, new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        return row;
    }

    private View createDivider() {
        View divider = new View(activity);
        divider.setLayoutParams(new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(1)));
        divider.setBackgroundColor(WiskeyThemeManager.COLOR_DIVIDER);
        return divider;
    }

    private interface LabelReceiver {
        void receive(TextView label);
    }

    // =========================================================================
    // Control C: Opacity Continuous Drag Slider
    // =========================================================================

    private View buildOpacitySlider() {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));

        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(14));
        bg.setColor(WiskeyThemeManager.COLOR_SURFACE_VARIANT);
        card.setBackground(bg);

        float currentOpacity = WiskeyThemeManager.getBubbleOpacity(activity);
        final TextView label = new TextView(activity);
        label.setText("Opacity");
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        label.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        label.setTextColor(WiskeyThemeManager.COLOR_TEXT_PRIMARY);

        opacitySeekBar = new SeekBar(activity);
        opacitySeekBar.setMax(75); // 0 to 75 corresponds to 25% to 100%
        int progress = Math.max(0, Math.min(75, Math.round((currentOpacity - 0.25f) * 100)));
        opacitySeekBar.setProgress(progress);
        styleSeekBar(opacitySeekBar);

        opacitySeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                float opacity = 0.25f + (progress / 100.0f);
                if (fromUser) {
                    WiskeyThemeManager.setBubbleOpacity(activity, opacity);
                }
            }
            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                WiskeyHapticFeedback.selectionTick(activity);
            }
        });

        card.addView(label);
        card.addView(buildSpacing(6));
        card.addView(opacitySeekBar);
        return card;
    }

    // =========================================================================
    // Control D: Size Continuous Drag Slider
    // =========================================================================

    private View buildSizeSlider() {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));

        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(14));
        bg.setColor(WiskeyThemeManager.COLOR_SURFACE_VARIANT);
        card.setBackground(bg);

        float currentSize = WiskeyThemeManager.getBubbleSizeDp(activity);
        final TextView label = new TextView(activity);
        label.setText("Size");
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        label.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        label.setTextColor(WiskeyThemeManager.COLOR_TEXT_PRIMARY);

        sizeSeekBar = new SeekBar(activity);
        sizeSeekBar.setMax(32); // 0 to 32 corresponds to 40dp to 72dp
        int progress = Math.max(0, Math.min(32, Math.round(currentSize - 40.0f)));
        sizeSeekBar.setProgress(progress);
        styleSeekBar(sizeSeekBar);

        sizeSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                float sizeDp = 40.0f + progress;
                if (fromUser) {
                    WiskeyThemeManager.setBubbleSizeDp(activity, sizeDp);
                }
            }
            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                WiskeyHapticFeedback.selectionTick(activity);
            }
        });

        card.addView(label);
        card.addView(buildSpacing(6));
        card.addView(sizeSeekBar);
        return card;
    }

    // =========================================================================
    // Control E: Shape Continuous Drag Slider (Square to Round)
    // =========================================================================

    private View buildShapeSlider() {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));

        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(14));
        bg.setColor(WiskeyThemeManager.COLOR_SURFACE_VARIANT);
        card.setBackground(bg);

        int currentRounding = WiskeyThemeManager.getBubbleShapeRounding(activity);
        final TextView label = new TextView(activity);
        label.setText("Shape");
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        label.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        label.setTextColor(WiskeyThemeManager.COLOR_TEXT_PRIMARY);

        shapeSeekBar = new SeekBar(activity);
        shapeSeekBar.setMax(100); // 0% = Square/Squircle, 100% = Full Circle
        shapeSeekBar.setProgress(currentRounding);
        styleSeekBar(shapeSeekBar);

        shapeSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    WiskeyThemeManager.setBubbleShapeRounding(activity, progress);
                }
            }
            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                WiskeyHapticFeedback.selectionTick(activity);
            }
        });

        card.addView(label);
        card.addView(buildSpacing(6));
        card.addView(shapeSeekBar);
        return card;
    }

    private void styleSwitch(Switch switchView) {
        switchView.setSoundEffectsEnabled(false);
        switchView.setShowText(false);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            int[][] states = new int[][]{
                    new int[]{android.R.attr.state_checked},
                    new int[]{}
            };
            int[] thumbColors = new int[]{0xFFFFFFFF, 0xFF8E8E93};
            int[] trackColors = new int[]{0xFF636366, 0xFF3A3A3C};
            switchView.setThumbTintList(new android.content.res.ColorStateList(states, thumbColors));
            switchView.setTrackTintList(new android.content.res.ColorStateList(states, trackColors));
        }
    }

    private void styleSeekBar(SeekBar seekBar) {
        seekBar.setSoundEffectsEnabled(false);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            seekBar.setThumbTintList(android.content.res.ColorStateList.valueOf(0xFFFFFFFF));
            seekBar.setProgressTintList(android.content.res.ColorStateList.valueOf(0xFFFFFFFF));
            seekBar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF3A3A3C));
            seekBar.setSplitTrack(false);
        }
    }

    // =========================================================================
    // Control F: Physical Keyboard Switch & Dropdown & Custom Dialog
    // =========================================================================

    private View buildPhysicalKeyboardSection() {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));

        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(14));
        bg.setColor(WiskeyThemeManager.COLOR_SURFACE_VARIANT);
        card.setBackground(bg);

        // Switch row
        LinearLayout switchRow = new LinearLayout(activity);
        switchRow.setOrientation(LinearLayout.HORIZONTAL);
        switchRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView label = new TextView(activity);
        label.setText("Physical Keyboard");
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        label.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        label.setTextColor(WiskeyThemeManager.COLOR_TEXT_PRIMARY);

        physicalSwitch = new Switch(activity);
        styleSwitch(physicalSwitch);
        boolean isPhysicalOn = WiskeyThemeManager.isPhysicalKeyboardEnabled(activity);
        physicalSwitch.setChecked(isPhysicalOn);

        switchRow.addView(label, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1.0f));
        switchRow.addView(physicalSwitch, new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        card.addView(switchRow);

        // Dropdown container (visible only when Physical Keyboard is ON)
        physicalDropdownContainer = new LinearLayout(activity);
        physicalDropdownContainer.setOrientation(LinearLayout.VERTICAL);
        physicalDropdownContainer.setPadding(0, dp(12), 0, 0);
        physicalDropdownContainer.setVisibility(isPhysicalOn ? View.VISIBLE : View.GONE);

        physicalSpinner = new Spinner(activity);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                activity, android.R.layout.simple_spinner_dropdown_item, FUNCTION_KEY_OPTIONS);
        physicalSpinner.setAdapter(adapter);

        // Set initial selection
        String savedLabel = WiskeyThemeManager.getShortcutPttLabel(activity);
        int initialPos = 7; // default F8
        for (int i = 0; i < FUNCTION_KEY_OPTIONS.length - 1; i++) {
            if (FUNCTION_KEY_OPTIONS[i].equalsIgnoreCase(savedLabel)) {
                initialPos = i;
                break;
            }
        }
        if (savedLabel != null && !savedLabel.startsWith("F") && !savedLabel.equalsIgnoreCase("Custom...")) {
            initialPos = FUNCTION_KEY_OPTIONS.length - 1; // Custom
        }
        physicalSpinner.setSelection(initialPos);

        physicalSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (position == FUNCTION_KEY_OPTIONS.length - 1) {
                    // Custom option selected
                    showCustomKeyCaptureDialog();
                } else {
                    int keyCode = FUNCTION_KEY_CODES[position];
                    String keyName = FUNCTION_KEY_OPTIONS[position];
                    WiskeyThemeManager.setShortcutPttKey(activity, keyCode);
                    WiskeyThemeManager.setShortcutPttModifiers(activity, 0);
                    WiskeyThemeManager.setShortcutPttLabel(activity, keyName);
                    updatePhysicalSelectedLabel(keyName);
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        physicalDropdownContainer.addView(physicalSpinner);
        card.addView(physicalDropdownContainer);

        physicalSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            WiskeyHapticFeedback.selectionTick(activity);
            WiskeyThemeManager.setPhysicalKeyboardEnabled(activity, isChecked);
            physicalDropdownContainer.setVisibility(isChecked ? View.VISIBLE : View.GONE);
            VoiceAccessibilityService.refreshKeyFiltering();
        });

        return card;
    }

    private void updatePhysicalSelectedLabel(String label) {
        if (physicalSelectedLabel != null) {
            physicalSelectedLabel.setText("Current: " + (label != null ? label : "F8"));
        }
    }

    private void showCustomKeyCaptureDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(activity);
        builder.setTitle("Capture Shortcut Key");

        LinearLayout dialogContent = new LinearLayout(activity);
        dialogContent.setOrientation(LinearLayout.VERTICAL);
        dialogContent.setPadding(dp(20), dp(16), dp(20), dp(16));
        dialogContent.setBackgroundColor(0xFF1C1C1E);

        TextView instruction = new TextView(activity);
        instruction.setText("Press any supported key or key combination on your physical keyboard...");
        instruction.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        instruction.setTextColor(0xFF8E8E93); // Dull grey

        final TextView capturedView = new TextView(activity);
        capturedView.setText("Waiting for key press...");
        capturedView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        capturedView.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        capturedView.setTextColor(0xFFFFFFFF); // White
        capturedView.setPadding(0, dp(12), 0, dp(12));

        dialogContent.addView(instruction);
        dialogContent.addView(capturedView);
        builder.setView(dialogContent);

        final int[] capturedCode = new int[]{-1};
        final int[] capturedMods = new int[]{0};
        final String[] capturedLabel = new String[]{""};

        builder.setPositiveButton("Save", (dialog, which) -> {
            if (capturedCode[0] > 0) {
                WiskeyThemeManager.setShortcutPttKey(activity, capturedCode[0]);
                WiskeyThemeManager.setShortcutPttModifiers(activity, capturedMods[0]);
                WiskeyThemeManager.setShortcutPttLabel(activity, capturedLabel[0]);
                updatePhysicalSelectedLabel(capturedLabel[0]);
                Toast.makeText(activity, "Shortcut saved: " + capturedLabel[0], Toast.LENGTH_SHORT).show();
            }
        });

        builder.setNegativeButton("Cancel", (dialog, which) -> {
            // Revert spinner to previous saved key
            String saved = WiskeyThemeManager.getShortcutPttLabel(activity);
            int pos = 7;
            for (int i = 0; i < FUNCTION_KEY_OPTIONS.length - 1; i++) {
                if (FUNCTION_KEY_OPTIONS[i].equalsIgnoreCase(saved)) {
                    pos = i;
                    break;
                }
            }
            physicalSpinner.setSelection(pos);
        });

        AlertDialog dialog = builder.create();
        dialog.setOnShowListener(d -> {
            if (dialog.getWindow() != null) {
                dialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0xFF1C1C1E));
            }
            android.widget.Button posBtn = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            if (posBtn != null) {
                posBtn.setTextColor(0xFFFFFFFF);
                posBtn.setSoundEffectsEnabled(false);
            }
            android.widget.Button negBtn = dialog.getButton(AlertDialog.BUTTON_NEGATIVE);
            if (negBtn != null) {
                negBtn.setTextColor(0xFFFFFFFF);
                negBtn.setSoundEffectsEnabled(false);
            }
        });

        dialog.setOnKeyListener((dialogInterface, keyCode, event) -> {
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                // Ignore system keys (Back, Home, Power, Volume)
                if (keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_HOME ||
                    keyCode == KeyEvent.KEYCODE_POWER || keyCode == KeyEvent.KEYCODE_VOLUME_UP ||
                    keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
                    return false;
                }
                int modifiers = event.getModifiers();
                StringBuilder sb = new StringBuilder();
                if ((modifiers & KeyEvent.META_CTRL_ON) != 0 || event.isCtrlPressed()) sb.append("Ctrl + ");
                if ((modifiers & KeyEvent.META_ALT_ON) != 0 || event.isAltPressed()) sb.append("Alt + ");
                if ((modifiers & KeyEvent.META_SHIFT_ON) != 0 || event.isShiftPressed()) sb.append("Shift + ");
                if ((modifiers & KeyEvent.META_META_ON) != 0 || event.isMetaPressed()) sb.append("Meta + ");

                String keyName = KeyEvent.keyCodeToString(keyCode).replace("KEYCODE_", "");
                sb.append(keyName);

                capturedCode[0] = keyCode;
                capturedMods[0] = modifiers;
                capturedLabel[0] = sb.toString();

                capturedView.setText("Captured: " + sb.toString());
                WiskeyHapticFeedback.selectionTick(activity);
                return true;
            }
            return false;
        });

        dialog.show();
    }

    // =========================================================================
    // Permission Verification & Intent Launchers
    // =========================================================================

    public void refreshWisStatus() {
        boolean overlayGranted = checkOverlayPermission();
        boolean micGranted = checkAudioPermission();
        boolean accessEnabled = checkAccessibilityPermission();
        boolean batteryExempt = checkBatteryOptimisation();

        updateStatusLabel(overlayStatusLabel, overlayGranted, "Granted", "Set up");
        updateStatusLabel(micStatusLabel, micGranted, "Granted", "Set up");
        updateStatusLabel(accessStatusLabel, accessEnabled, "Enabled", "Set up");
        updateStatusLabel(batteryStatusLabel, batteryExempt, "Unrestricted", "Optimised");

        boolean bubblePrefOn = WiskeyThemeManager.isBubbleEnabled(activity);
        if (masterBubbleSwitch != null) {
            masterBubbleSwitch.setChecked(bubblePrefOn);
        }

        // Arm or stop service based on live permissions and preference (Non-blocking accessibility)
        if (bubblePrefOn) {
            if (overlayGranted) {
                if (!WisBubbleService.isRunning()) {
                    startBubbleService();
                }
            } else {
                if (WisBubbleService.isRunning()) {
                    stopBubbleService();
                }
            }
        } else {
            if (WisBubbleService.isRunning()) {
                stopBubbleService();
            }
        }
    }

    private void updateStatusLabel(TextView label, boolean isSatisfied, String trueText, String falseText) {
        if (label == null) return;
        if (isSatisfied) {
            label.setText(trueText);
            label.setTextColor(0xFF8E8E93); // Muted grey for granted status
            label.setBackground(null);
            label.setPadding(dp(4), dp(4), dp(4), dp(4));
        } else {
            // Replace yellow status text (Set up / Optimised) with clean "Get" button
            label.setText("Get");
            label.setTextColor(0xFFFFFFFF); // Clean white text
            GradientDrawable btnBg = new GradientDrawable();
            btnBg.setColor(0xFF2C2C2E); // Dark surface matching native controls
            btnBg.setCornerRadius(dp(14));
            label.setBackground(btnBg);
            label.setPadding(dp(14), dp(5), dp(14), dp(5));
        }
    }

    private boolean checkAudioPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            return activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    private void requestMicrophonePermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (!checkAudioPermission()) {
                activity.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 2001);
                return;
            }
        }
        WiskeyHapticFeedback.confirmation(activity);
        Toast.makeText(activity, "Microphone permission is already granted", Toast.LENGTH_SHORT).show();
    }

    private boolean checkOverlayPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            return Settings.canDrawOverlays(activity);
        }
        return true;
    }

    private boolean checkAccessibilityPermission() {
        if (VoiceAccessibilityService.isServiceConnected()) {
            return true;
        }
        try {
            String enabledServices = Settings.Secure.getString(
                    activity.getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (enabledServices != null && enabledServices.contains(activity.getPackageName())) {
                return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private boolean checkBatteryOptimisation() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                PowerManager pm = (PowerManager) activity.getSystemService(Context.POWER_SERVICE);
                if (pm != null) {
                    return pm.isIgnoringBatteryOptimizations(activity.getPackageName());
                }
            } catch (Throwable ignored) {}
        }
        return true;
    }

    private boolean hasRequiredPermissions() {
        return checkOverlayPermission() && checkAudioPermission();
    }

    private void launchOverlaySettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                Intent intent = new Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + activity.getPackageName()));
                activity.startActivity(intent);
            } catch (Throwable t) {
                Log.w(TAG, "Fallback to generic overlay intent", t);
                Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION);
                activity.startActivity(intent);
            }
        }
    }

    private void launchAccessibilitySettings() {
        try {
            Intent intent = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
            activity.startActivity(intent);
        } catch (Throwable t) {
            Log.e(TAG, "Failed to launch accessibility settings", t);
        }
    }

    private void launchBatterySettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                Intent intent = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
                intent.setData(Uri.parse("package:" + activity.getPackageName()));
                activity.startActivity(intent);
            } catch (Throwable t) {
                try {
                    Intent intent = new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS);
                    activity.startActivity(intent);
                } catch (Throwable t2) {
                    Log.e(TAG, "Failed to launch battery settings", t2);
                }
            }
        }
    }

    private void startBubbleService() {
        try {
            WisBubbleService.setBubbleVisible(true);
            Intent intent = new Intent(activity, WisBubbleService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                activity.startForegroundService(intent);
            } else {
                activity.startService(intent);
            }
        } catch (Throwable t) {
            Log.e(TAG, "Failed to start WisBubbleService", t);
        }
    }

    private void stopBubbleService() {
        try {
            WisBubbleService.setBubbleVisible(false);
            Intent intent = new Intent(activity, WisBubbleService.class);
            activity.stopService(intent);
        } catch (Throwable t) {
            Log.e(TAG, "Failed to stop WisBubbleService", t);
        }
    }

    // Compatibility stubs for callers / tests
    public void selectTab(int index) {}
    public View getWisScrollView() { return this; }
}
