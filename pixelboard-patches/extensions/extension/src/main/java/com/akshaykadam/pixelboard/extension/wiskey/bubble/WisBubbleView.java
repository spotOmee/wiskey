package com.akshaykadam.pixelboard.extension.wiskey.bubble;

import android.Manifest;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Build;
import android.util.AttributeSet;
import android.util.Log;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.Toast;

import com.akshaykadam.pixelboard.extension.wiskey.haptics.WiskeyHapticFeedback;
import com.akshaykadam.pixelboard.extension.wiskey.rambler.WiskeyRamblerBridge;
import com.akshaykadam.pixelboard.extension.wiskey.theme.WiskeyThemeManager;

/**
 * Custom floating WIS bubble view with Apple HIG aesthetics.
 * Handles compact idle rendering, expanded recording pill, waveform animation,
 * continuous sizing, opacity, solid and gradient appearance, and push-to-talk/tap gestures.
 *
 * Guaranteed 100% silent interaction: system sound effects completely disabled.
 *
 * Author: MD Hamee Ali (Wiskey Developer)
 */
public final class WisBubbleView extends View {

    public interface DragListener {
        void onDrag(float deltaX, float deltaY);
        void onDragEnd();
    }

    public interface OnShapeChangeListener {
        void onShapeChanged();
    }

    private static final long HOLD_THRESHOLD_MS = 250;

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint wavePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bounds = new RectF();

    private DragListener dragListener;
    private OnShapeChangeListener shapeChangeListener;
    private final int touchSlop;

    private float initialTouchX;
    private float initialTouchY;
    private float lastTouchX;
    private float lastTouchY;
    private boolean isDragging = false;
    private boolean isHolding = false;
    private long touchDownTime = 0;

    private float pulseScale = 1.0f;
    private ValueAnimator pulseAnimator;

    private final WiskeyRamblerBridge.SessionCallback bridgeCallback = new WiskeyRamblerBridge.SessionCallback() {
        @Override
        public void onStateChanged(final WiskeyRamblerBridge.State newState) {
            post(new Runnable() {
                @Override
                public void run() {
                    if (newState == WiskeyRamblerBridge.State.IDLE ||
                        newState == WiskeyRamblerBridge.State.COMPLETED ||
                        newState == WiskeyRamblerBridge.State.CANCELLED ||
                        newState == WiskeyRamblerBridge.State.FAILED) {
                        stopPulsing();
                    } else if (newState == WiskeyRamblerBridge.State.RECORDING_TAP ||
                               newState == WiskeyRamblerBridge.State.RECORDING_HOLD) {
                        startPulsing();
                    }
                    notifyShapeChanged();
                }
            });
        }

        @Override
        public void onRmsChanged(float rmsDb) {}

        @Override
        public void onTranscriptReady(String transcript) {}

        @Override
        public void onError(String errorReason) {}
    };

