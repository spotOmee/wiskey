package com.akshaykadam.pixelboard.extension.wiskey.theme;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextWatcher;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import com.akshaykadam.pixelboard.extension.wiskey.haptics.WiskeyHapticFeedback;

/**
 * Hybrid HSV-first color customization control for Wiskey.
 * Integrates:
 * 1. Continuous drag HSV Hue & Value sliders.
 * 2. Curated Apple-grade monochrome and accent swatches.
 * 3. Direct #RRGGBB Hex input with live validation.
 * 4. Property-specific Reset button.
 *
 * Author: MD Hamee Ali (Wiskey Developer)
 */
public final class WiskeyHybridColorPickerView extends LinearLayout {

    public interface OnColorChangedListener {
        void onColorChanged(int newColor);
    }

    private static final int[] CURATED_SWATCHES = new int[]{
            0xFF000000, // Pure Black (OLED)
            0xFF121212, // Deep Charcoal
            0xFF1F1F1F, // Dark Slate
            0xFF333333, // Medium Gray Outline
            0xFF8E8E93, // Apple System Gray
            0xFFD1D1D6, // Light Silver
            0xFFFFFFFF, // Pure White
            0xFF00E5FF, // OLED Cyan Accent
            0xFF00E676, // Neon Emerald Accent
            0xFFFF9500, // Warm Amber Accent
            0xFFFF453A  // Crisp Crimson Accent
    };

    private int currentColor;
    private final int defaultColor;
    private final float[] hsv = new float[3];
    private boolean isInternalUpdate = false;

    private View previewBox;
    private SeekBar hueSeekBar;
    private SeekBar valSeekBar;
    private EditText hexEditText;
    private OnColorChangedListener listener;

    public WiskeyHybridColorPickerView(Context context, int initialColor, int defaultColor, OnColorChangedListener listener) {
        super(context);
        this.currentColor = initialColor;
        this.defaultColor = defaultColor;
        this.listener = listener;
        Color.colorToHSV(initialColor, hsv);
        initUI(context);
    }

