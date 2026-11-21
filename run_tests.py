#!/usr/bin/env python3
"""
WISKEY — Acceptance & Unit Test Suite Runner
Author: MD Hamee Ali
License: GNU General Public License v3.0 (GPL-3.0)

Discovers and runs all test vectors across the Wiskey test suite.
Usage:
    python3 run_tests.py
    python3 run_tests.py -v
"""

import os
import sys
import unittest

REPO_ROOT = os.path.dirname(os.path.abspath(__file__))
if REPO_ROOT not in sys.path:
    sys.path.insert(0, REPO_ROOT)

from wiskey_patcher.common import Colors, print_header, print_info


def main():
    print_header("Comprehensive Test Suite")
    test_dir = os.path.join(REPO_ROOT, "test")
    print_info(f"Test Directory: {test_dir}")

    loader = unittest.defaultTestLoader
    suite = loader.discover(start_dir=test_dir, pattern="*Test.py")

    verbosity = 2 if "-v" in sys.argv or "--verbose" in sys.argv else 1
    runner = unittest.TextTestRunner(verbosity=verbosity)
    result = runner.run(suite)

    total = result.testsRun
    failures = len(result.failures)
    errors = len(result.errors)
    skipped = len(result.skipped)

    print(f"\n{Colors.BOLD}{Colors.CYAN}{'=' * 64}{Colors.RESET}")
    if result.wasSuccessful():
        print(f"{Colors.BOLD}{Colors.GREEN}   ✅ ALL {total} TESTS PASSED SUCCESSFULLY!{Colors.RESET}")
    else:
        print(f"{Colors.BOLD}{Colors.RED}   ❌ TEST RUN FAILED: {failures} failure(s), {errors} error(s){Colors.RESET}")
    print(f"{Colors.BOLD}{Colors.CYAN}{'=' * 64}{Colors.RESET}\n")

    sys.exit(0 if result.wasSuccessful() else 1)


if __name__ == "__main__":
    main()
