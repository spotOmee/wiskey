# WISKEY — WIS Dashboard & Overlay Architecture (Phase W1 & W2)

> **Document:** `docs/wis/WIS_DASHBOARD_AND_OVERLAY_ARCHITECTURE.md`  
> **Status:** IMPLEMENTED & VERIFIED  
> **Package Identity:** `com.mdhameeali.wiskey`  
> **Target Device:** OnePlus 10R 5G (`CPH2423`), Android 15 (OxygenOS 15)  

---

## 1. Architectural Overview & Navigation Model

Wiskey provides a single unified application interface hosting two dedicated systems:
- **KEY (Right Side):** The production PixelBoard/Gboard keyboard system, housing 5 OLED themes, custom character and enter key colors, and native Gboard preferences (AI writing tools, suggestions, clipboard, glide typing).
- **WIS (Left Side):** The floating SpeakUp-derived voice bubble overlay and control dashboard, housing live appearance controls, system readiness feedback, physical keyboard mode, and Gemini Rambler coordination.

### 1.1 Navigation & Scroll State Preservation
In `WiskeyDashboardView.java`:
- The top-center segmented control `[ WIS | KEY ]` allows instant one-tap switching between Page 0 (WIS) and Page 1 (KEY).
- Page 0 (`wisScrollView`) and Page 1 (`keyContainer`) are maintained as sibling views inside `pagesContainer (FrameLayout)`. Tab switching modifies their visibility (`VISIBLE` / `GONE`), guaranteeing that each page's internal scroll position, focus, and state are **100% preserved** during navigation.
- Touch gesture interception in `onInterceptTouchEvent` has been calibrated with an explicit 2x touch-slop threshold (`Math.abs(dx) > touchSlop * 2 && Math.abs(dx) > Math.abs(dy) * 2.5f`) and slider tracking disallowance (`requestDisallowInterceptTouchEvent(true)`). Horizontal gestures over SeekBars and color controls will **never** accidentally trigger page switching.

---

## 2. Floating Bubble Overlay Lifecycle (`WisBubbleService`)

The overlay service manages the lifecycle of the floating WIS bubble on Android 15:
- **Window Type:** `WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY`.
- **Window Flags:** `FLAG_NOT_FOCUSABLE | FLAG_LAYOUT_NO_LIMITS`. The bubble never steals focus from active editors or terminal emulators.
- **Service Lifecycle:** Starts via `startForegroundService()` with notification channel `wiskey_bubble_channel` (Importance: `IMPORTANCE_MIN`). Returns `START_STICKY` to ensure automatic foreground recreation upon OS memory reclamation.
- **Accurate Running State:** Replaced the legacy hardcoded dummy check with atomic state reporting `WisBubbleService.isRunning()`. The master switch in the WIS dashboard reflects the genuine state of the WindowManager attachment on app resume and process restart.

---

## 3. Live Bubble Appearance Engine (`WisBubbleView`)

All visual properties are bound to a single source of truth in `WiskeyThemeManager` and observed live via `SharedPreferences.OnSharedPreferenceChangeListener`:

```mermaid
flowchart LR
    Dashboard["WIS Dashboard Controls"] -->|Write Prefs| ThemeManager["WiskeyThemeManager<br/>(SharedPreferences)"]
    ThemeManager -->|OnSharedPreferenceChanged| Service["WisBubbleService"]
    Service -->|applyAppearancePreferences| Overlay["Live WisBubbleView<br/>(WindowManager)"]
```

### 3.1 Continuous Sizing
- Continuous SeekBar control spanning **40 dp to 72 dp** (default: 52 dp).
- Displays real-time value text label (e.g., `52 dp`).
- Updates `params.width` / `params.height` and triggers `requestLayout()` immediately on the live WindowManager overlay.

### 3.2 Continuous Opacity
- Continuous SeekBar control spanning **25% to 100%** (default: 85%).
- Displays real-time percentage text label (e.g., `85%`).
- Updates `bgPaint.setAlpha()` immediately on the live overlay.

### 3.3 Solid & Optional Gradient Modes
- **Solid Color:** HSV-first color picker with curated monochrome swatches and HEX input.
- **Optional Gradient Mode:**
  - Disabled by default (retains pure OLED black `#141414`).
  - When enabled, allows user to configure secondary/end color and choose from 4 orientations (0° horizontal, 45° diagonal, 90° vertical, 135° diagonal).
  - Rendered via Android `LinearGradient` shader in `WisBubbleView.onDraw()`.

### 3.4 Drag-Based Shape Morph (No Shape Buttons)
- In compact idle state, the bubble renders as a clean circular icon with mic glyph.
- Touch state machine distinguishes:
  1. **Move Bubble:** Intentional drag vector (`totalDx > 20dp` or `totalDy > 20dp`) moves the overlay across screen coordinates without starting dictation. Coordinates are clamped within safe screen boundaries.
  2. **Tap (< 250ms):** Expands to the interaction pill modal (`[ ✕ | Waveform | ✓ ]`) and begins Rambler tap dictation.
  3. **Press-and-Hold (>= 250ms):** Expands to the interaction pill with pulsing waveform for push-to-talk dictation. Releasing the hold immediately submits dictation.
- Zero shape-selection buttons: shape deformation is entirely gesture- and state-driven.

---

## 4. Tactile Feedback & Sound Elimination

- **Interaction Sounds:** Audio effects are permanently disabled (`setSoundEffectsEnabled(false)`). The floating bubble operates in complete silence with zero audio beeps or chimes.
- **Tactile Haptics:** Restrained Apple-grade haptic clicks (`WiskeyHapticFeedback`) on switch toggles, slider adjustment ticks, modal expansion, Done checkmarks, and Cancel touches.
