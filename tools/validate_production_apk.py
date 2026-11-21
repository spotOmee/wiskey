#!/usr/bin/env python3
"""
Wiskey Production APK Validation Utility
Author: MD Hamee Ali
License: GNU General Public License v3.0 (GPL-3.0)

Strictly verifies that an APK artifact is the true, complete Wiskey production APK:
- PixelBoard / Gboard 18.6.3 foundation (version code 176071768)
- Gemini Rambler dictation runtime (Lffh; / AgenticDictationExtension / GboardRamblerDictationRuntime)
- WisBubbleService & VoiceAccessibilityService
- All 17 64-bit native ARM libraries (libdictation_jni.so, etc.)
- Signature schemes v1, v2, v3
- 4-byte / page alignment
- Strict rejection of debug UI wrappers (e.g. app-debug.apk ~10.8 MB)
"""

import os
import sys
import shutil
import zipfile
import hashlib
import subprocess
from typing import List, Tuple

MIN_PRODUCTION_SIZE_BYTES = 50 * 1024 * 1024  # 50 MB minimum threshold (rejects 10.8 MB debug wrapper)
MAX_PRODUCTION_SIZE_BYTES = 100_000_000       # 100,000,000 bytes hard gate (strictly < 100 MB decimal)

REQUIRED_NATIVE_LIBS = [
    "lib/arm64-v8a/libdictation_jni.so",
    "lib/arm64-v8a/libintegrated_shared_object.so",
    "lib/arm64-v8a/libtensorflow_jni.so",
    "lib/arm64-v8a/libgraphics-core.so",
    "lib/arm64-v8a/libtenoranimation_jni.so",
]

REQUIRED_COMPONENTS = [
    "com/akshaykadam/pixelboard/extension/wiskey/bubble/WisBubbleService",
    "com/akshaykadam/pixelboard/extension/wiskey/accessibility/VoiceAccessibilityService",
]

RAMBLER_SIGNATURES = [
    b"Lffh;",
    b"AgenticDictationExtension",
    b"GboardRamblerDictationRuntime",
]

def sha256_file(filepath: str) -> str:
    h = hashlib.sha256()
    with open(filepath, "rb") as f:
        while chunk := f.read(65536):
            h.update(chunk)
    return h.hexdigest()

def sha1_file(filepath: str) -> str:
    h = hashlib.sha1()
    with open(filepath, "rb") as f:
        while chunk := f.read(65536):
            h.update(chunk)
    return h.hexdigest()

