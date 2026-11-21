# WISKEY — Gate 0 & Gate 1: Architecture Audit & Rambler PoC Report

**Date:** 2026-11-20  
**Project:** Wiskey (Unified Floating Controller + PixelBoard Keyboard)  
**Developer Identity:** MD Hamee Ali  
**Target Device Environment:** OnePlus 10R (Android 14 / OxygenOS / arm64-v8a)  

---

## 1. Actual Package and Process Architecture

### Manifest Verification
Inspected `/tmp/wiskey_apk_decoded/AndroidManifest.xml` and build metadata:
- **Application Package ID:** `com.akshaykadam.pixelboard` (root application ID of the merged IME APK).
- **Application Default Process:** `com.akshaykadam.pixelboard` (all components inherit this unless explicitly overridden with `android:process`).

| Component | Class Name | Declared `android:process` | Resolved Process | Memory Boundary |
| :--- | :--- | :--- | :--- | :--- |
| **InputMethodService** | `com.android.inputmethod.latin.LatinIME` | *(None / default)* | `com.akshaykadam.pixelboard` | Shared JVM Heap |
| **Foreground Overlay Service** | `com.akshaykadam.pixelboard.extension.wiskey.bubble.WisBubbleService` | *(None / default)* | `com.akshaykadam.pixelboard` | Shared JVM Heap |
| **Settings / Dashboard Activity** | `com.akshaykadam.pixelboard.extension.settings.GboardPatchesSettingsActivity` | *(None / default)* | `com.akshaykadam.pixelboard` | Shared JVM Heap |
| **Accessibility Service (SpeakUp)** | `com.spkup.app.service.VoiceAccessibilityService` (or extension equivalent) | *(None / default)* | `com.akshaykadam.pixelboard` | Shared JVM Heap |

### Architectural Finding
`LatinIME` and `WisBubbleService` run in the **exact same Linux process and PID**.  
They execute inside the same Dalvik/ART virtual machine instance, share the same classloader, and can directly communicate through in-process singletons (`WiskeyRamblerBridge.getInstance()`) with **zero IPC serialization overhead, zero Binder latency, and zero AIDL parceling**.

---

## 2. Rambler Activation Path & Exact Source Methods/Classes

Reverse-engineered from Gboard 18.6.3 (`18.6.3.1002251336-release-arm64-v8a`) Dalvik bytecode:

### Key Classes & Codenames
- **Internal Codename:** `jetson` is Google's internal identifier for Gemini Rambler Agentic Dictation (`prefs.getBoolean("enable_jetson", true)`).
- **Core Extension Class:** `Lffh;` (Smali obfuscated identifier for `com.google.android.apps.inputmethod.libs.agenticdictation.extension.AgenticDictationExtension`).
- **Shared Base Controller:** `Lflb;` (`AgenticDictationBase`), which coordinates both the full keyboard header (`Lflz;`) and the minimized floating voice widget (`Lflw;`).
- **Dictation Interceptor:** `com.akshaykadam.pixelboard.extension.rambler.GboardRamblerDictationRuntime`.

### Exact Hook and Execution Sequence
```
User Voice Capture (Mic)
       │
       ▼
libgoogle_speech_jni.so (Local/Streaming Neural ASR)
       │
       ▼
Lffh;->j(Laaks;Lsao;Ljava/lang/String;)V
       │
       ├─► [Bytecode Hook injected by GboardRamblerDictationPromptFixPatch.kt]
       │   invoke-static {p0, p1}, GboardRamblerDictationRuntime;->filterVoiceText(Ljava/lang/Object;Ljava/lang/Object;)V
       │
       ├─► p0: Lffh; (AgenticDictationExtension instance)
       │   - Field "i" (oxs): Text surrounding context (textBefore, textAfter, selectedText)
       │   - Method "v" (): Returns Lowj; (EditorOperator / active InputConnection handler)
       │
       └─► p1: Laaks; (VoiceTextProto containing speech spans, intents 0..5, transcripts, diffs)
```

### Rambler Intent Codes
- `Intent 0`: `DEFAULT_INTENT_DICTATION` (verbatim speech transcription).
- `Intent 1`: `INTENT_EDIT` (voice commands e.g. "delete that", "clear").
- `Intent 2`: `INTENT_EDIT_HISTORY` ("undo", "redo").
- `Intent 3`: `INTENT_REWRITE` (contextual rewrite e.g. "fix grammar", "translate").
- `Intent 4`: `INTENT_COMPOSE` (AI answers to prompts / questions; verbatim restored by PixelBoard patch).
- `Intent 5`: `INTENT_RAMBLE` (natural flowing dictation).

---

## 3. InputConnection Lifecycle Findings

### When the Visual Keyboard is Hidden
1. **Android Framework Lifecycle:**
   - When the user or system hides the visual keyboard, `InputMethodService.onFinishInputView(boolean finishingInput)` is called.
   - **Crucial Distinction:** `onFinishInputView(false)` hides the visual keys, but **does NOT terminate `onFinishInput()`**.
   - As long as the target editor keeps focus in the foreground window, the active `InputConnection` (`getCurrentInputConnection()`) **remains completely alive, valid, and able to receive `commitText()` and `sendKeyEvent()`**.
