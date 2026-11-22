"""
Wiskey Patcher — Common Constants, Data Models & Utilities
Author: MD Hamee Ali
License: GNU General Public License v3.0 (GPL-3.0)
"""

import os
import sys
import shutil
import zipfile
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
        "packages": ["com.android.inputmethod.latin", "com.google.android.inputmethod.latin", "com.akshaykadam.pixelboard", "com.mdhameeali.wiskey"],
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

# Canonical Gboard / PixelBoard 18.6.3 Obfuscated Adaptive Launcher Icon Mapping
ICON_RESOURCE_MAP: Dict[str, str] = {
    "res/cuu.webp": "cuu.webp",  # mdpi background
    "res/Tcw.webp": "Tcw.webp",  # hdpi background
    "res/3b_.webp": "3b_.webp",  # xhdpi background
    "res/JN5.webp": "JN5.webp",  # xxhdpi background
    "res/uRn.webp": "uRn.webp",  # xxxhdpi background
    "res/eRH.webp": "eRH.webp",  # mdpi foreground
    "res/FKo.webp": "FKo.webp",  # hdpi foreground
    "res/EJy.webp": "EJy.webp",  # xhdpi foreground
    "res/ZCC.webp": "ZCC.webp",  # xxhdpi foreground
    "res/aQv.webp": "aQv.webp",  # xxxhdpi foreground
}

def resolve_icons_dir(workspace_root: Optional[str] = None) -> Optional[str]:
    """Resolves the canonical directory containing compiled Wiskey icon WebP replacements."""
    # 1. Package-internal assets (standalone distribution mode)
    pkg_assets = os.path.join(os.path.dirname(os.path.abspath(__file__)), "assets", "icons", "apk_res")
    if os.path.isdir(pkg_assets):
        return pkg_assets

    # 2. Workspace root assets
    if workspace_root:
        ws_assets = os.path.join(os.path.abspath(workspace_root), "assets", "icons", "apk_res")
        if os.path.isdir(ws_assets):
            return ws_assets

    # 3. Relative fallback from current directory
    cwd_assets = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "assets", "icons", "apk_res"))
    if os.path.isdir(cwd_assets):
        return cwd_assets

    return None

def resolve_android_jar() -> str:
    """Intelligently resolves android.jar from environment, local PRoot, or Android SDK platforms."""
    if "ANDROID_JAR" in os.environ and os.path.exists(os.environ["ANDROID_JAR"]):
        return os.environ["ANDROID_JAR"]
    if os.path.exists("/home/tools/android.jar"):
        return "/home/tools/android.jar"
    android_home = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    if android_home:
        for api in (35, 34, 33, 32, 31, 30, 29):
            p = os.path.join(android_home, "platforms", f"android-{api}", "android.jar")
            if os.path.exists(p):
                return p
    return "/home/tools/android.jar"

def resolve_r8_jar() -> str:
    """Intelligently resolves r8.jar or d8.jar from environment, local PRoot, or Android SDK paths."""
    if "R8_JAR" in os.environ and os.path.exists(os.environ["R8_JAR"]) and os.path.getsize(os.environ["R8_JAR"]) > 1000000:
        return os.environ["R8_JAR"]
    if os.path.exists("/home/tools/r8.jar") and os.path.getsize("/home/tools/r8.jar") > 1000000:
        return "/home/tools/r8.jar"
    if os.path.exists("/tmp/tools/r8.jar") and os.path.getsize("/tmp/tools/r8.jar") > 1000000:
        return "/tmp/tools/r8.jar"
    android_home = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    if android_home:
        for root, dirs, files in os.walk(android_home):
            for name in ("d8.jar", "r8.jar"):
                if name in files:
                    candidate = os.path.join(root, name)
                    if os.path.getsize(candidate) > 1000000:
                        return candidate
    return "/home/tools/r8.jar"

# Default Paths (overridable via environment variables or auto-discovered from SDK)
DEFAULT_ANDROID_JAR = resolve_android_jar()
DEFAULT_R8_JAR = resolve_r8_jar()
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

