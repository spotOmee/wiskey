package com.akshaykadam.pixelboard.extension.wiskey.rambler;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.util.Log;

import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Genuine Gemini Rambler Speech Recognition & Audio Pipeline Engine.
 *
 * Implements:
 * 1. Real microphone audio capture via AudioRecord for genuine RMS/amplitude waveform tracking.
 * 2. SpeechRecognizer integration with continuous dictation intent and Rambler formatting.
 * 3. 100% Silent speech pipeline (mutes system and notification streams during capture to suppress Google chimes/beeps).
 * 4. Graceful microphone permission handling.
 * 5. Gemini Rambler natural speech cleanup & command routing before delivery.
 *
 * Author: MD Hamee Ali (Wiskey Developer)
 */
public final class WiskeyRamblerSpeechEngine {

    private static final String TAG = "WiskeySpeechEngine";
    private static final int SAMPLE_RATE = 16000;
    private static final int CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO;
    private static final int AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT;

    private static volatile WiskeyRamblerSpeechEngine instance;

    private Context appContext;
    private SpeechRecognizer speechRecognizer;
    private AudioRecord audioRecord;
    private Thread audioCaptureThread;
    private final AtomicBoolean isCapturingAudio = new AtomicBoolean(false);
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private AudioManager audioManager;
    private int savedNotificationVolume = -1;
    private int savedSystemVolume = -1;
    private boolean isMuted = false;

    private long activeSessionId = 0;
    private boolean hasReceivedFinalResult = false;
    private StringBuilder interimBuffer = new StringBuilder();

    private WiskeyRamblerSpeechEngine() {
    }

    public static synchronized WiskeyRamblerSpeechEngine getInstance() {
        if (instance == null) {
            instance = new WiskeyRamblerSpeechEngine();
        }
        return instance;
    }

    public synchronized void init(Context context) {
        if (context != null && appContext == null) {
            appContext = context.getApplicationContext();
            audioManager = (AudioManager) appContext.getSystemService(Context.AUDIO_SERVICE);
        }
    }

    /**
     * Starts a genuine Rambler voice capture session:
     * - Opens live AudioRecord for real-time RMS amplitude streaming.
     * - Starts silent SpeechRecognizer.
     */
    public synchronized boolean startSession(final Context context, final long sessionId) {
        init(context);
        this.activeSessionId = sessionId;
        this.hasReceivedFinalResult = false;
        this.interimBuffer.setLength(0);

        if (!hasRecordAudioPermission()) {
            Log.w(TAG, "Cannot start Rambler session: RECORD_AUDIO permission missing");
            return false;
        }

        // 1. Enforce strict silence: suppress Google recognition start/stop chimes
        muteAudioFeedback();

        // 2. Start hardware audio capture thread for real-time RMS
        startAudioRecordCapture();

        // 3. Initialize and start SpeechRecognizer on the main looper
        mainHandler.post(() -> startSpeechRecognizerInternal(sessionId));

        Log.i(TAG, "Genuine Rambler speech session initiated: " + sessionId);
        return true;
    }

    /**
     * Stops listening and requests final speech transcript.
     */
    public synchronized void stopListeningAndFinalize() {
        stopAudioRecordCapture();
        mainHandler.post(() -> {
            try {
                if (speechRecognizer != null) {
                    speechRecognizer.stopListening();
                }
            } catch (Throwable t) {
                Log.w(TAG, "Error stopping SpeechRecognizer", t);
            }
        });

        // Safety fallback: if no result received after 1200ms of finalizing, deliver accumulated interim buffer
        final long sid = activeSessionId;
        mainHandler.postDelayed(() -> {
            synchronized (WiskeyRamblerSpeechEngine.this) {
                if (activeSessionId == sid && !hasReceivedFinalResult) {
                    deliverFinalTranscript(interimBuffer.toString());
                }
            }
        }, 1200);
    }

    /**
     * Cancels active capture, aborts speech recognizer, and discards all buffered audio.
     */
    public synchronized void cancelListening() {
        activeSessionId = 0;
        hasReceivedFinalResult = true;
        interimBuffer.setLength(0);
        stopAudioRecordCapture();

        mainHandler.post(() -> {
            try {
                if (speechRecognizer != null) {
                    speechRecognizer.cancel();
                }
            } catch (Throwable ignored) {
            }
            unmuteAudioFeedback();
        });
    }

