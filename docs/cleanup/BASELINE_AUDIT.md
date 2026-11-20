# WISKEY — Baseline Project Audit (Phase A)

> **Date:** November 20, 2026  
> **Status:** Baseline Established (Read-Only Audit Complete)  
> **Authoritative Root:** `/storage/emulated/0/AndroidIDEProjects/Wiskey/`  
> **Branch / Backup:** `cleanup-stabilization` (branched from `backup-pre-cleanup-20261120_111620` at commit `107acfd`)  

---

## 1. Project Locations & Authority Verification

| Path | Identification | Authoritative Status | Notes |
|---|---|---|---|
| `/storage/emulated/0/AndroidIDEProjects/Wiskey/` | Main Wiskey Project | **AUTHORITATIVE** | Contains active Git repo (`spotOmee/wiskey`), Compose UI (`app/`), `pixelboard-patches/`, `tools/`, and CI workflow. |
| `/storage/emulated/0/AndroidIDEProjects/PixelBoard/` | PixelBoard Git Checkout | **REFERENCE ONLY** | Upstream PixelBoard Git checkout (Tag `1.3.5`, commit `4b4e48d`). |
| `/storage/emulated/0/agy/key/key/` | Extracted PixelBoard Assets | **REFERENCE ONLY** | Unpacked baseline assets and input Gboard APKs. |
| `/storage/emulated/0/Download/SpkUP_Android_Project/` | Local SpeakUp Directory | **INCOMPLETE SKELETON** | Folder structure exists on device storage but java source subdirectories were empty. |
| `https://github.com/spotOmee/spkUP` (cloned to `/tmp/spkUP_inspect`) | Upstream SpeakUp Repository | **AUTHORITATIVE SPEAKUP** | Full working Kotlin SpeakUp codebase containing `BubbleTouchStateMachine`, `FloatingBubbleOverlayManager`, `PermissionManager`, and `ZeroBeepAudioRecorder`. |

---

## 2. Technical Stack & Build Configuration

- **Application ID / Namespace:** `com.wiskey` (Dashboard/Settings) / `com.akshaykadam.pixelboard` (IME Foundation)
- **Compile SDK:** 36 (Android API 36 / Android 15 VanillaIceCream)
- **Target SDK:** 34 (Android 14 UpsideDownCake)
- **Min SDK:** 21 (Android 5.0 Lollipop)
- **Gradle Version:** 9.0.0
- **Android Gradle Plugin (AGP):** 8.13.0
- **Kotlin Version:** 2.1.0
- **Java Toolchain:** JDK 21 (Temurin / OpenJDK 21)
- **Architecture / ABI:** `arm64-v8a` (Primary target: OnePlus 10R Dimensity 8100-MAX)
- **Gboard Base Version:** `18.6.3.1002251336-release-arm64-v8a` (PixelBoard v1.3.5 baseline)

---

## 3. Keyboard & IME Lifecycle Analysis

- **InputMethodService Registration:** `com.android.inputmethod.latin.LatinIME`
- **Permission Guard:** `android.permission.BIND_INPUT_METHOD`
- **Intent Filter:** `android.view.InputMethod`
- **Metadata:** `android.view.im` pointing to XML resource configuration.
- **Android Settings Detection:**
  - `InputMethodManager.getEnabledInputMethodList()` queries if Wiskey IME is enabled in system keyboard list.
  - `Settings.Secure.getString(resolver, Settings.Secure.DEFAULT_INPUT_METHOD)` confirms whether Wiskey is currently selected.
- **InputConnection Ownership:** The IME remains the sole owner of the active `InputConnection`. Floating WIS controllers interface via an in-process bridge rather than creating secondary synthetic connections.

---

## 4. Floating Voice Bubble (`WIS`) Analysis

- **Overlay Window Type:** `WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY` (API 26+) with `FLAG_NOT_FOCUSABLE` and `FLAG_LAYOUT_NO_LIMITS`.
- **Three-Step Permission Model (Derived from SpeakUp Source):**
  1. `SYSTEM_ALERT_WINDOW`: Display over other apps (`Settings.canDrawOverlays(context)`).
  2. `VoiceAccessibilityService`: Focus and target app detection (`Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES`).
  3. `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`: Background longevity (`PowerManager.isIgnoringBatteryOptimizations(packageName)`).
  - *Note:* `RECORD_AUDIO` is a runtime permission requested strictly prior to speech capture, never as a silent background capability.
- **Bubble Touch Engine:**
  - `COMPACT_IDLE`: Resting state on display edge.
  - Tap (< 250ms): Expands to Pill Modal `[ ✕ | Waveform | ✓ ]` (216dp x 56dp).
  - Hold (>= 250ms): Push-to-talk recording; releases and commits on finger up.
  - Drag (> 20dp): Free screen movement, edge-snapping, and persistent coordinate saving.
- **Audio Guarantee:** 100% silent interaction. Zero beeps, chimes, or audio clicks on tap, hold, release, Done, or Cancel.

---

## 5. Google Gemini Rambler Integration Evidence

- **Baseline Status:** Real in-process Gboard dictation bridge verified.
- **Activation Hook:** Gboard 18.6.3 class `mql.B(Context)` agentic dictation runtime.
- **Architecture:** `WiskeyRamblerBridge` invokes `mql.B(context)` to arm and trigger Rambler speech sessions directly without requiring the full visual keyboard layout to open.
- **Result Handling:** Retains Rambler's native grammar correction, punctuation, and command interpretation without flattening to unstructured plain text.

---

## 6. Obsolete SpeakUp Components Found

The upstream SpeakUp repository (`spotOmee/spkUP`) contains obsolete AI/ASR components that must NOT be migrated:
1. `com.spkup.app.ai.CactusWhistleAsrEngine.kt`: Local Cactus Whisper engine and weights manager.
2. `com.spkup.app.ai.SmolCommandRouter.kt`: Tiny local LLM prompt interpreter.
3. `spkup_jni.cpp` & `CMakeLists.txt`: JNI inference bridge.
4. TinyBird analytics / external LLM endpoint references.

*Action:* Discard these components completely. The voice intelligence for WIS is exclusively Google Gemini Rambler.

---

## 7. Build & Test Verification Baseline

- **Local Build Pipeline:** `tools/build_wiskey_apk.py` compiles extension DEX, updates `classes.dex` via smali, patches `AndroidManifest.xml` via `aapt2`, aligns with `zipalign`, and signs with `apksigner`. Output: `Wiskey.apk` (127,347,762 bytes).
- **Cloud CI Pipeline:** GitHub Actions workflow `.github/workflows/build-apk.yml` successfully built `app-debug.apk` (10.75 MB) and delivered it directly to Telegram via Run #44710610602.
- **Git Checkpoint:** Branch `cleanup-stabilization` backed up to `backup-pre-cleanup-20261120_111620`.
