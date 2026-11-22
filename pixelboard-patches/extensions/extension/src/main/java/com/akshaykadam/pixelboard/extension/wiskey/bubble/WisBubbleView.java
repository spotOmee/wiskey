package com.akshaykadam.pixelboard.extension.wiskey.bubble;

import android.Manifest;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.util.Log;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.widget.Toast;

import com.akshaykadam.pixelboard.extension.wiskey.haptics.WiskeyHapticFeedback;
import com.akshaykadam.pixelboard.extension.wiskey.rambler.WiskeyRamblerBridge;
import com.akshaykadam.pixelboard.extension.wiskey.theme.WiskeyThemeManager;

import java.io.InputStream;

/**
 * Floating Whisper Bubble View (Wispr Flow style).
 *
 * Implements:
 * - App icon rendering inside bubble with continuous corner radius interpolation
 * - Idle ambient horizontal wave animation
 * - Live 7-bar voice-reactive equalizer waveform animation reading real-time audio amplitude
 * - Dual interaction modes: Press-and-Hold (compact pill) and Tap-to-Talk (3-part [X] [Wave] [✓] pill)
 * - Auto-show on editable text focus, auto-hide when not typing
 * - Listening… / Processing… status labels
 * - Compact Review panel with recognized text, "Yes" (commit once), and "Cut" (discard) buttons
 * - External mouse right-click = Confirm/Yes; left-click on Cut = Discard
 * - 100% silent interaction: zero click sounds, beeps, or chimes.
 *
 * Author: MD Hamee Ali (Wiskey Developer)
 */
public final class WisBubbleView extends View {

    private static final String TAG = "WisBubbleView";
    private static final long HOLD_THRESHOLD_MS = 250;

    public interface DragListener {
        void onDrag(float deltaX, float deltaY);
        void onDragEnd();
    }

