"""
Wiskey Patcher — Standalone Python Patcher for Google Gboard 18.6.3
Author: MD Hamee Ali
License: GNU General Public License v3.0 (GPL-3.0)
"""

from .common import (
    PATCHER_VERSION,
    PATCHER_AUTHOR,
    SUPPORTED_GBOARD_BUILDS,
    KNOWN_BASELINE_HASHES,
    ICON_RESOURCE_MAP,
    resolve_icons_dir,
    sha256_file,
)
from .source_validator import SourceValidator, SourceValidationResult, SourcePackage
from .inspector import Inspector, InspectionResult
from .planner import generate_plan, print_plan
from .patcher_engine import PatcherEngine
from .builder import Builder
from .signer import Signer, KeystoreConfig
from .verifier import Verifier, VerificationReport
from .alignment_auditor import (
    AlignmentAuditor,
    AlignmentAuditReport,
    FullAlignmentAuditReport,
    ElfSegmentAudit,
    ZipEntryOffsetAudit,
)
from .doctor import run_doctor

__version__ = PATCHER_VERSION
__author__ = PATCHER_AUTHOR

__all__ = [
    "PATCHER_VERSION",
    "PATCHER_AUTHOR",
    "SUPPORTED_GBOARD_BUILDS",
    "KNOWN_BASELINE_HASHES",
    "ICON_RESOURCE_MAP",
    "resolve_icons_dir",
    "sha256_file",
    "SourceValidator",
    "SourceValidationResult",
    "SourcePackage",
    "Inspector",
    "InspectionResult",
    "generate_plan",
    "print_plan",
    "PatcherEngine",
    "Builder",
    "Signer",
    "KeystoreConfig",
    "Verifier",
    "VerificationReport",
    "AlignmentAuditor",
    "AlignmentAuditReport",
    "run_doctor",
]