    private void initUI(Context context) {
        setOrientation(VERTICAL);
        int pad = dp(12);
        setPadding(pad, pad, pad, pad);
        setBackgroundColor(0xFF0A0A0A);

        // 1. Swatches Row
        HorizontalScrollView swatchScroll = new HorizontalScrollView(context);
        swatchScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout swatchRow = new LinearLayout(context);
        swatchRow.setOrientation(HORIZONTAL);
        swatchRow.setGravity(Gravity.CENTER_VERTICAL);

        for (final int swatch : CURATED_SWATCHES) {
            View chip = new View(context);
            int chipSize = dp(32);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(chipSize, chipSize);
            lp.rightMargin = dp(8);
            chip.setLayoutParams(lp);

            GradientDrawable gd = new GradientDrawable();
            gd.setShape(GradientDrawable.OVAL);
            gd.setColor(swatch);
            gd.setStroke(dp(1), 0xFF333333);
            chip.setBackground(gd);

            chip.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    WiskeyHapticFeedback.impactLight(getContext());
                    setColorInternal(swatch, true);
                }
            });
            swatchRow.addView(chip);
        }
        swatchScroll.addView(swatchRow);
        addView(swatchScroll);

        // Spacer
        View s1 = new View(context);
        s1.setLayoutParams(new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(12)));
        addView(s1);

        // 2. Continuous Drag HSV Hue Slider
        hueSeekBar = new SeekBar(context);
        hueSeekBar.setMax(360);
        hueSeekBar.setProgress((int) hsv[0]);
        hueSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            private int lastTickHue = -1;

            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    hsv[0] = progress;
                    if (hsv[1] == 0) hsv[1] = 0.85f; // restore saturation if white/black
                    if (Math.abs(progress - lastTickHue) >= 15) {
                        WiskeyHapticFeedback.selectionTick(getContext());
                        lastTickHue = progress;
                    }
                    int col = Color.HSVToColor(hsv);
                    setColorInternal(col, false);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        addView(hueSeekBar);

        // 3. Value / Brightness Slider
        valSeekBar = new SeekBar(context);
        valSeekBar.setMax(100);
        valSeekBar.setProgress((int) (hsv[2] * 100));
        valSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            private int lastTickVal = -1;

            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    hsv[2] = progress / 100.0f;
                    if (Math.abs(progress - lastTickVal) >= 10) {
                        WiskeyHapticFeedback.selectionTick(getContext());
                        lastTickVal = progress;
                    }
                    int col = Color.HSVToColor(hsv);
                    setColorInternal(col, false);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        addView(valSeekBar);

        // Spacer
        View s2 = new View(context);
        s2.setLayoutParams(new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(10)));
        addView(s2);

        // 4. Bottom Controls: Preview + Hex Input + Reset
        LinearLayout bottomRow = new LinearLayout(context);
        bottomRow.setOrientation(HORIZONTAL);
        bottomRow.setGravity(Gravity.CENTER_VERTICAL);

        // Preview Chip
        previewBox = new View(context);
        int previewSize = dp(36);
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(previewSize, previewSize);
        pLp.rightMargin = dp(12);
        previewBox.setLayoutParams(pLp);
        updatePreviewBox(currentColor);
        bottomRow.addView(previewBox);

        // Hex Input
        hexEditText = new EditText(context);
        hexEditText.setTextColor(0xFFFFFFFF);
        hexEditText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        hexEditText.setFilters(new InputFilter[]{new InputFilter.LengthFilter(7)});
        hexEditText.setBackgroundColor(0xFF141414);
        hexEditText.setPadding(dp(8), dp(6), dp(8), dp(6));
        hexEditText.setText(String.format("#%06X", (0xFFFFFF & currentColor)));
        hexEditText.setLayoutParams(new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1.0f));
        hexEditText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                if (isInternalUpdate) return;
                String hex = s.toString().trim();
                if (hex.startsWith("#")) hex = hex.substring(1);
                if (hex.length() == 6) {
                    try {
                        int parsed = Color.parseColor("#" + hex);
                        WiskeyHapticFeedback.impactLight(getContext());
                        setColorInternal(parsed, true);
                    } catch (Throwable ignored) {}
                }
            }
        });
        bottomRow.addView(hexEditText);

        // Reset Button
        Button resetBtn = new Button(context);
        resetBtn.setText("Reset");
        resetBtn.setTextColor(0xFF8E8E93);
        resetBtn.setBackgroundColor(0xFF141414);
        resetBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, dp(36));
        rLp.leftMargin = dp(8);
        resetBtn.setLayoutParams(rLp);
        resetBtn.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                WiskeyHapticFeedback.impactLight(getContext());
                setColorInternal(defaultColor, true);
            }
        });
        bottomRow.addView(resetBtn);

        addView(bottomRow);
    }

    private void setColorInternal(int color, boolean updateSeekBars) {
        this.currentColor = color;
        Color.colorToHSV(color, hsv);

        updatePreviewBox(color);

        isInternalUpdate = true;
        if (hexEditText != null) {
            hexEditText.setText(String.format("#%06X", (0xFFFFFF & color)));
        }
        if (updateSeekBars) {
            if (hueSeekBar != null) hueSeekBar.setProgress((int) hsv[0]);
            if (valSeekBar != null) valSeekBar.setProgress((int) (hsv[2] * 100));
        }
        isInternalUpdate = false;

        if (listener != null) {
            listener.onColorChanged(color);
        }
    }

    private void updatePreviewBox(int color) {
        if (previewBox != null) {
            GradientDrawable gd = new GradientDrawable();
            gd.setCornerRadius(dp(8));
            gd.setColor(color);
            gd.setStroke(dp(1), 0xFF333333);
            previewBox.setBackground(gd);
        }
    }

    private int dp(int value) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics());
    }

    public static void showColorPickerDialog(
            android.app.Activity activity,
            String title,
            int initialColor,
            OnColorChangedListener listener,
            Runnable onReset) {
        WiskeyHybridColorPickerView pickerView = new WiskeyHybridColorPickerView(
                activity, initialColor, initialColor, listener);

        new android.app.AlertDialog.Builder(activity)
                .setTitle(title)
                .setView(pickerView)
                .setPositiveButton("Done", (dialog, which) -> {
                    WiskeyHapticFeedback.confirmation(activity);
                    dialog.dismiss();
                })
                .setNeutralButton("Reset", (dialog, which) -> {
                    WiskeyHapticFeedback.impactMedium(activity);
                    if (onReset != null) onReset.run();
                    dialog.dismiss();
                })
                .show();
    }
}
