# WISKEY — Phase W0: Baseline Audit & Source-of-Truth Architectural Mapping

> **Document:** `docs/wis/WIS_BASELINE_AUDIT.md`  
> **Phase:** W0 (Read-Only Baseline Audit)  
> **Status:** GATE PASSED  
> **Target Device Architecture:** OnePlus 10R 5G (`CPH2423`), MediaTek Dimensity 8100-MAX, Android 15 (API 35), 4 KiB Linux page size, ARM64-v8a  
> **Application Package ID:** `com.mdhameeali.wiskey` (Side-by-side with `com.akshaykadam.pixelboard`)

---

## 1. Executive Summary & Verification Baseline

Before applying any modifications, an exhaustive read-only inspection was executed against the repository, build pipeline, APK artifacts, and cryptographic signatures. The core keyboard (**KEY**) is fully functional, properly signed, and coexists alongside PixelBoard without package identity or provider authority collisions.

### 1.1 Git Status & Checkpoint
- **Base Commit:** `7e1eaac` (`ci: remove invalid --clobber flag from gh release create`)
- **Recoverable Checkpoint Branch:** `checkpoint-pre-wis-20261121`
- **Active Feature Branch:** `feature-wis-implementation`
- **Working Tree State:** Clean, verified zero untracked artifacts.

### 1.2 Baseline Production APK Metrics
- **Artifact Path:** `output/Wiskey.apk` and `/storage/emulated/0/Download/Wiskey_SideBySide.apk`
- **File Size:** `127,609,902 bytes` (121.70 MB)
- **SHA-256 Hash:** `5288dbfdb03019dde06bb8fb5a8709ac2d06128c0b580aa657f8275ff10c9cee`
- **SHA-1 Hash:** `86ded7563bdb0d61ebd323af4eb4e9468724b9f8`
- **Package Name:** `com.mdhameeali.wiskey`
- **Version Code:** `176071768`
- **Version Name:** `18.6.3.1002251336-release-arm64-v8a`
- **Target SDK / Min SDK:** `targetSdkVersion="34"`, `minSdkVersion="29"`
- **Cryptographic Signatures:** Schemes v1, v2, v3 valid (`CN=Wiskey User, OU=Wiskey, O=MD Hamee Ali Open Source, C=US`).
- **Acceptance Suite:** 18/18 tests in `test/PatcherAcceptanceTest.py` passed in 26.08s.

---

## 2. Skill & Tool Capabilities Audit

Pursuant to Section 1 & Section 10 of the implementation prompt:
1. **/my_agent_skills (`my-agent-skill`):**
   - Active catalog located at `/home/my-agent-skills/skills_index.json`.
   - Verified 5-mode ephemeral skill router capable of discovering, ranking, and ephemerally loading Android/Kotlin/architecture skills into `/tmp` without storage bloat.
2. **/rea (Reverse Engineer Anything):**
   - Lazy-loaded MCP server with 105 binary inspection primitives (`read_bytes`, `inspect_macho`, `disassemble`, `dexdump`, `rizin`, `frida`, `gdb`).
   - Utilized for non-invasive DEX bytecode inspection of `Lffh;`, `Lmql;`, and `AgenticDictationExtension`.
3. **/craft_anything:**
   - Active MCP server for tracking durable briefs, hypotheses, and evidence findings.
   - Preserved as supplementary evidence store.

---

## 3. Structural Root-Cause Analysis: Why the Left WIS Dashboard is Incomplete

The user-facing settings environment in Wiskey is hosted in `GboardPatchesSettingsActivity.java`, which embeds `WiskeyDashboardView.java` wrapping KEY settings:

```
[ GboardPatchesSettingsActivity ]
           │
           ▼
  [ WiskeyDashboardView (FrameLayout) ]
           │
           ├─► [ Top Segmented Switcher: [ WIS | KEY ] ]
           │
           ├─► Page 0 (Left):  wisScrollView (buildWisDashboard())
           │
           └─► Page 1 (Right): keyContainer (wrapped KEY Settings ScrollView)
```

Forensic line-by-line inspection identified seven specific defects preventing WIS from operating as a complete, stable control center:

