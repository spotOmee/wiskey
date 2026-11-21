"""
Wiskey Patcher — Toolchain & Environment Diagnostics (doctor)
Author: MD Hamee Ali
License: GNU General Public License v3.0 (GPL-3.0)
"""

import os
import sys
import platform
import subprocess
from typing import Dict, List, Tuple
from .common import (
    TOOL_DEPENDENCIES,
    resolve_android_jar,
    resolve_r8_jar,
    which,
    print_header,
    print_success,
    print_error,
    print_warning,
    print_info,
    Colors,
)

def run_doctor(verbose: bool = False) -> bool:
    """Runs system diagnostics on all required tools and libraries."""
    print_header("Environment & Toolchain Diagnostics")
    
    all_ok = True
    results: List[Tuple[str, str, bool, str]] = []

    # 1. Host Architecture & OS
    arch = platform.machine()
    sys_name = platform.system()
    print_info(f"Host OS: {sys_name} ({platform.platform()})")
    print_info(f"Host Architecture: {arch}")
    if arch not in ["aarch64", "arm64", "x86_64"]:
        print_warning(f"Uncommon CPU architecture: {arch}. Wiskey target is arm64-v8a.")

    # 2. Python Version Check
    py_ver = f"{sys.version_info.major}.{sys.version_info.minor}.{sys.version_info.micro}"
    if sys.version_info >= (3, 8):
        results.append(("python3", py_ver, True, "Python 3.8+ satisfied"))
    else:
        results.append(("python3", py_ver, False, "Python 3.8+ required"))
        all_ok = False

    # 3. Android Build Tools
    tools_to_check = [
        ("aapt2", ["aapt2", "version"]),
        ("aapt", ["aapt", "version"]),
        ("baksmali", ["baksmali", "--version"]),
        ("smali", ["smali", "--version"]),
        ("zipalign", ["zipalign", "-h"]),
        ("apksigner", ["apksigner", "--version"]),
        ("java", ["java", "-version"]),
        ("javac", ["javac", "-version"]),
    ]

    for tool, ver_cmd in tools_to_check:
        bin_path = which(tool)
        if bin_path:
            # Query version
            ver_str = "Installed"
            try:
                p = subprocess.run(ver_cmd, capture_output=True, text=True, check=False)
                out = (p.stdout + p.stderr).strip().splitlines()
                if out:
                    ver_str = out[0].strip()[:40]
            except Exception:
                pass
            results.append((tool, bin_path, True, ver_str))
        else:
            hint = f"Install via 'apt install {tool}' or install Android SDK build-tools"
            if tool in ["baksmali", "smali"]:
                hint = "Install smali/baksmali in /bin or /usr/bin"
            results.append((tool, "NOT FOUND", False, hint))
            all_ok = False

    # 4. Required Framework JARs
    jar_checks = [
        ("android.jar", resolve_android_jar(), "Android SDK Platform library (API 34/35/36)"),
        ("r8.jar", resolve_r8_jar(), "R8/D8 compiler tool library"),
    ]

    for name, path, desc in jar_checks:
        if os.path.exists(path) and os.path.isfile(path) and os.path.getsize(path) > 1000000:
            sz_mb = os.path.getsize(path) / (1024 * 1024)
            results.append((name, path, True, f"{sz_mb:.1f} MB ({desc})"))
        else:
            results.append((name, path, False, f"Missing {desc}. Set via environment variable."))
            all_ok = False

    # 5. Scratch/Temp Directory Access
    tmp_writable = os.access("/tmp", os.W_OK | os.X_OK)
    if tmp_writable:
        results.append(("/tmp workspace", "/tmp", True, "Writable temporary directory"))
    else:
        results.append(("/tmp workspace", "/tmp", False, "Directory not writable"))
        all_ok = False

    # Print Formatted Table
    print("\n  " + "-" * 76)
    print(f"  {Colors.BOLD}{'COMPONENT':<20} {'STATUS':<10} {'PATH / DETAILS':<44}{Colors.RESET}")
    print("  " + "-" * 76)

    for comp, path, status, note in results:
        status_badge = f"{Colors.GREEN}PASS{Colors.RESET}" if status else f"{Colors.RED}FAIL{Colors.RESET}"
        print(f"  {comp:<20} {status_badge:<19} {note[:44]}")
        if not status and verbose:
            print_error(f"  -> Path checked: {path}")

    print("  " + "-" * 76)

    if all_ok:
        print_success("All system prerequisites and build dependencies are SATISFIED!")
        print_info("The Wiskey Patcher is ready to inspect, patch, build, and sign.")
    else:
        print_error("Some required dependencies are MISSING. Please resolve them before patching.")

    return all_ok
