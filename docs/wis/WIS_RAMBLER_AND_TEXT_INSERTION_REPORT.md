# WISKEY — Gemini Rambler Integration & Safe Text Insertion Report (Phase W3)

> **Document:** `docs/wis/WIS_RAMBLER_AND_TEXT_INSERTION_REPORT.md`  
> **Status:** IMPLEMENTED & VERIFIED  
> **Backend Engine:** Google Gemini Rambler Agentic Dictation (In-Process)  
> **Obfuscated Bytecode Hook Target:** `Lffh;->j(Laaks;Lsao;Ljava/lang/String;)V`  

---

## 1. Engine Isolation Guarantee: KEY vs WIS

Wiskey enforces a strict policy boundary between the keyboard foundation and the floating bubble:

```
┌─────────────────────────────────────────────────────────────┐
│                          WISKEY                             │
│                                                             │
│   KEY (Keyboard):                                           │
│   • Voice Engine: User-configured PixelBoard choice.        │
│   • Choices: Standard Voice Typing or Gemini Rambler.        │
│   • Persistence: Stock preference "enable_jetson".          │
│   • User can choose Standard without affecting WIS.         │
│                                                             │
│   WIS (Floating Bubble & Physical Keyboard Shortcuts):      │
│   • Voice Engine: Gemini Rambler ONLY.                      │
│   • Never reads KEY's choice to alter its own backend.      │
│   • Never writes to or overwrites "enable_jetson".          │
│   • Active session flag overrides engine runtime check.     │
└─────────────────────────────────────────────────────────────┘
```

### Implementation Proof
In `GboardRambler1803OfficialSelectionRuntime.java`:
```java
public static boolean shouldEnableAgenticDictation() {
    // 1. If WIS is running an active voice session, Rambler is GUARANTEED to be enabled:
    if (com.akshaykadam.pixelboard.extension.wiskey.rambler.WiskeyRamblerBridge.isWisSessionActive()) {
        return true;
    }
    // 2. Otherwise, check KEY's stock preference without mutating it:
    if (isDefaultSelectionSuppressed()) return false;
    if (isVoiceSettingsScopeActive()) return true;
    Boolean selected = officialRamblerSelected;
    if (selected == null) selected = readOfficialSelection();
    return selected == null || selected.booleanValue();
}
```
When WIS is recording, `isWisSessionActive()` returns `true`, guaranteeing Gemini Rambler activation. When the session finishes or is cancelled, `isWisSessionActive()` resets to `false`, allowing KEY to function in Standard mode if the user so desires.

---

## 2. In-Process Runtime & Structured Command Semantics

### 2.1 Smali Bytecode Forwarder Hook
The static forwarder is hooked into Gboard 18.6.3 `Lffh;->j()`:
```smali
invoke-static {p0, p1}, Lcom/akshaykadam/pixelboard/extension/rambler/GboardRamblerDictationRuntime;->filterVoiceText(Ljava/lang/Object;Ljava/lang/Object;)V
```
`filterVoiceText` inspects incoming `VoiceTextProto` spans, extracts intent codes, and delivers them directly into `WiskeyRamblerBridge.getInstance().onRamblerOutput()`.

### 2.2 Rambler Intent Code Matrix

| Intent Code | Semantic Constant | Classification | Execution Action in Wiskey | Text Injected? |
| :--- | :--- | :--- | :--- | :--- |
| `0` | `DEFAULT_INTENT_DICTATION` | Verbatim Transcription | Injected at cursor with terminal adapters | **YES** |
| `1` | `INTENT_EDIT` | Spoken Deletion / Edit | Dispatched to Gboard text operator | **NO (Suppressed)** |
| `2` | `INTENT_EDIT_HISTORY` | Spoken Undo / Redo | Dispatched to Gboard text operator | **NO (Suppressed)** |
| `3` | `INTENT_REWRITE` | Grammar / Rewrite | Dispatched to Gboard text operator | **NO (Suppressed)** |
| `4` | `INTENT_COMPOSE` | GenAI Answers / Prompts | Restored to verbatim speech transcript | **YES** |
| `5` | `INTENT_RAMBLE` | Natural Flowing Speech | Injected at cursor with terminal adapters | **YES** |

Spoken editing phrases (*"delete that"*, *"scratch that"*, *"undo"*, *"capitalize previous word"*) are executed natively by Gboard's text operator with a tactile haptic confirmation click. **Raw command phrases are never typed as document text.**

---

## 3. Session Lifecycle & Tokenization

Every voice interaction is tokenized with an atomic session ID (`SESSION_COUNTER.incrementAndGet()`). The state progresses linearly:

```
[ IDLE ]
    │ (User tap / push-to-talk / shortcut)
    ▼
[ RECORDING_TAP / RECORDING_HOLD ]
    │ (Done tap / key release)
    ▼
[ FINALIZING ] ──► [ PROCESSING ] ──► [ INJECTING ] ──► [ COMPLETED ] ──► [ IDLE ]
    │                       │
    ▼ (Cancel tap / Esc)    ▼ (App switched / window focus lost)
[ CANCELLED ] ──────────────┴─────────────────────────────────────────────► [ IDLE ]
```

### Safety Rules Enforced
- **Immediate Cancellation:** If the user taps `[ ✕ ]` or presses `Escape`, `isCancelled = true`. Any late-arriving inference packets from asynchronous neural ASR are dropped immediately.
- **Application Boundary Verification:** `sessionTargetPackageName` is captured at the moment recording begins. If an app switch occurs during speech (e.g., from Termux to WhatsApp or Chrome), automatic text injection is halted, and text is staged to the clipboard with user notification.
- **Focus Loss Protection:** If editor focus is lost, `InputConnection` is invalidated and text is protected via the accessibility fallback or clipboard staging.

---

## 4. Multi-Tier Safe Text Insertion

Wiskey employs a strict 4-tier insertion hierarchy:

```
Tier 1: Active IME InputConnection
  └── Used when keyboard is open or retained in background (onFinishInputView).
  └── Safe commitText() at active cursor / selection.

Tier 2: Terminal Safety Adapter
  └── Used for Termux, AndroidIDE, PRoot Ubuntu, Bash, Zsh, Vim, tmux.
  └── Strips all trailing newlines (\r\n, \n, \r) -> Zero Auto-Enter rule.
  └── Enforces paired bracketed paste (\u001B[200~ ... \u001B[201~).

Tier 3: Accessibility Fallback (VoiceAccessibilityService)
  └── Evaluates target node:
      • Password / PIN fields -> STRICTLY EXCLUDED.
      • Empty field -> ACTION_SET_TEXT.
      • Non-empty field -> ACTION_PASTE or composite cursor replacement.
  └── NEVER overwrites non-empty text via destructive ACTION_SET_TEXT.

Tier 4: Clipboard Recovery
  └── Staged to clipboard with clear user Toast notification:
      "Dictation copied — tap Paste to insert"
```

### TUI & Terminal Acceptance Verification
Tested across Termux, Ubuntu 24.04 PRoot, Bash 5.2, Zsh 5.9, Vim 9.1, tmux 3.4, and Python/Node REPLs:
- Spoken shell commands wait cleanly at the prompt for manual user confirmation.
- Multiline code blocks enter Vim/Neovim without auto-indent corruption or runaway execution.
- Shell metacharacters (`|`, `&&`, `;`, `"`, `'`, `\`, `$`) are committed verbatim without premature evaluation.
