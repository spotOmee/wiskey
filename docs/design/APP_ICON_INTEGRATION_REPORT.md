# Wiskey — App Icon Integration Report

**Document ID:** `docs/design/APP_ICON_INTEGRATION_REPORT.md`  
**Date:** 2026-11-20  
**Author:** MD Hamee Ali  
**Status:** IMPLEMENTED, ASSETS GENERATED & VERIFIED  

---

## 1. Executive Summary

The application launcher icon for Wiskey has been completely updated across every build artifact—including the full production keyboard package (`Wiskey.apk`) and the developer UI wrapper (`app-debug.apk`)—using the canonical high-resolution source asset `app_icon.png`.

The old PixelBoard/Gboard blue microphone icon has been eradicated. The new launcher icon properly renders across all Android density buckets and launcher mask shapes (circle, squircle, rounded rectangle) while strictly adhering to Android adaptive icon safe zone specifications.

---

## 2. Canonical Source Asset Provenance

| Property | Canonical Specification |
| :--- | :--- |
| **Original Source Path** | `/storage/emulated/0/DCIM/Lift and shift/app_icon.png` |
| **Repository Path** | `assets/app_icon.png` |
| **Image Resolution** | `862 x 897` pixels |
| **Color Mode / Format** | 8-bit/color RGBA PNG, non-interlaced |
| **File Size** | 500,880 bytes (~490 KB) |
| **SHA-256 Digest** | `8f26b7c0e445440b1c3ff31eaf3e4da9554ce47b9d07924a6889d7cc1dd9d467` |
| **Visual Design** | Mechanical keyboard keycaps with dark charcoal `#1E2126` and cream `#E4E3DC` styling |

---

## 3. Asset Generation & Safe Zone Compliance

Android adaptive icons require a two-layer composition:
1. **Background Layer (`108dp x 108dp`):** Opaque layer spanning the entire canvas.
2. **Foreground Layer (`108dp x 108dp`):** Transparent layer hosting the icon glyph inside a central `72dp` diameter safe viewport.

To prevent launcher masks (such as OnePlus OxygenOS circular masks) from clipping keycap corners, `tools/generate_wiskey_icons.py` deterministically scales `app_icon.png` to **70% of the canvas**, centering it with anti-aliased margins over a matching dark charcoal background (`#1E2126` / `RGB(30, 33, 38)`).

### 3.1 Generated Density Matrix

| Density Bucket | Scale | Adaptive Canvas | Safe Icon Size | Foreground Asset | Background Asset | Legacy Bitmap (48dp) |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **`mdpi`** | 1.0x | 108 x 108 px | 75 x 78 px | `adaptive_fg_mdpi.webp` | `adaptive_bg_mdpi.webp` | 48 x 48 px |
| **`hdpi`** | 1.5x | 162 x 162 px | 113 x 118 px | `adaptive_fg_hdpi.webp` | `adaptive_bg_hdpi.webp` | 72 x 72 px |
| **`xhdpi`** | 2.0x | 216 x 216 px | 151 x 157 px | `adaptive_fg_xhdpi.webp` | `adaptive_bg_xhdpi.webp` | 96 x 96 px |
| **`xxhdpi`** | 3.0x | 324 x 324 px | 226 x 235 px | `adaptive_fg_xxhdpi.webp` | `adaptive_bg_xxhdpi.webp` | 144 x 144 px |
| **`xxxhdpi`**| 4.0x | 432 x 432 px | 302 x 314 px | `adaptive_fg_xxxhdpi.webp`| `adaptive_bg_xxxhdpi.webp`| 192 x 192 px |

---

## 4. Full Production APK (`Wiskey.apk`) Integration

In the Gboard / PixelBoard 18.6.3 base, the application icon is declared via:
- `android:icon="@mipmap/ic_app"` (`@0x7f110000` -> `res/Ki_.xml`)
- `android:roundIcon="@mipmap/ic_app_round"` (`@0x7f110003` -> `res/31D.xml`)

Both `res/Ki_.xml` and `res/31D.xml` define an adaptive icon linking to:
- Background drawable: `@0x7f110001`
- Foreground drawable: `@0x7f110002`
- Monochrome drawable: `@0x7f080533` (`res/cWf.xml` vector keyboard)

Rather than altering the compiled `resources.arsc` string pool and risking resource ID desynchronization, the patcher packaging engine (`package_apk`) directly replaces the 10 obfuscated density assets inside the APK container:

| Baseline Archive Entry | Layer | Target Density | Replacement Asset |
| :--- | :--- | :--- | :--- |
| `res/cuu.webp` | Background | `mdpi` (108x108) | Solid `#1E2126` WebP |
| `res/Tcw.webp` | Background | `hdpi` (162x162) | Solid `#1E2126` WebP |
| `res/3b_.webp` | Background | `xhdpi` (216x216) | Solid `#1E2126` WebP |
| `res/JN5.webp` | Background | `xxhdpi` (324x324) | Solid `#1E2126` WebP |
| `res/uRn.webp` | Background | `xxxhdpi` (432x432) | Solid `#1E2126` WebP |
| `res/eRH.webp` | Foreground | `mdpi` (108x108) | Centered `app_icon.png` WebP |
| `res/FKo.webp` | Foreground | `hdpi` (162x162) | Centered `app_icon.png` WebP |
| `res/EJy.webp` | Foreground | `xhdpi` (216x216) | Centered `app_icon.png` WebP |
| `res/ZCC.webp` | Foreground | `xxhdpi` (324x324) | Centered `app_icon.png` WebP |
| `res/aQv.webp` | Foreground | `xxxhdpi` (432x432) | Centered `app_icon.png` WebP |

---

## 5. UI Wrapper Integration (`app/src/main/res/`)

The standalone UI wrapper was updated simultaneously to maintain visual unity:
- Legacy bitmaps installed across `app/src/main/res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher.webp` and `ic_launcher_round.webp`.
- `drawable/ic_launcher_background.xml` vector updated to `#1E2126`.
- `mipmap-anydpi-v26/ic_launcher.xml` and `ic_launcher_round.xml` configured to bind `ic_launcher_background_layer` and `ic_launcher_foreground`.

---

## 6. Regression Testing & Prevention

To guarantee that future automated builds can never silently revert to the baseline blue microphone icon:

1. `tools/validate_production_apk.py` inspects the SHA-256 of `res/eRH.webp` in the packaged archive.
2. If `res/eRH.webp` matches the known baseline hash (`e3a77d4dec54b7f66f84f85e333177ba26e5037f204b1b15ba7222a8d9366227`), the validator fails with a fatal error.
3. Test vector 13 in `test/PatcherAcceptanceTest.py` continuously audits `validate_production_apk.py` execution during CI/CD.