### Defect 1: Hardcoded Master Toggle Running Check
In `WiskeyDashboardView.java`:
```java
// Line 711-713:
private boolean isServiceRunning(Class<?> serviceClass) {
    return false;
}
```
**Impact:** `masterBubbleSwitch.setChecked(isServiceRunning(WisBubbleService.class))` always initializes to `false`. Whenever the user navigates into Settings, the switch appears OFF even if the floating bubble overlay is active and running on-screen. Toggling it ON triggers permission checks repeatedly or duplicates service intents.

### Defect 2: Gesture Collision in Swipe Navigation
In `WiskeyDashboardView.java`:
```java
// Lines 720-735:
if (Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy) * 1.5f) {
    isSwiping = true;
    return true; // Steals event unconditionally
}
```
**Impact:** `onInterceptTouchEvent` intercepts horizontal drag events with zero consideration for child `SeekBar` (opacity bar) or color sliders. Swiping an opacity slider or dragging a swatch triggers a page switch to KEY instead of updating the control. Furthermore, both pages must support smooth horizontal scrolling or tab selection without stealing focus or interrupting touch slop.

### Defect 3: Non-Continuous Appearance Controls
- Bubble Size was implemented as three discrete choices: Compact (44dp), Normal (52dp), and Large (64dp), violating the prompt requirement: *"Provide a continuous size control"*.
- Bubble Opacity slider lacked a human-readable percentage indicator and live overlay binder.
- Bubble Shape: Currently, shape deformation is only activated by voice recording states (`RECORDING_TAP`/`RECORDING_HOLD`), not through the intended intentional drag vector interaction.

### Defect 4: Missing Gradient Customization Mode
`WiskeyThemeManager` only stores solid bubble colors (`DEFAULT_BUBBLE_COLOR = 0xFF141414`). The required optional gradient capability (gradient enable switch, start/end color, and angle/orientation) was omitted from the theme manager and renderer.

### Defect 5: Missing Physical Keyboard Mode & Voice Shortcuts
`WiskeyDashboardView.java` contains zero physical keyboard controls:
- No Physical Keyboard master toggle.
- No latched modifier strip (`Ctrl`, `Alt`, `Win/Meta`, `Space`, `Caps Lock`, `Custom`, `Reset`).
- No configurable voice shortcut mapping (Toggle Dictation, Push-to-Talk, Submit/Done, Cancel).
- Tablet users with hardware keyboards are forced to touch the screen.

### Defect 6: Accessibility Service Key Filtering Unconfigured
In `VoiceAccessibilityService.java`:
- `AccessibilityServiceInfo.flags` only includes `FLAG_RETRIEVE_INTERACTIVE_WINDOWS`, `FLAG_INCLUDE_NOT_IMPORTANT_VIEWS`, and `FLAG_REPORT_VIEW_IDS`.
- `FLAG_REQUEST_FILTER_KEY_EVENTS` is missing.
- `onKeyEvent(KeyEvent event)` is not implemented.
- Consequently, global hardware key capture for tablet dictation is unavailable.

### Defect 7: Incomplete Permission & Readiness State Feedback
The WIS card only tested `Settings.canDrawOverlays(activity)` upon toggling. It failed to display live readiness states for:
- Overlay (`SYSTEM_ALERT_WINDOW`)
- Accessibility Focus / Injection (`VoiceAccessibilityService`)
- Microphone Contextual Grant (`RECORD_AUDIO`)
- Battery Optimization Exemption (optional system recommendation).

---

## 4. Architectural Source Mapping

### 4.1 Component Inventory & Current File Locations

