package com.akshaykadam.pixelboard.extension.wiskey.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.VelocityTracker;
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

import com.akshaykadam.pixelboard.extension.wiskey.bubble.WisBubbleService;
import com.akshaykadam.pixelboard.extension.wiskey.haptics.WiskeyHapticFeedback;
import com.akshaykadam.pixelboard.extension.wiskey.theme.WiskeyHybridColorPickerView;
import com.akshaykadam.pixelboard.extension.wiskey.theme.WiskeyThemeManager;

/**
 * Unified WIS | KEY master dashboard coordinator.
 * Implements Apple HIG standards:
 * - Zero-fluff copy policy: no subtitles, no explanatory headers, no gray description text.
 * - Restrained Apple-grade tactile haptics on detents, switches, and sliders.
 * - Fixed top-center [ WIS | KEY ] segmented selector with smooth swipe navigation.
 * - Live OLED preview and independent color/theme controls.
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
    private Switch masterBubbleSwitch;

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
        } else {
            wisScrollView.setVisibility(GONE);
            keyContainer.setVisibility(VISIBLE);
        }
    }

    // ==========================================
    // WIS Dashboard (Voice System)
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

        // 3. Bubble Customization Card
        content.addView(buildWisAppearanceCard());

        // 4. Terminal Protection Card
        content.addView(buildWisTerminalCard());

        // 5. Tactile Haptics Card
        content.addView(buildWisHapticsCard());

        scrollView.addView(content);
        return scrollView;
    }

    private View buildLivePreviewCard() {
        LinearLayout card = createOledCard();
        card.setGravity(Gravity.CENTER);
        card.setPadding(dp(20), dp(24), dp(20), dp(24));

        bubbleLivePreview = new View(activity);
        updateBubbleLivePreview();

        card.addView(bubbleLivePreview);
        return card;
    }

    private void updateBubbleLivePreview() {
        if (bubbleLivePreview == null) return;
        float sizeDp = WiskeyThemeManager.getBubbleSizeDp(activity);
        int sizePx = dp((int) sizeDp);
        int color = WiskeyThemeManager.getBubbleColor(activity);
        float opacity = WiskeyThemeManager.getBubbleOpacity(activity);

        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(color);
        bg.setStroke(dp(1), WiskeyThemeManager.COLOR_OUTLINE);

        bubbleLivePreview.setBackground(bg);
        bubbleLivePreview.setAlpha(opacity);
        bubbleLivePreview.setLayoutParams(new LinearLayout.LayoutParams(sizePx, sizePx));
    }

    private View buildWisMasterCard() {
        LinearLayout card = createOledCard();

        masterBubbleSwitch = new Switch(activity);
        masterBubbleSwitch.setChecked(isServiceRunning(WisBubbleService.class));

        masterBubbleSwitch.setOnCheckedChangeListener((btn, isChecked) -> {
            if (isChecked) {
                if (!checkOverlayPermission()) {
                    btn.setChecked(false);
                    return;
                }
                WiskeyHapticFeedback.confirmation(activity);
                startWisService();
            } else {
                WiskeyHapticFeedback.rejection(activity);
                stopWisService();
            }
        });

        card.addView(createSettingRow("Floating Bubble", masterBubbleSwitch));
        return card;
    }

    private View buildWisAppearanceCard() {
        LinearLayout card = createOledCard();

        // Bubble Size Segmented Choice: Compact (44) | Normal (52) | Large (64)
        LinearLayout sizeRow = new LinearLayout(activity);
        sizeRow.setOrientation(LinearLayout.HORIZONTAL);
        sizeRow.setGravity(Gravity.CENTER_VERTICAL);
        sizeRow.setPadding(dp(16), dp(12), dp(16), dp(12));

        TextView sizeLabel = createItemLabel("Size");
        sizeRow.addView(sizeLabel, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1.0f));

        LinearLayout sizeSegments = new LinearLayout(activity);
        sizeSegments.setOrientation(LinearLayout.HORIZONTAL);
        GradientDrawable segBg = new GradientDrawable();
        segBg.setCornerRadius(dp(14));
        segBg.setColor(WiskeyThemeManager.COLOR_SURFACE_VARIANT);
        sizeSegments.setBackground(segBg);
        sizeSegments.setPadding(dp(2), dp(2), dp(2), dp(2));

        float currentSize = WiskeyThemeManager.getBubbleSizeDp(activity);
        TextView btnCompact = createMiniChoice("Compact", Math.abs(currentSize - 44f) < 2f);
        TextView btnNormal = createMiniChoice("Normal", Math.abs(currentSize - 52f) < 2f);
        TextView btnLarge = createMiniChoice("Large", Math.abs(currentSize - 64f) < 2f);

        btnCompact.setOnClickListener(v -> {
            WiskeyThemeManager.setBubbleSizeDp(activity, 44f);
            WiskeyHapticFeedback.selectionTick(activity);
            updateBubbleLivePreview();
            updateMiniChoices(btnCompact, btnNormal, btnLarge, 0);
        });
        btnNormal.setOnClickListener(v -> {
            WiskeyThemeManager.setBubbleSizeDp(activity, 52f);
            WiskeyHapticFeedback.selectionTick(activity);
            updateBubbleLivePreview();
            updateMiniChoices(btnCompact, btnNormal, btnLarge, 1);
        });
        btnLarge.setOnClickListener(v -> {
            WiskeyThemeManager.setBubbleSizeDp(activity, 64f);
            WiskeyHapticFeedback.selectionTick(activity);
            updateBubbleLivePreview();
            updateMiniChoices(btnCompact, btnNormal, btnLarge, 2);
        });

        sizeSegments.addView(btnCompact);
        sizeSegments.addView(btnNormal);
        sizeSegments.addView(btnLarge);
        sizeRow.addView(sizeSegments);
        card.addView(sizeRow);

        card.addView(createDivider());

        // Bubble Opacity Slider (30% to 100%)
        LinearLayout opacityRow = new LinearLayout(activity);
        opacityRow.setOrientation(LinearLayout.HORIZONTAL);
        opacityRow.setGravity(Gravity.CENTER_VERTICAL);
        opacityRow.setPadding(dp(16), dp(12), dp(16), dp(12));

        TextView opacityLabel = createItemLabel("Opacity");
        opacityRow.addView(opacityLabel, new LinearLayout.LayoutParams(dp(80), LayoutParams.WRAP_CONTENT));

        SeekBar opacityBar = new SeekBar(activity);
        opacityBar.setMax(70); // 0 to 70 mapped to 30% to 100%
        float currentOpacity = WiskeyThemeManager.getBubbleOpacity(activity);
        opacityBar.setProgress((int) ((currentOpacity - 0.30f) * 100f));
        opacityBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    float newOpacity = 0.30f + (progress / 100f);
                    WiskeyThemeManager.setBubbleOpacity(activity, newOpacity);
                    WiskeyHapticFeedback.selectionTick(activity);
                    updateBubbleLivePreview();
                }
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        opacityRow.addView(opacityBar, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1.0f));
        card.addView(opacityRow);

        card.addView(createDivider());

        // Bubble Color Picker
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

        // Idle Shrink Switch
        Switch shrinkSwitch = new Switch(activity);
        shrinkSwitch.setChecked(WiskeyThemeManager.isShrinkWhenIdle(activity));
        shrinkSwitch.setOnCheckedChangeListener((btn, isChecked) -> {
            WiskeyThemeManager.setShrinkWhenIdle(activity, isChecked);
            WiskeyHapticFeedback.impactLight(activity);
        });
        card.addView(createSettingRow("Idle Shrink", shrinkSwitch));

        return card;
    }

    private View buildWisTerminalCard() {
        LinearLayout card = createOledCard();

        Switch terminalSwitch = new Switch(activity);
        terminalSwitch.setChecked(WiskeyThemeManager.isTerminalSafeMode(activity));
        terminalSwitch.setOnCheckedChangeListener((btn, isChecked) -> {
            WiskeyThemeManager.setTerminalSafeMode(activity, isChecked);
            WiskeyHapticFeedback.impactLight(activity);
        });

        card.addView(createSettingRow("Terminal Protection", terminalSwitch));
        return card;
    }

    private View buildWisHapticsCard() {
        LinearLayout card = createOledCard();

        Switch hapticSwitch = new Switch(activity);
        hapticSwitch.setChecked(true);
        hapticSwitch.setOnCheckedChangeListener((btn, isChecked) -> {
            WiskeyHapticFeedback.impactLight(activity);
        });

        card.addView(createSettingRow("Haptic Feedback", hapticSwitch));
        return card;
    }

    // ==========================================
    // KEY Dashboard (Keyboard System)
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

        // 3. Foundation Settings (AI Writing Tools, Rambler, Emojis, Clipboard)
        if (keyExistingContent != null) {
            // Remove from current parent if attached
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

        // Reset All Colors
        View resetRow = createClickableRow("Reset Custom Colors", () -> {
            WiskeyHapticFeedback.impactMedium(activity);
            WiskeyThemeManager.resetCharacterColor(activity);
            WiskeyThemeManager.resetEnterButtonColor(activity);
            WiskeyThemeManager.resetBubbleColor(activity);
            updateBubbleLivePreview();
            Toast.makeText(activity, "Colors reset to OLED defaults", Toast.LENGTH_SHORT).show();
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
        card.addView(createKeyValueRow("Version", "Wiskey 1.0 (v1.3.5)"));

        return card;
    }

    // ==========================================
    // UI Helpers (Apple HIG strict styling)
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

    private void updateMiniChoices(TextView b1, TextView b2, TextView b3, int index) {
        applyMiniChoiceStyle(b1, index == 0);
        applyMiniChoiceStyle(b2, index == 1);
        applyMiniChoiceStyle(b3, index == 2);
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
        return false;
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
                if (Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy) * 1.5f) {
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
