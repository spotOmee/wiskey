# Wiskey Known Limitations & Environment Constraints (Phase H)

**Date:** 2026-11-20  
**Project:** Wiskey  
**Developer Identity:** MD Hamee Ali  

---

## 1. Build Environment Limitations

### A. Android PRoot Ubuntu Build Constraints
- **Issue:** Standard Android Gradle Plugin (AGP) downloads precompiled x86_64 AAPT2 binaries from Google Maven (`aapt2-8.13.0-linux`). When running inside an ARM64 Android PRoot or Termux environment, these binaries cannot execute natively, resulting in `AAPT2 Daemon startup failed`.
- **Workaround / Resolution:**
  1. For local on-device builds: Use the deterministic `tools/build_wiskey_apk.py` script (`bash build.sh`), which leverages Debian's native ARM64 `aapt2` (`/usr/lib/android-sdk/build-tools/debian/aapt2`), `baksmali`, `smali`, `d8`, `zipalign`, and `apksigner`.
  2. For full Gradle project builds: Execute via GitHub Actions (`.github/workflows/build-apk.yml`), where standard x86_64 Ubuntu virtual runners compile the complete Gradle project without architecture mismatch.

---

## 2. Android Runtime & OEM OS Limitations

### A. Android 13/14+ Sideload Restricted Settings
- **Issue:** On Android 13 and Android 14+, when an APK is sideloaded directly via a file manager or browser, Android places it in "Restricted Settings" mode, disabling the Accessibility Service toggle by default.
- **Resolution:**
  1. Go to **Settings > Apps > Wiskey**.
  2. Tap the **3-dot overflow menu** in the top-right corner.
  3. Tap **"Allow restricted settings"** and authenticate with device PIN/fingerprint.
  4. Return to **Accessibility > Wiskey Voice Service** and enable it.

### B. Aggressive OEM Battery Management (OxygenOS, ColorOS, MIUI, HyperOS)
- **Issue:** OnePlus (OxygenOS) and Xiaomi devices enforce aggressive background process killing (Doze mode), which can terminate `WisBubbleService` after several minutes of display inactivity.
- **Resolution:**
  - Complete Step 3 in the WIS permission gate: **Disable Battery Optimization** for Wiskey.
  - In recent task switcher, lock the Wiskey app card to prevent OS background eviction.

### C. Gemini Rambler Speech Asset Provisioning
- **Issue:** Google Gemini Rambler depends on Speech Services by Google. On certain device firmware or uncertified Android builds, the offline speech model language packs may need an initial Wi-Fi connection to download from Google servers.
- **Resolution:**
  - Ensure **Google Speech Services / Google app** is up to date in the Google Play Store.
  - Verify dictation once while connected to the internet to allow initial voice language data caching.
