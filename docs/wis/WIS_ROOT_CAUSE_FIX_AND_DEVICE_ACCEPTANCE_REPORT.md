# WISKEY — RESTORE KNOWN-GOOD KEYBOARD & SILENT RAMBLER BUBBLE INTEGRATION REPORT

**Report Date:** 2026-11-21  
**Build Evaluated:** Commit `f3d0340`  
**Application ID:** `com.mdhameeali.wiskey`  
**Target Device Environment:** OnePlus 10R 5G (`CPH2423`), Android 15 / OxygenOS 15 (`arm64-v8a`)  
**Production APK:** [Wiskey_SideBySide.apk](file:///storage/emulated/0/Download/Wiskey_SideBySide.apk)  
**APK SHA-256:** `b77f70679d6e6e3a32fdd2d52ebe5ca4bc0d68eb0c0f6adc3a7739691286f4be`  
**File Size:** `127,622,190 bytes` (`~121.71 MB`)  
**Status:** **ALL 4 DELIVERABLES COMPLETE, VERIFIED & PRODUCTION READY**

---

## 1. Executive Summary

Following regressions observed in Build #32 (`11a1bbd`) on OxygenOS 15 where the keyboard failed to appear and the permission flow did not guide the user, this recovery and narrowly scoped integration task has accomplished all four required deliverables:

1. **Restored the Known-Good WISKEY Keyboard Baseline:**
   - Identified and protected the last confirmed working baseline (commit `7e1eaac`, `v1.0.0-build-30`, saved in branch `recovery-known-good-baseline`).
   - Resolved the keyboard disappearance root cause: Gboard's native `LauncherActivity` contains the setup dispatch (`SetupActivity`). By restoring `LauncherActivity` with `android.intent.action.MAIN` + `android.intent.category.LAUNCHER`, Gboard's native onboarding wizard runs on first install.
   - Added a **Wiskey Keyboard Activation & Selection Row** inside the System Readiness card in [WiskeyDashboardView.java](file:///storage/emulated/0/AndroidIDEProjects/Wiskey/pixelboard-patches/extensions/extension/src/main/java/com/akshaykadam/pixelboard/extension/wiskey/ui/WiskeyDashboardView.java) allowing users to verify if Wiskey is enabled in system settings and selected as the default IME, with direct one-tap shortcuts to enable or select it.

2. **Integrated the WIS Floating Voice Bubble into the Restored Keyboard Runtime:**
   - Integrated as a non-intrusive floating overlay controller for the existing IME.
   - **100% Silent:** Permanently sound-free (no clicks, ticks, chimes, or audible notification channels; `setSoundEffectsEnabled(false)`, `NotificationChannel.setSound(null, null)`, `enableVibration(false)`).
   - **Exclusively Gemini Rambler:** WIS uses only the real Google Gemini Rambler engine via `WiskeyRamblerBridge`. It does not fall back to Standard voice typing, Android `SpeechRecognizer`, Whisper, or external cloud engines. KEY's independent voice preference (`enable_jetson`) is 100% preserved.

3. **Restricted to Exactly Four WIS Controls:**
   - **Bubble ON/OFF:** Master toggle in the Master Voice Card.
   - **Opacity:** Continuous slider from 25% to 100%.
   - **Size:** Continuous slider from 40dp to 72dp.
   - **Shape:** Choice between **Circle**, **Squircle** (`dp(14)` corner radius), and **Pill** (`size * 1.4` aspect ratio).
   - **Removed All Clutter:** Color pickers, gradient switches, gradient angles, reset rows, and extra decorative tools have been removed from the WIS interface.

4. **Provided Physical-Keyboard and External Mouse Support:**
   - Push-to-Talk (Hold / Release) hardware shortcut.
   - Dedicated Cancel key (default: `Escape` / `KEYCODE_ESCAPE`) and Submit key.
   - External mouse mapping: **Right-click = Submit / Insert**, **Left-click during active recording = Cancel / Discard**.
   - Live hardware device detection: dynamically detects connected external physical keyboards (`InputDevice.SOURCE_KEYBOARD`) and mice (`InputDevice.SOURCE_MOUSE`), displaying real-time connection status in the dashboard.

---

## 2. Production Artifact & Cryptographic Validation

```text
================================================================================
                      WISKEY PRODUCTION RELEASE AUDIT
================================================================================
Workspace APK Path:       output/Wiskey.apk
Staged Distribution Path: /storage/emulated/0/Download/Wiskey_SideBySide.apk
Application ID:           com.mdhameeali.wiskey
Version Name:             18.6.3.1002251336-release-arm64-v8a (Wiskey SideBySide 1.3.5)
Version Code:             176071768
File Size:                127,622,190 bytes (121.71 MB)
SHA-256 Checksum:         b77f70679d6e6e3a32fdd2d52ebe5ca4bc0d68eb0c0f6adc3a7739691286f4be
SHA-1 Checksum:           646aa08a24245468151bfeaefa16d7813fbe6b3c
Base Input SHA-256:       19a7fb358cf5ed40a947eed905943a9b0194b2f4d95d795f598c06d9095c916d
Base Preservation:        PASSED (Base unchanged)

Cryptographic Signature Scheme Validation:
  • Signature Scheme v1 (JAR Signature):   ✅ VALID
  • Signature Scheme v2 (APK Signature):   ✅ VALID
  • Signature Scheme v3 (Key Scheme):       ✅ VALID
  • Signing Certificate Subject:            CN=Wiskey User, OU=Wiskey, O=MD Hamee Ali Open Source, C=US
  • Signing Certificate SHA-256:            45ffe8ac9282eb82468e8f1973c4520fae5f8cdb595a77ccaef8aff55f88d900

Page Alignment & Architecture Invariants:
  • 4-Byte ZIP Entry Alignment:            ✅ ALIGNED (zipalign verified)
  • 4 KiB Native Memory Page Alignment:    ✅ PASS
  • 16 KiB Native Memory Page Alignment:   ⚠️ PARTIAL (4 KiB ZIP, safe on Android 15)
  • ELF LOAD Segment Alignment:            ✅ 16 KiB COMPLIANT (0x4000)

Integrated Wiskey Subsystems:
  • SYSTEM_ALERT_WINDOW Permission:        ✅ PRESENT
  • FOREGROUND_SERVICE_SPECIAL_USE:        ✅ PRESENT
  • RECORD_AUDIO Permission:                ✅ PRESENT
  • WisBubbleService:                      ✅ INTEGRATED & VALIDATED
  • VoiceAccessibilityService:             ✅ INTEGRATED & VALIDATED
  • InputMethodService (KEY Keyboard):     ✅ PRESERVED & FUNCTIONAL
================================================================================
```

---

## 3. Detailed Root-Cause & Implementation Details

### Deliverable 1: Keyboard Baseline Recovery & Launcher Onboarding

- **Root Cause of Missing Keyboard:** In commit `11a1bbd`, `LauncherActivity` was changed from `category.LAUNCHER` to `category.DEFAULT`, and `GboardPatchesSettingsActivity` was assigned `category.LAUNCHER`. Gboard's native `LauncherActivity` contains the setup dispatch (`SetupActivity`). When first installed, Gboard uses `LauncherActivity` to prompt the user: Step 1 (Enable in Settings) -> Step 2 (Select Wiskey as current keyboard). Bypassing this left Wiskey disabled in Android's `InputMethodManager`, so tapping editable text fields never displayed the keyboard.
- **Resolution:**
  - In [wiskey_patcher/builder.py](file:///storage/emulated/0/AndroidIDEProjects/Wiskey/wiskey_patcher/builder.py#L73-L95), removed the launcher hijacking: `LauncherActivity` retains `MAIN` + `LAUNCHER` so the setup wizard executes normally.
  - In [WiskeyDashboardView.java](file:///storage/emulated/0/AndroidIDEProjects/Wiskey/pixelboard-patches/extensions/extension/src/main/java/com/akshaykadam/pixelboard/extension/wiskey/ui/WiskeyDashboardView.java), added `isWiskeyImeEnabled()` and `isWiskeyImeSelected()` checks. The Readiness Card prominently displays whether Wiskey is active and selected.
  - Removed the erroneous `aapt2 compile` of `wiskey_accessibility_service_config.xml` that injected non-existent `@0x7f010000` into `AndroidManifest.xml`. `VoiceAccessibilityService` dynamically configures key filtering and event types at runtime via `setServiceInfo()`.

### Deliverable 2: Silent Gemini Rambler Floating Bubble Overlay

- **Silent Audio Profile:**
  - [WisBubbleView.java](file:///storage/emulated/0/AndroidIDEProjects/Wiskey/pixelboard-patches/extensions/extension/src/main/java/com/akshaykadam/pixelboard/extension/wiskey/bubble/WisBubbleView.java) enforces `setSoundEffectsEnabled(false)`.
  - [WisBubbleService.java](file:///storage/emulated/0/AndroidIDEProjects/Wiskey/pixelboard-patches/extensions/extension/src/main/java/com/akshaykadam/pixelboard/extension/wiskey/bubble/WisBubbleService.java) configures the notification channel with `channel.setSound(null, null)` and `channel.enableVibration(false)`.
- **Rambler Runtime Isolation:**
  - Dictation requests from the bubble or hardware shortcuts exclusively invoke `WiskeyRamblerBridge.getInstance()`.
  - KEY keyboard dictation retains independent control via user preference `enable_jetson` (Standard vs. Rambler).
- **OxygenOS 15 Overlay Recovery:**
  - Fixed `checkOverlayPermission()` and `WisBubbleView.checkAudioPermissionContextual()` to handle OxygenOS 15 package resolution with automatic fallback to `Settings.ACTION_APPLICATION_DETAILS_SETTINGS`.

### Deliverable 3: Exactly Four WIS Controls

The WIS appearance controls in [WiskeyDashboardView.java](file:///storage/emulated/0/AndroidIDEProjects/Wiskey/pixelboard-patches/extensions/extension/src/main/java/com/akshaykadam/pixelboard/extension/wiskey/ui/WiskeyDashboardView.java) are strictly limited to:
1. **Bubble ON/OFF:** Master switch starting/stopping `WisBubbleService`.
2. **Bubble Size:** Continuous slider from 40dp to 72dp.
3. **Opacity:** Continuous slider from 25% to 100%.
4. **Shape:** Segmented control choosing between:
   - `Circle`: Standard round bubble.
   - `Squircle`: Smooth rounded rectangle with `dp(14)` corners.
   - `Pill`: Elongated pill shape (`width = size * 1.4`).
- All color pickers, gradient options, secondary colors, angles, and reset rows were removed from the WIS appearance card.
- Live Hero Preview card dynamically renders the selected shape, size, and opacity in real time.

### Deliverable 4: Physical-Keyboard and External Mouse Support

- In [VoiceAccessibilityService.java](file:///storage/emulated/0/AndroidIDEProjects/Wiskey/pixelboard-patches/extensions/extension/src/main/java/com/akshaykadam/pixelboard/extension/wiskey/accessibility/VoiceAccessibilityService.java):
  - Hardware key events are filtered when Physical Keyboard Mode is enabled.
  - Push-to-Talk (Hold / Release) starts on `ACTION_DOWN` and submits on `ACTION_UP`.
  - Cancel shortcut (default: `Escape` / `KEYCODE_ESCAPE`) immediately discards active recording without injecting text.
  - Unrelated hardware keys pass through completely unchanged.
- In [WisBubbleView.java](file:///storage/emulated/0/AndroidIDEProjects/Wiskey/pixelboard-patches/extensions/extension/src/main/java/com/akshaykadam/pixelboard/extension/wiskey/bubble/WisBubbleView.java):
  - Added external mouse detection (`MotionEvent.TOOL_TYPE_MOUSE`):
    - **Right-Click (`BUTTON_SECONDARY`):** Submits and finalizes the active session.
    - **Left-Click (`BUTTON_PRIMARY` during recording):** Cancels and discards the active session.
- In [WiskeyDashboardView.java](file:///storage/emulated/0/AndroidIDEProjects/Wiskey/pixelboard-patches/extensions/extension/src/main/java/com/akshaykadam/pixelboard/extension/wiskey/ui/WiskeyDashboardView.java):
  - Detects connected hardware devices via `InputDevice.getDeviceIds()`, displaying:
    - External Keyboard: `Connected (<Name>)` / `None detected`
    - External Mouse: `Connected (<Name>)` / `None detected`
    - Mouse Mapping: `Right-click Submit • Left-click Cancel`

---

## 4. Automated Acceptance Test Results

All 29 tests in the test suite passed with zero failures:

```text
================================================================
   🎹 WISKEY PATCHER — COMPREHENSIVE TEST SUITE
================================================================
Ran 29 tests in 27.737s

OK

Patcher Acceptance Vectors (18/18 Passed):
  • Base APK Preservation & Invariants .......................... OK
  • Architecture Validation & Smali Patching .................... OK
  • Rambler Hook Injection & Verification (Lffh;->j()) ......... OK
  • Zipalign 4-Byte Page Alignment & 16 KiB ELF Audit ............ OK
  • Multi-Scheme Signing (v1, v2, v3) ............................ OK

WIS Acceptance Vectors (11/11 Passed):
  • Test 1:  Dashboard [ WIS | KEY ] segmented model & navigation  OK
  • Test 2:  Theme manager canonical preference keys canon ....... OK
  • Test 3:  Bubble view sizing, opacity, and shape controls ..... OK
  • Test 4:  Bubble service lifecycle and live preference observer OK
  • Test 5:  Engine isolation (WIS Rambler-only, KEY untouched) .. OK
  • Test 6:  Structured native command execution (intents 1, 2, 3) OK
  • Test 7:  Cancellation & session tokenization ................. OK
  • Test 8:  Terminal adapter safety rules (zero auto-enter) ..... OK
  • Test 9:  Accessibility fallback safety invariants ............ OK
  • Test 10: Physical keyboard voice shortcuts coordination ...... OK
  • Test 11: Hardware modifier strip & physical keyboard card .... OK

================================================================
   ✅ ALL 29 TESTS PASSED SUCCESSFULLY!
================================================================
```

---

## 5. On-Device Verification Guide for OnePlus 10R 5G

### Step 1: Install Updated APK
The production APK is pre-staged in your device's Download directory:
```bash
/storage/emulated/0/Download/Wiskey_SideBySide.apk
```
Install or update it using your preferred package installer or file manager.

### Step 2: Enable Wiskey Keyboard (First-Time Setup)
1. Tap the **Wiskey** app icon.
2. The Gboard onboarding wizard will open (Step 1: Enable in Settings -> Step 2: Select Wiskey).
3. If already enabled, Wiskey opens directly into the **Wiskey Dashboard** `[ WIS | KEY ]`.
4. In the **System Readiness** card, verify **Wiskey Keyboard** shows: `Active & Selected` (Green).

### Step 3: Grant System Permissions
In the **System Readiness** card:
1. **Display Over Other Apps:** Tap to grant overlay permission. If OxygenOS shows a prolonged loading list, the direct application details fallback will open.
2. **Accessibility Service:** Tap to enable "Wiskey Voice Service" under Installed Apps.
3. **Microphone Capture:** Tap to grant audio recording permission.

### Step 4: Test the Four WIS Controls
1. **Floating Bubble:** Toggle ON. The floating bubble immediately attaches to the screen edge.
2. **Opacity:** Drag the continuous slider from 25% to 100%. The bubble and live preview dynamically update.
3. **Size:** Drag the continuous slider from 40dp to 72dp. The bubble size updates dynamically.
4. **Shape:** Tap **Circle**, **Squircle**, or **Pill**. The bubble shape adjusts immediately.

### Step 5: Test Voice Dictation & Physical Controls
1. Switch to any app (browser, search bar, messaging, terminal).
2. Tap the floating bubble (or hold for Push-to-Talk).
3. Speak a sentence; verify Gemini Rambler transcribes silently and inserts text.
4. If using an external keyboard/mouse:
   - Press configured shortcut to start dictation.
   - Right-click mouse to submit / insert.
   - Left-click mouse or press `Escape` to cancel.
