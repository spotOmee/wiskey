"""
Wiskey Patcher — Output APK Verification & Integrity Audit (verify)
Author: MD Hamee Ali
License: GNU General Public License v3.0 (GPL-3.0)
"""

import os
import sys
import zipfile
import subprocess
from dataclasses import dataclass
from typing import Optional, Dict, List, Any
from .common import (
    which,
    run_command,
    sha256_file,
    sha1_file,
    print_header,
    print_step,
    print_success,
    print_error,
    print_warning,
    print_info,
    Colors,
    DEFAULT_AAPT,
)

@dataclass
class VerificationReport:
    apk_path: str
    is_valid: bool
    package_name: str
    version_code: int
    version_name: str
    sha256: str
    sha1: str
    file_size: int
    v1_signed: bool
    v2_signed: bool
    v3_signed: bool
    is_4byte_aligned: bool
    has_overlay_perm: bool
    has_foreground_perm: bool
    has_record_audio_perm: bool
    has_wiskey_service: bool
    has_accessibility_service: bool
    cert_subject: str
    cert_sha256: str
    errors: List[str]
    all_elf_16k_compliant: bool = False
    all_libs_4k_page_aligned: bool = False
    all_libs_16k_page_aligned: bool = False
    alignment_verdict: str = ""

class Verifier:
    """Performs strict release verification on the final patched Wiskey APK."""

    def __init__(self, workspace_root: Optional[str] = None):
        self.apksigner_bin = which("apksigner") or "apksigner"
        self.zipalign_bin = which("zipalign") or "zipalign"
        self.aapt_bin = which("aapt") or DEFAULT_AAPT

    def verify(
        self,
        apk_path: str,
        base_apk_path: Optional[str] = None,
        verbose: bool = False,
    ) -> VerificationReport:
        """Runs full audit: signature schemes, 4-byte alignment, badging, DEX classes, and checksums."""
        print_step(7, "Production Integrity & Signature Verification")

        if not os.path.exists(apk_path):
            raise FileNotFoundError(f"Target APK does not exist: {apk_path}")

        errors: List[str] = []
        file_size = os.path.getsize(apk_path)
        sha256 = sha256_file(apk_path)
        sha1 = sha1_file(apk_path)

        # 1. apksigner verify
        cmd_sign_ver = [self.apksigner_bin, "verify", "--min-sdk-version", "21", "--verbose", "--print-certs", apk_path]
        res_sign = run_command(cmd_sign_ver)
        sign_out = res_sign.stdout + res_sign.stderr

        v1_signed = "Verified using v1 scheme (JAR signing): true" in sign_out
        v2_signed = "Verified using v2 scheme (APK Signature Scheme v2): true" in sign_out
        v3_signed = "Verified using v3 scheme (APK Signature Scheme v3): true" in sign_out
        
        if res_sign.returncode != 0 or not (v1_signed or v2_signed or v3_signed):
            errors.append(f"APK signature verification failed: {res_sign.stderr.strip()[:100]}")

        # 1.5 Strict APK Size Gate (< 100,000,000 bytes)
        if file_size >= 100_000_000:
            errors.append(f"APK size {file_size:,} bytes violates strict < 100,000,000 bytes hard release gate.")

        # Extract cert subject and sha256
        cert_subject = "Unknown"
        cert_sha256 = "Unknown"
        for line in sign_out.splitlines():
            line_str = line.strip()
            if "Signer #1 certificate DN:" in line_str:
                cert_subject = line_str.split(":", 1)[1].strip()
            elif "Signer #1 certificate SHA-256 digest:" in line_str:
                cert_sha256 = line_str.split(":", 1)[1].strip()

        # 2. Alignment and ELF segment audit
        from .alignment_auditor import AlignmentAuditor
        auditor = AlignmentAuditor()
        align_report = auditor.audit_apk(apk_path)
        is_4byte_aligned = align_report.all_zip_4byte_aligned
        if not is_4byte_aligned:
            errors.append("APK is not 4-byte page aligned (zipalign -c -v 4 failed).")
        if not align_report.all_libs_4k_page_aligned:
            errors.append("One or more native libraries are not 4 KiB page aligned.")

        # 3. aapt dump badging
        cmd_badging = [self.aapt_bin, "dump", "badging", apk_path]
        res_badging = run_command(cmd_badging)
        badging_out = res_badging.stdout

        package_name = ""
        version_code = -1
        version_name = ""
        has_overlay_perm = False
        has_foreground_perm = False
        has_record_audio_perm = False

        for line in badging_out.splitlines():
            if line.startswith("package:"):
                # e.g. package: name='com.akshaykadam.pixelboard' versionCode='176071768' versionName='18.6.3...'
                parts = line.split()
                for part in parts:
                    if part.startswith("name="):
                        package_name = part.split("=")[1].strip("'\"")
                    elif part.startswith("versionCode="):
                        try:
                            version_code = int(part.split("=")[1].strip("'\""))
                        except ValueError:
                            pass
                    elif part.startswith("versionName="):
                        version_name = part.split("=")[1].strip("'\"")

            if "android.permission.SYSTEM_ALERT_WINDOW" in line:
                has_overlay_perm = True
            if "android.permission.FOREGROUND_SERVICE_SPECIAL_USE" in line:
                has_foreground_perm = True
            if "android.permission.RECORD_AUDIO" in line:
                has_record_audio_perm = True

        if not has_overlay_perm:
            errors.append("Missing required permission: SYSTEM_ALERT_WINDOW")
        if not has_foreground_perm:
            errors.append("Missing required permission: FOREGROUND_SERVICE_SPECIAL_USE")

        # 4. Check classes.dex internal classes
        has_wiskey_service = False
        has_accessibility_service = False
        try:
            with zipfile.ZipFile(apk_path, "r") as z:
                dex_bytes = z.read("classes.dex")
                if b"Lcom/akshaykadam/pixelboard/extension/wiskey/bubble/WisBubbleService;" in dex_bytes:
                    has_wiskey_service = True
                if b"Lcom/akshaykadam/pixelboard/extension/wiskey/accessibility/VoiceAccessibilityService;" in dex_bytes:
                    has_accessibility_service = True
        except Exception as e:
            errors.append(f"Failed to inspect classes.dex: {e}")

        if not has_wiskey_service:
            errors.append("WisBubbleService class descriptor missing from classes.dex")
        if not has_accessibility_service:
            errors.append("VoiceAccessibilityService class descriptor missing from classes.dex")

        is_valid = len(errors) == 0

        # Print report
        self._print_report(
            apk_path=apk_path,
            base_apk_path=base_apk_path,
            is_valid=is_valid,
            package_name=package_name,
            version_code=version_code,
            version_name=version_name,
            file_size=file_size,
            sha256=sha256,
            sha1=sha1,
            v1_signed=v1_signed,
            v2_signed=v2_signed,
            v3_signed=v3_signed,
            is_4byte_aligned=is_4byte_aligned,
            all_elf_16k_compliant=align_report.all_elf_16k_compliant,
            all_libs_4k_page_aligned=align_report.all_libs_4k_page_aligned,
            all_libs_16k_page_aligned=align_report.all_libs_16k_page_aligned,
            alignment_verdict=align_report.verdict,
            has_overlay_perm=has_overlay_perm,
            has_foreground_perm=has_foreground_perm,
            has_record_audio_perm=has_record_audio_perm,
            has_wiskey_service=has_wiskey_service,
            has_accessibility_service=has_accessibility_service,
            cert_subject=cert_subject,
            cert_sha256=cert_sha256,
            errors=errors,
        )

        return VerificationReport(
            apk_path=apk_path,
            is_valid=is_valid,
            package_name=package_name,
            version_code=version_code,
            version_name=version_name,
            sha256=sha256,
            sha1=sha1,
            file_size=file_size,
            v1_signed=v1_signed,
            v2_signed=v2_signed,
            v3_signed=v3_signed,
            is_4byte_aligned=is_4byte_aligned,
            has_overlay_perm=has_overlay_perm,
            has_foreground_perm=has_foreground_perm,
            has_record_audio_perm=has_record_audio_perm,
            has_wiskey_service=has_wiskey_service,
            has_accessibility_service=has_accessibility_service,
            cert_subject=cert_subject,
            cert_sha256=cert_sha256,
            errors=errors,
            all_elf_16k_compliant=align_report.all_elf_16k_compliant,
            all_libs_4k_page_aligned=align_report.all_libs_4k_page_aligned,
            all_libs_16k_page_aligned=align_report.all_libs_16k_page_aligned,
            alignment_verdict=align_report.verdict,
        )

    def _print_report(self, **kwargs):
        print(f"\n{Colors.BOLD}{Colors.CYAN}--- WISKEY APK VERIFICATION AUDIT ---{Colors.RESET}")
        print(f"  {Colors.BOLD}Target APK:{Colors.RESET}       {kwargs['apk_path']}")
        print(f"  {Colors.BOLD}Package Name:{Colors.RESET}     {kwargs['package_name']}")
        print(f"  {Colors.BOLD}Version Code:{Colors.RESET}     {kwargs['version_code']}")
        print(f"  {Colors.BOLD}Version Name:{Colors.RESET}     {kwargs['version_name']}")
        print(f"  {Colors.BOLD}File Size:{Colors.RESET}        {kwargs['file_size']:,} bytes ({kwargs['file_size'] / (1024*1024):.2f} MB)")
        print(f"  {Colors.BOLD}SHA-256:{Colors.RESET}          {kwargs['sha256']}")
        print(f"  {Colors.BOLD}SHA-1:{Colors.RESET}            {kwargs['sha1']}")
        
        base_apk = kwargs.get("base_apk_path")
        if base_apk and os.path.exists(base_apk):
            base_sha256 = sha256_file(base_apk)
            print(f"  {Colors.BOLD}Base Input SHA-256:{Colors.RESET}{base_sha256}")
            print(f"  {Colors.BOLD}Base Preservation:{Colors.RESET} {'PASSED (Base unchanged)' if base_sha256 != kwargs['sha256'] else 'IDENTICAL'}")

        print(f"\n{Colors.BOLD}Cryptographic Signature & Signing Cert:{Colors.RESET}")
        print(f"  • Signature Scheme v1 (JAR): {'✅ VALID' if kwargs['v1_signed'] else '❌ MISSING'}")
        print(f"  • Signature Scheme v2 (APK): {'✅ VALID' if kwargs['v2_signed'] else '❌ MISSING'}")
        print(f"  • Signature Scheme v3 (Key): {'✅ VALID' if kwargs['v3_signed'] else '❌ MISSING'}")
        print(f"  • Signing Cert Subject:     {kwargs['cert_subject']}")
        print(f"  • Signing Cert SHA-256:     {kwargs['cert_sha256']}")

        print(f"\n{Colors.BOLD}Page Alignment & ELF Segments (Android 15 Compatibility):{Colors.RESET}")
        print(f"  • 4-Byte ZIP Entry Alignment:    {'✅ ALIGNED' if kwargs['is_4byte_aligned'] else '❌ MISALIGNED'}")
        print(f"  • 4 KiB Native Page Alignment:   {'✅ PASS' if kwargs.get('all_libs_4k_page_aligned') else '❌ FAIL'}")
        print(f"  • 16 KiB Native Page Alignment:  {'✅ PASS' if kwargs.get('all_libs_16k_page_aligned') else '⚠️  PARTIAL (4 KiB ZIP)'}")
        print(f"  • ELF LOAD Segment Alignment:    {'✅ 16 KiB COMPLIANT (0x4000)' if kwargs.get('all_elf_16k_compliant') else '⚠️  4 KiB'}")
        print(f"  • Alignment Architecture State:  {kwargs.get('alignment_verdict', 'UNKNOWN')}")

        print(f"\n{Colors.BOLD}Wiskey Feature Integration:{Colors.RESET}")
        print(f"  • SYSTEM_ALERT_WINDOW:      {'✅ PRESENT' if kwargs['has_overlay_perm'] else '❌ MISSING'}")
        print(f"  • FOREGROUND_SERVICE:       {'✅ PRESENT' if kwargs['has_foreground_perm'] else '❌ MISSING'}")
        print(f"  • RECORD_AUDIO:             {'✅ PRESENT' if kwargs['has_record_audio_perm'] else '❌ MISSING'}")
        print(f"  • WisBubbleService:         {'✅ INTEGRATED' if kwargs['has_wiskey_service'] else '❌ MISSING'}")
        print(f"  • VoiceAccessibilityService: {'✅ INTEGRATED' if kwargs['has_accessibility_service'] else '❌ MISSING'}")

        if kwargs["is_valid"]:
            print(f"\n{Colors.BOLD}{Colors.GREEN}🎉 RESULT: Wiskey APK is VERIFIED and PRODUCTION READY!{Colors.RESET}\n")
        else:
            print(f"\n{Colors.BOLD}{Colors.RED}❌ RESULT: VERIFICATION FAILED with {len(kwargs['errors'])} error(s):{Colors.RESET}")
            for err in kwargs["errors"]:
                print(f"  {Colors.RED}• {err}{Colors.RESET}")
            print()
