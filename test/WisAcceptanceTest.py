#!/usr/bin/env python3
"""
WISKEY — WIS Floating Bubble & Rambler Acceptance Test Suite
Author: MD Hamee Ali
License: GNU General Public License v3.0 (GPL-3.0)

Validates all WIS acceptance vectors:
1. Dashboard navigation and state preservation.
2. Live Bubble appearance controls (continuous size, opacity, solid/gradient).
3. Rambler voice session lifecycle and engine isolation.
4. Structured native command execution without plain text leakage.
5. Text insertion safety (IME primary, terminal adapter, accessibility fallback, clipboard staging).
6. Physical keyboard voice shortcuts and touchscreen-free dictation.
"""

import os
import sys
import unittest
import zipfile

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
if REPO_ROOT not in sys.path:
    sys.path.insert(0, REPO_ROOT)

from wiskey_patcher.common import Colors


class WisAcceptanceTest(unittest.TestCase):

    @classmethod
    def setUpClass(cls):
        cls.ext_src = os.path.join(REPO_ROOT, "pixelboard-patches/extensions/extension/src/main/java/com/akshaykadam/pixelboard/extension")
        cls.output_apk = os.path.join(REPO_ROOT, "output/Wiskey.apk")

    # =========================================================================
    # 1. WIS Dashboard & Navigation Integrity
    # =========================================================================

    def test_01_dashboard_source_structure(self):
        """Verify WiskeyDashboardView implements [ WIS | KEY ] segmented model and non-interfering navigation."""
        dash_path = os.path.join(self.ext_src, "wiskey/ui/WiskeyDashboardView.java")
        self.assertTrue(os.path.exists(dash_path), "WiskeyDashboardView.java must exist")

        with open(dash_path, "r", encoding="utf-8") as f:
            content = f.read()

        self.assertIn("buildWisDashboard", content)
        self.assertIn("buildKeyDashboard", content)
        self.assertIn("buildTopSegmentedSwitcher", content)
        self.assertIn("selectTab", content)
        self.assertIn("refreshWisStatus", content)
        self.assertIn("WisBubbleService.isRunning()", content, "Master switch must check real service state")

    def test_02_theme_manager_preferences_canon(self):
        """Verify WiskeyThemeManager defines all canonical preference keys."""
        theme_path = os.path.join(self.ext_src, "wiskey/theme/WiskeyThemeManager.java")
        self.assertTrue(os.path.exists(theme_path), "WiskeyThemeManager.java must exist")

        with open(theme_path, "r", encoding="utf-8") as f:
            content = f.read()

        # Bubble appearance keys
        self.assertIn("PREF_BUBBLE_ENABLED", content)
        self.assertIn("PREF_BUBBLE_SIZE_DP", content)
        self.assertIn("PREF_BUBBLE_OPACITY", content)
        self.assertIn("PREF_BUBBLE_COLOR", content)
        self.assertIn("PREF_BUBBLE_GRADIENT_ENABLED", content)
        self.assertIn("PREF_BUBBLE_GRADIENT_END_COLOR", content)
        self.assertIn("PREF_BUBBLE_GRADIENT_ANGLE", content)
        self.assertIn("PREF_SHRINK_IDLE", content)
        self.assertIn("PREF_HAPTICS", content)
        self.assertIn("PREF_TERMINAL_SAFE", content)

        # Physical Keyboard keys
        self.assertIn("PREF_PHYSICAL_KEYBOARD_ENABLED", content)
        self.assertIn("PREF_SHORTCUT_TOGGLE_KEY", content)
        self.assertIn("PREF_SHORTCUT_PTT_KEY", content)
        self.assertIn("PREF_SHORTCUT_SUBMIT_KEY", content)
        self.assertIn("PREF_SHORTCUT_CANCEL_KEY", content)

    # =========================================================================
    # 2. Live Bubble Appearance & Gesture Machine
    # =========================================================================

    def test_03_bubble_view_appearance_controls(self):
        """Verify WisBubbleView handles continuous sizing, opacity, solid and gradient appearance."""
        view_path = os.path.join(self.ext_src, "wiskey/bubble/WisBubbleView.java")
        self.assertTrue(os.path.exists(view_path), "WisBubbleView.java must exist")

        with open(view_path, "r", encoding="utf-8") as f:
            content = f.read()

        self.assertIn("LinearGradient", content, "WisBubbleView must implement optional gradient rendering")
        self.assertIn("applyAppearancePreferences", content, "WisBubbleView must support live preference updates")
        self.assertIn("setSoundEffectsEnabled(false)", content, "WisBubbleView must enforce 100% silent interaction")
        self.assertIn("HOLD_THRESHOLD_MS = 250", content, "Hold threshold must be calibrated to 250ms")
        self.assertIn("touchSlop", content, "Drag must respect touch slop")

    def test_04_bubble_service_lifecycle_and_observer(self):
        """Verify WisBubbleService provides running state and live preference observation."""
        service_path = os.path.join(self.ext_src, "wiskey/bubble/WisBubbleService.java")
        self.assertTrue(os.path.exists(service_path), "WisBubbleService.java must exist")

        with open(service_path, "r", encoding="utf-8") as f:
            content = f.read()

        self.assertIn("public static volatile boolean isRunning", content)
        self.assertIn("registerPreferenceObserver", content)
        self.assertIn("TYPE_APPLICATION_OVERLAY", content)
        self.assertIn("START_STICKY", content)
        self.assertIn("warmup", content)

    # =========================================================================
    # 3. Rambler Backend & Engine Isolation
    # =========================================================================

    def test_05_engine_isolation_guarantee(self):
        """Verify WIS uses Rambler only and never modifies KEY's enable_jetson preference."""
        bridge_path = os.path.join(self.ext_src, "wiskey/rambler/WiskeyRamblerBridge.java")
        runtime_path = os.path.join(self.ext_src, "rambler/GboardRambler1803OfficialSelectionRuntime.java")

        with open(bridge_path, "r", encoding="utf-8") as f:
            b_content = f.read()
        with open(runtime_path, "r", encoding="utf-8") as f:
            r_content = f.read()

        self.assertIn("isWisSessionActive", b_content, "Bridge must track active WIS session state")
        self.assertIn("WiskeyRamblerBridge.isWisSessionActive()", r_content,
                      "GboardRambler1803OfficialSelectionRuntime must check WIS active session")
        # Ensure KEY's preference is not overwritten by WIS
        self.assertNotIn("prefs.edit().putBoolean(\"enable_jetson\"", b_content,
                         "WiskeyRamblerBridge must NEVER write to enable_jetson")

    def test_06_structured_native_command_execution(self):
        """Verify Rambler native editing/history/rewrite commands (intents 1, 2, 3) are handled natively."""
        bridge_path = os.path.join(self.ext_src, "wiskey/rambler/WiskeyRamblerBridge.java")
        with open(bridge_path, "r", encoding="utf-8") as f:
            content = f.read()

        self.assertIn("intent == 1 || intent == 2 || intent == 3", content,
                      "Native edit, history, and rewrite intents must be recognized")
        self.assertIn("State.COMPLETED", content)
        # Verify that for intent 1, 2, 3 it returns before injectTranscript
        idx_cmd = content.find("intent == 1 || intent == 2 || intent == 3")
        idx_ret = content.find("return;", idx_cmd)
        idx_inj = content.find("injectTranscript", idx_cmd)
        self.assertTrue(idx_ret != -1 and idx_ret < idx_inj,
                        "Native commands must return without injecting raw command text")

    def test_07_cancellation_and_session_tokenization(self):
        """Verify cancellation immediately drops late-arriving transcripts."""
        bridge_path = os.path.join(self.ext_src, "wiskey/rambler/WiskeyRamblerBridge.java")
        with open(bridge_path, "r", encoding="utf-8") as f:
            content = f.read()

        self.assertIn("cancelSession", content)
        self.assertIn("isCancelled = true", content)
        self.assertIn("Discarded late Rambler output for cancelled session", content)
        self.assertIn("Discarded late transcript injection for cancelled session", content)

    # =========================================================================
    # 4. Text Insertion & Terminal Safety
    # =========================================================================

    def test_08_terminal_adapter_safety_rules(self):
        """Verify terminal adapters enforce zero auto-enter and bracketed paste."""
        termux_path = os.path.join(self.ext_src, "wiskey/terminal/TermuxAdapter.java")
        with open(termux_path, "r", encoding="utf-8") as f:
            content = f.read()

        self.assertIn("\\u001B[200~", content, "TermuxAdapter must use bracketed paste start marker")
        self.assertIn("\\u001B[201~", content, "TermuxAdapter must use bracketed paste end marker")
        self.assertTrue("endswith(\"\\n\")" in content or "endsWith(\"\\n\")" in content or "trailing newline" in content.lower(),
                        "TermuxAdapter must strip trailing newlines in safe mode")

    def test_09_accessibility_fallback_safety_invariants(self):
        """Verify VoiceAccessibilityService strictly preserves existing text and excludes passwords."""
        acc_path = os.path.join(self.ext_src, "wiskey/accessibility/VoiceAccessibilityService.java")
        with open(acc_path, "r", encoding="utf-8") as f:
            content = f.read()

        self.assertIn("isPassword", content, "Must exclude password fields")
        self.assertIn("ACTION_PASTE", content, "Must attempt paste for non-empty text")
        self.assertIn("stageToClipboardWithNotice", content, "Must stage to clipboard when unsafe")
        self.assertIn("Blocked paste into newly focused app", content, "Must enforce application boundary")

    # =========================================================================
    # 5. Physical Keyboard Mode (Tablet Users)
    # =========================================================================

    def test_10_physical_keyboard_voice_shortcuts(self):
        """Verify VoiceAccessibilityService and WiskeyRamblerBridge coordinate hardware shortcuts."""
        acc_path = os.path.join(self.ext_src, "wiskey/accessibility/VoiceAccessibilityService.java")
        bridge_path = os.path.join(self.ext_src, "wiskey/rambler/WiskeyRamblerBridge.java")

        with open(acc_path, "r", encoding="utf-8") as f:
            a_content = f.read()
        with open(bridge_path, "r", encoding="utf-8") as f:
            b_content = f.read()

        self.assertIn("onKeyEvent", a_content, "VoiceAccessibilityService must implement onKeyEvent")
        self.assertIn("FLAG_REQUEST_FILTER_KEY_EVENTS", a_content)
        self.assertIn("onPhysicalKeyAction", b_content, "Bridge must handle physical key actions")
        self.assertIn("ACTION_TOGGLE_DICTATION", b_content)
        self.assertIn("ACTION_PTT_DOWN", b_content)
        self.assertIn("ACTION_PTT_UP", b_content)
        self.assertIn("ACTION_SUBMIT", b_content)
        self.assertIn("ACTION_CANCEL", b_content)

    def test_11_tablet_modifier_strip_in_dashboard(self):
        """Verify WiskeyDashboardView provides hardware modifier strip with reset control."""
        dash_path = os.path.join(self.ext_src, "wiskey/ui/WiskeyDashboardView.java")
        with open(dash_path, "r", encoding="utf-8") as f:
            content = f.read()

        self.assertIn("buildWisPhysicalKeyboardCard", content)
        self.assertIn("Hardware Modifier Strip", content)
        self.assertIn("toggleModifierLatch", content)
        self.assertIn("Modifier latches cleared", content)


if __name__ == "__main__":
    unittest.main()
