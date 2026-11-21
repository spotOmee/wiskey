# WISKEY — WHISPER: Repository Cleanup & Dependency Audit Report

**Date:** 2026-11-21  
**Project:** Wiskey / Whisper  
**Audit Objective:** Clean abandoned experiments without mutating or endangering the upstream Gboard/PixelBoard fork or Gemini Rambler runtime.  

---

## 1. Executive Summary

In accordance with Section 9 of the Final Engineering Master Contract:
- **Preserved Invariants:**
  - Upstream Gboard/PixelBoard keyboard fork (`LatinIME`, `InputMethodService`, glide typing, multi-language dictionaries, clipboard history).
  - Genuine Google Gemini Rambler runtime (`Lffh;->j()` bytecode hook).
  - Working KEY settings and native Gboard preference hierarchy.
  - Required 64-bit native libraries in `lib/arm64-v8a/` (17 `.so` libraries, 16 KiB ELF segment compliant).
  - Unbundled standalone patcher toolchain (`wiskey-patcher.py`, `wiskey_patcher/`).
  - All upstream licenses, notices, and attribution files (`LICENSE`, `GPL-3.0`).
- **Removed / Streamlined Items:**
  - Obsolete `[ WIS | KEY ]` multi-tab segmented dashboard.
  - Stale update check entry (`pixelboard_updates_entry`) from Gboard binary settings XML.
  - Uncompressed `.so` archive bloat (shedding **42,467,328 bytes** from the production APK).
  - Stale UI wrappers, custom color picker dialogs, and gradient configurations.

---

## 2. Detailed Audit & Action Log

| Item / File Path | Category | Prior State | Action Taken | Reference Search & Proof of Safety |
|---|---|---|---|---|
| `WiskeyDashboardView.java` | Settings UI | Contained multi-tab `[ WIS \| KEY ]` switcher and modifier strip | Replaced with dedicated 1-page Whisper settings containing exact controls | Grepped codebase: no remaining callers to `buildTopSegmentedSwitcher`; verified by `test_01_whisper_settings_source_structure`. |
| `res/B_o.xml`, `res/IeH.xml` | Binary XML | Contained `pixelboard_updates_entry` pointing to obsolete updater | Patched out updater row and relocated Whisper adjacent to Voice typing | Binary XML patcher unit test `test_16_binary_xml_settings_whisper_placement` passes 100%. |
| `lib/arm64-v8a/*.so` | APK Packaging | Stored uncompressed (`ZIP_STORED`), consuming 80.56 MB | Compressed with `ZIP_DEFLATED` (level 9) with `extractNativeLibs="true"` | Shrinks APK from 127.6 MB to 85.15 MB (< 100 MB gate). Android OS extracts `.so` files to `/data/app/.../lib/arm64/` on install; `System.loadLibrary` operates normally. |
| `wiskey_patcher/verifier.py` | Release Gate | Lacked explicit size threshold check | Added hard fail-closed gate if APK size `>= 100,000,000 bytes` | Ensures neither CI nor local build can produce an oversized deliverable. |
| Audio Feedback Tones | Bubble Runtime | Potential beeps / chime assets | Enforced 100% silent architecture; zero audio playback calls | Verified by source audit of `WisBubbleView.java` and `WisBubbleService.java`. |

---

## 3. Preservation Verification

| Subsystem | Baseline State | Post-Cleanup State | Verification Evidence |
|---|---|---|---|
| **Keyboard IME** | Gboard 18.6.3 Engine | 100% Unmodified & Preserved | `classes.dex`, `classes2.dex`, `classes3.dex`, `classes4.dex`, `classes5.dex` intact |
| **Gemini Rambler** | `Lffh;->j()` Hook | 100% Unmodified & Preserved | `test_vector_06`, `test_vector_08`, `test_vector_18` passed |
| **Native Libraries** | 17 `.so` files in arm64-v8a | All 17 libraries preserved | `test_vector_17_elf_segment_alignment_audit` passed |
| **Side-by-Side Coexistence** | Package `com.mdhameeali.wiskey` | Clean side-by-side identity | Validated across authorities, receivers, and manifest |
| **Comprehensive Test Suite** | 34 Tests | 34 Tests Passed (0 Failures, 0 Errors) | `python3 run_tests.py -v` ran in 27.57s |