    private boolean checkAudioPermissionContextual() {
        Context context = getContext();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                    == PackageManager.PERMISSION_GRANTED) {
                return true;
            }
        } else {
            return true;
        }
        WiskeyHapticFeedback.rejection(context);
        Toast.makeText(context, "Microphone permission required for voice dictation", Toast.LENGTH_SHORT).show();
        try {
            Intent intent = new Intent(context, Class.forName("com.wiskey.MainActivity"));
            intent.setAction("com.wiskey.REQUEST_AUDIO_PERMISSION");
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            context.startActivity(intent);
        } catch (Throwable t) {
            Log.e("WisBubbleView", "Failed to launch contextual audio permission request", t);
        }
        return false;
    }

    private final Runnable longPressRunnable = new Runnable() {
        @Override
        public void run() {
            if (!isDragging) {
                if (!checkAudioPermissionContextual()) {
                    return;
                }
                isHolding = true;
                WiskeyRamblerBridge.getInstance().startHoldSession(getContext(), null);
                startPulsing();
                notifyShapeChanged();
            }
        }
    };

    public WisBubbleView(Context context) {
        this(context, null);
    }

    public WisBubbleView(Context context, AttributeSet attrs) {
        super(context, attrs);
        touchSlop = (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, 20f, context.getResources().getDisplayMetrics());
        setSoundEffectsEnabled(false);
        initPaints();
    }

    public void setDragListener(DragListener listener) {
        this.dragListener = listener;
    }

    public void setOnShapeChangeListener(OnShapeChangeListener listener) {
        this.shapeChangeListener = listener;
    }

    public void applyAppearancePreferences() {
        requestLayout();
        invalidate();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        setSoundEffectsEnabled(false);
        WiskeyRamblerBridge.getInstance().registerSessionCallback(bridgeCallback);
    }

    @Override
    protected void onDetachedFromWindow() {
        WiskeyRamblerBridge.getInstance().unregisterSessionCallback(bridgeCallback);
        stopPulsing();
        super.onDetachedFromWindow();
    }

    private void notifyShapeChanged() {
        requestLayout();
        invalidate();
        if (shapeChangeListener != null) {
            shapeChangeListener.onShapeChanged();
        }
    }

    private void initPaints() {
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(dp(1.5f));
        strokePaint.setColor(0x33FFFFFF);

        iconPaint.setStyle(Paint.Style.STROKE);
        iconPaint.setStrokeCap(Paint.Cap.ROUND);
        iconPaint.setStrokeWidth(dp(2.2f));

        wavePaint.setStyle(Paint.Style.FILL);
        wavePaint.setColor(0x44FFFFFF);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        WiskeyRamblerBridge.State state = WiskeyRamblerBridge.getInstance().getCurrentState();
        int baseSize = dp(WiskeyThemeManager.getBubbleSizeDp(getContext()));
        int width;
        int height = baseSize;

        if (state == WiskeyRamblerBridge.State.RECORDING_TAP || state == WiskeyRamblerBridge.State.RECORDING_HOLD) {
            width = (int) (baseSize * 2.8f); // Expanded interaction pill
        } else {
            width = baseSize; // Compact circle
        }

        setMeasuredDimension(width, height);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        Context ctx = getContext();
        int bubbleColor = WiskeyThemeManager.getBubbleColor(ctx);
        float opacity = WiskeyThemeManager.getBubbleOpacity(ctx);
        boolean isGradient = WiskeyThemeManager.isBubbleGradientEnabled(ctx);
        int contrastingColor = WiskeyThemeManager.getContrastingTextColor(bubbleColor);

        if (isGradient) {
            int endColor = WiskeyThemeManager.getBubbleGradientEndColor(ctx);
            int angle = WiskeyThemeManager.getBubbleGradientAngle(ctx);
            float x0 = 0, y0 = 0, x1 = 0, y1 = h;
            if (angle == 0) {
                x0 = 0; y0 = 0; x1 = w; y1 = 0;
            } else if (angle == 45) {
                x0 = 0; y0 = h; x1 = w; y1 = 0;
            } else if (angle == 90) {
                x0 = 0; y0 = 0; x1 = 0; y1 = h;
            } else if (angle == 135) {
                x0 = 0; y0 = 0; x1 = w; y1 = h;
            }
            LinearGradient gradient = new LinearGradient(
                    x0, y0, x1, y1, bubbleColor, endColor, Shader.TileMode.CLAMP);
            bgPaint.setShader(gradient);
        } else {
            bgPaint.setShader(null);
            bgPaint.setColor(bubbleColor);
        }
        bgPaint.setAlpha((int) (opacity * 255));

        strokePaint.setColor(contrastingColor == 0xFFFFFFFF ? 0x2AFFFFFF : 0x2A000000);
        iconPaint.setColor(contrastingColor);

        bounds.set(dp(2), dp(2), w - dp(2), h - dp(2));
        float radius = bounds.height() / 2.0f;
        canvas.drawRoundRect(bounds, radius, radius, bgPaint);
        canvas.drawRoundRect(bounds, radius, radius, strokePaint);

        WiskeyRamblerBridge.State state = WiskeyRamblerBridge.getInstance().getCurrentState();
        if (state == WiskeyRamblerBridge.State.RECORDING_TAP || state == WiskeyRamblerBridge.State.RECORDING_HOLD) {
            drawExpandedPill(canvas, w, h, contrastingColor);
        } else {
            drawCompactMic(canvas, w / 2.0f, h / 2.0f, contrastingColor);
        }
    }

    private void drawCompactMic(Canvas canvas, float cx, float cy, int color) {
        float r = dp(7);
        // Mic capsule
        canvas.drawRoundRect(cx - r * 0.6f, cy - r * 1.2f, cx + r * 0.6f, cy + r * 0.4f, r * 0.6f, r * 0.6f, iconPaint);
        // Cradle arc
        canvas.drawArc(cx - r * 1.1f, cy - r * 0.6f, cx + r * 1.1f, cy + r * 0.9f, 0, 180, false, iconPaint);
        // Base stem
        canvas.drawLine(cx, cy + r * 0.9f, cx, cy + r * 1.6f, iconPaint);
    }

    private void drawExpandedPill(Canvas canvas, int w, int h, int color) {
        float cy = h / 2.0f;

        // Left button: Cancel '✕'
        float x1 = dp(24);
        float size = dp(7);
        canvas.drawLine(x1 - size, cy - size, x1 + size, cy + size, iconPaint);
        canvas.drawLine(x1 + size, cy - size, x1 - size, cy + size, iconPaint);

        // Center: Restrained pulsing waveform
        float cx = w / 2.0f;
        float waveW = dp(4) * pulseScale;
        float waveH = dp(14) * pulseScale;
        canvas.drawRoundRect(cx - waveW / 2, cy - waveH / 2, cx + waveW / 2, cy + waveH / 2, dp(2), dp(2), iconPaint);
        canvas.drawRoundRect(cx - dp(10) - waveW / 2, cy - waveH * 0.6f / 2, cx - dp(10) + waveW / 2, cy + waveH * 0.6f / 2, dp(2), dp(2), iconPaint);
        canvas.drawRoundRect(cx + dp(10) - waveW / 2, cy - waveH * 0.6f / 2, cx + dp(10) + waveW / 2, cy + waveH * 0.6f / 2, dp(2), dp(2), iconPaint);

        // Right button: Done Checkmark '✓'
        float x2 = w - dp(24);
        canvas.drawLine(x2 - dp(8), cy, x2 - dp(2), cy + dp(6), iconPaint);
        canvas.drawLine(x2 - dp(2), cy + dp(6), x2 + dp(8), cy - dp(6), iconPaint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        float x = event.getRawX();
        float y = event.getRawY();

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                initialTouchX = x;
                initialTouchY = y;
                lastTouchX = x;
                lastTouchY = y;
                isDragging = false;
                isHolding = false;
                touchDownTime = System.currentTimeMillis();

                WiskeyRamblerBridge.State st = WiskeyRamblerBridge.getInstance().getCurrentState();
                if (st == WiskeyRamblerBridge.State.IDLE) {
                    postDelayed(longPressRunnable, HOLD_THRESHOLD_MS);
                }
                return true;

            case MotionEvent.ACTION_MOVE:
                float dx = x - lastTouchX;
                float dy = y - lastTouchY;
                float totalDx = Math.abs(x - initialTouchX);
                float totalDy = Math.abs(y - initialTouchY);

                if (!isDragging && (totalDx > touchSlop || totalDy > touchSlop)) {
                    isDragging = true;
                    removeCallbacks(longPressRunnable);
                }

                if (isDragging && dragListener != null) {
                    dragListener.onDrag(dx, dy);
                    lastTouchX = x;
                    lastTouchY = y;
                }
                return true;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                removeCallbacks(longPressRunnable);

                if (isDragging) {
                    if (dragListener != null) {
                        dragListener.onDragEnd();
                    }
                    isDragging = false;
                    return true;
                }

                if (isHolding) {
                    isHolding = false;
                    stopPulsing();
                    WiskeyRamblerBridge.getInstance().finalizeSession(getContext(), 0);
                    notifyShapeChanged();
                    return true;
                }

                // Clean tap handling
                handleTap(event.getX(), event.getY());
                return true;
        }
        return super.onTouchEvent(event);
    }

    private void handleTap(float touchX, float touchY) {
        WiskeyRamblerBridge bridge = WiskeyRamblerBridge.getInstance();
        WiskeyRamblerBridge.State state = bridge.getCurrentState();

        if (state == WiskeyRamblerBridge.State.IDLE) {
            if (!checkAudioPermissionContextual()) {
                return;
            }
            bridge.startTapSession(getContext(), null);
            startPulsing();
        } else if (state == WiskeyRamblerBridge.State.RECORDING_TAP) {
            // Check if left (Cancel ✕) or right (Done ✓) tapped
            if (touchX < dp(48)) {
                // Cancel
                bridge.cancelSession(getContext(), 0);
                stopPulsing();
            } else if (touchX > getWidth() - dp(48)) {
                // Done
                bridge.finalizeSession(getContext(), 0);
                stopPulsing();
            } else {
                // Tapping center wave also submits/finalizes
                bridge.finalizeSession(getContext(), 0);
                stopPulsing();
            }
        }
        notifyShapeChanged();
    }

    private void startPulsing() {
        if (pulseAnimator != null) pulseAnimator.cancel();
        pulseAnimator = ValueAnimator.ofFloat(0.85f, 1.25f);
        pulseAnimator.setDuration(600);
        pulseAnimator.setRepeatMode(ValueAnimator.REVERSE);
        pulseAnimator.setRepeatCount(ValueAnimator.INFINITE);
        pulseAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                pulseScale = (Float) animation.getAnimatedValue();
                invalidate();
            }
        });
        pulseAnimator.start();
    }

    private void stopPulsing() {
        if (pulseAnimator != null) {
            pulseAnimator.cancel();
            pulseAnimator = null;
        }
        pulseScale = 1.0f;
    }

    private int dp(float value) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics());
    }
}
