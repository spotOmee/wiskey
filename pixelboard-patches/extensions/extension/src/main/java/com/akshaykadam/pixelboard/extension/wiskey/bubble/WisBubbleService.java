package com.akshaykadam.pixelboard.extension.wiskey.bubble;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.WindowManager;

import com.akshaykadam.pixelboard.extension.wiskey.theme.WiskeyThemeManager;

/**
 * Foreground overlay service managing the floating WIS bubble.
 * Maintains window parameters, position persistence, and foreground resilience.
 *
 * Author: MD Hamee Ali (Wiskey Developer)
 */
public final class WisBubbleService extends Service {

    private static final String TAG = "WisBubbleService";
    private static final String CHANNEL_ID = "wiskey_bubble_channel";
    private static final int NOTIFICATION_ID = 4040;

    private WindowManager windowManager;
    private WindowManager.LayoutParams params;
    private WisBubbleView bubbleView;
    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override
    public void onCreate() {
        super.onCreate();
        startForegroundServiceNotification();
        initOverlay();
    }

    private void startForegroundServiceNotification() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "Wiskey Voice Service",
                    NotificationManager.IMPORTANCE_MIN);
            channel.setDescription("Maintains the floating WIS voice bubble");
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) {
                nm.createNotificationChannel(channel);
            }

            Notification notification = new Notification.Builder(this, CHANNEL_ID)
                    .setContentTitle("Wiskey Voice")
                    .setContentText("WIS bubble active")
                    .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                    .build();
            startForeground(NOTIFICATION_ID, notification);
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
            android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
            int defaultSizePx = (int) (WiskeyThemeManager.getBubbleSizeDp(this) * dm.density);
            float defaultX = dm.widthPixels - defaultSizePx - (16 * dm.density);
            float defaultY = dm.heightPixels * 0.45f;
            params.x = (int) WiskeyThemeManager.getBubblePositionX(this, defaultX);
            params.y = (int) WiskeyThemeManager.getBubblePositionY(this, defaultY);

            bubbleView = new WisBubbleView(this);
            bubbleView.setDragListener(new WisBubbleView.DragListener() {
                @Override
                public void onDrag(float deltaX, float deltaY) {
                    if (params != null && bubbleView != null && windowManager != null) {
                        params.x += (int) deltaX;
                        params.y += (int) deltaY;
                        windowManager.updateViewLayout(bubbleView, params);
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
                            windowManager.updateViewLayout(bubbleView, params);
                        } catch (Throwable ignored) {
                        }
                    }
                }
            });

            windowManager.addView(bubbleView, params);
            Log.i(TAG, "Floating WIS bubble added to window manager at: " + params.x + ", " + params.y);
        } catch (Throwable t) {
            Log.e(TAG, "Failed to add floating bubble overlay", t);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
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
