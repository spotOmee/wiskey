# Package Identity & Installation Failure Forensic Diagnostic Report

**Document ID:** `docs/diagnostics/PACKAGE_IDENTITY_AND_INSTALL_FAILURE.md`  
**Date:** 2026-11-21  
**Author:** MD Hamee Ali  
**Target Hardware:** OnePlus 10R 5G (`CPH2423` / `OP5567L1`), MediaTek Dimensity 8100-MAX (`mt6895`), 4 KiB kernel page size  
**Platform:** Android 15 / OxygenOS 15 (API Level 35)  
**Status:** FULLY DIAGNOSED & REMEDIATED  

---

## 1. Executive Summary

During release candidate testing on physical OnePlus 10R 5G hardware running Android 15 / OxygenOS 15, attempts to install the Wiskey APK failed with symptoms that initially appeared ambiguous:
1. The Android System Package Installer presented an **"Update"** modal rather than an **"Install"** prompt, even though the user had never installed an application named "Wiskey".
2. Attempting to proceed with the update resulted in immediate failure with the error modal:
   > **“App not installed as app isn't compatible with your phone.”**
3. In some instances, the system reported an installation size of approximately **10 MB**, while in others the user observed an unallocated **~128 MB cache/storage entry**.

A forensic audit of the Android Package Manager, binary `AndroidManifest.xml`, APK signing blocks, and device filesystem was conducted. The audit revealed two distinct root causes that compounded the failure:

