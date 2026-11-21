# Wiskey License & Attribution Audit (Phase G)

**Date:** 2026-11-20  
**Project:** Wiskey  
**Developer Identity:** MD Hamee Ali  

---

## 1. Developer & Authorship Identity

- **Wiskey Developer / Lead Author:** **MD Hamee Ali**  
  MD Hamee Ali is designated as the developer and author of Wiskey across all user-facing settings, About dialogs, app metadata, build configurations, and release documentation.
- **Upstream Authorship Separation:**  
  MD Hamee Ali does **not** claim authorship of upstream PixelBoard or Google's Gboard. The intellectual boundary between Wiskey's novel architecture and upstream foundations is clearly defined below.

---

## 2. Upstream Foundations & Attribution Hierarchy

### A. Upstream Keyboard Foundation: PixelBoard
- **Original Author:** **Akshay Kadam** (@Akshayykadam)
- **Repository:** `https://github.com/Akshayykadam/PixelBoard`
- **License:** GNU General Public License v3.0 (GPL-3.0)
- **Wiskey Integration:** Wiskey builds upon the extension patch architecture and Smali bytecode injection mechanism introduced by PixelBoard, extending it with the unified `WiskeyDashboardView`, `WiskeyThemeManager`, `WiskeyTerminalAdapterRegistry`, and `WiskeyRamblerBridge`.
- **Attribution Notice:** Upstream copyright notices, LICENSE files, and repository links are preserved in all source headers, `NOTICE` files, and the in-app About Wiskey card.

### B. Upstream UI/Interaction Foundation: SpeakUp
- **Repository:** `https://github.com/spotOmee/spkUP`
- **Wiskey Integration:** SpeakUp's 4-state touch interaction model (`COMPACT_IDLE`, `TAP_MODAL`, `HOLD_RECORDING`, `PROCESSING`), floating window mechanics, and sequential 3-step permission gating are adapted for the WIS floating bubble overlay.
- **Attribution Notice:** Obsolete SpeakUp pipelines (Cactus Whisper, Smol LLM) have been purged; the clean UI and interaction state machine are integrated under compliant open-source reuse.

### C. Underlying Keyboard Engine: Google Gboard
- **Version Base:** 18.6.3 (arm64-v8a)
- **Status:** Underlying proprietary keyboard runtime, modified via open-source runtime extensions and Dalvik bytecode patching.
- **Attribution Notice:** Gboard is a trademark of Google LLC. Wiskey is an independent project and is not affiliated with or endorsed by Google LLC.

---

## 3. Preserved License Files & Headers

The following license documents exist within the Wiskey repository and must remain unmodified:
1. `LICENSE` (Root repository license: GPL-3.0)
2. `pixelboard-patches/LICENSE` (Upstream PixelBoard license: GPL-3.0)
3. `NOTICE` (Comprehensive third-party notices detailing Apache 2.0, MIT, and GPL components)

---

## 4. In-App About Screen Declaration

The Wiskey About card displays the following compliant attribution string:
```
Wiskey v1.0
Developer: MD Hamee Ali
Upstream Keyboard Foundation: PixelBoard (Akshay Kadam)
Underlying Keyboard Base: Google Gboard (18.6.3-arm64-v8a)
Voice Engine: Google Gemini Rambler
```
