"""
Wiskey Patcher — ELF Segment & 16 KiB / 4 KiB ZIP Alignment Auditor
Author: MD Hamee Ali
License: GNU General Public License v3.0 (GPL-3.0)

Distinguishes:
1. 4-byte ZIP entry alignment.
2. 4 KiB native library page alignment.
3. 16 KiB native library page alignment (zipalign -P 16).
4. ELF LOAD-segment alignment (p_align in Elf64_Phdr).
"""

import os
import sys
import struct
import zipfile
import subprocess
from dataclasses import dataclass, field
from typing import Dict, List, Optional, Tuple, Any
from .common import (
    which,
    run_command,
    print_step,
    print_success,
    print_error,
    print_warning,
    print_info,
    Colors,
)

@dataclass
class ElfSegmentAudit:
    library_name: str
    load_segments_count: int
    load_alignments: List[str]
    is_16k_compliant: bool
    is_4k_compliant: bool
    min_alignment_bytes: int
    max_alignment_bytes: int

@dataclass
class ZipEntryOffsetAudit:
    entry_name: str
    compress_type: int
    header_offset: int
    data_offset: int
    is_4byte_aligned: bool
    is_4k_page_aligned: bool
    is_16k_page_aligned: bool

@dataclass
class FullAlignmentAuditReport:
    apk_path: str
    total_entries: int
    native_libs_count: int
    elf_audit: Dict[str, ElfSegmentAudit] = field(default_factory=dict)
    zip_audit: Dict[str, ZipEntryOffsetAudit] = field(default_factory=dict)
    all_elf_16k_compliant: bool = False
    all_zip_4byte_aligned: bool = False
    all_libs_4k_page_aligned: bool = False
    all_libs_16k_page_aligned: bool = False
    zipalign_supports_16k_flag: bool = False
    verdict: str = ""
    notes: List[str] = field(default_factory=list)

AlignmentAuditReport = FullAlignmentAuditReport

