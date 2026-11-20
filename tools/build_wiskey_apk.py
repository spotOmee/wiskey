#!/usr/bin/env python3
import os
import sys
import shutil
import zipfile
import subprocess
import xml.etree.ElementTree as ET

BASE_DIR = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
INPUT_APK = "/storage/emulated/0/agy/key/PixelBoard-1.3.5.apk"
OUTPUT_DIR = os.path.join(BASE_DIR, "output")
FINAL_APK = os.path.join(OUTPUT_DIR, "Wiskey.apk")

KEYSTORE_PATH = os.path.join(BASE_DIR, "tools/patcher-data/pixelboard.keystore")
ANDROID_JAR = "/home/tools/android.jar"
R8_JAR = "/home/tools/r8.jar"

WORK_DIR = "/tmp/wiskey_full_build"

def run_cmd(cmd, desc=""):
    print(f"⚙️  {desc}...")
    res = subprocess.run(cmd, shell=isinstance(cmd, str), capture_output=True, text=True)
    if res.returncode != 0:
        print(f"❌ Failed: {desc}")
        print("STDERR:\n", res.stderr)
        print("STDOUT:\n", res.stdout)
        sys.exit(1)
    return res

def main():
    print("==================================================")
    print("      🎹 WISKEY — Master APK Build Pipeline       ")
    print("      Author: MD Hamee Ali                        ")
    print("      Foundation: PixelBoard & Google Gboard       ")
    print("==================================================")

    os.makedirs(OUTPUT_DIR, exist_ok=True)
    if os.path.exists(WORK_DIR):
        shutil.rmtree(WORK_DIR)
    os.makedirs(WORK_DIR, exist_ok=True)

    # Step 1: Build Wiskey Extension Classes to DEX
    print("\n--- Step 1: Compiling Wiskey Extension Source ---")
    run_cmd(["python3", os.path.join(BASE_DIR, "tools/build_wiskey_extension.py")], "Building Wiskey extension")

    ext_dex = "/tmp/wiskey_build/out_dex/classes.dex"
    if not os.path.exists(ext_dex):
        print(f"❌ Error: Extension dex not found at {ext_dex}")
        sys.exit(1)

    # Step 2: Merge Wiskey Extension into Baseline classes.dex via Smali
    print("\n--- Step 2: Merging Wiskey Code into Base classes.dex ---")
    orig_classes_dex = os.path.join(WORK_DIR, "orig_classes.dex")
    with zipfile.ZipFile(INPUT_APK, "r") as z:
        with open(orig_classes_dex, "wb") as f:
            f.write(z.read("classes.dex"))

    smali_orig = os.path.join(WORK_DIR, "smali_orig")
    smali_wiskey = os.path.join(WORK_DIR, "smali_wiskey")

    run_cmd(["baksmali", "d", orig_classes_dex, "-o", smali_orig], "Disassembling baseline classes.dex")
    run_cmd(["baksmali", "d", ext_dex, "-o", smali_wiskey], "Disassembling Wiskey extension classes.dex")

    # Replace com/akshaykadam/pixelboard with Wiskey version
    target_pkg_dir = os.path.join(smali_orig, "com/akshaykadam/pixelboard")
    if os.path.exists(target_pkg_dir):
        shutil.rmtree(target_pkg_dir)

    src_pkg_dir = os.path.join(smali_wiskey, "com/akshaykadam/pixelboard")
    os.makedirs(os.path.dirname(target_pkg_dir), exist_ok=True)
    shutil.copytree(src_pkg_dir, target_pkg_dir)

    merged_classes_dex = os.path.join(WORK_DIR, "merged_classes.dex")
    run_cmd(["smali", "a", smali_orig, "-o", merged_classes_dex], "Assembling merged classes.dex with smali")
    print(f"✅ Merged classes.dex assembled: {os.path.getsize(merged_classes_dex):,} bytes")

    # Step 3: Prepare AndroidManifest.xml
    print("\n--- Step 3: Compiling AndroidManifest.xml for Wiskey ---")
    manifest_xml_path = "/tmp/wiskey_apk_decoded/AndroidManifest.xml"
    if not os.path.exists(manifest_xml_path):
        run_cmd(f"apktool d -s -f {INPUT_APK} -o /tmp/wiskey_apk_decoded", "Decoding APK Manifest")

    with open(manifest_xml_path, "r", encoding="utf-8") as f:
        manifest_content = f.read()

    # Apply Wiskey branding
    manifest_content = manifest_content.replace('android:label="PixelBoard"', 'android:label="Wiskey"')
    manifest_content = manifest_content.replace('android:label="PixelBoard Settings"', 'android:label="Wiskey Settings"')
    manifest_content = manifest_content.replace('android:label="PixelBoard Spell Checker"', 'android:label="Wiskey Spell Checker"')

    # Add SYSTEM_ALERT_WINDOW and FOREGROUND_SERVICE_SPECIAL_USE if not present
    if "android.permission.SYSTEM_ALERT_WINDOW" not in manifest_content:
        perms = """    <uses-permission android:name="android.permission.SYSTEM_ALERT_WINDOW"/>
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_SPECIAL_USE"/>
"""
        manifest_content = manifest_content.replace("<application", perms + "    <application", 1)

    # Add WisBubbleService and VoiceAccessibilityService
    wis_service_tag = """        <service android:enabled="true" android:exported="false" android:foregroundServiceType="specialUse" android:name="com.akshaykadam.pixelboard.extension.wiskey.bubble.WisBubbleService"/>
        <service android:name="com.akshaykadam.pixelboard.extension.wiskey.accessibility.VoiceAccessibilityService"
                 android:permission="android.permission.BIND_ACCESSIBILITY_SERVICE"
                 android:label="Wiskey Voice Service"
                 android:exported="true">
            <intent-filter>
                <action android:name="android.accessibilityservice.AccessibilityService" />
            </intent-filter>
        </service>
"""
    if "WisBubbleService" not in manifest_content:
        manifest_content = manifest_content.replace(
            '<service android:directBootAware="true" android:exported="true" android:name="com.android.inputmethod.latin.LatinIME"',
            wis_service_tag + '        <service android:directBootAware="true" android:exported="true" android:name="com.android.inputmethod.latin.LatinIME"',
            1
        )

    modified_manifest_path = os.path.join(WORK_DIR, "AndroidManifest.xml")
    with open(modified_manifest_path, "w", encoding="utf-8") as f:
        f.write(manifest_content)

    manifest_apk = os.path.join(WORK_DIR, "manifest_out.apk")
    aapt2_cmd = [
        "/usr/lib/android-sdk/build-tools/debian/aapt2", "link",
        "-I", INPUT_APK,
        "-I", ANDROID_JAR,
        "--version-code", "176071768",
        "--version-name", "18.6.3.1002251336-release-arm64-v8a",
        "--manifest", modified_manifest_path,
        "-o", manifest_apk
    ]
    run_cmd(aapt2_cmd, "Compiling binary AndroidManifest.xml with aapt2")

    with zipfile.ZipFile(manifest_apk, "r") as z:
        binary_manifest = z.read("AndroidManifest.xml")

    # Step 4: Package intermediate APK
    print("\n--- Step 4: Packaging Intermediate APK ---")
    raw_apk = os.path.join(WORK_DIR, "raw_wiskey.apk")
    with zipfile.ZipFile(INPUT_APK, "r") as zin:
        with zipfile.ZipFile(raw_apk, "w", compression=zipfile.ZIP_DEFLATED) as zout:
            for item in zin.infolist():
                # Skip old classes.dex, AndroidManifest.xml, and META-INF signatures
                if item.filename == "classes.dex" or item.filename == "AndroidManifest.xml":
                    continue
                if item.filename.startswith("META-INF/") and (
                    item.filename.endswith(".SF")
                    or item.filename.endswith(".RSA")
                    or item.filename.endswith(".MF")
                ):
                    continue
                zout.writestr(item, zin.read(item.filename))

            # Add updated classes.dex
            with open(merged_classes_dex, "rb") as f:
                zout.writestr("classes.dex", f.read())

            # Add updated AndroidManifest.xml
            zout.writestr("AndroidManifest.xml", binary_manifest)

    print(f"✅ Intermediate APK created: {os.path.getsize(raw_apk):,} bytes")

    # Step 5: Align and Sign APK
    print("\n--- Step 5: Aligning and Signing APK ---")
    aligned_apk = os.path.join(WORK_DIR, "aligned_wiskey.apk")
    run_cmd(["zipalign", "-f", "-p", "4", raw_apk, aligned_apk], "Running zipalign (4-byte page aligned)")

    # Ensure keystore exists
    os.makedirs(os.path.dirname(KEYSTORE_PATH), exist_ok=True)
    if not os.path.exists(KEYSTORE_PATH):
        print("🔑 Generating release keystore...")
        subprocess.run([
            "keytool", "-genkeypair",
            "-keystore", KEYSTORE_PATH,
            "-alias", "pixelboard",
            "-keyalg", "RSA",
            "-keysize", "2048",
            "-validity", "10000",
            "-storepass", "pixelboard",
            "-keypass", "pixelboard",
            "-dname", "CN=Wiskey, OU=Wiskey, O=MD Hamee Ali, L=Unknown, ST=Unknown, C=US"
        ], check=True)

    sign_cmd = [
        "apksigner", "sign",
        "--ks", KEYSTORE_PATH,
        "--ks-pass", "pass:pixelboard",
        "--key-pass", "pass:pixelboard",
        "--ks-key-alias", "pixelboard",
        aligned_apk
    ]
    run_cmd(sign_cmd, "Signing APK with apksigner (v1, v2, v3 schemes)")

    run_cmd(["apksigner", "verify", aligned_apk], "Verifying APK signature")

    shutil.copyfile(aligned_apk, FINAL_APK)
    root_apk = os.path.join(BASE_DIR, "Wiskey.apk")
    debug_apk_dir = os.path.join(BASE_DIR, "app/build/outputs/apk/debug")
    os.makedirs(debug_apk_dir, exist_ok=True)
    shutil.copyfile(aligned_apk, root_apk)
    shutil.copyfile(aligned_apk, os.path.join(debug_apk_dir, "Wiskey.apk"))
    shutil.copyfile(aligned_apk, os.path.join(debug_apk_dir, "app-debug.apk"))
    print(f"\n🎉 Successfully created: {FINAL_APK} ({os.path.getsize(FINAL_APK):,} bytes)")

    # Step 6: Verify badging
    print("\n--- Step 6: Verifying APK Badging ---")
    res_badging = subprocess.run(["aapt", "dump", "badging", FINAL_APK], capture_output=True, text=True)
    for line in res_badging.stdout.splitlines():
        if any(k in line for k in ["package:", "application-label:", "uses-permission: name='android.permission.SYSTEM_ALERT_WINDOW'", "uses-permission: name='android.permission.RECORD_AUDIO'"]):
            print("  ", line)

    print("\n==================================================")
    print("      ✅ WISKEY APK BUILD COMPLETE!              ")
    print(f"      Saved to: {FINAL_APK}")
    print("==================================================")

if __name__ == "__main__":
    main()
