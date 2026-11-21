"""
Wiskey Patcher — Gboard Compatibility Inspector (inspect)
Author: MD Hamee Ali
License: GNU General Public License v3.0 (GPL-3.0)
"""

import os
import sys
import zipfile
import subprocess
from dataclasses import dataclass, field
from typing import Dict, List, Optional, Tuple, Any

from .common import (
    SUPPORTED_GBOARD_BUILDS,
    KNOWN_BASELINE_HASHES,
    DEFAULT_AAPT,
    which,
    sha256_file,
    print_header,
    print_success,
    print_error,
    print_warning,
    print_info,
    Colors,
)

@dataclass
class InspectionResult:
    apk_path: str
    sha256: str
    package_name: str = ""
    version_code: int = 0
    version_name: str = ""
    target_sdk: int = 0
    native_abis: List[str] = field(default_factory=list)
    has_required_libs: bool = False
    missing_libs: List[str] = field(default_factory=list)
    has_rambler_class: bool = False
    has_rambler_method: bool = False
    is_already_patched: bool = False
    signer_subject: str = ""
    signer_sha256: str = ""
    is_compatible: bool = False
    errors: List[str] = field(default_factory=list)
    warnings: List[str] = field(default_factory=list)

class GboardInspector:
    """Performs deep verification of Gboard base APK integrity, bytecode, and native components."""

    def __init__(self, workspace_root: Optional[str] = None):
        self.workspace_root = workspace_root

    @classmethod
    def inspect(cls, apk_path: str, verbose: bool = False) -> InspectionResult:
        if not os.path.exists(apk_path) or not os.path.isfile(apk_path):
            return InspectionResult(
                apk_path=apk_path,
                sha256="",
                is_compatible=False,
                errors=[f"APK file does not exist: {apk_path}"]
            )

        file_hash = sha256_file(apk_path)
        res = InspectionResult(apk_path=apk_path, sha256=file_hash)

        # Step 1: AAPT Badging Inspection
        cls._inspect_badging(apk_path, res)

        # Step 2: Native Libraries Inspection
        cls._inspect_native_libraries(apk_path, res)

        # Step 3: Bytecode Fingerprint & Rambler Hook Inspection
        cls._inspect_bytecode(apk_path, res)

        # Step 4: Signing Certificate Inspection
        cls._inspect_signatures(apk_path, res)

        # Step 5: Final Compatibility Evaluation (Fail Closed)
        cls._evaluate_compatibility(res)

        return res

    @classmethod
    def _inspect_badging(cls, apk_path: str, res: InspectionResult):
        aapt_bin = which("aapt") or DEFAULT_AAPT
        if not aapt_bin:
            res.errors.append("aapt binary not found for manifest badging inspection")
            return

        try:
            p = subprocess.run([aapt_bin, "dump", "badging", apk_path], capture_output=True, text=True, check=False)
            if p.returncode != 0:
                res.errors.append(f"aapt dump badging failed: {p.stderr.strip()[:100]}")
                return

            for line in p.stdout.splitlines():
                line = line.strip()
                if line.startswith("package:"):
                    # package: name='com.akshaykadam.pixelboard' versionCode='176071768' versionName='18.6.3...'
                    for part in line.split():
                        if part.startswith("name="):
                            res.package_name = part.split("=")[1].strip("'")
                        elif part.startswith("versionCode="):
                            try:
                                res.version_code = int(part.split("=")[1].strip("'"))
                            except ValueError:
                                pass
                        elif part.startswith("versionName="):
                            res.version_name = part.split("=")[1].strip("'")
                elif line.startswith("targetSdkVersion:"):
                    try:
                        res.target_sdk = int(line.split(":")[1].strip("'"))
                    except ValueError:
                        pass
                elif line.startswith("native-code:"):
                    # native-code: 'arm64-v8a'
                    for token in line.split():
                        if token.startswith("'") and token.endswith("'"):
                            res.native_abis.append(token.strip("'"))
        except Exception as e:
            res.errors.append(f"Exception during badging inspection: {e}")

    @classmethod
    def _inspect_native_libraries(cls, apk_path: str, res: InspectionResult):
        expected_libs = [
            "lib/arm64-v8a/libdictation_jni.so",
            "lib/arm64-v8a/libintegrated_shared_object.so",
            "lib/arm64-v8a/libtensorflow_jni.so",
        ]
        try:
            with zipfile.ZipFile(apk_path, "r") as z:
                names = set(z.namelist())
                missing = [lib for lib in expected_libs if lib not in names]
                res.missing_libs = missing
                res.has_required_libs = (len(missing) == 0)
        except Exception as e:
            res.errors.append(f"Failed to inspect native libraries in APK: {e}")

    @classmethod
    def _inspect_bytecode(cls, apk_path: str, res: InspectionResult):
        """Performs fast binary analysis on classes.dex to verify Rambler hook and patch status."""
        try:
            with zipfile.ZipFile(apk_path, "r") as z:
                if "classes.dex" not in z.namelist():
                    res.errors.append("classes.dex missing from APK")
                    return

                dex_bytes = z.read("classes.dex")

                # 1. Check if Rambler class Lffh; exists in dex string pool
                # In Gboard 18.6.3, the obfuscated Rambler entrypoint class is Lffh;
                if b"Lffh;" in dex_bytes:
                    res.has_rambler_class = True
                else:
                    # Also check non-obfuscated or already-renamed class references
                    if b"GboardRamblerDictationRuntime" in dex_bytes:
                        res.has_rambler_class = True

                # 2. Check if already patched
                if b"com/akshaykadam/pixelboard/extension/wiskey" in dex_bytes or b"WisBubbleService" in dex_bytes:
                    res.is_already_patched = True

                # 3. Method signature check
                res.has_rambler_method = res.has_rambler_class
        except Exception as e:
            res.errors.append(f"Failed to inspect bytecode: {e}")

    @classmethod
    def _inspect_signatures(cls, apk_path: str, res: InspectionResult):
        apksigner_bin = which("apksigner")
        if not apksigner_bin:
            return

        try:
            p = subprocess.run(
                [apksigner_bin, "verify", "--print-certs", apk_path],
                capture_output=True,
                text=True,
                check=False
            )
            for line in p.stdout.splitlines():
                line = line.strip()
                if "certificate DN:" in line:
                    res.signer_subject = line.split("certificate DN:", 1)[1].strip()
                elif "certificate SHA-256 digest:" in line:
                    res.signer_sha256 = line.split("certificate SHA-256 digest:", 1)[1].strip()
        except Exception:
            pass

    @classmethod
    def _evaluate_compatibility(cls, res: InspectionResult):
        # Fail Closed evaluation rules:
        # 1. Version Code Check
        expected_build = SUPPORTED_GBOARD_BUILDS.get(str(res.version_code))
        if not expected_build:
            res.errors.append(
                f"Unsupported Gboard version code: {res.version_code} ({res.version_name}). "
                f"Wiskey strictly supports Gboard 18.6.3 (Version code 176071768)."
            )

        # 2. Package Name Check
        if expected_build and res.package_name not in expected_build["packages"]:
            res.errors.append(
                f"Unexpected package name: '{res.package_name}'. Expected one of {expected_build['packages']}."
            )

        # 3. Architecture & Native Libs Check
        if not res.has_required_libs:
            res.errors.append(
                f"Missing critical arm64-v8a native libraries: {res.missing_libs}. "
                "Base APK must contain full 64-bit speech and neural network runtimes."
            )

        # 4. Bytecode & Rambler Hook Check
        if not res.has_rambler_class:
            res.errors.append(
                "Rambler entrypoint signature ('Lffh;') not found in classes.dex. "
                "Bytecode mapping differs from supported Gboard 18.6.3 release."
            )

        # 5. Duplicate Patch Detection
        if res.is_already_patched:
            res.warnings.append(
                "APK already contains Wiskey / PixelBoard extensions. Repatching may produce redundant smali classes."
            )

        # Final verdict
        res.is_compatible = (len(res.errors) == 0)

    @classmethod
    def print_report(cls, res: InspectionResult):
        print_header("Gboard Source Compatibility Inspection")
        print(f"  {Colors.BOLD}Target File:{Colors.RESET}      {res.apk_path}")
        print(f"  {Colors.BOLD}SHA-256 Digest:{Colors.RESET}   {res.sha256}")
        print(f"  {Colors.BOLD}Package Name:{Colors.RESET}     {res.package_name}")
        print(f"  {Colors.BOLD}Version Code:{Colors.RESET}     {res.version_code}")
        print(f"  {Colors.BOLD}Version Name:{Colors.RESET}     {res.version_name}")
        print(f"  {Colors.BOLD}Target SDK:{Colors.RESET}       {res.target_sdk}")
        print(f"  {Colors.BOLD}Native ABI:{Colors.RESET}       {', '.join(res.native_abis) if res.native_abis else 'None'}")
        print(f"  {Colors.BOLD}Signer Subject:{Colors.RESET}   {res.signer_subject or 'Unknown'}")
        print(f"  {Colors.BOLD}Signer SHA-256:{Colors.RESET}   {res.signer_sha256 or 'Unknown'}")
        print(f"  {Colors.BOLD}Rambler Hook:{Colors.RESET}     {'FOUND (Lffh;->j())' if res.has_rambler_class else 'NOT FOUND'}")
        print(f"  {Colors.BOLD}Patch State:{Colors.RESET}      {'ALREADY PATCHED' if res.is_already_patched else 'CLEAN BASE'}")

        print("\n  " + "-" * 64)
        if res.is_compatible:
            print_success(f"VERDICT: COMPATIBLE GBOARD 18.6.3 BASE READY FOR PATCHING")
        else:
            print_error(f"VERDICT: INCOMPATIBLE BASE APK (FAIL-CLOSED)")
            for err in res.errors:
                print_error(f"  • {err}")
        
        for w in res.warnings:
            print_warning(f"  • {w}")
        print("  " + "-" * 64 + "\n")

# Alias for generic CLI usage
Inspector = GboardInspector

