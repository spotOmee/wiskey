# Wiskey Architecture: Side-by-Side Package Migration Specification

**Document ID:** `docs/architecture/WISKEY_SIDEBY_SIDE_PACKAGE_MIGRATION.md`  
**Date:** 2026-11-21  
**Author:** MD Hamee Ali  
**Target Identity:** `com.mdhameeali.wiskey`  
**Baseline Identity:** `com.akshaykadam.pixelboard` (Preserved Unmodified)  

---

## 1. Architectural Motivation & Requirements

The primary directive of this migration is to enable **zero-impact side-by-side coexistence**:
1. The user is actively using Gemini Rambler dictation inside an existing PixelBoard keyboard installation.
2. The user must be able to install, launch, evaluate, and test Wiskey without uninstalling PixelBoard, without overwriting PixelBoard's preferences or custom dictionaries, and without losing their active input method.
3. Both keyboard services must be registered as independent, first-class Android Input Method Editors (IMEs) under **Settings → System → Keyboard & Input Method**.
4. Wiskey's floating voice bubble (`WisBubbleService`), accessibility injection (`VoiceAccessibilityService`), and Gemini Rambler dictation must execute completely **in-process** within Wiskey's own memory space and process boundary, with zero dependency on IPC to PixelBoard.

---

## 2. Decoupling Android Application ID from Bytecode Namespaces

A common misconception in Android reverse engineering and patching is that changing an application ID requires renaming all internal class descriptors.

In the Android OS and Dalvik/ART virtual machine runtime:
```
+--------------------------------------------------------------------------+
|                        Android OS Application Layer                      |
|                                                                          |
|  Application ID / Manifest Package: com.mdhameeali.wiskey                |
|  - Determines Linux UID sandbox, IPC security, Settings identity        |
|  - Must be unique across all installed apps                              |
+--------------------------------------------------------------------------+
                                    |
                                    v (Loads classes from APK's classes.dex)
+--------------------------------------------------------------------------+
|                       ART Virtual Machine ClassLoader                    |
|                                                                          |
|  Classes loaded into memory:                                             |
|  • com.android.inputmethod.latin.LatinIME                                |
|  • com.google.android.apps.inputmethod.latin.HiltLatinApp                |
|  • com.akshaykadam.pixelboard.extension.wiskey.bubble.WisBubbleService   |
|  • com.akshaykadam.pixelboard.extension.wiskey.accessibility.Voice...    |
|  • com.akshaykadam.pixelboard.extension.rambler.GboardRambler...        |
|  • Lffh;                                                                 |
+--------------------------------------------------------------------------+
```

Because class resolution is internal to the application's ClassLoader:
1. Google Gboard original classes reside in `com.google.android...` and `com.android.inputmethod.latin`.
2. PixelBoard classes reside in `com.akshaykadam.pixelboard...`.
3. The APK's manifest package is set to `com.mdhameeali.wiskey`.
4. Upstream Gboard smali code and obfuscated hooks (e.g. `Lffh;->j()`) do **not** need to be touched or renamed. They continue to call `Lcom/akshaykadam/pixelboard/extension/rambler/GboardRamblerDictationRuntime;` directly inside the same process.

---

## 3. AAPT2 Link Manifest Package Translation

When synthesizing the final binary `AndroidManifest.xml` via `aapt2 link`, the base resources in `base_apk` (`PixelBoard-1.3.5.apk`) contain resource identifiers mapped under package ID `0x7f`.

Attempting to change `package="com.mdhameeali.wiskey"` directly in the text XML causes AAPT2 to look for resources under the new package name, failing with:
```
error: resource mipmap/ic_app (aka com.mdhameeali.wiskey:mipmap/ic_app) not found.
```

### The Solution: `--rename-manifest-package`
The patcher builder resolves this using AAPT2's native package remapping flag:
```bash
aapt2 link \
  -I backups/pixelboard_baseline/PixelBoard-1.3.5.apk \
  -I /home/tools/android.jar \
  --min-sdk-version 29 \
  --target-sdk-version 34 \
  --version-code 176071768 \
  --version-name 18.6.3.1002251336-release-arm64-v8a \
  --rename-manifest-package com.mdhameeali.wiskey \
  --manifest /tmp/modified_manifest.xml \
  -o /tmp/manifest_out.apk
```
This instructs AAPT2 to resolve all `@string/`, `@drawable/`, `@mipmap/`, and `@style/` resource references against `PixelBoard-1.3.5.apk` while generating a binary `AndroidManifest.xml` whose root `package` attribute is strictly `com.mdhameeali.wiskey`.

---

## 4. Component Authority & Permission Isolation

Android forbids two applications from declaring identical provider authorities or signature-level custom permissions. The patcher updates all relevant tags in `AndroidManifest.xml`:

```python
# wiskey_patcher/builder.py
for old_pkg in ("com.akshaykadam.pixelboard", "com.google.android.inputmethod.latin"):
    manifest_content = manifest_content.replace(f"{old_pkg}.permission.", "com.mdhameeali.wiskey.permission.")
    manifest_content = manifest_content.replace(f"{old_pkg}.pixelbundle.RECEIVER", "com.mdhameeali.wiskey.pixelbundle.RECEIVER")
    manifest_content = manifest_content.replace(f"{old_pkg}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION", "com.mdhameeali.wiskey.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION")
    manifest_content = manifest_content.replace(f'android:authorities="{old_pkg}', 'android:authorities="com.mdhameeali.wiskey')
    manifest_content = manifest_content.replace(f"deeplink.{old_pkg}", "deeplink.com.mdhameeali.wiskey")
    manifest_content = manifest_content.replace(f"com.google.android.gms.phenotype.registration.binarypb:{old_pkg}", "com.google.android.gms.phenotype.registration.binarypb:com.mdhameeali.wiskey")
    manifest_content = manifest_content.replace(f"com.google.android.gms.phenotype.registration.xml:{old_pkg}", "com.google.android.gms.phenotype.registration.xml:com.mdhameeali.wiskey")
```

### Verified Authority Namespace:
- `com.mdhameeali.wiskey.clipboard_content`
- `com.mdhameeali.wiskey.inputactionprovider`
- `com.mdhameeali.wiskey.swissarmyknifefileprovider`
- `com.mdhameeali.wiskey.fileprovider`
- `com.mdhameeali.wiskey.tracing`
- `com.mdhameeali.wiskey.wdb`
- `com.mdhameeali.wiskey.mlkitinitprovider`
- `com.mdhameeali.wiskey.androidx-startup`
- `com.mdhameeali.wiskey.gboard_patches`

---

## 5. Input Method Service Registration

Both keyboards register independent InputMethod services:
- **PixelBoard IME Component:** `com.akshaykadam.pixelboard/com.android.inputmethod.latin.LatinIME`
- **Wiskey IME Component:** `com.mdhameeali.wiskey/com.android.inputmethod.latin.LatinIME`

When the user navigates to **Settings → System → Keyboard & Input Method**:
- **PixelBoard** is listed with its own toggle switch.
- **Wiskey** is listed with its own toggle switch.
- Activating Wiskey prompts the standard Android system IME security dialog ("Wiskey may be able to collect all the text you type...").
- Users can switch between PixelBoard, Wiskey, or stock Gboard dynamically via the keyboard switcher on the navigation bar.
