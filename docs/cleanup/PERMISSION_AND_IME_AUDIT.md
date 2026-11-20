# Wiskey Permission & IME Architecture Audit (Phase G)

**Date:** 2026-11-20  
**Project:** Wiskey  
**Developer Identity:** MD Hamee Ali  

---

## 1. Declared Android Permissions & Security Rationale

Wiskey enforces a strict principle of minimal privilege. Every declared permission directly supports the core IME input or the floating WIS overlay controller:

| Permission | Protection Level | Purpose & Enforcement |
| :--- | :--- | :--- |
| `android.permission.SYSTEM_ALERT_WINDOW` | Signature / Special | **Required for WIS Bubble.** Allows drawing `WisBubbleView` above third-party applications and terminal emulators via `WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY`. |
| `android.permission.RECORD_AUDIO` | Dangerous (Runtime) | **Required for Voice Capture.** Exclusively routed to Google Gemini Rambler during an active recording session (Tap or Hold). Never accessed silently in the background. |
| `android.permission.FOREGROUND_SERVICE` | Normal | **Required for Overlay Resilience.** Keeps `WisBubbleService` alive while the user navigates between applications and terminal sessions. |
| `android.permission.FOREGROUND_SERVICE_SPECIAL_USE` | Normal (API 34+) | **Required for Android 14+ Compliance.** Categorizes `WisBubbleService` with `foregroundServiceType="specialUse"` as mandated by Google Play / Android 14 requirements. |
| `android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Normal / System | **Required for Background Stability.** Prompts user to exempt Wiskey from aggressive OEM battery killers (Doze mode) to prevent bubble disappearance during background voice dictation. |
| `android.permission.VIBRATE` | Normal | **Required for Tactile Haptics.** Powers subtle Apple-grade tactile feedback during bubble touches, detent snapping, and key presses. |

---

## 2. Accessibility Service Architecture (`VoiceAccessibilityService`)

- **Service Name:** `com.akshaykadam.pixelboard.extension.wiskey.accessibility.VoiceAccessibilityService`
- **Role:** Real-time window and input focus observer.
- **Capabilities:**
  1. Detects the currently active foreground window (`accessibilityEvent.packageName`).
  2. Resolves whether the active app is a recognized terminal emulator (Termux, PRoot Ubuntu, AndroidIDE, ConnectBot, etc.).
  3. Identifies the active `AccessibilityNodeInfo` with focus to ensure dictated text from Rambler is injected into the exact target field even if the full software keyboard is minimized.
- **Privacy Guarantee:** The accessibility service does **not** log, inspect, or transmit keystrokes or user content. Its sole operation is tracking the target window handle for terminal-safe paste operations.

---

## 3. Input Method Service (IME) Lifecycle & Registration

- **Service Component:** `com.android.inputmethod.latin.LatinIME`
- **Manifest Declaration:**
  ```xml
  <service
      android:name="com.android.inputmethod.latin.LatinIME"
      android:directBootAware="true"
      android:exported="true"
      android:permission="android.permission.BIND_INPUT_METHOD">
      <intent-filter>
          <action android:name="android.view.InputMethod"/>
      </intent-filter>
      <meta-data
          android:name="android.view.im"
          android:resource="@xml/method"/>
  </service>
  ```
- **IME Lifecycle Coordination with WIS:**
  1. **Direct Boot Aware:** Wiskey can decrypt and initialize basic keyboard services prior to user credential unlock.
  2. **Active InputConnection Sharing:** When the keyboard is visible, Rambler dispatches committed text via `InputConnection.commitText()`. When the keyboard is minimized and the floating WIS bubble is invoked, `WiskeyRamblerBridge` acquires the current `InputConnection` via `LatinIME`'s internal session or falls back to accessibility-based paste injection for terminal compatibility.
  3. **Terminal Safety Filter:** Trailing newlines are sanitized, and bracketed paste escape codes (`\e[200~` and `\e[201~`) are applied if configured in settings.
