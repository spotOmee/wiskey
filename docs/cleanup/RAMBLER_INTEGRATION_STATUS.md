# Wiskey Gemini Rambler Integration Status (Phase E)

**Date:** 2026-11-20  
**Project:** Wiskey  
**Developer Identity:** MD Hamee Ali  
**Speech Engine:** Google Gemini Rambler (PixelBoard / Gboard 18.6.3 Base)  

---

## 1. Architectural Philosophy: The Single Voice Engine Rule

Wiskey enforces an inviolable architectural rule:
> **Google Gemini Rambler is the sole voice backend for WIS.**  
> WIS must **not** replace Rambler with Whisper, Android `SpeechRecognizer`, a generic dictation API, an LLM transcription endpoint, or a second competing speech engine.

The floating WIS bubble is an intuitive controller and non-intrusive entry point. Speech recognition, natural-language cleanup, contextual punctuation, capitalization, correction handling, and native voice command interpretation are performed by the in-process Gemini Rambler engine.

---

## 2. Rambler Session Lifecycle

The `WiskeyRamblerBridge` orchestrates the speech session across four defined states:

```
                  ┌───────────────────────────────────────────────┐
                  │                 IDLE (State 0)                │
                  │  Compact 44-64dp circle on display edge       │
                  └──────┬────────────────────────────────┬───────┘
                         │                                │
            Tap Gesture  │                                │  Hold Gesture (≥250ms)
                         ▼                                ▼
         ┌───────────────────────────────┐┌───────────────────────────────┐
         │     RECORDING_TAP (State 1)   ││    RECORDING_HOLD (State 2)   │
         │  Expanded 216x56dp modal pill ││  Pulsing waveform feedback   │
         │  [ ✕ Cancel | Wave | ✓ Done ] ││  Active push-to-talk stream  │
         └───────────────┬───────────────┘└───────────────┬───────────────┘
                         │                                │
        Tap Done/Cancel  │                                │  Touch Release
                         └───────────────┬────────────────┘
                                         ▼
                         ┌───────────────────────────────┐
                         │      PROCESSING (State 3)     │
                         │  Rambler NLP parsing & format │
                         └───────────────┬───────────────┘
                                         ▼
                         ┌───────────────────────────────┐
                         │   TEXT DISPATCH & TERMINAL    │
                         │   Direct InputConnection or   │
                         │   Bracketed Paste Injection   │
                         └───────────────────────────────┘
```

---

## 3. Terminal Compatibility & Dispatch Safeguards

When dictating into shell, TUI, or REPL environments (Termux, Ubuntu PRoot, AndroidIDE, OpenCode, Neovim, tmux, Python REPL), raw keyboard dictation can inadvertently trigger commands. Wiskey implements two essential safety layers:

1. **No Auto-Enter Safety Mode:**
   - Any trailing carriage returns (`\r`) or line feeds (`\n`) emitted by the speech recognizer are stripped before dispatch.
   - Prevents the terminal from immediately executing dangerous commands before the user has reviewed them.
2. **Multiline Bracketed Paste Mode:**
   - If multiline code blocks or commands are dictated, the text is encapsulated between ANSI bracketed paste sequences: `\033[200~` (start bracketed paste) and `\033[201~` (end bracketed paste).
   - Allows terminals to accept multiline content as a single atomic paste buffer rather than executing line-by-line.

---

## 4. Status Verification Summary

- **Gboard Rambler Runtime:** Verified present in disassembled Smali base (`com.google.android.apps.inputmethod.libs.voiceime.*`, `libgoogle_speech_jni.so`).
- **Wiskey Rambler Bridge:** Active and registered in `com.akshaykadam.pixelboard.extension.wiskey.rambler.WiskeyRamblerBridge`.
- **Silent Feedback Guarantee:** 100% silent operation enforced; sound effects disabled for all bubble touch events.
- **Haptic Detents:** Tactile haptics trigger crisp feedback on state transitions.
