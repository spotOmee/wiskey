#!/usr/bin/env python3
"""
Wiskey Icon Generation Engine
Generates all Android launcher icon density assets from canonical assets/app_icon.png:
1. Adaptive icon foregrounds (108x108 to 432x432 WebP, centered in 72dp safe zone)
2. Adaptive icon backgrounds (108x108 to 432x432 WebP, solid #1E2126)
3. Legacy launcher icons (48x48 to 192x192 WebP/PNG)
4. Updates app/src/main/res/ for UI wrapper
5. Prepares replacement assets for full APK patcher pipeline
"""

import os
import sys

try:
    from PIL import Image
    HAS_PIL = True
except ImportError:
    HAS_PIL = False

BASE_DIR = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
SOURCE_ICON = os.path.join(BASE_DIR, "assets/app_icon.png")
OUT_ICONS_DIR = os.path.join(BASE_DIR, "assets/icons")

# Density specs for adaptive icons (108dp canvas)
ADAPTIVE_DENSITIES = {
    "mdpi": 108,
    "hdpi": 162,
    "xhdpi": 216,
    "xxhdpi": 324,
    "xxxhdpi": 432,
}

# Density specs for legacy launcher icons (48dp)
LEGACY_DENSITIES = {
    "mdpi": 48,
    "hdpi": 72,
    "xhdpi": 96,
    "xxhdpi": 144,
    "xxxhdpi": 192,
}

# The 10 obfuscated WebP files in PixelBoard / Gboard 18.6.3:
# Background: 0x7f110001
BASE_BG_MAP = {
    "mdpi": "res/cuu.webp",
    "hdpi": "res/Tcw.webp",
    "xhdpi": "res/3b_.webp",
    "xxhdpi": "res/JN5.webp",
    "xxxhdpi": "res/uRn.webp",
}

# Foreground: 0x7f110002
BASE_FG_MAP = {
    "mdpi": "res/eRH.webp",
    "hdpi": "res/FKo.webp",
    "xhdpi": "res/EJy.webp",
    "xxhdpi": "res/ZCC.webp",
    "xxxhdpi": "res/aQv.webp",
}

BG_COLOR_RGB = (30, 33, 38)  # #1E2126 dark charcoal