class SecurityError(Exception):
    """Raised when a security boundary violation, Zip Slip, or path traversal is detected."""
    pass

DEFAULT_SUBPROCESS_TIMEOUT = 120  # 2 minutes default timeout per tool command
MAX_ZIP_EXTRACT_SIZE = 1024 * 1024 * 1024  # 1 GB max uncompressed limit
MAX_ZIP_EXTRACT_FILES = 30000  # Max 30k files to prevent zip bombs

def safe_extract_zip(zip_file: zipfile.ZipFile, target_dir: str, max_size: int = MAX_ZIP_EXTRACT_SIZE, max_files: int = MAX_ZIP_EXTRACT_FILES):
    """
    Safely extracts all files from a ZIP archive enforcing:
    1. Zip Slip / directory traversal prevention.
    2. Symbolic link rejection (links pointing outside boundary).
    3. Zip bomb / archive size exhaustion protection.
    4. Permission restriction on created workspace (0700).
    """
    target_dir = os.path.abspath(target_dir)
    os.makedirs(target_dir, mode=0o700, exist_ok=True)
    os.chmod(target_dir, 0o700)

    total_uncompressed = 0
    file_count = 0

    for info in zip_file.infolist():
        file_count += 1
        if file_count > max_files:
            raise SecurityError(f"Archive rejected: file count exceeds safety limit ({max_files} files)")

        total_uncompressed += info.file_size
        if total_uncompressed > max_size:
            raise SecurityError(f"Archive rejected: uncompressed size exceeds safety limit ({max_size / (1024*1024):.0f} MB)")

        # Validate canonical path
        dest_path = os.path.abspath(os.path.join(target_dir, info.filename))
        if not dest_path.startswith(target_dir + os.sep) and dest_path != target_dir:
            raise SecurityError(f"Zip Slip / Path traversal attack detected in entry: '{info.filename}'")

        # Reject symbolic links
        # UNIX file mode in upper 16 bits of external_attr
        unix_mode = info.external_attr >> 16
        if unix_mode and (unix_mode & 0o170000) == 0o120000:
            raise SecurityError(f"Symbolic link entry rejected inside APK archive: '{info.filename}'")

        # Extract safely
        if info.filename.endswith("/"):
            os.makedirs(dest_path, mode=0o700, exist_ok=True)
        else:
            os.makedirs(os.path.dirname(dest_path), mode=0o700, exist_ok=True)
            with zip_file.open(info) as src, open(dest_path, "wb") as dst:
                while chunk := src.read(65536):
                    dst.write(chunk)
            os.chmod(dest_path, 0o600)

def which(cmd: str) -> Optional[str]:
    """Finds binary path in PATH or common Android/PRoot locations."""
    path = shutil.which(cmd)
    if path:
        return path
    fallback_locations = [
        f"/usr/local/bin/{cmd}",
        f"/bin/{cmd}",
        f"/usr/bin/{cmd}",
        f"/usr/lib/android-sdk/build-tools/debian/{cmd}",
        f"/home/tools/{cmd}",
    ]
    for loc in fallback_locations:
        if os.path.exists(loc) and os.access(loc, os.X_OK):
            return loc
    android_home = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    if android_home:
        import glob
        matches = glob.glob(os.path.join(android_home, "build-tools", "*", cmd))
        if matches:
            return sorted(matches)[-1]
    return None

def run_command(
    cmd: List[str],
    desc: str = "",
    capture: bool = True,
    timeout: int = DEFAULT_SUBPROCESS_TIMEOUT,
) -> subprocess.CompletedProcess:
    """Executes a command securely without shell=True to avoid injection, with timeout enforcement."""
    try:
        res = subprocess.run(
            cmd,
            capture_output=capture,
            text=True,
            check=False,
            timeout=timeout,
        )
        return res
    except subprocess.TimeoutExpired as e:
        print_error(f"Command timed out after {timeout}s: {' '.join(cmd)}")
        raise RuntimeError(f"Command timed out after {timeout} seconds: {cmd[0]}") from e
    except FileNotFoundError as e:
        print_error(f"Required tool not found for command: {' '.join(cmd)}")
        raise e
