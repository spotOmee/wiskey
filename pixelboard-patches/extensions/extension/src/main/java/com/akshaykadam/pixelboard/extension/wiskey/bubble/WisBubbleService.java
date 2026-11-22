package com.akshaykadam.pixelboard.extension.wiskey.bubble;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.preference.PreferenceManager;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Gravity;
import android.view.WindowManager;

import com.akshaykadam.pixelboard.extension.wiskey.rambler.WiskeyRamblerBridge;
import com.akshaykadam.pixelboard.extension.wiskey.theme.WiskeyThemeManager;

/**
 * Foreground overlay service managing the floating WIS bubble.
 * Maintains window parameters, position persistence, live preference updates, and foreground resilience.
 *
 * Author: MD Hamee Ali (Wiskey Developer)
 */
public final class WisBubbleService extends Service {

    private static final String TAG = "WisBubbleService";
    private static final String CHANNEL_ID = "wiskey_bubble_channel";
    private static final int NOTIFICATION_ID = 4040;

    public static volatile boolean isRunning = false;
    private static volatile WisBubbleService instance;

    private WindowManager windowManager;
    private WindowManager.LayoutParams params;
    private WisBubbleView bubbleView;
    private SharedPreferences.OnSharedPreferenceChangeListener prefChangeListener;
    private final Handler handler = new Handler(Looper.getMainLooper());

    public static boolean isRunning() {
        return isRunning;
    }

    public static WisBubbleService getInstance() {
        return instance;
    }

    public static void setBubbleVisible(boolean visible) {
        WisBubbleService s = instance;
        if (s != null && s.bubbleView != null) {
            s.handler.post(() -> {
                if (s.bubbleView != null) {
                    s.bubbleView.setVisibility(visible ? android.view.View.VISIBLE : android.view.View.GONE);
                }
            });
        }
    }