def generate_icons():
    apk_res_dir = os.path.join(OUT_ICONS_DIR, "apk_res")
    required_apk_icons = [
        "cuu.webp", "Tcw.webp", "3b_.webp", "JN5.webp", "uRn.webp",
        "eRH.webp", "FKo.webp", "EJy.webp", "ZCC.webp", "aQv.webp"
    ]
    all_present = os.path.exists(apk_res_dir) and all(
        os.path.exists(os.path.join(apk_res_dir, f)) for f in required_apk_icons
    )

    if not HAS_PIL:
        if all_present:
            print("ℹ️  Pillow (PIL) not installed in environment, but all 10 canonical icon assets are already pre-generated in assets/icons/. Reusing existing assets.")
            return
        else:
            raise ImportError("Pillow (PIL) is required to generate icon assets from assets/app_icon.png. Please install via: pip install pillow")

    if not os.path.exists(SOURCE_ICON):
        if all_present:
            print("ℹ️  Source icon not present, but all pre-generated icons exist. Reusing.")
            return
        raise FileNotFoundError(f"Source icon not found at {SOURCE_ICON}")

    print(f"Loading source icon: {SOURCE_ICON}")
    src_img = Image.open(SOURCE_ICON).convert("RGBA")
    print(f"Source image dimensions: {src_img.size}, format: PNG RGBA")

    os.makedirs(OUT_ICONS_DIR, exist_ok=True)
    os.makedirs(os.path.join(OUT_ICONS_DIR, "apk_res"), exist_ok=True)

    # 1. Generate Adaptive Icon Foregrounds & Backgrounds
    for density, size in ADAPTIVE_DENSITIES.items():
        # Background: solid #1E2126
        bg_img = Image.new("RGB", (size, size), BG_COLOR_RGB)
        bg_path = os.path.join(OUT_ICONS_DIR, f"adaptive_bg_{density}.webp")
        bg_img.save(bg_path, "WEBP", quality=95)

        # Foreground: app_icon.png scaled to safe zone (~70% of canvas)
        safe_zone_size = int(size * 0.70)
        aspect = src_img.height / src_img.width
        scaled_w = safe_zone_size
        scaled_h = int(scaled_w * aspect)
        if scaled_h > int(size * 0.74):
            scaled_h = int(size * 0.74)
            scaled_w = int(scaled_h / aspect)

        scaled_icon = src_img.resize((scaled_w, scaled_h), Image.Resampling.LANCZOS)
        fg_img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        offset_x = (size - scaled_w) // 2
        offset_y = (size - scaled_h) // 2
        fg_img.paste(scaled_icon, (offset_x, offset_y), scaled_icon)

        fg_path = os.path.join(OUT_ICONS_DIR, f"adaptive_fg_{density}.webp")
        fg_img.save(fg_path, "WEBP", quality=95)

        # Also map to baseline APK res paths
        apk_bg_name = BASE_BG_MAP[density]
        apk_fg_name = BASE_FG_MAP[density]
        apk_bg_target = os.path.join(OUT_ICONS_DIR, "apk_res", os.path.basename(apk_bg_name))
        apk_fg_target = os.path.join(OUT_ICONS_DIR, "apk_res", os.path.basename(apk_fg_name))

        bg_img.save(apk_bg_target, "WEBP", quality=95)
        fg_img.save(apk_fg_target, "WEBP", quality=95)

        print(f"[{density.upper()}] Adaptive {size}x{size} -> bg: {os.path.basename(bg_path)}, fg: {os.path.basename(fg_path)}")

    # 2. Generate Legacy Launcher Icons (Square with smooth transparent rounded corners)
    for density, size in LEGACY_DENSITIES.items():
        legacy_icon = src_img.resize((size, size), Image.Resampling.LANCZOS)
        legacy_path = os.path.join(OUT_ICONS_DIR, f"ic_launcher_{density}.webp")
        legacy_icon.save(legacy_path, "WEBP", quality=95)

        # Also PNG version
        legacy_png_path = os.path.join(OUT_ICONS_DIR, f"ic_launcher_{density}.png")
        legacy_icon.save(legacy_png_path, "PNG")
        print(f"[{density.upper()}] Legacy {size}x{size} -> {os.path.basename(legacy_path)}")

    # 3. Update app/src/main/res for UI wrapper
    app_res = os.path.join(BASE_DIR, "app/src/main/res")
    if os.path.exists(app_res):
        print("\nUpdating app/src/main/res mipmaps for UI wrapper...")
        for density, size in LEGACY_DENSITIES.items():
            target_dir = os.path.join(app_res, f"mipmap-{density}")
            os.makedirs(target_dir, exist_ok=True)
            legacy_icon = src_img.resize((size, size), Image.Resampling.LANCZOS)
            legacy_icon.save(os.path.join(target_dir, "ic_launcher.webp"), "WEBP", quality=95)
            legacy_icon.save(os.path.join(target_dir, "ic_launcher_round.webp"), "WEBP", quality=95)

        # Update drawable/ic_launcher_background.xml
        bg_xml_path = os.path.join(app_res, "drawable/ic_launcher_background.xml")
        bg_xml_content = """<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <path
        android:fillColor="#1E2126"
        android:pathData="M0,0h108v108h-108z" />
</vector>
"""
        with open(bg_xml_path, "w") as f:
            f.write(bg_xml_content)

        # Update drawable-v24/ic_launcher_foreground.xml to reference a bitmap or update adaptive icon
        # For adaptive icons, copy foreground webp to drawable/mipmap
        for density, size in ADAPTIVE_DENSITIES.items():
            fg_source = os.path.join(OUT_ICONS_DIR, f"adaptive_fg_{density}.webp")
            bg_source = os.path.join(OUT_ICONS_DIR, f"adaptive_bg_{density}.webp")
            target_dir = os.path.join(app_res, f"mipmap-{density}")
            import shutil
            shutil.copyfile(fg_source, os.path.join(target_dir, "ic_launcher_foreground.webp"))
            shutil.copyfile(bg_source, os.path.join(target_dir, "ic_launcher_background_layer.webp"))

        anydpi_dir = os.path.join(app_res, "mipmap-anydpi-v26")
        os.makedirs(anydpi_dir, exist_ok=True)
        adaptive_xml = """<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@mipmap/ic_launcher_background_layer" />
    <foreground android:drawable="@mipmap/ic_launcher_foreground" />
</adaptive-icon>
"""
        with open(os.path.join(anydpi_dir, "ic_launcher.xml"), "w") as f:
            f.write(adaptive_xml)
        with open(os.path.join(anydpi_dir, "ic_launcher_round.xml"), "w") as f:
            f.write(adaptive_xml)

        print("✅ UI wrapper app/src/main/res updated with Wiskey icon assets!")

    print("\n🎉 All icon assets generated successfully!")

if __name__ == "__main__":
    generate_icons()
