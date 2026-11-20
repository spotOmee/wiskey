package com.akshaykadam.pixelboard.extension.wiskey.accessibility;

import android.accessibilityservice.AccessibilityService;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import com.akshaykadam.pixelboard.extension.wiskey.rambler.WiskeyRamblerBridge;

/**
 * Universal accessibility service providing window focus tracking and
 * safe fallback text injection for the Wiskey floating voice controller.
 *
 * <p>Primary role: Tracking active foreground app and providing fallback focus
 * injection when the IME InputConnection is dormant.</p>
 *
 * Author: MD Hamee Ali (Wiskey Developer)
 */
public final class VoiceAccessibilityService extends AccessibilityService {

    private static final String TAG = "WiskeyAccessibility";
    private static volatile VoiceAccessibilityService instance;

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        Log.i(TAG, "VoiceAccessibilityService created");
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        try {
            android.accessibilityservice.AccessibilityServiceInfo info = new android.accessibilityservice.AccessibilityServiceInfo();
            info.eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED |
                              AccessibilityEvent.TYPE_WINDOWS_CHANGED |
                              AccessibilityEvent.TYPE_VIEW_FOCUSED;
            info.feedbackType = android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_GENERIC;
            info.flags = android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS |
                         android.accessibilityservice.AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS |
                         android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
            info.notificationTimeout = 100;
            setServiceInfo(info);
            Log.i(TAG, "VoiceAccessibilityService connected and dynamically configured");
        } catch (Throwable t) {
            Log.e(TAG, "Failed to configure AccessibilityServiceInfo", t);
        }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null) return;

        int eventType = event.getEventType();
        if (eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED ||
            eventType == AccessibilityEvent.TYPE_VIEW_FOCUSED) {

            CharSequence pkgName = event.getPackageName();
            CharSequence clsName = event.getClassName();
            if (pkgName != null) {
                WiskeyRamblerBridge.getInstance().updateForegroundApp(
                        pkgName.toString(),
                        clsName != null ? clsName.toString() : ""
                );
            }
        }
    }

    @Override
    public void onInterrupt() {
        Log.w(TAG, "VoiceAccessibilityService interrupted");
    }

    @Override
    public void onDestroy() {
        if (instance == this) {
            instance = null;
        }
        super.onDestroy();
        Log.i(TAG, "VoiceAccessibilityService destroyed");
    }

    public static boolean isServiceConnected() {
        return instance != null;
    }

    public static VoiceAccessibilityService getInstance() {
        return instance;
    }

    /**
     * Fallback text injection when LatinIME InputConnection is unavailable.
     * Attempts ACTION_SET_TEXT on the focused input node; if unsupported,
     * stages to clipboard for manual paste.
     */
    public static boolean injectFallbackText(String text) {
        VoiceAccessibilityService service = instance;
        if (service == null || text == null || text.isEmpty()) {
            return false;
        }

        try {
            AccessibilityNodeInfo root = service.getRootInActiveWindow();
            if (root == null) {
                return false;
            }

            AccessibilityNodeInfo focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
            if (focused != null && focused.isEditable()) {
                Bundle arguments = new Bundle();
                arguments.putCharSequence(
                        AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
                boolean success = focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments);
                if (success) {
                    Log.i(TAG, "Successfully injected text via Accessibility ACTION_SET_TEXT");
                    return true;
                }
            }

            // Secondary fallback: Clipboard staging
            ClipboardManager cm = (ClipboardManager) service.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                ClipData clip = ClipData.newPlainText("Wiskey Dictation", text);
                cm.setPrimaryClip(clip);
                Log.i(TAG, "Staged dictated text to primary clipboard buffer");
                return true;
            }
        } catch (Throwable t) {
            Log.e(TAG, "Fallback accessibility injection error", t);
        }
        return false;
    }
}
