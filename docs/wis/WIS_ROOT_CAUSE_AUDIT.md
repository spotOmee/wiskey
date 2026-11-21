# WISKEY — WIS BUBBLE ROOT CAUSE AUDIT & PHASE 0 INVESTIGATION

**Audit Date:** 2026-11-21  
**Build Evaluated:** Commit `6185a32` (`v1.0.0-build-31`)  
**Package Identity:** `com.mdhameeali.wiskey`  
**Target Device Environment:** OnePlus 10R 5G (`CPH2423`), Android 15 / OxygenOS 15, ARM64-v8a  
**Status:** ROOT CAUSES IDENTIFIED — CORRECTIVE PLAN FORMULATED

---

## 1. Executive Summary & Problem Reproduction

Following the release of build `v1.0.0-build-31` (`6185a32`), on-device testing revealed that the user could neither see nor activate the floating WIS voice Bubble. 

An exhaustive architectural audit of `output/Wiskey.apk`, `AndroidManifest.xml`, bytecode execution paths, and Android 15 runtime invariants was conducted. This audit proved that while the DEX classes for `WiskeyDashboardView`, `WisBubbleService`, and `WiskeyRamblerBridge` are physically present in `classes.dex`, four critical defects prevent the user from seeing and running the WIS Bubble:

1. **Launcher Activity Misrouting:** The Android launcher intent (`android.intent.action.MAIN` + `android.intent.category.LAUNCHER`) is bound exclusively to Gboard's native `LauncherActivity`, which unconditionally forwards to Gboard's internal `SettingsActivity` (`com.google.android.apps.inputmethod.latin.preference.SettingsActivity`). The actual Wiskey unified dashboard (`GboardPatchesSettingsActivity`) has `exported="true"` but zero launcher intent-filters. Tapping the Wiskey app icon on the home screen drops the user into standard Gboard settings rather than the Wiskey Dashboard.
2. **Android 15 Foreground Service Crash (`specialUse`):** `WisBubbleService` is declared with `android:foregroundServiceType="specialUse"` without the mandatory `<property android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE" .../>` tag required by Android 14+ (API 34/35). When `startForeground()` is called, Android 15 rejects the service. Because `startForegroundServiceNotification()` preceded `initOverlay()`, the exception killed the service before `WindowManager.addView()` could attach the Bubble.
3. **Missing Accessibility Metadata (`FLAG_REQUEST_FILTER_KEY_EVENTS`):** `VoiceAccessibilityService` lacks an XML metadata descriptor declaring `android:canRequestFilterKeyEvents="true"`. On Android 15, the framework silently ignores programmatic key-filtering flags unless backed by declared XML metadata.
4. **Missing Activity Resume Synchronization:** When returning from Android system settings after granting `SYSTEM_ALERT_WINDOW` or Accessibility permissions, `GboardPatchesSettingsActivity` did not propagate `onResume()` to `WiskeyDashboardView.refreshWisStatus()`, leaving switches in stale states until manual restart.

---

## 2. Package & Build Identity Verification

```text
Target APK:               output/Wiskey.apk
Staged Location:          /storage/emulated/0/Download/Wiskey_SideBySide.apk
Application ID:           com.mdhameeali.wiskey
Version Name:             18.6.3.1002251336-release-arm64-v8a (Wiskey SideBySide 1.3.5)
Version Code:             176071768
Compile SDK:              34 / 35
Signing Subject:          CN=Wiskey User, OU=Wiskey, O=MD Hamee Ali Open Source, C=US
Signing SHA-256:          5d1341c504da889fa435e076dc86175b9ca4e116e05391dbbc1a3375b4db075a
Signatures Valid:         v1 (JAR), v2 (APK), v3 (Key Scheme)
ZIP Alignment:            4-byte aligned (OK)
Native ELF Alignment:     16 KiB compliant (0x4000)
```

---

## 3. Launcher & Navigation Flow Audit

### Current Failing Navigation Topology

```mermaid
flowchart TD
    LauncherIcon["Home Screen App Icon (Wiskey)"] -->|Taps Icon| LauncherActivity["com.google.android.libraries.inputmethod.launcher.LauncherActivity"]
    LauncherActivity -->|Hardcoded Intent| GboardSettings["com.google.android.apps.inputmethod.latin.preference.SettingsActivity"]
    GboardSettings --> UserView1["User sees Gboard Preferences:\nLanguages, Preferences, Themes, Voice Typing..."]
    UserView1 -.->|Hidden at Bottom of List| PixelboardEntry["PixelBoard / Wiskey Settings Entry"]
    PixelboardEntry -.->|Manual Tap Required| WiskeyDash["com.akshaykadam.pixelboard.extension.settings.GboardPatchesSettingsActivity\n(Hosts WiskeyDashboardView)"]
```

