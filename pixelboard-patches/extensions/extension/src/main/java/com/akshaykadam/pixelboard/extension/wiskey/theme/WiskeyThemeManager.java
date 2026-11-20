package com.akshaykadam.pixelboard.extension.wiskey.theme;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.preference.PreferenceManager;

/**
 * OLED-first theme management and independent color customization for Wiskey.
 * Supports 4 monochrome presets plus 3 independent user color overrides
 * (Character legends, Enter key, and Floating WIS bubble).
 *
 * Author: MD Hamee Ali (Wiskey Developer)
 */
public final class WiskeyThemeManager {

    public static final String PREF_SELECTED_THEME = "wiskey_selected_theme";
    public static final String PREF_CHAR_COLOR = "wiskey_char_color";
    public static final String PREF_ENTER_COLOR = "wiskey_enter_color";
    public static final String PREF_BUBBLE_COLOR = "wiskey_bubble_color";
    public static final String PREF_BUBBLE_SIZE_DP = "wiskey_bubble_size_dp";
    public static final String PREF_BUBBLE_OPACITY = "wiskey_bubble_opacity";
    public static final String PREF_SHRINK_IDLE = "wiskey_shrink_idle";
    public static final String PREF_HAPTICS = "wiskey_haptics";
    public static final String PREF_TERMINAL_SAFE = "wiskey_terminal_safe_mode";
    public static final String PREF_BUBBLE_X = "wiskey_bubble_x";
    public static final String PREF_BUBBLE_Y = "wiskey_bubble_y";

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
    public static final float DEFAULT_BUBBLE_SIZE_DP = 52.0f;
    public static final float DEFAULT_BUBBLE_OPACITY = 0.85f;
    public static final boolean DEFAULT_SHRINK_IDLE = true;
    public static final boolean DEFAULT_TERMINAL_SAFE = true;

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

    public static float getBubbleSizeDp(Context context) {
        SharedPreferences prefs = resolvePrefs(context);
        return prefs != null ? prefs.getFloat(PREF_BUBBLE_SIZE_DP, DEFAULT_BUBBLE_SIZE_DP) : DEFAULT_BUBBLE_SIZE_DP;
    }

    public static void setBubbleSizeDp(Context context, float sizeDp) {
        SharedPreferences prefs = resolvePrefs(context);
        if (prefs != null) {
            prefs.edit().putFloat(PREF_BUBBLE_SIZE_DP, sizeDp).apply();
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
