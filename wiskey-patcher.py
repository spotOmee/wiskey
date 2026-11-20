#!/usr/bin/env python3
"""
WISKEY — Standalone Python Patcher CLI
Author: MD Hamee Ali
Foundation: PixelBoard (Akshay Kadam) & Google Gboard 18.6.3
Voice Engine: Google Gemini Rambler
License: GNU General Public License v3.0 (GPL-3.0)

A standalone, user-facing CLI to generate a compatible Wiskey APK locally
from a legitimately obtained, user-supplied Google Gboard 18.6.3 source.
"""

import os
import sys
import shutil
import argparse
from typing import Optional

# Ensure local wiskey_patcher package is discoverable
CLI_DIR = os.path.dirname(os.path.abspath(__file__))
if CLI_DIR not in sys.path:
    sys.path.insert(0, CLI_DIR)

from wiskey_patcher.common import (
    PATCHER_VERSION,
    PATCHER_AUTHOR,
    print_header,
    print_step,
    print_success,
    print_error,
    print_warning,
    print_info,
    Colors,
    sha256_file,
)
from wiskey_patcher.doctor import run_doctor
from wiskey_patcher.source_validator import SourceValidator
from wiskey_patcher.inspector import Inspector
from wiskey_patcher.planner import generate_plan, print_plan
from wiskey_patcher.patcher_engine import PatcherEngine
from wiskey_patcher.builder import Builder
from wiskey_patcher.signer import Signer, KeystoreConfig
from wiskey_patcher.verifier import Verifier

DEFAULT_WORK_DIR = "/tmp/wiskey_patcher_work"

def cmd_doctor(args: argparse.Namespace) -> int:
    ok = run_doctor(verbose=args.verbose)
    return 0 if ok else 1

def cmd_source(args: argparse.Namespace) -> int:
    validator = SourceValidator(workspace_root=CLI_DIR)
    work_dir = args.work_dir or DEFAULT_WORK_DIR
    res = validator.validate_source(args.path, work_dir=work_dir)
    print_header("Source Validation")
    print_info(f"Target Source:   {args.path}")
    print_info(f"Source Type:     {res.source_type}")
    print_info(f"Base APK:        {res.base_apk_path}")
    print_info(f"Splits Found:    {len(res.split_paths)}")
    for s in res.split_paths:
        print_info(f"  • {os.path.basename(s)}")
    print_info(f"Contains DEX:    {'YES' if res.has_dex else 'NO'}")
    print_info(f"Contains ARM64:  {'YES' if res.has_arm64_libs else 'NO'}")
    if res.working_monolithic_apk:
        print_info(f"Working Base:    {res.working_monolithic_apk}")
    if res.is_valid:
        print_success("Source package is VALID and ready for inspection and patching.")
        return 0
    else:
        print_error("Source package rejected:")
        for err in res.validation_errors:
            print_error(f"  • {err}")
        return 1

def cmd_inspect(args: argparse.Namespace) -> int:
    inspector = Inspector(workspace_root=CLI_DIR)
    res = inspector.inspect(args.apk)
    return 0 if res.is_compatible else 1

def cmd_plan(args: argparse.Namespace) -> int:
    inspector = Inspector(workspace_root=CLI_DIR)
    insp_res = inspector.inspect(args.apk)
    plan = generate_plan(insp_res)
    print_plan(plan)
    return 0 if insp_res.is_compatible else 1

def cmd_patch(args: argparse.Namespace) -> int:
    work_dir = args.work_dir or DEFAULT_WORK_DIR
    engine = PatcherEngine(workspace_root=CLI_DIR)
    try:
        res = engine.apply_patch(
            base_apk=args.apk,
            work_dir=work_dir,
            extension_dex=args.extension_dex,
        )
        print_success(f"Patch completed successfully. Merged DEX: {res['merged_dex_path']}")
        return 0
    except Exception as e:
        print_error(f"Patch failed: {e}")
        return 1

