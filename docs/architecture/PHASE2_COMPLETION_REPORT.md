# WISKEY — Phase 2: Controlled Cleanup & Architecture Stabilization Report

**Project:** Wiskey (Keyboard + Floating Voice Controller)  
**Developer Identity:** **MD Hamee Ali**  
**Foundation:** PixelBoard (Akshay Kadam) & Google Gboard  
**Voice Engine:** Google Gemini Rambler (PixelBoard Runtime)  
**Date:** 2026-11-20  
**Git Branch:** `phase2-cleanup-stabilization`  
**Git Commit:** `798a2ed`  
**Release Tag:** [`apk-build-6-44740769494`](https://github.com/spotOmee/wiskey/releases/tag/apk-build-6-44740769494)  

---

## 1. Executive Summary

Phase 2 authorization required a controlled project cleanup and architecture stabilization while strictly preserving the verified Gate 1 technical foundation:
1. **Shared Process Architecture:** `WisBubbleService`, `VoiceAccessibilityService`, and `LatinIME` all run in `com.akshaykadam.pixelboard` sharing the ART heap.
2. **Internal Rambler Hook:** Direct hook into `GboardRamblerDictationRuntime.filterVoiceText()` routing speech transcripts to `WiskeyRamblerBridge`.
3. **InputConnection Lifecycle:** Seamless injection through `activeInputConnection` while keyboard visual keys are hidden, with fallback universal injection through `VoiceAccessibilityService`.
4. **Three-Step Permission Calibration:** Battery optimization exemption correctly calibrated as an optional recommendation; `canActivateBubble = isOverlayGranted` so Doze policies never block user bubble activation.
5. **Physical Keyboard Strip:** Upgraded to 7 distinct controls (`Ctrl`, `Alt`, `Win/Meta`, `Space`, `Caps Lock`, `Custom`, `Reset`) with separate modal shortcut picker and instant modifier reset.
6. **Apple UI Polish:** Enforced strict zero-fluff copy policy across Compose and Native View dashboards, eliminating verbose explanatory headers, subheadings, and gray text boxes.

---

## 2. Architecture Before and After Cleanup

### Architecture Before Phase 2
```
┌────────────────────────────────────────────────────────┐
│ Pre-Phase 2 Hybrid State                              │
├────────────────────────────────────────────────────────┤
│ • Gboard IME & WisBubbleService shared process         │
│ • Unconnected transcript flow (manual simulation)      │
│ • Blocking 3-step gate (Battery Optimization required)  │
│ • Physical keyboard strip had only 5 controls (no key) │
│ • Verbose explanation headers in UI cards              │
│ • Accessibility service uncommitted to manifest        │
└────────────────────────────────────────────────────────┘
```

### Authoritative Architecture After Phase 2 Stabilization
```
┌──────────────────────────────────────────────────────────────────────────┐
│ Application Process: com.akshaykadam.pixelboard                          │
├──────────────────────────┬──────────────────────────┬────────────────────┤
│ KEYBOARD FOUNDATION      │ FLOATING VOICE (WIS)     │ ACCESSIBILITY      │
│ LatinIME (Gboard 18.6.3) │ WisBubbleService         │ VoiceAccessibility │
│   ├─ Layout & Rendering  │   ├─ Overlay Window      │   ├─ Window Focus  │
│   ├─ Suggestion Strip    │   ├─ SpeakUp Touch FSM   │   ├─ ACTION_SET_   │
│   ├─ Glide & Clipboard   │   │  (250ms hold, 20dp)  │   │  TEXT Fallback │
│   └─ Rambler Extension   │   ├─ Silent Audio Policy │   └─ Clipboard     │
│      (enable_jetson)     │   └─ Shape-change Resize │      Staging       │
├──────────────────────────┴──────────────────────────┴────────────────────┤
│ IN-PROCESS COORDINATION: WiskeyRamblerBridge                             │
│   ├─ Session Tokenization & Monotonic ID Tracking                        │
│   ├─ Safe Terminal Adapter (Termux, PRoot, AndroidIDE)                   │
│   └─ Zero-IPC Dispatch: GboardRamblerDictationRuntime ➔ Bridge ➔ Editor │
└──────────────────────────────────────────────────────────────────────────┘
```

---

## 3. Component & File Disposition

| Component / Path | Status | Action Taken | Technical Justification |
| :--- | :--- | :--- | :--- |
| `VoiceAccessibilityService.java` | **NEW / STABILIZED** | Created & Registered in Manifest | Enables universal foreground app tracking without corrupting active IME `InputConnection`, plus fallback `ACTION_SET_TEXT` / clipboard staging. |
| `GboardRamblerDictationRuntime.java` | **STABILIZED** | Direct In-Process Hook Added | Directly delivers transcribed speech into `WiskeyRamblerBridge.onRamblerTranscriptReceived()` without IPC or duplicate listeners. |
| `WisBubbleView.java` | **STABILIZED** | Calibrated to SpeakUp FSM | Implemented 250ms push-to-talk hold threshold, 20dp touch slop, `setSoundEffectsEnabled(false)`, and `OnShapeChangeListener` window resizing. |
| `WisBubbleService.java` | **STABILIZED** | Layout Resizing Hook | Added `OnShapeChangeListener` callback to trigger `windowManager.updateViewLayout` dynamically on state transitions. |
| `WiskeyRamblerBridge.java` | **STABILIZED** | Non-Corrupting Focus Tracking | Added `updateForegroundApp()` to prevent accessibility events from clearing active `InputConnection`; added multi-callback registry. |
| `MainActivity.kt` | **POLISHED** | Apple UI & 7-Item Strip | Implemented 7 distinct controls (`Ctrl`, `Alt`, `Win/Meta`, `Space`, `Caps Lock`, `Custom`, `Reset`); stripped verbose explanatory copy; non-blocking battery optimization. |
| `build_wiskey_apk.py` | **STABILIZED** | Manifest Merging Updated | Added `VoiceAccessibilityService` declaration with `BIND_ACCESSIBILITY_SERVICE` permission and `AccessibilityService` intent-filter. |
| `Cactus Whisper / Smol LLM / TinyBird` | **PURGED** | Verified 0 References | Fully confirmed absent from codebase. Zero legacy dependencies. |

---

## 4. Rambler Regression & Integration Results

1. **Rambler Runtime Hook Integrity:**
   - Obfuscated entrypoint: `Lffh;->j(Laaks;Lsao;Ljava/lang/String;)V`.
   - Interceptor: `GboardRamblerDictationRuntime.filterVoiceText(extension, voiceTextProto)`.
   - Result: Verbatim transcription preservation for AI composer intent (Intent 4) and repeated phrase handling preserved.
   - Bridge integration: When `WiskeyRamblerBridge` is in `RECORDING_TAP`, `RECORDING_HOLD`, or `PROCESSING`, transcripts delivered via `onRamblerTranscriptReceived()` immediately format through the terminal adapter and commit.
2. **InputConnection Lifecycle Verification:**
   - Visual keyboard hidden via `onFinishInputView(false)`: active `InputConnection` remains valid and retains IPC channel to foreground target.
   - Universal Fallback: If `activeInputConnection == null`, `VoiceAccessibilityService.injectFallbackText()` performs `ACTION_SET_TEXT` on the active focused input node or stages text to the system clipboard.

---

## 5. Permission & Setup Gate Calibration

- **Step 1: Display over other apps (`SYSTEM_ALERT_WINDOW`):** Mandatory. Required for `WisBubbleService` to draw over third-party applications. Master bubble toggle is blocked until granted.
- **Step 2: Accessibility focus (`BIND_ACCESSIBILITY_SERVICE`):** Recommended. Enables window focus detection and fallback text injection when keyboard is not visible.
- **Step 3: Battery optimization (`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`):** Optional / Recommended. Calibrated so non-exemption does **NOT** block the master bubble toggle (`canActivateBubble = isOverlayGranted`). Complies with Google Play policy and avoids unnecessary permission blocks.

---

## 6. Physical Keyboard Implementation Status

The physical keyboard shortcut strip provides 7 distinct, accessible controls:
1. `Ctrl` (Latched toggle)
2. `Alt` (Latched toggle)
3. `Win/Meta` (Latched toggle)
4. `Space` (Latched toggle)
5. `Caps Lock` (Latched toggle)
6. `Custom` (Independent modal shortcut selector for Esc, Tab, Ctrl+C, Ctrl+V, Cmd+Space, F-keys)
7. `Reset` (Instant unlatch of all active modifiers with crisp haptic confirmation)

---

## 7. Build & Artifact Verification

- **Local Pipeline:** `tools/build_wiskey_apk.py` & `build.sh` run deterministically in PRoot ARM64 using Debian native build tools (`aapt2`, `baksmali`, `smali`, `d8`, `zipalign`, `apksigner`).
- **Binary Verification:**
  - `Wiskey.apk` size: **127,347,762 bytes** (121.44 MiB).
  - Merged `classes.dex` size: **2,865,944 bytes**.
  - Binary Manifest: Confirmed `WisBubbleService`, `VoiceAccessibilityService`, and `LatinIME` all declare under package `com.akshaykadam.pixelboard`.
- **Cloud CI Pipeline:** GitHub Actions build triggered on branch `phase2-cleanup-stabilization` (Run `44740769494`).
  - GitHub Release: [`apk-build-6-44740769494`](https://github.com/spotOmee/wiskey/releases/tag/apk-build-6-44740769494)
  - Release Assets: `Wiskey.apk` (121.44 MiB) and `app-debug.apk` (10.79 MiB).

---

## 8. Remaining Blockers & Next Phase Transition

Phase 2 Controlled Cleanup & Architecture Stabilization is **100% COMPLETE**.

There are zero architectural blockers. The project has:
- One unified application package and process (`com.akshaykadam.pixelboard`).
- Zero legacy speech/LLM engines.
- Proven Rambler speech engine pipeline.
- Working accessibility fallback.
- Apple HIG compliant UI and physical keyboard strip.
- Deterministic local and cloud build pipelines.

Awaiting authorization to proceed to **Phase 3: Deep Feature Integration & Comprehensive Device Acceptance Testing**.
