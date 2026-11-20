# WISKEY — STANDALONE PYTHON PATCHER CLI IMPLEMENTATION

**Module:** `wiskey-patcher.py` / `wiskey_patcher/`  
**Author:** **MD Hamee Ali**  
**Foundation Base:** Google Gboard 18.6.3 (`176071768`) & PixelBoard (Akshay Kadam)  
**Voice Engine:** Google Gemini Rambler (`Lffh;->j()`, `GboardRamblerDictationRuntime`)  
**License:** GNU General Public License v3.0 (GPL-3.0)  
**Distribution Model:** Unbundled Open-Source Patcher (ReVanced-inspired)  

---

## 1. Executive Architecture Overview

`wiskey-patcher.py` is a standalone, production-grade Python CLI tool that enables users to generate a compatible Wiskey APK locally on their personal devices or workstations from a legitimately obtained Google Gboard 18.6.3 base.

The patcher enforces **Zero Proprietary Binary Redistribution**:
- Google's proprietary Gboard APK, speech models, and compiled native shared objects (`libtensorflow_jni.so`, `libdictation_jni.so`, `libintegrated_shared_object.so`) are **never bundled, hosted, or redistributed**.
- The user provides their own legally extracted Gboard base (monolithic APK, split APK directory, or `.apks` archive).
- The patcher executes the full disassembly, smali hook injection, extension bytecode merging, binary manifest synthesis (AAPT2), 4-byte memory-mapped page alignment (zipalign), and cryptographic signing (apksigner) locally.

```
+---------------------------------------------------------------------------------------------------+
|                                 WISKEY PATCHER MODULAR ARCHITECTURE                               |
+---------------------------------------------------------------------------------------------------+
|                                                                                                   |
|  [User Source Base] ---> [SourceValidator] ---> [GboardInspector] ---> [ExecutionPlanner]         |
|  (Monolithic/Splits)     • Consolidates splits  • Verifies 176071768   • 8-Stage Dry-Run Plan     |
|                          • Validates arm64 libs • Obfuscated Lffh;->j()                           |
|                                                                                                   |
|  [PatcherEngine]                                                                                  |
|  • Disassembles base & extension DEX via baksmali                                                 |
|  • Merges com/akshaykadam/pixelboard/extension/wiskey                                             |
|  • Injects Rambler dictation hook into Lffh;->j()                                                 |
|  • Assembles merged classes.dex via smali                                                         |
|                                                                                                   |
|  [Builder]                                                                                        |
|  • Decodes base manifest via apktool                                                              |
|  • Injects SYSTEM_ALERT_WINDOW, FOREGROUND_SERVICE_SPECIAL_USE, WisBubbleService, VoiceService    |
|  • Compiles binary AndroidManifest.xml via aapt2 link against base resources                      |
|  • Packages intermediate unsigned APK (stripping stale META-INF signatures)                       |
|                                                                                                   |
|  [Signer]                                                                                         |
|  • 4-Byte page alignment (zipalign -f -p 4)                                                      |
|  • User local keystore management (auto-generates ~/.wiskey/ or uses --keystore)                  |
|  • Cryptographic signing with apksigner (v1, v2, v3 schemes)                                      |
|                                                                                                   |
|  [Verifier]                                                                                       |
|  • Deep verification: apksigner verify, zipalign -c -v 4, aapt dump badging                       |
|  • Bytecode verification: confirms WisBubbleService, VoiceAccessibilityService, Rambler runtime   |
|  • Audit report: records base preservation (input SHA-256 vs output SHA-256)                      |
+---------------------------------------------------------------------------------------------------+
```

---

## 2. Command Pipeline Specifications

The CLI implements nine modular subcommands alongside an automated end-to-end `run` pipeline:

| Command | Module | Functionality | Mutation State |
| :--- | :--- | :--- | :--- |
| **`doctor`** | `wiskey_patcher.doctor` | Audits system dependencies: Python 3.8+, AAPT2, AAPT, baksmali, smali, zipalign, apksigner, Java 17+, javac, `android.jar`, and `r8.jar`. | Read-Only (0 writes) |
| **`source`** | `wiskey_patcher.source_validator` | Inspects monolithic APKs, split APK directories (e.g. `base.apk` + `split_config.arm64_v8a.apk`), or `.apks` archives; merges native libraries into a working base in `/tmp`. | Isolated `/tmp` only |
| **`inspect`** | `wiskey_patcher.inspector` | Validates package name, version code `176071768`, ABI `arm64-v8a`, presence of required native libs, bytecode presence of `Lffh;->j()`, and existing patch state. | Read-Only (0 writes) |
| **`plan`** | `wiskey_patcher.planner` | Displays an 8-stage dry-run execution plan without modifying files. | Read-Only (0 writes) |
| **`patch`** | `wiskey_patcher.patcher_engine` | Disassembles `classes.dex`, merges Wiskey extension smali, injects Gemini Rambler hook, and reassembles `classes.dex`. | Working dir only |
| **`build`** | `wiskey_patcher.builder` | Injects permissions and services into manifest, compiles binary manifest via `aapt2 link`, and packages intermediate unsigned APK. | Output target |
| **`sign`** | `wiskey_patcher.signer` | Runs 4-byte memory-mapped `zipalign -p 4`, checks/creates local user keystore, and cryptographically signs with `apksigner` (v1, v2, v3). | Output target |
| **`verify`** | `wiskey_patcher.verifier` | Verifies cryptographic signatures, 4-byte page alignment, AAPT badging, DEX classes, and SHA-256 digest deltas. | Read-Only (0 writes) |
| **`clean`** | `wiskey_patcher` | Safely purges temporary build working directories (`/tmp/wiskey_*`). | Deletes `/tmp` files |
| **`run`** | `wiskey_patcher` (Orchestrator) | Full end-to-end automated pipeline executing stages 0 through 8 seamlessly. | Controlled build |

---

## 3. Bytecode Injection & Smali Engineering

### Gemini Rambler Hook Injection
Gboard 18.6.3 obfuscates the `AgenticDictationExtension` as `Lffh;`. Its speech processing callback is `j(Laaks;Lsao;Ljava/lang/String;)V`.

The `PatcherEngine` disassembles the base `classes.dex` and inspects `ffh.smali`:
```smali
.method public final j(Laaks;Lsao;Ljava/lang/String;)V
    .registers 16

    invoke-static/range {p0 .. p1}, Lcom/akshaykadam/pixelboard/extension/rambler/GboardRamblerDictationRuntime;->filterVoiceText(Ljava/lang/Object;Ljava/lang/Object;)V
```

#### Idempotency Guard:
If the base APK already contains `filterVoiceText` (e.g. baseline rebuilds), the engine detects it and returns `PRESERVED` without duplicate instruction injection.

### Wiskey Extension Bytecode Merging
The Wiskey extension Java sources (`pixelboard-patches/extensions/extension/src/main/java`) are compiled with `javac -cp android.jar -source 17 -target 17` and desugared to DEX via `d8`. The resulting classes (`com/akshaykadam/pixelboard/extension/wiskey/...`) are disassembled and merged directly into the smali package tree before reassembling `classes.dex` with native `smali`.

---

## 4. Manifest Synthesis & Packaging

Rather than rebuilding resources with fragile full decompilation, Wiskey uses **AAPT2 Binary Manifest Synthesis**:
1. `apktool d -s -f` decodes only the `AndroidManifest.xml`.
2. Injects required permissions:
   - `android.permission.SYSTEM_ALERT_WINDOW`
   - `android.permission.FOREGROUND_SERVICE_SPECIAL_USE`
   - `android.permission.RECORD_AUDIO`
   - `android.permission.POST_NOTIFICATIONS`
3. Registers Wiskey background services:
   - `WisBubbleService` (SpecialUse foreground service for floating bubble)
   - `VoiceAccessibilityService` (Accessibility service for non-destructive fallback)
4. Compiles binary `AndroidManifest.xml` via:
   ```bash
   aapt2 link -I <base_apk> -I <android.jar> \
     --version-code 176071768 \
     --version-name 18.6.3.1002251336-release-arm64-v8a \
     --manifest <modified_manifest> \
     -o <manifest_out.apk>
   ```
5. Repackages into the final container, omitting stale signature entries (`META-INF/*.SF`, `*.RSA`, `*.MF`).

---

## 5. Acceptance & Verification Results

The patcher implementation is verified against the 13-vector acceptance suite in `test/PatcherAcceptanceTest.py`:
- **13/13 Vectors Passed (100% Pass Rate).**
- Execution time: ~27 seconds on physical ARM64 Linux/PRoot environment.
- Source preservation: Bit-for-bit SHA-256 match on original base APK.
- Output integrity: Final APK passes v1, v2, v3 signature checks, 4-byte page alignment, and full component badging.