def cmd_build(args: argparse.Namespace) -> int:
    work_dir = args.work_dir or DEFAULT_WORK_DIR
    engine = PatcherEngine(workspace_root=CLI_DIR)
    builder = Builder(workspace_root=CLI_DIR)

    try:
        # Step 1: Patch smali & assemble merged classes.dex
        patch_res = engine.apply_patch(
            base_apk=args.apk,
            work_dir=work_dir,
            extension_dex=args.extension_dex,
        )

        # Step 2: Injected binary AndroidManifest.xml
        binary_manifest = builder.inject_manifest(
            base_apk=args.apk,
            work_dir=work_dir,
        )

        # Step 3: Package intermediate APK
        output_raw = os.path.join(work_dir, "raw_wiskey.apk")
        builder.package_apk(
            base_apk=args.apk,
            merged_classes_dex=patch_res["merged_dex_path"],
            binary_manifest=binary_manifest,
            output_raw_apk=output_raw,
        )

        target_out = args.output or os.path.join(CLI_DIR, "output", "Wiskey-unsigned.apk")
        os.makedirs(os.path.dirname(os.path.abspath(target_out)), exist_ok=True)
        shutil.copyfile(output_raw, target_out)
        print_success(f"Unsigned APK assembled at: {target_out}")
        return 0
    except Exception as e:
        print_error(f"Build failed: {e}")
        return 1

def cmd_sign(args: argparse.Namespace) -> int:
    signer = Signer(workspace_root=CLI_DIR)
    work_dir = os.path.dirname(os.path.abspath(args.apk))
    aligned_apk = os.path.join(work_dir, "aligned_" + os.path.basename(args.apk))

    try:
        signer.align(args.apk, aligned_apk)
        ks_config = signer.ensure_keystore(
            keystore_path=args.keystore,
            key_alias=args.alias,
            store_pass=args.storepass,
            key_pass=args.keypass,
        )
        target_out = args.output or os.path.join(CLI_DIR, "output", "Wiskey-signed.apk")
        signed_apk = signer.sign(aligned_apk, ks_config, output_apk=target_out)
        print_success(f"Signed APK generated at: {signed_apk}")
        return 0
    except Exception as e:
        print_error(f"Signing failed: {e}")
        return 1

def cmd_audit_align(args: argparse.Namespace) -> int:
    from wiskey_patcher.alignment_auditor import AlignmentAuditor
    auditor = AlignmentAuditor(workspace_root=CLI_DIR)
    report = auditor.audit_apk(args.apk, verbose=args.verbose)
    auditor.print_audit_report(report)
    return 0 if (report.all_zip_4byte_aligned and report.all_libs_4k_page_aligned) else 1

def cmd_verify(args: argparse.Namespace) -> int:
    verifier = Verifier(workspace_root=CLI_DIR)
    try:
        report = verifier.verify(args.apk, base_apk_path=args.base)
        return 0 if report.is_valid else 1
    except Exception as e:
        print_error(f"Verification failed: {e}")
        return 1

def cmd_clean(args: argparse.Namespace) -> int:
    work_dir = args.work_dir or DEFAULT_WORK_DIR
    print_info(f"Cleaning working directories: {work_dir}...")
    removed = []
    if os.path.exists(work_dir):
        shutil.rmtree(work_dir)
        removed.append(work_dir)

    for tmp_pattern in ["/tmp/wiskey_full_build", "/tmp/wiskey_build"]:
        if os.path.exists(tmp_pattern):
            shutil.rmtree(tmp_pattern)
            removed.append(tmp_pattern)

    print_success(f"Clean complete. Removed {len(removed)} temporary folder(s).")
    return 0

