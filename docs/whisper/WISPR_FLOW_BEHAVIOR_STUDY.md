# WISKEY — WHISPER: Wispr Flow Android Behavior Study & Clean-Room Model

**Date:** 2026-11-21  
**Investigation Mode:** Clean-Room User-Facing Behavior Study (Craft Anything)  
**Reference Target:** Wispr Flow Android Interaction Model  
**Implementation Target:** Wiskey Whisper Floating Bubble  

---

## 1. Executive Summary & Clean-Room Boundaries

In accordance with strict clean-room software engineering standards:
- Wispr Flow is examined **exclusively through its public, observable interaction model, product documentation, and documented user experience on Android**.
- **Zero proprietary assets, source code, internal endpoints, or proprietary models are extracted or reused.**
- The interaction pattern is reproduced cleanly using Wiskey's own modular architecture and the user's licensed Google Gemini Rambler runtime.

---

## 2. Deterministic Interaction State Machine

The Whisper floating bubble implements a deterministic finite state machine (FSM) mirroring the proven Wispr Flow interaction loop:

```mermaid
stateDiagram-v2
    [*] --> IDLE
    IDLE --> LISTENING: Tap Bubble (Hands-Free) OR KeyDown (Push-to-Talk)
    LISTENING --> PROCESSING: Tap Stop/Done OR KeyUp (Bounded Buffer Finalized)
    LISTENING --> CANCELLED: Tap X / Cut / Escape
    PROCESSING --> REVIEW: Transcript Ready from Gemini Rambler
    PROCESSING --> ERROR: Recognition Failure / Timeout
    PROCESSING --> CANCELLED: User Cancels Session
    REVIEW --> IDLE: Tap Yes / Insert (Inject Text Once) OR Mouse Right-Click
    REVIEW --> CANCELLED: Tap Cut (Discard) OR Mouse Left-Click on Cut
    ERROR --> IDLE: Toast Notification & Return
    CANCELLED --> IDLE: Session Token Invalidated & Memory Cleared
```

### 2.1 State Definitions
1. **`IDLE`:**
   - The bubble rests against the screen edge with configured opacity, size, and shape.
   - Shows the clean Wiskey waveform icon.
   - Passive; consumes zero microphone audio or CPU.
2. **`LISTENING`:**
   - Audio recording is active via `AudioRecord`.
   - Live visual audio equalizer/waveform animates in real time reflecting mic input amplitude.
   - Small, non-intrusive status: `Listening…`.
   - **Speech Pauses:** Normal pauses between sentences do NOT trigger premature auto-submission.
3. **`PROCESSING`:**
   - Microphone hardware is released immediately.
   - Audio buffer is finalized and dispatched to genuine Gemini Rambler.
   - Visual indicator: gentle pulsating waveform with `Processing…` status.
4. **`REVIEW`:**
   - Rambler returns the finalized transcript text.
   - A compact, non-blocking Review card presents the text alongside two clear affordances:
     - **Yes / Insert:** Commits the transcript once to the active input field.
     - **Cut:** Discards the transcript and clears state.
   - Physical mouse: right-click confirms insertion; left-click on Cut discards.
5. **`CANCELLED`:**
   - Discards all active buffers, drops pending Rambler callbacks via atomic session token checking, and leaves the target text field untouched.

---

## 3. Silent Dictation Contract

Wispr Flow operates unobtrusively in professional environments. Wiskey Whisper enforces a strict **Zero-Sound Policy**:
- ❌ No audio tone on recording start.
- ❌ No audio tone on speech detection.
- ❌ No audio chime on recording stop.
- ❌ No sound on transcription completion.
- ❌ No sound on text insertion.
- ❌ No synthetic speech or voice confirmation.
- The Whisper settings omit sound controls entirely: the feature is silent by architecture.

---

## 4. Contextual Visibility & Lifecycle Management

The floating bubble does not linger as an obnoxious always-on widget across unrelated applications.

### 4.1 Activation Invariants
The bubble appears **if and only if**:
1. Whisper Master Switch is **ON**.
2. Overlay (`SYSTEM_ALERT_WINDOW`) and Microphone (`RECORD_AUDIO`) permissions are granted.
3. An editable text field (`EditText`, WebView input, Terminal prompt) currently holds focus.
4. An on-screen input method session (Wiskey keyboard) is active/visible.

### 4.2 Deactivation Invariants
The bubble disappears immediately when:
1. The keyboard is dismissed/hidden.
2. The user navigates away or editable field focus is lost.
3. The focused input is identified as a protected field:
   - Password fields (`TYPE_TEXT_VARIATION_PASSWORD`, `TYPE_TEXT_VARIATION_WEB_PASSWORD`).
   - PIN / Numeric secret fields (`TYPE_NUMBER_VARIATION_PASSWORD`).
   - Credit card or sensitive banking input fields.
4. Whisper Master Switch is turned **OFF**.

---

## 5. Behavior Observation Matrix

| Feature / Behavior | Status | Observed Reference Behavior | Wiskey Implementation Strategy |
|---|---|---|---|
| **Tap-to-Dictate** | Observed | Tap idle bubble -> hands-free recording until Stop tapped | Single tap starts `WhisperAudioSession`, Stop commits |
| **Push-to-Talk** | Observed | Long press bubble -> record while held -> release submits | MotionEvent down/up thresholding with bounded buffer |
| **Silence / Sounds** | Observed | Zero feedback beeps or tones | Fully silent; visual waveform provides only feedback |
| **Review Card** | Observed | Transcript displayed before injection; user can Insert or Cut | `State.REVIEW` overlay with explicit Yes and Cut |
| **Focus Loss Safety** | Observed | If focus changes during speech, text is not blindly injected | Session generation token checked prior to insertion |
| **Clipboard Recovery** | Observed | When injection fails, transcript is copied to clipboard with toast | Tier 3 Clipboard fallback with Copy/Paste action |
| **Password Exclusion** | Observed | Bubble suppresses in password and security fields | `VoiceAccessibilityService` checks `isPassword` and inputType |
| **Mouse Right-Click** | Observed | Mouse right-click commits active review | Mouse button secondary (`BUTTON_SECONDARY`) confirms Yes |
| **Terminal / TUI Support** | Not observed (in Wispr Flow) | Standard Android Accessibility only; TUIs often fail | Wiskey custom Tier 4 Terminal Adapter with bracketed paste |
| **Cloud Dependency** | Observed (in Wispr Flow) | Proprietary cloud speech servers | Wiskey uses local genuine on-device Gemini Rambler |