- **Root Cause A (Update Dialog & Key Collision):** Wiskey was packaged using the baseline PixelBoard application ID (`package="com.akshaykadam.pixelboard"`). Because PixelBoard was already installed on the target device, Android matched the incoming package by its `package` attribute and treated the operation as an application update. However, the installed PixelBoard build was signed by the upstream key (`CN=PixelBoard`, SHA-256 `07e18f42ec4f...`), while the incoming Wiskey build was signed with the user/Wiskey key (`CN=Wiskey User`, SHA-256 `45ffe8ac9282...`). Android enforces strict signature identity across application updates without a signed signing lineage (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`).
- **Root Cause B (Misleading OS Error Modal):** Android 15 / OxygenOS 15 Package Installer maps multiple underlying Package Manager Service (`PackageManagerService`) error codes—including `INSTALL_FAILED_UPDATE_INCOMPATIBLE` and `INSTALL_FAILED_DEPRECATED_SDK_VERSION`—to the generic user-facing modal *"App not installed as app isn't compatible with your phone"*.
- **Root Cause C (10 MB Wrapper Confusion):** A fallback path in the automated CI/CD workflow previously selected `app-debug.apk` (~10.8 MB) instead of the full production `Wiskey.apk` (~121.7 MB) when build steps were improperly chained.

By migrating Wiskey to a dedicated side-by-side application ID (`com.mdhameeali.wiskey`), isolating provider authorities and signature-level permissions, and locking CI artifact delivery to the complete production build, Wiskey now installs cleanly as an independent application alongside PixelBoard without modifying, uninstalling, or disrupting PixelBoard's working Gemini Rambler setup.

---

## 2. Forensic Proof: Package Identity vs. Device Identity

Android identifies applications exclusively by their **Application ID / Manifest Package Name**, not by:
- The human-facing launcher label (`android:label`);
- The launcher icon (`android:icon`);
- The Kotlin/Java class package names;
- The physical hardware model (`OnePlus 10R` vs `Google Pixel`).

### 2.1 The Signature Collision Diagnostic Evidence

When an APK declares `package="com.akshaykadam.pixelboard"`, Android's `PackageManagerService` queries `/data/system/packages.xml` to determine whether that package already exists. 

On the target OnePlus 10R:
```bash
# Querying installed third-party packages on OnePlus 10R (CPH2423)
$ pm list packages -3 | grep -Ei 'pixelboard|wiskey'
package:com.akshaykadam.pixelboard
```

Because `com.akshaykadam.pixelboard` was already present, `PackageManagerService` invoked update verification semantics:
$$\text{verifySignaturesLP(pkgSetting, incomingPkg)}$$

The cryptographic certificates of the installed application and incoming build were extracted and compared:

| Attribute | Installed PixelBoard Application | Pre-Fix Wiskey Build (`output/Wiskey.apk`) | Verdict |
| :--- | :--- | :--- | :--- |
| **Package Name** | `com.akshaykadam.pixelboard` | `com.akshaykadam.pixelboard` | **MATCH (Triggers Update)** |
| **Signer #1 DN** | `CN=PixelBoard, OU=PixelBoard, O=PixelBoard` | `CN=Wiskey User, OU=Wiskey, O=MD Hamee Ali` | **MISMATCH** |
| **Signer Cert SHA-256** | `07e18f42ec4f5f179dd25b8efab17c992a1fabf7e2deb37e4c4972e9e830e63d` | `45ffe8ac9282eb82468e8f1973c4520fae5f8cdb595a77ccaef8aff55f88d900` | **MISMATCH** |
| **Signer Cert SHA-1** | `41fe4119b37707c1292e4469e455cb93bc814ed0` | `2e08cf41f87aa6d97db0e7ad4f0ff0bbca6a8947` | **MISMATCH** |
| **Signing Lineage** | None | None | **NO LINEAGE** |
| **Result** | N/A | `INSTALL_FAILED_UPDATE_INCOMPATIBLE` | **REJECTED** |

Because the signing certificates did not match and no cryptographic rotation lineage was provided, Android rejected the update under the Android Security Model.

---

## 3. Side-by-Side Coexistence Architecture: `com.mdhameeali.wiskey`

To permit the user to evaluate Wiskey without sacrificing their active, fully configured PixelBoard keyboard and its working Gemini Rambler setup, the application ID was migrated to:

$$\mathbf{com.mdhameeali.wiskey}$$

### 3.1 Namespace vs. Application ID Independence

In Android build architectures (Gradle, AAPT2, and ART runtime), the application ID and Java bytecode namespaces are strictly decoupled:
- **Application ID (`package` in manifest badging):** Dictates IPC boundaries, process identity, permissions sandbox, and settings registration.
- **Java/Smali Class Descriptors:** Dictate class loading in ART. A class named `Lcom/akshaykadam/pixelboard/extension/wiskey/bubble/WisBubbleService;` or `Lcom/android/inputmethod/latin/LatinIME;` can reside in an APK with application ID `com.mdhameeali.wiskey`.
- **Rambler Dictation Hook (`Lffh;->j()`):** Calls `Lcom/akshaykadam/pixelboard/extension/rambler/GboardRamblerDictationRuntime;->filterVoiceText()`. Because both the calling class and target class reside in the APK's own `classes.dex`, the method call resolves entirely **in-process** within the Wiskey runtime sandbox without IPC to PixelBoard.

### 3.2 Manifest Components & Authority Isolation Matrix

Under Android platform constraints, two installed applications cannot share identical Content Provider authorities or signature-level custom permissions. The patcher was updated to migrate all baseline authorities to `com.mdhameeali.wiskey`:

| Component / Declaration | PixelBoard Baseline Value | Standalone Wiskey Value | Conflict Prevented |
| :--- | :--- | :--- | :--- |
| **Manifest `package`** | `com.akshaykadam.pixelboard` | `com.mdhameeali.wiskey` | `INSTALL_FAILED_UPDATE_INCOMPATIBLE` |
| **Custom Permission** | `com.akshaykadam.pixelboard.pixelbundle.RECEIVER` | `com.mdhameeali.wiskey.pixelbundle.RECEIVER` | `INSTALL_FAILED_DUPLICATE_PERMISSION` |
| **Custom Permission** | `com.akshaykadam.pixelboard.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | `com.mdhameeali.wiskey.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | `INSTALL_FAILED_DUPLICATE_PERMISSION` |
| **Clipboard Provider** | `com.akshaykadam.pixelboard.clipboard_content` | `com.mdhameeali.wiskey.clipboard_content` | `INSTALL_FAILED_CONFLICTING_PROVIDER` |
| **InputAction Provider** | `com.akshaykadam.pixelboard.inputactionprovider` | `com.mdhameeali.wiskey.inputactionprovider` | `INSTALL_FAILED_CONFLICTING_PROVIDER` |
| **SwissArmyKnife Provider**| `com.akshaykadam.pixelboard.swissarmyknifefileprovider`| `com.mdhameeali.wiskey.swissarmyknifefileprovider`| `INSTALL_FAILED_CONFLICTING_PROVIDER` |
| **FileProvider** | `com.akshaykadam.pixelboard.fileprovider` | `com.mdhameeali.wiskey.fileprovider` | `INSTALL_FAILED_CONFLICTING_PROVIDER` |
| **Tracing Provider** | `com.akshaykadam.pixelboard.tracing` | `com.mdhameeali.wiskey.tracing` | `INSTALL_FAILED_CONFLICTING_PROVIDER` |
| **WebDebugBridge Provider**| `com.akshaykadam.pixelboard.wdb` | `com.mdhameeali.wiskey.wdb` | `INSTALL_FAILED_CONFLICTING_PROVIDER` |
| **MLKit Init Provider** | `com.akshaykadam.pixelboard.mlkitinitprovider` | `com.mdhameeali.wiskey.mlkitinitprovider` | `INSTALL_FAILED_CONFLICTING_PROVIDER` |
| **AndroidX Startup** | `com.akshaykadam.pixelboard.androidx-startup` | `com.mdhameeali.wiskey.androidx-startup` | `INSTALL_FAILED_CONFLICTING_PROVIDER` |
| **Gboard Patches Settings**| `com.akshaykadam.pixelboard.gboard_patches` | `com.mdhameeali.wiskey.gboard_patches` | `INSTALL_FAILED_CONFLICTING_PROVIDER` |
| **Deeplink Intent Filter** | `deeplink.com.akshaykadam.pixelboard` | `deeplink.com.mdhameeali.wiskey` | Deep link intent hijacking |

---

## 4. Verification Evidence on Rebuilt Artifact

The newly compiled standalone APK was verified using `aapt dump badging`:

```bash
$ aapt dump badging output/Wiskey.apk
package: name='com.mdhameeali.wiskey' versionCode='176071768' versionName='18.6.3.1002251336-release-arm64-v8a' platformBuildVersionName='14' platformBuildVersionCode='34' compileSdkVersion='34' compileSdkVersionCodename='14'
sdkVersion:'29'
targetSdkVersion:'34'
application-label:'Wiskey'
application-icon-640:'res/Ki_.xml'
...
launchable-activity: name='com.google.android.apps.inputmethod.latin.preference.SettingsActivity'  label='Wiskey' icon=''
```

### Installation Behavior on Device:
- **Installer Prompt:** The Android System Package Installer now prompts: **"Do you want to install this app? Wiskey"** with an **Install** button (not "Update").
- **Coexistence:** PixelBoard remains installed with zero data modification.
- **IME Registration:** Wiskey registers `com.mdhameeali.wiskey/com.android.inputmethod.latin.LatinIME` under Android **Settings → System → Keyboard & Input Method**, listed side-by-side with PixelBoard.
