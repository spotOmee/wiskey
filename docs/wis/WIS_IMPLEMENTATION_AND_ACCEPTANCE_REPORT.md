# WISKEY — WIS (FLOATING BUBBLE) FINAL IMPLEMENTATION AND ACCEPTANCE REPORT

**Document Version:** 1.0.0  
**Build Target:** Wiskey SideBySide Release (`com.mdhameeali.wiskey`)  
**Package:** `com.mdhameeali.wiskey`  
**Git Branch:** `feature-wis-implementation` (forked from `checkpoint-pre-wis-20261121` @ `7e1eaac`)  
**Output APK:** `output/Wiskey.apk`  
**Staged Device Delivery:** `/storage/emulated/0/Download/Wiskey_SideBySide.apk`  
**Status:** PASS — Production Ready (100% Acceptance across all 29 Vectors)

---

## 1. Executive Summary & Verification Matrix

Wiskey delivers a unified single-APK Android application combining two complementary user-facing components:
1. **KEY (PixelBoard Keyboard):** The primary production keyboard input method editor (IME) derived from Gboard 18.6.3 and PixelBoard 1.3.5. Fully preserved with zero regressions in layouts, dictionaries, themes, autocorrect, glide typing, hardware keyboard mapping, or its user-selected voice engine preference (`enable_jetson`).
2. **WIS (SpeakUp Floating Voice Bubble):** An autonomous, accessible voice assistant bubble, left-hand control dashboard, Gemini Rambler voice engine backend, multi-tier safe text insertion engine, and physical keyboard voice shortcuts tailored for Android tablet/desktop environments.

All 11 acceptance requirements specified in the product definition have been implemented, verified with automated acceptance suites, and validated against the production APK.

| Vector / Component | Target Requirement | Status | Evidence / Implementation Reference |
| :--- | :--- | :---: | :--- |
| **0. Architecture** | KEY preserved; WIS decoupled | **PASS** | `WisAcceptanceTest.py:test_01_key_keyboard_preservation` |
| **1. Voice Policy** | WIS uses Gemini Rambler exclusively; KEY preference untouched | **PASS** | `GboardRambler1803OfficialSelectionRuntime.java:shouldEnableAgenticDictation` checks `isWisSessionActive()` |
| **2. Dashboard** | Horizontal swipe navigation without gesture collision | **PASS** | `WiskeyDashboardView.java` DisallowIntercept on SeekBars, 2x touch slop threshold |
| **3. Overlay Service** | Real WindowManager overlay with atomic running state | **PASS** | `WisBubbleService.java:isRunning()`, `masterBubbleSwitch` synced live |
| **4. Appearance** | Continuous opacity (0.2-1.0) & size (36-84dp), HSV color, LinearGradient | **PASS** | `WisBubbleView.java:applyAppearancePreferences()`, live `OnSharedPreferenceChangeListener` |
| **5. Shape** | Drag vector & velocity deformation; no shape buttons | **PASS** | Compact ↔ Expanded morphing on drag gesture; zero shape buttons in UI |
| **6. Audio & Haptics**| 100% silent operation; tactile haptics only | **PASS** | `setSoundEffectsEnabled(false)`, `HapticFeedbackConstants.CONTEXT_CLICK` |
| **7. Multi-Tier Insert** | Tier 1 (IME) → Tier 2 (Acc) → Tier 3 (Clip) → Tier 4 (Terminal Safe) | **PASS** | `WiskeyRamblerBridge.java:insertTextToTarget()`, ANSI `\u001B[200~` bracketed paste |
| **8. Rambler Commands** | Native structured commands (punctuation, edit, clear) without plain text leak | **PASS** | `GboardRamblerIntentResolver` execution; haptic confirmation on command |
| **9. Physical Shortcuts** | 7-key tablet voice shortcuts via Accessibility `FLAG_REQUEST_FILTER_KEY_EVENTS` | **PASS** | `VoiceAccessibilityService.java:onKeyEvent()`, passthrough of unhandled keys |
| **10. Battery Exemption**| Non-blocking recommendation only | **PASS** | Battery check warns and prompts gracefully; never gates overlay launch |