    public static void onFocusChanged(boolean hasEditableFocus) {
        WisBubbleService s = instance;
        if (s != null && s.bubbleView != null && WiskeyThemeManager.isBubbleEnabled(s)) {
            s.handler.post(() -> {
                if (s.bubbleView != null) {
                    s.bubbleView.onEditableFocusChanged(hasEditableFocus);
                }
            });
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        isRunning = true;
        try {
            startForegroundServiceNotification();
        } catch (Throwable t) {
            Log.w(TAG, "Foreground service notification non-fatal warning", t);
        }
        initOverlay();
        registerPreferenceObserver();
        // Arm Rambler bridge context
        WiskeyRamblerBridge.getInstance().warmup(this);
    }

    private void startForegroundServiceNotification() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "Wiskey Voice Service",
                    NotificationManager.IMPORTANCE_MIN);
            channel.setDescription("Maintains the floating WIS voice bubble");
            channel.setSound(null, null);
            channel.enableVibration(false);
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) {
                nm.createNotificationChannel(channel);
            }

            Notification notification = new Notification.Builder(this, CHANNEL_ID)
                    .setContentTitle("Wiskey Voice")
                    .setContentText("WIS bubble active")
                    .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                    .build();

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                int fgsType = android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    fgsType |= android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
                }
                startForeground(NOTIFICATION_ID, notification, fgsType);
            } else {
                startForeground(NOTIFICATION_ID, notification);
            }
        }
    }

    private void initOverlay() {
        try {
            windowManager = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
            if (windowManager == null) return;

            int layoutType;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                layoutType = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
            } else {
                layoutType = WindowManager.LayoutParams.TYPE_PHONE;
            }

            params = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    layoutType,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT);

            params.gravity = Gravity.TOP | Gravity.START;
            DisplayMetrics dm = getResources().getDisplayMetrics();
            int defaultSizePx = (int) (WiskeyThemeManager.getBubbleSizeDp(this) * dm.density);
            // Spawn on the RIGHT SIDE of the screen by default
            float defaultX = dm.widthPixels - defaultSizePx - (16 * dm.density);
            float defaultY = dm.heightPixels * 0.45f;

            float storedX = WiskeyThemeManager.getBubblePositionX(this, -1f);
            float storedY = WiskeyThemeManager.getBubblePositionY(this, -1f);
            int savedX;
            int savedY;
            if (storedX < 0 || storedX < dm.widthPixels / 2) {
                savedX = (int) defaultX;
                savedY = (int) defaultY;
                WiskeyThemeManager.setBubblePosition(this, defaultX, defaultY);
            } else {
                savedX = (int) storedX;
                savedY = (int) storedY;
            }

            // Clamp initial position within safe display bounds
            params.x = Math.max(0, Math.min(savedX, dm.widthPixels - defaultSizePx));
            params.y = Math.max(0, Math.min(savedY, dm.heightPixels - defaultSizePx));

            bubbleView = new WisBubbleView(this);
            bubbleView.setDragListener(new WisBubbleView.DragListener() {
                @Override
                public void onDrag(float deltaX, float deltaY) {
                    if (params != null && bubbleView != null && windowManager != null) {
                        DisplayMetrics curDm = getResources().getDisplayMetrics();
                        int bWidth = bubbleView.getWidth() > 0 ? bubbleView.getWidth() : dp(52);
                        int bHeight = bubbleView.getHeight() > 0 ? bubbleView.getHeight() : dp(52);

                        int newX = params.x + (int) deltaX;
                        int newY = params.y + (int) deltaY;

                        // Clamp so bubble never disappears off screen
                        params.x = Math.max(-bWidth / 4, Math.min(newX, curDm.widthPixels - (bWidth * 3 / 4)));
                        params.y = Math.max(0, Math.min(newY, curDm.heightPixels - bHeight));

                        try {
                            windowManager.updateViewLayout(bubbleView, params);
                        } catch (Throwable ignored) {
                        }
                    }
                }

                @Override
                public void onDragEnd() {
                    if (params != null) {
                        WiskeyThemeManager.setBubblePosition(
                                WisBubbleService.this, params.x, params.y);
                    }
                }
            });

            bubbleView.setOnShapeChangeListener(new WisBubbleView.OnShapeChangeListener() {
                @Override
                public void onShapeChanged() {
                    if (params != null && bubbleView != null && windowManager != null) {
                        try {
                            bubbleView.measure(
                                    android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED),
                                    android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED));
                        } catch (Throwable ignored) {
                        }
                        int w = bubbleView.getMeasuredWidth();
                        int h = bubbleView.getMeasuredHeight();
                        if (w <= 0) w = dp(WiskeyThemeManager.getBubbleSizeDp(WisBubbleService.this));
                        if (h <= 0) h = w;

                        WiskeyRamblerBridge.State state = WiskeyRamblerBridge.getInstance().getCurrentState();
                        if (state == WiskeyRamblerBridge.State.IDLE) {
                            resetRestingPosition(w, h);
                        } else {
                            clampAndShiftForState(w, h);
                        }
                    }
                }
            });

            windowManager.addView(bubbleView, params);
            Log.i(TAG, "Floating WIS bubble attached to window manager at: " + params.x + ", " + params.y);
        } catch (Throwable t) {
            Log.e(TAG, "Failed to add floating bubble overlay", t);
        }
    }

    public void clampAndShiftForState(int expandedWidth, int expandedHeight) {
        if (params == null || windowManager == null || bubbleView == null) return;
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int safeMargin = dp(12);

        // Clamping against display edges so no button or pill ever clips off-screen
        if (params.x + expandedWidth > dm.widthPixels - safeMargin) {
            params.x = Math.max(safeMargin, dm.widthPixels - safeMargin - expandedWidth);
        }
        if (params.x < safeMargin) {
            params.x = safeMargin;
        }
        if (params.y + expandedHeight > dm.heightPixels - safeMargin) {
            params.y = Math.max(safeMargin, dm.heightPixels - safeMargin - expandedHeight);
        }
        if (params.y < safeMargin) {
            params.y = safeMargin;
        }

        try {
            windowManager.updateViewLayout(bubbleView, params);
        } catch (Throwable ignored) {
        }
    }

    public void resetRestingPosition(int idleWidth, int idleHeight) {
        if (params == null || windowManager == null || bubbleView == null) return;
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int safeMargin = dp(12);
        float storedX = WiskeyThemeManager.getBubblePositionX(this, -1f);
        if (storedX >= 0) {
            params.x = Math.max(safeMargin, Math.min((int) storedX, dm.widthPixels - safeMargin - idleWidth));
        }
        float storedY = WiskeyThemeManager.getBubblePositionY(this, -1f);
        if (storedY >= 0) {
            params.y = Math.max(safeMargin, Math.min((int) storedY, dm.heightPixels - safeMargin - idleHeight));
        }
        try {
            windowManager.updateViewLayout(bubbleView, params);
        } catch (Throwable ignored) {
        }
    }

    private void registerPreferenceObserver() {
        try {
            SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(this);
            prefChangeListener = (sharedPreferences, key) -> {
                if (key == null) return;
                if (key.startsWith("wiskey_bubble_") || key.equals(WiskeyThemeManager.PREF_SHRINK_IDLE)) {
                    handler.post(() -> {
                        if (bubbleView != null) {
                            bubbleView.applyAppearancePreferences();
                            bubbleView.requestLayout();
                            if (windowManager != null && params != null) {
                                try {
                                    windowManager.updateViewLayout(bubbleView, params);
                                } catch (Throwable ignored) {
                                }
                            }
                        }
                    });
                }
            };
            prefs.registerOnSharedPreferenceChangeListener(prefChangeListener);
        } catch (Throwable t) {
            Log.w(TAG, "Failed to register preference observer", t);
        }
    }

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (!WiskeyThemeManager.isBubbleEnabled(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !android.provider.Settings.canDrawOverlays(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        if (instance == this) {
            instance = null;
        }
        isRunning = false;
        try {
            WiskeyRamblerBridge.getInstance().cancelSession(this, 0);
        } catch (Throwable ignored) {
        }
        if (prefChangeListener != null) {
            try {
                PreferenceManager.getDefaultSharedPreferences(this)
                        .unregisterOnSharedPreferenceChangeListener(prefChangeListener);
            } catch (Throwable ignored) {
            }
        }
        if (windowManager != null && bubbleView != null) {
            try {
                windowManager.removeView(bubbleView);
            } catch (Throwable ignored) {
            }
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
