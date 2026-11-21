"""
Wiskey Patcher — Source APK & Split Package Validator (source)
Author: MD Hamee Ali
License: GNU General Public License v3.0 (GPL-3.0)
"""

import os
import sys
import shutil
import zipfile
import tempfile
from dataclasses import dataclass, field
from typing import List, Optional, Tuple, Dict
from .common import (
    print_header,
    print_step,
    print_success,
    print_warning,
    print_error,
    print_info,
    sha256_file,
    safe_extract_zip,
    SecurityError,
    Colors,
)

@dataclass
class SourcePackage:
    input_path: str
    source_type: str  # "monolithic", "split_directory", "apk_set_archive", "unknown"
    base_apk_path: str
    split_paths: List[str] = field(default_factory=list)
    has_arm64_libs: bool = False
    has_dex: bool = False
    is_complete: bool = False
    validation_errors: List[str] = field(default_factory=list)
    working_monolithic_apk: Optional[str] = None
    temp_dir: Optional[str] = None

    @property
    def is_valid(self) -> bool:
        return self.is_complete and len(self.validation_errors) == 0

    @property
    def error_message(self) -> str:
        return "; ".join(self.validation_errors)

    @property
    def working_base_apk(self) -> Optional[str]:
        return self.working_monolithic_apk or self.base_apk_path


SourceValidationResult = SourcePackage