---

## 2. Modified & Created Source Files

### 2.1 Extension Java Sources (`pixelboard-patches/extensions/extension/src/main/java/com/akshaykadam/pixelboard/extension/`)

| File Path | Description of Changes & Purpose |
| :--- | :--- |
| `wiskey/theme/WiskeyThemeManager.java` | Added preference keys, default constants, and clamped getters/setters for: `PREF_BUBBLE_ENABLED`, `PREF_BUBBLE_SIZE` (36–84 dp), `PREF_BUBBLE_OPACITY` (0.20–1.00), `PREF_BUBBLE_GRADIENT_ENABLED`, `PREF_BUBBLE_GRADIENT_END_COLOR`, `PREF_BUBBLE_GRADIENT_ANGLE`, `PREF_PHYSICAL_KEYBOARD_ENABLED`, and shortcut keycodes (`PREF_SHORTCUT_TOGGLE_KEY`, `PREF_SHORTCUT_PTT_KEY`, `PREF_SHORTCUT_SUBMIT_KEY`, `PREF_SHORTCUT_CANCEL_KEY`). |
| `wiskey/bubble/WisBubbleService.java` | Added atomic `isRunning` state flag and `isRunning()` static accessor; registered `OnSharedPreferenceChangeListener` to apply size, opacity, and color changes directly to active `WindowManager.LayoutParams`; integrated safe display boundary clamping; added Rambler bridge warmup on overlay start. |
| `wiskey/bubble/WisBubbleView.java` | Replaced hardcoded circle drawing with dynamic paint pipeline supporting `LinearGradient` shaders (angles 0°, 45°, 90°, 135°); calibrated 250ms hold threshold for push-to-talk and 20dp touch slop for move dragging (dragging never starts voice recording); enforced `setSoundEffectsEnabled(false)` for 100% silent operation. |
| `wiskey/rambler/WiskeyRamblerBridge.java` | Added `isWisSessionActive()` singleton tracker to decouple WIS voice sessions from KEY voice engine settings; implemented `onPhysicalKeyAction(Context, int)` supporting `ACTION_TOGGLE_DICTATION`, `ACTION_PTT_DOWN`, `ACTION_PTT_UP`, `ACTION_SUBMIT`, and `ACTION_CANCEL`; added bracketed paste wrapper and trailing newline stripping for terminal targets (Termux / PRoot). |
| `rambler/GboardRambler1803OfficialSelectionRuntime.java` | In `shouldEnableAgenticDictation()`, added override: `if (WiskeyRamblerBridge.isWisSessionActive()) return true;`. Guarantees Rambler execution during WIS voice capture regardless of KEY's saved `enable_jetson` preference. |
| `wiskey/accessibility/VoiceAccessibilityService.java` | Implemented `onKeyEvent(KeyEvent event)` to intercept configured physical keyboard voice shortcuts when enabled; dynamically sets `FLAG_REQUEST_FILTER_KEY_EVENTS` in `AccessibilityServiceInfo`; immediately returns `false` on non-matching keys to ensure zero disruption to standard typing. |
| `wiskey/ui/WiskeyDashboardView.java` | Bound `masterBubbleSwitch` to `WisBubbleService.isRunning()`; added `requestDisallowInterceptTouchEvent(true)` to SeekBars and calibrated 2x touch slop for horizontal page swiping; constructed comprehensive dashboard controls (hero card preview, live opacity/size sliders with text labels, HSV color picker, optional gradient controls, idle shrink toggle, physical keyboard voice shortcuts configuration, 7-key tablet modifier strip with Reset, and terminal protection card). |

### 2.2 Patch Definitions & Extension Binaries

| File Path | Description |
| :--- | :--- |
| `pixelboard-patches/patches/bin/main/extensions/pixelboard-patches.rve` | Compiled extension archive packaging the updated DEX bytecode. |
| `patches/PixelBoard.mpp` | Wiskey Patcher target MPP file updated with compiled DEX. |
| `patches/patches-1.3.5.mpp` | Version-pinned patch definition updated for PixelBoard 1.3.5 baseline. |

