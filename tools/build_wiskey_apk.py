#!/usr/bin/env python3
"""
WISKEY — Master APK Build Pipeline Delegator
Author: MD Hamee Ali
Foundation: PixelBoard (Akshay Kadam) & Google Gboard 18.6.3
Voice Engine: Google Gemini Rambler
License: GNU General Public License v3.0 (GPL-3.0)

A streamlined, single-source-of-truth build entrypoint that orchestrates
the modular wiskey_patcher engine (disassembly, manifest injection,
canonical icon replacement, zipalign, apksigner, and verification).
"""

import os
import sys
import shutil
import subprocess

BASE_DIR = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
if BASE_DIR not in sys.path:
    sys.path.insert(0, BASE_DIR)

from wiskey_patcher.common import (
    print_header,
    print_step,
    print_success,
    print_error,
    print_warning,
    print_info,
    Colors,
)
from wiskey_patcher import (
    PatcherEngine,
    Builder,
    Signer,
    KeystoreConfig,
    Verifier,
)

INPUT_APK = os.environ.get("INPUT_APK") or (
    "/storage/emulated/0/agy/key/PixelBoard-1.3.5.apk"
    if os.path.exists("/storage/emulated/0/agy/key/PixelBoard-1.3.5.apk")
    else os.path.join(BASE_DIR, "backups/pixelboard_baseline/PixelBoard-1.3.5.apk")
)
OUTPUT_DIR = os.path.join(BASE_DIR, "output")
FINAL_APK = os.path.join(OUTPUT_DIR, "Wiskey.apk")
ROOT_APK = os.path.join(BASE_DIR, "Wiskey.apk")

KEYSTORE_PATH = os.environ.get("WISKEY_KEYSTORE_PATH")
KEYSTORE_PASS = os.environ.get("WISKEY_STOREPASS")
KEY_PASS = os.environ.get("WISKEY_KEYPASS")
KEY_ALIAS = os.environ.get("WISKEY_KEY_ALIAS")

WORK_DIR = "/tmp/wiskey_full_build"


def main():
    print_header("Master APK Build Pipeline")
    print_info(f"Target Base Source: {INPUT_APK}")
    print_info(f"Target Output APK:  {FINAL_APK}")

    if not os.path.exists(INPUT_APK):
        print_error(f"Base APK not found at: {INPUT_APK}")
        sys.exit(1)

    os.makedirs(OUTPUT_DIR, exist_ok=True)
    if os.path.exists(WORK_DIR):
        shutil.rmtree(WORK_DIR)
    os.makedirs(WORK_DIR, exist_ok=True)

    try:
        # Step 1: Disassemble, Merge Wiskey Extension, and Inject Rambler Hook
        engine = PatcherEngine(workspace_root=BASE_DIR)
        patch_res = engine.apply_patch(
            base_apk=INPUT_APK,
            work_dir=WORK_DIR,
        )

        # Step 2: Inject AndroidManifest & Compile Binary XML
        builder = Builder(workspace_root=BASE_DIR)
        binary_manifest = builder.inject_manifest(
            base_apk=INPUT_APK,
            work_dir=WORK_DIR,
        )

        # Step 3: Package Intermediate APK with Canonical Icons
        raw_apk = os.path.join(WORK_DIR, "raw_wiskey.apk")
        builder.package_apk(
            base_apk=INPUT_APK,
            merged_classes_dex=patch_res["merged_dex_path"],
            binary_manifest=binary_manifest,
            output_raw_apk=raw_apk,
        )

        # Step 4: Page Alignment & Cryptographic Signing
        signer = Signer(workspace_root=BASE_DIR)
        aligned_apk = os.path.join(WORK_DIR, "aligned_wiskey.apk")
        signer.align(raw_apk, aligned_apk)

        ks_config = signer.ensure_keystore(
            keystore_path=os.environ.get("WISKEY_KEYSTORE_PATH"),
            key_alias=os.environ.get("WISKEY_KEY_ALIAS"),
            store_pass=os.environ.get("WISKEY_STOREPASS"),
            key_pass=os.environ.get("WISKEY_KEYPASS"),
        )
        signer.sign(aligned_apk, ks_config, output_apk=FINAL_APK)

        # Mirror output to repo root for backward compatibility
        shutil.copyfile(FINAL_APK, ROOT_APK)
        print_success(f"Production APK mirrored to: {ROOT_APK}")

        # Step 5: Full Production Integrity Verification
        print_step(6, "Full Production Verification Audit")
        verifier = Verifier(workspace_root=BASE_DIR)
        report = verifier.verify(FINAL_APK, base_apk_path=INPUT_APK)

        # Print Badging Summary
        res_badging = subprocess.run(["aapt", "dump", "badging", FINAL_APK], capture_output=True, text=True)
        if res_badging.returncode == 0:
            print_info("AAPT Badging Audit:")
            for line in res_badging.stdout.splitlines():
                if any(k in line for k in ["package:", "application-label:", "uses-permission: name='android.permission.SYSTEM_ALERT_WINDOW'", "uses-permission: name='android.permission.RECORD_AUDIO'"]):
                    print(f"    {line}")

        if not report.is_valid:
            print_error("Build completed but verification audit detected anomalies.")
            sys.exit(1)

        print(f"\n{Colors.BOLD}{Colors.GREEN}{'=' * 64}{Colors.RESET}")
        print(f"{Colors.BOLD}{Colors.GREEN}   🎉 WISKEY MASTER BUILD COMPLETE & VERIFIED!{Colors.RESET}")
        print(f"   Output:    {FINAL_APK}")
        print(f"   Size:      {report.file_size:,} bytes")
        print(f"   SHA-256:   {report.sha256}")
        print(f"{Colors.BOLD}{Colors.GREEN}{'=' * 64}{Colors.RESET}\n")

    except Exception as e:
        print_error(f"Master APK build pipeline failed: {e}")
        import traceback
        traceback.print_exc()
        sys.exit(1)


if __name__ == "__main__":
    main()
