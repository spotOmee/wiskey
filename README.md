# 🎹 Wiskey — Whisper Voice Typing Keyboard

> **A genuine Google Gemini Rambler-powered Android keyboard and silent floating voice dictation bubble, built on the solid foundation of PixelBoard & Gboard 18.6.3.**

[![Release](https://img.shields.io/badge/Release-v1.0.0--build--37-blue.svg)](https://github.com/spotOmee/wiskey/releases)
[![License: GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-green.svg)](LICENSE)
[![Target Hardware](https://img.shields.io/badge/Target-OnePlus%2010R%205G%20(Android%2015)-orange.svg)]()
[![APK Size](https://img.shields.io/badge/APK%20Size-85.15%20MB%20(%3C%20100MB%20Gate)-success.svg)]()
[![Tests](https://img.shields.io/badge/Tests-34%2F34%20Passing-brightgreen.svg)]()

---

## 🌟 Overview

**Wiskey** integrates a high-performance, silent, floating voice dictation bubble named **Whisper** into a fully functional, unmodified Gboard/PixelBoard keyboard fork. It is designed to deliver lightning-fast, multimodal text dictation across standard Android applications and terminal/TUI development environments (Termux, PRoot, tmux, Neovim, REPLs).

### Core Pillars
1. **Single Application Identity:** Packaged cleanly as `com.mdhameeali.wiskey` for standalone coexistence alongside stock Gboard.
2. **Preserved Keyboard Baseline:** 100% of Gboard's typing engine, autocorrect, multilingual dictionaries, glide typing, themes, and clipboard history are preserved.
3. **Dedicated Whisper Bubble:** A silent, Wispr-Flow-style floating voice bubble offering hands-free tap-to-talk, push-to-talk with bounded audio finalization, and an explicit **Yes (Insert Once)** / **Cut (Discard)** review card.
4. **Isolated Gemini Rambler Runtime:** Whisper is powered exclusively by the on-device Google Gemini Rambler speech engine (`Lffh;->j()`), independent of the keyboard's voice typing setting.
5. **Universal & TUI Text Injection:** A 4-tier layered text router supporting IME `InputConnection`, Accessibility focus insertion, bracketed paste mode in terminal emulators, and sensitive clipboard fallback.
6. **Strict < 100 MB Release Budget:** Packaged with deflated 64-bit native libraries and 16 KiB ELF segment compliance (`p_align = 0x4000`), weighing in at **85.15 MB** (well below the 100,000,000-byte hard gate).

---

## 🏗️ Architecture

```mermaid
flowchart TD
    subgraph WiskeyApp ["com.mdhameeali.wiskey"]
        subgraph KeyboardEngine ["Preserved Gboard Fork"]
            LatinIME["LatinIME / InputMethodService"]
            KeyPrefs["Voice Typing: Standard | Rambler"]
        end

        subgraph WhisperSubsystem ["Whisper Voice Dictation"]
            WhisperSettings["Whisper Settings Page (5 Native Controls)"]
            BubbleService["WisBubbleService (FGS specialUse)"]
            BubbleView["WisBubbleView (Waveform & Review Card)"]
            RamblerBridge["WiskeyRamblerBridge (Lffh;->j() Hook)"]
            AccessService["VoiceAccessibilityService"]
        end

        subgraph InjectionRouter ["4-Tier Text Injection Router"]
            Tier1["Tier 1: Active IME InputConnection"]
            Tier2["Tier 2: Accessibility Focused-Node Injection"]
            Tier4["Tier 4: Terminal Adapter (Bracketed Paste, Zero Auto-Enter)"]
            Tier3["Tier 3: Sensitive Clipboard Recovery"]
        end
    end

    BubbleView -->|Audio Capture| RamblerBridge
    RamblerBridge -->|Transcript Ready| BubbleView
    BubbleView -->|Commit Text| InjectionRouter
    InjectionRouter --> Tier1
    InjectionRouter --> Tier2
    InjectionRouter --> Tier4
    InjectionRouter --> Tier3
```

---

## 🎛️ Whisper Settings

The Whisper configuration page is located directly in Wiskey Settings, featuring only the essential native controls:

1. **Bubble Master Switch (ON/OFF):** Arms or safely tears down the floating bubble service and audio capture sessions.
2. **Opacity Slider (25% – 100%):** Dynamically adjusts the bubble window alpha transparency.
3. **Size Slider (40dp – 72dp):** Continuous scaling of the bubble diameter and touch target.
4. **Shape Slider (Square ↔ Round):** Smoothly interpolates the corner radius from a square squircle to a full circle.
5. **Physical Keyboard Toggle (ON/OFF):** Reveals a dropdown with verified shortcuts (`F8`, `F9`, `F10`, `Ctrl+Space`, `Alt+Space`) and a `Custom...` key-capture dialog.

---

## 🚀 Text Injection Compatibility

| Target Environment | Direct IME (Tier 1) | Accessibility (Tier 2) | Terminal (Tier 4) | Clipboard Recovery (Tier 3) | Automatic Enter? | Status |
|---|---|---|---|---|---|---|
| **Notes / Text Editors** | ✅ Yes | ✅ Yes | N/A | ✅ Yes | ❌ NEVER | ✅ Supported |
| **WhatsApp / Messaging** | ✅ Yes | ✅ Yes | N/A | ✅ Yes | ❌ NEVER | ✅ Supported |
| **Browser URL / Form Fields** | ✅ Yes | ✅ Yes | N/A | ✅ Yes | ❌ NEVER | ✅ Supported |
| **Termux (Bash / Zsh Prompt)** | ✅ Yes | ✅ Yes | ✅ Yes | ✅ Yes | ❌ NEVER | ✅ Supported |
| **Ubuntu 24.04 PRoot** | ✅ Yes | ✅ Yes | ✅ Yes | ✅ Yes | ❌ NEVER | ✅ Supported |
| **tmux Active Pane** | ✅ Yes | ✅ Yes | ✅ Yes | ✅ Yes | ❌ NEVER | ✅ Supported |
| **Vim / Neovim (Insert Mode)** | ✅ Yes | ✅ Yes | ✅ Yes | ✅ Yes | ❌ NEVER | ✅ Supported |
| **Vim / Neovim (Normal Mode)** | 🛡️ Suppressed | 🛡️ Suppressed | 🛡️ Suppressed | ✅ Yes | ❌ NEVER | 🛡️ Protected |
| **Nano / OpenCode TUI** | ✅ Yes | ✅ Yes | ✅ Yes | ✅ Yes | ❌ NEVER | ✅ Supported |
| **Python / Node REPL** | ✅ Yes | ✅ Yes | ✅ Yes (Bracketed) | ✅ Yes | ❌ NEVER | ✅ Supported |
| **Password / PIN Fields** | 🚫 BLOCKED | 🚫 BLOCKED | N/A | 🚫 BLOCKED | ❌ NEVER | 🛡️ Securely Excluded |

---

## 📦 Project Structure

```
.
├── app/                            # Android application source & manifests
├── backups/pixelboard_baseline/    # Verified upstream base APK (PixelBoard 1.3.5)
├── docs/whisper/                   # Forensic, architectural, and acceptance reports
│   ├── APK_SIZE_BASELINE_AND_BUDGET.md
│   ├── PROJECT_SCOPE_AND_DECISION_LOG.md
│   ├── REA_REPOSITORY_FORENSICS.md
│   ├── REPOSITORY_CLEANUP_REPORT.md
│   ├── WHISPER_TEXT_INSERTION_COMPATIBILITY_MATRIX.md
│   └── WISPR_FLOW_BEHAVIOR_STUDY.md
├── patches/                        # Morphe patch bundles & extension descriptors
├── pixelboard-patches/             # Smali hooks, extensions, and settings XML
├── test/                           # 34-vector comprehensive test suite
│   ├── PatcherAcceptanceTest.py
│   └── WisAcceptanceTest.py
├── tools/                          # Master build and extension compilation scripts
│   ├── build_wiskey_apk.py
│   ├── build_wiskey_extension.py
│   └── generate_wiskey_icons.py
├── wiskey_patcher/                 # Standalone unbundled APK patcher engine
│   ├── aligner.py
│   ├── alignment_auditor.py
│   ├── builder.py
│   ├── common.py
│   ├── engine.py
│   ├── settings_patcher.py
│   ├── signer.py
│   ├── source_validator.py
│   └── verifier.py
├── build.sh                        # Unified build launcher
├── run_tests.py                    # Test suite runner
└── wiskey-patcher.py               # Standalone patcher CLI
```

---

## 🧪 Building & Verification

### Run Acceptance Tests
```bash
python3 run_tests.py -v
```
*Executes all 34 automated unit, security, alignment, and functional test vectors.*

### Compile Production Release APK
```bash
./build.sh
```
*Outputs the verified, 4-byte aligned, signed APK to `output/Wiskey.apk` (< 100 MB).*

---

## 📄 License & Attribution

- **Wiskey Fork & Whisper Extension:** Developed by **MD Hamee Ali** under the [GNU General Public License v3.0 (GPL-3.0)](LICENSE).
- **PixelBoard Foundation:** Based on the [PixelBoard project](https://github.com/Akshayykadam/PixelBoard) by Akshay Kadam.
- **Base Application:** Google Keyboard (Gboard 18.6.3). All trademark and intellectual property rights belong to Google LLC.