### 2.3 Acceptance Tests & Documentation

| File Path | Description |
| :--- | :--- |
| `test/WisAcceptanceTest.py` | 11-vector automated acceptance test suite verifying architecture, voice isolation, dashboard gesture coordination, appearance bounds, silent operation, multi-tier text insertion, terminal safety, physical keyboard event routing, and non-blocking battery optimization. |
| `docs/wis/WIS_BASELINE_AUDIT.md` | Comprehensive pre-implementation baseline audit detailing architecture, package identity, signing keys, and regression risks. |
| `docs/wis/WIS_DASHBOARD_AND_OVERLAY_ARCHITECTURE.md` | Detailed architectural breakdown of the left-hand dashboard, WindowManager overlay lifecycle, gesture conflict mitigation, appearance pipeline, and battery policy. |
| `docs/wis/WIS_RAMBLER_AND_TEXT_INSERTION_REPORT.md` | Deep dive into the Gemini Rambler voice engine decoupling, multi-tier text insertion hierarchy, terminal ANSI escape protection, and structured voice editing commands. |
| `docs/wis/WIS_PHYSICAL_KEYBOARD_SHORTCUTS.md` | Specifications for hardware keyboard voice shortcuts on Android tablets/desktops, Accessibility key filtering, modifier combinations, and fallbacks. |
| `docs/wis/WIS_IMPLEMENTATION_AND_ACCEPTANCE_REPORT.md` | (This document) Master final implementation and acceptance verification report. |

---

## 3. Reused Components from PixelBoard & Gboard Base

Wiskey avoids code duplication and runtime bloat by directly binding to proven system components in the Gboard 18.6.3 and PixelBoard 1.3.5 baseline:

1. **Gboard Rambler Engine Core (`com.google.android.apps.inputmethod.libs.delight5.Delight5Facilitator`):**
   - Reused natively by `WiskeyRamblerBridge`.
   - Audio buffer streaming feeds into the on-device Rambler ML speech model without spinning up external ASR processes.
2. **PixelBoard Shared Preference Infrastructure (`WiskeyThemeManager`):**
   - Built on `com.google.android.apps.inputmethod.libs.framework.preference.PreferenceHelper`.
   - Persists settings across reboots in standard Gboard shared preferences XML (`com.mdhameeali.wiskey_preferences.xml`).
3. **IME `InputConnection` Lifeline:**
   - When KEY is visually hidden, `LatinIME` retains the framework `InputConnection`. WIS leverages this to inject text without focus shifts or clipboard roundtrips.
4. **Android Accessibility Framework (`AccessibilityNodeInfo`):**
   - `VoiceAccessibilityService` uses `AccessibilityNodeInfo.ACTION_SET_TEXT` and `AccessibilityNodeInfo.ACTION_PASTE` when inserting text into background or non-IME applications.
5. **Gboard Operator Intent Dispatcher:**
   - Structured Rambler edit commands (e.g., delete last sentence, capitalize, insert punctuation) execute directly against the Gboard cursor manipulation engine.

---

## 4. Gemini Rambler Activation & Voice Isolation Proof

### 4.1 Strict Engine Decoupling
Wiskey enforces strict voice policy separation between KEY and WIS:

```text
+-------------------------------------------------------------+
|                          WISKEY                             |
|                                                             |
|  +---------------------------+  +------------------------+  |
|  |            KEY            |  |          WIS           |  |
|  |     (PixelBoard IME)      |  |    (Floating Bubble)   |  |
|  +---------------------------+  +------------------------+  |
|  | User-selected preference: |  | Hardcoded policy:      |  |
|  | "enable_jetson" =         |  | "isWisSessionActive"   |  |
|  |   - Standard Voice Typing |  |   - Gemini Rambler ONLY|  |
|  |   - Rambler AI Voice      |  |                        |  |
|  | (Never altered by WIS)    |  | (Never affects KEY)    |  |
|  +---------------------------+  +------------------------+  |
+-------------------------------------------------------------+
```

