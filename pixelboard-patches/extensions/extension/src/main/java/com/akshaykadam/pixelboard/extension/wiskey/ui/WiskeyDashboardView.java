package com.akshaykadam.pixelboard.extension.wiskey.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.ShapeDrawable;
import android.graphics.drawable.shapes.OvalShape;
import android.graphics.drawable.shapes.RoundRectShape;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import com.akshaykadam.pixelboard.extension.wiskey.accessibility.VoiceAccessibilityService;
import com.akshaykadam.pixelboard.extension.wiskey.bubble.WisBubbleService;
import com.akshaykadam.pixelboard.extension.wiskey.haptics.WiskeyHapticFeedback;
import com.akshaykadam.pixelboard.extension.wiskey.theme.WiskeyHybridColorPickerView;
import com.akshaykadam.pixelboard.extension.wiskey.theme.WiskeyThemeManager;

/**
 * Unified WIS | KEY master control dashboard.
 *
 * Implements Apple HIG standards:
 * - Restrained Apple-grade tactile haptics on switches, detents, and sliders.
 * - Top-center [ WIS | KEY ] segmented selector with smooth navigation.
 * - Live real-time preview of the floating WIS bubble with continuous sizing, opacity,
 *   solid or optional gradient appearance.
 * - Physical keyboard shortcut management and tablet modifier controls.
 * - Non-destructive coexistence: KEY keyboard settings and voice preferences are 100% preserved.
 *
 * Developer: MD Hamee Ali
 * Foundation: PixelBoard (Akshay Kadam) & Google Gboard
 */
public final class WiskeyDashboardView extends FrameLayout {

    private final Activity activity;
    private final View keyExistingContent;
    private final float density;

    private LinearLayout segmentedContainer;
    private TextView wisTabButton;
    private TextView keyTabButton;
    private FrameLayout pagesContainer;
    private ScrollView wisScrollView;
    private FrameLayout keyContainer;

    private View bubbleLivePreview;
    private TextView bubbleStatusLabel;
    private Switch masterBubbleSwitch;

    // Readiness status labels
    private TextView overlayStatusLabel;
    private TextView accessStatusLabel;
    private TextView audioStatusLabel;
    private TextView batteryStatusLabel;

    // Appearance dynamic labels
    private TextView sizeValueLabel;
    private TextView opacityValueLabel;
    private LinearLayout gradientOptionsContainer;
    private LinearLayout physicalOptionsContainer;
    private TextView physicalStatusBadge;

    // Latched modifier keys for hardware strip
    private boolean latchCtrl = false;
    private boolean latchAlt = false;
    private boolean latchWin = false;
    private boolean latchSpace = false;
    private boolean latchCaps = false;
    private boolean latchCustom = false;
    private final TextView[] modifierButtons = new TextView[7];

    private int activeTab = 0; // 0 = WIS, 1 = KEY
    private float touchStartX = 0f;
    private float touchStartY = 0f;
    private boolean isSwiping = false;
    private final int touchSlop;

    public WiskeyDashboardView(Activity activity, View keyExistingContent) {
        super(activity);
        this.activity = activity;
        this.keyExistingContent = keyExistingContent;
        this.density = getResources().getDisplayMetrics().density;
        this.touchSlop = ViewConfiguration.get(activity).getScaledTouchSlop();

        setBackgroundColor(WiskeyThemeManager.COLOR_CANVAS_OLED);
        setLayoutParams(new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        initViews();
    }

    private int dp(int value) {
        return (int) (value * density);
    }

    private void initViews() {
        LinearLayout mainLayout = new LinearLayout(activity);
        mainLayout.setOrientation(LinearLayout.VERTICAL);
        mainLayout.setLayoutParams(new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        // Fixed Top Segmented Switcher: [ WIS | KEY ]
        mainLayout.addView(buildTopSegmentedSwitcher());

        // Pages Container
        pagesContainer = new FrameLayout(activity);
        pagesContainer.setLayoutParams(new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, 0, 1.0f));

        // Page 0: WIS Voice System Dashboard
        wisScrollView = buildWisDashboard();
        pagesContainer.addView(wisScrollView);

        // Page 1: KEY Keyboard System Dashboard
        keyContainer = buildKeyDashboard();
        keyContainer.setVisibility(GONE);
        pagesContainer.addView(keyContainer);

        mainLayout.addView(pagesContainer);
        addView(mainLayout);
    }

    private View buildTopSegmentedSwitcher() {
        FrameLayout barWrapper = new FrameLayout(activity);
        barWrapper.setLayoutParams(new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, dp(48)));
        barWrapper.setPadding(dp(16), dp(6), dp(16), dp(6));

        segmentedContainer = new LinearLayout(activity);
        segmentedContainer.setOrientation(LinearLayout.HORIZONTAL);
        segmentedContainer.setGravity(Gravity.CENTER);

        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dp(20));
        bg.setColor(WiskeyThemeManager.COLOR_SURFACE_VARIANT);
        segmentedContainer.setBackground(bg);
        segmentedContainer.setPadding(dp(3), dp(3), dp(3), dp(3));

        FrameLayout.LayoutParams segParams = new FrameLayout.LayoutParams(
                dp(180), dp(36), Gravity.CENTER);
        segmentedContainer.setLayoutParams(segParams);

        wisTabButton = createSegmentButton("WIS", true, () -> selectTab(0));
        keyTabButton = createSegmentButton("KEY", false, () -> selectTab(1));

