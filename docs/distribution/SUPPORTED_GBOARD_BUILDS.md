# WISKEY — SUPPORTED GBOARD BUILDS MATRIX

**Patcher Target Engine:** Google Gboard  
**Validated Architecture:** `arm64-v8a` (64-bit ARM)  
**Author:** **MD Hamee Ali**  
**Foundation Base:** Gboard 18.6.3 (`176071768`) & PixelBoard  
**License:** GNU General Public License v3.0 (GPL-3.0)  

---

## 1. Supported Builds Specification

Wiskey operates on a **Strict Version Compatibility Gate**. Due to ProGuard/R8 obfuscation in upstream Google Gboard releases, class names, method descriptors, and field offsets change between releases.

The following build is rigorously tested, bytecode-verified, and supported in production:

| Property | Value |
| :--- | :--- |
| **Target Application** | Google Gboard |
| **Version Name** | `18.6.3.1002251336-release-arm64-v8a` |
| **Version Code** | `176071768` |
| **Native ABI** | `arm64-v8a` (AArch64) |
| **Target SDK / Min SDK** | `targetSdkVersion 34` / `minSdkVersion 21` |
| **Supported Package Identifiers** | `com.google.android.inputmethod.latin`<br>`com.android.inputmethod.latin`<br>`com.akshaykadam.pixelboard` |
| **Rambler Dictation Extension Class** | `Lffh;` |
| **Rambler Speech Callback Method** | `.method public final j(Laaks;Lsao;Ljava/lang/String;)V` |
| **Rambler Bytecode Hook Target** | `Lcom/akshaykadam/pixelboard/extension/rambler/GboardRamblerDictationRuntime;->filterVoiceText(Ljava/lang/Object;Ljava/lang/Object;)V` |

---

## 2. Required Native Shared Libraries

Modern Android Gboard installations split native machine code into architecture-specific split APKs (`split_config.arm64_v8a.apk`). The patcher verifies the presence of the following three core 64-bit shared libraries inside `lib/arm64-v8a/`:

| Shared Object | Required Size (Approx) | Purpose |
| :--- | :--- | :--- |
| `libtensorflow_jni.so` | ~39.4 MB | Google Gemini Rambler neural network inference runtime |
| `libdictation_jni.so` | ~19.5 MB | On-device speech recognition & streaming acoustic decoder |
| `libintegrated_shared_object.so` | ~21.6 MB | Gboard LatinIME gesture, candidate scoring, and text prediction engine |

**Total Native Library Size:** ~80.5 MB uncompressed.

---

## 3. Cryptographic Baseline Checksums

To verify base APK integrity and protect users against corrupted or modified third-party downloads, the patcher queries and matches known-good cryptographic digests:

| Baseline Artifact | Version Code | ABI | SHA-256 Digest |
| :--- | :--- | :--- | :--- |
| **PixelBoard 1.3.5 Baseline APK** | `176071768` | `arm64-v8a` | `19a7fb358cf5ed40a947eed905943a9b0194b2f4d95d795f598c06d9095c916d` |
| **Stock Gboard 18.6.3 (Monolithic)** | `176071768` | `arm64-v8a` | Validated via `versionCode`, `classes.dex`, and `lib/arm64-v8a/` contents |
| **Stock Gboard 18.6.3 (Split Base)** | `176071768` | `arm64-v8a` | Validated via `SourceValidator` split consolidation |

---

## 4. Unsupported Builds (Fail-Closed Policy)

The patcher will immediately halt and fail closed if supplied with:
1. **Any version other than 18.6.3 (`versionCode != 176071768`)**:
   - Gboard 18.5.x, 18.7.x, 19.x, and beta builds are strictly rejected.
   - Reason: Obfuscated class `Lffh;` and method descriptors differ; applying the patch to mismatched builds risks silent dictation failure or application crash loops.
2. **32-Bit ARM (`armeabi-v7a`) or x86 (`x86_64` / `x86`)**:
   - Wiskey requires 64-bit ARM (`arm64-v8a`) for hardware acceleration on modern devices.
3. **Incomplete Split Sets**:
   - Any APK set lacking `libdictation_jni.so` or `libtensorflow_jni.so` will be halted before disassembly.