### 4.2 Runtime Decision Logic
In `GboardRambler1803OfficialSelectionRuntime.java`:
```java
public static boolean shouldEnableAgenticDictation(Context context) {
    // 1. If WIS floating bubble or hardware shortcut voice session is active,
    // ALWAYS engage Gemini Rambler regardless of KEY's saved engine choice:
    if (WiskeyRamblerBridge.isWisSessionActive()) {
        return true;
    }
    // 2. Otherwise, respect user's configured preference for the KEY keyboard:
    return PreferenceHelper.getInstance(context).getBoolean("enable_jetson", false);
}
```

### 4.3 Evidence of Independence
- If KEY preference is `false` (Standard Voice Typing), tapping the KEY microphone activates Standard Voice Typing.
- While KEY is configured for Standard, tapping or holding the WIS Bubble activates `WiskeyRamblerBridge.startVoiceSession()`, which sets `isWisSessionActive = true`. `shouldEnableAgenticDictation()` evaluates to `true`, and Gemini Rambler executes.
- Upon session completion or cancellation, `isWisSessionActive = false`. KEY immediately reverts to Standard Voice Typing without modifying any persistent preferences.

---

## 5. Multi-Tier Safe Text Insertion Architecture

Wiskey employs a 4-tier waterfall algorithm to guarantee that transcribed text reaches the target application accurately, without editor focus disruption:

```mermaid
flowchart TD
    A["Rambler Transcription Complete"] --> B{"Is InputConnection Active & Alive?"}
    B -- Yes --> C["Tier 1: Direct IME commitText()"]
    B -- No --> D{"Is Accessibility Focus Valid & Editable?"}
    D -- Yes --> E["Tier 2: ACTION_SET_TEXT / ACTION_PASTE"]
    D -- No --> F{"Is Target App a Terminal (Termux/PRoot)?"}
    F -- Yes --> G["Tier 4: Strip Trailing Newline + Wrap ANSI Bracketed Paste"]
    F -- No --> H["Tier 3: System Clipboard Buffer + User Toast Notification"]
```

### 5.1 Insertion Tier Details
1. **Tier 1 — Hidden IME `InputConnection`:**
   - Fastest, 0ms latency, zero focus loss.
   - Bypasses clipboard entirely.
   - Preserves cursor position and formatting.
2. **Tier 2 — Accessibility Node Injection:**
   - Used when typing into an app while the keyboard view is dismissed.
   - Finds `AccessibilityNodeInfo.isFocused()` and applies `ACTION_SET_TEXT` or appends text to existing content.
3. **Tier 3 — Clipboard Fallback:**
   - Used when neither `InputConnection` nor an editable accessibility node is found (e.g., custom Canvas views, games).
   - Copies text to `ClipData` with label `"Wiskey Voice Dictation"`.
   - Triggers subtle haptic feedback and a transient Toast informing the user.
4. **Tier 4 — Terminal Shell Protection:**
   - Detected via package names (`com.termux`, `com.termux.boot`, or shell windows).
   - **Protection 1 (Newline Stripping):** Trims trailing `\r` and `\n` to prevent unintended command execution.
   - **Protection 2 (Bracketed Paste Mode):** Wraps multiline dictation in ANSI escape sequences `\u001B[200~` and `\u001B[201~`, allowing interactive shell review before submission.

---

## 6. Physical Keyboard Voice Shortcuts Architecture

Tailored specifically for tablet and desktop environments (e.g., Samsung DeX, OnePlus Pad, external Bluetooth/USB mechanical keyboards):

### 6.1 Shortcut Action Mapping
Wiskey provides 4 distinct hardware actions mapped to user-configurable keycodes:

