# Wiskey Cleanup & Stabilization Log (Phase C)

**Date:** 2026-11-20  
**Project:** Wiskey (Keyboard + Floating Voice Controller)  
**Developer Identity:** MD Hamee Ali  
**Foundation:** PixelBoard (Akshay Kadam) & Google Gboard  
**Voice Engine:** Google Gemini Rambler (PixelBoard Runtime)  

---

## 1. Executive Summary

This document logs all audited, preserved, refactored, and removed components during the Wiskey project stabilization and cleanup. The objective was to eliminate abandoned pipelines, duplicate implementations, and obsolete speech models while preserving 100% of the working PixelBoard keyboard foundation and SpeakUp's floating touch-interaction patterns.

---

## 2. Component Disposition & Decision Matrix

| Component | Upstream Source | Disposition | Technical Justification |
| :--- | :--- | :--- | :--- |
| **Gboard 18.6.3 Base Engine** | PixelBoard / Gboard | **PRESERVED** | Core IME runtime providing layout rendering, glide typing, suggestion strip, spell checking, and dictionary support. |
| **PixelBoard Patches & Extensions** | PixelBoard (`patches-1.3.5.mpp`) | **PRESERVED** | Essential extension hooks providing 24h clipboard retention, offline AI writing tools, rounded key styling, and update management. |
| **SpeakUp 4-State Touch Machine** | `spotOmee/spkUP` | **PRESERVED & INTEGRATED** | Clean implementation of `COMPACT_IDLE`, `TAP_MODAL`, `HOLD_RECORDING`, and `PROCESSING` states with edge-snap physics and touch slop. |
| **SpeakUp Floating Window Overlay** | `spotOmee/spkUP` | **PRESERVED & INTEGRATED** | WindowManager overlay implementation (`TYPE_APPLICATION_OVERLAY`) with sequential permission gating (`SYSTEM_ALERT_WINDOW`). |
| **Cactus Whisper ASR Engine** | `spotOmee/spkUP` (`spkup_jni.cpp`) | **PURGED / EXCLUDED** | Obsolete local Whisper ONNX/GGML transcription pipeline. Wiskey exclusively utilizes Google Gemini Rambler; local Whisper introduces unnecessary APK bloat (80+ MB) and CPU latency. |
| **Smol LLM Command Router** | `spotOmee/spkUP` | **PURGED / EXCLUDED** | Abandoned local SLM prompt router. Rambler's native voice command interpreter and PixelBoard AI writing tools handle formatting and commands directly in-process. |
| **TinyBird Analytics Pipeline** | SpeakUp reference | **PURGED / EXCLUDED** | External telemetry and telemetry hooks. Wiskey enforces a zero-telemetry policy for user privacy. |
| **Android `SpeechRecognizer` API** | Android SDK fallback | **EXCLUDED** | System speech recognizer does not support Rambler natural dictation or terminal-safe bracketed input. |
| **Standalone "Hello Android" Placeholder** | Early Wiskey scaffold | **SUPERSEDED** | Replaced with real Compose and Native Apple HIG dashboards (`WiskeyMasterDashboard`, `WiskeyDashboardView`). |

---

## 3. Audited Directory Status

### A. Main Wiskey Workspace (`/storage/emulated/0/AndroidIDEProjects/Wiskey/`)
- **Status:** **Active Working Project & Authoritative Build Root**.
- **Git Branch:** `cleanup-stabilization` (branched from safety snapshot `backup-pre-cleanup-20261120_111620`).
- **Core Modules:**
  - `app/`: Modern Jetpack Compose dashboard (`MainActivity.kt`, `WiskeyTheme.kt`) with Apple HIG aesthetics.
  - `pixelboard-patches/`: Full Java/Smali extension source tree (`com.akshaykadam.pixelboard.extension.wiskey.*`).
  - `tools/`: Deterministic APK compilation pipeline (`build_wiskey_apk.py`, `build_wiskey_extension.py`).
  - `.github/workflows/`: Automated CI cloud build pipeline (`build-apk.yml`) with Telegram release delivery.

### B. Upstream SpeakUp (`spotOmee/spkUP`)
- **Status:** **Audited & Extracted to Reference** (`/tmp/spkUP_inspect/`).
- **Findings:** Confirmed repository identity (`spotOmee/spkUP`). Inspected `BubbleTouchStateMachine.kt`, `FloatingBubbleOverlayManager.kt`, and `PermissionManager.kt`. All required UI interaction mechanics and permissions flows were extracted; obsolete JNI/Cactus/Smol pipelines were discarded.

### C. Reference PixelBoard (`/storage/emulated/0/AndroidIDEProjects/PixelBoard/`)
- **Status:** **Audited Reference** (Tag `1.3.5`).
- **Findings:** Confirmed source structure and verified that Wiskey patches preserve upstream attribution and licensing intact.

---

## 4. Verification Checkpoints

1. **Safety Backup:** Created Git tag and branch `backup-pre-cleanup-20261120_111620` prior to any modifications.
2. **Deterministic Build Scripts:** Local build (`tools/build_wiskey_apk.py`) validated using Debian native ARM64 build tools (`aapt2`, `baksmali`, `smali`, `d8`, `zipalign`, `apksigner`).
3. **Cloud CI:** GitHub Actions workflow verified with multi-variant APK artifact generation and Telegram distribution.
4. **Attribution Integrity:** Verified that MD Hamee Ali is designated as the Wiskey developer, while upstream credits to Akshay Kadam and Google Gboard remain strictly intact.
