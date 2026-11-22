"""
Wiskey Patcher — Manifest Injection & APK Rebuild Engine
Author: MD Hamee Ali
License: GNU General Public License v3.0 (GPL-3.0)
"""

import os
import re
import sys
import shutil
import zipfile
import subprocess
from typing import Dict, List, Optional, Any
from .common import (
    which,
    run_command,
    print_step,
    print_success,
    print_error,
    print_warning,
    print_info,
    DEFAULT_ANDROID_JAR,
    DEFAULT_AAPT2,
    ICON_RESOURCE_MAP,
    resolve_icons_dir,
)
from .settings_patcher import patch_binary_settings_xml

class Builder:
    """Handles AndroidManifest permission/service injection, aapt2 compilation, and APK repackaging."""

    def __init__(self, workspace_root: Optional[str] = None):
        if workspace_root:
            self.workspace_root = os.path.abspath(workspace_root)
        else:
            self.workspace_root = os.path.abspath(
                os.path.join(os.path.dirname(__file__), "..")
            )
        self.aapt2_bin = which("aapt2") or DEFAULT_AAPT2
        self.apktool_bin = which("apktool") or "apktool"
        self.android_jar = DEFAULT_ANDROID_JAR
        self.icons_dir = resolve_icons_dir(self.workspace_root)

    def inject_manifest(self, base_apk: str, work_dir: str) -> bytes:
        """
        Decodes base APK manifest, injects SYSTEM_ALERT_WINDOW, FOREGROUND_SERVICE_SPECIAL_USE,
        WisBubbleService, VoiceAccessibilityService, and compiles with aapt2 link.
        Returns binary AndroidManifest.xml bytes.
        """
        print_step(3, "Manifest Injection & AAPT2 Compilation")

        decoded_dir = os.path.join(work_dir, "manifest_decoded")
        manifest_xml_path = os.path.join(decoded_dir, "AndroidManifest.xml")

        # 1. Decode manifest via apktool
        print_info("Decoding base APK AndroidManifest.xml...")
        if not os.path.exists(manifest_xml_path):
            cmd_apktool = [self.apktool_bin, "d", "-s", "-f", base_apk, "-o", decoded_dir]
            res_apktool = run_command(cmd_apktool)
            if res_apktool.returncode != 0:
                # If apktool fails, check if an existing decoded manifest exists
                cached_manifest = "/tmp/wiskey_apk_decoded/AndroidManifest.xml"
                if os.path.exists(cached_manifest):
                    os.makedirs(decoded_dir, exist_ok=True)
                    shutil.copyfile(cached_manifest, manifest_xml_path)
                else:
                    raise RuntimeError(f"Failed to decode AndroidManifest.xml via apktool: {res_apktool.stderr}")

        with open(manifest_xml_path, "r", encoding="utf-8") as f:
            manifest_content = f.read()

        # 2. Apply Wiskey branding & Universal APK conversion
        manifest_content = manifest_content.replace('android:label="PixelBoard"', 'android:label="Wiskey"')
        manifest_content = manifest_content.replace('android:label="PixelBoard Settings"', 'android:label="Wiskey Settings"')
        manifest_content = manifest_content.replace('android:label="PixelBoard Spell Checker"', 'android:label="Wiskey Spell Checker"')

        # Clean split APK requirements so the output functions as a universal standalone APK
        manifest_content = manifest_content.replace('android:isSplitRequired="true"', 'android:isSplitRequired="false"')
        manifest_content = manifest_content.replace('android:isolatedSplits="true"', 'android:isolatedSplits="false"')
        manifest_content = re.sub(r'\s*split="[^"]*"', '', manifest_content)
        manifest_content = re.sub(r'\s*android:requiredSplitTypes="[^"]*"', '', manifest_content)
        manifest_content = re.sub(r'\s*android:splitTypes="[^"]*"', '', manifest_content)

        # Enforce android:extractNativeLibs="true" for compressed native library packaging
        manifest_content = manifest_content.replace('android:extractNativeLibs="false"', 'android:extractNativeLibs="true"')

        # 3. Inject SDK Constraints and Permissions
        sdk_and_perms = []
        if "<uses-sdk" not in manifest_content:
            sdk_and_perms.append('    <uses-sdk android:minSdkVersion="29" android:targetSdkVersion="34"/>')
        if "android.permission.SYSTEM_ALERT_WINDOW" not in manifest_content:
            sdk_and_perms.append('    <uses-permission android:name="android.permission.SYSTEM_ALERT_WINDOW"/>')
        if "android.permission.FOREGROUND_SERVICE_SPECIAL_USE" not in manifest_content:
            sdk_and_perms.append('    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_SPECIAL_USE"/>')
        if "android.permission.FOREGROUND_SERVICE_MICROPHONE" not in manifest_content:
            sdk_and_perms.append('    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_MICROPHONE"/>')
        if "android.permission.RECORD_AUDIO" not in manifest_content:
            sdk_and_perms.append('    <uses-permission android:name="android.permission.RECORD_AUDIO"/>')
        if "android.permission.POST_NOTIFICATIONS" not in manifest_content:
            sdk_and_perms.append('    <uses-permission android:name="android.permission.POST_NOTIFICATIONS"/>')

        if sdk_and_perms:
            sdk_perms_block = "\n".join(sdk_and_perms) + "\n"
            manifest_content = manifest_content.replace("<application", sdk_perms_block + "    <application", 1)

        # 4. Inject WisBubbleService, VoiceAccessibilityService, and WisPermissionActivity
        wis_service_tag = """        <service android:enabled="true" android:exported="false" android:foregroundServiceType="specialUse|microphone" android:name="com.akshaykadam.pixelboard.extension.wiskey.bubble.WisBubbleService">
            <property android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE" android:value="Floating voice dictation bubble for accessibility and multimodal text input"/>
        </service>
        <service android:name="com.akshaykadam.pixelboard.extension.wiskey.accessibility.VoiceAccessibilityService"
                 android:permission="android.permission.BIND_ACCESSIBILITY_SERVICE"
                 android:label="Wiskey Voice Service"
                 android:exported="true">
            <intent-filter>
                <action android:name="android.accessibilityservice.AccessibilityService" />
            </intent-filter>
        </service>
        <activity android:name="com.akshaykadam.pixelboard.extension.wiskey.permission.WisPermissionActivity"
                  android:theme="@android:style/Theme.Translucent.NoTitleBar"
                  android:excludeFromRecents="true"
                  android:exported="false"
                  android:taskAffinity=""
                  android:configChanges="orientation|screenSize|keyboardHidden"/>
"""
        if "WisBubbleService" not in manifest_content:
            # Anchor near LatinIME or application tag
            if '<service android:directBootAware="true" android:exported="true" android:name="com.android.inputmethod.latin.LatinIME"' in manifest_content:
                manifest_content = manifest_content.replace(
                    '<service android:directBootAware="true" android:exported="true" android:name="com.android.inputmethod.latin.LatinIME"',
                    wis_service_tag + '        <service android:directBootAware="true" android:exported="true" android:name="com.android.inputmethod.latin.LatinIME"',
                    1,
                )
            else:
                # Fallback: append inside application tag
                manifest_content = manifest_content.replace("</application>", wis_service_tag + "    </application>", 1)

        # 5. Side-by-Side Coexistence: Migrate component authorities, permissions, and metadata
        # to com.mdhameeali.wiskey so Wiskey installs alongside PixelBoard without signature or provider collisions.
        for old_pkg in ("com.akshaykadam.pixelboard", "com.google.android.inputmethod.latin"):
            manifest_content = manifest_content.replace(f"{old_pkg}.permission.", "com.mdhameeali.wiskey.permission.")
            manifest_content = manifest_content.replace(f"{old_pkg}.pixelbundle.RECEIVER", "com.mdhameeali.wiskey.pixelbundle.RECEIVER")
            manifest_content = manifest_content.replace(f"{old_pkg}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION", "com.mdhameeali.wiskey.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION")
            manifest_content = manifest_content.replace(f'android:authorities="{old_pkg}', 'android:authorities="com.mdhameeali.wiskey')
            manifest_content = manifest_content.replace(f"deeplink.{old_pkg}", "deeplink.com.mdhameeali.wiskey")
            manifest_content = manifest_content.replace(f"com.google.android.gms.phenotype.registration.binarypb:{old_pkg}", "com.google.android.gms.phenotype.registration.binarypb:com.mdhameeali.wiskey")
            manifest_content = manifest_content.replace(f"com.google.android.gms.phenotype.registration.xml:{old_pkg}", "com.google.android.gms.phenotype.registration.xml:com.mdhameeali.wiskey")

        modified_manifest_path = os.path.join(work_dir, "AndroidManifest.xml")
        with open(modified_manifest_path, "w", encoding="utf-8") as f:
            f.write(manifest_content)

        print_success("Injected SYSTEM_ALERT_WINDOW, WisBubbleService, and VoiceAccessibilityService")
        print_success("Migrated authorities and custom permissions to com.mdhameeali.wiskey (side-by-side mode)")

        # 6. Compile binary manifest with aapt2 link using --rename-manifest-package
        manifest_apk = os.path.join(work_dir, "manifest_out.apk")
        aapt2_cmd = [
            self.aapt2_bin, "link",
            "-I", base_apk,
            "-I", self.android_jar,
            "--min-sdk-version", "29",
            "--target-sdk-version", "34",
            "--version-code", "176071768",
            "--version-name", "18.6.3.1002251336-release-arm64-v8a",
            "--rename-manifest-package", "com.mdhameeali.wiskey",
            "--manifest", modified_manifest_path,
            "-o", manifest_apk,
        ]
        print_info("Compiling binary AndroidManifest.xml with aapt2 link...")
        res_aapt2 = run_command(aapt2_cmd)
        if res_aapt2.returncode != 0:
            raise RuntimeError(f"aapt2 link failed: {res_aapt2.stderr}")

        with zipfile.ZipFile(manifest_apk, "r") as z:
            binary_manifest = z.read("AndroidManifest.xml")

        print_success(f"Compiled binary AndroidManifest.xml ({len(binary_manifest):,} bytes)")
        return binary_manifest

    def package_apk(
        self,
        base_apk: str,
        merged_classes_dex: str,
        binary_manifest: bytes,
        output_raw_apk: str,
        icons_dir: Optional[str] = None,
    ) -> str:
        """
        Assembles intermediate unsigned APK from base resources, merged classes.dex,
        and new binary AndroidManifest.xml while stripping stale signature blocks.
        """
        print_step(4, "Intermediate APK Assembly")
        os.makedirs(os.path.dirname(os.path.abspath(output_raw_apk)), exist_ok=True)

        print_info(f"Packaging APK from base {os.path.basename(base_apk)}...")
        skipped_sigs = 0
        total_entries = 0
        updated_icons = 0

        target_icons_dir = icons_dir or self.icons_dir

        with zipfile.ZipFile(base_apk, "r") as zin:
            with zipfile.ZipFile(output_raw_apk, "w", compression=zipfile.ZIP_DEFLATED) as zout:
                for item in zin.infolist():
                    total_entries += 1
                    # Skip old classes.dex, AndroidManifest.xml, and old META-INF signatures
                    if item.filename in ("classes.dex", "AndroidManifest.xml"):
                        continue
                    if item.filename.startswith("META-INF/") and (
                        item.filename.endswith(".SF")
                        or item.filename.endswith(".RSA")
                        or item.filename.endswith(".MF")
                    ):
                        skipped_sigs += 1
                        continue

                    # Replace old launcher icons with Wiskey canonical app_icon.png assets
                    if item.filename in ICON_RESOURCE_MAP and target_icons_dir and os.path.exists(target_icons_dir):
                        replacement_icon = os.path.join(target_icons_dir, ICON_RESOURCE_MAP[item.filename])
                        if os.path.exists(replacement_icon):
                            with open(replacement_icon, "rb") as f_icon:
                                zout.writestr(item, f_icon.read())
                            updated_icons += 1
                            continue

                    # Patch binary XML settings menus: relocate Whisper entry and remove updates entry
                    if item.filename in ("res/B_o.xml", "res/IeH.xml"):
                        try:
                            orig_xml = zin.read(item.filename)
                            patched_xml = patch_binary_settings_xml(orig_xml)
                            zout.writestr(item, patched_xml)
                            continue
                        except Exception as e:
                            print_warning(f"Failed to patch {item.filename}: {e}")

                    # Compress native libraries (.so) using ZIP_DEFLATED to satisfy
                    # the strict < 100 MB (target <= 95 MB) release gate contract
                    if item.filename.startswith("lib/") and item.filename.endswith(".so"):
                        zinfo = zipfile.ZipInfo(item.filename, item.date_time)
                        zinfo.compress_type = zipfile.ZIP_DEFLATED
                        zout.writestr(zinfo, zin.read(item.filename), compress_type=zipfile.ZIP_DEFLATED)
                        continue

                    # Copy original entry preserving compression and attributes
                    zout.writestr(item, zin.read(item.filename))

                # Inject updated classes.dex
                with open(merged_classes_dex, "rb") as f_dex:
                    zout.writestr("classes.dex", f_dex.read())

                # Inject updated binary AndroidManifest.xml
                zout.writestr("AndroidManifest.xml", binary_manifest)

                # Inject Wiskey asset icons (90893.png and app_icon.png)
                asset_90893 = os.path.join(self.workspace_root, "90893.png")
                if not os.path.exists(asset_90893):
                    asset_90893 = os.path.join(self.workspace_root, "assets", "app_icon.png")
                if os.path.exists(asset_90893):
                    with open(asset_90893, "rb") as f_asset:
                        asset_data = f_asset.read()
                        zout.writestr("assets/90893.png", asset_data)
                        zout.writestr("assets/app_icon.png", asset_data)

        out_size = os.path.getsize(output_raw_apk)
        print_success(f"Intermediate APK assembled: {output_raw_apk} ({out_size:,} bytes)")
        print_info(f"Processed {total_entries} archive entries (stripped {skipped_sigs} signatures, injected {updated_icons} Wiskey icons)")
        return output_raw_apk
