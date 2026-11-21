package com.akshaykadam.pixelboard.extension.wiskey.theme;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.preference.PreferenceManager;

/**
 * OLED-first theme management and independent color customization for Wiskey.
 * Supports 5 monochrome presets plus independent user color overrides
 * (Character legends, Enter key, and Floating WIS bubble solid/gradient colors).
 *
 * Author: MD Hamee Ali (Wiskey Developer)
 */
public final class WiskeyThemeManager {

    public static final String PREF_SELECTED_THEME = "wiskey_selected_theme";
    public static final String PREF_CHAR_COLOR = "wiskey_char_color";
    public static final String PREF_ENTER_COLOR = "wiskey_enter_color";
    public static final String PREF_BUBBLE_ENABLED = "wiskey_bubble_enabled";
    public static final String PREF_BUBBLE_COLOR = "wiskey_bubble_color";
    public static final String PREF_BUBBLE_GRADIENT_ENABLED = "wiskey_bubble_gradient_enabled";
    public static final String PREF_BUBBLE_GRADIENT_END_COLOR = "wiskey_bubble_gradient_end_color";
    public static final String PREF_BUBBLE_GRADIENT_ANGLE = "wiskey_bubble_gradient_angle";
    public static final String PREF_BUBBLE_SIZE_DP = "wiskey_bubble_size_dp";
    public static final String PREF_BUBBLE_OPACITY = "wiskey_bubble_opacity";
    public static final String PREF_BUBBLE_SHAPE = "wiskey_bubble_shape";
    public static final String PREF_BUBBLE_SHAPE_ROUNDING = "wiskey_bubble_shape_rounding";
    public static final int DEFAULT_BUBBLE_SHAPE_ROUNDING = 100; // 0 = Squircle (8dp), 100 = Full Circle
    public static final String SHAPE_CIRCLE = "circle";
    public static final String SHAPE_SQUIRCLE = "squircle";
    public static final String SHAPE_PILL = "pill";
    public static final String DEFAULT_BUBBLE_SHAPE = SHAPE_CIRCLE;
    public static final String PREF_TEXT_SELECTION_ENABLED = "wiskey_text_selection_enabled";
    public static final boolean DEFAULT_TEXT_SELECTION_ENABLED = false;
    public static final String PREF_SHRINK_IDLE = "wiskey_shrink_idle";
    public static final String PREF_HAPTICS = "wiskey_haptics";
    public static final String PREF_TERMINAL_SAFE = "wiskey_terminal_safe_mode";
    public static final String PREF_BUBBLE_X = "wiskey_bubble_x";
    public static final String PREF_BUBBLE_Y = "wiskey_bubble_y";

    // Physical Keyboard & Shortcut preferences
    public static final String PREF_PHYSICAL_KEYBOARD_ENABLED = "wiskey_physical_keyboard_enabled";
    public static final String PREF_SHORTCUT_TOGGLE_KEY = "wiskey_shortcut_toggle_key";
    public static final String PREF_SHORTCUT_PTT_KEY = "wiskey_shortcut_ptt_key";
    public static final String PREF_SHORTCUT_PTT_MODIFIERS = "wiskey_shortcut_ptt_modifiers";
    public static final String PREF_SHORTCUT_PTT_LABEL = "wiskey_shortcut_ptt_label";
    public static final String PREF_SHORTCUT_SUBMIT_KEY = "wiskey_shortcut_submit_key";
    public static final String PREF_SHORTCUT_CANCEL_KEY = "wiskey_shortcut_cancel_key";

    // 5 Built-in Wiskey Choices
    public static final String THEME_BLACK = "black";
    public static final String THEME_DEFAULT_BLACK = "default_black";
    public static final String THEME_WHITE = "white";
    public static final String THEME_BLACK_WHITE = "black_white";
    public static final String THEME_OLED_BLACK = "oled_black";

    // Backward compatibility aliases
    public static final String THEME_DARK_OLED = THEME_OLED_BLACK;
    public static final String THEME_SOLID_BLACK = THEME_BLACK;
    public static final String THEME_BLACK_AND_WHITE = THEME_BLACK_WHITE;

    // Default OLED Palette Tokens
    public static final int COLOR_CANVAS_OLED = 0xFF000000;
    public static final int COLOR_SURFACE = 0xFF0A0A0A;
    public static final int COLOR_SURFACE_ELEVATED = 0xFF141414;
    public static final int COLOR_SURFACE_VARIANT = 0xFF1F1F1F;
    public static final int COLOR_SURFACE_PRESSED = 0xFF2A2A2A;
    public static final int COLOR_OUTLINE = 0xFF333333;
    public static final int COLOR_DIVIDER = 0xFF1F1F1F;
    public static final int COLOR_TEXT_PRIMARY = 0xFFFFFFFF;
    public static final int COLOR_TEXT_MUTED = 0xFF8E8E93;

