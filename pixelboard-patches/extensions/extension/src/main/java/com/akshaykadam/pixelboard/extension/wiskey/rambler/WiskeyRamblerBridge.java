package com.akshaykadam.pixelboard.extension.wiskey.rambler;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;

import com.akshaykadam.pixelboard.extension.wiskey.haptics.WiskeyHapticFeedback;
import com.akshaykadam.pixelboard.extension.wiskey.terminal.ITerminalAdapter;
import com.akshaykadam.pixelboard.extension.wiskey.terminal.WiskeyTerminalAdapterRegistry;
import com.akshaykadam.pixelboard.extension.wiskey.theme.WiskeyThemeManager;

import java.util.concurrent.atomic.AtomicLong;

/**
 * In-process bridge coordinating the floating WIS bubble with Gemini Rambler natural dictation.
 * Enforces session tokenization, immediate cancellation discard, physical keyboard voice shortcuts,
 * and safe terminal injection.
 *
 * Engine Isolation Guarantee:
 * WIS exclusively requests and engages Gemini Rambler runtime.
 * Never modifies or overwrites KEY's saved voice preference (enable_jetson).
 *
 * Author: MD Hamee Ali (Wiskey Developer)
 */
public final class WiskeyRamblerBridge {

    private static final String TAG = "WiskeyBridge";

    public enum State {
        IDLE,
        RECORDING_TAP,
        RECORDING_HOLD,
        FINALIZING,
        PROCESSING,
        REVIEW,
        INJECTING,
        COMPLETED,
        CANCELLED,
        FAILED
    }

    public interface SessionCallback {
        void onStateChanged(State newState);
        void onRmsChanged(float rmsDb);
        void onTranscriptReady(String transcript);
        void onError(String errorReason);
    }

    // Physical Keyboard Action Constants
    public static final int ACTION_TOGGLE_DICTATION = 1;
    public static final int ACTION_PTT_DOWN = 2;
    public static final int ACTION_PTT_UP = 3;
    public static final int ACTION_SUBMIT = 4;
    public static final int ACTION_CANCEL = 5;

    private static final AtomicLong SESSION_COUNTER = new AtomicLong(1);
    private static volatile WiskeyRamblerBridge instance;
    private static volatile boolean isWisSessionActive = false;

    private State currentState = State.IDLE;
    private long currentSessionId = 0;
    private boolean isCancelled = false;
    private SessionCallback activeCallback;
    private final java.util.List<SessionCallback> sessionCallbacks = new java.util.concurrent.CopyOnWriteArrayList<>();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private InputConnection activeInputConnection;
    private EditorInfo activeEditorInfo;
    private String activePackageName;
    private String activeClassName;
    private String sessionTargetPackageName = "";
    private String selectedTextContext = "";
    private String pendingTranscript = null;
    private Context appContext;
    private boolean isHoldMode = false;

    private WiskeyRamblerBridge() {
    }

    public static synchronized WiskeyRamblerBridge getInstance() {
        if (instance == null) {
            instance = new WiskeyRamblerBridge();
        }
        return instance;
    }

    public static boolean isWisSessionActive() {
        return isWisSessionActive;
    }

    public synchronized void warmup(Context context) {
        if (context != null && appContext == null) {
            appContext = context.getApplicationContext();
            WiskeyRamblerSpeechEngine.getInstance().init(appContext);
        }
    }

    public synchronized void setEditorContext(
            InputConnection inputConnection,
            EditorInfo editorInfo,
            String packageName,
            String className) {
        if (inputConnection != null) {
            this.activeInputConnection = inputConnection;
            this.activeEditorInfo = editorInfo;
        } else {
            // When keyboard is visually hidden, InputConnection may be temporarily unset by IME.
            // Critical IME requirement: visually hiding keyboard must NOT terminate or clear
            // activeInputConnection while in the same app.
            if (packageName != null && !packageName.equals(this.activePackageName)) {
                this.activeInputConnection = null;
                this.activeEditorInfo = null;
            }
        }
        if (packageName != null) {
            this.activePackageName = packageName;
        }
        if (className != null) {
            this.activeClassName = className;
        }
    }

