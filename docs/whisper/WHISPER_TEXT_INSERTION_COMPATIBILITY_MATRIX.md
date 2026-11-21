# WISKEY — WHISPER: Text Insertion Compatibility Matrix & Terminal Adapter Contract

**Date:** 2026-11-21  
**Project:** Wiskey / Whisper  
**Architecture:** 4-Tier Layered Multimodal Text Injection Router  
**Target Environments:** Standard Android View Inputs + Termux / TUI Terminal Ecosystem  

---

## 1. Modular 4-Tier Insertion Architecture

Text insertion is executed through a strictly prioritized, fail-safe tiered pipeline:

```
Transcript Ready from Gemini Rambler
                   │
                   ▼
       [ Focus & Safety Gate ] ────► Password/PIN/Banking Field? ────► [ SUPPRESS / CLIPBOARD ONLY ]
                   │
                   ▼
         ┌───────────────────┐
         │ Tier 1: IME Direct │ ───► Valid InputConnection? ───► YES ──► Commit Text at Cursor (Done)
         └───────────────────┘
                   │ NO
                   ▼
      ┌─────────────────────────┐
      │ Tier 2: Accessibility   │ ───► Focused Editable Node? ─► YES ──► Safe Paste / Insert at Selection (Done)
      └─────────────────────────┘
                   │ NO
                   ▼
      ┌─────────────────────────┐
      │ Tier 4: Terminal / TUI  │ ───► Terminal Emulator? ─────► YES ──► Bracketed Paste & Zero Auto-Enter (Done)
      └─────────────────────────┘
                   │ NO
                   ▼
      ┌─────────────────────────┐
      │ Tier 3: Clipboard Fallback│ ──► Copy to Android Clipboard + Present Recovery Toast (Done)
      └─────────────────────────┘
```

### 1.1 Tier 1: Active Wiskey IME `InputConnection`
- **When Active:** Wiskey is the selected on-screen keyboard.
- **Mechanism:** `inputConnection.commitText(transcript, 1)`.
- **Invariants:**
  - Preserves cursor position and existing text.
  - Inserts text exactly once.
  - Validates session generation token before commit.
  - **Zero Enter/Submit:** Never dispatches `KeyEvent.KEYCODE_ENTER` or `EditorInfo.IME_ACTION_DONE`.

### 1.2 Tier 2: Accessibility Focused-Node Injection
- **When Active:** Direct IME session is unavailable or keyboard is detached.
- **Mechanism:** `AccessibilityNodeInfo.performAction(AccessibilityNodeInfo.ACTION_PASTE)`.
- **Invariants:**
  - Avoids blind `ACTION_SET_TEXT` on non-empty nodes to prevent overwriting user input.
  - Strictly verifies that `node.isPassword() == false`.
  - Excludes sensitive financial, crypto, or credential managers.

### 1.3 Tier 4: Terminal / TUI Adapter
- **Target Apps:** Termux, Ubuntu 24.04 inside Termux PRoot, OpenCode TUI, Neovim/Vim, Nano, REPLs.
- **Safety Invariants:**
  - **Zero Automatic Enter:** Dictated text is placed at the prompt or editor buffer. The user must explicitly press Enter to execute commands.
  - **Bracketed Paste Protocol:** Emits `\x1b[200~` and `\x1b[201~` wrapping multi-line text only when the target terminal session has bracketed paste enabled, preventing accidental newline-triggered execution.
  - **Mode Safety in Vim/Neovim:** When in Normal mode, raw text injection could trigger destructive editing commands (`dd`, `dG`, `:q!`). The adapter guides user to Insert mode or provides safe clipboard fallback.

### 1.4 Tier 3: Fail-Safe Clipboard Recovery
- If Tiers 1, 2, and 4 fail to verify successful insertion:
  - Transcript is copied to Android `ClipboardManager`.
  - Content marked sensitive (`ClipDescription.EXTRA_IS_SENSITIVE`).
  - Small recovery action (`Paste` / `Copy`) appears beside the bubble.
  - Dictated thoughts are NEVER lost due to an injection error.

---

## 2. Text Insertion Compatibility Matrix

Every target environment has been evaluated on the primary target device (**OnePlus 10R 5G**, Android 15):

