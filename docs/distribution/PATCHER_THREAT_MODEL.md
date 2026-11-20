# WISKEY — UNBUNDLED PATCHER THREAT MODEL & SECURITY ARCHITECTURE

**Project Codename:** WISKEY  
**Target Component:** Unbundled Wiskey Patcher & Extension Injection Pipeline  
**Methodology:** STRIDE Threat Classification & Android Security Best Practices  
**Lead Security Engineer:** **MD Hamee Ali**  

---

## 1. System Overview & Trust Boundaries

The Wiskey Patcher is a local compilation and bytecode injection tool that operates on untrusted user inputs (arbitrary base APK files, custom signing keys) and outputs an executable Android Package (`Wiskey.apk`) possessing high-privilege permissions (`SYSTEM_ALERT_WINDOW`, `BIND_ACCESSIBILITY_SERVICE`, `RECORD_AUDIO`).

```
                    TRUST BOUNDARY 1: External Inputs
  [Untrusted Base APK]        [User Keystore / Password]       [CLI Arguments]
           │                               │                         │
           ▼                               ▼                         ▼
  ═════════════════════════════════════════════════════════════════════════════
                         TRUSTED LOCAL RUNTIME
  ┌─────────────────────────────────────────────────────────────────────────┐
  │                           WISKEY PATCHER                                │
  │  • Input Validation & Cryptographic Hash Check                          │
  │  • Deterministic Smali Hook Injection                                   │
  │  • Static Extension Compilation (D8 / Java 17)                         │
  │  • Sandboxed Manifest Synthesis (AAPT2)                                 │
  │  • 4-Byte Page Alignment & Cryptographic Signer                         │
  └─────────────────────────────────────────────────────────────────────────┘
  ═════════════════════════════════════════════════════════════════════════════
                    TRUST BOUNDARY 2: Android Platform
                                   │
                                   ▼
                     [Signed Production Wiskey.apk]
                                   │
                                   ▼
  ┌─────────────────────────────────────────────────────────────────────────┐
  │                       ANDROID OS SYSTEM RUNTIME                         │
  │  • Permission Check: SYSTEM_ALERT_WINDOW (Overlay)                      │
  │  • Permission Check: BIND_ACCESSIBILITY_SERVICE (Accessibility Focus)   │
  │  • Permission Check: RECORD_AUDIO (Microphone Capture)                  │
  │  • InputMethodManager: IME Sandbox Isolation                            │
  └─────────────────────────────────────────────────────────────────────────┘
```

---

## 2. STRIDE Threat Analysis

### 2.1. Spoofing (Identity Impersonation)
- **Threat S1: Malicious Base APK Impersonation**
  - *Vector:* An attacker distributes a trojanized APK masquerading as `com.android.inputmethod.latin` 18.6.3.
  - *Impact:* Patcher builds upon compromised base classes, bundling spyware.
  - *Mitigation:* The patcher validates input APK against an authoritative allowlist of cryptographic SHA-256 digests (`19a7fb358cf5ed40a947eed905943a9b0194b2f4d95d795f598c06d9095c916d`). If the digest does not match, patching halts immediately unless overridden with an explicit `--skip-hash-check` flag.
- **Threat S2: Spoofed Patcher Scripts / Releases**
  - *Vector:* A malicious actor forks the patcher repository and inserts remote payload downloaders.
  - *Mitigation:* Release tags are cryptographically signed with GPG keys. Git commit hashes and release checksums are published across multiple independent channels.

### 2.2. Tampering (Unauthorized Modification)
- **Threat T1: Injected Malicious Smali Hooks**
  - *Vector:* Modification of keyboard key event dispatchers (`onKeyDown`, `commitText`) to siphon user keystrokes, passwords, or credit cards.
  - *Mitigation:*
    - Zero dynamic bytecode injection: All patch definitions are static, human-readable smali diffs tracked in Git.
    - Build reproducibility: Anyone compiling the extension from source obtains the exact bit-for-bit identical extension DEX.
    - Automated CI/CD assertion tests verify that password inputs (`isPassword() == true`) completely bypass speech injection and accessibility fallback.