class AlignmentAuditor:
    """Performs deep ELF segment and ZIP alignment auditing for Android 15 compliance."""

    def __init__(self, workspace_root: Optional[str] = None):
        self.workspace_root = workspace_root
        self.zipalign_bin = which("zipalign") or "zipalign"
        self.readelf_bin = which("readelf") or "readelf"

    def check_zipalign_supports_p16(self) -> bool:
        """Probes whether the installed zipalign supports the '-P 16' argument."""
        try:
            p = subprocess.run([self.zipalign_bin, "-P", "16"], capture_output=True, text=True, check=False)
            output = (p.stdout + p.stderr).lower()
            # If '-P' is unsupported, older zipalign outputs usage without -P or flags invalid option
            if "invalid option" in output or "usage: zipalign" in output and "-p <pagesize_kb>" not in output:
                return False
            # If newer build-tools, -P is listed in usage
            return "-p <pagesize_kb>" in output or "-p 16" in output
        except Exception:
            return False

    def audit_apk(self, apk_path: str, verbose: bool = False) -> FullAlignmentAuditReport:
        """Performs complete audit of both ELF LOAD segments and ZIP entry data offsets."""
        if not os.path.exists(apk_path):
            raise FileNotFoundError(f"Target APK does not exist: {apk_path}")

        report = FullAlignmentAuditReport(
            apk_path=apk_path,
            total_entries=0,
            native_libs_count=0,
            zipalign_supports_16k_flag=self.check_zipalign_supports_p16(),
        )

        # 1. Audit ELF LOAD segments inside .so files
        self._audit_elf_segments(apk_path, report)

        # 2. Audit ZIP entry offsets
        self._audit_zip_offsets(apk_path, report)

        # 3. Formulate verdict
        if report.all_elf_16k_compliant and report.all_libs_16k_page_aligned:
            report.verdict = "16KiB_FULL_COMPLIANT"
            report.notes.append("Both ELF segment alignment (p_align >= 0x4000) and ZIP page alignment (16 KiB) are fully satisfied.")
        elif report.all_elf_16k_compliant and report.all_libs_4k_page_aligned:
            report.verdict = "4KiB_PAGE_ALIGNED_16KiB_ELF_READY"
            report.notes.append("ELF segments are 16 KiB compliant (p_align=0x4000), but ZIP offsets are currently aligned to 4 KiB boundaries.")
        elif report.all_libs_4k_page_aligned:
            report.verdict = "4KiB_COMPLIANT"
            report.notes.append("Standard 4 KiB page alignment verified.")
        else:
            report.verdict = "MISALIGNED"
            report.notes.append("One or more native libraries are misaligned.")

        if not report.zipalign_supports_16k_flag:
            report.notes.append("Installed zipalign binary lacks '-P 16' flag (Debian Android build-tools 28/29 package).")

        return report

    def _audit_elf_segments(self, apk_path: str, report: FullAlignmentAuditReport):
        """Extracts each .so and parses its program headers using readelf -lW."""
        with zipfile.ZipFile(apk_path, "r") as z:
            so_entries = [name for name in z.namelist() if name.startswith("lib/") and name.endswith(".so")]
            report.native_libs_count = len(so_entries)

            all_16k = True
            all_4k = True

            import tempfile
            for so_name in sorted(so_entries):
                so_data = z.read(so_name)
                tmp_fd, tmp_path = tempfile.mkstemp(suffix=".so")
                try:
                    os.write(tmp_fd, so_data)
                    os.close(tmp_fd)
                    # Parse ELF headers via readelf
                    proc = subprocess.run(
                        [self.readelf_bin, "-lW", tmp_path],
                        capture_output=True,
                        text=True,
                        check=False,
                    )
                finally:
                    if os.path.exists(tmp_path):
                        os.remove(tmp_path)

                alignments: List[str] = []
                align_ints: List[int] = []

                for line in proc.stdout.splitlines():
                    if "LOAD" in line:
                        parts = line.split()
                        align_str = parts[-1]
                        alignments.append(align_str)
                        try:
                            align_val = int(align_str, 16) if align_str.startswith("0x") else int(align_str)
                            align_ints.append(align_val)
                        except ValueError:
                            pass

                min_align = min(align_ints) if align_ints else 0
                max_align = max(align_ints) if align_ints else 0
                is_16k = len(align_ints) > 0 and all(a >= 16384 for a in align_ints)
                is_4k = len(align_ints) > 0 and all(a >= 4096 for a in align_ints)

                if not is_16k:
                    all_16k = False
                if not is_4k:
                    all_4k = False

                report.elf_audit[so_name] = ElfSegmentAudit(
                    library_name=os.path.basename(so_name),
                    load_segments_count=len(alignments),
                    load_alignments=alignments,
                    is_16k_compliant=is_16k,
                    is_4k_compliant=is_4k,
                    min_alignment_bytes=min_align,
                    max_alignment_bytes=max_align,
                )

            report.all_elf_16k_compliant = all_16k if so_entries else False

    def _audit_zip_offsets(self, apk_path: str, report: FullAlignmentAuditReport):
        """Calculates exact data_offset for all entries in the ZIP."""
        with open(apk_path, "rb") as f:
            z = zipfile.ZipFile(f)
            infolist = z.infolist()
            report.total_entries = len(infolist)

            all_4byte = True
            all_4k_so = True
            all_16k_so = True

            for info in infolist:
                offset = info.header_offset
                f.seek(offset)
                hdr = f.read(30)
                if len(hdr) < 30:
                    continue
                namelen = int.from_bytes(hdr[26:28], "little")
                extralen = int.from_bytes(hdr[28:30], "little")
                data_offset = offset + 30 + namelen + extralen

                is_4b = (data_offset % 4 == 0)
                is_4k = (data_offset % 4096 == 0)
                is_16k = (data_offset % 16384 == 0)

                if info.compress_type == 0:
                    if not is_4b:
                        all_4byte = False

                if info.filename.endswith(".so") and info.compress_type == 0:
                    if not is_4k:
                        all_4k_so = False
                    if not is_16k:
                        all_16k_so = False

                report.zip_audit[info.filename] = ZipEntryOffsetAudit(
                    entry_name=info.filename,
                    compress_type=info.compress_type,
                    header_offset=offset,
                    data_offset=data_offset,
                    is_4byte_aligned=is_4b,
                    is_4k_page_aligned=is_4k,
                    is_16k_page_aligned=is_16k,
                )

            # Confirm with zipalign binary
            cmd_align = [self.zipalign_bin, "-c", "4", apk_path]
            res_z = run_command(cmd_align)
            report.all_zip_4byte_aligned = (res_z.returncode == 0) and all_4byte
            report.all_libs_4k_page_aligned = all_4k_so
            report.all_libs_16k_page_aligned = all_16k_so

    def print_audit_report(self, report: FullAlignmentAuditReport):
        """Prints a colorized terminal report of alignment audit."""
        print(f"\n{Colors.BOLD}{Colors.CYAN}--- WISKEY APK ALIGNMENT AUDIT ---{Colors.RESET}")
        print(f"  {Colors.BOLD}Target APK:{Colors.RESET}             {report.apk_path}")
        print(f"  {Colors.BOLD}Total Entries:{Colors.RESET}          {report.total_entries}")
        print(f"  {Colors.BOLD}Native Shared Objects:{Colors.RESET}  {report.native_libs_count}")
        print(f"  {Colors.BOLD}Build-Tools -P 16 Flag:{Colors.RESET} {'SUPPORTED' if report.zipalign_supports_16k_flag else 'UNSUPPORTED (Debian package)'}")

        print(f"\n{Colors.BOLD}1. ELF Segment Alignment (p_align inside .so headers):{Colors.RESET}")
        for path, audit in report.elf_audit.items():
            align_str = ", ".join(audit.load_alignments)
            status_str = f"{Colors.GREEN}16 KiB (0x4000){Colors.RESET}" if audit.is_16k_compliant else f"{Colors.YELLOW}4 KiB (0x1000){Colors.RESET}"
            print(f"  • {audit.library_name:<38} : {align_str:<25} [{status_str}]")

        print(f"\n{Colors.BOLD}2. ZIP Entry Data Offsets (Memory Mapping):{Colors.RESET}")
        so_audits = [a for a in report.zip_audit.values() if a.entry_name.endswith(".so") and a.compress_type == 0]
        for a in so_audits:
            align_label = "16 KiB" if a.is_16k_page_aligned else ("4 KiB" if a.is_4k_page_aligned else "MISALIGNED")
            color = Colors.GREEN if a.is_16k_page_aligned else (Colors.YELLOW if a.is_4k_page_aligned else Colors.RED)
            print(f"  • {os.path.basename(a.entry_name):<38} : data_offset=0x{a.data_offset:x} [{color}{align_label}{Colors.RESET}]")

        print(f"\n{Colors.BOLD}3. Alignment Summary & Verdict:{Colors.RESET}")
        print(f"  • 4-Byte ZIP Entry Alignment:    {'✅ PASS' if report.all_zip_4byte_aligned else '❌ FAIL'}")
        print(f"  • 4 KiB Native Page Alignment:   {'✅ PASS' if report.all_libs_4k_page_aligned else '❌ FAIL'}")
        print(f"  • 16 KiB Native Page Alignment:  {'✅ PASS' if report.all_libs_16k_page_aligned else '⚠️  PARTIAL / 4 KiB'}")
        print(f"  • ELF LOAD Segment Alignment:    {'✅ 16 KiB COMPLIANT (0x4000)' if report.all_elf_16k_compliant else '⚠️  4 KiB'}")
        print(f"  • Verdict:                       {Colors.BOLD}{report.verdict}{Colors.RESET}")
        for note in report.notes:
            print(f"  ℹ️  {note}")
        print()