    public interface OnShapeChangeListener {
        void onShapeChanged();
    }

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint btnPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint btnTextPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);

    private final RectF bubbleBounds = new RectF();
    private final RectF logoBounds = new RectF();
    private final RectF statusBounds = new RectF();
    private final RectF reviewCardBounds = new RectF();
    private final RectF yesButtonRect = new RectF();
    private final RectF cutButtonRect = new RectF();
    private final RectF tapPillBounds = new RectF();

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

    private Bitmap logoBitmap = null;

    // Ambient Wave Animation (Idle State)
    private float ambientPhase = 0.0f;
    private ValueAnimator ambientAnimator;

    // Voice-Reactive Equalizer (Listening State)
    private float currentAudioLevel = 0.0f;
    private float targetAudioLevel = 0.0f;
    private long lastRmsUpdateTime = 0;
    private ValueAnimator audioLevelAnimator;

    private final WiskeyRamblerBridge.SessionCallback bridgeCallback = new WiskeyRamblerBridge.SessionCallback() {
        @Override
        public void onStateChanged(final WiskeyRamblerBridge.State newState) {
            post(() -> {
                if (newState == WiskeyRamblerBridge.State.IDLE ||
                    newState == WiskeyRamblerBridge.State.COMPLETED ||
                    newState == WiskeyRamblerBridge.State.CANCELLED ||
                    newState == WiskeyRamblerBridge.State.FAILED) {
                    stopAudioLevelAnimation();
                    startAmbientAnimation();
                } else if (newState == WiskeyRamblerBridge.State.RECORDING_TAP ||
                           newState == WiskeyRamblerBridge.State.RECORDING_HOLD) {
                    stopAmbientAnimation();
                    startAudioLevelAnimation();
                } else if (newState == WiskeyRamblerBridge.State.PROCESSING) {
                    stopAudioLevelAnimation();
                    stopAmbientAnimation();
                }
                notifyShapeChanged();
            });
        }

        @Override
        public void onRmsChanged(float rmsDb) {
            lastRmsUpdateTime = SystemClock.uptimeMillis();
            // Map rmsDb to normalized 0.05f .. 1.0f range
            float normalized;
            if (rmsDb < -20f) {
                normalized = 0.05f;
            } else if (rmsDb < 0f) {
                normalized = 0.05f + (rmsDb + 20f) / 20f * 0.45f;
            } else {
                normalized = 0.50f + Math.min(rmsDb / 12f, 1.0f) * 0.50f;
            }
            targetAudioLevel = Math.max(0.05f, Math.min(1.0f, normalized));
        }

        @Override
        public void onTranscriptReady(String transcript) {
            post(() -> notifyShapeChanged());
        }

        @Override
        public void onError(String errorReason) {}
    };

    public WisBubbleView(Context context) {
        this(context, null);
    }

    public WisBubbleView(Context context, AttributeSet attrs) {
        super(context, attrs);
        touchSlop = (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, 16f, context.getResources().getDisplayMetrics());
        setSoundEffectsEnabled(false);
        initPaints();
        ensureLogoLoaded();
        startAmbientAnimation();
    }

    public void setDragListener(DragListener listener) {
        this.dragListener = listener;
    }

    public void setOnShapeChangeListener(OnShapeChangeListener listener) {
        this.shapeChangeListener = listener;
    }

    public void applyAppearancePreferences() {
        ensureLogoLoaded();
        requestLayout();
        invalidate();
    }

    public void onEditableFocusChanged(boolean hasEditableFocus) {
        WiskeyRamblerBridge.State state = WiskeyRamblerBridge.getInstance().getCurrentState();
        // Never hide during an active voice session
        if (state != WiskeyRamblerBridge.State.IDLE) {
            setVisibility(View.VISIBLE);
            return;
        }

        // If currently focused inside Wiskey app itself (e.g. settings dashboard), keep visible
        try {
            Context ctx = getContext();
            String activePkg = WiskeyRamblerBridge.getInstance().getActivePackageName();
            if (ctx.getPackageName().equals(activePkg)) {
                setVisibility(View.VISIBLE);
                return;
            }
        } catch (Throwable ignored) {
        }

        // Auto-show when an editable text field has focus; auto-hide when not typing
        if (hasEditableFocus) {
            if (getVisibility() != View.VISIBLE) {
                setVisibility(View.VISIBLE);
                notifyShapeChanged();
            }
        } else {
            if (getVisibility() != View.GONE) {
                setVisibility(View.GONE);
            }
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        setSoundEffectsEnabled(false);
        WiskeyRamblerBridge.getInstance().registerSessionCallback(bridgeCallback);
        startAmbientAnimation();
    }

    @Override
    protected void onDetachedFromWindow() {
        WiskeyRamblerBridge.getInstance().unregisterSessionCallback(bridgeCallback);
        stopAmbientAnimation();
        stopAudioLevelAnimation();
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
        strokePaint.setStrokeWidth(dp(1.2f));

        iconPaint.setStyle(Paint.Style.STROKE);
        iconPaint.setStrokeCap(Paint.Cap.ROUND);
        iconPaint.setStrokeWidth(dp(2.0f));

        textPaint.setTextSize(dp(13));
        textPaint.setColor(Color.WHITE);
        textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));

        btnTextPaint.setTextSize(dp(12));
        btnTextPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        btnTextPaint.setTextAlign(Paint.Align.CENTER);
    }

    private void ensureLogoLoaded() {
        if (logoBitmap != null) return;
        Context ctx = getContext();

        // 1. Try loading 90893.png from assets
        try {
            InputStream is = ctx.getAssets().open("90893.png");
            logoBitmap = BitmapFactory.decodeStream(is);
            if (is != null) is.close();
            if (logoBitmap != null) return;
        } catch (Throwable ignored) {
        }

        // 2. Try loading app_icon.png from assets
        try {
            InputStream is = ctx.getAssets().open("app_icon.png");
            logoBitmap = BitmapFactory.decodeStream(is);
            if (is != null) is.close();
            if (logoBitmap != null) return;
        } catch (Throwable ignored) {
        }

        // 3. Fallback to package application icon
        try {
            Drawable appIcon = ctx.getPackageManager().getApplicationIcon(ctx.getPackageName());
            if (appIcon != null) {
                int size = dp(64);
                Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
                Canvas c = new Canvas(b);
                appIcon.setBounds(0, 0, size, size);
                appIcon.draw(c);
                logoBitmap = b;
            }
        } catch (Throwable t) {
            Log.w(TAG, "Could not load application icon", t);
        }
    }

    private void startAmbientAnimation() {
        if (ambientAnimator != null) return;
        ambientAnimator = ValueAnimator.ofFloat(0.0f, (float) (2 * Math.PI));
        ambientAnimator.setDuration(2600);
        ambientAnimator.setInterpolator(new LinearInterpolator());
        ambientAnimator.setRepeatCount(ValueAnimator.INFINITE);
        ambientAnimator.setRepeatMode(ValueAnimator.RESTART);
        ambientAnimator.addUpdateListener(animation -> {
            ambientPhase = (Float) animation.getAnimatedValue();
            WiskeyRamblerBridge.State st = WiskeyRamblerBridge.getInstance().getCurrentState();
            if (st == WiskeyRamblerBridge.State.IDLE) {
                invalidate();
            }
        });
        ambientAnimator.start();
    }

    private void stopAmbientAnimation() {
        if (ambientAnimator != null) {
            ambientAnimator.cancel();
            ambientAnimator = null;
        }
    }

    private void startAudioLevelAnimation() {
        if (audioLevelAnimator != null) return;
        audioLevelAnimator = ValueAnimator.ofFloat(0.0f, 1.0f);
        audioLevelAnimator.setDuration(1000);
        audioLevelAnimator.setRepeatCount(ValueAnimator.INFINITE);
        audioLevelAnimator.addUpdateListener(animation -> {
            WiskeyRamblerBridge.State st = WiskeyRamblerBridge.getInstance().getCurrentState();
            if (st == WiskeyRamblerBridge.State.RECORDING_TAP || st == WiskeyRamblerBridge.State.RECORDING_HOLD) {
                long now = SystemClock.uptimeMillis();
                if (now - lastRmsUpdateTime > 180) {
                    // Acoustic cadence fallback when RMS callback is paused
                    float t = (now % 1000) / 1000.0f;
                    targetAudioLevel = 0.25f + 0.55f * (float) (0.5 * Math.sin(t * 2 * Math.PI) + 0.5 * Math.sin(t * 4 * Math.PI));
                }
                // Brisk attack (0.35f) and smooth decay (0.12f)
                float attack = 0.35f;
                float decay = 0.12f;
                float factor = (targetAudioLevel > currentAudioLevel) ? attack : decay;
                currentAudioLevel += (targetAudioLevel - currentAudioLevel) * factor;
                invalidate();
            }
        });
        audioLevelAnimator.start();
    }

    private void stopAudioLevelAnimation() {
        if (audioLevelAnimator != null) {
            audioLevelAnimator.cancel();
            audioLevelAnimator = null;
        }
        currentAudioLevel = 0.0f;
        targetAudioLevel = 0.0f;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        Context ctx = getContext();
        int baseSize = dp(WiskeyThemeManager.getBubbleSizeDp(ctx));
        WiskeyRamblerBridge.State state = WiskeyRamblerBridge.getInstance().getCurrentState();

        int width = baseSize;
        int height = baseSize;

        if (state == WiskeyRamblerBridge.State.RECORDING_HOLD) {
            width = baseSize + dp(120); // Compact listening pill [ Logo + Equalizer + "Listening…" ]
        } else if (state == WiskeyRamblerBridge.State.RECORDING_TAP) {
            width = Math.max(dp(220), baseSize + dp(170)); // 3-part monochrome pill [ X ] [ Wave ] [ ✓ ]
            height = Math.max(baseSize, dp(54));
        } else if (state == WiskeyRamblerBridge.State.PROCESSING) {
            width = baseSize + dp(120); // Bubble + "Processing…" pill
        } else if (state == WiskeyRamblerBridge.State.REVIEW) {
            width = Math.max(dp(230), baseSize + dp(180)); // Bubble + Review card
            height = Math.max(baseSize, dp(76));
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
        int baseSize = dp(WiskeyThemeManager.getBubbleSizeDp(ctx));
        float opacity = WiskeyThemeManager.getBubbleOpacity(ctx);
        int bubbleColor = WiskeyThemeManager.getBubbleColor(ctx);

        WiskeyRamblerBridge.State state = WiskeyRamblerBridge.getInstance().getCurrentState();

        // 1. Draw Bubble Shape (Left circular/squircle region)
        float bPad = dp(2);
        bubbleBounds.set(bPad, bPad, baseSize - bPad, baseSize - bPad);

        float maxRadius = bubbleBounds.height() / 2.0f;
        float minRadius = dp(8f);
        int rounding = WiskeyThemeManager.getBubbleShapeRounding(ctx);
        float radius = minRadius + (maxRadius - minRadius) * (rounding / 100.0f);

        bgPaint.setColor(bubbleColor);
        bgPaint.setAlpha((int) (opacity * 255));
        canvas.drawRoundRect(bubbleBounds, radius, radius, bgPaint);

        strokePaint.setColor(0x33FFFFFF);
        canvas.drawRoundRect(bubbleBounds, radius, radius, strokePaint);

        // 2. Draw App Logo Inside Bubble
        float logoPad = dp(10);
        logoBounds.set(bubbleBounds.left + logoPad, bubbleBounds.top + logoPad,
                bubbleBounds.right - logoPad, bubbleBounds.bottom - logoPad);
        float logoAlpha = (state == WiskeyRamblerBridge.State.RECORDING_TAP || state == WiskeyRamblerBridge.State.RECORDING_HOLD) ? 0.35f : 1.0f;
        drawLogo(canvas, logoBounds, logoAlpha);

        // 3. Ambient Wave Lines (IDLE state)
        if (state == WiskeyRamblerBridge.State.IDLE) {
            drawAmbientWaves(canvas, bubbleBounds);
        }

        // 4. Draw State-Specific Overlays & Pills
        if (state == WiskeyRamblerBridge.State.RECORDING_HOLD) {
            // Draw Equalizer over center of bubble
            drawEqualizer(canvas, bubbleBounds.centerX(), bubbleBounds.centerY());
            // Draw "Listening…" status pill to the right
            drawStatusPill(canvas, baseSize + dp(8), dp(8), w - dp(8), baseSize - dp(8), "Listening…", 0xFFFFFFFF);
        } else if (state == WiskeyRamblerBridge.State.RECORDING_TAP) {
            // Draw 3-part monochrome pill: [ X ] [ Equalizer + Listening… ] [ ✓ ]
            drawTapRecordingPill(canvas, baseSize + dp(8), dp(4), w - dp(4), h - dp(4));
        } else if (state == WiskeyRamblerBridge.State.PROCESSING) {
            // Draw "Processing…" status pill to the right
            drawStatusPill(canvas, baseSize + dp(8), dp(8), w - dp(8), baseSize - dp(8), "Processing…", 0xFF8E8E93);
        } else if (state == WiskeyRamblerBridge.State.REVIEW) {
            // Draw Review card to the right
            drawReviewCard(canvas, baseSize + dp(8), dp(2), w - dp(2), h - dp(2));
        }
    }

    private void drawAmbientWaves(Canvas canvas, RectF bounds) {
        Paint wavePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        wavePaint.setStyle(Paint.Style.STROKE);
        wavePaint.setStrokeWidth(dp(1.2f));
        wavePaint.setColor(0x33FFFFFF);
        wavePaint.setStrokeCap(Paint.Cap.ROUND);

        float cx = bounds.centerX();
        float cy = bounds.centerY();
        float width = bounds.width() * 0.60f;
        float startX = cx - width / 2.0f;
        float endX = cx + width / 2.0f;

        for (int i = -1; i <= 1; i++) {
            Path path = new Path();
            float yOffset = i * dp(3.2f);
            float phaseOffset = i * 0.75f;
            float amp = dp(2.0f);
            boolean first = true;
            for (float x = startX; x <= endX; x += dp(1.5f)) {
                float progress = (x - startX) / width;
                float envelope = (float) Math.sin(progress * Math.PI);
                float y = cy + yOffset + amp * envelope * (float) Math.sin(progress * 2.5 * Math.PI + ambientPhase + phaseOffset);
                if (first) {
                    path.moveTo(x, y);
                    first = false;
                } else {
                    path.lineTo(x, y);
                }
            }
            canvas.drawPath(path, wavePaint);
        }
    }

    private void drawLogo(Canvas canvas, RectF destRect, float alpha) {
        ensureLogoLoaded();
        if (logoBitmap != null) {
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            p.setAlpha((int) (alpha * 255));
            canvas.drawBitmap(logoBitmap, null, destRect, p);
        } else {
            drawCompactMic(canvas, destRect.centerX(), destRect.centerY());
        }
    }

    private void drawCompactMic(Canvas canvas, float cx, float cy) {
        float r = dp(6);
        iconPaint.setColor(Color.WHITE);
        canvas.drawRoundRect(cx - r * 0.6f, cy - r * 1.2f, cx + r * 0.6f, cy + r * 0.4f, r * 0.6f, r * 0.6f, iconPaint);
        canvas.drawArc(cx - r * 1.1f, cy - r * 0.6f, cx + r * 1.1f, cy + r * 0.9f, 0, 180, false, iconPaint);
        canvas.drawLine(cx, cy + r * 0.9f, cx, cy + r * 1.6f, iconPaint);
    }

    private void drawEqualizer(Canvas canvas, float cx, float cy) {
        int barCount = 7;
        float barWidth = dp(2.2f);
        float spacing = dp(2.6f);
        float totalWidth = barCount * barWidth + (barCount - 1) * spacing;
        float startX = cx - totalWidth / 2.0f;

        Paint eqPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        eqPaint.setStyle(Paint.Style.FILL);
        eqPaint.setColor(0xFFFFFFFF); // Crisp white (monochrome)

        float baseHeight = dp(3.5f);
        float maxAdditionalHeight = dp(16f);
        float[] multipliers = {0.45f, 0.75f, 1.15f, 1.40f, 1.15f, 0.75f, 0.45f};

        for (int i = 0; i < barCount; i++) {
            float x = startX + i * (barWidth + spacing);
            float level = Math.max(0.08f, currentAudioLevel);
            float h = baseHeight + maxAdditionalHeight * level * multipliers[i];
            float top = cy - h / 2.0f;
            float bottom = cy + h / 2.0f;
            canvas.drawRoundRect(x, top, x + barWidth, bottom, barWidth / 2.0f, barWidth / 2.0f, eqPaint);
        }
    }

    private void drawStatusPill(Canvas canvas, float left, float top, float right, float bottom, String text, int dotColor) {
        statusBounds.set(left, top, right, bottom);
        cardPaint.setColor(0xEE1C1C1E);
        canvas.drawRoundRect(statusBounds, statusBounds.height() / 2, statusBounds.height() / 2, cardPaint);
        strokePaint.setColor(0x22FFFFFF);
        canvas.drawRoundRect(statusBounds, statusBounds.height() / 2, statusBounds.height() / 2, strokePaint);

        // Colored status dot
        Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        dotPaint.setColor(dotColor);
        float dotX = statusBounds.left + dp(12);
        float dotY = statusBounds.centerY();
        canvas.drawCircle(dotX, dotY, dp(3.5f), dotPaint);

        // Label
        textPaint.setColor(Color.WHITE);
        textPaint.setTextSize(dp(13));
        float textX = dotX + dp(8);
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        float textY = statusBounds.centerY() - (fm.ascent + fm.descent) / 2;
        canvas.drawText(text, textX, textY, textPaint);
    }

    private void drawTapRecordingPill(Canvas canvas, float left, float top, float right, float bottom) {
        tapPillBounds.set(left, top, right, bottom);
        cardPaint.setColor(0xF01C1C1E);
        float pillRadius = tapPillBounds.height() / 2.0f;
        canvas.drawRoundRect(tapPillBounds, pillRadius, pillRadius, cardPaint);
        strokePaint.setColor(0x33FFFFFF);
        canvas.drawRoundRect(tapPillBounds, pillRadius, pillRadius, strokePaint);

        float btnSize = dp(32);
        float centerY = tapPillBounds.centerY();

        // 1. Left Button: [ X ] (Cancel / Cut)
        float cutLeft = tapPillBounds.left + dp(6);
        cutButtonRect.set(cutLeft, centerY - btnSize / 2.0f, cutLeft + btnSize, centerY + btnSize / 2.0f);
        btnPaint.setColor(0xFF2C2C2E);
        canvas.drawRoundRect(cutButtonRect, btnSize / 2.0f, btnSize / 2.0f, btnPaint);

        btnTextPaint.setColor(0xFF8E8E93); // Muted grey
        btnTextPaint.setTextSize(dp(13));
        Paint.FontMetrics bfm = btnTextPaint.getFontMetrics();
        float bTextY = cutButtonRect.centerY() - (bfm.ascent + bfm.descent) / 2;
        canvas.drawText("✕", cutButtonRect.centerX(), bTextY, btnTextPaint);

        // 2. Right Button: [ ✓ ] (Confirm / Yes / Inject)
        float yesRight = tapPillBounds.right - dp(6);
        yesButtonRect.set(yesRight - btnSize, centerY - btnSize / 2.0f, yesRight, centerY + btnSize / 2.0f);
        btnPaint.setColor(0xFFFFFFFF); // Crisp white
        canvas.drawRoundRect(yesButtonRect, btnSize / 2.0f, btnSize / 2.0f, btnPaint);

        btnTextPaint.setColor(Color.BLACK);
        btnTextPaint.setTextSize(dp(13));
        canvas.drawText("✓", yesButtonRect.centerX(), bTextY, btnTextPaint);

        // 3. Center Waveform & "Listening…"
        float centerAreaX = (cutButtonRect.right + yesButtonRect.left) / 2.0f;
        drawEqualizer(canvas, centerAreaX, centerY);
    }

    private void drawReviewCard(Canvas canvas, float left, float top, float right, float bottom) {
        reviewCardBounds.set(left, top, right, bottom);
        cardPaint.setColor(0xF01C1C1E);
        canvas.drawRoundRect(reviewCardBounds, dp(14), dp(14), cardPaint);
        strokePaint.setColor(0x33FFFFFF);
        canvas.drawRoundRect(reviewCardBounds, dp(14), dp(14), strokePaint);

        String transcript = WiskeyRamblerBridge.getInstance().getPendingTranscript();
        if (transcript == null) transcript = "";

        // Truncate transcript text for compact display
        float maxTextWidth = reviewCardBounds.width() - dp(16);
        CharSequence ellip = TextUtils.ellipsize(transcript, textPaint, maxTextWidth * 1.8f, TextUtils.TruncateAt.END);

        textPaint.setColor(Color.WHITE);
        textPaint.setTextSize(dp(12));
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        float textY = reviewCardBounds.top + dp(16);
        canvas.drawText(ellip.toString(), reviewCardBounds.left + dp(10), textY, textPaint);

        // Buttons at bottom: "Cut" on left, "Yes" on right
        float btnHeight = dp(26);
        float btnWidth = (reviewCardBounds.width() - dp(24)) / 2;
        float btnTop = reviewCardBounds.bottom - btnHeight - dp(8);
        float btnBottom = btnTop + btnHeight;

        // Cut Button
        cutButtonRect.set(reviewCardBounds.left + dp(8), btnTop, reviewCardBounds.left + dp(8) + btnWidth, btnBottom);
        btnPaint.setColor(0xFF2C2C2E);
        canvas.drawRoundRect(cutButtonRect, dp(8), dp(8), btnPaint);
        btnTextPaint.setColor(0xFF8E8E93); // Muted grey (monochrome)
        btnTextPaint.setTextSize(dp(12));
        Paint.FontMetrics bfm = btnTextPaint.getFontMetrics();
        float bTextY = cutButtonRect.centerY() - (bfm.ascent + bfm.descent) / 2;
        canvas.drawText("Cut", cutButtonRect.centerX(), bTextY, btnTextPaint);

        // Yes Button
        yesButtonRect.set(cutButtonRect.right + dp(8), btnTop, cutButtonRect.right + dp(8) + btnWidth, btnBottom);
        btnPaint.setColor(0xFFFFFFFF); // Crisp white (monochrome)
        canvas.drawRoundRect(yesButtonRect, dp(8), dp(8), btnPaint);
        btnTextPaint.setColor(Color.BLACK);
        btnTextPaint.setTextSize(dp(12));
        canvas.drawText("Yes", yesButtonRect.centerX(), bTextY, btnTextPaint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        float x = event.getX();
        float y = event.getY();
        float rawX = event.getRawX();
        float rawY = event.getRawY();

        WiskeyRamblerBridge bridge = WiskeyRamblerBridge.getInstance();
        WiskeyRamblerBridge.State st = bridge.getCurrentState();

        // External Physical Mouse Interaction:
        // Right-click = Yes/Confirm (in REVIEW) or Done (in RECORDING)
        // Left-click on Cut/X = Discard
        if (event.getToolType(0) == MotionEvent.TOOL_TYPE_MOUSE) {
            int buttonState = event.getButtonState();
            if (st == WiskeyRamblerBridge.State.REVIEW) {
                if (buttonState == MotionEvent.BUTTON_SECONDARY) {
                    bridge.confirmReview(getContext());
                    notifyShapeChanged();
                    return true;
                }
                if (buttonState == MotionEvent.BUTTON_PRIMARY && cutButtonRect.contains(x, y)) {
                    bridge.discardReview(getContext());
                    notifyShapeChanged();
                    return true;
                }
            } else if (st == WiskeyRamblerBridge.State.RECORDING_TAP || st == WiskeyRamblerBridge.State.RECORDING_HOLD) {
                if (buttonState == MotionEvent.BUTTON_SECONDARY) {
                    isHolding = false;
                    bridge.finalizeSession(getContext(), 0);
                    notifyShapeChanged();
                    return true;
                }
                if (buttonState == MotionEvent.BUTTON_PRIMARY && cutButtonRect.contains(x, y)) {
                    isHolding = false;
                    bridge.cancelSession(getContext(), 0);
                    notifyShapeChanged();
                    return true;
                }
            }
        }

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                initialTouchX = rawX;
                initialTouchY = rawY;
                lastTouchX = rawX;
                lastTouchY = rawY;
                isDragging = false;
                isHolding = false;
                touchDownTime = SystemClock.uptimeMillis();

                // If in REVIEW state, check if tapping Cut or Yes directly
                if (st == WiskeyRamblerBridge.State.REVIEW) {
                    if (cutButtonRect.contains(x, y)) {
                        WiskeyHapticFeedback.rejection(getContext());
                        bridge.discardReview(getContext());
                        notifyShapeChanged();
                        return true;
                    }
                    if (yesButtonRect.contains(x, y)) {
                        WiskeyHapticFeedback.confirmation(getContext());
                        bridge.confirmReview(getContext());
                        notifyShapeChanged();
                        return true;
                    }
                }

                // If in RECORDING_TAP state, check tapping [ X ] or [ ✓ ]
                if (st == WiskeyRamblerBridge.State.RECORDING_TAP) {
                    if (cutButtonRect.contains(x, y)) {
                        WiskeyHapticFeedback.rejection(getContext());
                        bridge.cancelSession(getContext(), 0);
                        notifyShapeChanged();
                        return true;
                    }
                    if (yesButtonRect.contains(x, y)) {
                        WiskeyHapticFeedback.confirmation(getContext());
                        bridge.finalizeSession(getContext(), 0);
                        notifyShapeChanged();
                        return true;
                    }
                }

                if (st == WiskeyRamblerBridge.State.IDLE) {
                    postDelayed(longPressRunnable, HOLD_THRESHOLD_MS);
                }
                return true;

            case MotionEvent.ACTION_MOVE:
                float dx = rawX - lastTouchX;
                float dy = rawY - lastTouchY;
                float totalDx = Math.abs(rawX - initialTouchX);
                float totalDy = Math.abs(rawY - initialTouchY);

                if (!isDragging && (totalDx > touchSlop || totalDy > touchSlop)) {
                    isDragging = true;
                    removeCallbacks(longPressRunnable);
                }

                if (isDragging && dragListener != null) {
                    dragListener.onDrag(dx, dy);
                    lastTouchX = rawX;
                    lastTouchY = rawY;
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

                // Press-and-Hold release
                if (isHolding) {
                    isHolding = false;
                    bridge.finalizeSession(getContext(), 0);
                    notifyShapeChanged();
                    return true;
                }

                // Tap interactions during RECORDING_TAP
                if (st == WiskeyRamblerBridge.State.RECORDING_TAP) {
                    if (cutButtonRect.contains(x, y)) {
                        WiskeyHapticFeedback.rejection(getContext());
                        bridge.cancelSession(getContext(), 0);
                        notifyShapeChanged();
                        return true;
                    }
                    if (yesButtonRect.contains(x, y) || tapPillBounds.contains(x, y) || bubbleBounds.contains(x, y)) {
                        WiskeyHapticFeedback.confirmation(getContext());
                        bridge.finalizeSession(getContext(), 0);
                        notifyShapeChanged();
                        return true;
                    }
                }

                // Review state clicks
                if (st == WiskeyRamblerBridge.State.REVIEW) {
                    if (cutButtonRect.contains(x, y)) {
                        WiskeyHapticFeedback.rejection(getContext());
                        bridge.discardReview(getContext());
                        notifyShapeChanged();
                        return true;
                    }
                    if (yesButtonRect.contains(x, y)) {
                        WiskeyHapticFeedback.confirmation(getContext());
                        bridge.confirmReview(getContext());
                        notifyShapeChanged();
                        return true;
                    }
                }

                // Normal tap in IDLE
                if (st == WiskeyRamblerBridge.State.IDLE) {
                    handleTap(x, y);
                    return true;
                }
                break;
        }
        return super.onTouchEvent(event);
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
                notifyShapeChanged();
            }
        }
    };

    private void handleTap(float touchX, float touchY) {
        WiskeyRamblerBridge bridge = WiskeyRamblerBridge.getInstance();
        WiskeyRamblerBridge.State state = bridge.getCurrentState();

        if (state == WiskeyRamblerBridge.State.IDLE) {
            if (!checkAudioPermissionContextual()) {
                return;
            }
            bridge.startTapSession(getContext(), null);
        } else if (state == WiskeyRamblerBridge.State.RECORDING_TAP) {
            bridge.finalizeSession(getContext(), 0);
        }
        notifyShapeChanged();
    }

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
        Toast.makeText(context, "Microphone permission required for Whisper voice input", Toast.LENGTH_SHORT).show();
        try {
            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            intent.setData(Uri.parse("package:" + context.getPackageName()));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
        } catch (Throwable t) {
            Log.e(TAG, "Failed to launch app details settings", t);
        }
        return false;
    }

    private int dp(float value) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics());
    }
}