### Manifest Evidence
In `output/Wiskey.apk`:
```xml
<!-- Only ONE activity has category.LAUNCHER -->
<activity
    android:name="com.google.android.libraries.inputmethod.launcher.LauncherActivity"
    android:enabled="true"
    android:exported="true">
    <intent-filter>
        <action android:name="android.intent.action.MAIN" />
        <category android:name="android.intent.category.LAUNCHER" />
    </intent-filter>
</activity>

<!-- GboardPatchesSettingsActivity has NO intent-filter -->
<activity
    android:name="com.akshaykadam.pixelboard.extension.settings.GboardPatchesSettingsActivity"
    android:exported="true"
    android:theme="@style/Theme_0x7f150431" />
```

### Corrected Navigation Topology

```mermaid
flowchart TD
    LauncherIcon["Home Screen App Icon (Wiskey)"] -->|Direct Launch| WiskeyDash["com.akshaykadam.pixelboard.extension.settings.GboardPatchesSettingsActivity"]
    WiskeyDash --> Pager["WiskeyDashboardView [ WIS | KEY ]"]
    Pager -->|Left Tab Selected by Default| WIS["Page 0: WIS Voice Bubble Dashboard"]
    Pager -->|Swipe / Right Tab| KEY["Page 1: KEY Keyboard Dashboard"]
    KEY --> KeyboardSettings["Direct Access to Gboard / PixelBoard Preferences"]
```

---

## 4. Overlay Service & Android 15 Lifecycle Analysis

### Manifest FGS Invariant
On Android 14+ (API 34/35), `android:foregroundServiceType="specialUse"` requires a child `<property>` tag:
```xml
<service
    android:name="com.akshaykadam.pixelboard.extension.wiskey.bubble.WisBubbleService"
    android:enabled="true"
    android:exported="false"
    android:foregroundServiceType="specialUse">
    <property
        android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE"
        android:value="Floating voice dictation bubble for accessibility and multimodal text input" />
</service>
```

### Initialization Order in `WisBubbleService.java`
Currently in `WisBubbleService.onCreate()`:
```java
super.onCreate();
isRunning = true;
startForegroundServiceNotification(); // Throws on Android 15 if property is missing!
initOverlay();                        // Never reached on crash!
```
**Fix:**
1. Inject the required `<property>` tag into the manifest.
2. Invert or isolate initialization: execute `initOverlay()` with strict exception boundaries, and invoke `startForegroundServiceNotification()` wrapped in a safety catch block so that notification/FGS policy edge cases never abort `WindowManager.addView()`.

---

## 5. Accessibility Service Hardware Key Filtering Audit

### Missing XML Metadata
In `wiskey_patcher/builder.py`, `VoiceAccessibilityService` is declared as:
```xml
<service android:name="com.akshaykadam.pixelboard.extension.wiskey.accessibility.VoiceAccessibilityService"
         android:permission="android.permission.BIND_ACCESSIBILITY_SERVICE"
         android:label="Wiskey Voice Service"
         android:exported="true">
    <intent-filter>
        <action android:name="android.accessibilityservice.AccessibilityService" />
    </intent-filter>
</service>
```
Without `<meta-data android:name="android.accessibilityservice" android:resource="@xml/wiskey_accessibility_service_config" />`, the Android 15 AccessibilityManager rejects `FLAG_REQUEST_FILTER_KEY_EVENTS` requests at runtime.

### Required Accessibility Configuration XML
```xml
<accessibility-service xmlns:android="http://schemas.android.com/apk/res/android"
    android:description="@string/wiskey_accessibility_description"
    android:accessibilityEventTypes="typeWindowStateChanged|typeWindowsChanged|typeViewFocused"
    android:accessibilityFeedbackType="feedbackGeneric"
    android:notificationTimeout="100"
    android:accessibilityFlags="flagDefault|flagRetrieveInteractiveWindows|flagIncludeNotImportantViews|flagReportViewIds|flagRequestFilterKeyEvents"
    android:canRetrieveWindowContent="true"
    android:canRequestFilterKeyEvents="true" />
```

---

## 6. Minimal Corrective Plan

1. **Manifest Launcher Redirection:**
   - Add `<intent-filter>` with `android.intent.action.MAIN` and `android.intent.category.LAUNCHER` to `GboardPatchesSettingsActivity`.
   - Remove `android.intent.category.LAUNCHER` from `LauncherActivity` to prevent duplicate launcher icons.
2. **Android 15 Foreground Service Stabilization:**
   - Inject `android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE` under `WisBubbleService`.
   - Make `initOverlay()` resilient and independent of foreground notification delivery.
3. **Accessibility XML Config Injection:**
   - Package `res/xml/wiskey_accessibility_service_config.xml` declaring `canRequestFilterKeyEvents="true"`.
   - Add `<meta-data android:name="android.accessibilityservice" ...>` to `VoiceAccessibilityService`.
4. **Lifecycle & Permission Resume Coordination:**
   - Connect `GboardPatchesSettingsActivity.onResume()` to `WiskeyDashboardView.refreshWisStatus()` so toggles update immediately after granting permissions.
5. **KEY Preservation:**
   - Verify all 29 acceptance tests remain green and KEY settings remain 100% functional.
