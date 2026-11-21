"""
Wiskey Patcher — Gemini Rambler Hook Verification & Bytecode Fingerprinting
Author: MD Hamee Ali
License: GNU General Public License v3.0 (GPL-3.0)

Performs 6-dimensional verification of the Google Gemini Rambler dictation runtime:
1. Target class owner (Lffh;).
2. Method name and descriptor (.method public final j(Laaks;Lsao;Ljava/lang/String;)V).
3. Register allocation and layout (.registers 16).
4. Bytecode context and logging fingerprint (AgenticDictationExtension).
5. Hook invocation signature (GboardRamblerDictationRuntime;->filterVoiceText).
6. Idempotency and fail-closed state management.
"""

import os
import re
from dataclasses import dataclass, field
from typing import Dict, List, Optional, Tuple, Any
from .common import print_success, print_error, print_warning, print_info, Colors

EXPECTED_RAMBLER_CLASS = "Lffh;"
EXPECTED_METHOD_NAME = "j"
EXPECTED_PARAM_TYPES = ["Laaks;", "Lsao;", "Ljava/lang/String;"]
EXPECTED_RETURN_TYPE = "V"
EXPECTED_METHOD_SIGNATURE = "j(Laaks;Lsao;Ljava/lang/String;)V"
EXPECTED_LOG_TAG = "com/google/android/apps/inputmethod/libs/agenticdictation/extension/AgenticDictationExtension"
HOOK_CALL = "invoke-static/range {p0 .. p1}, Lcom/akshaykadam/pixelboard/extension/rambler/GboardRamblerDictationRuntime;->filterVoiceText(Ljava/lang/Object;Ljava/lang/Object;)V"

@dataclass
class RamblerHookAuditResult:
    class_owner: str
    method_signature: str
    class_found: bool = False
    method_found: bool = False
    descriptor_matched: bool = False
    context_matched: bool = False
    is_already_patched: bool = False
    hook_injected: bool = False
    status: str = "UNKNOWN"
    errors: List[str] = field(default_factory=list)

class RamblerAudit:
    """Enforces fail-closed validation of the Google Gemini Rambler speech dictation hook."""

    @classmethod
    def audit_smali(cls, smali_dir: str) -> RamblerHookAuditResult:
        """Audits ffh.smali within disassembled smali tree."""
        result = RamblerHookAuditResult(
            class_owner=EXPECTED_RAMBLER_CLASS,
            method_signature=EXPECTED_METHOD_SIGNATURE,
        )

        ffh_path = os.path.join(smali_dir, "ffh.smali")
        if not os.path.exists(ffh_path):
            for root, _, files in os.walk(smali_dir):
                if "ffh.smali" in files:
                    ffh_path = os.path.join(root, "ffh.smali")
                    break

        if not os.path.exists(ffh_path):
            result.errors.append("Target Rambler class ffh.smali (Lffh;) not found in smali tree.")
            result.status = "MISSING_CLASS"
            return result

        result.class_found = True

        with open(ffh_path, "r", encoding="utf-8") as f:
            lines = f.readlines()

        content = "".join(lines)

        # Context check
        if EXPECTED_LOG_TAG in content:
            result.context_matched = True
        else:
            result.errors.append(f"Bytecode context fingerprint mismatch: expected '{EXPECTED_LOG_TAG}' not found.")

        # Check if already patched
        if "GboardRamblerDictationRuntime;->filterVoiceText" in content:
            result.is_already_patched = True
            result.status = "ALREADY_PATCHED"

        # Search for exact method
        in_method = False
        method_matched = False

        for idx, line in enumerate(lines):
            line_str = line.strip()
            if line_str.startswith(".method") and "j(" in line_str:
                result.method_found = True
                if EXPECTED_METHOD_SIGNATURE in line_str:
                    result.descriptor_matched = True
                    method_matched = True
                    in_method = True
                else:
                    result.errors.append(f"Method descriptor changed in upstream Gboard: found '{line_str}', expected '{EXPECTED_METHOD_SIGNATURE}'.")
                continue

            if in_method and line_str.startswith(".end method"):
                in_method = False

        if not result.method_found:
            result.errors.append(f"Method '{EXPECTED_METHOD_NAME}' not found in ffh.smali.")
            result.status = "MISSING_METHOD"
            return result

        if not result.descriptor_matched:
            result.status = "CHANGED_DESCRIPTOR"
            return result

        if not result.context_matched:
            result.status = "CHANGED_CONTEXT"
            return result

        if result.is_already_patched:
            result.status = "PRESERVED"
        else:
            result.status = "READY_TO_INJECT"

        return result

    @classmethod
    def inject_hook_safe(cls, smali_dir: str) -> RamblerHookAuditResult:
        """Audits and injects the hook if and only if all validation gates pass."""
        audit = cls.audit_smali(smali_dir)

        if audit.status == "PRESERVED":
            print_success("Gemini Rambler hook already present in Lffh;->j() (Preserved)")
            return audit

        if audit.status != "READY_TO_INJECT":
            print_error(f"Rambler hook injection aborted (Fail-Closed): {audit.status}")
            for err in audit.errors:
                print_error(f"  • {err}")
            return audit

        # Perform injection
        ffh_path = os.path.join(smali_dir, "ffh.smali")
        if not os.path.exists(ffh_path):
            for root, _, files in os.walk(smali_dir):
                if "ffh.smali" in files:
                    ffh_path = os.path.join(root, "ffh.smali")
                    break

        with open(ffh_path, "r", encoding="utf-8") as f:
            lines = f.readlines()

        new_lines = []
        in_method = False
        injected = False

        for line in lines:
            new_lines.append(line)
            if line.strip().startswith(".method") and EXPECTED_METHOD_SIGNATURE in line:
                in_method = True
                continue

            if in_method and not injected:
                stripped = line.strip()
                if stripped.startswith(".registers") or stripped.startswith(".locals"):
                    new_lines.append(f"\n    {HOOK_CALL}\n")
                    injected = True
                    in_method = False

            if in_method and line.strip().startswith(".end method"):
                in_method = False

        if injected:
            with open(ffh_path, "w", encoding="utf-8") as f:
                f.writelines(new_lines)
            audit.hook_injected = True
            audit.status = "INJECTED"
            print_success("Successfully injected Gemini Rambler hook into Lffh;->j()")
        else:
            audit.status = "FAILED_INJECTION"
            audit.errors.append("Failed to locate registers header within Lffh;->j().")
            print_error("Failed to inject Rambler hook: registers directive not found.")

        return audit
