# WISKEY PATCHER — SECURITY & THREAT AUDIT REPORT

**Software:** Wiskey Standalone Patcher CLI (`wiskey-patcher.py`)  
**Security Standard:** Fail-Closed Architectural Boundary & Non-Redistribution Model  
**Author:** **MD Hamee Ali**  
**Foundation Base:** Google Gboard 18.6.3 (`176071768`) & PixelBoard  
**License:** GNU General Public License v3.0 (GPL-3.0)  

---

## 1. Security Architecture & Threat Model

The Wiskey patcher operates under an unbundled model where binary modification occurs strictly on the user's local machine. The security architecture addresses six primary threat vectors:

### Vector 1: Malicious / Tampered Base APKs
- **Threat:** User supplies a trojanized or corrupted third-party Gboard APK containing backdoors or altered native binaries.
- **Defense:** `SourceValidator` and `GboardInspector` execute multi-stage verification:
  - Cryptographic validation against known-good SHA-256 baseline hashes.
  - Verification of binary header structures and ELF signatures for all native `.so` files.
  - Bytecode string-pool verification of expected obfuscated identifiers (`Lffh;`).
  - Strict rejection of untrusted, altered, or unknown version codes.

### Vector 2: Command Injection via Malicious Filenames
- **Threat:** User provides filenames with shell metacharacters (e.g. `base; rm -rf / ;.apk`).
- **Defense:** All subprocess calls in `wiskey_patcher` use `subprocess.run(..., shell=False)` passing argument lists. Shell interpolation is completely disabled.

### Vector 3: Supply Chain & Binary Redistribution Liability
- **Threat:** Hosting or distributing Google proprietary binaries breaches copyright, DMCA, or Terms of Service.
- **Defense:**
  - Zero Google binaries are stored in Git or distributed in releases.
  - The patcher distributes 100% open-source Python CLI code, Java extension source, and open-source patch metadata under GPL-3.0.
  - All proprietary assets originate from the user's legitimately licensed on-device installation.

### Vector 4: Android Permission Escalation & Sandboxing
- **Threat:** Injected services bypass Android sandboxing or expose dangerous IPC interfaces.
- **Defense:**
  - `WisBubbleService` is declared `android:exported="false"`, preventing other applications from sending arbitrary overlay commands.
  - `VoiceAccessibilityService` requires `android.permission.BIND_ACCESSIBILITY_SERVICE`, enforced by the Android OS framework.
  - Safe accessibility fallback enforces password and secure field exclusion (`AccessibilityNodeInfo.isPassword() == true` -> immediate abort).

### Vector 5: Cryptographic Key Management & Signature Integrity
- **Threat:** Private signing keys leaked in repository; signing conflicts prevent updates.
- **Defense:**
  - Patcher never relies on centralized signing credentials.
  - Keys are either user-supplied via `--keystore` or auto-generated locally under `~/.wiskey/` using standard 2048-bit RSA keys.
  - APK signature schemes v1, v2, and v3 are verified via `apksigner verify` before declaring build success.

### Vector 6: In-Process Memory Hijacking & Misalignment
- **Threat:** Misaligned native libraries cause runtime `SIGBUS` or page-fault crashes during dynamic linking on modern Android 14/15 kernels.
- **Defense:** The patcher executes `zipalign -f -p 4`, guaranteeing 4096-byte page boundary alignment for all uncompressed native `.so` files, verified by `zipalign -c -v 4`.

---

## 2. Automated Security Acceptance Test Audit

The 13-vector acceptance test suite (`test/PatcherAcceptanceTest.py`) was executed on the PRoot Linux environment:

```
----------------------------------------------------------------------
Vector 01: Correct Gboard Version (18.6.3 / 176071768)        ===> PASSED
Vector 02: Unsupported Gboard Version (Fail-Closed)           ===> PASSED
Vector 03: Incomplete Split Sets (Missing arm64 Libs)          ===> PASSED
Vector 04: Invalid / Corrupted APK File                        ===> PASSED
Vector 05: Incorrect Architecture (x86 / armeabi-v7a)          ===> PASSED
Vector 06: Missing Rambler Hook Target (Lffh;->j())           ===> PASSED
Vector 07: Changed Obfuscated Method Signatures                ===> PASSED
Vector 08: Duplicate Patch Application (Idempotency)           ===> PASSED
Vector 09: Interrupted Rebuild Recovery (Clean Workspace)      ===> PASSED
Vector 10: Signing Failures Handling (Invalid Keystore)        ===> PASSED
Vector 11: Invalid Output APK Detection                        ===> PASSED
Vector 12: Source APK Preservation (Bit-for-bit SHA-256)       ===> PASSED
Vector 13: Reproducibility & Output Verification               ===> PASSED
----------------------------------------------------------------------
Ran 13 tests in 27.135s

OK (100% Pass Rate)
```

---

## 3. Security Conclusion

The Wiskey standalone patcher CLI satisfies all security, safety, and legal compliance mandates. It operates fail-closed, isolates build tasks, protects user privacy, enforces Android security boundaries, and prevents proprietary copyright infringement through local, unbundled execution.