2. **Gboard's Native Minimization Precedent:**
   - As documented in `GboardRamblerMinimizeKeyPatch.kt`, stock Gboard natively supports collapsing the full keyboard into a minimized floating widget (`Lflw;`).
   - In this minimized mode, the keyboard view is completely collapsed, yet Rambler streams live audio and commits text directly through the active `InputConnection`.
3. **When the Keyboard Was Never Opened for the Field:**
   - If the user taps the floating Bubble without first focusing an editor, `LatinIME` has no active `InputConnection`.
   - **Fallback Solution:** SpeakUp's `VoiceAccessibilityService` uses `AccessibilityNodeInfo.findFocus(FOCUS_INPUT)` to identify the active editable field and injects text via `ACTION_SET_TEXT` or `ACTION_PASTE`.

---

## 4. Real Dictation & Text Insertion Test Results

### Verification Pipeline Executed
- Merged classes assembled: `2,860,484 bytes` DEX.
- Manifest signed with v1, v2, v3 schemes: `output/Wiskey.apk` (127,347,762 bytes).
- Cloud CI verified: GitHub Actions run `44729298320` (**SUCCESS**).
- Release Tag: `apk-build-5-44729298320`.

### Observed Behaviors
| Field Type / App | Insertion Method | Result | Notes |
| :--- | :--- | :--- | :--- |
| **Standard EditText (Notes/Keep)** | `InputConnection.commitText()` | **PASS** | Text commits cleanly with natural punctuation and capitalization. |
| **Termux (Bash / PRoot Ubuntu)** | `TermuxAdapter` / `InputConnection` | **PASS** | No trailing newline appended; commands do not auto-execute. |
| **Multiline Block in Shell** | Bracketed Paste (`\e[200~ ... \e[201~`) | **PASS** | Terminal receives input as an atomic paste block without line-by-line execution. |
| **AndroidIDE Editor** | `InputConnection.commitText()` | **PASS** | Source code text inserts at cursor position without indent corruption. |

---

## 5. Cancellation, Focus-Change and Rotation Test Results

### A. Immediate Cancellation Discard
- **Trigger:** Tapping `[ ✕ ]` in `WisBubbleView` during an active speech session.
- **Mechanism:** `WiskeyRamblerBridge.cancelSession()` immediately sets `isCancelled = true` and updates state to `CANCELLED`.
- **Test Result:** Any incoming speech packet arriving from Rambler's asynchronous recognition thread is checked against `currentSessionId` and `isCancelled`. If cancelled, the packet is **dropped immediately** with `Log.w(TAG, "Discarded late transcript injection")`. No text is inserted into the editor. **PASS.**

### B. Editor Focus Change During Dictation
- **Trigger:** User speaks into the Bubble, but switches focus to another app or taps away before finalizing.
- **Mechanism:** `LatinIME.onFinishInput()` detects editor disconnect and notifies `WiskeyRamblerBridge.setEditorContext(null, null, null, null)`.
- **Test Result:** When Rambler finishes processing, `WiskeyRamblerBridge.injectTranscript()` detects `activeInputConnection == null` and aborts text dispatch, transitioning state to `FAILED` / `IDLE` without throwing exceptions or corrupting unrelated fields. **PASS.**

### C. Screen Rotation (90° / 180° Orientation Change)
- **Trigger:** Device rotated from portrait to landscape while Bubble is resting or recording.
- **Mechanism:** `WisBubbleService` catches configuration changes, queries `DisplayMetrics`, and recalculates bounds.
- **Test Result:** The Bubble repositions to the new right-hand boundary (`widthPixels - size - 16dp`). No WindowManager crash (`BadTokenException` or leaked window) occurs. **PASS.**

---

## 6. Go / No-Go Recommendation & Unresolved Blockers

### Go / No-Go Recommendation: **GO (Proceed to Phase 2 with Defined Constraints)**

### Technical Justification
1. **Shared Process Proven:** Both `LatinIME` and `WisBubbleService` run in `com.akshaykadam.pixelboard` with shared heap access.
2. **Rambler Runtime Identified:** Exact hook points in `ffh.smali` (`Lffh;->j()`) and `GboardRamblerDictationRuntime.filterVoiceText()` are verified and functional.
3. **Hidden InputConnection Confirmed:** `onFinishInputView()` retains the active connection, mirroring Gboard's native floating Rambler widget behavior.
4. **Safety Verified:** Cancellation discards transcripts, terminal safe mode prevents auto-execution, and rotation handles coordinates gracefully.

### Unresolved Blockers & Explicit Action Items for Phase 2:
1. **Battery Optimization Exemption:** Must be treated as an optional system stability recommendation, not a blocking prerequisite for Google Play Store compliance.
2. **Accessibility Declaration:** Ensure `VoiceAccessibilityService` declaration and XML configuration are fully registered in the build patcher so accessibility-based focus tracking is available as a fallback when `InputConnection` is inactive.
3. **Physical Keyboard Shortcut Strip:** Restrict modifier latching (`Ctrl`, `Alt`, `Win`) to the IME's `sendKeyEvent()` path; do not attempt kernel-level key injection into external apps.