        segmentedContainer.addView(wisTabButton, new LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1.0f));
        segmentedContainer.addView(keyTabButton, new LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1.0f));

        barWrapper.addView(segmentedContainer);
        return barWrapper;
    }

    private TextView createSegmentButton(String label, boolean isSelected, Runnable onClick) {
        TextView btn = new TextView(activity);
        btn.setText(label);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        btn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        btn.setGravity(Gravity.CENTER);

        updateSegmentButtonStyle(btn, isSelected);

        btn.setOnClickListener(v -> {
            WiskeyHapticFeedback.selectionTick(activity);
            onClick.run();
        });

        return btn;
    }

    private void updateSegmentButtonStyle(TextView btn, boolean isSelected) {
        if (isSelected) {
            GradientDrawable selBg = new GradientDrawable();
            selBg.setShape(GradientDrawable.RECTANGLE);
            selBg.setCornerRadius(dp(17));
            selBg.setColor(Color.WHITE);
            btn.setBackground(selBg);
            btn.setTextColor(Color.BLACK);
        } else {
            btn.setBackground(null);
            btn.setTextColor(WiskeyThemeManager.COLOR_TEXT_MUTED);
        }
    }

    public void selectTab(int tabIndex) {
        if (activeTab == tabIndex) return;
        activeTab = tabIndex;

        updateSegmentButtonStyle(wisTabButton, activeTab == 0);
        updateSegmentButtonStyle(keyTabButton, activeTab == 1);

        if (activeTab == 0) {
            wisScrollView.setVisibility(VISIBLE);
            keyContainer.setVisibility(GONE);
            refreshWisStatus();
        } else {
            wisScrollView.setVisibility(GONE);
            keyContainer.setVisibility(VISIBLE);
        }
    }

    // ==========================================
    // WIS Dashboard (Voice Control Center)
    // ==========================================

    private ScrollView buildWisDashboard() {
        ScrollView scrollView = new ScrollView(activity);
        scrollView.setClipToPadding(false);
        scrollView.setFillViewport(true);
        scrollView.setPadding(dp(16), dp(8), dp(16), dp(32));

        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setLayoutParams(new ViewGroup.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        // 1. Live Bubble Preview Hero Card
        content.addView(buildLivePreviewCard());

        // 2. Master Voice Toggle Card
        content.addView(buildWisMasterCard());

        // 3. System Permissions & Readiness Card
        content.addView(buildWisPermissionsCard());

        // 4. Live Bubble Appearance Controls (Size, Opacity, Color, Gradient, Shape)
        content.addView(buildWisAppearanceCard());

        // 5. Physical Keyboard Mode & Voice Shortcuts (Tablet Users)
        content.addView(buildWisPhysicalKeyboardCard());

        // 6. Terminal Protection Suite
        content.addView(buildWisTerminalCard());

        // 7. Tactile Haptics Card
        content.addView(buildWisHapticsCard());

        scrollView.addView(content);
        return scrollView;
    }

    private View buildLivePreviewCard() {
        LinearLayout card = createOledCard();
        card.setGravity(Gravity.CENTER);
        card.setPadding(dp(20), dp(20), dp(20), dp(20));

        bubbleLivePreview = new View(activity);
        card.addView(bubbleLivePreview);

        bubbleStatusLabel = new TextView(activity);
        bubbleStatusLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        bubbleStatusLabel.setGravity(Gravity.CENTER);
        bubbleStatusLabel.setPadding(0, dp(12), 0, 0);
        card.addView(bubbleStatusLabel);

        updateBubbleLivePreview();
        return card;
    }

    private void updateBubbleLivePreview() {
        if (bubbleLivePreview == null) return;
        float sizeDp = WiskeyThemeManager.getBubbleSizeDp(activity);
        int sizePx = dp((int) sizeDp);
        int color = WiskeyThemeManager.getBubbleColor(activity);
        float opacity = WiskeyThemeManager.getBubbleOpacity(activity);
        boolean isGradient = WiskeyThemeManager.isBubbleGradientEnabled(activity);

        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);

        if (isGradient) {
            int endColor = WiskeyThemeManager.getBubbleGradientEndColor(activity);
            int angle = WiskeyThemeManager.getBubbleGradientAngle(activity);
            GradientDrawable.Orientation orientation = GradientDrawable.Orientation.TOP_BOTTOM;
            if (angle == 0) orientation = GradientDrawable.Orientation.LEFT_RIGHT;
            else if (angle == 45) orientation = GradientDrawable.Orientation.BL_TR;
            else if (angle == 90) orientation = GradientDrawable.Orientation.TOP_BOTTOM;
            else if (angle == 135) orientation = GradientDrawable.Orientation.TL_BR;

            bg = new GradientDrawable(orientation, new int[]{color, endColor});
            bg.setShape(GradientDrawable.OVAL);
        } else {
            bg.setColor(color);
        }

        bg.setStroke(dp(1), WiskeyThemeManager.COLOR_OUTLINE);
        bubbleLivePreview.setBackground(bg);
        bubbleLivePreview.setAlpha(opacity);
        bubbleLivePreview.setLayoutParams(new LinearLayout.LayoutParams(sizePx, sizePx));

        boolean running = isServiceRunning(WisBubbleService.class);
        if (running) {
            bubbleStatusLabel.setText("Active • Overlay Attached to WindowManager");
            bubbleStatusLabel.setTextColor(0xFF34C759); // Apple Green
        } else {
            bubbleStatusLabel.setText("Inactive • Overlay Service Off");
            bubbleStatusLabel.setTextColor(WiskeyThemeManager.COLOR_TEXT_MUTED);
        }
    }

    private View buildWisMasterCard() {
        LinearLayout card = createOledCard();

        masterBubbleSwitch = new Switch(activity);
        masterBubbleSwitch.setChecked(isServiceRunning(WisBubbleService.class));

        masterBubbleSwitch.setOnCheckedChangeListener((btn, isChecked) -> {
            if (isChecked) {
                if (!checkOverlayPermission()) {
                    btn.setChecked(false);
                    WiskeyThemeManager.setBubbleEnabled(activity, false);
                    return;
                }
                WiskeyThemeManager.setBubbleEnabled(activity, true);
                WiskeyHapticFeedback.confirmation(activity);
                startWisService();
            } else {
                WiskeyThemeManager.setBubbleEnabled(activity, false);
                WiskeyHapticFeedback.rejection(activity);
                stopWisService();
            }
            updateBubbleLivePreview();
        });

        card.addView(createSettingRow("Floating Bubble", masterBubbleSwitch));
        return card;
    }

    private View buildWisPermissionsCard() {
        LinearLayout card = createOledCard();

        // Header
        TextView header = new TextView(activity);
        header.setText("System Readiness & Permissions");
        header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        header.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        header.setTextColor(WiskeyThemeManager.COLOR_TEXT_MUTED);
        header.setPadding(dp(16), dp(14), dp(16), dp(4));
        card.addView(header);

        // 1. Overlay Permission
        boolean overlayGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(activity);
        View overlayRow = createStatusActionRow(
                "Display Over Other Apps",
                overlayGranted ? "Granted" : "Required",
                overlayGranted,
                v -> overlayStatusLabel = v,
                () -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        Intent intent = new Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:" + activity.getPackageName()));
                        activity.startActivity(intent);
                    }
                });
        card.addView(overlayRow);
        card.addView(createDivider());

        // 2. Voice Accessibility Service
        boolean accessGranted = VoiceAccessibilityService.isServiceConnected();
        View accessRow = createStatusActionRow(
                "Accessibility Service",
                accessGranted ? "Connected" : "Required for Fallback & Shortcuts",
                accessGranted,
                v -> accessStatusLabel = v,
                () -> {
                    Intent intent = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
                    activity.startActivity(intent);
                    Toast.makeText(activity, "Enable 'Wiskey Voice Service' in Accessibility settings", Toast.LENGTH_LONG).show();
                });
        card.addView(accessRow);
        card.addView(createDivider());

        // 3. Audio Permission Contextual
        boolean audioGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.M ||
                activity.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
        View audioRow = createStatusActionRow(
                "Microphone Capture",
                audioGranted ? "Ready" : "Requested on First Dictation",
                audioGranted,
                v -> audioStatusLabel = v,
                () -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !audioGranted) {
                        activity.requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, 101);
                    }
                });
        card.addView(audioRow);
        card.addView(createDivider());

        // 4. Battery Optimization Exemption (Optional Recommendation)
        PowerManager pm = (PowerManager) activity.getSystemService(Context.POWER_SERVICE);
        boolean batteryIgnored = Build.VERSION.SDK_INT < Build.VERSION_CODES.M ||
                (pm != null && pm.isIgnoringBatteryOptimizations(activity.getPackageName()));
        View batteryRow = createStatusActionRow(
                "Battery Optimization Exemption",
                batteryIgnored ? "Exempted" : "Recommended for Deep Sleep",
                batteryIgnored,
                v -> batteryStatusLabel = v,
                () -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !batteryIgnored) {
                        try {
                            Intent intent = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
                            intent.setData(Uri.parse("package:" + activity.getPackageName()));
                            activity.startActivity(intent);
                        } catch (Throwable t) {
                            activity.startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
                        }
                    }
                });
        card.addView(batteryRow);

        return card;
    }

    private View buildWisAppearanceCard() {
        LinearLayout card = createOledCard();

        // 1. Continuous Bubble Size Control (40dp to 72dp)
        LinearLayout sizeRow = new LinearLayout(activity);
        sizeRow.setOrientation(LinearLayout.VERTICAL);
        sizeRow.setPadding(dp(16), dp(12), dp(16), dp(12));

        LinearLayout sizeHeader = new LinearLayout(activity);
        sizeHeader.setOrientation(LinearLayout.HORIZONTAL);
        TextView sizeTitle = createItemLabel("Bubble Size");
        sizeValueLabel = new TextView(activity);
        float currentSize = WiskeyThemeManager.getBubbleSizeDp(activity);
        sizeValueLabel.setText((int) currentSize + " dp");
        sizeValueLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        sizeValueLabel.setTextColor(WiskeyThemeManager.COLOR_TEXT_MUTED);

        sizeHeader.addView(sizeTitle, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1.0f));
        sizeHeader.addView(sizeValueLabel);
        sizeRow.addView(sizeHeader);

        SeekBar sizeBar = new SeekBar(activity);
        sizeBar.setMax(32); // 0 to 32 mapped to 40dp to 72dp
        sizeBar.setProgress((int) (currentSize - 40f));
        sizeBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    float newSize = 40f + progress;
                    WiskeyThemeManager.setBubbleSizeDp(activity, newSize);
                    sizeValueLabel.setText((int) newSize + " dp");
                    WiskeyHapticFeedback.selectionTick(activity);
                    updateBubbleLivePreview();
                }
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {
                getParent().requestDisallowInterceptTouchEvent(true);
            }
            @Override public void onStopTrackingTouch(SeekBar seekBar) {
                getParent().requestDisallowInterceptTouchEvent(false);
            }
        });
        sizeRow.addView(sizeBar);
        card.addView(sizeRow);

        card.addView(createDivider());

        // 2. Continuous Bubble Opacity Slider (25% to 100%)
        LinearLayout opacityRow = new LinearLayout(activity);
        opacityRow.setOrientation(LinearLayout.VERTICAL);
        opacityRow.setPadding(dp(16), dp(12), dp(16), dp(12));

        LinearLayout opacityHeader = new LinearLayout(activity);
        opacityHeader.setOrientation(LinearLayout.HORIZONTAL);
        TextView opacityTitle = createItemLabel("Opacity");
        opacityValueLabel = new TextView(activity);
        float currentOpacity = WiskeyThemeManager.getBubbleOpacity(activity);
        opacityValueLabel.setText((int) (currentOpacity * 100) + "%");
        opacityValueLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        opacityValueLabel.setTextColor(WiskeyThemeManager.COLOR_TEXT_MUTED);

        opacityHeader.addView(opacityTitle, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1.0f));
        opacityHeader.addView(opacityValueLabel);
        opacityRow.addView(opacityHeader);

        SeekBar opacityBar = new SeekBar(activity);
        opacityBar.setMax(75); // 0 to 75 mapped to 25% to 100%
        opacityBar.setProgress((int) ((currentOpacity - 0.25f) * 100f));
        opacityBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    float newOpacity = 0.25f + (progress / 100f);
                    WiskeyThemeManager.setBubbleOpacity(activity, newOpacity);
                    opacityValueLabel.setText((int) (newOpacity * 100) + "%");
                    WiskeyHapticFeedback.selectionTick(activity);
                    updateBubbleLivePreview();
                }
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {
                getParent().requestDisallowInterceptTouchEvent(true);
            }
            @Override public void onStopTrackingTouch(SeekBar seekBar) {
                getParent().requestDisallowInterceptTouchEvent(false);
            }
        });
        opacityRow.addView(opacityBar);
        card.addView(opacityRow);

        card.addView(createDivider());

        // 3. Bubble Solid Color Picker
        View colorRow = createClickableRow("Bubble Color", () -> {
            WiskeyHapticFeedback.impactLight(activity);
            WiskeyHybridColorPickerView.showColorPickerDialog(
                    activity,
                    "Bubble Color",
                    WiskeyThemeManager.getBubbleColor(activity),
                    color -> {
                        WiskeyThemeManager.setBubbleColor(activity, color);
                        updateBubbleLivePreview();
                    },
                    () -> {
                        WiskeyThemeManager.resetBubbleColor(activity);
                        updateBubbleLivePreview();
                    });
        });
        card.addView(colorRow);

        card.addView(createDivider());

        // 4. Optional Gradient Customization
        Switch gradientSwitch = new Switch(activity);
        gradientSwitch.setChecked(WiskeyThemeManager.isBubbleGradientEnabled(activity));
        gradientSwitch.setOnCheckedChangeListener((btn, isChecked) -> {
            WiskeyThemeManager.setBubbleGradientEnabled(activity, isChecked);
            WiskeyHapticFeedback.impactLight(activity);
            gradientOptionsContainer.setVisibility(isChecked ? VISIBLE : GONE);
            updateBubbleLivePreview();
        });
        card.addView(createSettingRow("Gradient Mode", gradientSwitch));

        gradientOptionsContainer = new LinearLayout(activity);
        gradientOptionsContainer.setOrientation(LinearLayout.VERTICAL);
        gradientOptionsContainer.setVisibility(gradientSwitch.isChecked() ? VISIBLE : GONE);

        gradientOptionsContainer.addView(createDivider());

        View endColorRow = createClickableRow("Secondary Gradient Color", () -> {
            WiskeyHapticFeedback.impactLight(activity);
            WiskeyHybridColorPickerView.showColorPickerDialog(
                    activity,
                    "Secondary Gradient Color",
                    WiskeyThemeManager.getBubbleGradientEndColor(activity),
                    color -> {
                        WiskeyThemeManager.setBubbleGradientEndColor(activity, color);
                        updateBubbleLivePreview();
                    },
                    () -> {
                        WiskeyThemeManager.setBubbleGradientEndColor(activity, 0xFF2A2A2A);
                        updateBubbleLivePreview();
                    });
        });
        gradientOptionsContainer.addView(endColorRow);

        gradientOptionsContainer.addView(createDivider());

        // Gradient Angle Choice: 0° | 45° | 90° | 135°
        LinearLayout angleRow = new LinearLayout(activity);
        angleRow.setOrientation(LinearLayout.HORIZONTAL);
        angleRow.setGravity(Gravity.CENTER_VERTICAL);
        angleRow.setPadding(dp(16), dp(10), dp(16), dp(10));
        angleRow.addView(createItemLabel("Gradient Angle"), new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1.0f));

        LinearLayout angleSegments = new LinearLayout(activity);
        angleSegments.setOrientation(LinearLayout.HORIZONTAL);
        GradientDrawable segBg = new GradientDrawable();
        segBg.setCornerRadius(dp(14));
        segBg.setColor(WiskeyThemeManager.COLOR_SURFACE_VARIANT);
        angleSegments.setBackground(segBg);
        angleSegments.setPadding(dp(2), dp(2), dp(2), dp(2));

        int curAngle = WiskeyThemeManager.getBubbleGradientAngle(activity);
        TextView b0 = createMiniChoice("0°", curAngle == 0);
        TextView b45 = createMiniChoice("45°", curAngle == 45);
        TextView b90 = createMiniChoice("90°", curAngle == 90);
        TextView b135 = createMiniChoice("135°", curAngle == 135);

        b0.setOnClickListener(v -> { WiskeyThemeManager.setBubbleGradientAngle(activity, 0); updateAngleSegments(b0, b45, b90, b135, 0); });
        b45.setOnClickListener(v -> { WiskeyThemeManager.setBubbleGradientAngle(activity, 45); updateAngleSegments(b0, b45, b90, b135, 1); });
        b90.setOnClickListener(v -> { WiskeyThemeManager.setBubbleGradientAngle(activity, 90); updateAngleSegments(b0, b45, b90, b135, 2); });
        b135.setOnClickListener(v -> { WiskeyThemeManager.setBubbleGradientAngle(activity, 135); updateAngleSegments(b0, b45, b90, b135, 3); });

        angleSegments.addView(b0);
        angleSegments.addView(b45);
        angleSegments.addView(b90);
        angleSegments.addView(b135);
        angleRow.addView(angleSegments);
        gradientOptionsContainer.addView(angleRow);

        card.addView(gradientOptionsContainer);

        card.addView(createDivider());

        // 5. Idle Shrink Switch (Drag-based shape deformation)
        Switch shrinkSwitch = new Switch(activity);
        shrinkSwitch.setChecked(WiskeyThemeManager.isShrinkWhenIdle(activity));
        shrinkSwitch.setOnCheckedChangeListener((btn, isChecked) -> {
            WiskeyThemeManager.setShrinkWhenIdle(activity, isChecked);
            WiskeyHapticFeedback.impactLight(activity);
        });
        card.addView(createSettingRow("Idle Shrink", shrinkSwitch));

        card.addView(createDivider());

        // 6. Reset Appearance Row
        View resetRow = createClickableRow("Reset Bubble Appearance", () -> {
            WiskeyHapticFeedback.impactMedium(activity);
            WiskeyThemeManager.resetBubbleColor(activity);
            WiskeyThemeManager.resetBubbleSize(activity);
            WiskeyThemeManager.resetBubbleOpacity(activity);
            WiskeyThemeManager.setBubbleGradientEnabled(activity, false);
            gradientSwitch.setChecked(false);
            sizeBar.setProgress((int) (WiskeyThemeManager.DEFAULT_BUBBLE_SIZE_DP - 40f));
            opacityBar.setProgress((int) ((WiskeyThemeManager.DEFAULT_BUBBLE_OPACITY - 0.25f) * 100f));
            sizeValueLabel.setText((int) WiskeyThemeManager.DEFAULT_BUBBLE_SIZE_DP + " dp");
            opacityValueLabel.setText((int) (WiskeyThemeManager.DEFAULT_BUBBLE_OPACITY * 100) + "%");
            updateBubbleLivePreview();
            Toast.makeText(activity, "Bubble appearance reset to defaults", Toast.LENGTH_SHORT).show();
        });
        card.addView(resetRow);

        return card;
    }

    private void updateAngleSegments(TextView b0, TextView b45, TextView b90, TextView b135, int sel) {
        applyMiniChoiceStyle(b0, sel == 0);
        applyMiniChoiceStyle(b45, sel == 1);
        applyMiniChoiceStyle(b90, sel == 2);
        applyMiniChoiceStyle(b135, sel == 3);
        WiskeyHapticFeedback.selectionTick(activity);
        updateBubbleLivePreview();
    }

    private View buildWisPhysicalKeyboardCard() {
        LinearLayout card = createOledCard();

        Switch physicalSwitch = new Switch(activity);
        physicalSwitch.setChecked(WiskeyThemeManager.isPhysicalKeyboardEnabled(activity));
        physicalSwitch.setOnCheckedChangeListener((btn, isChecked) -> {
            WiskeyThemeManager.setPhysicalKeyboardEnabled(activity, isChecked);
            WiskeyHapticFeedback.confirmation(activity);
            VoiceAccessibilityService.refreshKeyFiltering();
            physicalOptionsContainer.setVisibility(isChecked ? VISIBLE : GONE);
            refreshPhysicalStatus();
        });

        card.addView(createSettingRow("Physical Keyboard Mode", physicalSwitch));

        physicalOptionsContainer = new LinearLayout(activity);
        physicalOptionsContainer.setOrientation(LinearLayout.VERTICAL);
        physicalOptionsContainer.setVisibility(physicalSwitch.isChecked() ? VISIBLE : GONE);

        physicalOptionsContainer.addView(createDivider());

        // Status badge
        LinearLayout statusRow = new LinearLayout(activity);
        statusRow.setOrientation(LinearLayout.VERTICAL);
        statusRow.setPadding(dp(16), dp(10), dp(16), dp(10));

        physicalStatusBadge = new TextView(activity);
        physicalStatusBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        refreshPhysicalStatus();
        statusRow.addView(physicalStatusBadge);
        physicalOptionsContainer.addView(statusRow);

        physicalOptionsContainer.addView(createDivider());

        // Configurable Shortcuts
        View toggleShortcutRow = createClickableRow("Toggle Dictation", () -> showShortcutDialog(
                "Toggle Dictation Shortcut",
                WiskeyThemeManager.getShortcutToggleKey(activity),
                key -> WiskeyThemeManager.setShortcutToggleKey(activity, key)));
        physicalOptionsContainer.addView(toggleShortcutRow);
        physicalOptionsContainer.addView(createDivider());

        View pttShortcutRow = createClickableRow("Push-to-Talk (Hold / Release)", () -> showShortcutDialog(
                "Push-to-Talk Shortcut",
                WiskeyThemeManager.getShortcutPttKey(activity),
                key -> WiskeyThemeManager.setShortcutPttKey(activity, key)));
        physicalOptionsContainer.addView(pttShortcutRow);
        physicalOptionsContainer.addView(createDivider());

        View submitShortcutRow = createClickableRow("Submit / Done", () -> showShortcutDialog(
                "Submit / Done Shortcut",
                WiskeyThemeManager.getShortcutSubmitKey(activity),
                key -> WiskeyThemeManager.setShortcutSubmitKey(activity, key)));
        physicalOptionsContainer.addView(submitShortcutRow);
        physicalOptionsContainer.addView(createDivider());

        View cancelShortcutRow = createClickableRow("Cancel Dictation", () -> showShortcutDialog(
                "Cancel Dictation Shortcut",
                WiskeyThemeManager.getShortcutCancelKey(activity),
                key -> WiskeyThemeManager.setShortcutCancelKey(activity, key)));
        physicalOptionsContainer.addView(cancelShortcutRow);

        physicalOptionsContainer.addView(createDivider());

        // Hardware Modifier Control Strip (Tablet Users)
        TextView modHeader = new TextView(activity);
        modHeader.setText("Hardware Modifier Strip (Tablet Latches)");
        modHeader.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        modHeader.setTextColor(WiskeyThemeManager.COLOR_TEXT_MUTED);
        modHeader.setPadding(dp(16), dp(12), dp(16), dp(6));
        physicalOptionsContainer.addView(modHeader);

        LinearLayout modStrip = new LinearLayout(activity);
        modStrip.setOrientation(LinearLayout.HORIZONTAL);
        modStrip.setPadding(dp(16), dp(4), dp(16), dp(14));
        modStrip.setGravity(Gravity.CENTER);

        String[] labels = {"Ctrl", "Alt", "Win", "Space", "Caps", "Custom", "Reset"};
        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            TextView mBtn = createModifierStripButton(labels[i]);
            modifierButtons[i] = mBtn;
            mBtn.setOnClickListener(v -> toggleModifierLatch(index));
            modStrip.addView(mBtn, new LinearLayout.LayoutParams(0, dp(34), 1.0f));
        }
        physicalOptionsContainer.addView(modStrip);

        card.addView(physicalOptionsContainer);
        return card;
    }

    private void refreshPhysicalStatus() {
        if (physicalStatusBadge == null) return;
        boolean keyFiltering = VoiceAccessibilityService.isKeyFilteringActive();
        if (keyFiltering) {
            physicalStatusBadge.setText("Hardware Key Filter: Active (Global Shortcut Interception Ready)");
            physicalStatusBadge.setTextColor(0xFF34C759);
        } else {
            physicalStatusBadge.setText("Hardware Key Filter: IME Path Active (Global filtering requires Accessibility Service)");
            physicalStatusBadge.setTextColor(0xFFFF9500); // Orange warning
        }
    }

    private TextView createModifierStripButton(String text) {
        TextView tv = new TextView(activity);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        tv.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(8));
        bg.setColor(WiskeyThemeManager.COLOR_SURFACE_VARIANT);
        bg.setStroke(dp(1), WiskeyThemeManager.COLOR_OUTLINE);
        tv.setBackground(bg);
        tv.setTextColor(Color.WHITE);
        return tv;
    }

    private void toggleModifierLatch(int index) {
        WiskeyHapticFeedback.selectionTick(activity);
        switch (index) {
            case 0: latchCtrl = !latchCtrl; updateModBtnStyle(0, latchCtrl); break;
            case 1: latchAlt = !latchAlt; updateModBtnStyle(1, latchAlt); break;
            case 2: latchWin = !latchWin; updateModBtnStyle(2, latchWin); break;
            case 3: latchSpace = !latchSpace; updateModBtnStyle(3, latchSpace); break;
            case 4: latchCaps = !latchCaps; updateModBtnStyle(4, latchCaps); break;
            case 5: latchCustom = !latchCustom; updateModBtnStyle(5, latchCustom); break;
            case 6: // Reset
                latchCtrl = latchAlt = latchWin = latchSpace = latchCaps = latchCustom = false;
                for (int i = 0; i < 6; i++) updateModBtnStyle(i, false);
                WiskeyHapticFeedback.impactMedium(activity);
                Toast.makeText(activity, "Modifier latches cleared", Toast.LENGTH_SHORT).show();
                break;
        }
    }

    private void updateModBtnStyle(int index, boolean active) {
        TextView tv = modifierButtons[index];
        if (tv == null) return;
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(8));
        if (active) {
            bg.setColor(Color.WHITE);
            tv.setTextColor(Color.BLACK);
        } else {
            bg.setColor(WiskeyThemeManager.COLOR_SURFACE_VARIANT);
            bg.setStroke(dp(1), WiskeyThemeManager.COLOR_OUTLINE);
            tv.setTextColor(Color.WHITE);
        }
        tv.setBackground(bg);
    }

    private void showShortcutDialog(String title, int currentKey, java.util.function.Consumer<Integer> onSelect) {
        final String[] options = {"Alt + Space", "Alt + D", "Search / Voice Assist", "Enter", "Escape", "F8", "F9", "F12"};
        final int[] keyCodes = {
                KeyEvent.KEYCODE_SPACE,
                KeyEvent.KEYCODE_D,
                KeyEvent.KEYCODE_SEARCH,
                KeyEvent.KEYCODE_ENTER,
                KeyEvent.KEYCODE_ESCAPE,
                KeyEvent.KEYCODE_F8,
                KeyEvent.KEYCODE_F9,
                KeyEvent.KEYCODE_F12
        };

        int selected = 0;
        for (int i = 0; i < keyCodes.length; i++) {
            if (keyCodes[i] == currentKey) {
                selected = i;
                break;
            }
        }

        new AlertDialog.Builder(activity)
                .setTitle(title)
                .setSingleChoiceItems(options, selected, (dialog, which) -> {
                    onSelect.accept(keyCodes[which]);
                    WiskeyHapticFeedback.selectionTick(activity);
                    dialog.dismiss();
                    Toast.makeText(activity, "Shortcut updated: " + options[which], Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private View buildWisTerminalCard() {
        LinearLayout card = createOledCard();

        Switch terminalSwitch = new Switch(activity);
        terminalSwitch.setChecked(WiskeyThemeManager.isTerminalSafeMode(activity));
        terminalSwitch.setOnCheckedChangeListener((btn, isChecked) -> {
            WiskeyThemeManager.setTerminalSafeMode(activity, isChecked);
            WiskeyHapticFeedback.impactLight(activity);
        });

        card.addView(createSettingRow("Terminal Protection (Zero Auto-Enter)", terminalSwitch));
        return card;
    }

    private View buildWisHapticsCard() {
        LinearLayout card = createOledCard();

        Switch hapticSwitch = new Switch(activity);
        hapticSwitch.setChecked(WiskeyThemeManager.isHapticEnabled(activity));
        hapticSwitch.setOnCheckedChangeListener((btn, isChecked) -> {
            WiskeyThemeManager.setHapticEnabled(activity, isChecked);
            WiskeyHapticFeedback.impactLight(activity);
        });

        card.addView(createSettingRow("Restrained Haptic Feedback", hapticSwitch));
        return card;
    }

    // ==========================================
    // KEY Dashboard (Keyboard System Foundation)
    // ==========================================

    private FrameLayout buildKeyDashboard() {
        FrameLayout container = new FrameLayout(activity);
        container.setLayoutParams(new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        ScrollView scrollView = new ScrollView(activity);
        scrollView.setClipToPadding(false);
        scrollView.setFillViewport(true);
        scrollView.setPadding(dp(16), dp(8), dp(16), dp(32));

        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setLayoutParams(new ViewGroup.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        // 1. OLED Themes Card
        content.addView(buildKeyThemesCard());

        // 2. Keyboard Color Customization Card
        content.addView(buildKeyColorsCard());

        // 3. Foundation Settings (PixelBoard / Gboard features)
        if (keyExistingContent != null) {
            if (keyExistingContent.getParent() instanceof ViewGroup) {
                ((ViewGroup) keyExistingContent.getParent()).removeView(keyExistingContent);
            }
            content.addView(keyExistingContent);
        }

        // 4. About Wiskey Card
        content.addView(buildAboutCard());

        scrollView.addView(content);
        container.addView(scrollView);
        return container;
    }

    private View buildKeyThemesCard() {
        LinearLayout card = createOledCard();

        View themeRow = createClickableRow("OLED Theme", () -> {
            WiskeyHapticFeedback.impactLight(activity);
            showThemeSelectorDialog();
        });

        card.addView(themeRow);
        return card;
    }

    private void showThemeSelectorDialog() {
        final String[] themes = {"Black", "Default Black", "White", "Black-White", "OLED Black"};
        final String[] themeIds = {
                WiskeyThemeManager.THEME_BLACK,
                WiskeyThemeManager.THEME_DEFAULT_BLACK,
                WiskeyThemeManager.THEME_WHITE,
                WiskeyThemeManager.THEME_BLACK_WHITE,
                WiskeyThemeManager.THEME_OLED_BLACK
        };

        String currentId = WiskeyThemeManager.getSelectedTheme(activity);
        int selectedIndex = 0;
        for (int i = 0; i < themeIds.length; i++) {
            if (themeIds[i].equals(currentId)) {
                selectedIndex = i;
                break;
            }
        }

        new AlertDialog.Builder(activity)
                .setTitle("OLED Theme")
                .setSingleChoiceItems(themes, selectedIndex, (dialog, which) -> {
                    WiskeyThemeManager.setSelectedTheme(activity, themeIds[which]);
                    WiskeyHapticFeedback.selectionTick(activity);
                    dialog.dismiss();
                })
                .show();
    }

    private View buildKeyColorsCard() {
        LinearLayout card = createOledCard();

        // Character Color
        View charRow = createClickableRow("Character Color", () -> {
            WiskeyHapticFeedback.impactLight(activity);
            WiskeyHybridColorPickerView.showColorPickerDialog(
                    activity,
                    "Character Color",
                    WiskeyThemeManager.getCharacterColor(activity),
                    color -> WiskeyThemeManager.setCharacterColor(activity, color),
                    () -> WiskeyThemeManager.resetCharacterColor(activity));
        });
        card.addView(charRow);

        card.addView(createDivider());

        // Enter Key Color
        View enterRow = createClickableRow("Enter Key Color", () -> {
            WiskeyHapticFeedback.impactLight(activity);
            WiskeyHybridColorPickerView.showColorPickerDialog(
                    activity,
                    "Enter Key Color",
                    WiskeyThemeManager.getEnterButtonColor(activity),
                    color -> WiskeyThemeManager.setEnterButtonColor(activity, color),
                    () -> WiskeyThemeManager.resetEnterButtonColor(activity));
        });
        card.addView(enterRow);

        card.addView(createDivider());

        // Reset Colors
        View resetRow = createClickableRow("Reset Custom Colors", () -> {
            WiskeyHapticFeedback.impactMedium(activity);
            WiskeyThemeManager.resetCharacterColor(activity);
            WiskeyThemeManager.resetEnterButtonColor(activity);
            Toast.makeText(activity, "Keyboard colors reset to defaults", Toast.LENGTH_SHORT).show();
        });
        card.addView(resetRow);

        return card;
    }

    private View buildAboutCard() {
        LinearLayout card = createOledCard();

        card.addView(createKeyValueRow("Developer", "MD Hamee Ali"));
        card.addView(createDivider());
        card.addView(createKeyValueRow("Foundation", "PixelBoard & Google Gboard"));
        card.addView(createDivider());
        card.addView(createKeyValueRow("Voice Engine", "Google Gemini Rambler"));
        card.addView(createDivider());
        card.addView(createKeyValueRow("Version", "Wiskey 1.0.0-RC1 (v1.3.5)"));

        return card;
    }

    // ==========================================
    // UI Helpers (Apple HIG styling)
    // ==========================================

    private LinearLayout createOledCard() {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);

        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dp(16));
        bg.setColor(WiskeyThemeManager.COLOR_SURFACE);
        bg.setStroke(dp(1), WiskeyThemeManager.COLOR_DIVIDER);

        card.setBackground(bg);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(14);
        card.setLayoutParams(params);
        return card;
    }

    private View createSettingRow(String title, View control) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(14), dp(16), dp(14));

        TextView label = createItemLabel(title);
        row.addView(label, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1.0f));
        row.addView(control);
        return row;
    }

    private View createStatusActionRow(String title, String statusText, boolean granted, Runnable onClick) {
        return createStatusActionRow(title, statusText, granted, null, onClick);
    }

    private View createStatusActionRow(String title, String statusText, boolean granted,
                                       java.util.function.Consumer<TextView> labelBinder, Runnable onClick) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(14), dp(16), dp(14));

        LinearLayout textCol = new LinearLayout(activity);
        textCol.setOrientation(LinearLayout.VERTICAL);

        TextView label = createItemLabel(title);
        textCol.addView(label);

        TextView sub = new TextView(activity);
        sub.setText(statusText);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        sub.setTextColor(granted ? 0xFF34C759 : 0xFFFF9500);
        sub.setPadding(0, dp(2), 0, 0);
        if (labelBinder != null) {
            labelBinder.accept(sub);
        }
        textCol.addView(sub);

        row.addView(textCol, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1.0f));

        if (!granted) {
            TextView btn = new TextView(activity);
            btn.setText("Configure");
            btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            btn.setTextColor(Color.WHITE);
            btn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            btn.setPadding(dp(12), dp(6), dp(12), dp(6));
            GradientDrawable btnBg = new GradientDrawable();
            btnBg.setCornerRadius(dp(12));
            btnBg.setColor(WiskeyThemeManager.COLOR_SURFACE_VARIANT);
            btnBg.setStroke(dp(1), WiskeyThemeManager.COLOR_OUTLINE);
            btn.setBackground(btnBg);
            btn.setOnClickListener(v -> onClick.run());
            row.addView(btn);
        }

        return row;
    }

    private View createClickableRow(String title, Runnable onClick) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(16), dp(16), dp(16));

        TextView label = createItemLabel(title);
        row.addView(label, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1.0f));

        TextView arrow = new TextView(activity);
        arrow.setText("›");
        arrow.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
        arrow.setTextColor(WiskeyThemeManager.COLOR_TEXT_MUTED);
        row.addView(arrow);

        row.setOnClickListener(v -> onClick.run());
        return row;
    }

    private View createKeyValueRow(String key, String value) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(14), dp(16), dp(14));

        TextView keyView = createItemLabel(key);
        row.addView(keyView, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1.0f));

        TextView valView = new TextView(activity);
        valView.setText(value);
        valView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        valView.setTextColor(WiskeyThemeManager.COLOR_TEXT_MUTED);
        row.addView(valView);

        return row;
    }

    private TextView createItemLabel(String text) {
        TextView label = new TextView(activity);
        label.setText(text);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        label.setTextColor(Color.WHITE);
        label.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        return label;
    }

    private View createDivider() {
        View div = new View(activity);
        div.setBackgroundColor(WiskeyThemeManager.COLOR_DIVIDER);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, dp(1));
        params.leftMargin = dp(16);
        params.rightMargin = dp(16);
        div.setLayoutParams(params);
        return div;
    }

    private TextView createMiniChoice(String label, boolean selected) {
        TextView tv = new TextView(activity);
        tv.setText(label);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tv.setPadding(dp(10), dp(6), dp(10), dp(6));
        tv.setGravity(Gravity.CENTER);
        applyMiniChoiceStyle(tv, selected);
        return tv;
    }

    private void applyMiniChoiceStyle(TextView tv, boolean selected) {
        if (selected) {
            GradientDrawable sel = new GradientDrawable();
            sel.setCornerRadius(dp(12));
            sel.setColor(Color.WHITE);
            tv.setBackground(sel);
            tv.setTextColor(Color.BLACK);
            tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        } else {
            tv.setBackground(null);
            tv.setTextColor(WiskeyThemeManager.COLOR_TEXT_MUTED);
            tv.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        }
    }

    // ==========================================
    // Service & Permission Controls
    // ==========================================

    private boolean checkOverlayPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (!Settings.canDrawOverlays(activity)) {
                Intent intent = new Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + activity.getPackageName()));
                activity.startActivity(intent);
                Toast.makeText(activity, "Grant overlay permission for floating WIS bubble", Toast.LENGTH_LONG).show();
                return false;
            }
        }
        return true;
    }

    private void startWisService() {
        Intent intent = new Intent(activity, WisBubbleService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            activity.startForegroundService(intent);
        } else {
            activity.startService(intent);
        }
    }

    private void stopWisService() {
        Intent intent = new Intent(activity, WisBubbleService.class);
        activity.stopService(intent);
    }

    private boolean isServiceRunning(Class<?> serviceClass) {
        return WisBubbleService.isRunning();
    }

    public void refreshWisStatus() {
        if (masterBubbleSwitch != null) {
            masterBubbleSwitch.setChecked(isServiceRunning(WisBubbleService.class));
        }

        boolean overlayGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(activity);
        if (overlayStatusLabel != null) {
            overlayStatusLabel.setText(overlayGranted ? "Granted" : "Required");
            overlayStatusLabel.setTextColor(overlayGranted ? 0xFF34C759 : 0xFFFF9500);
        }

        boolean accessGranted = VoiceAccessibilityService.isServiceConnected();
        if (accessStatusLabel != null) {
            accessStatusLabel.setText(accessGranted ? "Connected" : "Required for Fallback & Shortcuts");
            accessStatusLabel.setTextColor(accessGranted ? 0xFF34C759 : 0xFFFF9500);
        }

        boolean audioGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.M ||
                activity.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
        if (audioStatusLabel != null) {
            audioStatusLabel.setText(audioGranted ? "Ready" : "Requested on First Dictation");
            audioStatusLabel.setTextColor(audioGranted ? 0xFF34C759 : 0xFFFF9500);
        }

        PowerManager pm = (PowerManager) activity.getSystemService(Context.POWER_SERVICE);
        boolean batteryIgnored = Build.VERSION.SDK_INT < Build.VERSION_CODES.M ||
                (pm != null && pm.isIgnoringBatteryOptimizations(activity.getPackageName()));
        if (batteryStatusLabel != null) {
            batteryStatusLabel.setText(batteryIgnored ? "Exempted" : "Recommended for Deep Sleep");
            batteryStatusLabel.setTextColor(batteryIgnored ? 0xFF34C759 : 0xFFFF9500);
        }

        refreshPhysicalStatus();
        updateBubbleLivePreview();
    }

    // ==========================================
    // Gesture Navigation (Swipe between WIS & KEY)
    // ==========================================

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                touchStartX = ev.getX();
                touchStartY = ev.getY();
                isSwiping = false;
                break;
            case MotionEvent.ACTION_MOVE:
                float dx = ev.getX() - touchStartX;
                float dy = ev.getY() - touchStartY;
                // Only intercept strong horizontal gestures to avoid breaking SeekBars
                if (Math.abs(dx) > touchSlop * 2 && Math.abs(dx) > Math.abs(dy) * 2.5f) {
                    isSwiping = true;
                    return true;
                }
                break;
        }
        return super.onInterceptTouchEvent(ev);
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (ev.getActionMasked() == MotionEvent.ACTION_UP && isSwiping) {
            float dx = ev.getX() - touchStartX;
            if (dx > dp(60) && activeTab == 1) {
                WiskeyHapticFeedback.selectionTick(activity);
                selectTab(0);
                return true;
            } else if (dx < -dp(60) && activeTab == 0) {
                WiskeyHapticFeedback.selectionTick(activity);
                selectTab(1);
                return true;
            }
        }
        return super.onTouchEvent(ev);
    }
}
