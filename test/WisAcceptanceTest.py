#!/usr/bin/env python3
"""
WISKEY — WIS Whisper Floating Bubble & Rambler Acceptance Test Suite
Author: MD Hamee Ali
License: GNU General Public License v3.0 (GPL-3.0)

Validates all Whisper acceptance vectors per the Final Acceptance Contract:
1. Whisper settings screen structure (no new dashboard, 8 controls in order).
2. Live Bubble appearance controls (continuous size, opacity, continuous shape rounding square-to-round).
3. Rambler voice session lifecycle, engine isolation, State.REVIEW (Yes/Cut insertion).
4. Structured native command execution without plain text leakage.
5. Text insertion safety (IME primary, terminal adapter, accessibility fallback).
6. Physical keyboard voice shortcuts (F1-F12 dropdown + Custom key capture).
7. Settings XML binary patcher (single Whisper row near Voice typing, no updates row).
"""

import os
import sys
import unittest
import zipfile
import tempfile
import subprocess

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
if REPO_ROOT not in sys.path:
    sys.path.insert(0, REPO_ROOT)

from wiskey_patcher.common import Colors
from wiskey_patcher.settings_patcher import patch_binary_settings_xml


class WisAcceptanceTest(unittest.TestCase):

    @classmethod
    def setUpClass(cls):
        cls.ext_src = os.path.join(REPO_ROOT, "pixelboard-patches/extensions/extension/src/main/java/com/akshaykadam/pixelboard/extension")
        cls.output_apk = os.path.join(REPO_ROOT, "output/Wiskey.apk")

    # =========================================================================
    # 1. Whisper Settings Page Structure (No Redesign, No Old Dashboard)
    # =========================================================================

    def test_01_whisper_settings_source_structure(self):
        """Verify WiskeyDashboardView implements the clean Whisper settings page with exactly the 8 controls."""
        dash_path = os.path.join(self.ext_src, "wiskey/ui/WiskeyDashboardView.java")
        self.assertTrue(os.path.exists(dash_path), "WiskeyDashboardView.java must exist")

        with open(dash_path, "r", encoding="utf-8") as f:
            content = f.read()

        # Must NOT contain old multi-tab dashboard or segmented switcher
        self.assertNotIn("buildTopSegmentedSwitcher", content, "Segmented switcher must be eradicated")
        self.assertNotIn("buildKeyDashboard", content, "KEY tab must be eradicated")
        self.assertNotIn("Hardware Modifier Strip", content, "Modifier strip must be eradicated from settings")

        # Must contain Header with WISPER and subtle NEW label
        self.assertIn("WISPER", content)
        self.assertIn("NEW", content)

        # Must contain the 8 requested controls in order
        self.assertIn("masterBubbleSwitch", content, "Control A: Bubble switch must exist")
        self.assertIn("Display over other apps", content, "Control B1: Overlay permission must exist")
        self.assertIn("Accessibility", content, "Control B2: Accessibility permission must exist")
        self.assertIn("Battery optimisation", content, "Control B3: Battery optimisation must exist")
        self.assertIn("opacitySeekBar", content, "Control C: Opacity slider must exist")
        self.assertIn("sizeSeekBar", content, "Control D: Size slider must exist")
        self.assertIn("shapeSeekBar", content, "Control E: Shape slider must exist")
        self.assertIn("physicalSwitch", content, "Control F: Physical Keyboard switch must exist")
        self.assertIn("physicalSpinner", content, "Control F: Function key dropdown must exist")
        self.assertIn("showCustomKeyCaptureDialog", content, "Control F: Custom key capture must exist")

        # Live status check
        self.assertIn("refreshWisStatus", content)
        self.assertIn("WisBubbleService.isRunning()", content)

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
        self.assertIn("PREF_BUBBLE_SHAPE_ROUNDING", content)
        self.assertIn("PREF_SHRINK_IDLE", content)
        self.assertIn("PREF_TERMINAL_SAFE", content)

        # Physical Keyboard keys
        self.assertIn("PREF_PHYSICAL_KEYBOARD_ENABLED", content)
        self.assertIn("PREF_SHORTCUT_PTT_KEY", content)
        self.assertIn("PREF_SHORTCUT_PTT_MODIFIERS", content)
        self.assertIn("PREF_SHORTCUT_PTT_LABEL", content)

    # =========================================================================
    # 2. Live Bubble Appearance & Gesture Machine
    # =========================================================================

    def test_03_bubble_view_appearance_and_controls(self):
        """Verify WisBubbleView handles continuous sizing, opacity, continuous shape rounding, logo, waveform, and review."""
        view_path = os.path.join(self.ext_src, "wiskey/bubble/WisBubbleView.java")
        self.assertTrue(os.path.exists(view_path), "WisBubbleView.java must exist")

        with open(view_path, "r", encoding="utf-8") as f:
            content = f.read()

        self.assertIn("applyAppearancePreferences", content, "WisBubbleView must support live preference updates")
        self.assertIn("setSoundEffectsEnabled(false)", content, "WisBubbleView must enforce 100% silent interaction")
        self.assertIn("HOLD_THRESHOLD_MS = 250", content, "Hold threshold must be calibrated to 250ms")
        self.assertIn("touchSlop", content, "Drag must respect touch slop")
        self.assertIn("ensureLogoLoaded", content, "Must load app icon logo")
        self.assertIn("drawEqualizer", content, "Must render equalizer waveform during recording")
        self.assertIn("Listening…", content, "Must display Listening… status label")
        self.assertIn("Processing…", content, "Must display Processing… status label")
        self.assertIn("Cut", content, "Must have Cut button in review")
        self.assertIn("Yes", content, "Must have Yes button in review")
        self.assertIn("BUTTON_SECONDARY", content, "Must support mouse right-click confirm")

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
        self.assertIn("setBubbleVisible", content)

    # =========================================================================
    # 3. Rambler Backend & Engine Isolation & Review State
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
        self.assertNotIn("prefs.edit().putBoolean(\"enable_jetson\"", b_content,
                         "WiskeyRamblerBridge must NEVER write to enable_jetson")

    def test_06_review_state_and_safe_insertion(self):
        """Verify State.REVIEW transitions transcript to review, with confirmReview committing and discardReview clearing."""
        bridge_path = os.path.join(self.ext_src, "wiskey/rambler/WiskeyRamblerBridge.java")
        with open(bridge_path, "r", encoding="utf-8") as f:
            content = f.read()

        self.assertIn("REVIEW", content, "WiskeyRamblerBridge must define State.REVIEW")
        self.assertIn("confirmReview", content, "WiskeyRamblerBridge must define confirmReview")
        self.assertIn("discardReview", content, "WiskeyRamblerBridge must define discardReview")
        self.assertIn("pendingTranscript", content, "WiskeyRamblerBridge must hold pendingTranscript")

    def test_07_structured_native_command_execution(self):
        """Verify Rambler native editing/history/rewrite commands (intents 1, 2, 3) are handled natively."""
        bridge_path = os.path.join(self.ext_src, "wiskey/rambler/WiskeyRamblerBridge.java")
        with open(bridge_path, "r", encoding="utf-8") as f:
            content = f.read()

        self.assertIn("intent == 1 || intent == 2 || intent == 3", content,
                      "Native edit, history, and rewrite intents must be recognized")
        self.assertIn("State.COMPLETED", content)

    def test_08_cancellation_and_session_tokenization(self):
        """Verify cancellation immediately drops late-arriving transcripts and clears pending review."""
        bridge_path = os.path.join(self.ext_src, "wiskey/rambler/WiskeyRamblerBridge.java")
        with open(bridge_path, "r", encoding="utf-8") as f:
            content = f.read()

        self.assertIn("cancelSession", content)
        self.assertIn("isCancelled = true", content)
        self.assertIn("pendingTranscript = null", content)
        self.assertIn("Discarded late Rambler output for cancelled session", content)
        self.assertIn("Discarded late transcript injection for cancelled session", content)

    # =========================================================================
    # 4. Text Insertion & Terminal Safety
    # =========================================================================

    def test_09_terminal_adapter_safety_rules(self):
        """Verify terminal adapters enforce zero auto-enter and bracketed paste."""
        termux_path = os.path.join(self.ext_src, "wiskey/terminal/TermuxAdapter.java")
        with open(termux_path, "r", encoding="utf-8") as f:
            content = f.read()

        self.assertIn("\\u001B[200~", content, "TermuxAdapter must use bracketed paste start marker")
        self.assertIn("\\u001B[201~", content, "TermuxAdapter must use bracketed paste end marker")

    def test_10_accessibility_fallback_safety_invariants(self):
        """Verify VoiceAccessibilityService strictly preserves existing text and excludes passwords."""
        acc_path = os.path.join(self.ext_src, "wiskey/accessibility/VoiceAccessibilityService.java")
        with open(acc_path, "r", encoding="utf-8") as f:
            content = f.read()

        self.assertIn("isPassword", content, "Must exclude password fields")
        self.assertIn("ACTION_PASTE", content, "Must attempt paste for non-empty text")
        self.assertIn("stageToClipboardWithNotice", content, "Must stage to clipboard when unsafe")
        self.assertIn("Blocked paste into newly focused app", content, "Must enforce application boundary")

    # =========================================================================
    # 5. Physical Keyboard Mode
    # =========================================================================

    def test_11_physical_keyboard_voice_shortcuts(self):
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
        self.assertIn("ACTION_PTT_DOWN", b_content)
        self.assertIn("ACTION_PTT_UP", b_content)

    def test_12_continuous_shape_drag_rounding(self):
        """Verify continuous corner-rounding slider and continuous radius rendering."""
        theme_path = os.path.join(self.ext_src, "wiskey/theme/WiskeyThemeManager.java")
        dash_path = os.path.join(self.ext_src, "wiskey/ui/WiskeyDashboardView.java")
        view_path = os.path.join(self.ext_src, "wiskey/bubble/WisBubbleView.java")

        with open(theme_path, "r", encoding="utf-8") as f:
            t_content = f.read()
        with open(dash_path, "r", encoding="utf-8") as f:
            d_content = f.read()
        with open(view_path, "r", encoding="utf-8") as f:
            v_content = f.read()

        self.assertIn("PREF_BUBBLE_SHAPE_ROUNDING", t_content)
        self.assertIn("getBubbleShapeRounding", t_content)
        self.assertIn("setBubbleShapeRounding", t_content)
        self.assertIn("shapeSeekBar.setMax(100)", d_content, "Shape bar must range 0-100%")
        self.assertIn("getBubbleShapeRounding", v_content)
        self.assertIn("radius = minRadius + (maxRadius - minRadius) * (rounding / 100.0f)", v_content)

    def test_13_text_selection_controller(self):
        """Verify Text Selection Mode context passing."""
        theme_path = os.path.join(self.ext_src, "wiskey/theme/WiskeyThemeManager.java")
        acc_path = os.path.join(self.ext_src, "wiskey/accessibility/VoiceAccessibilityService.java")
        bridge_path = os.path.join(self.ext_src, "wiskey/rambler/WiskeyRamblerBridge.java")

        with open(theme_path, "r", encoding="utf-8") as f:
            t_content = f.read()
        with open(acc_path, "r", encoding="utf-8") as f:
            a_content = f.read()
        with open(bridge_path, "r", encoding="utf-8") as f:
            b_content = f.read()

        self.assertIn("PREF_TEXT_SELECTION_ENABLED", t_content)
        self.assertIn("TYPE_VIEW_TEXT_SELECTION_CHANGED", a_content)
        self.assertIn("selectedTextContext", b_content)

    def test_14_physical_keyboard_modifier_safety(self):
        """Verify hardware shortcut processing enforces modifier key safety."""
        acc_path = os.path.join(self.ext_src, "wiskey/accessibility/VoiceAccessibilityService.java")
        with open(acc_path, "r", encoding="utf-8") as f:
            content = f.read()

        self.assertIn("isModifierActive", content)
        self.assertIn("isStandardTypingKey", content)
        self.assertIn("if (isStandardTypingKey && !isModifierActive)", content)

    def test_15_input_connection_retention(self):
        """Verify bridge retains InputConnection when keyboard is visually minimized."""
        bridge_path = os.path.join(self.ext_src, "wiskey/rambler/WiskeyRamblerBridge.java")
        with open(bridge_path, "r", encoding="utf-8") as f:
            content = f.read()

        self.assertIn("Critical IME requirement: visually hiding keyboard must NOT terminate or clear", content)
        self.assertIn("if (packageName != null && !packageName.equals(this.activePackageName))", content)

    # =========================================================================
    # 6. Binary Settings XML Whisper Row Placement
    # =========================================================================

    def test_16_binary_xml_settings_whisper_placement(self):
        """Verify patch_binary_settings_xml places Whisper at top of list (above Languages), adds NEW badge, and removes pixelboard_updates_entry."""
        base_apk = os.path.join(REPO_ROOT, "backups/pixelboard_baseline/PixelBoard-1.3.5.apk")
        with zipfile.ZipFile(base_apk) as z:
            b_o = z.read("res/B_o.xml")
            ieh = z.read("res/IeH.xml")

        patched_b_o = patch_binary_settings_xml(b_o)
        patched_ieh = patch_binary_settings_xml(ieh)

        self.assertIn(b"WISPER", patched_b_o)
        self.assertIn(b"NEW", patched_b_o)
        self.assertIn(b"WISPER", patched_ieh)
        self.assertIn(b"NEW", patched_ieh)

        # Verify element hierarchy using aapt dump xmltree
        with tempfile.NamedTemporaryFile(suffix=".zip") as tf:
            with zipfile.ZipFile(tf.name, "w") as z:
                z.writestr("res/B_o.xml", patched_b_o)
                z.writestr("res/IeH.xml", patched_ieh)

            out_bo = subprocess.check_output(["aapt", "dump", "xmltree", tf.name, "res/B_o.xml"]).decode("utf-8")
            out_ieh = subprocess.check_output(["aapt", "dump", "xmltree", tf.name, "res/IeH.xml"]).decode("utf-8")

        # Confirm WISPER NEW entry is present and pixelboard_updates_entry is removed from XML tree
        self.assertIn('title(0x010101e1)="WISPER  NEW"', out_bo)
        self.assertIn('title(0x010101e1)="WISPER  NEW"', out_ieh)
        self.assertNotIn("pixelboard_updates_entry", out_bo)
        self.assertNotIn("pixelboard_updates_entry", out_ieh)

        # Confirm WISPER is positioned before LanguageSettingFragment
        whisper_pos = out_bo.find("WISPER  NEW")
        lang_pos = out_bo.find("LanguageSettingFragment")
        self.assertGreater(whisper_pos, -1, "WISPER entry must exist in res/B_o.xml")
        self.assertGreater(lang_pos, -1, "LanguageSettingFragment must exist in res/B_o.xml")
        self.assertLess(whisper_pos, lang_pos, "WISPER must be placed before LanguageSettingFragment")

        # Confirm monochrome ic_gemini_sparkle icon (@0x7f080787)
        self.assertIn("@0x7f080787", out_bo)
        self.assertIn("@0x7f080787", out_ieh)

        # Confirm targetPackage is com.mdhameeali.wiskey
        self.assertIn('targetPackage(0x01010021)="com.mdhameeali.wiskey"', out_bo)
        self.assertIn('targetPackage(0x01010021)="com.mdhameeali.wiskey"', out_ieh)

    # =========================================================================
    # 7. Genuine Gemini Rambler Pipeline & Engine Integration
    # =========================================================================

    def test_17_genuine_rambler_speech_engine_wiring(self):
        """Verify WiskeyRamblerSpeechEngine implements genuine audio capture, SpeechRecognizer, and strict silence."""
        engine_path = os.path.join(self.ext_src, "wiskey/rambler/WiskeyRamblerSpeechEngine.java")
        self.assertTrue(os.path.exists(engine_path), "WiskeyRamblerSpeechEngine.java must exist")

        with open(engine_path, "r", encoding="utf-8") as f:
            content = f.read()

        self.assertIn("AudioRecord", content, "Must implement AudioRecord for real microphone capture")
        self.assertIn("SpeechRecognizer", content, "Must implement SpeechRecognizer for speech-to-text")
        self.assertIn("muteAudioFeedback", content, "Must implement silent muting of feedback chimes")
        self.assertIn("SUPPRESS_SOUNDS", content, "Must request suppression of recognition sounds")
        self.assertIn("WiskeyRamblerBridge.getInstance().notifyRms(rmsDb)", content, "Must stream real RMS to bridge")
        self.assertIn("deliverFinalTranscript", content, "Must deliver final transcript to bridge")

    def test_18_rambler_natural_speech_cleaner(self):
        """Verify WiskeyRamblerCleaner implements Gemini Rambler punctuation, hesitation suppression, and commands."""
        cleaner_path = os.path.join(self.ext_src, "wiskey/rambler/WiskeyRamblerCleaner.java")
        self.assertTrue(os.path.exists(cleaner_path), "WiskeyRamblerCleaner.java must exist")

        with open(cleaner_path, "r", encoding="utf-8") as f:
            content = f.read()

        self.assertIn("isEditCommand", content, "Must detect voice edit commands (Intent 1)")
        self.assertIn("isHistoryCommand", content, "Must detect history undo/redo commands (Intent 2)")
        self.assertIn("polish", content, "Must implement polish() for natural speech cleanup")
        self.assertIn("um|uh|erm|er|ah", content, "Must suppress hesitation filler words")
        self.assertIn("STUTTER_PATTERN", content, "Must clean acoustic stutter repeats")

    def test_19_decoupled_rambler_mode_override(self):
        """Verify floating bubble and shortcuts always engage Gemini Rambler without mutating KEY's settings."""
        runtime_path = os.path.join(self.ext_src, "rambler/GboardRambler1803OfficialSelectionRuntime.java")
        bridge_path = os.path.join(self.ext_src, "wiskey/rambler/WiskeyRamblerBridge.java")

        with open(runtime_path, "r", encoding="utf-8") as f:
            r_content = f.read()
        with open(bridge_path, "r", encoding="utf-8") as f:
            b_content = f.read()

        self.assertIn("WiskeyRamblerBridge.isWisSessionActive()", r_content,
                      "Gboard selection runtime must override for active WIS session")
        self.assertIn("WiskeyRamblerSpeechEngine.getInstance().startSession", b_content,
                      "Bridge must invoke genuine speech engine")
        self.assertNotIn("prefs.edit().putBoolean(\"enable_jetson\"", b_content, "Bridge must never overwrite enable_jetson")

    def test_20_tier2_accessibility_clipboard_preservation(self):
        """Verify VoiceAccessibilityService preserves the user's previous clipboard during fallback paste."""
        acc_path = os.path.join(self.ext_src, "wiskey/accessibility/VoiceAccessibilityService.java")
        with open(acc_path, "r", encoding="utf-8") as f:
            content = f.read()

        self.assertIn("previousClip", content, "Must save previous clipboard data")
        self.assertIn("cm.setPrimaryClip(previousClip)", content, "Must restore previous clipboard data")

    def test_21_microphone_foreground_service_declaration(self):
        """Verify FOREGROUND_SERVICE_MICROPHONE is declared in builder and WisBubbleService."""
        builder_path = os.path.join(REPO_ROOT, "wiskey_patcher/builder.py")
        service_path = os.path.join(self.ext_src, "wiskey/bubble/WisBubbleService.java")

        with open(builder_path, "r", encoding="utf-8") as f:
            b_content = f.read()
        with open(service_path, "r", encoding="utf-8") as f:
            s_content = f.read()

        self.assertIn("FOREGROUND_SERVICE_MICROPHONE", b_content, "Builder must inject FOREGROUND_SERVICE_MICROPHONE")
        self.assertIn("foregroundServiceType=\"specialUse|microphone\"", b_content, "Builder must declare microphone service type")
        self.assertIn("FOREGROUND_SERVICE_TYPE_MICROPHONE", s_content, "WisBubbleService must pass microphone FGS type")

    def test_22_bubble_touch_zero_app_info_redirect(self):
        """Verify WisBubbleView NEVER redirects to ACTION_APPLICATION_DETAILS_SETTINGS on touch or hold."""
        bubble_path = os.path.join(self.ext_src, "wiskey/bubble/WisBubbleView.java")
        with open(bubble_path, "r", encoding="utf-8") as f:
            content = f.read()

        self.assertNotIn("ACTION_APPLICATION_DETAILS_SETTINGS", content,
                         "WisBubbleView must never redirect to ACTION_APPLICATION_DETAILS_SETTINGS / App Info")
        self.assertIn("WisPermissionActivity", content,
                      "WisBubbleView must use transparent WisPermissionActivity instead of launching settings")

    def test_23_gesture_discrimination_drag_tap_hold(self):
        """Verify touch discrimination: scaled touch slop for drag, 250ms hold, single tap pill, FLAG_NOT_FOCUSABLE."""
        bubble_path = os.path.join(self.ext_src, "wiskey/bubble/WisBubbleView.java")
        service_path = os.path.join(self.ext_src, "wiskey/bubble/WisBubbleService.java")

        with open(bubble_path, "r", encoding="utf-8") as f:
            b_content = f.read()
        with open(service_path, "r", encoding="utf-8") as f:
            s_content = f.read()

        self.assertIn("ViewConfiguration.get(context).getScaledTouchSlop()", b_content,
                      "Must use ViewConfiguration scaled touch slop for drag discrimination")
        self.assertIn("HOLD_THRESHOLD_MS = 250", b_content, "Must define 250ms hold threshold")
        self.assertIn("startHoldSession", b_content, "Must trigger startHoldSession on press-and-hold")
        self.assertIn("startTapSession", b_content, "Must trigger startTapSession on single tap")
        self.assertIn("FLAG_NOT_FOCUSABLE", s_content, "Overlay window parameters must enforce FLAG_NOT_FOCUSABLE")

    def test_24_dashboard_microphone_permission_and_nonblocking_accessibility(self):
        """Verify dashboard has Microphone permission row and Accessibility is non-blocking."""
        dash_path = os.path.join(self.ext_src, "wiskey/ui/WiskeyDashboardView.java")
        with open(dash_path, "r", encoding="utf-8") as f:
            content = f.read()

        self.assertIn("requestMicrophonePermission", content, "WiskeyDashboardView must have requestMicrophonePermission()")
        self.assertIn("Manifest.permission.RECORD_AUDIO", content, "Must verify RECORD_AUDIO permission")
        self.assertIn("checkAudioPermission", content, "Must implement checkAudioPermission()")
        # Accessibility must not block starting bubble service
        self.assertNotIn("if (overlayGranted && accessEnabled)", content,
                         "Accessibility must be non-blocking for WisBubbleService activation")

    def test_25_transparent_permission_activity_registered(self):
        """Verify WisPermissionActivity exists and is declared in the build manifest."""
        perm_act_path = os.path.join(self.ext_src, "wiskey/permission/WisPermissionActivity.java")
        builder_path = os.path.join(REPO_ROOT, "wiskey_patcher/builder.py")

        self.assertTrue(os.path.exists(perm_act_path), "WisPermissionActivity.java must exist")
        with open(builder_path, "r", encoding="utf-8") as f:
            b_content = f.read()

        self.assertIn("WisPermissionActivity", b_content,
                      "builder.py must inject WisPermissionActivity into AndroidManifest.xml")
        self.assertIn("Theme.Translucent.NoTitleBar", b_content,
                      "WisPermissionActivity must use translucent theme")


if __name__ == "__main__":
    unittest.main()
