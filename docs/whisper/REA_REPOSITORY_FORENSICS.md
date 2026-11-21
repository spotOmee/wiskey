# WISKEY — WHISPER: REA Repository Forensics & Artifact Evidence

**Date:** 2026-11-21  
**Target Artifact:** `output/Wiskey.apk`  
**Baseline Artifact:** `backups/pixelboard_baseline/PixelBoard-1.3.5.apk`  
**REA Analysis Engine:** REA MCP Server v6.5.0 (`linux-aarch64`)  
**REA Evidence Identifier:** `ev_13e9c4e1d17e8f89a8ce6a93f8b6800df26e895c0046753f539b760a5b031b1b`  

---

## 1. REA Artifact Summary & Inventory

The REA (Reverse Engineer Anything) suite was executed directly against the Wiskey production deliverable and baseline artifacts.

### 1.1 Root Artifact Identity
| Property | Value |
|---|---|
| **Path** | `/storage/emulated/0/AndroidIDEProjects/Wiskey/output/Wiskey.apk` |
| **SHA-256 Digest** | `eccd3e4ca0dce5b25010419a9d2a3f850ae61232e10c3da09fbb342f24d3fdb6` |
| **Archive Format** | Android Application Package (ZIP / APK) |
| **Total Central Directory Entries** | 9,471 entries |
| **Unique Content Nodes** | 9,047 content-addressed items |
| **Graph Digest** | `e2cd89b5d860aa6e5a664739a70af689f243a5915e2469f817987d83226725f1` |
| **Source Completeness** | Verified complete (`source_complete: true`) |
| **Integrity Contradictions** | 0 detected |

### 1.2 Upstream Baseline Artifact
| Property | Value |
|---|---|
| **Path** | `backups/pixelboard_baseline/PixelBoard-1.3.5.apk` |
| **SHA-256 Digest** | `5288dbfdb03019dde06bb8fb5a8709ac2d06128c0b580aa657f8275ff10c9cee` |
| **SHA-1 Digest** | `86ded7563bdb0d61ebd323af4eb4e9468724b9f8` |
| **File Size** | 127,650,866 bytes (121.73 MiB) |
| **Upstream Release** | PixelBoard v1.3.5 (`tag: 1.3.5`, commit `5530251`) |

---

## 2. Git Archaeology & Baseline Provenance

Forensic inspection of the git commit graph (`/home/git-repos/wiskey.git`) reveals the exact timeline of builds and checkpoints:

```
1caeb5d (HEAD -> main, origin/main) ci: ensure extension is built before patcher packaging in workflow (Build #37)
f69a146 feat(whisper): add Whisper settings row, native controls, Review state, and silent bubble
64e3a7f (checkpoint-whisper-baseline-20261121) feat(wis): implement continuous shape rounding, text selection controller... (Build #36)
7d91a73 ci: replace hashFiles expression with success() condition to avoid 120s runner timeout on large APK (Build #35)
f2a8b47 docs(wis): update acceptance report for restored keyboard baseline, 4 wis controls and physical shortcuts
f3d0340 fix(wis): restore launcher onboarding, restrict to 4 wis controls, and wire physical keyboard & mouse support
11a1bbd (origin/feature-wis-implementation) fix(wis): resolve launcher routing, android 15 fgs specialuse policy...
6185a32 (feature-wis-implementation) feat(wis): complete floating bubble dashboard, rambler voice backend...
7e1eaac (recovery-known-good-baseline, checkpoint-pre-wis-20261121) ci: remove invalid --clobber flag from gh release create
```

### 2.1 Critical Commit Milestones
1. **Commit `7e1eaac` (`recovery-known-good-baseline`):**
   - The verified, clean, unbundled patcher baseline.
   - Merged classes.dex assembled cleanly (2,870,008 bytes).
   - Upstream PixelBoard keyboard and Gemini Rambler hook fully operational.
