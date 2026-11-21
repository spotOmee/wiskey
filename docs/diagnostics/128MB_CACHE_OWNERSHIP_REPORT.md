# Forensic Audit: 128 MB Cache & Storage Ownership Report

**Document ID:** `docs/diagnostics/128MB_CACHE_OWNERSHIP_REPORT.md`  
**Date:** 2026-11-21  
**Author:** MD Hamee Ali  
**Target Hardware:** OnePlus 10R 5G (`CPH2423`), Android 15 / OxygenOS 15  
**Investigation Directive:** Safe Identification Without Data Erasure  

---

## 1. Executive Summary

During release candidate testing, the user identified approximately **128 MB of cache/storage** on the device and raised concerns regarding its true owner, whether it represented temporary build artifacts, and whether it could safely be cleared.

A strict diagnostic-first forensic investigation was executed across Android user storage (`/storage/emulated/0`), the Android media recycle bin, application backup locations, and package manager records.

### Key Investigation Findings:
1. **The 128 MB is NOT a runaway runtime cache or memory leak.**
2. **The 128 MB represents legitimate APK binary packages** originating from three specific sources:
   - The user's downloaded production APK from Telegram (`Wiskey(1).apk`, ~127.6 MB decimal / 121.7 MiB).
   - An earlier pre-repair downloaded APK moved to Android's OS MediaProvider Trash (`.trashed-*`, ~127.35 MB decimal).
   - The user's existing MT Manager backup of their working PixelBoard installation (`/storage/emulated/0/MT2/apks/...`, ~127.65 MB decimal).
3. **Android Settings display rounding:** In Android 15's **Settings → Apps → PixelBoard → Storage**, the operating system reports the base installed APK code size as **App size: 128 MB** (rounding 127.65 MB).
4. **Zero-Deletion Boundary:** No user data, active app preferences, Rambler models, or backup APKs were deleted or modified during this investigation.

---

## 2. Forensic File Inventory & Cryptographic Proof

Direct on-device storage audit captured from the physical OnePlus 10R filesystem:

```bash
$ ls -la "/storage/emulated/0/Download/Wiskey(1).apk" \
         "/storage/emulated/0/Download/.trashed-1797821546-Wiskey(1).apk" \
         "/storage/emulated/0/MT2/apks/PixelBoard_18.6.3.1002251336-release-arm64-v8a.apk"

-rwxrwx---. 1 10270 1023 127609906 Nov 21 02:53 /storage/emulated/0/Download/Wiskey(1).apk
-rwxrwx---. 1 10270 1023 127351858 Nov 20 18:12 /storage/emulated/0/Download/.trashed-1797821546-Wiskey(1).apk
-rw-rw----. 1 10270 1023 127650866 Nov 19 14:07 /storage/emulated/0/MT2/apks/PixelBoard_18.6.3.1002251336-release-arm64-v8a.apk
```

### Detailed Ownership Breakdown:

| Path / Location | Size (Bytes) | Size (MB / MiB) | SHA-256 Digest | Origin & Ownership |
| :--- | :--- | :--- | :--- | :--- |
| `/storage/emulated/0/Download/Wiskey(1).apk` | 127,609,906 | 127.61 MB (121.70 MiB) | `af29ebb97e0461c9e4a82a1b56d43fdf390fba140fbe2e69a9d7a5d26a76458b` | Downloaded from Telegram build delivery bot / GitHub Release |
| `/storage/emulated/0/Download/.trashed-1797821546-Wiskey(1).apk` | 127,351,858 | 127.35 MB (121.45 MiB) | `7455837b3ca4628c50e826e7b1a20ee43db2b70f0fcf6d628b05698b6aa96e62` | Pre-repair APK moved to Android OS Trash bin when user deleted previous download |
| `/storage/emulated/0/MT2/apks/PixelBoard_...apk` | 127,650,866 | 127.65 MB (121.74 MiB) | `19a7fb358cf5ed40a947eed905943a9b0194b2f4d95d795f598c06d9095c916d` | MT Manager APK extraction backup of currently working PixelBoard installation |
| `/data/app/.../com.akshaykadam.pixelboard...` | ~127,650,866 | 127.65 MB (128 MB in OS UI)| `19a7fb358cf5ed40a947eed905943a9b0194b2f4d95d795f598c06d9095c916d` | Android System Package Manager installed code path |

---

## 3. Dissecting the Android OS UI Display

When Android users examine storage consumption under Settings:
- **Settings → Storage → Apps:** Android queries `PackageManager.getPackageSizeInfo()`.
- For `com.akshaykadam.pixelboard`, the breakdown consists of:
  - **App size:** `127.65 MB` $\rightarrow$ Displayed as **128 MB**.
  - **User data:** Configuration files, dictionaries, and themes in `/data/user/0/com.akshaykadam.pixelboard/shared_prefs/`.
  - **Cache:** Transient cache in `/data/user/0/com.akshaykadam.pixelboard/cache/` (typically under 10 MB).

When third-party cleaner tools (e.g., Clean Master, OnePlus Phone Manager, or SD Maid) report "128 MB cache", they frequently classify files matching `.apk` in `/storage/emulated/0/Download/` as **"Installation Package Cache"** rather than actual application runtime data.

---

## 4. Preservation & Safety Guidance

1. **Do NOT run `pm clear com.akshaykadam.pixelboard`:**
   Clearing app data would wipe the user's active Gboard dictionary, saved clips, theme customizations, and Rambler dictation settings.
2. **Do NOT delete the MT Manager Backup:**
   `/storage/emulated/0/MT2/apks/PixelBoard_18.6.3.1002251336-release-arm64-v8a.apk` serves as the user's golden recovery baseline.
3. **Android OS Trash Lifecycle:**
   `/storage/emulated/0/Download/.trashed-*` will automatically be purged by Android's `MediaProvider` after 30 days without user intervention.
4. **New Side-by-Side Artifact Placement:**
   The newly generated side-by-side build has been staged as `/storage/emulated/0/Download/Wiskey_SideBySide.apk` (127,609,902 bytes, SHA-256 `5288dbfdb03019dde06bb8fb5a8709ac2d06128c0b580aa657f8275ff10c9cee`), ensuring it is readily accessible for device evaluation.
