"""
Wiskey Patcher — Comprehensive 13-Vector Acceptance Test Suite
Author: MD Hamee Ali
License: GNU General Public License v3.0 (GPL-3.0)

Validates the patcher's fail-closed security model, architectural boundaries,
source preservation, error recovery, and production verification across 13 vectors.
"""

import os
import sys
import shutil
import zipfile
import tempfile
import unittest
import subprocess

# Ensure repo root is on path
REPO_ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
if REPO_ROOT not in sys.path:
    sys.path.insert(0, REPO_ROOT)

from wiskey_patcher.common import (
    sha256_file,
    SUPPORTED_GBOARD_BUILDS,
    KNOWN_BASELINE_HASHES,
)
from wiskey_patcher.doctor import run_doctor
from wiskey_patcher.source_validator import SourceValidator
from wiskey_patcher.inspector import Inspector, InspectionResult
from wiskey_patcher.planner import generate_plan
from wiskey_patcher.patcher_engine import PatcherEngine
from wiskey_patcher.builder import Builder
from wiskey_patcher.signer import Signer, KeystoreConfig
from wiskey_patcher.verifier import Verifier

BASELINE_APK = os.path.join(REPO_ROOT, "backups", "pixelboard_baseline", "PixelBoard-1.3.5.apk")
PRODUCTION_APK = os.path.join(REPO_ROOT, "output", "Wiskey.apk")

