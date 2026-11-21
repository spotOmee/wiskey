# WISKEY — Codebase Architecture & Design Improvement Report

**Author:** MD Hamee Ali  
**Date:** 2026-11-21  
**Repository:** `spotOmee/wiskey`  
**License:** GNU General Public License v3.0 (GPL-3.0)  
**Methodology:** Synthesized via `my-agent-skill` referencing `DietrichGebert/ponytail` (minimal effective change, YAGNI, zero over-engineering) and `addyosmani/agent-skills` (code simplification, API boundary stability, zero duplication).

---

## 1. Executive Summary

This architecture and code design enhancement eliminates technical debt, duplicate build pipelines, and fragmented asset resolution across the Wiskey codebase. By establishing `wiskey_patcher` as the unified single source of truth and standardizing test discovery, the codebase achieves higher maintainability, strict verification fidelity, and zero divergence between automated build scripts and the user-facing patcher CLI.

---

## 2. Architectural Debt Identified & Resolved

### 2.1 Elimination of Duplicated Build Logic (Single Source of Truth)
- **Problem:** `tools/build_wiskey_apk.py` (previously 265 lines) maintained a separate, diverging procedural reimplementation of smali disassembling, manual smali package replacement, manifest modification, aapt2 compilation, intermediate packaging, and apksigner signing.
- **Architectural Risk:** Changes made in the patcher (e.g. `--min-sdk-version 29`, 16 KiB alignment checks, Rambler hook verification in `Lffh;->j()`, and canonical icon injection) required manual porting, risking silent regressions.
- **Solution:** Refactored `tools/build_wiskey_apk.py` into a thin, elegant delegator over `wiskey_patcher.PatcherEngine`, `wiskey_patcher.Builder`, `wiskey_patcher.Signer`, and `wiskey_patcher.Verifier`.
- **Result:** ~125 lines of duplicate procedural shell code removed. The entire build pipeline now executes through the exact same hardened engine used by the CLI.

### 2.2 Formal Python Package Interface (`wiskey_patcher/__init__.py`)
- **Problem:** Internal modules were imported via verbose and inconsistent paths across scripts (`from wiskey_patcher.patcher_engine import PatcherEngine`, `from wiskey_patcher.builder import Builder`, etc.).
- **Solution:** Defined a clean, comprehensive `__all__` public API export in `wiskey_patcher/__init__.py`, exposing the primary engine classes and dataclasses (`PatcherEngine`, `Builder`, `Signer`, `Verifier`, `Inspector`, `SourceValidator`, `AlignmentAuditor`, `run_doctor`).
- **Result:** High cohesion, low coupling, and predictable imports across test suites, tools, and the CLI.

### 2.3 Centralized Canonical Icon Asset Resolution
- **Problem:** `Builder.package_apk()` had a locally defined `icon_res_map` dictionary and inline fallback logic checking both local and workspace root paths.
- **Solution:** Centralized `ICON_RESOURCE_MAP` and `resolve_icons_dir()` in `wiskey_patcher/common.py`. Added support for an optional `icons_dir` parameter in `Builder.package_apk()`, defaulting to `self.icons_dir`.
- **Result:** Decoupled filesystem assumptions from APK assembly logic, supporting both in-repo and standalone distributions cleanly.

### 2.4 Standardized Test Discovery & Execution (`run_tests.py`)
- **Problem:** Acceptance tests were invoked directly via `python3 test/PatcherAcceptanceTest.py`, lacking standard `unittest` package discovery or a unified root runner.
- **Solution:** Added `test/__init__.py` and a top-level `run_tests.py` script supporting `-v` / `--verbose` flags and programmatic exit codes for CI environments.
- **Result:** Developers and automated pipelines can execute the full 18-vector acceptance suite with a single canonical command: `python3 run_tests.py`.

---

## 3. Structural File Modifications Summary

| Component / File | Changes Made | Architectural Benefit |
| :--- | :--- | :--- |
| `wiskey_patcher/__init__.py` | Exported public engine classes, dataclasses, and version constants | Clean library boundary and streamlined imports |
| `wiskey_patcher/common.py` | Added `ICON_RESOURCE_MAP` and `resolve_icons_dir()` | Centralized canonical resource mapping |
| `wiskey_patcher/builder.py` | Integrated `resolve_icons_dir()`, decoupled icon injection path | Replaced magic strings and local dict duplicates |
| `wiskey_patcher/source_validator.py` | Added `SourceValidationResult = SourcePackage` type alias | Consistent naming across data models |
| `wiskey_patcher/alignment_auditor.py` | Added `AlignmentAuditReport = FullAlignmentAuditReport` alias | Clean, intuitive public interface |
| `tools/build_wiskey_apk.py` | Refactored from 265 lines of duplicate shell logic to delegator | Single source of truth across all build pipelines |
| `wiskey-patcher.py` | Streamlined top-level imports from `wiskey_patcher` | Reduced import clutter |
| `test/__init__.py` | Created test package marker | Enables standard `unittest` discovery |
| `run_tests.py` | Added root test suite runner | 1-command test execution with formatted summary |

---

## 4. Verification & Acceptance

1. **Test Suite Verification:**
   - Command: `python3 run_tests.py`
   - Output: `Ran 18 tests in 25.961s — OK`
   - All 18 vectors passed (Source preservation, version checks, split consolidation, security boundaries, Zip Slip protection, ELF segment audits, and Rambler context validation).

2. **Master Build Pipeline Verification:**
   - Executed `tools/build_wiskey_apk.py` utilizing the modular engine.
   - APK verified against v1, v2, v3 signature schemes, 4-byte/4 KiB page alignment, 16 KiB ELF segment compliance, permissions, and Rambler hook integrity.