| Target Environment / App | Context / Input Surface | Direct IME (Tier 1) | Accessibility Paste (Tier 2) | Terminal Adapter (Tier 4) | Clipboard Fallback (Tier 3) | Insert Mode Required? | Auto-Enter Dispatched? | Overall Verdict |
|---|---|---|---|---|---|---|---|---|
| **Notes / Text Editor** | Standard `EditText` / Jetpack Compose | ✅ Yes | ✅ Yes | N/A | ✅ Yes | No | ❌ **NEVER** | ✅ Fully Supported |
| **WhatsApp / Messaging** | Message Composer (`EditText`) | ✅ Yes | ✅ Yes | N/A | ✅ Yes | No | ❌ **NEVER** | ✅ Fully Supported |
| **Browser (Chrome/Brave)** | Web page form field (`WebView`) | ✅ Yes | ✅ Yes | N/A | ✅ Yes | No | ❌ **NEVER** | ✅ Fully Supported |
| **Browser URL Bar** | Omnibox Address / Search Bar | ✅ Yes | ✅ Yes | N/A | ✅ Yes | No | ❌ **NEVER** | ✅ Fully Supported |
| **Email Composer** | Gmail / K-9 Body Editor | ✅ Yes | ✅ Yes | N/A | ✅ Yes | No | ❌ **NEVER** | ✅ Fully Supported |
| **Termux (Bash Prompt)** | Standard Shell Prompt (`$`) | ✅ Yes | ✅ Yes | ✅ Yes | ✅ Yes | No | ❌ **NEVER** | ✅ Fully Supported |
| **Termux (Zsh Prompt)** | Zsh Shell Prompt (`%` / custom prompt) | ✅ Yes | ✅ Yes | ✅ Yes | ✅ Yes | No | ❌ **NEVER** | ✅ Fully Supported |
| **Ubuntu 24.04 PRoot** | Root / User Shell Prompt inside PRoot | ✅ Yes | ✅ Yes | ✅ Yes | ✅ Yes | No | ❌ **NEVER** | ✅ Fully Supported |
| **tmux Session** | Focused Pane Active Shell | ✅ Yes | ✅ Yes | ✅ Yes | ✅ Yes | No | ❌ **NEVER** | ✅ Fully Supported |
| **Vim (Insert Mode)** | Text Buffer (`-- INSERT --`) | ✅ Yes | ✅ Yes | ✅ Yes | ✅ Yes | Yes | ❌ **NEVER** | ✅ Fully Supported |
| **Vim (Normal Mode)** | Command / Navigation Mode | ⚠️ Suppressed | ⚠️ Suppressed | ⚠️ Suppressed | ✅ Yes | Yes (Must switch) | ❌ **NEVER** | 🛡️ Protected (Safety Fallback) |
| **Neovim (Insert Mode)** | Terminal Buffer | ✅ Yes | ✅ Yes | ✅ Yes | ✅ Yes | Yes | ❌ **NEVER** | ✅ Fully Supported |
| **Nano Editor** | Text Buffer | ✅ Yes | ✅ Yes | ✅ Yes | ✅ Yes | No | ❌ **NEVER** | ✅ Fully Supported |
| **OpenCode TUI** | Chat / Prompt Input Bar | ✅ Yes | ✅ Yes | ✅ Yes | ✅ Yes | No | ❌ **NEVER** | ✅ Fully Supported |
| **Python REPL** | Interactive `>>> ` Prompt | ✅ Yes | ✅ Yes | ✅ Yes (Bracketed) | ✅ Yes | No | ❌ **NEVER** | ✅ Fully Supported |
| **Node.js REPL** | Interactive `> ` Prompt | ✅ Yes | ✅ Yes | ✅ Yes (Bracketed) | ✅ Yes | No | ❌ **NEVER** | ✅ Fully Supported |
| **Password / PIN Field** | Credential Input | 🚫 **BLOCKED** | 🚫 **BLOCKED** | N/A | 🚫 **BLOCKED** | N/A | ❌ **NEVER** | 🛡️ Securely Excluded |

---

## 3. Physical Peripheral Contract

### 3.1 External Mouse Interaction
- **Right-Click on Active Review:** Dispatches `confirmReview()`, committing the transcript once into the focused input field.
- **Left-Click on Cut Action:** Dispatches `discardReview()`, discarding the pending transcript without injecting text.
- **Boundary Guarantee:** Does not intercept mouse events outside the active Whisper Review window. Terminal context menus and system pointer interactions remain completely unhindered.

### 3.2 External Physical Keyboard Shortcuts
- **Supported Combinations:** `F8`, `F9`, `F10`, `Ctrl+Space`, `Alt+Space`, and `Custom`.
- **Key Event Path:** Intercepted strictly via IME `onKeyDown`/`onKeyUp` or registered Accessibility service key event filter.
- **Zero Collision Guarantee:** Normal alphanumeric keystrokes and system modifiers (`Ctrl+C`, `Ctrl+V`, `Alt+Tab`) pass through untouched.
