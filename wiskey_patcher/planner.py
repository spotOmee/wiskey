"""
Wiskey Patcher — Execution Planner (plan)
Author: MD Hamee Ali
License: GNU General Public License v3.0 (GPL-3.0)
"""

from typing import Dict, List, Any
from .common import print_header, print_step, print_info, Colors
from .inspector import InspectionResult

class ExecutionPlanner:
    """Generates and displays the transformation plan without mutating files."""

    @classmethod
    def generate_plan(cls, res: InspectionResult) -> List[Dict[str, Any]]:
        plan = [
            {
                "id": "STEP_1_VERIFY",
                "title": "Base APK & Dependency Pre-flight Verification",
                "operations": [
                    f"Validate Gboard 18.6.3 version code ({res.version_code}) and ABI ({', '.join(res.native_abis)})",
                    f"Validate input cryptographic digest ({res.sha256[:16]}...)",
                    "Confirm presence of required toolchain (aapt2, baksmali, smali, d8, apksigner)",
                ],
                "mutates_files": False
            },
            {
                "id": "STEP_2_DISASSEMBLE",
                "title": "Bytecode Disassembly",
                "operations": [
                    "Extract classes.dex from base APK into isolated temporary workspace",
                    "Disassemble classes.dex to Smali bytecode using native baksmali",
                    f"Locate and verify Gemini Rambler voice hook target: {res.package_name}/Lffh;->j()",
                ],
                "mutates_files": False
            },
            {
                "id": "STEP_3_COMPILE_EXTENSION",
                "title": "Wiskey Open-Source Extension Compilation",
                "operations": [
                    "Compile extension Java sources (WisBubbleService, VoiceAccessibilityService, WiskeyThemeManager)",
                    "Compile terminal safety adapters (TermuxAdapter, AndroidIdeAdapter, GenericTerminalAdapter)",
                    "Convert compiled extension bytecode to DEX using D8 desugarer (minSdk 21)",
                    "Disassemble extension DEX to Smali for seamless bytecode integration",
                ],
                "mutates_files": False
            },
            {
                "id": "STEP_4_BYTECODE_MERGE",
                "title": "Smali Bytecode Merge & Hook Injection",
                "operations": [
                    "Merge com/akshaykadam/pixelboard/extension/wiskey into disassembled Gboard base",
                    "Inject GboardRamblerDictationRuntime forwarder into Lffh;->j()",
                    "Reassemble merged Smali bytecode tree into classes.dex using native smali",
                ],
                "mutates_files": False
            },
            {
                "id": "STEP_5_MANIFEST_SYNTHESIS",
                "title": "Binary Manifest Synthesis (AAPT2)",
                "operations": [
                    "Inject uses-permission: SYSTEM_ALERT_WINDOW (Floating bubble)",
                    "Inject uses-permission: FOREGROUND_SERVICE_SPECIAL_USE",
                    "Declare service: WisBubbleService (foregroundServiceType='specialUse')",
                    "Declare service: VoiceAccessibilityService (BIND_ACCESSIBILITY_SERVICE)",
                    "Compile binary AndroidManifest.xml using aapt2 link against base APK resources",
                ],
                "mutates_files": False
            },
            {
                "id": "STEP_6_PACKAGING",
                "title": "Intermediate APK Assembly",
                "operations": [
                    "Stream original base assets, resources.arsc, and native 64-bit libraries into new container",
                    "Exclude original stale META-INF signature block",
                    "Insert newly assembled classes.dex",
                    "Insert newly compiled binary AndroidManifest.xml",
                ],
                "mutates_files": False
            },
            {
                "id": "STEP_7_ALIGN_AND_SIGN",
                "title": "4-Byte Page Alignment & Local Keystore Signing",
                "operations": [
                    "Execute 4-byte page alignment using zipalign (zipalign -f -p 4)",
                    "Load user-controlled local keystore (or auto-generate in ~/.wiskey/)",
                    "Cryptographically sign aligned APK with apksigner (v1, v2, v3 schemes enabled)",
                ],
                "mutates_files": False
            },
            {
                "id": "STEP_8_POST_VERIFY",
                "title": "Post-Build Integrity Verification",
                "operations": [
                    "Verify cryptographic signature validity and certificate subject with apksigner verify",
                    "Verify 4-byte memory-mapped page alignment with zipalign -c -v 4",
                    "Verify AndroidManifest badging and permissions with aapt dump badging",
                    "Calculate and record final output SHA-256 digest",
                ],
                "mutates_files": False
            }
        ]
        return plan

    @classmethod
    def print_plan(cls, res: InspectionResult):
        plan = cls.generate_plan(res)
        print_header("Wiskey Patcher — Execution Plan")
        print_info(f"Source Base: {res.apk_path} (Compatible: {res.is_compatible})")
        print_info("Execution Mode: DRY-RUN (Zero files will be mutated during planning)")

        for idx, step in enumerate(plan, 1):
            print(f"\n  {Colors.BOLD}{Colors.BLUE}[{idx}/{len(plan)}] {step['title']}{Colors.RESET}")
            for op in step["operations"]:
                print(f"    • {op}")

        print("\n  " + "-" * 64)
        print(f"  {Colors.GREEN}Plan generated successfully. Execute 'wiskey-patcher.py patch' to proceed.{Colors.RESET}")
        print("  " + "-" * 64 + "\n")

# Module-level convenience functions
def generate_plan(res: InspectionResult) -> List[Dict[str, Any]]:
    return ExecutionPlanner.generate_plan(res)

def print_plan(res_or_plan: Any):
    if isinstance(res_or_plan, InspectionResult):
        ExecutionPlanner.print_plan(res_or_plan)
    elif isinstance(res_or_plan, list):
        print_header("Wiskey Patcher — Execution Plan")
        print_info("Execution Mode: DRY-RUN (Zero files will be mutated during planning)")
        for idx, step in enumerate(res_or_plan, 1):
            print(f"\n  {Colors.BOLD}{Colors.BLUE}[{idx}/{len(res_or_plan)}] {step['title']}{Colors.RESET}")
            for op in step["operations"]:
                print(f"    • {op}")
        print("\n  " + "-" * 64)
        print(f"  {Colors.GREEN}Plan generated successfully.{Colors.RESET}")
        print("  " + "-" * 64 + "\n")