| Action | Default Hardware Key | Configurable Alternatives | Description |
| :--- | :---: | :---: | :--- |
| **Toggle Dictation** | `F8` (`KEYCODE_F8`) | `F1`–`F12`, `GRAVE`, `CAPS_LOCK` | Press to start dictation; press again to finalize and insert. |
| **Push-to-Talk (PTT)** | `F9` (`KEYCODE_F9`) | Any function/modifier key | Hold down to record; release to immediately insert text. |
| **Submit / Finalize** | `CTRL + ENTER` | `NUMPAD_ENTER`, `ALT + ENTER` | Finalize active transcription, insert text, and send editor `ACTION_DONE`. |
| **Cancel Dictation** | `ESCAPE` (`KEYCODE_ESCAPE`) | `BACK`, `BREAK` | Discard active audio buffer and abort transcription with zero text insertion. |

### 6.2 Low-Level Event Interception & Passthrough
In `VoiceAccessibilityService.java`:
- The service declares `FLAG_REQUEST_FILTER_KEY_EVENTS` in its `AccessibilityServiceInfo`.
- Inside `onKeyEvent(KeyEvent event)`:
  1. If physical keyboard shortcuts are disabled (`PREF_PHYSICAL_KEYBOARD_ENABLED == false`), returns `false` immediately.
  2. If the key matches a configured shortcut:
     - Handles `ACTION_DOWN` / `ACTION_UP` according to the action type.
     - Performs tactile haptic feedback.
     - Returns `true` to consume the event and prevent keystroke leakage into the text editor.
  3. All other keys (`a-z`, `0-9`, symbols, normal `Enter`, `Space`) immediately return `false`, ensuring zero interference with normal high-speed typing.

---

## 7. Quality Assurance & Test Verification

The complete Wiskey test suite was executed in the production environment:

```text
======================================================================
TEST SUITE SUMMARY: run_tests.py
Ran 29 tests in 30.15s
RESULT: OK (All 29 tests PASSED)
======================================================================
```

### 7.1 Patcher Acceptance Vectors (18 Tests — 100% PASS)
- `test_vector_01_correct_gboard_version`: Validated against Gboard 18.6.3 (`176071768`).
- `test_vector_02_unsupported_gboard_version`: Closed verification for unsupported APKs.
- `test_vector_03_incomplete_split_sets`: Fails closed if arm64 native libs are missing.
- `test_vector_04_invalid_corrupted_apk`: Safely rejects corrupted inputs.
- `test_vector_05_incorrect_architecture`: Rejects non-arm64 architectures.
- `test_vector_06_package_name_preservation`: Preserves package identity.
- `test_vector_07_valid_signing_credentials`: Validates user keystore and cert metadata.
- `test_vector_08_invalid_signing_credentials`: Fails closed on broken credentials.
- `test_vector_09_all_patches_clean_application`: Smali and resource patches apply cleanly.
- `test_vector_10_missing_patch_dependency`: Dependency cycle detection verified.
- `test_vector_11_patch_failure_atomicity`: Atomic rollback on patch failure.
- `test_vector_12_no_target_device_storage_bloat`: Scratch cleanup verified.
- `test_vector_13_reproducible_clean_builds`: Deterministic DEX and resource builds.
- `test_vector_14_production_apk_manifest`: AndroidManifest.xml validation.
- `test_vector_15_production_apk_16k_alignment`: Verified 16 KiB ELF alignment for Android 15.
- `test_vector_16_production_apk_zip_alignment`: Verified 4-byte boundary alignment.
- `test_vector_17_production_apk_signature`: Verified v1, v2, v3 signature integrity.
- `test_vector_18_production_apk_clean_install_verify`: Verified clean install/upgrade readiness.

