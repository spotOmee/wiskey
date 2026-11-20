# WISKEY — Source-of-Truth Architecture Map (Phase B)

> **Document:** Architecture Map & Component Split  
> **Status:** Phase B Complete  

---

## 1. System Architecture Diagram

```mermaid
flowchart TD
    subgraph UI ["User Interface Layer"]
        Dashboard["MainActivity / WiskeyDashboardView<br/>(Fixed [ WIS | KEY ] Selector + Horizontal Pager)"]
        WisTab["WIS Dashboard (Voice & Overlay Configuration)"]
        KeyTab["KEY Dashboard (PixelBoard Keyboard & Appearance)"]
        Dashboard --> WisTab
        Dashboard --> KeyTab
    end

    subgraph OverlayLayer ["WIS Floating Overlay (SpeakUp-Derived)"]
        BubbleController["BubbleOverlayController<br/>(WindowManager Service Lifecycle)"]
        BubbleView["WisBubbleView / BubbleOverlayContent<br/>(Touch State Machine, Idle Compact / Expanded Pill)"]
        TabletShortcuts["PhysicalKeyboardController<br/>(Tablet Hardware Shortcut Strip: Ctrl/Alt/Meta/Space)"]
        WisTab -->|Toggle / Config| BubbleController
        BubbleController --> BubbleView
        BubbleView --> TabletShortcuts
    end

    subgraph SharedCoordination ["Shared Single-App Coordination Layer"]
        PermCoord["PermissionCoordinator<br/>(Overlay, Accessibility, Battery Optimization, Mic)"]
        SessionCoord["VoiceSessionCoordinator<br/>(Unique Session IDs, Start / Done / Cancel Serialization)"]
        InsertCoord["TextInsertionCoordinator<br/>(Target Validation, Terminal Safety Adapters)"]
        BubblePrefs["BubblePreferences<br/>(Position, Size, Opacity, HSV Color, Haptics)"]
        BubbleView -->|User Gesture| SessionCoord
        BubbleController --> PermCoord
        BubbleView --> BubblePrefs
    end

    subgraph BackendRambler ["Voice Intelligence Layer"]
        RamblerBridge["RamblerBridge<br/>(In-Process Adapter to Gboard mql.B Agentic Dictation)"]
        SessionCoord -->|Arm / Start Session| RamblerBridge
        RamblerBridge -->|Stream Results & Intents| InsertCoord
    end

    subgraph IMEFoundation ["KEY Engine Layer (PixelBoard & Gboard Base)"]
        IME["LatinIME (Android InputMethodService)<br/>(Active InputConnection Owner)"]
        KeyboardViews["Gboard Keyboard Surfaces<br/>(5 Named Themes + Enter & Char Color Overrides)"]
        KbdPrefs["Keyboard Preferences<br/>(Clipboard 24h, Glide, Suggestions, AI Writing Tools)"]
        InsertCoord -->|Commit Text| IME
        KeyTab --> KeyboardViews
        KeyTab --> KbdPrefs
    end
```

---

## 2. Component Responsibility Split

### A. WIS (Floating Voice System)
1. **BubbleOverlayController (`WisBubbleService`):**
   - Manages WindowManager overlay lifecycle (`TYPE_APPLICATION_OVERLAY`).
   - Ensures zero duplicate windows across app recreation and process death.
   - Arms `RamblerBridge` on overlay start.
2. **WisBubbleView (`BubbleTouchStateMachine`):**
   - Implements SpeakUp's 4-state touch machine (`COMPACT_IDLE`, `HOLD_RECORDING`, `TAP_MODAL`, `PROCESSING`).
   - Drag displacement threshold (> 20dp) cancels tap/hold and updates screen coordinates.
   - Tap (< 250ms) expands to Pill Modal `[ ✕ | Waveform | ✓ ]`.
   - Hold (>= 250ms) push-to-talk records audio, committing on finger release.
   - Guaranteed 100% silent operation: audio effects completely disabled.
3. **PhysicalKeyboardController (Tablet Users):**
   - Provides software-latched modifier key strip (`Ctrl`, `Alt`, `Win/Meta`, `Space`, `Caps Lock`, `Custom`).
   - Integrates with active IME's hardware key dispatching.

### B. KEY (PixelBoard Keyboard Foundation)
1. **LatinIME (`InputMethodService`):**
   - Sole owner of active `InputConnection` when keyboard is active.
   - Manages composing text, text deletion, glide typing, and cursor movements.
2. **Keyboard Customization & Themes:**
   - 5 Named Wiskey themes: **Black**, **Default Black**, **White**, **Black-White**, **OLED Black**.
   - 2 Dedicated HSV Color Controls:
     - **Enter Key Color:** overrides Enter action key background.
     - **Character Color:** overrides QWERTY keycap legend text color.
3. **PixelBoard Feature Set:**
   - AI Writing Tools, 24-hour clipboard history, glide cursor control, smart suggestions, and offline speech guard.

### C. Shared Single-App Services
1. **VoiceSessionCoordinator:**
   - Issues monotonic session IDs (`session_uuid`).
   - Enforces single active session rule; ignores delayed/late callbacks from cancelled sessions.
2. **RamblerBridge:**
   - In-process native bridge to Gboard 18.6.3 `mql.B(Context)`.
   - Preserves Rambler intent metadata, auto-punctuation, and natural dictation edits.
3. **TextInsertionCoordinator & Terminal Adapters:**
   - Validates target editor window before committing.
   - **TermuxAdapter & PRoot:** Strips trailing `\r`/`\n` ("No Auto-Enter" rule) and applies bracketed paste mode (`\e[200~...\e[201~`).
   - **AndroidIdeAdapter:** Handles code editor and internal terminal input.
   - **Fallback Adapter:** Preserves text for recovery when editor focus is lost.
4. **PermissionCoordinator:**
   - Sequential 3-step setup: Overlay -> Accessibility -> Battery Optimization.
   - Runtime microphone permission check prior to recording.
5. **BubblePreferences:**
   - Encapsulates `SharedPreferences` persistence for size, opacity, HSV colors, haptics, and normalized screen coordinates.
