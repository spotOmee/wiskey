"""
Wiskey Patcher — Bytecode Disassembly, Extension Injection & Smali Patching Engine
Author: MD Hamee Ali
License: GNU General Public License v3.0 (GPL-3.0)
"""

import os
import sys
import shutil
import zipfile
import subprocess
from typing import Dict, List, Optional, Any, Tuple
from .common import (
    which,
    run_command,
    print_step,
    print_success,
    print_error,
    print_warning,
    print_info,
    Colors,
    DEFAULT_ANDROID_JAR,
    DEFAULT_R8_JAR,
)

class PatcherEngine:
    """Manages extension compilation, smali disassembly, extension merge, and bytecode hook injection."""

    def __init__(self, workspace_root: Optional[str] = None):
        if workspace_root:
            self.workspace_root = os.path.abspath(workspace_root)
        else:
            # Default to Wiskey project root relative to this file
            self.workspace_root = os.path.abspath(
                os.path.join(os.path.dirname(__file__), "..")
            )
        self.baksmali_bin = which("baksmali") or "baksmali"
        self.smali_bin = which("smali") or "smali"
        self.java_bin = which("java") or "java"
        self.javac_bin = which("javac") or "javac"
        self.android_jar = DEFAULT_ANDROID_JAR
        self.r8_jar = DEFAULT_R8_JAR

    def compile_extension(self, work_dir: str, force_recompile: bool = False) -> str:
        """
        Compiles the Wiskey extension Java sources into a DEX artifact.
        Falls back to extracting prebuilt extension DEX from PixelBoard.mpp if compiler is unavailable.
        """
        out_dex = os.path.join(work_dir, "extension_dex", "classes.dex")
        if not force_recompile and os.path.exists(out_dex):
            return out_dex

        os.makedirs(os.path.dirname(out_dex), exist_ok=True)

        # Check if build_wiskey_extension.py script exists
        build_script = os.path.join(self.workspace_root, "tools", "build_wiskey_extension.py")
        mpp_path = os.path.join(self.workspace_root, "patches", "PixelBoard.mpp")

        # Attempt compilation from source if javac and r8.jar exist
        if os.path.exists(build_script) and which("javac") and os.path.exists(self.r8_jar):
            print_info("Compiling Wiskey extension directly from Java source...")
            res = subprocess.run(
                [sys.executable, build_script],
                cwd=self.workspace_root,
                capture_output=True,
                text=True,
            )
            if res.returncode == 0:
                # build_wiskey_extension.py produces /tmp/wiskey_build/out_dex/classes.dex
                default_compiled_dex = "/tmp/wiskey_build/out_dex/classes.dex"
                if os.path.exists(default_compiled_dex):
                    shutil.copyfile(default_compiled_dex, out_dex)
                    print_success(f"Wiskey extension compiled successfully ({os.path.getsize(out_dex):,} bytes)")
                    return out_dex

            print_warning("Source compilation failed or incomplete, falling back to prebuilt extension bundle...")
            if res.stderr:
                print_info(f"Compiler message: {res.stderr.strip()[:200]}")

        # Fallback: Extract from PixelBoard.mpp
        if os.path.exists(mpp_path):
            print_info(f"Extracting verified extension DEX from {os.path.basename(mpp_path)}...")
            with zipfile.ZipFile(mpp_path, "r") as z:
                ext_entry = "extensions/pixelboard-patches.rve"
                if ext_entry in z.namelist():
                    with open(out_dex, "wb") as f_out:
                        f_out.write(z.read(ext_entry))
                    print_success(f"Extracted extension DEX ({os.path.getsize(out_dex):,} bytes)")
                    return out_dex

        raise RuntimeError(
            "Could not compile Wiskey extension from source and no prebuilt extension bundle found. "
            "Ensure javac, android.jar, and r8.jar or patches/PixelBoard.mpp are available."
        )

    def apply_patch(
        self,
        base_apk: str,
        work_dir: str,
        extension_dex: Optional[str] = None,
        verbose: bool = False,
    ) -> Dict[str, Any]:
        """
        Disassembles base classes.dex, merges Wiskey extension, injects Rambler hooks, and reassembles DEX.
        """
        print_step(2, "Bytecode Disassembly & Smali Patching")

        os.makedirs(work_dir, exist_ok=True)
        orig_dex_path = os.path.join(work_dir, "base_classes.dex")
        smali_base_dir = os.path.join(work_dir, "smali_base")
        smali_ext_dir = os.path.join(work_dir, "smali_extension")
        merged_dex_path = os.path.join(work_dir, "merged_classes.dex")

        # 1. Extract base classes.dex
        print_info(f"Extracting classes.dex from {os.path.basename(base_apk)}...")
        with zipfile.ZipFile(base_apk, "r") as z:
            if "classes.dex" not in z.namelist():
                raise ValueError(f"Invalid APK: {base_apk} does not contain classes.dex")
            with open(orig_dex_path, "wb") as f:
                f.write(z.read("classes.dex"))

        # 2. Disassemble base classes.dex via baksmali
        print_info("Disassembling base classes.dex via baksmali...")
        if os.path.exists(smali_base_dir):
            shutil.rmtree(smali_base_dir)
        cmd_bak_base = [self.baksmali_bin, "d", orig_dex_path, "-o", smali_base_dir]
        res_bak_base = run_command(cmd_bak_base)
        if res_bak_base.returncode != 0:
            raise RuntimeError(f"baksmali disassembly of base APK failed: {res_bak_base.stderr}")

        # 3. Compile or get extension DEX
        if not extension_dex or not os.path.exists(extension_dex):
            extension_dex = self.compile_extension(work_dir)

        # 4. Disassemble extension DEX via baksmali
        print_info("Disassembling Wiskey extension classes via baksmali...")
        if os.path.exists(smali_ext_dir):
            shutil.rmtree(smali_ext_dir)
        cmd_bak_ext = [self.baksmali_bin, "d", extension_dex, "-o", smali_ext_dir]
        res_bak_ext = run_command(cmd_bak_ext)
        if res_bak_ext.returncode != 0:
            raise RuntimeError(f"baksmali disassembly of extension DEX failed: {res_bak_ext.stderr}")

        # 5. Merge extension smali into base smali directory
        target_pkg_dir = os.path.join(smali_base_dir, "com", "akshaykadam", "pixelboard")
        src_pkg_dir = os.path.join(smali_ext_dir, "com", "akshaykadam", "pixelboard")

        if not os.path.exists(src_pkg_dir):
            raise RuntimeError(f"Extension smali does not contain package com/akshaykadam/pixelboard: {smali_ext_dir}")

        if os.path.exists(target_pkg_dir):
            shutil.rmtree(target_pkg_dir)
        os.makedirs(os.path.dirname(target_pkg_dir), exist_ok=True)
        shutil.copytree(src_pkg_dir, target_pkg_dir)
        print_success("Merged Wiskey extension smali package into base class tree")

        # 6. Verify and Inject Gemini Rambler Voice Hook in Lffh;->j()
        hook_status = self._inject_rambler_hook(smali_base_dir)

        # 7. Assemble merged classes.dex via smali
        print_info("Assembling merged classes.dex via smali...")
        cmd_smali = [self.smali_bin, "a", smali_base_dir, "-o", merged_dex_path]
        res_smali = run_command(cmd_smali)
        if res_smali.returncode != 0:
            raise RuntimeError(f"smali assembly failed: {res_smali.stderr}")

        merged_dex_size = os.path.getsize(merged_dex_path)
        print_success(f"Merged classes.dex successfully assembled ({merged_dex_size:,} bytes)")

        return {
            "success": True,
            "merged_dex_path": merged_dex_path,
            "merged_dex_size": merged_dex_size,
            "rambler_hook_status": hook_status,
            "work_dir": work_dir,
        }

    def _inject_rambler_hook(self, smali_dir: str) -> str:
        """
        Locates Lffh;->j() (Gboard 18.6.3 Rambler dictation entrypoint) and injects:
        invoke-static/range {p0 .. p1}, Lcom/akshaykadam/pixelboard/extension/rambler/GboardRamblerDictationRuntime;->filterVoiceText(Ljava/lang/Object;Ljava/lang/Object;)V
        """
        hook_call = "invoke-static/range {p0 .. p1}, Lcom/akshaykadam/pixelboard/extension/rambler/GboardRamblerDictationRuntime;->filterVoiceText(Ljava/lang/Object;Ljava/lang/Object;)V"
        
        # Look for ffh.smali
        ffh_path = os.path.join(smali_dir, "ffh.smali")
        if not os.path.exists(ffh_path):
            # Try searching in subdirectories
            for root, _, files in os.walk(smali_dir):
                if "ffh.smali" in files:
                    ffh_path = os.path.join(root, "ffh.smali")
                    break

        if not os.path.exists(ffh_path):
            print_warning("Target Rambler class ffh.smali not found in smali tree.")
            return "NOT_FOUND"

        with open(ffh_path, "r", encoding="utf-8") as f:
            lines = f.readlines()

        # Check if hook already present
        content_str = "".join(lines)
        if "GboardRamblerDictationRuntime;->filterVoiceText" in content_str:
            print_success("Gemini Rambler hook already present in Lffh;->j() (Preserved)")
            return "PRESERVED"

        # Search for method j(Laaks;Lsao;Ljava/lang/String;)V or j(
        in_method = False
        method_start_idx = -1
        injected = False
        new_lines: List[str] = []

        for idx, line in enumerate(lines):
            new_lines.append(line)
            if line.strip().startswith(".method") and "j(" in line:
                in_method = True
                method_start_idx = idx
                continue

            if in_method and not injected:
                # Find the .registers or .locals directive to inject right after it
                stripped = line.strip()
                if stripped.startswith(".registers") or stripped.startswith(".locals"):
                    new_lines.append(f"\n    {hook_call}\n")
                    injected = True
                    in_method = False

            if in_method and line.strip().startswith(".end method"):
                in_method = False

        if injected:
            with open(ffh_path, "w", encoding="utf-8") as f:
                f.writelines(new_lines)
            print_success("Injected Gemini Rambler hook into Lffh;->j() successfully")
            return "INJECTED"
        else:
            print_warning("Method j() found in ffh.smali but registers header could not be located.")
            return "FAILED_LOCATE_REGISTERS"
