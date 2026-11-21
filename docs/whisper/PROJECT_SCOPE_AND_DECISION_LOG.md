# WISKEY — WHISPER: Project Scope and Decision Log

**Date:** 2026-11-21  
**Project:** Wiskey Keyboard & Whisper Voice Dictation  
**Application ID:** `com.mdhameeali.wiskey`  
**Target Hardware:** OnePlus 10R 5G (`CPH2423`), Android 15 (OxygenOS 15, Kernel 5.10.246-android12-9-o-gc93feb87e5ad-aarch64)  
**Product Owner Contract:** Single Existing App · Preserved Gboard/PixelBoard Keyboard · Genuine Gemini Rambler Backend · Whisper Floating Bubble · Broad Multimodal & TUI Text Injection · Signed APK Strictly < 100,000,000 Bytes  

---

## 1. Product Owner Final Decisions & Invariants

This document establishes the definitive, binding scope of the Wiskey project, superseding all prior experimental notes, obsolete multi-tab dashboards, and unmerged proposals.

### 1.1 Non-Negotiable Directives
1. **Single Application Identity:**
   - Package name remains strictly `com.mdhameeali.wiskey`.
   - No secondary helper app, companion APK, or dual-package configuration.
2. **Keyboard Preservation:**
   - The upstream Gboard/PixelBoard keyboard fork is fully preserved.
   - All standard typing, autocorrect, glide typing, emoji/sticker palettes, clipboard history, multilingual dictionaries, and layout settings remain intact.
   - The existing **Voice Typing** keyboard settings (Standard vs. Gemini Rambler) remain fully intact and independent.
3. **One New Feature — Whisper:**
   - The only new product capability is **Whisper**: a silent, Wispr-Flow-style floating voice-to-text bubble.
   - Whisper is NOT a dashboard, NOT a separate screen hierarchy, and NOT an overlay hub.
   - The obsolete `[ WIS | KEY ]` multi-tab dashboard concept has been completely removed.
4. **Backend Engine Isolation:**
   - Whisper is powered **exclusively** by the genuine Google Gemini Rambler runtime (`Lffh;->j()` bytecode entrypoint).
   - Whisper's engine selection is completely decoupled from the keyboard's voice typing preference:
     - When Keyboard Voice Typing = Standard: Keyboard uses Standard, Whisper uses Gemini Rambler.
     - When Keyboard Voice Typing = Rambler: Keyboard uses Rambler, Whisper uses Gemini Rambler.
   - No mock transcription, no Android SpeechRecognizer, no Cactus, no TinyBird, and no network fallback.
5. **Universal & TUI Text Injection:**
   - Modular 4-tier text injection: Tier 1 IME `InputConnection`, Tier 2 Accessibility focus insertion, Tier 3 Clipboard recovery, Tier 4 Terminal/TUI emulator adapter.
   - Rigorously tested in Termux, Ubuntu 24.04 PRoot, Bash, Zsh, tmux, Vim/Neovim, Nano, OpenCode TUI, Python REPL, and Node.js REPL.
   - Strict safety: **Zero automatic Enter/Return execution**. Dictated text is never automatically executed as a command.
6. **Hard APK Size Gate:**
   - Final signed, distributable release APK must be strictly `< 100,000,000 bytes` (decimal 100 MB).
   - Preferred target: `≤ 95,000,000 bytes`.
   - Must not remove keyboard features, language support, or the Rambler runtime to achieve this target.

---

## 2. Settings Architecture Specification

Whisper appears as a single, clean settings entry inside Wiskey Settings, positioned logically adjacent to Voice Typing:

```
Wiskey Settings
  ├── Languages
  ├── Preferences
  ├── Theme
  ├── Text correction
  ├── Glide typing
  ├── Voice typing (Standard / Gemini Rambler selector)
  ├── Whisper ────► Dedicated Whisper Page (Exact 5 Controls)
  ├── Clipboard
  └── Dictionary
```

### 2.1 Whisper Settings Page Hierarchy
The Whisper feature page contains **only** the following native controls, with zero color pickers, gradients, theme choosers, or sound switches:

1. **Bubble Master Switch (ON/OFF):**
   - Enables or disables the floating bubble lifecycle coordinator.
   - OFF: cleanly releases audio resources, hides bubble, and cancels any active recognition.
   - ON: arms the service to display when an editable text field is focused and keyboard is active.
2. **Opacity Slider (25% – 100%):**
   - Continuous drag slider dynamically altering the bubble window alpha in real time.
3. **Size Slider (40dp – 72dp):**
   - Continuous drag slider resizing both the bubble view and its touch hit box.
4. **Shape Slider (Square to Round):**
   - Continuous drag slider smoothly interpolating the corner radius from a sharp squircle/rectangle (0.1) to a full circle (1.0).
5. **Physical Keyboard Toggle (ON/OFF):**
   - Default: OFF (does not intercept external keyboard events).
   - When toggled ON: reveals a collapsed dropdown arrow.
   - Tapping the arrow expands the menu containing verified device shortcuts:
     - `F8`
     - `F9`
     - `F10`
     - `Ctrl + Space`
     - `Alt + Space`
     - `Custom` (opens a key capture dialog to detect physical key codes and modifiers).

---

## 3. Decision History & Status Matrix

| ID | Decision Item | Old Proposal | Final Decision | Status |
|---|---|---|---|---|
| DEC-01 | Settings UI Layout | Multi-tab `[ WIS \| KEY ]` dashboard | Single "Whisper" settings row in Gboard settings | Enforced |
| DEC-02 | Voice Engine | Fallback to Android SpeechRecognizer | Exclusively Gemini Rambler runtime | Enforced |
| DEC-03 | Audio Feedback | Start/stop/success beeps | 100% silent by design; zero feedback tones | Enforced |
| DEC-04 | Review & Insertion | Direct blind insertion | State.REVIEW card with Yes (Commit) and Cut (Discard) | Enforced |
| DEC-05 | Hardware Mouse | Left-click anywhere | Right-click commits review; left-click on Cut discards | Enforced |
| DEC-06 | TUI Safety | Direct keystroke simulation | Cursor-aware IME, bracketed paste check, zero auto-enter | Enforced |
| DEC-07 | APK Size Gate | 127 MB uncompressed universal APK | < 100 MB via compressed native libs (`extractNativeLibs=true`) | In Progress |