    public synchronized void setSelectedTextContext(String selectedText) {
        this.selectedTextContext = selectedText != null ? selectedText : "";
    }

    public synchronized String getSelectedTextContext() {
        return selectedTextContext;
    }

    public synchronized void updateForegroundApp(String packageName, String className) {
        if (packageName != null) {
            this.activePackageName = packageName;
        }
        if (className != null) {
            this.activeClassName = className;
        }
    }

    public synchronized String getActivePackageName() {
        return activePackageName != null ? activePackageName : "";
    }

    public synchronized long startTapSession(Context context, SessionCallback callback) {
        this.isHoldMode = false;
        return startSessionInternal(context, callback, State.RECORDING_TAP);
    }

    public synchronized long startHoldSession(Context context, SessionCallback callback) {
        this.isHoldMode = true;
        return startSessionInternal(context, callback, State.RECORDING_HOLD);
    }

    public boolean isHoldMode() {
        return isHoldMode;
    }

    public void notifyRms(final float rmsDb) {
        mainHandler.post(() -> {
            if (activeCallback != null) {
                activeCallback.onRmsChanged(rmsDb);
            }
            for (SessionCallback cb : sessionCallbacks) {
                try {
                    cb.onRmsChanged(rmsDb);
                } catch (Throwable ignored) {
                }
            }
        });
    }

    private long startSessionInternal(Context context, SessionCallback callback, State recordingState) {
        if (context != null && appContext == null) {
            appContext = context.getApplicationContext();
        }
        final long sessionId = SESSION_COUNTER.incrementAndGet();
        this.currentSessionId = sessionId;
        this.isCancelled = false;
        this.activeCallback = callback;
        this.currentState = recordingState;
        this.sessionTargetPackageName = this.activePackageName != null ? this.activePackageName : "";
        isWisSessionActive = true;

        boolean textSelectionEnabled = WiskeyThemeManager.isTextSelectionEnabled(context != null ? context : appContext);
        if (textSelectionEnabled) {
            if (activeInputConnection != null) {
                try {
                    CharSequence sel = activeInputConnection.getSelectedText(0);
                    if (sel != null && sel.length() > 0) {
                        this.selectedTextContext = sel.toString();
                    }
                } catch (Throwable t) {
                    Log.w(TAG, "Could not capture selected text from InputConnection", t);
                }
            }
            if (this.selectedTextContext != null && !this.selectedTextContext.isEmpty()) {
                Log.i(TAG, "Captured selected text context for session: length=" + this.selectedTextContext.length());
            }
        } else {
            this.selectedTextContext = "";
        }

        if (recordingState == State.RECORDING_HOLD) {
            WiskeyHapticFeedback.impactMedium(context);
        } else {
            WiskeyHapticFeedback.impactLight(context);
        }

        // Start genuine microphone capture and speech recognition pipeline
        try {
            WiskeyRamblerSpeechEngine.getInstance().startSession(context != null ? context : appContext, sessionId);
        } catch (Throwable t) {
            Log.e(TAG, "Failed to start speech engine", t);
        }

        notifyState(recordingState);
        Log.i(TAG, "Rambler voice session started: " + sessionId + " mode: " + recordingState + " targetPkg=" + sessionTargetPackageName);
        return sessionId;
    }

    public synchronized void finalizeSession(final Context context, final long sessionId) {
        if (sessionId != currentSessionId && sessionId != 0) {
            Log.w(TAG, "Ignoring finalize for inactive session: " + sessionId);
            return;
        }
        if (isCancelled) {
            Log.w(TAG, "Ignoring finalize for cancelled session: " + currentSessionId);
            return;
        }

        currentState = State.FINALIZING;
        notifyState(State.FINALIZING);

        try {
            WiskeyRamblerSpeechEngine.getInstance().stopListeningAndFinalize();
        } catch (Throwable t) {
            Log.w(TAG, "Error finalizing speech engine", t);
        }

        currentState = State.PROCESSING;
        notifyState(State.PROCESSING);
    }

    public synchronized void onRamblerTranscriptReceived(String transcript) {
        onRamblerOutput(0, transcript, transcript, null);
    }

