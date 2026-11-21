# WISKEY — UNBUNDLED PATCHER ARCHITECTURE (WORKSTREAM B)

**Project Codename:** WISKEY  
**Distribution Model:** Unbundled Open-Source Patcher (Inspired by ReVanced)  
**Developer Identity:** **MD Hamee Ali**  
**Foundation Base:** Google Gboard (18.6.3-arm64-v8a) + PixelBoard Extensions  
**License:** GNU General Public License v3.0 (GPL-3.0)  

---

## 1. Executive Summary & Core Principles

To comply with intellectual property laws, Google Play terms of service, and open-source distribution standards, Wiskey transitions its public release architecture to an **Unbundled Patcher Distribution Model** inspired by the ReVanced and Magisk ecosystems.

### Non-Negotiable Legal & Architectural Mandates:
1. **Zero Proprietary Bundling:** The patcher, source repository, and public distribution assets must **never** bundle, redistribute, or host Google's proprietary Gboard APK, Google speech models, or native shared libraries (`libtensorflow_jni.so`, `libdictation_jni.so`, `libintegrated_shared_object.so`).
2. **User-Supplied Legitimate Base:** The end-user supplies their own compatible, legitimately obtained Gboard base APK (extracted directly from their personal device via `pm path com.google.android.inputmethod.latin` or downloaded through legitimate app stores).
3. **Local On-Device Execution:** Bytecode disassembly, smali patch application, extension injection, binary manifest synthesis, and APK signing take place **locally on the user's hardware** (via Termux/PRoot on Android or local CLI on desktop Linux/macOS/Windows).
4. **Zero Unverified Third-Party Mirrors:** The patcher must **never** download proprietary APKs from unverified third-party mirrors, APK scraper sites, or centralized redistribution servers.
5. **Preservation of Gemini Rambler:** The patcher verifies and applies bytecode hooks (`Lffh;->j()`) preserving the exact Google Gemini Rambler speech recognition runtime.
6. **User-Controlled Cryptographic Signing:** Output APKs are signed with a locally generated, user-controlled cryptographic keystore, ensuring reproducible updates without third-party key dependency.

---

## 2. ReVanced-Inspired Patcher Architecture Pipeline

```
  ┌────────────────────────────────────────────────────────┐
  │                 USER'S PERSONAL DEVICE                 │
  └────────────────────────────────────────────────────────┘
                              │
     ┌────────────────────────┴────────────────────────┐
     ▼                                                 ▼
[User-Supplied Base Gboard APK]              [Open-Source Wiskey Patcher]
(e.g. extracted via adb / pm path)           (Python / CLI + GPL-3.0 Extension DEX)
     │                                                 │
     └────────────────────────┬────────────────────────┘
                              │
                              ▼
        ┌──────────────────────────────────────────────┐
        │        STAGE 1: BASE INTEGRITY AUDIT         │
        │  • Verify Package: com.android.inputmethod.latin
        │  • Verify Version: 18.6.3-arm64-v8a (176071768)
        │  • Verify ABI: arm64-v8a                      │
        │  • Verify SHA-256 / SHA-1 Integrity Hash     │
        └──────────────────────────────────────────────┘
                              │
                              ▼
        ┌──────────────────────────────────────────────┐
        │        STAGE 2: BYTECODE DISASSEMBLY         │
        │  • Disassemble base classes.dex via baksmali │
        │  • Verify Rambler hook target (Lffh;->j())   │
        └──────────────────────────────────────────────┘
                              │
                              ▼
        ┌──────────────────────────────────────────────┐
        │        STAGE 3: EXTENSION DEX MERGE          │
        │  • Compile / Merge Wiskey Extension Package: │
        │    - WisBubbleService & WisBubbleView        │
        │    - VoiceAccessibilityService (Safe Fallback)│
        │    - WiskeyRamblerBridge & DictationRuntime  │
        │    - WiskeyThemeManager & HSV Engine         │
        │    - Termux & Terminal Safety Adapters       │
        │  • Inject smali hook into Gboard Rambler core │
        │  • Assemble merged classes.dex via smali      │
        └──────────────────────────────────────────────┘
                              │
                              ▼
        ┌──────────────────────────────────────────────┐
        │        STAGE 4: MANIFEST LINKING (AAPT2)     │
        │  • Inject SYSTEM_ALERT_WINDOW                │
        │  • Inject FOREGROUND_SERVICE_SPECIAL_USE     │
        │  • Register WisBubbleService & VoiceService  │
        │  • Compile binary AndroidManifest.xml        │
        └──────────────────────────────────────────────┘
                              │
                              ▼
        ┌──────────────────────────────────────────────┐
        │        STAGE 5: ZIPALIGN & LOCAL SIGNING     │
        │  • 4-byte page alignment (zipalign -p 4)     │
        │  • Sign with user's local keystore (apksigner)│
        │  • Verify v1, v2, v3 signature schemes       │
        └──────────────────────────────────────────────┘
                              │
                              ▼
        ┌──────────────────────────────────────────────┐
        │           FINAL OUTPUT: Wiskey.apk           │
        │   (Ready for personal on-device installation) │
        └──────────────────────────────────────────────┘
```

---

## 3. Detailed Patcher Execution Stages

