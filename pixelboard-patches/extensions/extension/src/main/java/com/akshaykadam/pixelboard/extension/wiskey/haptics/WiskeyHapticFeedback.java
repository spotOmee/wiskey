package com.akshaykadam.pixelboard.extension.wiskey.haptics;

import android.content.Context;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;

/**
 * Tactile Apple HIG-inspired haptic feedback generator for Wiskey.
 * Provides micro-transient selection ticks, crisp mechanical detents,
 * physical hold-to-talk impacts, confirmation pulses, and cancellation drops.
 *
 * Author: MD Hamee Ali (Wiskey Developer)
 */
public final class WiskeyHapticFeedback {

    private static volatile Boolean hapticsEnabledOverride = null;

    private WiskeyHapticFeedback() {
    }

    public static void setHapticsEnabled(boolean enabled) {
        hapticsEnabledOverride = Boolean.valueOf(enabled);
    }

    public static boolean isHapticsEnabled(Context context) {
        if (hapticsEnabledOverride != null) {
            return hapticsEnabledOverride.booleanValue();
        }
        if (context == null) {
            return true;
        }
        try {
            return Settings.System.getInt(
                    context.getContentResolver(),
                    Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) != 0;
        } catch (Throwable ignored) {
            return true;
        }
    }

    /**
     * Light transient tick for continuous slider and color wheel scrubbing.
     * Feels like a precision mechanical rotary dial.
     */
    public static void selectionTick(Context context) {
        if (!isHapticsEnabled(context)) {
            return;
        }
        Vibrator vibrator = resolveVibrator(context);
        if (vibrator == null || !vibrator.hasVibrator()) {
            return;
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK));
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(8, 40));
            } else {
                vibrator.vibrate(8);
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * Crisp mechanical detent click for toggle switches and swatch taps.
     */
    public static void impactLight(Context context) {
        if (!isHapticsEnabled(context)) {
            return;
        }
        Vibrator vibrator = resolveVibrator(context);
        if (vibrator == null || !vibrator.hasVibrator()) {
            return;
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK));
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(16, 90));
            } else {
                vibrator.vibrate(16);
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * Physical medium click for hold-to-talk press or drag lift.
     */
    public static void impactMedium(Context context) {
        if (!isHapticsEnabled(context)) {
            return;
        }
        Vibrator vibrator = resolveVibrator(context);
        if (vibrator == null || !vibrator.hasVibrator()) {
            return;
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK));
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(24, 150));
            } else {
                vibrator.vibrate(24);
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * Dual-pulse confirmation tap on Done / successful text injection.
     */
    public static void confirmation(Context context) {
        if (!isHapticsEnabled(context)) {
            return;
        }
        Vibrator vibrator = resolveVibrator(context);
        if (vibrator == null || !vibrator.hasVibrator()) {
            return;
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                long[] timings = new long[]{0, 15, 35, 25};
                int[] amplitudes = new int[]{0, 120, 0, 180};
                vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1));
            } else {
                vibrator.vibrate(new long[]{0, 15, 35, 25}, -1);
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * Sharp drop feedback on Cancel (X) / session discard.
     */
    public static void rejection(Context context) {
        if (!isHapticsEnabled(context)) {
            return;
        }
        Vibrator vibrator = resolveVibrator(context);
        if (vibrator == null || !vibrator.hasVibrator()) {
            return;
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(20, 100));
            } else {
                vibrator.vibrate(20);
            }
        } catch (Throwable ignored) {
        }
    }

    private static Vibrator resolveVibrator(Context context) {
        if (context == null) {
            return null;
        }
        try {
            return (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
