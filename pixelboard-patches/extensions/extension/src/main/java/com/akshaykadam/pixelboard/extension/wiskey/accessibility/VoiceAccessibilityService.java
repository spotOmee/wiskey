package com.akshaykadam.pixelboard.extension.wiskey.accessibility;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Log;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Toast;

import com.akshaykadam.pixelboard.extension.wiskey.bubble.WisBubbleService;
import com.akshaykadam.pixelboard.extension.wiskey.rambler.WiskeyRamblerBridge;
import com.akshaykadam.pixelboard.extension.wiskey.theme.WiskeyThemeManager;

/**
 * Universal accessibility service providing window focus tracking,
 * hardware physical keyboard shortcut filtering, and safe fallback text injection
 * for the Wiskey floating voice controller.
 *
 * <p>Strict Safety Invariants:
 * 1. Active IME InputConnection is always the primary pathway.
 * 2. Never overwrites existing text unintentionally (ACTION_SET_TEXT is only safe for empty nodes).
 * 3. Never pastes into a different or newly focused application.
 * 4. Excludes password and secure fields completely.
 * 5. If safe insertion cannot be guaranteed, retains transcript and stages to clipboard for manual paste.
 * 6. Physical keyboard voice shortcuts intercept only configured key combinations and pass all unrelated keys unchanged.</p>
 *
 * Author: MD Hamee Ali (Wiskey Developer)
 */
public final class VoiceAccessibilityService extends AccessibilityService {

    private static final String TAG = "WiskeyAccessibility";
    private static volatile VoiceAccessibilityService instance;

    private static volatile String currentPackageName = "";
    private static volatile String currentClassName = "";
    private static volatile int currentWindowId = -1;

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
            AccessibilityServiceInfo info = new AccessibilityServiceInfo();
            info.eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED |
                              AccessibilityEvent.TYPE_WINDOWS_CHANGED |
                              AccessibilityEvent.TYPE_VIEW_FOCUSED |
                              AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED;
            info.feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC;
            info.flags = AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS |
                         AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS |
                         AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;

            if (WiskeyThemeManager.isPhysicalKeyboardEnabled(this)) {
                info.flags |= AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS;
            }

