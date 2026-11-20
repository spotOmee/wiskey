# Wiskey Dependency & Toolchain Audit (Phase G)

**Date:** 2026-11-20  
**Project:** Wiskey  
**Developer Identity:** MD Hamee Ali  

---

## 1. Toolchain Overview

The Wiskey build architecture supports two independent build paths:
1. **Cloud CI Build (GitHub Actions):** Runs on `ubuntu-latest` x86_64, utilizing standard Android Gradle Plugin (AGP), Gradle 9.0, JDK 21, and Android SDK Build-Tools 35.0.0.
2. **Local PRoot / On-Device Build:** Runs natively inside Debian/Ubuntu ARM64 on Android, utilizing native CLI tools (`/usr/lib/android-sdk/build-tools/debian/aapt2`, `baksmali`, `smali`, `d8`, `zipalign`, `apksigner`) via `tools/build_wiskey_apk.py`.

---

## 2. Companion / Master App Dependencies (`app/build.gradle.kts`)

| Group & Artifact | Version | Scope | Purpose |
| :--- | :--- | :--- | :--- |
| `androidx.core:core-ktx` | 1.15.0 | implementation | Kotlin extensions for core Android APIs. |
| `androidx.lifecycle:lifecycle-runtime-ktx` | 2.8.7 | implementation | Coroutine lifecycle scopes and Android architecture integration. |
| `androidx.activity:activity-compose` | 1.9.3 | implementation | Jetpack Compose integration with ComponentActivity. |
| `androidx.compose:compose-bom` | 2024.11.00 | implementation | Compose Bill of Materials ensuring version alignment. |
| `androidx.compose.ui:ui` | BOM-managed | implementation | Core Compose UI layout and drawing primitives. |
| `androidx.compose.ui:ui-graphics` | BOM-managed | implementation | Color, brush, and graphics rendering. |
| `androidx.compose.ui:ui-tooling-preview` | BOM-managed | implementation | Interactive UI preview support in IDE. |
| `androidx.compose.material3:material3` | BOM-managed | implementation | Material 3 components adapted for Apple HIG design language. |
| `androidx.compose.foundation:foundation` | BOM-managed | implementation | Gestures, scrolling, and HorizontalPager for [ WIS \| KEY ] switching. |

---

## 3. Extension Module Dependencies (`pixelboard-patches/`)

The Wiskey extension module compiles directly against the Android SDK framework (`android.jar`, API 34+) without heavy third-party dependencies to ensure zero runtime overhead and maximum execution speed.

- **Target Compile API:** Android API 34 (Android 14) / Min API 29 (Android 10).
- **Target Java Specification:** Java 17 bytecode compiled to Android DEX via Google D8.
- **Transitive Dependencies:** None. Standard Android framework classes only (`android.view`, `android.widget`, `android.os`, `android.provider`, `android.content`).

---

## 4. Preserved Base IME Native Libraries (`lib/arm64-v8a/`)

The underlying Gboard 18.6.3 ARM64 engine relies on optimized native C++ binaries for decoding, swipe gesture recognition, and voice processing:

| Native Library | Source | Status | Purpose |
| :--- | :--- | :--- | :--- |
| `libjni_latinimegoogle.so` | Google Gboard 18.6.3 | **PRESERVED** | Core IME decoding, spatial models, and touch-to-key mapping. |
| `libsketchology_native.so` | Google Gboard 18.6.3 | **PRESERVED** | Gesture and glide trace prediction pipeline. |
| `libface_mesh_jni.so` | Google Gboard 18.6.3 | **PRESERVED** | Expressive sticker/emoji native acceleration. |
| `libtensorflowlite_jni.so` | Google Gboard 18.6.3 | **PRESERVED** | In-process neural network inference for next-word suggestions. |
| `libgoogle_speech_jni.so` | Google Gboard 18.6.3 | **PRESERVED** | Speech recognition runtime and Gemini Rambler native bridge. |

---

## 5. Security & Privacy Audit of Dependencies

- **Telemetry & Trackers:** **Zero.** All TinyBird, Firebase Analytics, and Crashlytics libraries are excluded or nullified.
- **Third-Party Network SDKs:** **Zero.** No external speech or LLM network endpoints exist in Wiskey. All speech processing routes through the native Gemini Rambler engine.
- **Binary Verification:** Keystore signatures verified via `apksigner verify --verbose` (Schemes v1, v2, v3 valid).