| Logical Role | Source Class | Primary File Location | Build Mechanism |
| :--- | :--- | :--- | :--- |
| **Settings Dashboard** | `WiskeyDashboardView` | `pixelboard-patches/extensions/.../wiskey/ui/WiskeyDashboardView.java` | Compiled by `javac` + `d8` into `PixelBoard.mpp` |
| **Overlay Service** | `WisBubbleService` | `pixelboard-patches/extensions/.../wiskey/bubble/WisBubbleService.java` | Declared in manifest via `wiskey_patcher/builder.py` |
| **Overlay View** | `WisBubbleView` | `pixelboard-patches/extensions/.../wiskey/bubble/WisBubbleView.java` | Custom View with touch state machine & canvas draw |
| **Theme & Preferences** | `WiskeyThemeManager` | `pixelboard-patches/extensions/.../wiskey/theme/WiskeyThemeManager.java` | Default SharedPreferences store |
| **Voice Coordinator** | `WiskeyRamblerBridge` | `pixelboard-patches/extensions/.../wiskey/rambler/WiskeyRamblerBridge.java` | In-process singleton (`getInstance()`) |
| **Rambler Runtime** | `GboardRamblerDictationRuntime` | `pixelboard-patches/extensions/.../rambler/GboardRamblerDictationRuntime.java` | Hooked via Smali `Lffh;->j()` in base APK |
| **Accessibility / Fallback** | `VoiceAccessibilityService` | `pixelboard-patches/extensions/.../wiskey/accessibility/VoiceAccessibilityService.java` | `AccessibilityService` subclass |
| **Terminal Adapters** | `TermuxAdapter`, etc. | `pixelboard-patches/extensions/.../wiskey/terminal/*` | `WiskeyTerminalAdapterRegistry` |

### 4.2 Preference Key Canon (Unified Data Store)

All WIS and KEY settings reside in standard Android `PreferenceManager.getDefaultSharedPreferences(context)`:
- `wiskey_bubble_enabled` (boolean): Master overlay switch state.
- `wiskey_bubble_size_dp` (float): Bubble diameter in dp (40dp to 80dp).
- `wiskey_bubble_opacity` (float): Bubble alpha (0.25f to 1.00f).
- `wiskey_bubble_color` (int ARGB): Primary bubble surface color.
- `wiskey_bubble_gradient_enabled` (boolean): Optional gradient toggle.
- `wiskey_bubble_gradient_end_color` (int ARGB): Secondary gradient color.
- `wiskey_bubble_gradient_angle` (int): Gradient angle (0, 45, 90, 135, etc.).
- `wiskey_shrink_idle` (boolean): Morph to compact circle when idle.
- `wiskey_haptics` (boolean): Haptic feedback enabled.
- `wiskey_terminal_safe_mode` (boolean): Strips trailing newlines; applies bracketed paste.
- `wiskey_physical_keyboard_enabled` (boolean): Physical keyboard shortcut listener.
- `wiskey_shortcut_toggle_key` (int): Keycode for Toggle Dictation (Default: `KEYCODE_SPACE` with `META_ALT_ON`).
- `wiskey_shortcut_ptt_key` (int): Keycode for Push-to-Talk (Default: `KEYCODE_SEARCH` or `KEYCODE_VOICE_ASSIST`).
- `wiskey_shortcut_submit_key` (int): Keycode for Submit/Done (Default: `KEYCODE_ENTER`).
- `wiskey_shortcut_cancel_key` (int): Keycode for Cancel (Default: `KEYCODE_ESCAPE`).

### 4.3 Policy Isolation Guarantee: KEY vs WIS
- **KEY Policy:** Controlled by stock Gboard preference `enable_jetson` (Standard vs Rambler). Wiskey preserves the user's exact selection.
- **WIS Policy:** Always uses Gemini Rambler. `WiskeyRamblerBridge` communicates directly with `GboardRamblerDictationRuntime` and overrides `shouldEnableAgenticDictation()` while a WIS session is active. KEY's saved preference `enable_jetson` is **never modified or overwritten**.

---

## 5. Phase W0 Gate Check & Progression Plan

- [x] Read-only audit completed across repository, build scripts, and classes.
- [x] Baseline APK hash verified: `5288dbfdb03019dde06bb8fb5a8709ac2d06128c0b580aa657f8275ff10c9cee`.
- [x] Key and Wiskey side-by-side package identity (`com.mdhameeali.wiskey`) confirmed intact.
- [x] Root causes of missing WIS dashboard behaviors categorized into 7 actionable defects.
- [x] Architecture map and single-source-of-truth preference model formulated.

**GATE 0 STATUS: APPROVED (PROCEED TO PHASE W1)**