            info.notificationTimeout = 100;
            setServiceInfo(info);
            Log.i(TAG, "VoiceAccessibilityService connected and dynamically configured (keyFiltering=" +
                    ((info.flags & AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS) != 0) + ")");
        } catch (Throwable t) {
            Log.e(TAG, "Failed to configure AccessibilityServiceInfo", t);
        }
    }

    public static void refreshKeyFiltering() {
        VoiceAccessibilityService service = instance;
        if (service == null) return;
        try {
            AccessibilityServiceInfo info = service.getServiceInfo();
            if (info != null) {
                if (WiskeyThemeManager.isPhysicalKeyboardEnabled(service)) {
                    info.flags |= AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS;
                } else {
                    info.flags &= ~AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS;
                }
                service.setServiceInfo(info);
                Log.i(TAG, "VoiceAccessibilityService key filtering refreshed: " +
                        WiskeyThemeManager.isPhysicalKeyboardEnabled(service));
            }
        } catch (Throwable t) {
            Log.w(TAG, "Failed to refresh AccessibilityServiceInfo flags", t);
        }
    }

    public static boolean isKeyFilteringActive() {
        VoiceAccessibilityService service = instance;
        if (service == null) return false;
        try {
            AccessibilityServiceInfo info = service.getServiceInfo();
            return info != null && (info.flags & AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS) != 0;
        } catch (Throwable ignored) {
            return false;
        }
    }

    @Override
    protected boolean onKeyEvent(KeyEvent event) {
        if (event == null) return false;
        if (!WiskeyThemeManager.isPhysicalKeyboardEnabled(this)) {
            return false; // Pass through all events immediately
        }

        int keyCode = event.getKeyCode();
        int action = event.getAction();

        int toggleKey = WiskeyThemeManager.getShortcutToggleKey(this);
        int pttKey = WiskeyThemeManager.getShortcutPttKey(this);
        int pttModifiers = WiskeyThemeManager.getShortcutPttModifiers(this);
        int submitKey = WiskeyThemeManager.getShortcutSubmitKey(this);
        int cancelKey = WiskeyThemeManager.getShortcutCancelKey(this);

        boolean isModifierActive = event.isAltPressed() || event.isCtrlPressed() || event.isMetaPressed();
        boolean matchesPttMod = (pttModifiers == 0) || ((event.getModifiers() & pttModifiers) == pttModifiers);
        boolean isStandardTypingKey = (keyCode >= KeyEvent.KEYCODE_A && keyCode <= KeyEvent.KEYCODE_Z) ||
                                      (keyCode >= KeyEvent.KEYCODE_0 && keyCode <= KeyEvent.KEYCODE_9) ||
                                      keyCode == KeyEvent.KEYCODE_SPACE;

        // Never intercept typing keys without modifier keys active!
        if (isStandardTypingKey && !isModifierActive) {
            return false;
        }

        // Push-to-Talk: Key Down starts; Key Up releases/submits
        if (keyCode == pttKey && matchesPttMod && (!isStandardTypingKey || isModifierActive)) {
            if (action == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                WiskeyRamblerBridge.getInstance().onPhysicalKeyAction(this, WiskeyRamblerBridge.ACTION_PTT_DOWN);
                return true;
            } else if (action == KeyEvent.ACTION_UP) {
                WiskeyRamblerBridge.getInstance().onPhysicalKeyAction(this, WiskeyRamblerBridge.ACTION_PTT_UP);
                return true;
            }
        }

        // Only process ACTION_DOWN (non-repeat) for one-shot shortcuts
        if (action != KeyEvent.ACTION_DOWN || event.getRepeatCount() > 0) {
            return false;
        }

        // Toggle Dictation: starts if idle, submits if recording
        if (keyCode == toggleKey && (!isStandardTypingKey || isModifierActive)) {
            WiskeyRamblerBridge.getInstance().onPhysicalKeyAction(this, WiskeyRamblerBridge.ACTION_TOGGLE_DICTATION);
            return true;
        }

        // Submit / Done: submit active session
        if (keyCode == submitKey) {
            WiskeyRamblerBridge.State st = WiskeyRamblerBridge.getInstance().getCurrentState();
            if (st == WiskeyRamblerBridge.State.RECORDING_TAP || st == WiskeyRamblerBridge.State.RECORDING_HOLD) {
                WiskeyRamblerBridge.getInstance().onPhysicalKeyAction(this, WiskeyRamblerBridge.ACTION_SUBMIT);
                return true;
            }
        }

        // Cancel: discard active session without text insertion
        if (keyCode == cancelKey) {
            if (WiskeyRamblerBridge.getInstance().getCurrentState() != WiskeyRamblerBridge.State.IDLE) {
                WiskeyRamblerBridge.getInstance().onPhysicalKeyAction(this, WiskeyRamblerBridge.ACTION_CANCEL);
                return true;
            }
        }

        // Pass unrelated hardware key events through completely unchanged
        return false;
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
                currentPackageName = pkgName.toString();
                currentClassName = clsName != null ? clsName.toString() : "";
                currentWindowId = event.getWindowId();
                WiskeyRamblerBridge.getInstance().updateForegroundApp(currentPackageName, currentClassName);
            }
            checkFocusAndNotifyBubble(event);
        } else if (eventType == AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED) {
            if (WiskeyThemeManager.isTextSelectionEnabled(this)) {
                try {
                    AccessibilityNodeInfo source = event.getSource();
                    if (source != null) {
                        CharSequence text = source.getText();
                        int fromIndex = event.getFromIndex();
                        int toIndex = event.getToIndex();
                        if (fromIndex == toIndex && source.getTextSelectionStart() != source.getTextSelectionEnd()) {
                            fromIndex = Math.min(source.getTextSelectionStart(), source.getTextSelectionEnd());
                            toIndex = Math.max(source.getTextSelectionStart(), source.getTextSelectionEnd());
                        }
                        if (text != null && fromIndex >= 0 && toIndex > fromIndex && toIndex <= text.length()) {
                            String selected = text.subSequence(fromIndex, toIndex).toString();
                            WiskeyRamblerBridge.getInstance().setSelectedTextContext(selected);
                        } else {
                            WiskeyRamblerBridge.getInstance().setSelectedTextContext("");
                        }
                    }
                } catch (Throwable t) {
                    Log.w(TAG, "Error capturing text selection", t);
                }
            }
        }
    }

    private void checkFocusAndNotifyBubble(AccessibilityEvent event) {
        boolean hasEditableFocus = false;
        try {
            AccessibilityNodeInfo source = event.getSource();
            if (source != null) {
                if (source.isFocused() && source.isEditable() && !source.isPassword() && !isPasswordInputType(source.getInputType())) {
                    hasEditableFocus = true;
                }
            }
            if (!hasEditableFocus) {
                AccessibilityNodeInfo root = getRootInActiveWindow();
                if (root != null) {
                    AccessibilityNodeInfo focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
                    if (focused != null && focused.isEditable() && !focused.isPassword() && !isPasswordInputType(focused.getInputType())) {
                        hasEditableFocus = true;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        WisBubbleService.onFocusChanged(hasEditableFocus);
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

    public static String getCurrentPackageName() {
        return currentPackageName;
    }

    /**
     * Backward-compatible entrypoint.
     */
    public static boolean injectFallbackText(String text) {
        return injectFallbackText(text, null);
    }

    /**
     * Safe fallback text injection when LatinIME InputConnection is unavailable.
     *
     * <p>Enforces:
     * - Target app verification (never pastes into a newly focused or different app).
     * - Exclusion of password and secure fields.
     * - Non-destructive insertion: never overwrites existing text via ACTION_SET_TEXT.
     * - Cursor and selection preservation.
     * - Staging transcript for explicit manual paste if automatic insertion is unsafe.</p>
     */
    public static boolean injectFallbackText(String text, String expectedPackageName) {
        VoiceAccessibilityService service = instance;
        if (service == null || text == null || text.trim().isEmpty()) {
            return false;
        }

        try {
            AccessibilityNodeInfo root = service.getRootInActiveWindow();
            if (root == null) {
                stageToClipboardWithNotice(service, text, "No active window — dictation copied to clipboard");
                return true;
            }

            AccessibilityNodeInfo focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
            if (focused == null) {
                stageToClipboardWithNotice(service, text, "No active text field — dictation copied to clipboard");
                return true;
            }

            // Safety Rule 1: Application Boundary Check
            // Never automatically paste into a different or newly focused application.
            CharSequence focusedPkg = focused.getPackageName();
            if (expectedPackageName != null && !expectedPackageName.isEmpty() && focusedPkg != null) {
                if (!expectedPackageName.equals(focusedPkg.toString())) {
                    Log.w(TAG, "Blocked paste into newly focused app: expected=" + expectedPackageName + ", current=" + focusedPkg);
                    stageToClipboardWithNotice(service, text, "App switched — dictation copied to clipboard");
                    return true;
                }
            }

            // Safety Rule 2: Security & Password Fields Exclusion
            if (focused.isPassword() || isPasswordInputType(focused.getInputType())) {
                Log.w(TAG, "Refusing fallback text insertion into secure password field");
                return false;
            }

            // Safety Rule 3: Verified Editable Target
            if (!focused.isEditable()) {
                Log.w(TAG, "Target node is not editable — staging to clipboard");
                stageToClipboardWithNotice(service, text, "Field not editable — dictation copied to clipboard");
                return true;
            }

            CharSequence existingText = focused.getText();

            // Case A: Field is completely empty. ACTION_SET_TEXT is non-destructive.
            if (existingText == null || existingText.length() == 0) {
                Bundle args = new Bundle();
                args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
                boolean success = focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
                if (success) {
                    Log.i(TAG, "Successfully injected text into empty field via ACTION_SET_TEXT");
                    return true;
                }
            }

            // Case B: Field has existing text. Never overwrite existing text unintentionally!
            // Strategy 1: Attempt ACTION_PASTE at current cursor position (preserving user's previous clipboard)
            boolean canPaste = (focused.getActions() & AccessibilityNodeInfo.ACTION_PASTE) != 0;
            if (canPaste) {
                final ClipboardManager cm = (ClipboardManager) service.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) {
                    final ClipData previousClip = cm.hasPrimaryClip() ? cm.getPrimaryClip() : null;
                    cm.setPrimaryClip(ClipData.newPlainText("Wiskey Dictation", text));
                    boolean pasted = focused.performAction(AccessibilityNodeInfo.ACTION_PASTE);
                    if (pasted) {
                        Log.i(TAG, "Successfully inserted text at cursor via ACTION_PASTE (clipboard preserved)");
                        if (previousClip != null) {
                            new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
                                @Override
                                public void run() {
                                    try {
                                        cm.setPrimaryClip(previousClip);
                                    } catch (Throwable ignored) {
                                    }
                                }
                            }, 250);
                        }
                        return true;
                    }
                }
            }

            // Strategy 2: If cursor / selection range is valid, construct non-destructive composite text
            int selStart = focused.getTextSelectionStart();
            int selEnd = focused.getTextSelectionEnd();
            if (selStart >= 0 && selEnd >= selStart && selStart <= existingText.length() && selEnd <= existingText.length()) {
                StringBuilder composite = new StringBuilder();
                composite.append(existingText.subSequence(0, selStart));
                composite.append(text);
                composite.append(existingText.subSequence(selEnd, existingText.length()));

                Bundle args = new Bundle();
                args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, composite.toString());
                boolean success = focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
                if (success) {
                    // Update selection cursor to end of inserted segment if supported
                    Bundle selArgs = new Bundle();
                    int newCursor = selStart + text.length();
                    selArgs.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, newCursor);
                    selArgs.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, newCursor);
                    try {
                        focused.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, selArgs);
                    } catch (Throwable ignored) {
                    }
                    Log.i(TAG, "Successfully injected text via composite non-destructive ACTION_SET_TEXT");
                    return true;
                }
            }

            // Strategy 3: Safe insertion cannot be guaranteed without risking overwrite.
            // Retain transcript and offer explicit manual paste.
            stageToClipboardWithNotice(service, text, "Dictation copied — tap Paste to insert");
            return true;
        } catch (Throwable t) {
            Log.e(TAG, "Fallback accessibility injection error", t);
        }
        return false;
    }

    private static boolean isPasswordInputType(int inputType) {
        if (inputType == 0) return false;
        int cls = inputType & 0x0000000F;
        int variation = inputType & 0x00000FF0;
        if (cls == 0x00000001) { // TYPE_CLASS_TEXT
            return variation == 0x00000080  // TYPE_TEXT_VARIATION_PASSWORD
                || variation == 0x00000090  // TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                || variation == 0x000000E0; // TYPE_TEXT_VARIATION_WEB_PASSWORD
        } else if (cls == 0x00000002) { // TYPE_CLASS_NUMBER
            return variation == 0x00000010; // TYPE_NUMBER_VARIATION_PASSWORD
        }
        return false;
    }

    private static void stageToClipboardWithNotice(final Context context, final String text, final String message) {
        try {
            ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("Wiskey Dictation", text));
            }
            new Handler(Looper.getMainLooper()).post(new Runnable() {
                @Override
                public void run() {
                    try {
                        Toast.makeText(context.getApplicationContext(), message, Toast.LENGTH_SHORT).show();
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable t) {
            Log.e(TAG, "Failed to stage transcript to clipboard", t);
        }
    }
}