def cmd_run(args: argparse.Namespace) -> int:
    """End-to-end patch pipeline: doctor -> source -> inspect -> plan -> patch -> build -> sign -> verify."""
    print_header("End-to-End Patcher Pipeline")
    print_info(f"Wiskey Patcher Version: {PATCHER_VERSION} (Author: {PATCHER_AUTHOR})")
    print_info(f"Target Source: {args.source}")

    work_dir = args.work_dir or DEFAULT_WORK_DIR
    output_apk = os.path.abspath(args.output or os.path.join(CLI_DIR, "output", "Wiskey.apk"))

    # Stage 0: Diagnostics
    if not args.skip_doctor:
        if not run_doctor(verbose=False):
            print_error("System diagnostics failed. Resolve missing dependencies before running the patcher.")
            return 1

    # Stage 1: Source Validation
    validator = SourceValidator(workspace_root=CLI_DIR)
    src_res = validator.validate_source(args.source, work_dir=work_dir)
    if not src_res.is_valid:
        print_error(f"Source validation rejected input: {src_res.error_message}")
        return 1
    validated_base_apk = src_res.working_base_apk

    # Stage 2: Deep Compatibility Inspection
    inspector = Inspector(workspace_root=CLI_DIR)
    insp_res = inspector.inspect(validated_base_apk)
    if not insp_res.is_compatible:
        print_error("Input Gboard base is incompatible with Wiskey patcher.")
        for err in insp_res.errors:
            print_error(f"  • {err}")
        return 1

    # Stage 3: Execution Plan
    plan = generate_plan(insp_res)
    print_plan(plan)

    # Stage 4: Bytecode Disassembly & Smali Patching
    engine = PatcherEngine(workspace_root=CLI_DIR)
    patch_res = engine.apply_patch(
        base_apk=validated_base_apk,
        work_dir=work_dir,
    )

    # Stage 5: Manifest Injection & AAPT2 Compilation
    builder = Builder(workspace_root=CLI_DIR)
    binary_manifest = builder.inject_manifest(
        base_apk=validated_base_apk,
        work_dir=work_dir,
    )

    # Stage 6: Intermediate Unsigned Packaging
    raw_apk = os.path.join(work_dir, "raw_wiskey.apk")
    builder.package_apk(
        base_apk=validated_base_apk,
        merged_classes_dex=patch_res["merged_dex_path"],
        binary_manifest=binary_manifest,
        output_raw_apk=raw_apk,
    )

    # Stage 7: Zipalign & Apksigner Signing
    signer = Signer(workspace_root=CLI_DIR)
    aligned_apk = os.path.join(work_dir, "aligned_wiskey.apk")
    signer.align(raw_apk, aligned_apk)

    ks_config = signer.ensure_keystore(keystore_path=args.keystore)
    signer.sign(aligned_apk, ks_config, output_apk=output_apk)

    # Stage 8: Output Verification & Audit
    verifier = Verifier(workspace_root=CLI_DIR)
    report = verifier.verify(output_apk, base_apk_path=validated_base_apk)

    if report.is_valid:
        print(f"{Colors.BOLD}{Colors.GREEN}{'=' * 64}{Colors.RESET}")
        print(f"{Colors.BOLD}{Colors.GREEN}   🎉 WISKEY BUILD & VERIFICATION COMPLETED SUCCESSFULLY!{Colors.RESET}")
        print(f"   Saved to: {Colors.BOLD}{output_apk}{Colors.RESET}")
        print(f"   Size: {report.file_size:,} bytes | SHA-256: {report.sha256[:16]}...")
        print(f"{Colors.BOLD}{Colors.GREEN}{'=' * 64}{Colors.RESET}\n")
        return 0
    else:
        print_error("Build completed but final verification audit failed.")
        return 1

