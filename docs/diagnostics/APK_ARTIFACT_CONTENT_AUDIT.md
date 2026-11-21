# Wiskey APK Artifact Content Audit: Production vs. Debug UI Wrapper

**Document ID:** `docs/diagnostics/APK_ARTIFACT_CONTENT_AUDIT.md`  
**Date:** 2026-11-21  
**Author:** MD Hamee Ali  
**Target Build Artifact:** `output/Wiskey.apk` (Production Standalone)  
**Comparison Artifact:** `app/build/outputs/apk/debug/app-debug.apk` (UI Preview Wrapper)  

---

## 1. Executive Summary

This audit establishes a definitive, verifiable inventory of the two APK targets present in the Wiskey project workspace. 

Confusion previously arose when an early CI/CD workflow failure triggered a fallback that delivered the ~10.8 MB `app-debug.apk` to Telegram instead of the full ~121.7 MB production `Wiskey.apk`. This report details the internal anatomy of both packages, proving why the 10.8 MB wrapper is merely an internal UI scaffold and why only `Wiskey.apk` contains the actual keyboard engine, native speech/ML models, Gemini Rambler dictation runtime, floating bubble service, and accessibility subsystem.

---

## 2. Side-by-Side Architectural Comparison

| Dimension | Full Production APK (`output/Wiskey.apk`) | Debug UI Wrapper (`app-debug.apk`) |
| :--- | :--- | :--- |
| **Primary Purpose** | Production Android Input Method (IME) & Voice Assistant | Development preview scaffold for Jetpack Compose UI cards |
| **Target Filename** | `Wiskey.apk` | `app-debug.apk` |
| **Output Path** | `output/Wiskey.apk` & `./Wiskey.apk` | `app/build/outputs/apk/debug/app-debug.apk` |
| **Approximate File Size** | **127,609,902 bytes (~121.70 MB)** | **~11,350,000 bytes (~10.8 MB)** |
| **Application ID** | `com.mdhameeali.wiskey` | `com.mdhameeali.wiskey` (formerly `com.wiskey`) |
| **Version Code** | `176071768` | `1` |
| **Version Name** | `18.6.3.1002251336-release-arm64-v8a` | `1.0` |
| **Min SDK / Target SDK** | `minSdkVersion=29`, `targetSdkVersion=34` | `minSdkVersion=21`, `targetSdkVersion=34` |
| **Keyboard Engine** | **Google Gboard 18.6.3 + PixelBoard** | **NONE** (Cannot function as an IME) |
| **Native ARM64 Libraries**| **17 libraries (~42 MB uncompressed)** | **0 libraries** (Pure Java/Kotlin bytecode) |
| **Offline ML Models** | **Over 70 MB of language models, neural nets** | **NONE** |
| **Gemini Rambler Hook** | **`Lffh;->j()` in `classes.dex`** | **NONE** |
| **Voice Overlay Service** | `WisBubbleService` (Special Use Foreground) | None |
| **Text Injection Service**| `VoiceAccessibilityService` (System BIND) | None |
| **Launcher Activity** | `SettingsActivity` & `PermissionsActivity` | `com.wiskey.MainActivity` |
| **Signing Schemes** | v1 (JAR), v2 (APK), v3 (Key Rotation) | v1, v2 (Android Debug Keystore) |
| **4-Byte ZIP Alignment** | Verified via `zipalign -c -v 4` | Standard Gradle Debug alignment |

---

## 3. Production APK Native Library Inventory

The production `Wiskey.apk` incorporates 17 prebuilt 64-bit ARM (`arm64-v8a`) shared objects required for speech recognition, typing decoders, neural network prediction, and graphics animation:

```
lib/arm64-v8a/
├── libag.so
├── libapplication_wrapper.so
├── libdictation_jni.so              # Speech & Voice Dictation JNI Bridge
├── libexpression_filter_jni.so
├── libexpressivestickers.so
├── libfeedback_animator_jni.so
├── libfidget_jni.so
├── libgiftranscoder.so
├── libgraphics-core.so
├── libhmm_gesture_decoder_jni.so
├── libime_fl_native.so
├── libintegrated_shared_object.so  # Core Keyboard Engine Native Runtime
├── liblatinmodel2.so
├── libsmartedit_jni.so
├── libtenoranimation_jni.so
├── libtensorflow_jni.so             # On-device TensorFlow Lite ML Engine
└── libunbundled_tiresias_jni.so
```

Every library was audited using `readelf -l` and verified to possess `p_align = 0x4000` (16 KiB ELF alignment) or `0x1000` (4 KiB page alignment), ensuring optimal execution under the OnePlus 10R MediaTek Dimensity 8100-MAX memory manager.

---

## 4. Bytecode & Service Architecture Audit

### 4.1 Multi-DEX Bytecode Split
The production APK contains 5 DEX archives:
- `classes.dex` (~2.87 MB): Contains the primary Gboard engine, core classes, Gemini Rambler voice hook, and Wiskey extension classes (`WisBubbleService`, `VoiceAccessibilityService`, `WiskeyThemeManager`).
- `classes2.dex` through `classes5.dex`: Secondary support modules, Jetpack libraries, and AndroidX startup components.

### 4.2 Wiskey Extension Integration Verification
```bash
$ python3 tools/validate_production_apk.py output/Wiskey.apk

Component Integration Check:
  • WisBubbleService:          ✅ INTEGRATED (classes.dex)
  • VoiceAccessibilityService:  ✅ INTEGRATED (classes.dex)

Gemini Rambler Dictation Engine Check:
  • Signature 'Lffh;':                      ✅ DETECTED
  • Signature 'AgenticDictationExtension':  ✅ DETECTED
  • Signature 'GboardRamblerDictationRuntime': ✅ DETECTED
```

### 4.3 Canonical Launcher Icon Replacement
All legacy blue PixelBoard/Gboard icons in `res/` were replaced with assets rendered from canonical `app_icon.png`:
```
res/cuu.webp (mdpi background)
res/Tcw.webp (hdpi background)
res/3b_.webp (xhdpi background)
res/JN5.webp (xxhdpi background)
res/uRn.webp (xxxhdpi background)
res/eRH.webp (mdpi foreground, SHA-256: 7e5de8276beaac64...)
res/FKo.webp (hdpi foreground)
res/EJy.webp (xhdpi foreground)
res/ZCC.webp (xxhdpi foreground)
res/aQv.webp (xxxhdpi foreground)
```

---

## 5. Conclusion & Distribution Directives

1. **Strict Rejection Rule:** Any APK artifact smaller than 100 MB (`MIN_PRODUCTION_SIZE_BYTES`) is automatically rejected by `validate_production_apk.py`.
2. **CI Pipeline Hardening:** GitHub Actions is explicitly prohibited from uploading `app-debug.apk` to GitHub Releases or dispatching it via Telegram.
3. **Artifact Integrity:** `output/Wiskey.apk` is the sole authorized release artifact for physical device deployment.