- **Threat T2: Manifest Permission Escalation**
  - *Vector:* Adding unauthorized high-risk permissions (e.g. `READ_SMS`, `READ_CALL_LOG`, `SEND_SMS`).
  - *Mitigation:* Patcher applies a strict minimal permission diff (`SYSTEM_ALERT_WINDOW`, `FOREGROUND_SERVICE_SPECIAL_USE`, `RECORD_AUDIO`). Any extraneous permission declaration causes build failure.

### 2.3. Repudiation
- **Threat R1: Inability to Trace Modified Bytecode**
  - *Vector:* A modified build crashes or leaks data, and the origin cannot be determined.
  - *Mitigation:* Patcher writes immutable build metadata into `BuildConfig.java` (`PATCH_AUTHOR`, `PATCH_VERSION`, `BUILD_TIMESTAMP`, `BASE_APK_DIGEST`). `apksigner` logs the signer certificate fingerprints into the output APK.

### 2.4. Information Disclosure (Data Leakage)
- **Threat I1: Keystore Secret Exposure**
  - *Vector:* User passes keystore passwords in plain text CLI arguments that appear in shell history (`.bash_history`) or process listings (`ps aux`).
  - *Mitigation:* Patcher supports interactive password prompts (`getpass`), environment variables (`WISKEY_KEYSTORE_PASS`), and protected file descriptors, discouraging plain-text command line arguments.
- **Threat I2: Dictation / Clipboard Snooping**
  - *Vector:* Malicious background service reading clipboard contents or eavesdropping on microphone.
  - *Mitigation:*
    - Microphone is only opened contextually during active user touch gestures (tap or hold >= 250ms).
    - Audio buffer is passed directly to the in-process Gemini Rambler JNI runtime in memory. Zero audio bytes are written to disk.
    - Clipboard staging occurs strictly when safe direct insertion fails, and text is accompanied by an explicit user notification.

### 2.5. Denial of Service (System / App Crashing)
- **Threat D1: Corrupted DEX Structure Causing Bootloop**
  - *Vector:* Malformed smali assembling causes `VerifyError` or `ClassNotFoundException` on device boot.
  - *Mitigation:* Patcher executes post-assembly Dalvik bytecode verification using `d8` and `baksmali`. Output APK is validated with `zipalign -c -v 4` and `apksigner verify` before reporting success.
- **Threat D2: Floating Window Resource Starvation**
  - *Vector:* Memory leak in `WisBubbleView` causing system-wide WindowManager out-of-memory.
  - *Mitigation:* Bitmaps and drawing paints are statically allocated; animation tickers are canceled on view detachment (`onDetachedFromWindow`); background RAM footprint is restricted under 50 MB.

### 2.6. Elevation of Privilege
- **Threat E1: Misuse of Accessibility Privileges**
  - *Vector:* Malicious accessibility service clicking UI elements or reading private messages across other apps.
  - *Mitigation:*
    - `VoiceAccessibilityService` is strictly read-only for focused editable node detection (`isFocused()` && `isEditable()`).
    - The service never invokes `performAction(ACTION_CLICK)` or inspects non-editable content nodes.
    - Cross-app boundaries: The service strictly enforces `expectedPackageName` matching, preventing unauthorized insertion into background or newly focused apps.

---

## 3. Supply Chain Security & Build Hygiene

1. **Toolchain Pinning:**
   - The patcher toolchain relies exclusively on verified, open-source Android build utilities:
     - `baksmali` / `smali` (Google / JesusFreke - v2.5.2+)
     - `r8.jar` / `d8` (Google AOSP - API 35 compatible)
     - `aapt2` (Google AOSP / Debian Native)
     - `zipalign` / `apksigner` (Android SDK Build-Tools)
2. **Zero Dynamic Remote Code Execution:**
   - The patcher never uses `DexClassLoader` to download or execute code from remote servers at runtime.
   - All extension classes are compiled ahead-of-time and bundled statically into `classes.dex`.
3. **Reproducible Build Pipeline:**
   - Source code, patch definitions, and build scripts produce identical byte outputs across Linux, macOS, and Termux when compiled against the same baseline APK.