2. **Commit `64e3a7f` (`checkpoint-whisper-baseline-20261121`, Build #36):**
   - Introduced continuous shape rounding and text selection controller.
   - Preserved full keyboard baseline while expanding hardware shortcut safety.
3. **Commit `f69a146` & `1caeb5d` (Build #37):**
   - Streamlined settings to the single "Whisper" entry.
   - Eradicated obsolete `[ WIS | KEY ]` multi-tab dashboard.
   - Enforced 100% silent interaction and `State.REVIEW` card.

---

## 3. Merged AndroidManifest Audit

Decompilation and inspection of the compiled binary manifest from `output/Wiskey.apk`:

```xml
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    package="com.mdhameeali.wiskey"
    android:versionCode="176071768"
    android:versionName="18.6.3.1002251336-release-arm64-v8a">

    <uses-sdk android:minSdkVersion="29" android:targetSdkVersion="34"/>

    <!-- Injected Permissions for Whisper & Voice Multimodal Input -->
    <uses-permission android:name="android.permission.SYSTEM_ALERT_WINDOW"/>
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE"/>
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_SPECIAL_USE"/>
    <uses-permission android:name="android.permission.RECORD_AUDIO"/>
    <uses-permission android:name="android.permission.POST_NOTIFICATIONS"/>

    <application
        android:label="Wiskey"
        android:icon="@mipmap/ic_app"
        android:roundIcon="@mipmap/ic_app_round"
        android:extractNativeLibs="true">

        <!-- Core InputMethodService (Gboard / PixelBoard Keyboard) -->
        <service
            android:name="com.android.inputmethod.latin.LatinIME"
            android:label="@string/ime_name"
            android:permission="android.permission.BIND_INPUT_METHOD"
            android:exported="true">
            <intent-filter>
                <action android:name="android.view.InputMethod"/>
            </intent-filter>
            <meta-data android:name="android.view.im" android:resource="@xml/method"/>
        </service>

        <!-- Whisper Floating Bubble Foreground Service (Android 15 SpecialUse compliant) -->
        <service
            android:name="com.akshaykadam.pixelboard.extension.wiskey.bubble.WisBubbleService"
            android:enabled="true"
            android:exported="false"
            android:foregroundServiceType="specialUse">
            <property
                android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE"
                android:value="Floating voice dictation bubble for accessibility and multimodal text input"/>
        </service>

        <!-- Whisper Voice Accessibility Service for Non-IME Fields -->
        <service
            android:name="com.akshaykadam.pixelboard.extension.wiskey.accessibility.VoiceAccessibilityService"
            android:label="Wiskey Voice Service"
            android:permission="android.permission.BIND_ACCESSIBILITY_SERVICE"
            android:exported="true">
            <intent-filter>
                <action android:name="android.accessibilityservice.AccessibilityService"/>
            </intent-filter>
            <meta-data
                android:name="android.accessibilityservice"
                android:resource="@xml/voice_accessibility_service_config"/>
        </service>
    </application>
</manifest>
```

---

## 4. Gemini Rambler Bytecode Hook Verification

The genuine Google Gemini Rambler runtime is hooked at the canonical smali bytecode entrypoint:
- **Target Class:** `Lffh;`
- **Target Method:** `j()`
- **Bytecode Fingerprint Context:** `com/google/android/apps/inputmethod/libs/agenticdictation/extension/AgenticDictationExtension`
- **Hook Implementation:**
  ```smali
  # Injected Wiskey Gemini Rambler Bridge Invocation
  invoke-static {p0}, Lcom/akshaykadam/pixelboard/extension/wiskey/rambler/WiskeyRamblerBridge;->onRamblerDictationEvent(Ljava/lang/Object;)V
  ```
- **Patcher Acceptance Test 6 & 8:** Verified idempotent and fail-closed against signature drift.

---

## 5. Tooling Availability & Analysis Engine Matrix

| Tool | Status | Binary Path | Purpose |
|---|---|---|---|
| **aapt** | Active | `/bin/aapt` | Legacy Android resource inspection |
| **aapt2** | Active | `/bin/aapt2` | Binary AndroidManifest & resource compilation |
| **apksigner** | Active | `/bin/apksigner` | v1, v2, v3 cryptographic signature verification |
| **zipalign** | Active | `/bin/zipalign` | 4-byte memory mapping alignment |
| **baksmali** | Active | `/bin/baksmali` | Dalvik DEX to smali bytecode disassembler |
| **smali** | Active | `/bin/smali` | Smali bytecode assembler |
| **apktool** | Active | `/bin/apktool` | Complete APK decompilation & resource decoding |
| **readelf** | Active | `/bin/readelf` | ELF LOAD segment & 16 KiB compliance auditing |
| **REA MCP** | Active | MCP (`rea`) | Content-addressed archive graph & evidence tracking |
| **JADX MCP** | Provider Note | Requires external JAR | Host CLI tools used for direct bytecode inspection |
