"""
Wiskey Patcher — Common Constants, Data Models & Utilities
Author: MD Hamee Ali
License: GNU General Public License v3.0 (GPL-3.0)
"""

import os
import sys
import shutil
import hashlib
import subprocess
from typing import Dict, List, Optional, Tuple, Any

# Patcher Version
PATCHER_VERSION = "1.0.0-rc1"
PATCHER_AUTHOR = "MD Hamee Ali"

# Supported Gboard 18.6.3 Targets
SUPPORTED_GBOARD_BUILDS = {
    "176071768": {
        "version_name": "18.6.3.1002251336-release-arm64-v8a",
        "version_code": 176071768,
        "target_sdk": 34,
        "min_sdk": 21,
        "abi": "arm64-v8a",
        "packages": ["com.android.inputmethod.latin", "com.google.android.inputmethod.latin", "com.akshaykadam.pixelboard"],
        "required_libs": [
            "lib/arm64-v8a/libdictation_jni.so",
            "lib/arm64-v8a/libintegrated_shared_object.so",
            "lib/arm64-v8a/libtensorflow_jni.so",
        ],
        "rambler_class": "Lffh;",
        "rambler_method": "j()",
    }
}

# Known Baseline SHA-256 Digests
KNOWN_BASELINE_HASHES = {
    "19a7fb358cf5ed40a947eed905943a9b0194b2f4d95d795f598c06d9095c916d": "PixelBoard 1.3.5 Base APK (Gboard 18.6.3)",
}

# Required CLI Tools
TOOL_DEPENDENCIES = ["python3", "aapt2", "aapt", "baksmali", "smali", "zipalign", "apksigner", "java", "javac"]

# Default Paths (overridable via environment variables)
DEFAULT_ANDROID_JAR = os.environ.get("ANDROID_JAR", "/home/tools/android.jar")
DEFAULT_R8_JAR = os.environ.get("R8_JAR", "/home/tools/r8.jar")
DEFAULT_AAPT2 = os.environ.get("AAPT2_PATH", "/bin/aapt2")
DEFAULT_AAPT = os.environ.get("AAPT_PATH", "/bin/aapt")

# Terminal Color Codes
class Colors:
    HEADER = "\033[95m"
    BLUE = "\033[94m"
    CYAN = "\033[96m"
    GREEN = "\033[92m"
    YELLOW = "\033[93m"
    RED = "\033[91m"
    RESET = "\033[0m"
    BOLD = "\033[1m"
    DIM = "\033[2m"

def print_header(title: str):
    print(f"\n{Colors.BOLD}{Colors.CYAN}{'=' * 64}{Colors.RESET}")
    print(f"{Colors.BOLD}{Colors.CYAN}   🎹 WISKEY PATCHER — {title.upper()}{Colors.RESET}")
    print(f"{Colors.BOLD}{Colors.CYAN}{'=' * 64}{Colors.RESET}")

def print_step(step_num: int, title: str):
    print(f"\n{Colors.BOLD}{Colors.BLUE}[Step {step_num}] {title}{Colors.RESET}")

def print_success(msg: str):
    print(f"  {Colors.GREEN}✅ {msg}{Colors.RESET}")

def print_info(msg: str):
    print(f"  {Colors.DIM}ℹ️  {msg}{Colors.RESET}")

def print_warning(msg: str):
    print(f"  {Colors.YELLOW}⚠️  {msg}{Colors.RESET}")

def print_error(msg: str):
    print(f"  {Colors.RED}❌ {msg}{Colors.RESET}")

def sha256_file(filepath: str) -> str:
    """Computes SHA-256 checksum of a file."""
    h = hashlib.sha256()
    with open(filepath, "rb") as f:
        while chunk := f.read(65536):
            h.update(chunk)
    return h.hexdigest()

def sha1_file(filepath: str) -> str:
    """Computes SHA-1 checksum of a file."""
    h = hashlib.sha1()
    with open(filepath, "rb") as f:
        while chunk := f.read(65536):
            h.update(chunk)
    return h.hexdigest()

def which(cmd: str) -> Optional[str]:
    """Finds binary path in PATH or common Android/PRoot locations."""
    path = shutil.which(cmd)
    if path:
        return path
    fallback_locations = [
        f"/bin/{cmd}",
        f"/usr/bin/{cmd}",
        f"/usr/lib/android-sdk/build-tools/debian/{cmd}",
        f"/home/tools/{cmd}",
    ]
    for loc in fallback_locations:
        if os.path.exists(loc) and os.access(loc, os.X_OK):
            return loc
    return None

def run_command(cmd: List[str], desc: str = "", capture: bool = True) -> subprocess.CompletedProcess:
    """Executes a command securely without shell=True to avoid injection."""
    try:
        res = subprocess.run(cmd, capture_output=capture, text=True, check=False)
        if res.returncode != 0 and capture:
            pass # caller handles result
        return res
    except FileNotFoundError as e:
        print_error(f"Required tool not found for command: {' '.join(cmd)}")
        raise e
