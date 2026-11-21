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
    private Context appContext;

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
        }
    }

    public synchronized void setEditorContext(
            InputConnection inputConnection,
            EditorInfo editorInfo,
            String packageName,
            String className) {
        this.activeInputConnection = inputConnection;
        this.activeEditorInfo = editorInfo;
        if (packageName != null) {
            this.activePackageName = packageName;
        }
        if (className != null) {
            this.activeClassName = className;
        }
    }

    public synchronized void updateForegroundApp(String packageName, String className) {
        if (packageName != null) {
            this.activePackageName = packageName;
        }
        if (className != null) {
            this.activeClassName = className;
        }
    }

    public synchronized long startTapSession(Context context, SessionCallback callback) {
        return startSessionInternal(context, callback, State.RECORDING_TAP);
    }

    public synchronized long startHoldSession(Context context, SessionCallback callback) {
        return startSessionInternal(context, callback, State.RECORDING_HOLD);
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

        if (recordingState == State.RECORDING_HOLD) {
            WiskeyHapticFeedback.impactMedium(context);
        } else {
            WiskeyHapticFeedback.impactLight(context);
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
        String textToInject = (spanText != null && !spanText.isEmpty()) ? spanText : transcript;
        if (textToInject != null && !textToInject.trim().isEmpty()) {
            injectTranscript(appContext, currentSessionId, textToInject);
        } else {
            currentState = State.IDLE;
            isWisSessionActive = false;
            notifyState(State.IDLE);
        }
    }

    public synchronized void cancelSession(Context context, long sessionId) {
        if (sessionId != currentSessionId && sessionId != 0) {
            return;
        }
        isCancelled = true;
        isWisSessionActive = false;
        currentState = State.CANCELLED;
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
                if (currentState == State.RECORDING_TAP || currentState == State.RECORDING_HOLD) {
                    finalizeSession(ctx, currentSessionId);
                }
                break;

            case ACTION_CANCEL:
                if (currentState != State.IDLE) {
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
