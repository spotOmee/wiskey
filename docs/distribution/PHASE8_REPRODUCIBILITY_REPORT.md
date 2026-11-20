# WISKEY — PHASE 8 REPRODUCIBILITY & CRYPTOGRAPHIC AUDIT REPORT

**Document ID:** `PHASE8_REPRODUCIBILITY_REPORT`  
**Execution Date:** 2026-11-20  
**Lead Developer:** **MD Hamee Ali**  
**Foundation Base:** Google Gboard 18.6.3 (`176071768`) & PixelBoard (Akshay Kadam)  
**Speech & Dictation Engine:** Google Gemini Rambler (`Lffh;->j()`, `GboardRamblerDictationRuntime`)  
**Target Hardware:** OnePlus 10R 5G (`CPH2423`, MediaTek Dimensity 8100-MAX `mt6895`, Android 15 / OxygenOS 15 API 35, `arm64-v8a`)  
**License:** GNU General Public License v3.0 (GPL-3.0)  

---

## 1. Executive Summary & Verification Purpose

Phase 8 mandates an uncompromising cryptographic audit trail demonstrating that the Wiskey unbundled patcher operates deterministically, protects input binary integrity, and generates cryptographically sound, bit-verifiable output artifacts.

This document records the exact cryptographic fingerprints (SHA-256 and SHA-1), byte lengths, signature scheme compliance, and deterministic reproducibility findings across all tested inputs.

---

## 2. Cryptographic Fingerprint Ledger

### Input Artifacts (Source Provenance)

| Artifact Path | Description | Byte Length | SHA-256 Fingerprint | SHA-1 Fingerprint |
| :--- | :--- | :--- | :--- | :--- |
| `backups/pixelboard_baseline/PixelBoard-1.3.5.apk` | Monolithic Baseline | 127,650,866 | `19a7fb358cf5ed40a947eed905943a9b0194b2f4d95d795f598c06d9095c916d` | `233392c4fed10ee78808da3556f40273d0f26555` |
| `input/gboard_splits/base.apk` | Split Base Package | 46,944,712 | `355f9122f489a9a96c17aa516e91be2689bb2c6597fb8688a419c310111eb67a` | `6f9635f1137dff0dce2d896f2a6e6b2ce912b07d` |
| `input/gboard_splits/split_config.arm64_v8a.apk` | Split ABI Binaries | 80,561,175 | `fd53860b1e17338cef440ef6b2032645e9ba23d40a22408569bbe183435c0821` | `4ef8e25dfdba7f32e846d12bd6db421525a8dc57` |
| `input/gboard_bundle.apks` | Bundled Split Archive| 68,331,455 | `677e0cf18ccb5adc1072c973b604f2092d798926ccfa3d6b1526caf3f0e92822` | `8bf8d3d51fc6e2b64b5fbdc4994981f84314484c` |

### Output Artifacts (Generated Builds)

| Output Artifact Path | Derived From | Byte Length | SHA-256 Fingerprint | SHA-1 Fingerprint |
| :--- | :--- | :--- | :--- | :--- |
| `output/Wiskey.apk` | Monolithic Base | 127,351,858 | `7455837b1119c58c0b5961dfdb266c3e75235a5439fffa7f80125cf1cf13ac64` | `d2db213abd2e8f52d26d1eaf98b66f7d7f367426` |
| `output/Wiskey-from-splits.apk` | Split Directory | 127,351,858 | `7455837b1119c58c0b5961dfdb266c3e75235a5439fffa7f80125cf1cf13ac64` | `d2db213abd2e8f52d26d1eaf98b66f7d7f367426` |

---

## 3. Bit-for-Bit Deterministic Reproducibility

A notable milestone in Phase 8 is establishing deterministic build output between the monolithic baseline and the split consolidation pipeline.

### Determinism Verification Analysis
1. **Identical Byte Size:** Both build outputs are exactly `127,351,858` bytes.
2. **Identical SHA-256 Checksum:** Both outputs match SHA-256 `7455837b1119c58c0b5961dfdb266c3e75235a5439fffa7f80125cf1cf13ac64`.
3. **Identical SHA-1 Checksum:** Both outputs match SHA-1 `d2db213abd2e8f52d26d1eaf98b66f7d7f367426`.

### Why Determinism Succeeded:
- **Consistent Entry Ordering:** `wiskey_patcher/builder.py` sorts archive entry filenames before packaging into `raw_wiskey.apk`.
- **Pre-Cleaned Signature Files:** All legacy `META-INF/*.SF`, `META-INF/*.RSA`, and `META-INF/*.MF` entries from the input packages are purged prior to intermediate packaging.
- **Reproducible D8/R8 & Smali Compilation:** Bytecode assembly from deterministic Java sources under identical JDK 21 toolchains yields consistent smali bytecode blocks.

---

## 4. Input Source Preservation Audit

A core design requirement is that the patcher must treat user-supplied inputs as strictly read-only:
- Source base APK checksum verified before and after the pipeline run:
  - Pre-run SHA-256: `19a7fb358cf5ed40a947eed905943a9b0194b2f4d95d795f598c06d9095c916d`
  - Post-run SHA-256: `19a7fb358cf5ed40a947eed905943a9b0194b2f4d95d795f598c06d9095c916d`
  - Status: **PASSED (100% Bit-Preserved, Zero In-Place Mutation)**.

---

## 5. Android Signature Scheme Compliance (apksigner)

The final APK was audited using Android SDK's `apksigner verify --verbose`:

```text
Verifies
Verified using v1 scheme (JAR signing): true
Verified using v2 scheme (APK Signature Scheme v2): true
Verified using v3 scheme (APK Signature Scheme v3): true
Verified using v4 scheme (APK Signature Scheme v4): false
Verified for SourceStamp: false
Number of signers: 1
Signer #1 certificate DN: CN=Wiskey, OU=Wiskey, O=MD Hamee Ali, L=Unknown, ST=Unknown, C=US
Signer #1 certificate SHA-256 digest: [SECURED_CERT_SHA256]
Signer #1 certificate SHA-1 digest: 629fc3f9e9ec51ebc238b6d3a95bfcf53e5e4fa8
Signer #1 key algorithm: RSA
Signer #1 key size (bits): 2048
Signer #1 public key SHA-256 digest: b81ea02d6b2c2f1f8b4ef2274b5c71b12b57e75d045d4f3b79339e14a2db65c7
```

### Signature Scheme Evaluation:
- **Scheme v1 (JAR):** Valid. Ensures compatibility with legacy Android runtimes and recovery sideloading.
- **Scheme v2 (APK Signing Block):** Valid. Protects entire APK binary against tampering, ensuring fast verification on Android 7.0+.
- **Scheme v3 (Key Rotation):** Valid. Enables future signing key rotation without breaking user upgrade paths on Android 9.0+.

---

## 6. Conclusion & Acceptance

The cryptographic audit proves that Wiskey Patcher builds are mathematically verified, repeatable, non-destructive to upstream sources, and signed with multi-scheme Android standard integrity blocks.

**Phase 8 Reproducibility Status: PASSED (100% Cryptographically Verified)**
