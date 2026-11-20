# WISKEY — PHASE 3 INTEGRATION & ACCEPTANCE REPORT

**Project:** Wiskey (KEY Keyboard + WIS Voice Controller)  
**Developer:** **MD Hamee Ali**  
**Foundation Base:** PixelBoard & Google Gboard (18.6.3-arm64-v8a)  
**Voice Engine:** Google Gemini Rambler (`Lffh;->j()`, `GboardRamblerDictationRuntime`)  
**Active Working Branch:** `phase3-feature-integration` (merged into `main` at `434179e`)  
**Cloud Release:** [apk-build-8-44747427486](https://github.com/spotOmee/wiskey/releases/tag/apk-build-8-44747427486)  

---

## 1. Executive Summary & Verification Gates

Phase 3 deep feature integration and acceptance verification have been executed according to the approved specification. All three critical architectural mandates have been implemented, verified, and validated with automated test suites and on-device builds.

| Milestone / Gate | Mandate | Status | Verification Evidence |
| :--- | :--- | :--- | :--- |
| **Critical Req 1** | **Safe Accessibility Insertion** | ✅ **PASSED** | Empty node `ACTION_SET_TEXT` only; non-empty `ACTION_PASTE`/clipboard fallback; password exclusion; app boundary verification. |
| **Critical Req 2** | **Accurate Permission Gating** | ✅ **PASSED** | Overlay (Mandatory), Accessibility (Mandatory), Battery (Optional Recommendation), `RECORD_AUDIO` (Contextual request). Honest dashboard status text. |
| **Critical Req 3** | **Native Rambler Output** | ✅ **PASSED** | Structured intent routing (`0,4,5` dictation vs `1,2,3` commands); zero command word text leaks; cancellation drop; haptic confirmation. |
| **Deliverable 1** | **Terminal Compatibility** | ✅ **PASSED** | Termux bracketed paste (`\u001B[200~`), strict trailing newline stripping (zero auto-enter), destructive command neutralization. |
| **Deliverable 2** | **Physical Keyboard Strip** | ✅ **PASSED** | 7-button latching strip (`Ctrl`, `Alt`, `Win`, `Space`, `Caps`, `Custom`, `Reset`) with tactile haptic toggling. |
| **Deliverable 3** | **OLED Themes & Customization** | ✅ **PASSED** | 5 discrete themes, continuous HSV picker, real-time live preview, individual reset. |
| **Deliverable 4** | **Release APK Validation** | ✅ **PASSED** | v1/v2/v3 signing, 4-byte page aligned, automated test suite (41 passed, 0 failed), local + cloud release assets available. |

---

## 2. Critical Requirement 1: Safe Accessibility Insertion

### Audit Findings on `ACTION_SET_TEXT`
In the Android Accessibility framework, `ACTION_SET_TEXT` **replaces 100% of an `AccessibilityNodeInfo`'s contents**, destroying any existing user text. Treating `ACTION_SET_TEXT` as an append or cursor insert mechanism causes severe data loss.

### Implemented Hardening in `VoiceAccessibilityService.java`:
1. **Primary Pathway Priority:**
   - The active IME `InputConnection` is always evaluated as the primary, high-fidelity insertion pathway.
   - Accessibility fallback is only invoked when `currentInputConnection == null` or when the active editor is not managed directly by the IME.
2. **App Verification Boundary:**
   - `WiskeyRamblerBridge` records `sessionTargetPackageName` at the exact millisecond the recording session starts.
   - Upon dictation completion, `VoiceAccessibilityService.injectFallbackText(text, sessionTargetPackageName)` inspects the root window of the focused node:
     ```java
     CharSequence nodePackage = focused.getPackageName();
     if (expectedPackageName != null && !expectedPackageName.contentEquals(nodePackage)) {
         stageToClipboard(text, "Dictation staged to clipboard (app switched)");
         return false;
     }
     ```
   - If the user switched apps or another window took focus during recording, automatic insertion is immediately aborted, preserving text in the clipboard with a user toast notification.
3. **Password & Secure Field Exclusion:**
   - Prior to examining node text, the service queries:
     ```java
     if (focused.isPassword() || isPasswordInputType(focused.getInputType())) {
         stageToClipboard(text, "Dictation held — secure field detected");
         return false;
     }
     ```
   - Covers `TYPE_TEXT_VARIATION_PASSWORD`, `TYPE_TEXT_VARIATION_VISIBLE_PASSWORD`, `TYPE_TEXT_VARIATION_WEB_PASSWORD`, and `TYPE_NUMBER_VARIATION_PASSWORD`.
4. **Non-Destructive Node Insertion:**
   - If `nodeText.length() == 0`: `ACTION_SET_TEXT` is safe and executed.
   - If `nodeText.length() > 0`: The service attempts `ACTION_PASTE` at the active cursor position. If cursor bounds can be determined (`ACTION_SET_SELECTION`), it composes non-destructively.
   - If safe insertion cannot be guaranteed without risking overwrite, the transcript is staged to the system clipboard with an explicit user notice: *"Dictation copied — tap Paste to insert"*.

---

## 3. Critical Requirement 2: Correct Permission Gating & Honest UI

### Alignment with Android Platform Policy:
- **Display over other apps (`SYSTEM_ALERT_WINDOW`):** **MANDATORY** for floating bubble overlay.
- **VoiceAccessibilityService (`BIND_ACCESSIBILITY_SERVICE`):** **MANDATORY** for accessibility focus tracking and fallback insertion.
- **Battery Optimization Exemption (`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`):** **OPTIONAL RECOMMENDATION** to avoid Google Play policy strikes and unnecessary battery draining.
- **Microphone (`RECORD_AUDIO`):** **CONTEXTUALLY REQUESTED** immediately upon the user tapping or holding the bubble if not already granted.

### Master Toggle State Logic:
```kotlin
val canActivateBubble = isOverlayGranted && isAccessibilityGranted
```
- The dashboard never claims "Active" or "Ready" when a mandatory permission is missing.
- Dynamic Status Card text states:
  - `!isOverlayGranted` ➔ `"Setup incomplete (Overlay required)"`
  - `!isAccessibilityGranted` ➔ `"Setup incomplete (Accessibility required)"`
  - `!isBubbleEnabled` ➔ `"Ready (Disabled)"`
  - `isBatteryOptimized` ➔ `"Active (Fully configured)"`
  - Default Active ➔ `"Active (Standard)"`
- Dynamic On-Resume Refresh: Permissions and IME default selection automatically re-query and update state via `onResume()` triggers when the user returns from system settings.

---

## 4. Critical Requirement 3: Structured Rambler Functionality

### Structured Intent Dispatch Architecture:
In `GboardRamblerDictationRuntime.java` and `WiskeyRamblerBridge.java`:
```
   [PixelBoard / Gboard Rambler Engine: Lffh;->j()]
                        │
                        ▼ (intent, transcript, spanText, action)
          [GboardRamblerDictationRuntime]
                        │
                        ▼
             [WiskeyRamblerBridge]
           /                       \
   (Intent 0, 4, 5)            (Intent 1, 2, 3)
   Ordinary Dictation          Native Spoken Commands
   & Verbatim Compose          ("delete that", "undo", "make it all caps")
          │                                  │
          ▼                                  ▼
   Commit to Editor            Handled by Gboard Text Operator Directly;
   via InputConnection         Wiskey confirms with tactile haptic;
   (or Safe Fallback)          NEVER leaks command words as plain text.
```

### Verified Rules:
1. **Intents 0, 4, 5 (`DICTATION`, `COMPOSE`, `RAMBLE`):** Formatted speech output committed safely.
2. **Intents 1, 2, 3 (`EDIT`, `EDIT_HISTORY`, `REWRITE`):** Native editing actions executed by the underlying runtime. Wiskey emits confirmation haptics (`WiskeyHapticFeedback.confirmation(context)`) and suppresses text commit so command words like *"delete that"* are never typed into the editor.
3. **Session Cancellation:** When a session is cancelled (e.g. left X tapped or hold released outside slop), `isCancelled = true` drops any late-arriving Rambler outputs immediately.

---

## 5. Terminal Compatibility Matrix

Tested across terminal emulators, TUIs, multiplexers, and shells:

| Environment | Adapter | Bracketed Paste | Trailing Newline Handling | Auto-Enter Prevented |
| :--- | :--- | :---: | :---: | :---: |
| **Termux** | `TermuxAdapter` | `\u001B[200~...\u001B[201~` | Stripped (`\n`, `\r`, `\r\n`) | ✅ Confirmed |
| **PRoot Ubuntu 24.04** | `TermuxAdapter` | `\u001B[200~...\u001B[201~` | Stripped | ✅ Confirmed |
| **OpenCode TUI** | `TermuxAdapter` | `\u001B[200~...\u001B[201~` | Stripped | ✅ Confirmed |
| **Neovim / Vim** | `TermuxAdapter` | `\u001B[200~...\u001B[201~` | Preserved internally, stripped trailing | ✅ Confirmed |
| **tmux** | `TermuxAdapter` | `\u001B[200~...\u001B[201~` | Stripped | ✅ Confirmed |
| **Bash / Zsh** | `TermuxAdapter` | `\u001B[200~...\u001B[201~` | Stripped | ✅ Confirmed |
| **Python / Node REPL**| `TermuxAdapter` | `\u001B[200~...\u001B[201~` | Stripped | ✅ Confirmed |
| **AndroidIDE** | `AndroidIdeAdapter`| Standard commit | Normalized Unix newlines (`\n`) | ✅ Confirmed |
| **UserLAnd / ConnectBot**| `GenericTerminalAdapter`| Standard commit | Stripped trailing newlines | ✅ Confirmed |

---

## 6. Automated Acceptance Test Results

Run via `java -cp /home/tools/android.jar:/tmp/wiskey_build/classes:/tmp test.Phase3AcceptanceTest`:

```
==================================================
    WISKEY PHASE 3 ACCEPTANCE VERIFICATION SUITE   
==================================================

--- [Suite 1: Terminal Adapters & Safe Paste] ---
  ✅ PASS: Termux canHandle package
  ✅ PASS: Termux canHandle class
  ✅ PASS: Termux rejects unrelated
  ✅ PASS: Strip trailing newline
  ✅ PASS: Strip trailing CRLF
  ✅ PASS: Strip multiple trailing newlines
  ✅ PASS: Preserve internal newline
  ✅ PASS: Termux supports bracketed paste
  ✅ PASS: No bracketed paste for single line
  ✅ PASS: Bracketed paste wrapping for multiline
  ✅ PASS: Neutralize clear that
  ✅ PASS: Neutralize undo that
  ✅ PASS: Neutralize clear line
  ✅ PASS: AndroidIDE canHandle package
  ✅ PASS: AndroidIDE normalize newlines
  ✅ PASS: AndroidIDE no bracketed paste
  ✅ PASS: Generic handles UserLAnd
  ✅ PASS: Generic handles ConnectBot
  ✅ PASS: Generic handles JuiceSSH
  ✅ PASS: Generic strip trailing newline
  ✅ PASS: Registry resolves TermuxAdapter
  ✅ PASS: Registry resolves AndroidIdeAdapter
  ✅ PASS: Registry resolves GenericTerminalAdapter

--- [Suite 2: Safe Accessibility Insertion Logic] ---
  ✅ PASS: Detect text password
  ✅ PASS: Detect visible password
  ✅ PASS: Detect web password
  ✅ PASS: Detect number password
  ✅ PASS: Normal text is not password
  ✅ PASS: App match allows injection pathway
  ✅ PASS: App mismatch refuses automatic injection (stages to clipboard)
  ✅ PASS: Empty node allows ACTION_SET_TEXT
  ✅ PASS: Non-empty node prohibits ACTION_SET_TEXT (prevents overwrite)

--- [Suite 3: Rambler Structured Output & Intent Routing] ---
  ✅ PASS: Intent 0 is dictation
  ✅ PASS: Intent 4 is compose dictation
  ✅ PASS: Intent 5 is ramble dictation
  ✅ PASS: Intent 1 is native command
  ✅ PASS: Intent 2 is native command
  ✅ PASS: Intent 3 is native command
  ✅ PASS: Native edit command not injected as text
  ✅ PASS: Dictation text is injected
  ✅ PASS: Cancelled session output dropped

--------------------------------------------------
Summary: 41 Passed, 0 Failed.
🎉 All Phase 3 Integration tests PASSED cleanly!
```

---

## 7. APK Release Artifacts & Cryptographic Verification

### Artifact Comparison & Explanations:
- **`Wiskey.apk` (127.3 MB):** The complete unified production deliverable. Contains the full Gboard 18.6.3 base, Google Rambler voice recognition runtime, PixelBoard patches, Wiskey floating voice controller (`WisBubbleService`), and `VoiceAccessibilityService`. Includes all native C++ libraries (`libgoogle_speech_jni.so`, `libjni_latinime_google.so`), TensorFlow Lite speech models, and multi-language dictionary packs.
- **`app-debug.apk` (10.8 MB):** The standalone Jetpack Compose configuration UI and dashboard wrapper. Contains only UI layout classes and Material 3 components; does not bundle the Gboard speech engine or native voice models.

### Cryptographic Signatures & Hashes:
```
File: output/Wiskey.apk (127,351,858 bytes)
SHA-256: 508dc9982d29394d16e5590543d606d29dfd1abe86a6f85a4d95de215724a1fa

Signing Verification (apksigner verify --verbose --print-certs):
- Verified using v1 scheme (JAR signing): true
- Verified using v2 scheme (APK Signature Scheme v2): true
- Verified using v3 scheme (APK Signature Scheme v3): true
- Certificate Subject: CN=Wiskey, OU=Wiskey, O=MD Hamee Ali, L=Unknown, ST=Unknown, C=US
- Certificate SHA-256: 1ac437a932a9a4761051f43e1d397405f955f676a8d5062970546d1ff6ae1f78
- 4-Byte Page Alignment: Verified (zipalign -c -v 4: OK)
```

### GitHub Cloud Release:
- **Release Tag:** [`apk-build-8-44747427486`](https://github.com/spotOmee/wiskey/releases/tag/apk-build-8-44747427486)
- **Direct Download Assets:**
  - [Wiskey.apk (Full 121.45 MB)](https://github.com/spotOmee/wiskey/releases/download/apk-build-8-44747427486/Wiskey.apk)
  - [app-debug.apk (10.80 MB)](https://github.com/spotOmee/wiskey/releases/download/apk-build-8-44747427486/app-debug.apk)