### Stage 1: Pre-Patch Base Verification
Before modifying the APK, the patcher queries and validates the input APK metadata:
1. **Package Verification:**
   - Must match `com.android.inputmethod.latin` (original Gboard) or `com.akshaykadam.pixelboard`.
2. **Version Verification:**
   - Must match version code `176071768` (Version name `18.6.3.1002251336-release-arm64-v8a`).
3. **ABI Verification:**
   - Must contain native shared libraries under `lib/arm64-v8a/` (`libtensorflow_jni.so`, `libdictation_jni.so`, `libintegrated_shared_object.so`).
4. **Integrity Hash Check:**
   - Evaluates input APK against known-compatible baseline SHA-256 hashes to prevent patching corrupted or modified copies.

### Stage 2: Bytecode Disassembly & Hook Validation
- Disassembles `classes.dex` using native `baksmali`.
- Verifies existence of the target Gemini Rambler speech dictation hook:
  ```smali
  invoke-static {p0}, Lcom/akshaykadam/pixelboard/extension/rambler/GboardRamblerDictationRuntime;->filterVoiceText(Ljava/lang/Object;)Ljava/lang/Object;
  ```
- If the method descriptor or obfuscated class mapping does not match, the patcher halts with a descriptive error rather than producing an unstable build.

### Stage 3: Wiskey Extension Merge
- Compiles the open-source Wiskey extension source tree (`pixelboard-patches/extensions/extension/`) into `classes.dex` using Java 17 and D8 desugaring.
- Disassembles the extension DEX into smali and merges `com/akshaykadam/pixelboard/extension/wiskey/` into the disassembled Gboard base tree.
- Reassembles `classes.dex` using native `smali`.

### Stage 4: Binary Manifest Synthesis (AAPT2)
- Modifies `AndroidManifest.xml` to:
  - Add `android.permission.SYSTEM_ALERT_WINDOW`.
  - Add `android.permission.FOREGROUND_SERVICE_SPECIAL_USE`.
  - Declare `WisBubbleService` with `foregroundServiceType="specialUse"`.
  - Declare `VoiceAccessibilityService` with `BIND_ACCESSIBILITY_SERVICE` permission and intent filter.
- Compiles binary `AndroidManifest.xml` using `aapt2 link` against the base APK's resources table.

### Stage 5: Assembly, Page Alignment & User Signing
- Repackages intermediate APK using DEFLATE compression, excluding stale signatures (`META-INF/*.SF`, `*.RSA`, `*.MF`).
- Executes 4-byte page alignment:
  ```bash
  zipalign -f -p 4 raw_wiskey.apk aligned_wiskey.apk
  ```
- Executes cryptographic signing with the user's local keystore:
  ```bash
  apksigner sign --ks user_keystore.jks --ks-key-alias wiskey aligned_wiskey.apk
  ```
- Verifies signature schemes (v1, v2, v3) and prints final SHA-256 digest.

---

## 4. Extraction of Legitimate Gboard Base on Physical Devices

Users extract their legitimately installed Gboard base APK directly from their own device:

### Option A: Local On-Device Extraction (Termux)
```bash
# Locate installed Gboard APK path
GBOARD_PATH=$(pm path com.google.android.inputmethod.latin | head -n 1 | cut -d':' -f2)

# Copy to working directory
cp "$GBOARD_PATH" /storage/emulated/0/Download/gboard_base.apk
```

### Option B: Desktop ADB Extraction
```bash
# Locate path via ADB
adb shell pm path com.google.android.inputmethod.latin

# Pull APK to local machine
adb pull /data/app/.../base.apk ./gboard_base.apk
```

---

## 5. Unbundled CLI Workflow Specification

The patcher CLI will be distributed as an open-source, zero-dependency Python script (`wiskey-patcher.py`):

```bash
# Basic Usage
python3 wiskey-patcher.py --base gboard_base.apk --output Wiskey.apk

# Advanced Usage with Custom Keystore
python3 wiskey-patcher.py \
    --base gboard_base.apk \
    --output Wiskey.apk \
    --keystore ~/.android/my-release-key.jks \
    --alias mykey \
    --verify
```

### Command-Line Arguments:
- `--base <path>`: Path to user-supplied Gboard 18.6.3 base APK (**Required**).
- `--output <path>`: Output destination for patched `Wiskey.apk` (Default: `./Wiskey.apk`).
- `--keystore <path>`: Path to custom Java keystore (Optional; auto-generates if omitted).
- `--verify`: Performs post-build signature, alignment, and manifest badging verification.
- `--clean`: Purges temporary build artifacts after successful assembly.

---

## 6. Security & Legal Boundaries

1. **Trademark Disclaimers:**
   - Wiskey is an independent open-source project and is **not** endorsed by, affiliated with, or sponsored by Google LLC.
   - Gboard, Android, and Gemini are trademarks of Google LLC.
2. **Zero Commercial Distribution:**
   - Wiskey source code and patch definitions are distributed under GPL-3.0. No fee or commercial licensing applies.
3. **Third-Party Redistribution Policy:**
   - Public mirrors must host **only** the patcher code and source files. Hosting pre-patched APKs with proprietary Google components remains strictly prohibited.