    // Default values
    public static final int DEFAULT_CHAR_COLOR = 0xFFFFFFFF;
    public static final int DEFAULT_ENTER_COLOR = 0xFF1F1F1F;
    public static final int DEFAULT_BUBBLE_COLOR = 0xFF141414;
    public static final boolean DEFAULT_BUBBLE_GRADIENT_ENABLED = false;
    public static final int DEFAULT_BUBBLE_GRADIENT_END_COLOR = 0xFF2A2A2A;
    public static final int DEFAULT_BUBBLE_GRADIENT_ANGLE = 90;
    public static final float DEFAULT_BUBBLE_SIZE_DP = 52.0f;
    public static final float DEFAULT_BUBBLE_OPACITY = 0.85f;
    public static final boolean DEFAULT_SHRINK_IDLE = true;
    public static final boolean DEFAULT_TERMINAL_SAFE = true;
    public static final boolean DEFAULT_HAPTICS = true;

    // Default Physical Keyboard Shortcut Keycodes (Android KeyEvent)
    public static final boolean DEFAULT_PHYSICAL_KEYBOARD_ENABLED = false;
    public static final int DEFAULT_SHORTCUT_TOGGLE_KEY = 62; // KEYCODE_SPACE (with Alt)
    public static final int DEFAULT_SHORTCUT_PTT_KEY = 138;   // KEYCODE_F8
    public static final int DEFAULT_SHORTCUT_PTT_MODIFIERS = 0;
    public static final String DEFAULT_SHORTCUT_PTT_LABEL = "F8";
    public static final int DEFAULT_SHORTCUT_SUBMIT_KEY = 66; // KEYCODE_ENTER
    public static final int DEFAULT_SHORTCUT_CANCEL_KEY = 111; // KEYCODE_ESCAPE

