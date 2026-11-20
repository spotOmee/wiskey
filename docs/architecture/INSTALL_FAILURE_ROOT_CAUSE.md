# Wiskey — Installation Failure Root Cause Analysis

**Document ID:** `docs/architecture/INSTALL_FAILURE_ROOT_CAUSE.md`  
**Date:** 2026-11-20  
**Author:** MD Hamee Ali  
**Investigated Target:** `output/Wiskey.apk` (pre-fix, SHA-256 `7455837b...`)  

---

## 1. Executive Summary

The exact root cause of the installation failure **“App not installed as app isn't compatible with your phone”** on the OnePlus 10R 5G (Android 15) has been identified with complete diagnostic certainty.

The failure was caused by **the total absence of the `<uses-sdk>` specification in the compiled binary `AndroidManifest.xml`** inside `Wiskey.apk`. 

Under the Android framework specification, when an APK omits `targetSdkVersion`, the platform defaults to `targetSdkVersion = 1`. In Android 14 and Android 15, Google introduced strict installation gating enforcing `MIN_INSTALLABLE_TARGET_SDK = 23` (Android 6.0 Marshmallow). Any attempt to install an APK targeting an API lower than 23 triggers `INSTALL_FAILED_DEPRECATED_SDK_VERSION`, which the Android System Package Installer UI translates directly into the human-facing modal:
> **“App not installed as app isn't compatible with your phone.”**

---

## 2. Forensic Diagnostic Evidence

### 2.1 AAPT Badging Inspection of Failing Artifact

Running `aapt dump badging output/Wiskey.apk` on the pre-repair artifact revealed two critical smoking guns:

1. **Complete Absence of SDK Version Badging:**
   ```
   package: name='com.akshaykadam.pixelboard' versionCode='176071768' versionName='18.6.3.1002251336-release-arm64-v8a' platformBuildVersionName='14' platformBuildVersionCode='34' compileSdkVersion='34' compileSdkVersionCodename='14'
   original-package:'com.android.inputmethod.latin'
   uses-permission: name='android.permission.ACCESS_NETWORK_STATE'
   ...
   ```
   *Notice:* The expected lines `sdkVersion:'29'` and `targetSdkVersion:'34'` were **completely absent**.

2. **Android 1.0 Legacy Implied Permissions Injected by AAPT:**
   ```
   uses-implied-permission: name='android.permission.WRITE_EXTERNAL_STORAGE' reason='targetSdkVersion < 4'
   ```
   Because no `targetSdkVersion` was specified in the binary manifest, the Android asset packaging tool fell back to treating the APK as an ancient Android 1.0/1.5 application (`targetSdkVersion < 4`), auto-injecting legacy external storage permissions.

### 2.2 Manifest XML Tree Verification

Inspecting the decoded binary XML tree with `aapt dump xmltree output/Wiskey.apk AndroidManifest.xml`:
```
N: android=http://schemas.android.com/apk/res/android
  E: manifest (line=2)
    A: android:versionCode(0x0101021b)=(type 0x10)0xa7ec238
    A: android:versionName(0x0101021c)="18.6.3.1002251336-release-arm64-v8a"
    A: android:compileSdkVersion(0x01010572)=(type 0x10)0x22
    A: android:compileSdkVersionCodename(0x01010573)="14"
    A: package="com.akshaykadam.pixelboard"
    A: platformBuildVersionCode="34"
    A: platformBuildVersionName="14"
    E: original-package (line=3)
    ...
    E: application (line=35)
```
The `<uses-sdk>` element was entirely non-existent between `<manifest>` and `<application>`.

---

## 3. Patcher Pipeline Code Path Defect

The omission was traced directly to the manifest synthesis engine in `wiskey_patcher/builder.py` (and duplicated in `tools/build_wiskey_apk.py`):

1. **Apktool Manifest Decoding:**
   In `wiskey_patcher/builder.py`:
   ```python
   cmd_apktool = [self.apktool_bin, "d", "-s", "-f", base_apk, "-o", decoded_dir]
   ```
   When `apktool` disassembles an APK with the `-s` flag, it extracts `minSdkVersion` and `targetSdkVersion` into `apktool.yml` and intentionally strips the `<uses-sdk>` element from the decoded `AndroidManifest.xml`.

2. **Missing Re-injection Before AAPT2 Compilation:**
   The patcher modified `AndroidManifest.xml` to inject permissions (`SYSTEM_ALERT_WINDOW`) and services (`WisBubbleService`), but did not reconstruct the `<uses-sdk>` element into the XML text.

3. **Missing Flags in `aapt2 link`:**
   The patcher executed:
   ```python
   aapt2_cmd = [
       self.aapt2_bin, "link",
       "-I", base_apk,
       "-I", self.android_jar,
       "--version-code", "176071768",
       "--version-name", "18.6.3.1002251336-release-arm64-v8a",
       "--manifest", modified_manifest_path,
       "-o", manifest_apk,
   ]
   ```
   Because `--min-sdk-version 29` and `--target-sdk-version 34` were omitted from the CLI invocation, and `<uses-sdk>` was absent from `modified_manifest_path`, `aapt2` generated a compiled binary manifest with no SDK constraints whatsoever.

---

## 4. Exclusion of Non-Root Causes

To ensure no secondary issues were overlooked, the following potential failure vectors were audited and ruled out:

1. **16 KiB Native Library Alignment:**
   - Audit with `readelf -l` across all 17 prebuilt `.so` files in `lib/arm64-v8a/` confirmed that every single ELF LOAD segment has `p_align = 0x4000` (16 KiB compliant).
   - Furthermore, the OnePlus 10R 5G kernel operates on a 4 KiB (`4096` bytes) page size. 16 KiB native library loading failure is physically impossible on a 4 KiB kernel.

2. **ABI Incompatibility:**
   - The device CPU architecture is 64-bit `arm64-v8a` (MediaTek Dimensity 8100-MAX).
   - The APK includes only `lib/arm64-v8a/` binaries matching the native hardware ABI.

3. **Cryptographic Signature Invalidation:**
   - `apksigner verify` confirmed that the APK was cryptographically signed with valid APK Signature Scheme v3.

4. **Component Class Visibility:**
   - Dex bytecode inspection confirmed `WisBubbleService`, `VoiceAccessibilityService`, and `AgenticDictationExtension` were present and reachable in `classes.dex`.

---

## 5. Conclusion

The sole failure mechanism was:
```
Apktool Manifest Strip 
  ↳ Omission of <uses-sdk> in modified XML 
  ↳ Omission of --min-sdk-version / --target-sdk-version in aapt2 link
  ↳ Binary AndroidManifest.xml missing SDK tags 
  ↳ Android 15 Package Manager defaults targetSdkVersion to 1
  ↳ Violates Android 15 MIN_INSTALLABLE_TARGET_SDK >= 23 rule
  ↳ PackageManagerService returns INSTALL_FAILED_DEPRECATED_SDK_VERSION
  ↳ UI displays: "App not installed as app isn't compatible with your phone"
```
Re-injecting `<uses-sdk android:minSdkVersion="29" android:targetSdkVersion="34"/>` directly into the XML and passing `--min-sdk-version 29 --target-sdk-version 34` to `aapt2 link` definitively resolves the failure.