class SourceValidator:
    """Validates monolithic, split-directory, or APK-set archives from user-supplied sources."""

    def __init__(self, workspace_root: Optional[str] = None):
        self.workspace_root = workspace_root

    @staticmethod
    def inspect_apk_contents(apk_path: str) -> Tuple[bool, bool, List[str]]:
        """Returns (has_dex, has_arm64_libs, list_of_arm64_files)."""
        has_dex = False
        has_arm64_libs = False
        arm64_files = []
        try:
            with zipfile.ZipFile(apk_path, "r") as z:
                names = z.namelist()
                has_dex = "classes.dex" in names
                for name in names:
                    if name.startswith("lib/arm64-v8a/") and name.endswith(".so"):
                        has_arm64_libs = True
                        arm64_files.append(name)
        except Exception:
            pass
        return has_dex, has_arm64_libs, arm64_files

    @classmethod
    def validate_source(cls, input_path: str, work_dir: Optional[str] = None) -> SourcePackage:
        """Inspects, identifies, and consolidates the input source."""
        if not os.path.exists(input_path):
            pkg = SourcePackage(
                input_path=input_path,
                source_type="unknown",
                base_apk_path="",
                is_complete=False,
                validation_errors=[f"Input path does not exist: {input_path}"]
            )
            return pkg

        # CASE 1: Input is a Single File
        if os.path.isfile(input_path):
            if not zipfile.is_zipfile(input_path):
                return SourcePackage(
                    input_path=input_path,
                    source_type="unknown",
                    base_apk_path=input_path,
                    is_complete=False,
                    validation_errors=[f"File is corrupted or not a valid APK/ZIP archive: {input_path}"]
                )

            # Check if it's a zip / apks archive containing multiple APKs
            if input_path.endswith(".apks") or (input_path.endswith(".zip") and not input_path.endswith(".apk")):
                return cls._handle_apk_set_archive(input_path, work_dir)

            # It's an .apk file
            has_dex, has_arm64, arm64_libs = cls.inspect_apk_contents(input_path)
            if not has_dex:
                return SourcePackage(
                    input_path=input_path,
                    source_type="monolithic",
                    base_apk_path=input_path,
                    has_dex=False,
                    has_arm64_libs=has_arm64,
                    is_complete=False,
                    validation_errors=["APK is missing classes.dex (not a valid Android executable)"]
                )

            if has_arm64:
                # Monolithic APK with both DEX and ARM64 native binaries
                return SourcePackage(
                    input_path=input_path,
                    source_type="monolithic",
                    base_apk_path=input_path,
                    has_arm64_libs=True,
                    has_dex=True,
                    is_complete=True,
                    working_monolithic_apk=input_path
                )
            else:
                # Base APK without native binaries (split APK detected)
                # Look in same directory for split_config.arm64_v8a.apk
                parent_dir = os.path.dirname(os.path.abspath(input_path))
                splits = cls._find_splits_in_directory(parent_dir)
                if splits:
                    return cls._consolidate_split_package(input_path, splits, work_dir)
                else:
                    return SourcePackage(
                        input_path=input_path,
                        source_type="monolithic",
                        base_apk_path=input_path,
                        has_dex=True,
                        has_arm64_libs=False,
                        is_complete=False,
                        validation_errors=[
                            "Input is a split base APK missing native arm64-v8a libraries. "
                            "Please provide the complete split APK directory containing split_config.arm64_v8a.apk."
                        ]
                    )

        # CASE 2: Input is a Directory
        elif os.path.isdir(input_path):
            return cls._handle_split_directory(input_path, work_dir)

        return SourcePackage(
            input_path=input_path,
            source_type="unknown",
            base_apk_path="",
            is_complete=False,
            validation_errors=[f"Unsupported source input: {input_path}"]
        )

    @classmethod
    def _find_splits_in_directory(cls, dir_path: str) -> List[str]:
        splits = []
        for f in os.listdir(dir_path):
            if f.endswith(".apk") and ("split" in f.lower() or "config" in f.lower()):
                splits.append(os.path.join(dir_path, f))
        return splits

    @classmethod
    def _handle_split_directory(cls, dir_path: str, work_dir: Optional[str] = None) -> SourcePackage:
        apk_files = []
        for root, _, files in os.walk(dir_path):
            for f in files:
                if f.endswith(".apk"):
                    apk_files.append(os.path.join(root, f))

        if not apk_files:
            return SourcePackage(
                input_path=dir_path,
                source_type="split_directory",
                base_apk_path="",
                is_complete=False,
                validation_errors=[f"No APK files found in directory: {dir_path}"]
            )

        # Locate base APK
        base_apk = None
        splits = []
        for apk in apk_files:
            fname = os.path.basename(apk).lower()
            if fname in ["base.apk", "gboard.apk", "pixelboard.apk", "wiskey.apk"] or ("base" in fname and "split" not in fname):
                base_apk = apk
            elif "split" in fname or "config" in fname:
                splits.append(apk)

        # If base_apk not explicitly named 'base.apk', search for APK with classes.dex and AndroidManifest
        if not base_apk:
            for apk in apk_files:
                has_dex, _, _ = cls.inspect_apk_contents(apk)
                if has_dex:
                    base_apk = apk
                    splits = [a for a in apk_files if a != base_apk]
                    break

        if not base_apk:
            return SourcePackage(
                input_path=dir_path,
                source_type="split_directory",
                base_apk_path="",
                is_complete=False,
                validation_errors=[f"Could not identify base APK with classes.dex in directory: {dir_path}"]
            )

        return cls._consolidate_split_package(base_apk, splits, work_dir)

    @classmethod
    def _handle_apk_set_archive(cls, archive_path: str, work_dir: Optional[str] = None) -> SourcePackage:
        extract_dir = tempfile.mkdtemp(prefix="wiskey_apks_extract_")
        try:
            with zipfile.ZipFile(archive_path, "r") as z:
                safe_extract_zip(z, extract_dir)
            pkg = cls._handle_split_directory(extract_dir, work_dir)
            pkg.input_path = archive_path
            pkg.source_type = "apk_set_archive"
            pkg.temp_dir = extract_dir
            return pkg
        except Exception as e:
            return SourcePackage(
                input_path=archive_path,
                source_type="apk_set_archive",
                base_apk_path="",
                is_complete=False,
                validation_errors=[f"Failed to extract APK set archive: {e}"]
            )

    @classmethod
    def _consolidate_split_package(cls, base_apk: str, splits: List[str], work_dir: Optional[str] = None) -> SourcePackage:
        has_dex, has_arm64, arm64_libs = cls.inspect_apk_contents(base_apk)
        
        # Check if arm64 is in base or in one of the splits
        arm64_split = None
        for s in splits:
            _, s_arm64, _ = cls.inspect_apk_contents(s)
            if s_arm64:
                has_arm64 = True
                arm64_split = s
                break

        if not has_arm64:
            return SourcePackage(
                input_path=base_apk,
                source_type="split_directory",
                base_apk_path=base_apk,
                split_paths=splits,
                has_dex=has_dex,
                has_arm64_libs=False,
                is_complete=False,
                validation_errors=[
                    "Split APK set is missing native 64-bit ARM libraries (split_config.arm64_v8a.apk). "
                    "Wiskey requires the arm64-v8a architecture split."
                ]
            )

        # Merge splits into consolidated working APK in safe temp directory
        target_work_dir = work_dir or tempfile.mkdtemp(prefix="wiskey_consolidated_")
        os.makedirs(target_work_dir, exist_ok=True)
        consolidated_apk = os.path.join(target_work_dir, "consolidated_base.apk")

        try:
            with zipfile.ZipFile(consolidated_apk, "w", compression=zipfile.ZIP_DEFLATED) as zout:
                # Write base APK contents
                with zipfile.ZipFile(base_apk, "r") as zbase:
                    for item in zbase.infolist():
                        zout.writestr(item, zbase.read(item.filename))

                # If native libs were in a split, merge them into the consolidated APK
                if arm64_split:
                    with zipfile.ZipFile(arm64_split, "r") as zsplit:
                        for item in zsplit.infolist():
                            if item.filename.startswith("lib/arm64-v8a/") and item.filename not in zout.namelist():
                                zout.writestr(item, zsplit.read(item.filename))

            return SourcePackage(
                input_path=base_apk,
                source_type="split_directory",
                base_apk_path=base_apk,
                split_paths=splits,
                has_dex=True,
                has_arm64_libs=True,
                is_complete=True,
                working_monolithic_apk=consolidated_apk,
                temp_dir=target_work_dir
            )
        except Exception as e:
            return SourcePackage(
                input_path=base_apk,
                source_type="split_directory",
                base_apk_path=base_apk,
                split_paths=splits,
                is_complete=False,
                validation_errors=[f"Failed to consolidate split APKs into working base: {e}"]
            )