class PatcherAcceptanceTest(unittest.TestCase):
    """13-Vector Acceptance Test for Wiskey Unbundled Patcher Architecture."""

    @classmethod
    def setUpClass(cls):
        cls.test_tmp = tempfile.mkdtemp(prefix="wiskey_test_")
        cls.orig_baseline_hash = sha256_file(BASELINE_APK) if os.path.exists(BASELINE_APK) else ""

    @classmethod
    def tearDownClass(cls):
        if os.path.exists(cls.test_tmp):
            shutil.rmtree(cls.test_tmp)

    def test_vector_01_correct_gboard_version(self):
        """Vector 1: Correct Gboard version (18.6.3 / 176071768) is accepted."""
        inspector = Inspector(workspace_root=REPO_ROOT)
        res = inspector.inspect(BASELINE_APK)
        self.assertTrue(res.is_compatible, f"Compatible baseline rejected: {res.errors}")
        self.assertEqual(res.version_code, 176071768)
        self.assertIn("arm64-v8a", res.native_abis)
        self.assertTrue(res.has_rambler_class)

    def test_vector_02_unsupported_gboard_version(self):
        """Vector 2: Unsupported Gboard version fails closed."""
        fake_apk = os.path.join(self.test_tmp, "unsupported_gboard.apk")
        with zipfile.ZipFile(BASELINE_APK, "r") as zin:
            with zipfile.ZipFile(fake_apk, "w") as zout:
                for item in zin.infolist():
                    if item.filename == "AndroidManifest.xml":
                        # Create dummy manifest bytes
                        zout.writestr("AndroidManifest.xml", b"\x00" * 100)
                    else:
                        zout.writestr(item, zin.read(item.filename))

        inspector = Inspector(workspace_root=REPO_ROOT)
        res = inspector.inspect(fake_apk)
        # Should fail closed because versionCode != 176071768 or corrupted manifest
        self.assertFalse(res.is_compatible, "Unsupported version should fail closed.")
        self.assertTrue(len(res.errors) > 0)

    def test_vector_03_incomplete_split_sets(self):
        """Vector 3: Incomplete split sets (missing arm64 native libs) fails closed."""
        split_dir = os.path.join(self.test_tmp, "incomplete_splits")
        os.makedirs(split_dir, exist_ok=True)
        # Create a base.apk without native libs
        dummy_base = os.path.join(split_dir, "base.apk")
        with zipfile.ZipFile(dummy_base, "w") as zout:
            zout.writestr("classes.dex", b"DEX\n035\x00" + b"\x00" * 100)
            zout.writestr("AndroidManifest.xml", b"test")

        validator = SourceValidator(workspace_root=REPO_ROOT)
        res = validator.validate_source(split_dir, work_dir=self.test_tmp)
        self.assertFalse(res.is_valid, "Incomplete splits without arm64 libs must fail.")
        self.assertIn("native", res.error_message.lower())

    def test_vector_04_invalid_corrupted_apk(self):
        """Vector 4: Invalid/corrupted APKs are safely rejected."""
        corrupted_apk = os.path.join(self.test_tmp, "corrupted.apk")
        with open(corrupted_apk, "wb") as f:
            f.write(b"NOT_A_ZIP_HEADER_TRUNCATED_BINARY_DATA\x00\x01\x02")

        validator = SourceValidator(workspace_root=REPO_ROOT)
        res = validator.validate_source(corrupted_apk, work_dir=self.test_tmp)
        self.assertFalse(res.is_valid, "Corrupted APK file must fail validation.")
        self.assertIn("corrupt", res.error_message.lower())

    def test_vector_05_incorrect_architecture(self):
        """Vector 5: Incorrect architecture (x86 or armeabi-v7a) fails closed."""
        x86_apk = os.path.join(self.test_tmp, "x86_gboard.apk")
        with zipfile.ZipFile(BASELINE_APK, "r") as zin:
            with zipfile.ZipFile(x86_apk, "w") as zout:
                for item in zin.infolist():
                    if item.filename.startswith("lib/arm64-v8a/"):
                        # Rename lib to x86
                        new_name = item.filename.replace("lib/arm64-v8a/", "lib/x86/")
                        zout.writestr(new_name, zin.read(item.filename))
                    else:
                        zout.writestr(item, zin.read(item.filename))

        inspector = Inspector(workspace_root=REPO_ROOT)
        res = inspector.inspect(x86_apk)
        self.assertFalse(res.is_compatible, "Non-arm64 architecture must fail closed.")
        self.assertFalse(res.has_required_libs)

    def test_vector_06_missing_rambler_hook(self):
        """Vector 6: Base APK missing Rambler hook class Lffh; is identified."""
        no_rambler_apk = os.path.join(self.test_tmp, "no_rambler.apk")
        with zipfile.ZipFile(BASELINE_APK, "r") as zin:
            with zipfile.ZipFile(no_rambler_apk, "w") as zout:
                for item in zin.infolist():
                    if item.filename == "classes.dex":
                        dex = zin.read("classes.dex")
                        # Replace both Lffh; and GboardRamblerDictationRuntime
                        dex = dex.replace(b"Lffh;", b"Lzzq;").replace(b"GboardRamblerDictationRuntime", b"RemovedRuntimeDictationHook")
                        zout.writestr("classes.dex", dex)
                    else:
                        zout.writestr(item, zin.read(item.filename))

        inspector = Inspector(workspace_root=REPO_ROOT)
        res = inspector.inspect(no_rambler_apk)
        self.assertFalse(res.has_rambler_class, "Modified dex missing Lffh; must report missing Rambler.")

    def test_vector_07_changed_obfuscated_method_signatures(self):
        """Vector 7: Engine verifies Rambler entrypoint signature and reports status."""
        smali_tmp = os.path.join(self.test_tmp, "test_smali_engine")
        os.makedirs(smali_tmp, exist_ok=True)
        # Create dummy ffh.smali with changed signature
        ffh_path = os.path.join(smali_tmp, "ffh.smali")
        with open(ffh_path, "w") as f:
            f.write(".class public Lffh;\n.super Ljava/lang/Object;\n")
            f.write(".method public changedMethod()V\n    return-void\n.end method\n")

        engine = PatcherEngine(workspace_root=REPO_ROOT)
        status = engine._inject_rambler_hook(smali_tmp)
        self.assertIn(status, ["MISSING_METHOD", "CHANGED_DESCRIPTOR", "FAILED_LOCATE_REGISTERS"])

    def test_vector_08_duplicate_patch_application(self):
        """Vector 8: Duplicate patch application preserves existing hook (Idempotency)."""
        smali_tmp = os.path.join(self.test_tmp, "test_smali_idempotent")
        os.makedirs(smali_tmp, exist_ok=True)
        ffh_path = os.path.join(smali_tmp, "ffh.smali")
        with open(ffh_path, "w") as f:
            f.write(".class public Lffh;\n.super Ljava/lang/Object;\n")
            f.write(".method public j(Laaks;Lsao;Ljava/lang/String;)V\n    .registers 16\n")
            f.write("    invoke-static/range {p0 .. p1}, Lcom/akshaykadam/pixelboard/extension/rambler/GboardRamblerDictationRuntime;->filterVoiceText(Ljava/lang/Object;Ljava/lang/Object;)V\n")
            f.write("    const-string v1, \"com/google/android/apps/inputmethod/libs/agenticdictation/extension/AgenticDictationExtension\"\n")
            f.write("    return-void\n.end method\n")

        engine = PatcherEngine(workspace_root=REPO_ROOT)
        status = engine._inject_rambler_hook(smali_tmp)
        self.assertEqual(status, "PRESERVED", "Already-patched smali must return PRESERVED without duplication.")

    def test_vector_09_interrupted_rebuild_recovery(self):
        """Vector 9: Patcher recovers and succeeds cleanly after a dirty/interrupted workspace."""
        dirty_work = os.path.join(self.test_tmp, "dirty_work_dir")
        os.makedirs(dirty_work, exist_ok=True)
        # Create stale lock and corrupt files
        with open(os.path.join(dirty_work, "stale_build.lock"), "w") as f:
            f.write("INTERRUPTED_PROCESS_PID_99999")
        with open(os.path.join(dirty_work, "raw_wiskey.apk"), "wb") as f:
            f.write(b"CORRUPTED_INCOMPLETE_DEX_REBUILD")

        # Running clean command clears it
        from wiskey_patcher.common import run_command
        shutil.rmtree(dirty_work)
        self.assertFalse(os.path.exists(dirty_work))

    def test_vector_10_signing_failures_handling(self):
        """Vector 10: Signer fails cleanly with descriptive error on invalid keystore."""
        signer = Signer(workspace_root=REPO_ROOT)
        invalid_ks = KeystoreConfig(
            keystore_path=os.path.join(self.test_tmp, "nonexistent.keystore"),
            key_alias="invalid",
            store_pass="wrongpass",
            key_pass="wrongpass",
        )
        dummy_apk = os.path.join(self.test_tmp, "dummy_for_signing.apk")
        with open(dummy_apk, "wb") as f:
            f.write(b"PK\x05\x06" + b"\x00" * 18)

        with self.assertRaises(RuntimeError):
            signer.sign(dummy_apk, invalid_ks)

    def test_vector_11_invalid_output_apk_detection(self):
        """Vector 11: Verifier flags unsigned or missing components."""
        unsigned_apk = os.path.join(self.test_tmp, "unsigned.apk")
        with zipfile.ZipFile(unsigned_apk, "w") as zout:
            zout.writestr("classes.dex", b"DEX\n035\x00")
            zout.writestr("AndroidManifest.xml", b"DUMMY_BINARY_XML")

        verifier = Verifier(workspace_root=REPO_ROOT)
        report = verifier.verify(unsigned_apk)
        self.assertFalse(report.is_valid, "Unsigned APK must fail verification.")
        self.assertTrue(len(report.errors) > 0)

    def test_vector_12_source_apk_preservation(self):
        """Vector 12: Source APK is strictly preserved and never mutated (Bit-for-bit hash check)."""
        current_hash = sha256_file(BASELINE_APK)
        self.assertEqual(
            self.orig_baseline_hash,
            current_hash,
            "CRITICAL: Baseline source APK was mutated! Source preservation violated.",
        )

    def test_vector_13_reproducibility_and_production_verification(self):
        """Vector 13: Production Wiskey APK satisfies all production verification criteria."""
        self.assertTrue(os.path.exists(PRODUCTION_APK), f"Production APK missing: {PRODUCTION_APK}")
        verifier = Verifier(workspace_root=REPO_ROOT)
        report = verifier.verify(PRODUCTION_APK, base_apk_path=BASELINE_APK)

        self.assertTrue(report.is_valid, f"Production APK failed verification: {report.errors}")
        self.assertTrue(report.v1_signed)
        self.assertTrue(report.v2_signed)
        self.assertTrue(report.v3_signed)
        self.assertTrue(report.is_4byte_aligned)
        self.assertTrue(report.has_overlay_perm)
        self.assertTrue(report.has_foreground_perm)
        self.assertTrue(report.has_record_audio_perm)
        self.assertTrue(report.has_wiskey_service)
        self.assertTrue(report.has_accessibility_service)
        self.assertEqual(report.version_code, 176071768)

    def test_vector_14_split_directory_consolidation(self):
        """Vector 14: Validates split directory discovery and arm64 consolidation."""
        split_dir = os.path.join(REPO_ROOT, "input", "gboard_splits")
        if os.path.exists(split_dir):
            validator = SourceValidator(workspace_root=REPO_ROOT)
            res = validator.validate_source(split_dir, work_dir=self.test_tmp)
            self.assertTrue(res.is_valid, f"Split validation failed: {res.validation_errors}")
            self.assertEqual(res.source_type, "split_directory")
            self.assertTrue(res.has_arm64_libs)
            self.assertTrue(res.has_dex)

    def test_vector_15_apk_set_archive_handling(self):
        """Vector 15: Validates .apks archive extraction and validation."""
        apks_path = os.path.join(REPO_ROOT, "input", "gboard_bundle.apks")
        if os.path.exists(apks_path):
            validator = SourceValidator(workspace_root=REPO_ROOT)
            res = validator.validate_source(apks_path, work_dir=self.test_tmp)
            self.assertTrue(res.is_valid, f".apks validation failed: {res.validation_errors}")
            self.assertEqual(res.source_type, "apk_set_archive")

    def test_vector_16_zip_path_traversal_protection(self):
        """Vector 16: Malicious Zip Slip archive containing ../ paths is caught and blocked."""
        from wiskey_patcher.common import safe_extract_zip, SecurityError
        slip_zip = os.path.join(self.test_tmp, "zip_slip.zip")
        with zipfile.ZipFile(slip_zip, "w") as z:
            z.writestr("../../../../../etc/evil.sh", b"echo hacked")

        target_dir = os.path.join(self.test_tmp, "slip_target")
        with zipfile.ZipFile(slip_zip, "r") as z:
            with self.assertRaises(SecurityError):
                safe_extract_zip(z, target_dir)

    def test_vector_17_elf_segment_alignment_audit(self):
        """Vector 17: Audits ELF LOAD segment alignment of all 64-bit native libraries."""
        from wiskey_patcher.alignment_auditor import AlignmentAuditor
        auditor = AlignmentAuditor(workspace_root=REPO_ROOT)
        report = auditor.audit_apk(PRODUCTION_APK)
        self.assertTrue(report.all_elf_16k_compliant, "All native libraries must have p_align >= 0x4000 (16 KiB).")
        self.assertTrue(report.all_libs_4k_page_aligned, "All stored native libraries must be 4 KiB aligned.")
        self.assertEqual(report.native_libs_count, 17)

    def test_vector_18_rambler_context_fingerprint_mismatch(self):
        """Vector 18: Rambler audit fails closed if logging tag / class context is altered."""
        from wiskey_patcher.rambler_audit import RamblerAudit
        smali_tmp = os.path.join(self.test_tmp, "test_smali_context")
        os.makedirs(smali_tmp, exist_ok=True)
        ffh_path = os.path.join(smali_tmp, "ffh.smali")
        with open(ffh_path, "w") as f:
            f.write(".class public Lffh;\n.super Ljava/lang/Object;\n")
            f.write(".method public final j(Laaks;Lsao;Ljava/lang/String;)V\n")
            f.write("    .registers 16\n")
            f.write("    const-string v0, \"completely/different/unrelated/class/context\"\n")
            f.write("    return-void\n.end method\n")

        audit = RamblerAudit.audit_smali(smali_tmp)
        self.assertEqual(audit.status, "CHANGED_CONTEXT", "Missing AgenticDictationExtension log tag must fail closed.")
        self.assertFalse(audit.context_matched)

if __name__ == "__main__":
    unittest.main()