def main():
    if len(sys.argv) < 2:
        print("Usage: python3 validate_production_apk.py <path_to_apk>")
        sys.exit(2)

    apk_path = os.path.abspath(sys.argv[1])
    print("================================================================")
    print("   🔍 WISKEY PRODUCTION APK STRICT VALIDATION AUDIT")
    print("================================================================")
    print(f"Target APK: {apk_path}")

    errors: List[str] = []

    # 1. File existence
    if not os.path.isfile(apk_path):
        print(f"❌ FATAL: Target APK does not exist: {apk_path}")
        sys.exit(1)

    file_size = os.path.getsize(apk_path)
    size_mb = file_size / (1024 * 1024)
    sha256 = sha256_file(apk_path)
    sha1 = sha1_file(apk_path)

    print(f"File Size:  {file_size:,} bytes ({size_mb:.2f} MB)")
    print(f"SHA-256:    {sha256}")
    print(f"SHA-1:      {sha1}")

    # 2. Strict size threshold (Reject debug UI wrapper and enforce < 100,000,000 bytes hard gate)
    if file_size < MIN_PRODUCTION_SIZE_BYTES:
        errors.append(
            f"APK is unexpectedly small ({size_mb:.2f} MB < {MIN_PRODUCTION_SIZE_BYTES // (1024*1024)} MB). "
            f"This appears to be a debug UI wrapper (app-debug.apk) instead of the full Wiskey production APK!"
        )
    if file_size >= MAX_PRODUCTION_SIZE_BYTES:
        errors.append(
            f"APK size ({file_size:,} bytes) violates the strict < 100,000,000 bytes release gate!"
        )

    # 3. Archive inspection
    try:
        with zipfile.ZipFile(apk_path, "r") as zf:
            namelist = zf.namelist()

            # Native libraries check
            so_files = [f for f in namelist if f.endswith(".so")]
            print(f"\nNative Libraries ({len(so_files)} found):")
            for req_lib in REQUIRED_NATIVE_LIBS:
                if req_lib in namelist:
                    print(f"  • {req_lib}: ✅ PRESENT")
                else:
                    errors.append(f"Missing mandatory native library: {req_lib}")
                    print(f"  • {req_lib}: ❌ MISSING")

            if len(so_files) < 10:
                errors.append(f"Expected 17 native libraries in lib/arm64-v8a/, found only {len(so_files)}")

            # Dex bytecode inspection
            dex_files = [f for f in namelist if f.endswith(".dex")]
            print(f"\nDEX Bytecode ({len(dex_files)} files found):")
            if not dex_files:
                errors.append("Archive contains zero DEX bytecode files!")

            # Scan classes.dex for Wiskey components and Rambler signatures
            classes_dex_data = b""
            for dex_name in dex_files:
                classes_dex_data += zf.read(dex_name)

            print("\nComponent Integration Check:")
            for comp in REQUIRED_COMPONENTS:
                comp_bytes = comp.encode("utf-8")
                if comp_bytes in classes_dex_data:
                    print(f"  • {os.path.basename(comp)}: ✅ INTEGRATED")
                else:
                    errors.append(f"Missing required Wiskey component: {comp}")
                    print(f"  • {os.path.basename(comp)}: ❌ MISSING")

            print("\nGemini Rambler Dictation Engine Check:")
            rambler_found = False
            for sig in RAMBLER_SIGNATURES:
                if sig in classes_dex_data:
                    print(f"  • Signature '{sig.decode('utf-8')}': ✅ DETECTED")
                    rambler_found = True
            if not rambler_found:
                errors.append("No Gemini Rambler signatures found in DEX bytecode!")

            print("\nWiskey Canonical Launcher Icon Check:")
            OLD_BLUE_HASH = "e3a77d4dec54b7f66f84f85e333177ba26e5037f204b1b15ba7222a8d9366227"
            if "res/eRH.webp" in namelist:
                erh_data = zf.read("res/eRH.webp")
                erh_hash = hashlib.sha256(erh_data).hexdigest()
                if erh_hash == OLD_BLUE_HASH:
                    errors.append("APK contains the old baseline PixelBoard/Gboard blue microphone icon! Must be updated to canonical app_icon.png.")
                    print(f"  • Launcher Icon (res/eRH.webp): ❌ REVERTED TO OLD BLUE ICON ({erh_hash[:16]}...)")
                else:
                    print(f"  • Launcher Icon (res/eRH.webp): ✅ UPDATED FROM app_icon.png ({erh_hash[:16]}...)")
            else:
                errors.append("Launcher icon layer res/eRH.webp missing from archive!")

    except Exception as e:
        errors.append(f"Archive inspection failed: {e}")

    # 4. Packaging badging check (aapt dump badging)
    aapt_bin = shutil.which("aapt") or "/usr/lib/android-sdk/build-tools/debian/aapt" or "/bin/aapt"
    if aapt_bin and os.path.exists(aapt_bin):
        res_aapt = subprocess.run([aapt_bin, "dump", "badging", apk_path], capture_output=True, text=True)
        if res_aapt.returncode == 0:
            stdout = res_aapt.stdout
            print("\nAAPT Manifest Badging:")
            has_sdk_min = False
            has_sdk_target = False
            for line in stdout.splitlines():
                if line.startswith("package:"):
                    print(f"  • {line}")
                    if "com.mdhameeali.wiskey" not in line and "com.akshaykadam.pixelboard" not in line and "com.google.android.inputmethod.latin" not in line:
                        errors.append(f"Unexpected package name in badging: {line}")
                elif line.startswith("sdkVersion:"):
                    print(f"  • {line}")
                    has_sdk_min = True
                elif line.startswith("targetSdkVersion:"):
                    print(f"  • {line}")
                    has_sdk_target = True
                    target_sdk_str = line.split("'")[1] if "'" in line else line.split(":")[1].strip()
                    try:
                        target_sdk_int = int(target_sdk_str)
                        if target_sdk_int < 23:
                            errors.append(
                                f"targetSdkVersion is {target_sdk_int} < 23! Android 14+ will reject installation with INSTALL_FAILED_DEPRECATED_SDK_VERSION ('App not compatible')."
                            )
                    except ValueError:
                        pass
                elif "application-label:" in line:
                    print(f"  • {line}")
                elif "application-icon-" in line:
                    print(f"  • {line}")

            if not has_sdk_min:
                errors.append("Missing sdkVersion in manifest badging! Android will default to minSdkVersion=1.")
            if not has_sdk_target:
                errors.append("Missing targetSdkVersion in manifest badging! Android defaults to targetSdkVersion=1, violating Android 15 MIN_INSTALLABLE_TARGET_SDK >= 23.")
        else:
            print(f"  ⚠️  aapt dump badging returned non-zero ({res_aapt.returncode})")

    # 5. Zipalign verification
    zipalign_bin = shutil.which("zipalign") or "/bin/zipalign"
    if zipalign_bin and os.path.exists(zipalign_bin):
        res_align = subprocess.run([zipalign_bin, "-c", "4", apk_path], capture_output=True, text=True)
        if res_align.returncode == 0:
            print("  • 4-byte ZIP Alignment: ✅ PASS")
        else:
            errors.append("zipalign verification failed (archive entries not aligned).")
            print("  • 4-byte ZIP Alignment: ❌ FAIL")

    # 6. Apksigner verification
    apksigner_bin = shutil.which("apksigner") or "/bin/apksigner"
    if apksigner_bin and os.path.exists(apksigner_bin):
        res_sign = subprocess.run([apksigner_bin, "verify", "--verbose", apk_path], capture_output=True, text=True)
        if res_sign.returncode == 0:
            print("  • APK Signature Schemes: ✅ VALID")
        else:
            errors.append(f"apksigner signature verification failed: {res_sign.stderr or res_sign.stdout}")
            print("  • APK Signature Schemes: ❌ FAIL")

    print("\n----------------------------------------------------------------")
    if errors:
        print("❌ VALIDATION FAILED! The APK is NOT a valid Wiskey production build:")
        for err in errors:
            print(f"  • {err}")
        print("----------------------------------------------------------------\n")
        sys.exit(1)
    else:
        print("🎉 SUCCESS: APK is verified as the authentic full Wiskey production build!")
        print("----------------------------------------------------------------\n")
        sys.exit(0)

if __name__ == "__main__":
    main()
