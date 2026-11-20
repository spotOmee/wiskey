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
 * Enforces session tokenization, immediate cancellation discard, and safe terminal injection.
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

    private static final AtomicLong SESSION_COUNTER = new AtomicLong(1);
    private static volatile WiskeyRamblerBridge instance;

    private State currentState = State.IDLE;
    private long currentSessionId = 0;
    private boolean isCancelled = false;
    private SessionCallback activeCallback;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private InputConnection activeInputConnection;
    private EditorInfo activeEditorInfo;
    private String activePackageName;
    private String activeClassName;

    private WiskeyRamblerBridge() {
    }

    public static synchronized WiskeyRamblerBridge getInstance() {
        if (instance == null) {
            instance = new WiskeyRamblerBridge();
        }
        return instance;
    }

    public synchronized void setEditorContext(
            InputConnection inputConnection,
            EditorInfo editorInfo,
            String packageName,
            String className) {
        this.activeInputConnection = inputConnection;
        this.activeEditorInfo = editorInfo;
        this.activePackageName = packageName;
        this.activeClassName = className;
    }

    public synchronized long startTapSession(Context context, SessionCallback callback) {
        return startSessionInternal(context, callback, State.RECORDING_TAP);
    }

    public synchronized long startHoldSession(Context context, SessionCallback callback) {
        return startSessionInternal(context, callback, State.RECORDING_HOLD);
    }

    private long startSessionInternal(Context context, SessionCallback callback, State recordingState) {
        final long sessionId = SESSION_COUNTER.incrementAndGet();
        this.currentSessionId = sessionId;
        this.isCancelled = false;
        this.activeCallback = callback;
        this.currentState = recordingState;

        if (recordingState == State.RECORDING_HOLD) {
            WiskeyHapticFeedback.impactMedium(context);
        } else {
            WiskeyHapticFeedback.impactLight(context);
        }

        notifyState(recordingState);
        Log.i(TAG, "Rambler voice session started: " + sessionId + " mode: " + recordingState);
        return sessionId;
    }

    public synchronized void finalizeSession(final Context context, final long sessionId) {
        if (sessionId != currentSessionId || isCancelled) {
            Log.w(TAG, "Ignoring finalize for inactive or cancelled session: " + sessionId);
            return;
        }

        currentState = State.FINALIZING;
        notifyState(State.FINALIZING);

        currentState = State.PROCESSING;
        notifyState(State.PROCESSING);

        // When Rambler returns the speech transcript:
        // (In production hooked via GboardRamblerDictationRuntime)
    }

    public synchronized void cancelSession(Context context, long sessionId) {
        if (sessionId != currentSessionId && sessionId != 0) {
            return;
        }
        isCancelled = true;
        currentState = State.CANCELLED;
        WiskeyHapticFeedback.rejection(context);
        notifyState(State.CANCELLED);
        Log.i(TAG, "Rambler session cancelled: " + sessionId);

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
     * Injects the finalized transcript into the active InputConnection.
     * Evaluates terminal safety and strips trailing newlines.
     */
    public synchronized boolean injectTranscript(Context context, long sessionId, String transcript) {
        if (sessionId != currentSessionId || isCancelled) {
            Log.w(TAG, "Discarded late transcript injection for cancelled session: " + sessionId);
            return false;
        }

        if (transcript == null || transcript.trim().isEmpty()) {
            cancelSession(context, sessionId);
            return false;
        }

        currentState = State.INJECTING;
        notifyState(State.INJECTING);

        boolean isTerminalMode = WiskeyThemeManager.isTerminalSafeMode(context);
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
        }

        if (injected) {
            WiskeyHapticFeedback.confirmation(context);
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

    public State getCurrentState() {
        return currentState;
    }

    public boolean isCancelled() {
        return isCancelled;
    }

    private void notifyState(final State state) {
        if (activeCallback != null) {
            mainHandler.post(new Runnable() {
                @Override
                public void run() {
                    if (activeCallback != null) {
                        activeCallback.onStateChanged(state);
                    }
                }
            });
        }
    }
}