def main():
    parser = argparse.ArgumentParser(
        prog="wiskey-patcher.py",
        description="WISKEY — Standalone Python Patcher CLI for Google Gboard 18.6.3",
        formatter_class=argparse.RawDescriptionHelpFormatter,
    )
    parser.add_argument("--version", action="version", version=f"Wiskey Patcher {PATCHER_VERSION}")

    subparsers = parser.add_subparsers(dest="command", help="Available subcommands")

    # doctor
    p_doctor = subparsers.add_parser("doctor", help="Environment and dependency diagnostics")
    p_doctor.add_argument("-v", "--verbose", action="store_true", help="Display verbose output")

    # source
    p_source = subparsers.add_parser("source", help="Validate user-supplied base and split APK files")
    p_source.add_argument("path", help="Path to APK file, directory of splits, or .apks archive")
    p_source.add_argument("--work-dir", help="Custom temporary working directory")

    # inspect
    p_inspect = subparsers.add_parser("inspect", help="Inspect Gboard source compatibility")
    p_inspect.add_argument("apk", help="Path to APK to inspect")

    # plan
    p_plan = subparsers.add_parser("plan", help="Display the patch operations without modifying files")
    p_plan.add_argument("apk", help="Path to base APK to plan against")

    # patch
    p_patch = subparsers.add_parser("patch", help="Disassemble and merge extension smali into classes.dex")
    p_patch.add_argument("apk", help="Path to base APK")
    p_patch.add_argument("--work-dir", help="Custom temporary working directory")
    p_patch.add_argument("--extension-dex", help="Custom precompiled extension classes.dex")

    # build
    p_build = subparsers.add_parser("build", help="Rebuild the intermediate unsigned APK")
    p_build.add_argument("apk", help="Path to base APK")
    p_build.add_argument("-o", "--output", help="Output path for unsigned APK")
    p_build.add_argument("--work-dir", help="Custom temporary working directory")
    p_build.add_argument("--extension-dex", help="Custom precompiled extension classes.dex")

    # sign
    p_sign = subparsers.add_parser("sign", help="Align and sign APK with local keystore")
    p_sign.add_argument("apk", help="Path to APK to sign")
    p_sign.add_argument("-o", "--output", help="Output path for signed APK")
    p_sign.add_argument("--keystore", help="Path to custom keystore")
    p_sign.add_argument("--alias", help="Key alias")
    p_sign.add_argument("--storepass", help="Keystore password")
    p_sign.add_argument("--keypass", help="Key password")

    # verify
    p_verify = subparsers.add_parser("verify", help="Verify signature, alignment, badging, and integrity")
    p_verify.add_argument("apk", help="Path to APK to verify")
    p_verify.add_argument("-b", "--base", help="Optional path to original base APK for hash delta comparison")

    # audit-align
    p_align = subparsers.add_parser("audit-align", help="Audit ELF LOAD-segment and ZIP page alignments")
    p_align.add_argument("apk", help="Path to APK to audit")
    p_align.add_argument("-v", "--verbose", action="store_true", help="Verbose details")

    # clean
    p_clean = subparsers.add_parser("clean", help="Remove generated temporary working files")
    p_clean.add_argument("--work-dir", help="Custom temporary working directory to clean")

    # run (end-to-end)
    p_run = subparsers.add_parser("run", help="Full automated build pipeline")
    p_run.add_argument("source", help="Path to base APK, split directory, or .apks archive")
    p_run.add_argument("-o", "--output", help="Final output APK path (default: output/Wiskey.apk)")
    p_run.add_argument("--keystore", help="Path to custom signing keystore")
    p_run.add_argument("--work-dir", help="Custom temporary working directory")
    p_run.add_argument("--skip-doctor", action="store_true", help="Skip pre-flight diagnostics")

    args = parser.parse_args()

    if not args.command:
        parser.print_help()
        sys.exit(0)

    handlers = {
        "doctor": cmd_doctor,
        "source": cmd_source,
        "inspect": cmd_inspect,
        "plan": cmd_plan,
        "patch": cmd_patch,
        "build": cmd_build,
        "sign": cmd_sign,
        "verify": cmd_verify,
        "audit-align": cmd_audit_align,
        "clean": cmd_clean,
        "run": cmd_run,
    }

    handler = handlers.get(args.command)
    if handler:
        sys.exit(handler(args))
    else:
        parser.print_help()
        sys.exit(1)

if __name__ == "__main__":
    main()