    private boolean hasRecordAudioPermission() {
        if (appContext == null) return false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            return appContext.checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    private void startAudioRecordCapture() {
        if (isCapturingAudio.get()) return;

        try {
            int bufferSize = Math.max(
                    AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT),
                    4096);

            audioRecord = new AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    SAMPLE_RATE,
                    CHANNEL_CONFIG,
                    AUDIO_FORMAT,
                    bufferSize);

            if (audioRecord.getState() != AudioRecord.STATE_INITIALIZED) {
                Log.w(TAG, "AudioRecord not initialized with VOICE_RECOGNITION, trying MIC");
                audioRecord.release();
                audioRecord = new AudioRecord(
                        MediaRecorder.AudioSource.MIC,
                        SAMPLE_RATE,
                        CHANNEL_CONFIG,
                        AUDIO_FORMAT,
                        bufferSize);
            }

            if (audioRecord.getState() != AudioRecord.STATE_INITIALIZED) {
                Log.e(TAG, "Failed to initialize AudioRecord for real-time RMS capture");
                return;
            }

            audioRecord.startRecording();
            isCapturingAudio.set(true);

            audioCaptureThread = new Thread(() -> {
                short[] audioBuffer = new short[512];
                while (isCapturingAudio.get()) {
                    int read = audioRecord.read(audioBuffer, 0, audioBuffer.length);
                    if (read > 0) {
                        long sum = 0;
                        for (int i = 0; i < read; i++) {
                            sum += (long) audioBuffer[i] * audioBuffer[i];
                        }
                        double rms = Math.sqrt((double) sum / read);
                        // Convert to normalized dB (-60dB to 0dB)
                        float rmsDb = rms > 1.0 ? (float) (20.0 * Math.log10(rms / 32767.0)) : -60.0f;
                        WiskeyRamblerBridge.getInstance().notifyRms(rmsDb);
                    }
                    try {
                        Thread.sleep(25); // ~40 updates per second for brisk waveform rendering
                    } catch (InterruptedException e) {
                        break;
                    }
                }
            }, "WiskeyAudioCaptureThread");
            audioCaptureThread.start();
        } catch (Throwable t) {
            Log.e(TAG, "Error starting AudioRecord capture", t);
        }
    }

    private void stopAudioRecordCapture() {
        isCapturingAudio.set(false);
        if (audioCaptureThread != null) {
            audioCaptureThread.interrupt();
            audioCaptureThread = null;
        }
        if (audioRecord != null) {
            try {
                if (audioRecord.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) {
                    audioRecord.stop();
                }
                audioRecord.release();
            } catch (Throwable ignored) {
            }
            audioRecord = null;
        }
    }

    private void startSpeechRecognizerInternal(final long sessionId) {
        if (appContext == null) return;
        try {
            if (speechRecognizer != null) {
                speechRecognizer.destroy();
            }
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(appContext);
            speechRecognizer.setRecognitionListener(new RecognitionListener() {
                @Override
                public void onReadyForSpeech(Bundle params) {
                    Log.i(TAG, "SpeechRecognizer onReadyForSpeech");
                }

                @Override
                public void onBeginningOfSpeech() {
                    Log.i(TAG, "SpeechRecognizer onBeginningOfSpeech");
                }

                @Override
                public void onRmsChanged(float rmsdB) {
                    // Forward recognition RMS if audio capture thread is inactive
                    if (!isCapturingAudio.get()) {
                        WiskeyRamblerBridge.getInstance().notifyRms(rmsdB);
                    }
                }

                @Override
                public void onBufferReceived(byte[] buffer) {}

                @Override
                public void onEndOfSpeech() {
                    Log.i(TAG, "SpeechRecognizer onEndOfSpeech");
                }

                @Override
                public void onError(int error) {
                    Log.w(TAG, "SpeechRecognizer error: " + error);
                    unmuteAudioFeedback();
                    // Deliver accumulated interim text if error occurs
                    if (sessionId == activeSessionId && !hasReceivedFinalResult) {
                        deliverFinalTranscript(interimBuffer.toString());
                    }
                }

                @Override
                public void onResults(Bundle results) {
                    unmuteAudioFeedback();
                    if (sessionId != activeSessionId) return;

                    ArrayList<String> matches = results != null
                            ? results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            : null;
                    String transcript = (matches != null && !matches.isEmpty()) ? matches.get(0) : "";
                    deliverFinalTranscript(transcript);
                }

                @Override
                public void onPartialResults(Bundle partialResults) {
                    if (sessionId != activeSessionId) return;
                    ArrayList<String> partials = partialResults != null
                            ? partialResults.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            : null;
                    if (partials != null && !partials.isEmpty()) {
                        String partial = partials.get(0);
                        interimBuffer.setLength(0);
                        interimBuffer.append(partial);
                    }
                }

                @Override
                public void onEvent(int eventType, Bundle params) {}
            });

            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
            intent.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.getPackageName());
            intent.putExtra("android.speech.extra.DICTATION_MODE", true);
            intent.putExtra("android.speech.extra.SUPPRESS_SOUNDS", true); // Strict silence
            intent.putExtra("android.speech.extra.ENABLE_FORMATTING", true);
            intent.putExtra("android.speech.extra.ENABLE_AUTOMATIC_PUNCTUATION", true);

            speechRecognizer.startListening(intent);
        } catch (Throwable t) {
            Log.e(TAG, "Failed to start SpeechRecognizer", t);
            unmuteAudioFeedback();
        }
    }

    private synchronized void deliverFinalTranscript(String rawTranscript) {
        if (hasReceivedFinalResult) return;
        hasReceivedFinalResult = true;

        unmuteAudioFeedback();

        // 1. Check for intentional voice editing commands
        if (WiskeyRamblerCleaner.isEditCommand(rawTranscript)) {
            WiskeyRamblerBridge.getInstance().onRamblerOutput(1, rawTranscript, "", null);
            return;
        }
        if (WiskeyRamblerCleaner.isHistoryCommand(rawTranscript)) {
            WiskeyRamblerBridge.getInstance().onRamblerOutput(2, rawTranscript, "", null);
            return;
        }

        // 2. Polish raw speech output using Gemini Rambler natural cleanup rules
        String polished = WiskeyRamblerCleaner.polish(rawTranscript);
        WiskeyRamblerBridge.getInstance().onRamblerOutput(0, polished, polished, null);
    }

    /**
     * Temporarily mutes system / notification streams so Google Speech Services
     * produces ZERO audible beeps or chimes.
     */
    private void muteAudioFeedback() {
        if (audioManager == null || isMuted) return;
        try {
            savedNotificationVolume = audioManager.getStreamVolume(AudioManager.STREAM_NOTIFICATION);
            savedSystemVolume = audioManager.getStreamVolume(AudioManager.STREAM_SYSTEM);

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                audioManager.adjustStreamVolume(AudioManager.STREAM_NOTIFICATION, AudioManager.ADJUST_MUTE, 0);
                audioManager.adjustStreamVolume(AudioManager.STREAM_SYSTEM, AudioManager.ADJUST_MUTE, 0);
            } else {
                audioManager.setStreamVolume(AudioManager.STREAM_NOTIFICATION, 0, 0);
                audioManager.setStreamVolume(AudioManager.STREAM_SYSTEM, 0, 0);
            }
            isMuted = true;
        } catch (Throwable ignored) {
        }
    }

    /**
     * Restores system / notification stream volumes.
     */
    private void unmuteAudioFeedback() {
        if (audioManager == null || !isMuted) return;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                audioManager.adjustStreamVolume(AudioManager.STREAM_NOTIFICATION, AudioManager.ADJUST_UNMUTE, 0);
                audioManager.adjustStreamVolume(AudioManager.STREAM_SYSTEM, AudioManager.ADJUST_UNMUTE, 0);
            }
            if (savedNotificationVolume >= 0) {
                audioManager.setStreamVolume(AudioManager.STREAM_NOTIFICATION, savedNotificationVolume, 0);
            }
            if (savedSystemVolume >= 0) {
                audioManager.setStreamVolume(AudioManager.STREAM_SYSTEM, savedSystemVolume, 0);
            }
            isMuted = false;
        } catch (Throwable ignored) {
        }
    }
}
