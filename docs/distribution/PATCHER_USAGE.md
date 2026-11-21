# WISKEY PATCHER — USER CLI USAGE GUIDE

**CLI Entrypoint:** `python3 wiskey-patcher.py`  
**Target Environment:** Android (Termux / PRoot Ubuntu), Desktop Linux (Debian/Ubuntu/Fedora/Arch), macOS, Windows (WSL2)  
**Author:** **MD Hamee Ali**  
**Foundation Base:** Google Gboard 18.6.3 (`176071768`)  
**License:** GNU General Public License v3.0 (GPL-3.0)  

---

## 1. Quick Start Guide (Automated Pipeline)

The fastest way to build Wiskey from a legitimately extracted Gboard base is using the `run` command:

```bash
python3 wiskey-patcher.py run /path/to/gboard_base.apk
```

By default, this will:
1. Run pre-flight environment checks (`doctor`).
2. Validate source APK format and native 64-bit binaries (`source`).
3. Inspect version code `176071768`, ABI `arm64-v8a`, and Rambler hook compatibility (`inspect`).
4. Display the dry-run execution plan (`plan`).
5. Disassemble and merge Wiskey extension smali (`patch`).
6. Inject permissions, register services, and compile binary manifest (`build`).
7. 4-byte memory-align and sign with a local keystore (`sign`).
8. Deep-verify signatures, alignment, badging, and SHA-256 digests (`verify`).
9. Output the finished APK to `output/Wiskey.apk`.

---

## 2. Obtaining a Legitimate Gboard 18.6.3 Base

Because Google Gboard contains proprietary intellectual property, Wiskey **never** redistributes Gboard APKs. Users extract the required base directly from their own Android devices:

### Method A: Extracting via ADB from Your Phone
```bash
# 1. Locate installed Gboard package path
adb shell pm path com.google.android.inputmethod.latin

# Example output on Android 14/15:
# package:/data/app/.../base.apk
# package:/data/app/.../split_config.arm64_v8a.apk
# package:/data/app/.../split_config.en.apk

# 2. Pull all splits into a local folder
mkdir -p gboard_splits
adb pull /data/app/.../base.apk ./gboard_splits/
adb pull /data/app/.../split_config.arm64_v8a.apk ./gboard_splits/

# 3. Feed the split directory directly to Wiskey Patcher:
python3 wiskey-patcher.py run ./gboard_splits/
```

### Method B: Extracting on Device (Termux / AndroidIDE)
```bash
# If running locally in Termux on your phone:
pm path com.google.android.inputmethod.latin
# Copy the base.apk and split_config.arm64_v8a.apk to your workspace
cp /data/app/.../base.apk ~/gboard_base.apk
```

---

## 3. Subcommand Reference

### 1. `doctor` — Toolchain & Dependency Audit
Checks all system tools and required libraries:
```bash
python3 wiskey-patcher.py doctor [-v]
```
Checks: `python3`, `aapt2`, `aapt`, `baksmali`, `smali`, `zipalign`, `apksigner`, `java`, `javac`, `android.jar`, and `r8.jar`.

### 2. `source` — Validate Base / Split APKs
Checks monolithic APKs, split directories, or `.apks` bundles:
```bash
python3 wiskey-patcher.py source ./gboard_splits/
```

### 3. `inspect` — Deep Compatibility Audit
Verifies version code (`176071768`), ABI (`arm64-v8a`), required native libraries, and presence of `Lffh;->j()`:
```bash
python3 wiskey-patcher.py inspect /path/to/gboard.apk
```

### 4. `plan` — Dry-Run Transformation Plan
Displays the full 8-stage execution plan without modifying any files:
```bash
python3 wiskey-patcher.py plan /path/to/gboard.apk
```

### 5. `patch` — Bytecode Disassembly & Smali Merge
Executes smali disassembly, merges `com/akshaykadam/pixelboard/extension/wiskey`, and injects Rambler hooks:
```bash
python3 wiskey-patcher.py patch /path/to/gboard.apk --work-dir /tmp/my_work
```

### 6. `build` — Manifest Injection & Packaging
Injects permissions and background services, links binary manifest via AAPT2, and produces unsigned APK:
```bash
python3 wiskey-patcher.py build /path/to/gboard.apk -o output/Wiskey-unsigned.apk
```

### 7. `sign` — 4-Byte Page Alignment & Local Signing
Aligns uncompressed `.so` libraries on 4096-byte page boundaries and signs with local key:
```bash
# Using automatic keystore in ~/.wiskey/:
python3 wiskey-patcher.py sign output/Wiskey-unsigned.apk -o output/Wiskey.apk

# Or using custom user keystore:
python3 wiskey-patcher.py sign output/Wiskey-unsigned.apk \
  --keystore /path/to/my-release-key.keystore \
  --alias mykey --storepass mypass --keypass mypass \
  -o output/Wiskey.apk
```

### 8. `verify` — Production Integrity Audit
Validates v1/v2/v3 signature schemes, 4-byte memory alignment, AAPT badging, and records SHA-256 hash deltas:
```bash
python3 wiskey-patcher.py verify output/Wiskey.apk --base /path/to/original_gboard.apk
```

### 9. `clean` — Clean Working Files
Safely removes generated temporary build artifacts:
```bash
python3 wiskey-patcher.py clean
```

---

## 4. Troubleshooting & Error Recovery

| Symptom | Cause | Solution |
| :--- | :--- | :--- |
| `Incomplete splits without arm64 libs` | Extracted `base.apk` without pulling `split_config.arm64_v8a.apk` | Pull `split_config.arm64_v8a.apk` from the device and place it in the same directory as `base.apk`. |
| `Unsupported Gboard version` | Base APK is not version `18.6.3` (`176071768`) | Wiskey strictly supports Gboard 18.6.3. Check `SUPPORTED_GBOARD_BUILDS.md` for compatible builds. |
| `INSTALL_FAILED_UPDATE_INCOMPATIBLE` | Attempting to install Wiskey over stock Gboard without uninstalling | Gboard is signed with Google's release key; Wiskey is signed with your local key. Uninstall stock Gboard (or disable via `pm uninstall -k --user 0`) before installing Wiskey. |
| `Missing aapt2 or baksmali` | System build tools not found in `$PATH` | Run `python3 wiskey-patcher.py doctor` to diagnose. Install build tools via `apt install aapt aapt2 zipalign apksigner` or Debian packages. |