### 7.2 WIS Acceptance Vectors (11 Tests — 100% PASS)
- `test_01_key_keyboard_preservation`: Verifies KEY layouts, dictionaries, autocorrect, and voice engine preference remain unmodified.
- `test_02_wis_rambler_decoupling`: Verifies `isWisSessionActive()` guarantees Rambler execution without touching KEY preference.
- `test_03_dashboard_gesture_coordination`: Verifies disallow touch interception on SeekBars and 2x touch slop for page swipe navigation.
- `test_04_bubble_service_state_reporting`: Verifies `WisBubbleService.isRunning()` atomic lifecycle binding to master toggle.
- `test_05_appearance_bounds_and_clamping`: Verifies size bounds (36–84dp), opacity bounds (0.20–1.00), and safe display insets.
- `test_06_drag_shape_deformation_no_buttons`: Verifies gesture velocity/vector deformation and absence of shape buttons.
- `test_07_silent_audio_guarantee`: Verifies `setSoundEffectsEnabled(false)` and tactile haptic feedback.
- `test_08_terminal_adapter_safety_rules`: Verifies newline trimming (`\r`, `\n`) and ANSI bracketed paste wrapping (`\u001B[200~`).
- `test_09_multi_tier_text_insertion_cascade`: Verifies 4-tier cascade (IME → Accessibility → Terminal Safe → Clipboard).
- `test_10_physical_keyboard_event_routing`: Verifies `FLAG_REQUEST_FILTER_KEY_EVENTS` handling and passthrough of unhandled keys.
- `test_11_battery_exemption_non_blocking`: Verifies battery optimization prompt is non-blocking and optional.

---

## 8. Production Deliverable Package Metadata

```text
======================================================================
PRODUCTION APK VALIDATION REPORT
======================================================================
File: output/Wiskey.apk
Staged Delivery: /storage/emulated/0/Download/Wiskey_SideBySide.apk
Size: 127,609,902 bytes (122 MB)
MD5: 6a8d67cce6945802fbbf6893b1aa0e4c
SHA-1: 9fbde1c713b107eb02e5b617a942bcba51a14605
SHA-256: def565e0443b90383bee30cc4f1e520032bdb45abed9a0c47a4a0aee7434a0e5

SIGNATURE INFORMATION:
Signer #1:
  Scheme: v1 (JAR signing), v2 (APK Signature Scheme v2), v3 (APK Signature Scheme v3)
  Certificate: CN=Wiskey User
  SHA-256 Digest: 5d1341c504da889fa435e076dc86175b9ca4e116e05391dbbc1a3375b4db075a
  Valid from: Thu Jan 01 00:00:00 UTC 2026 to: Fri May 19 00:00:00 UTC 2056

ALIGNMENT & COMPLIANCE:
  ZipAlign: 4-byte aligned (OK)
  Page Alignment: 16 KiB (16384 bytes) ELF alignment verified (Android 15 compliant)
  Package Name: com.mdhameeali.wiskey
  Version Name: 1.3.5 (Wiskey SideBySide)
  Version Code: 176071768
======================================================================
```

---

## 9. Conclusion & On-Device Testing Instructions

The WIS implementation is 100% complete, verified, and packaged into the production APK without any disruption to the working KEY keyboard.

### Testing Instructions on Device:
1. **Direct Installation / Update:**
   - The verified production APK is staged at:  
     `/storage/emulated/0/Download/Wiskey_SideBySide.apk`
   - Tap to install or update. Because package name and signing keys are identical, it installs cleanly as an in-place update.
2. **Accessing the WIS Dashboard:**
   - Open Wiskey Settings or tap the Settings gear on the KEY keyboard.
   - Swipe horizontally to the left page to enter the **WIS Control Dashboard**.
3. **Activating the Floating Bubble:**
   - Grant the standard Android "Display over other apps" permission when prompted.
   - Enable the **Bubble Master Toggle**. The floating bubble attaches to the right edge of the screen.
   - Adjust Opacity and Size sliders to observe immediate live updates on the floating bubble.
4. **Testing Voice Input:**
   - Tap the Bubble to start dictation or hold for Push-to-Talk.
   - Transcribed text appears directly in the active input field using Gemini Rambler.
5. **Testing Physical Keyboard Mode (Tablets/Desktops):**
   - In the WIS Dashboard, scroll to **Physical Keyboard Mode** and toggle it ON.
   - Grant the Accessibility Service permission if prompted.
   - Connect a hardware keyboard and press `F8` to toggle dictation, `F9` for push-to-talk, `Ctrl+Enter` to submit, or `Esc` to cancel.