    /**
     * Receives structured Rambler output. Preserves native editing (intent 1),
     * history operations (intent 2), and rewrite/grammar operations (intent 3)
     * without flattening them into literal text.
     */
    public synchronized void onRamblerOutput(int intent, String transcript, String spanText, Object action) {
        if (isCancelled) {
            Log.w(TAG, "Discarded late Rambler output for cancelled session: " + currentSessionId);
            return;
        }

        if (currentState != State.PROCESSING &&
            currentState != State.RECORDING_TAP &&
            currentState != State.RECORDING_HOLD &&
            currentState != State.FINALIZING) {
            return;
        }

        // Native Rambler editing commands:
        // Intent 1 = INTENT_EDIT (delete, clear, remove)
        // Intent 2 = INTENT_EDIT_HISTORY (undo, redo)
        // Intent 3 = INTENT_REWRITE (capitalize, translate, fix grammar)
        if (intent == 1 || intent == 2 || intent == 3) {
            Log.i(TAG, "Rambler native command executed: intent=" + intent + " transcript=" + transcript);
            WiskeyHapticFeedback.confirmation(appContext);
            currentState = State.COMPLETED;
            isWisSessionActive = false;
            notifyState(State.COMPLETED);

            mainHandler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    synchronized (WiskeyRamblerBridge.this) {
                        currentState = State.IDLE;
                        notifyState(State.IDLE);
                    }
                }
            }, 200);
            return;
        }

        // Ordinary dictation (intent 0, 5) or restored verbatim compose (intent 4)
        String rawText = (spanText != null && !spanText.isEmpty()) ? spanText : transcript;
        if (rawText != null && !rawText.trim().isEmpty()) {
            String textToInject = WiskeyRamblerCleaner.polish(rawText);
            this.pendingTranscript = textToInject;
            if (isHoldMode) {
                // Press-and-Hold Mode: directly injects transcribed text into active field and collapses to idle!
                injectTranscript(appContext, currentSessionId, textToInject);
            } else {
                currentState = State.REVIEW;
                notifyState(State.REVIEW);
                if (activeCallback != null) {
                    activeCallback.onTranscriptReady(textToInject);
                }
                for (SessionCallback cb : sessionCallbacks) {
                    try {
                        cb.onTranscriptReady(textToInject);
                    } catch (Throwable ignored) {
                    }
                }
            }
        } else {
            currentState = State.IDLE;
            isWisSessionActive = false;
            notifyState(State.IDLE);
        }
    }

    public synchronized String getPendingTranscript() {
        return pendingTranscript;
    }

    public synchronized void confirmReview(Context context) {
        if (currentState == State.REVIEW && pendingTranscript != null) {
            String text = pendingTranscript;
            pendingTranscript = null;
            injectTranscript(context != null ? context : appContext, currentSessionId, text);
        }
    }

    public synchronized void discardReview(Context context) {
        if (currentState == State.REVIEW) {
            pendingTranscript = null;
            cancelSession(context != null ? context : appContext, currentSessionId);
        }
    }

    public synchronized void cancelSession(Context context, long sessionId) {
        if (sessionId != currentSessionId && sessionId != 0) {
            return;
        }
        isCancelled = true;
        isWisSessionActive = false;
        selectedTextContext = "";
        pendingTranscript = null;
        currentState = State.CANCELLED;
        try {
            WiskeyRamblerSpeechEngine.getInstance().cancelListening();
        } catch (Throwable ignored) {
        }
        WiskeyHapticFeedback.rejection(context);
        notifyState(State.CANCELLED);
        Log.i(TAG, "Rambler session cancelled: " + currentSessionId);

        mainHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                synchronized (WiskeyRamblerBridge.this) {
                    if (currentState == State.CANCELLED) {
                        currentState = State.IDLE;
                        notifyState(State.IDLE);
                    }
                }
            }
        }, 180);
    }

    /**
     * Injects the finalized transcript into the active InputConnection or fallback accessibility.
     * Evaluates terminal safety and strips trailing newlines.
     */
    public synchronized boolean injectTranscript(Context context, long sessionId, String transcript) {
        if (sessionId != currentSessionId || isCancelled) {
            Log.w(TAG, "Discarded late transcript injection for cancelled session: " + sessionId);
            isWisSessionActive = false;
            return false;
        }

        if (transcript == null || transcript.trim().isEmpty()) {
            cancelSession(context, sessionId);
            return false;
        }

        currentState = State.INJECTING;
        notifyState(State.INJECTING);

        boolean isTerminalMode = WiskeyThemeManager.isTerminalSafeMode(context != null ? context : appContext);
        ITerminalAdapter adapter = WiskeyTerminalAdapterRegistry.resolve(
                activePackageName, activeClassName, activeEditorInfo);

        boolean injected = false;
        if (activeInputConnection != null) {
            try {
                injected = adapter.injectText(activeInputConnection, transcript, isTerminalMode);
            } catch (Throwable t) {
                Log.e(TAG, "Failed to commit text via adapter", t);
                injected = false;
            }
        } else {
            try {
                injected = com.akshaykadam.pixelboard.extension.wiskey.accessibility.VoiceAccessibilityService.injectFallbackText(transcript, sessionTargetPackageName);
            } catch (Throwable t) {
                Log.e(TAG, "Fallback accessibility injection failed", t);
                injected = false;
            }
        }

        isWisSessionActive = false;
        selectedTextContext = "";

        if (injected) {
            WiskeyHapticFeedback.confirmation(context != null ? context : appContext);
            currentState = State.COMPLETED;
            notifyState(State.COMPLETED);
        } else {
            currentState = State.FAILED;
            notifyState(State.FAILED);
        }

        mainHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                synchronized (WiskeyRamblerBridge.this) {
                    currentState = State.IDLE;
                    notifyState(State.IDLE);
                }
            }
        }, 200);

        return injected;
    }

    /**
     * Handles hardware keyboard shortcut voice actions for tablet users.
     * Zero touchscreen interaction required during normal dictation.
     */
    public synchronized void onPhysicalKeyAction(Context context, int action) {
        Context ctx = context != null ? context : appContext;
        Log.i(TAG, "Physical keyboard action received: " + action + " in state " + currentState);

        switch (action) {
            case ACTION_TOGGLE_DICTATION:
                if (currentState == State.IDLE) {
                    startTapSession(ctx, null);
                } else if (currentState == State.RECORDING_TAP || currentState == State.RECORDING_HOLD) {
                    finalizeSession(ctx, currentSessionId);
                }
                break;

            case ACTION_PTT_DOWN:
                if (currentState == State.IDLE) {
                    startHoldSession(ctx, null);
                }
                break;

            case ACTION_PTT_UP:
                if (currentState == State.RECORDING_HOLD) {
                    finalizeSession(ctx, currentSessionId);
                }
                break;

            case ACTION_SUBMIT:
                if (currentState == State.REVIEW) {
                    confirmReview(ctx);
                } else if (currentState == State.RECORDING_TAP || currentState == State.RECORDING_HOLD) {
                    finalizeSession(ctx, currentSessionId);
                }
                break;

            case ACTION_CANCEL:
                if (currentState == State.REVIEW) {
                    discardReview(ctx);
                } else if (currentState != State.IDLE) {
                    cancelSession(ctx, currentSessionId);
                }
                break;
        }
    }

    public void registerSessionCallback(SessionCallback callback) {
        if (callback != null && !sessionCallbacks.contains(callback)) {
            sessionCallbacks.add(callback);
        }
    }

    public void unregisterSessionCallback(SessionCallback callback) {
        if (callback != null) {
            sessionCallbacks.remove(callback);
        }
    }

    public State getCurrentState() {
        return currentState;
    }

    public boolean isCancelled() {
        return isCancelled;
    }

    private void notifyState(final State state) {
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                if (activeCallback != null) {
                    activeCallback.onStateChanged(state);
                }
                for (SessionCallback cb : sessionCallbacks) {
                    try {
                        cb.onStateChanged(state);
                    } catch (Throwable ignored) {
                    }
                }
            }
        });
    }
}