    private static SharedPreferences resolvePrefs(Context context) {
        if (context == null) {
            return null;
        }
        try {
            return PreferenceManager.getDefaultSharedPreferences(context);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static String getSelectedTheme(Context context) {
        SharedPreferences prefs = resolvePrefs(context);
        return prefs != null ? prefs.getString(PREF_SELECTED_THEME, THEME_OLED_BLACK) : THEME_OLED_BLACK;
    }

    public static void setSelectedTheme(Context context, String themeId) {
        SharedPreferences prefs = resolvePrefs(context);
        if (prefs != null) {
            prefs.edit().putString(PREF_SELECTED_THEME, themeId).apply();
        }
    }

    public static int getCharacterColor(Context context) {
        SharedPreferences prefs = resolvePrefs(context);
        return prefs != null ? prefs.getInt(PREF_CHAR_COLOR, DEFAULT_CHAR_COLOR) : DEFAULT_CHAR_COLOR;
    }

    public static void setCharacterColor(Context context, int color) {
        SharedPreferences prefs = resolvePrefs(context);
        if (prefs != null) {
            prefs.edit().putInt(PREF_CHAR_COLOR, color).apply();
        }
    }

    public static void resetCharacterColor(Context context) {
        SharedPreferences prefs = resolvePrefs(context);
        if (prefs != null) {
            prefs.edit().remove(PREF_CHAR_COLOR).apply();
        }
    }

    public static int getEnterButtonColor(Context context) {
        SharedPreferences prefs = resolvePrefs(context);
        return prefs != null ? prefs.getInt(PREF_ENTER_COLOR, DEFAULT_ENTER_COLOR) : DEFAULT_ENTER_COLOR;
    }

    public static void setEnterButtonColor(Context context, int color) {
        SharedPreferences prefs = resolvePrefs(context);
        if (prefs != null) {
            prefs.edit().putInt(PREF_ENTER_COLOR, color).apply();
        }
    }

    public static void resetEnterButtonColor(Context context) {
        SharedPreferences prefs = resolvePrefs(context);
        if (prefs != null) {
            prefs.edit().remove(PREF_ENTER_COLOR).apply();
        }
    }

    public static boolean isBubbleEnabled(Context context) {
        SharedPreferences prefs = resolvePrefs(context);
        return prefs != null && prefs.getBoolean(PREF_BUBBLE_ENABLED, false);
    }

    public static void setBubbleEnabled(Context context, boolean enabled) {
        SharedPreferences prefs = resolvePrefs(context);
        if (prefs != null) {
            prefs.edit().putBoolean(PREF_BUBBLE_ENABLED, enabled).apply();
        }
    }

    public static int getBubbleColor(Context context) {
        SharedPreferences prefs = resolvePrefs(context);
        return prefs != null ? prefs.getInt(PREF_BUBBLE_COLOR, DEFAULT_BUBBLE_COLOR) : DEFAULT_BUBBLE_COLOR;
    }

    public static void setBubbleColor(Context context, int color) {
        SharedPreferences prefs = resolvePrefs(context);
        if (prefs != null) {
            prefs.edit().putInt(PREF_BUBBLE_COLOR, color).apply();
        }
    }

    public static void resetBubbleColor(Context context) {
        SharedPreferences prefs = resolvePrefs(context);
        if (prefs != null) {
            prefs.edit().remove(PREF_BUBBLE_COLOR).apply();
        }
    }

    public static boolean isBubbleGradientEnabled(Context context) {
        SharedPreferences prefs = resolvePrefs(context);
        return prefs != null ? prefs.getBoolean(PREF_BUBBLE_GRADIENT_ENABLED, DEFAULT_BUBBLE_GRADIENT_ENABLED) : DEFAULT_BUBBLE_GRADIENT_ENABLED;
    }

    public static void setBubbleGradientEnabled(Context context, boolean enabled) {
        SharedPreferences prefs = resolvePrefs(context);
        if (prefs != null) {
            prefs.edit().putBoolean(PREF_BUBBLE_GRADIENT_ENABLED, enabled).apply();
        }
    }

    public static int getBubbleGradientEndColor(Context context) {
        SharedPreferences prefs = resolvePrefs(context);
        return prefs != null ? prefs.getInt(PREF_BUBBLE_GRADIENT_END_COLOR, DEFAULT_BUBBLE_GRADIENT_END_COLOR) : DEFAULT_BUBBLE_GRADIENT_END_COLOR;
    }

    public static void setBubbleGradientEndColor(Context context, int color) {
        SharedPreferences prefs = resolvePrefs(context);
        if (prefs != null) {
            prefs.edit().putInt(PREF_BUBBLE_GRADIENT_END_COLOR, color).apply();
        }
    }

    public static int getBubbleGradientAngle(Context context) {
        SharedPreferences prefs = resolvePrefs(context);
        return prefs != null ? prefs.getInt(PREF_BUBBLE_GRADIENT_ANGLE, DEFAULT_BUBBLE_GRADIENT_ANGLE) : DEFAULT_BUBBLE_GRADIENT_ANGLE;
    }

    public static void setBubbleGradientAngle(Context context, int angle) {
        SharedPreferences prefs = resolvePrefs(context);
        if (prefs != null) {
            prefs.edit().putInt(PREF_BUBBLE_GRADIENT_ANGLE, angle).apply();
        }
    }

    public static float getBubbleSizeDp(Context context) {
        SharedPreferences prefs = resolvePrefs(context);
        return prefs != null ? prefs.getFloat(PREF_BUBBLE_SIZE_DP, DEFAULT_BUBBLE_SIZE_DP) : DEFAULT_BUBBLE_SIZE_DP;
    }

    public static void setBubbleSizeDp(Context context, float sizeDp) {
        SharedPreferences prefs = resolvePrefs(context);
        if (prefs != null) {
            float clamped = Math.max(36.0f, Math.min(84.0f, sizeDp));
            prefs.edit().putFloat(PREF_BUBBLE_SIZE_DP, clamped).apply();
        }
    }

    public static void resetBubbleSize(Context context) {
        SharedPreferences prefs = resolvePrefs(context);
        if (prefs != null) {
            prefs.edit().remove(PREF_BUBBLE_SIZE_DP).apply();
        }
    }

    public static float getBubbleOpacity(Context context) {
        SharedPreferences prefs = resolvePrefs(context);
        return prefs != null ? prefs.getFloat(PREF_BUBBLE_OPACITY, DEFAULT_BUBBLE_OPACITY) : DEFAULT_BUBBLE_OPACITY;
    }

    public static void setBubbleOpacity(Context context, float opacity) {
        SharedPreferences prefs = resolvePrefs(context);
        if (prefs != null) {
            float clamped = Math.max(0.20f, Math.min(1.0f, opacity));
            prefs.edit().putFloat(PREF_BUBBLE_OPACITY, clamped).apply();
        }
    }

    public static void resetBubbleOpacity(Context context) {
        SharedPreferences prefs = resolvePrefs(context);
        if (prefs != null) {
            prefs.edit().remove(PREF_BUBBLE_OPACITY).apply();
        }
    }

    public static boolean isShrinkWhenIdle(Context context) {
        SharedPreferences prefs = resolvePrefs(context);
        return prefs != null ? prefs.getBoolean(PREF_SHRINK_IDLE, DEFAULT_SHRINK_IDLE) : DEFAULT_SHRINK_IDLE;
    }

    public static void setShrinkWhenIdle(Context context, boolean shrink) {
        SharedPreferences prefs = resolvePrefs(context);
        if (prefs != null) {
            prefs.edit().putBoolean(PREF_SHRINK_IDLE, shrink).apply();
        }
    }

    public static boolean isHapticEnabled(Context context) {
        SharedPreferences prefs = resolvePrefs(context);
        return prefs != null ? prefs.getBoolean(PREF_HAPTICS, DEFAULT_HAPTICS) : DEFAULT_HAPTICS;
    }

    public static void setHapticEnabled(Context context, boolean enabled) {
        SharedPreferences prefs = resolvePrefs(context);
        if (prefs != null) {
            prefs.edit().putBoolean(PREF_HAPTICS, enabled).apply();
        }
    }

    public static boolean isTerminalSafeMode(Context context) {
        SharedPreferences prefs = resolvePrefs(context);
        return prefs != null ? prefs.getBoolean(PREF_TERMINAL_SAFE, DEFAULT_TERMINAL_SAFE) : DEFAULT_TERMINAL_SAFE;
    }

    public static void setTerminalSafeMode(Context context, boolean safeMode) {
        SharedPreferences prefs = resolvePrefs(context);
        if (prefs != null) {
            prefs.edit().putBoolean(PREF_TERMINAL_SAFE, safeMode).apply();
        }
    }

    public static float getBubblePositionX(Context context, float defaultX) {
        SharedPreferences prefs = resolvePrefs(context);
        return prefs != null ? prefs.getFloat(PREF_BUBBLE_X, defaultX) : defaultX;
    }

    public static float getBubblePositionY(Context context, float defaultY) {
        SharedPreferences prefs = resolvePrefs(context);
        return prefs != null ? prefs.getFloat(PREF_BUBBLE_Y, defaultY) : defaultY;
    }

    public static void setBubblePosition(Context context, float x, float y) {
        SharedPreferences prefs = resolvePrefs(context);
        if (prefs != null) {
            prefs.edit().putFloat(PREF_BUBBLE_X, x).putFloat(PREF_BUBBLE_Y, y).apply();
        }
    }

    // --- Physical Keyboard & Voice Shortcut Getters/Setters ---

    public static boolean isPhysicalKeyboardEnabled(Context context) {
        SharedPreferences prefs = resolvePrefs(context);
        return prefs != null ? prefs.getBoolean(PREF_PHYSICAL_KEYBOARD_ENABLED, DEFAULT_PHYSICAL_KEYBOARD_ENABLED) : DEFAULT_PHYSICAL_KEYBOARD_ENABLED;
    }

    public static void setPhysicalKeyboardEnabled(Context context, boolean enabled) {
        SharedPreferences prefs = resolvePrefs(context);
        if (prefs != null) {
            prefs.edit().putBoolean(PREF_PHYSICAL_KEYBOARD_ENABLED, enabled).apply();
        }
    }

    public static int getShortcutToggleKey(Context context) {
        SharedPreferences prefs = resolvePrefs(context);
        return prefs != null ? prefs.getInt(PREF_SHORTCUT_TOGGLE_KEY, DEFAULT_SHORTCUT_TOGGLE_KEY) : DEFAULT_SHORTCUT_TOGGLE_KEY;
    }

    public static void setShortcutToggleKey(Context context, int keyCode) {
        SharedPreferences prefs = resolvePrefs(context);
        if (prefs != null) {
            prefs.edit().putInt(PREF_SHORTCUT_TOGGLE_KEY, keyCode).apply();
        }
    }

    public static int getShortcutPttKey(Context context) {
        SharedPreferences prefs = resolvePrefs(context);
        return prefs != null ? prefs.getInt(PREF_SHORTCUT_PTT_KEY, DEFAULT_SHORTCUT_PTT_KEY) : DEFAULT_SHORTCUT_PTT_KEY;
    }

    public static void setShortcutPttKey(Context context, int keyCode) {
        SharedPreferences prefs = resolvePrefs(context);
        if (prefs != null) {
            prefs.edit().putInt(PREF_SHORTCUT_PTT_KEY, keyCode).apply();
        }
    }

    public static int getShortcutPttModifiers(Context context) {
        SharedPreferences prefs = resolvePrefs(context);
        return prefs != null ? prefs.getInt(PREF_SHORTCUT_PTT_MODIFIERS, DEFAULT_SHORTCUT_PTT_MODIFIERS) : DEFAULT_SHORTCUT_PTT_MODIFIERS;
    }

    public static void setShortcutPttModifiers(Context context, int modifiers) {
        SharedPreferences prefs = resolvePrefs(context);
        if (prefs != null) {
            prefs.edit().putInt(PREF_SHORTCUT_PTT_MODIFIERS, modifiers).apply();
        }
    }

    public static String getShortcutPttLabel(Context context) {
        SharedPreferences prefs = resolvePrefs(context);
        return prefs != null ? prefs.getString(PREF_SHORTCUT_PTT_LABEL, DEFAULT_SHORTCUT_PTT_LABEL) : DEFAULT_SHORTCUT_PTT_LABEL;
    }

    public static void setShortcutPttLabel(Context context, String label) {
        SharedPreferences prefs = resolvePrefs(context);
        if (prefs != null) {
            prefs.edit().putString(PREF_SHORTCUT_PTT_LABEL, label).apply();
        }
    }

    public static int getShortcutSubmitKey(Context context) {
        SharedPreferences prefs = resolvePrefs(context);
        return prefs != null ? prefs.getInt(PREF_SHORTCUT_SUBMIT_KEY, DEFAULT_SHORTCUT_SUBMIT_KEY) : DEFAULT_SHORTCUT_SUBMIT_KEY;
    }

    public static void setShortcutSubmitKey(Context context, int keyCode) {
        SharedPreferences prefs = resolvePrefs(context);
        if (prefs != null) {
            prefs.edit().putInt(PREF_SHORTCUT_SUBMIT_KEY, keyCode).apply();
        }
    }

    public static String getBubbleShape(Context context) {
        SharedPreferences prefs = resolvePrefs(context);
        return prefs != null ? prefs.getString(PREF_BUBBLE_SHAPE, DEFAULT_BUBBLE_SHAPE) : DEFAULT_BUBBLE_SHAPE;
    }

    public static void setBubbleShape(Context context, String shape) {
        SharedPreferences prefs = resolvePrefs(context);
        if (prefs != null) {
            prefs.edit().putString(PREF_BUBBLE_SHAPE, shape).apply();
        }
    }

    public static int getBubbleShapeRounding(Context context) {
        SharedPreferences prefs = resolvePrefs(context);
        return prefs != null ? prefs.getInt(PREF_BUBBLE_SHAPE_ROUNDING, DEFAULT_BUBBLE_SHAPE_ROUNDING) : DEFAULT_BUBBLE_SHAPE_ROUNDING;
    }

    public static void setBubbleShapeRounding(Context context, int rounding) {
        SharedPreferences prefs = resolvePrefs(context);
        if (prefs != null) {
            prefs.edit().putInt(PREF_BUBBLE_SHAPE_ROUNDING, Math.max(0, Math.min(100, rounding))).apply();
        }
    }

    public static boolean isTextSelectionEnabled(Context context) {
        SharedPreferences prefs = resolvePrefs(context);
        return prefs != null ? prefs.getBoolean(PREF_TEXT_SELECTION_ENABLED, DEFAULT_TEXT_SELECTION_ENABLED) : DEFAULT_TEXT_SELECTION_ENABLED;
    }

    public static void setTextSelectionEnabled(Context context, boolean enabled) {
        SharedPreferences prefs = resolvePrefs(context);
        if (prefs != null) {
            prefs.edit().putBoolean(PREF_TEXT_SELECTION_ENABLED, enabled).apply();
        }
    }

    public static int getShortcutCancelKey(Context context) {
        SharedPreferences prefs = resolvePrefs(context);
        return prefs != null ? prefs.getInt(PREF_SHORTCUT_CANCEL_KEY, DEFAULT_SHORTCUT_CANCEL_KEY) : DEFAULT_SHORTCUT_CANCEL_KEY;
    }

    public static void setShortcutCancelKey(Context context, int keyCode) {
        SharedPreferences prefs = resolvePrefs(context);
        if (prefs != null) {
            prefs.edit().putInt(PREF_SHORTCUT_CANCEL_KEY, keyCode).apply();
        }
    }

    /**
     * Calculates automatic contrasting icon/text color (black or white)
     * based on W3C relative luminance.
     */
    public static int getContrastingTextColor(int backgroundColor) {
        double r = Color.red(backgroundColor) / 255.0;
        double g = Color.green(backgroundColor) / 255.0;
        double b = Color.blue(backgroundColor) / 255.0;
        double luminance = 0.299 * r + 0.587 * g + 0.114 * b;
        return luminance > 0.5 ? 0xFF000000 : 0xFFFFFFFF;
    }
}
