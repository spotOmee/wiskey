package com.wiskey

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wiskey.ui.theme.*
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var prefs: SharedPreferences
    private var resumeTrigger by mutableStateOf(0)
    private val requestAudioPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        resumeTrigger++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        prefs = getSharedPreferences("wiskey_settings", Context.MODE_PRIVATE)

        handleAudioPermissionIntent(intent)

        setContent {
            ComposeEmptyActivityTheme {
                WiskeyMasterDashboard(
                    prefs = prefs,
                    resumeTrigger = resumeTrigger,
                    onRequestAudioPermission = {
                        requestAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumeTrigger++
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleAudioPermissionIntent(intent)
    }

    private fun handleAudioPermissionIntent(intent: Intent?) {
        if (intent?.action == "com.wiskey.REQUEST_AUDIO_PERMISSION") {
            requestAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
}

@Composable
fun WiskeyMasterDashboard(
    prefs: SharedPreferences,
    resumeTrigger: Int = 0,
    onRequestAudioPermission: () -> Unit = {}
) {
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val view = LocalView.current

    // Onboarding / Terms State
    var termsAccepted by remember { mutableStateOf(prefs.getBoolean("terms_accepted_v1", false)) }

    // Segmented Page State (Defaults to KEY if onboarding is done)
    val initialPage = if (termsAccepted) 1 else 0
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { 2 })

    // WIS Bubble States
    var isBubbleEnabled by remember { mutableStateOf(prefs.getBoolean("bubble_enabled", false)) }
    var bubbleShape by remember { mutableStateOf(prefs.getString("bubble_shape", "Circle") ?: "Circle") }
    var bubbleSize by remember { mutableStateOf(prefs.getFloat("bubble_size", 52f)) }
    var bubbleOpacity by remember { mutableStateOf(prefs.getFloat("bubble_opacity", 0.85f)) }
    var bubbleHue by remember { mutableStateOf(prefs.getFloat("bubble_hue", 0f)) }
    var bubbleSat by remember { mutableStateOf(prefs.getFloat("bubble_sat", 0f)) }
    var bubbleVal by remember { mutableStateOf(prefs.getFloat("bubble_val", 0f)) }
    var isIdleShrink by remember { mutableStateOf(prefs.getBoolean("bubble_idle_shrink", true)) }
    var isEdgeSnap by remember { mutableStateOf(prefs.getBoolean("bubble_edge_snap", true)) }
    var gestureMode by remember { mutableStateOf(prefs.getString("bubble_gesture_mode", "Tap to Dictate") ?: "Tap to Dictate") }
    var isHapticEnabled by remember { mutableStateOf(prefs.getBoolean("haptics_enabled", true)) }
    var hapticIntensity by remember { mutableStateOf(prefs.getString("haptic_intensity", "Crisp") ?: "Crisp") }
    var isTerminalSafeMode by remember { mutableStateOf(prefs.getBoolean("terminal_safe_mode", true)) }
    var isBracketedPaste by remember { mutableStateOf(prefs.getBoolean("terminal_bracketed_paste", true)) }

    // Sequential Permission Gate States
    var isOverlayGranted by remember {
        mutableStateOf(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) Settings.canDrawOverlays(context) else true)
    }
    val powerManager = remember { context.getSystemService(Context.POWER_SERVICE) as? PowerManager }
    var isBatteryOptimized by remember {
        mutableStateOf(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && powerManager != null) {
            powerManager.isIgnoringBatteryOptimizations(context.packageName)
        } else true)
    }
    var isAccessibilityGranted by remember {
        val services = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: ""
        mutableStateOf(services.contains(context.packageName))
    }
    var isAudioGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        )
    }

    // Critical Requirement 2: Bubble activation requires both Overlay AND Accessibility
    val canActivateBubble = isOverlayGranted && isAccessibilityGranted

    // KEY Keyboard Activation States
    var isKeyEnabled by remember { mutableStateOf(false) }
    var isKeySelected by remember { mutableStateOf(false) }

    fun refreshKeyStatus() {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        isKeyEnabled = imm?.enabledInputMethodList?.any { it.packageName == context.packageName } == true
        val defaultIme = Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD) ?: ""
        isKeySelected = defaultIme.contains(context.packageName)
    }

    fun refreshWisPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            isOverlayGranted = Settings.canDrawOverlays(context)
            if (powerManager != null) {
                isBatteryOptimized = powerManager.isIgnoringBatteryOptimizations(context.packageName)
            }
        }
        val services = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: ""
        isAccessibilityGranted = services.contains(context.packageName)
        isAudioGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }

    LaunchedEffect(resumeTrigger) {
        refreshKeyStatus()
        refreshWisPermissions()
    }

    // KEY Keyboard Preferences
    var selectedTheme by remember { mutableStateOf(prefs.getString("theme_preset", "OLED Black") ?: "OLED Black") }
    var charHue by remember { mutableStateOf(prefs.getFloat("char_hue", 0f)) }
    var charSat by remember { mutableStateOf(prefs.getFloat("char_sat", 0f)) }
    var charVal by remember { mutableStateOf(prefs.getFloat("char_val", 1f)) }

    var enterHue by remember { mutableStateOf(prefs.getFloat("enter_hue", 0f)) }
    var enterSat by remember { mutableStateOf(prefs.getFloat("enter_sat", 0f)) }
    var enterVal by remember { mutableStateOf(prefs.getFloat("enter_val", 0.12f)) }

    var numberRow by remember { mutableStateOf(prefs.getBoolean("pref_number_row", false)) }
    var numberRowPasswords by remember { mutableStateOf(prefs.getBoolean("pref_number_row_passwords", true)) }
    var emojiKey by remember { mutableStateOf(prefs.getBoolean("pref_emoji_key", true)) }
    var commaKey by remember { mutableStateOf(prefs.getBoolean("pref_comma_key", true)) }
    var periodKey by remember { mutableStateOf(prefs.getBoolean("pref_period_key", true)) }
    var doubleSpacePeriod by remember { mutableStateOf(prefs.getBoolean("pref_double_space_period", true)) }
    var suggestionStrip by remember { mutableStateOf(prefs.getBoolean("pref_suggestion_strip", true)) }
    var keySound by remember { mutableStateOf(prefs.getBoolean("pref_key_sound", false)) }
    var keyVibration by remember { mutableStateOf(prefs.getBoolean("pref_key_vibration", false)) }
    var keyPopup by remember { mutableStateOf(prefs.getBoolean("pref_key_popup", false)) }

    var autoCorrection by remember { mutableStateOf(prefs.getBoolean("pref_auto_correction", true)) }
    var autoCapitalization by remember { mutableStateOf(prefs.getBoolean("pref_auto_capitalization", true)) }
    var spellCheck by remember { mutableStateOf(prefs.getBoolean("pref_spell_check", true)) }
    var nextWordSuggestions by remember { mutableStateOf(prefs.getBoolean("pref_next_word", true)) }

    var glideTyping by remember { mutableStateOf(prefs.getBoolean("pref_glide_typing", true)) }
    var glideTrail by remember { mutableStateOf(prefs.getBoolean("pref_glide_trail", true)) }
    var glideDelete by remember { mutableStateOf(prefs.getBoolean("pref_glide_delete", true)) }
    var glideCursor by remember { mutableStateOf(prefs.getBoolean("pref_glide_cursor", true)) }

    var voiceTyping by remember { mutableStateOf(prefs.getBoolean("pref_voice_typing", true)) }
    var clipboardRetention by remember { mutableStateOf(prefs.getString("pref_clipboard_retention", "24 hours") ?: "24 hours") }

    // Physical Keyboard Shortcut Strip Latches
    var isCtrlLatched by remember { mutableStateOf(false) }
    var isAltLatched by remember { mutableStateOf(false) }
    var isWinLatched by remember { mutableStateOf(false) }
    var isCapsLatched by remember { mutableStateOf(false) }
    var isSpaceLatched by remember { mutableStateOf(false) }
    var customShortcut by remember { mutableStateOf("") }
    var showCustomDialog by remember { mutableStateOf(false) }

    fun triggerHaptic() {
        if (isHapticEnabled) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = WiskeyBlack,
            topBar = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    // Fixed Top-Center Connected Segmented Control [ WIS | KEY ]
                    Row(
                        modifier = Modifier
                            .height(38.dp)
                            .clip(RoundedCornerShape(19.dp))
                            .background(WiskeySurface2)
                            .border(1.dp, WiskeyBorderSubtle, RoundedCornerShape(19.dp))
                            .padding(3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val isWis = pagerState.currentPage == 0

                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .width(82.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (isWis) WiskeySurface3 else Color.Transparent)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    triggerHaptic()
                                    coroutineScope.launch { pagerState.animateScrollToPage(0) }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "WIS",
                                color = if (isWis) WiskeyTextPrimary else WiskeyTextSecondary,
                                fontSize = 13.sp,
                                fontWeight = if (isWis) FontWeight.Bold else FontWeight.Medium,
                                letterSpacing = 1.sp
                            )
                        }

                        Spacer(modifier = Modifier.width(4.dp))

                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .width(82.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (!isWis) WiskeySurface3 else Color.Transparent)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    triggerHaptic()
                                    coroutineScope.launch { pagerState.animateScrollToPage(1) }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "KEY",
                                color = if (!isWis) WiskeyTextPrimary else WiskeyTextSecondary,
                                fontSize = 13.sp,
                                fontWeight = if (!isWis) FontWeight.Bold else FontWeight.Medium,
                                letterSpacing = 1.sp
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) { page ->
                if (page == 0) {
                    WisDashboardScreen(
                        isOverlayGranted = isOverlayGranted,
                        isAccessibilityGranted = isAccessibilityGranted,
                        isBatteryOptimized = isBatteryOptimized,
                        isAudioGranted = isAudioGranted,
                        canActivateBubble = canActivateBubble,
                        onRequestOverlay = {
                            triggerHaptic()
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                val intent = Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${context.packageName}")
                                )
                                context.startActivity(intent)
                            }
                        },
                        onRequestAccessibility = {
                            triggerHaptic()
                            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                            context.startActivity(intent)
                        },
                        onRequestBattery = {
                            triggerHaptic()
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                val intent = Intent(
                                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                    Uri.parse("package:${context.packageName}")
                                )
                                context.startActivity(intent)
                            }
                        },
                        onRequestAudio = {
                            triggerHaptic()
                            onRequestAudioPermission()
                        },
                        isBubbleEnabled = isBubbleEnabled,
                        onToggleBubble = { enabled ->
                            triggerHaptic()
                            if (enabled && !canActivateBubble) {
                                if (!isOverlayGranted) {
                                    Toast.makeText(context, "Grant Display over other apps to activate", Toast.LENGTH_SHORT).show()
                                } else if (!isAccessibilityGranted) {
                                    Toast.makeText(context, "Enable VoiceAccessibilityService to activate", Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                isBubbleEnabled = enabled
                                prefs.edit().putBoolean("bubble_enabled", enabled).apply()
                                val intent = Intent().setClassName(context.packageName, "com.akshaykadam.pixelboard.extension.wiskey.bubble.WisBubbleService")
                                try {
                                    if (enabled) {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                            context.startForegroundService(intent)
                                        } else {
                                            context.startService(intent)
                                        }
                                    } else {
                                        context.stopService(intent)
                                    }
                                } catch (ignored: Throwable) {}
                            }
                        },
                        bubbleShape = bubbleShape,
                        onShapeChange = {
                            triggerHaptic()
                            bubbleShape = it
                            prefs.edit().putString("bubble_shape", it).apply()
                        },
                        bubbleSize = bubbleSize,
                        onSizeChange = {
                            bubbleSize = it
                            prefs.edit().putFloat("bubble_size", it).apply()
                        },
                        bubbleOpacity = bubbleOpacity,
                        onOpacityChange = {
                            bubbleOpacity = it
                            prefs.edit().putFloat("bubble_opacity", it).apply()
                        },
                        bubbleHue = bubbleHue,
                        bubbleSat = bubbleSat,
                        bubbleVal = bubbleVal,
                        onHsvChange = { h, s, v ->
                            bubbleHue = h
                            bubbleSat = s
                            bubbleVal = v
                            prefs.edit()
                                .putFloat("bubble_hue", h)
                                .putFloat("bubble_sat", s)
                                .putFloat("bubble_val", v)
                                .apply()
                        },
                        isIdleShrink = isIdleShrink,
                        onToggleIdleShrink = {
                            triggerHaptic()
                            isIdleShrink = it
                            prefs.edit().putBoolean("bubble_idle_shrink", it).apply()
                        },
                        isEdgeSnap = isEdgeSnap,
                        onToggleEdgeSnap = {
                            triggerHaptic()
                            isEdgeSnap = it
                            prefs.edit().putBoolean("bubble_edge_snap", it).apply()
                        },
                        gestureMode = gestureMode,
                        onGestureModeChange = {
                            triggerHaptic()
                            gestureMode = it
                            prefs.edit().putString("bubble_gesture_mode", it).apply()
                        },
                        isHapticEnabled = isHapticEnabled,
                        onToggleHaptics = {
                            isHapticEnabled = it
                            prefs.edit().putBoolean("haptics_enabled", it).apply()
                            if (it) triggerHaptic()
                        },
                        hapticIntensity = hapticIntensity,
                        onHapticIntensityChange = {
                            triggerHaptic()
                            hapticIntensity = it
                            prefs.edit().putString("haptic_intensity", it).apply()
                        },
                        isTerminalSafeMode = isTerminalSafeMode,
                        onToggleTerminalSafe = {
                            triggerHaptic()
                            isTerminalSafeMode = it
                            prefs.edit().putBoolean("terminal_safe_mode", it).apply()
                        },
                        isBracketedPaste = isBracketedPaste,
                        onToggleBracketedPaste = {
                            triggerHaptic()
                            isBracketedPaste = it
                            prefs.edit().putBoolean("terminal_bracketed_paste", it).apply()
                        }
                    )
                } else {
                    KeyDashboardScreen(
                        isKeyEnabled = isKeyEnabled,
                        isKeySelected = isKeySelected,
                        onEnableKey = {
                            triggerHaptic()
                            val intent = Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)
                            context.startActivity(intent)
                        },
                        onSelectKey = {
                            triggerHaptic()
                            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                            imm?.showInputMethodPicker()
                        },
                        selectedTheme = selectedTheme,
                        onSelectTheme = {
                            triggerHaptic()
                            selectedTheme = it
                            prefs.edit().putString("theme_preset", it).apply()
                        },
                        charHue = charHue,
                        charSat = charSat,
                        charVal = charVal,
                        onCharHsvChange = { h, s, v ->
                            charHue = h
                            charSat = s
                            charVal = v
                            prefs.edit()
                                .putFloat("char_hue", h)
                                .putFloat("char_sat", s)
                                .putFloat("char_val", v)
                                .apply()
                        },
                        enterHue = enterHue,
                        enterSat = enterSat,
                        enterVal = enterVal,
                        onEnterHsvChange = { h, s, v ->
                            enterHue = h
                            enterSat = s
                            enterVal = v
                            prefs.edit()
                                .putFloat("enter_hue", h)
                                .putFloat("enter_sat", s)
                                .putFloat("enter_val", v)
                                .apply()
                        },
                        isCtrlLatched = isCtrlLatched,
                        isAltLatched = isAltLatched,
                        isWinLatched = isWinLatched,
                        isCapsLatched = isCapsLatched,
                        isSpaceLatched = isSpaceLatched,
                        customShortcut = customShortcut,
                        onToggleCtrl = { isCtrlLatched = !isCtrlLatched; triggerHaptic() },
                        onToggleAlt = { isAltLatched = !isAltLatched; triggerHaptic() },
                        onToggleWin = { isWinLatched = !isWinLatched; triggerHaptic() },
                        onToggleCaps = { isCapsLatched = !isCapsLatched; triggerHaptic() },
                        onToggleSpace = { isSpaceLatched = !isSpaceLatched; triggerHaptic() },
                        onOpenCustomDialog = { showCustomDialog = true; triggerHaptic() },
                        onResetModifiers = {
                            isCtrlLatched = false
                            isAltLatched = false
                            isWinLatched = false
                            isCapsLatched = false
                            isSpaceLatched = false
                            customShortcut = ""
                            triggerHaptic()
                        },
                        numberRow = numberRow,
                        onToggleNumberRow = {
                            triggerHaptic()
                            numberRow = it
                            prefs.edit().putBoolean("pref_number_row", it).apply()
                        },
                        numberRowPasswords = numberRowPasswords,
                        onToggleNumberRowPasswords = {
                            triggerHaptic()
                            numberRowPasswords = it
                            prefs.edit().putBoolean("pref_number_row_passwords", it).apply()
                        },
                        emojiKey = emojiKey,
                        onToggleEmojiKey = {
                            triggerHaptic()
                            emojiKey = it
                            prefs.edit().putBoolean("pref_emoji_key", it).apply()
                        },
                        commaKey = commaKey,
                        onToggleCommaKey = {
                            triggerHaptic()
                            commaKey = it
                            prefs.edit().putBoolean("pref_comma_key", it).apply()
                        },
                        periodKey = periodKey,
                        onTogglePeriodKey = {
                            triggerHaptic()
                            periodKey = it
                            prefs.edit().putBoolean("pref_period_key", it).apply()
                        },
                        doubleSpacePeriod = doubleSpacePeriod,
                        onToggleDoubleSpacePeriod = {
                            triggerHaptic()
                            doubleSpacePeriod = it
                            prefs.edit().putBoolean("pref_double_space_period", it).apply()
                        },
                        suggestionStrip = suggestionStrip,
                        onToggleSuggestionStrip = {
                            triggerHaptic()
                            suggestionStrip = it
                            prefs.edit().putBoolean("pref_suggestion_strip", it).apply()
                        },
                        keySound = keySound,
                        onToggleKeySound = {
                            triggerHaptic()
                            keySound = it
                            prefs.edit().putBoolean("pref_key_sound", it).apply()
                        },
                        keyVibration = keyVibration,
                        onToggleKeyVibration = {
                            triggerHaptic()
                            keyVibration = it
                            prefs.edit().putBoolean("pref_key_vibration", it).apply()
                        },
                        keyPopup = keyPopup,
                        onToggleKeyPopup = {
                            triggerHaptic()
                            keyPopup = it
                            prefs.edit().putBoolean("pref_key_popup", it).apply()
                        },
                        autoCorrection = autoCorrection,
                        onToggleAutoCorrection = {
                            triggerHaptic()
                            autoCorrection = it
                            prefs.edit().putBoolean("pref_auto_correction", it).apply()
                        },
                        autoCapitalization = autoCapitalization,
                        onToggleAutoCapitalization = {
                            triggerHaptic()
                            autoCapitalization = it
                            prefs.edit().putBoolean("pref_auto_capitalization", it).apply()
                        },
                        spellCheck = spellCheck,
                        onToggleSpellCheck = {
                            triggerHaptic()
                            spellCheck = it
                            prefs.edit().putBoolean("pref_spell_check", it).apply()
                        },
                        nextWordSuggestions = nextWordSuggestions,
                        onToggleNextWordSuggestions = {
                            triggerHaptic()
                            nextWordSuggestions = it
                            prefs.edit().putBoolean("pref_next_word", it).apply()
                        },
                        glideTyping = glideTyping,
                        onToggleGlideTyping = {
                            triggerHaptic()
                            glideTyping = it
                            prefs.edit().putBoolean("pref_glide_typing", it).apply()
                        },
                        glideTrail = glideTrail,
                        onToggleGlideTrail = {
                            triggerHaptic()
                            glideTrail = it
                            prefs.edit().putBoolean("pref_glide_trail", it).apply()
                        },
                        glideDelete = glideDelete,
                        onToggleGlideDelete = {
                            triggerHaptic()
                            glideDelete = it
                            prefs.edit().putBoolean("pref_glide_delete", it).apply()
                        },
                        glideCursor = glideCursor,
                        onToggleGlideCursor = {
                            triggerHaptic()
                            glideCursor = it
                            prefs.edit().putBoolean("pref_glide_cursor", it).apply()
                        },
                        voiceTyping = voiceTyping,
                        onToggleVoiceTyping = {
                            triggerHaptic()
                            voiceTyping = it
                            prefs.edit().putBoolean("pref_voice_typing", it).apply()
                        },
                        clipboardRetention = clipboardRetention,
                        onSelectClipboardRetention = {
                            triggerHaptic()
                            clipboardRetention = it
                            prefs.edit().putString("pref_clipboard_retention", it).apply()
                        }
                    )
                }
            }
        }

        // Onboarding / Terms Dialog (Shown on first launch)
        AnimatedVisibility(
            visible = !termsAccepted,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            WiskeyOnboardingOverlay(
                onAccept = {
                    triggerHaptic()
                    prefs.edit().putBoolean("terms_accepted_v1", true).apply()
                    termsAccepted = true
                    coroutineScope.launch {
                        pagerState.scrollToPage(1) // Default to KEY dashboard
                    }
                }
            )
        }

        if (showCustomDialog) {
            WiskeyCustomShortcutDialog(
                currentShortcut = customShortcut,
                onSelectShortcut = {
                    customShortcut = it
                    showCustomDialog = false
                    triggerHaptic()
                },
                onDismiss = { showCustomDialog = false }
            )
        }
    }
}

@Composable
fun WiskeyOnboardingOverlay(onAccept: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.94f))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(WiskeySurface1)
                .border(1.dp, WiskeyBorderStrong, RoundedCornerShape(20.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Wiskey",
                color = WiskeyTextPrimary,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp
            )
            Text(
                text = "Developer: MD Hamee Ali",
                color = WiskeyTextSecondary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(top = 4.dp, bottom = 20.dp)
            )

            WiskeyFeatureBullet("Google Gemini Rambler", "Native in-process natural speech dictation.")
            WiskeyFeatureBullet("PixelBoard Foundation", "Complete keyboard engine with glide typing & clipboard.")
            WiskeyFeatureBullet("100% Silent Interaction", "All audio feedback permanently muted.")
            WiskeyFeatureBullet("Terminal Safety", "Safe bracketed paste and no auto-enter for coding shells.")

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Upstream: PixelBoard (Akshay Kadam) & Google Gboard.",
                color = WiskeyTextTertiary,
                fontSize = 11.sp,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(20.dp))

            Button(
                onClick = onAccept,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = WiskeyTextPrimary)
            ) {
                Text(
                    text = "Accept & Continue",
                    color = WiskeyBlack,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
fun WiskeyFeatureBullet(title: String, desc: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .padding(top = 6.dp)
                .size(6.dp)
                .clip(CircleShape)
                .background(WiskeyTextPrimary)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column {
            Text(text = title, color = WiskeyTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(text = desc, color = WiskeyTextSecondary, fontSize = 12.sp)
        }
    }
}

@Composable
fun WisDashboardScreen(
    isOverlayGranted: Boolean,
    isAccessibilityGranted: Boolean,
    isBatteryOptimized: Boolean,
    isAudioGranted: Boolean,
    canActivateBubble: Boolean,
    onRequestOverlay: () -> Unit,
    onRequestAccessibility: () -> Unit,
    onRequestBattery: () -> Unit,
    onRequestAudio: () -> Unit,
    isBubbleEnabled: Boolean,
    onToggleBubble: (Boolean) -> Unit,
    bubbleShape: String,
    onShapeChange: (String) -> Unit,
    bubbleSize: Float,
    onSizeChange: (Float) -> Unit,
    bubbleOpacity: Float,
    onOpacityChange: (Float) -> Unit,
    bubbleHue: Float,
    bubbleSat: Float,
    bubbleVal: Float,
    onHsvChange: (Float, Float, Float) -> Unit,
    isIdleShrink: Boolean,
    onToggleIdleShrink: (Boolean) -> Unit,
    isEdgeSnap: Boolean,
    onToggleEdgeSnap: (Boolean) -> Unit,
    gestureMode: String,
    onGestureModeChange: (String) -> Unit,
    isHapticEnabled: Boolean,
    onToggleHaptics: (Boolean) -> Unit,
    hapticIntensity: String,
    onHapticIntensityChange: (String) -> Unit,
    isTerminalSafeMode: Boolean,
    onToggleTerminalSafe: (Boolean) -> Unit,
    isBracketedPaste: Boolean,
    onToggleBracketedPaste: (Boolean) -> Unit
) {
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp, vertical = 10.dp)
    ) {
        Text(
            text = "Wiskey",
            color = WiskeyTextPrimary,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.5).sp
        )
        Text(
            text = "Voice Controller",
            color = WiskeyTextSecondary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Normal,
            modifier = Modifier.padding(bottom = 20.dp)
        )

        // Setup Gate (Step 1 Mandatory, Step 2 Mandatory, Step 3 Recommended, Mic Contextual)
        WiskeyCard {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Setup",
                    color = WiskeyTextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                WiskeyGateRow(
                    step = "1",
                    title = "Display over other apps",
                    isGranted = isOverlayGranted,
                    onRequest = onRequestOverlay
                )
                WiskeyGateRow(
                    step = "2",
                    title = "Accessibility focus",
                    isGranted = isAccessibilityGranted,
                    onRequest = onRequestAccessibility
                )
                WiskeyGateRow(
                    step = "3",
                    title = "Battery optimization",
                    isGranted = isBatteryOptimized,
                    onRequest = onRequestBattery,
                    isRecommendedOnly = true
                )
                WiskeyGateRow(
                    step = "4",
                    title = "Microphone (Voice)",
                    isGranted = isAudioGranted,
                    onRequest = onRequestAudio
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Master Controller Card with Honest Status
        WiskeyCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Floating Bubble",
                        color = WiskeyTextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    val statusText = when {
                        !isOverlayGranted -> "Setup incomplete (Overlay required)"
                        !isAccessibilityGranted -> "Setup incomplete (Accessibility required)"
                        !isBubbleEnabled -> "Ready (Disabled)"
                        isBatteryOptimized -> "Active (Fully configured)"
                        else -> "Active (Standard)"
                    }
                    Text(
                        text = statusText,
                        color = if (isBubbleEnabled) WiskeyTextPrimary else WiskeyTextTertiary,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
                Switch(
                    checked = isBubbleEnabled,
                    onCheckedChange = onToggleBubble,
                    enabled = canActivateBubble,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = WiskeyBlack,
                        checkedTrackColor = WiskeyTextPrimary,
                        uncheckedThumbColor = WiskeyTextTertiary,
                        uncheckedTrackColor = WiskeySurface2,
                        uncheckedBorderColor = WiskeyBorderSubtle
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Live Interactive Bubble Preview Card
        WiskeyCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Live Bubble Preview",
                    color = WiskeyTextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.5.sp,
                    modifier = Modifier.padding(bottom = 16.dp)
                )

                val previewColor = if (bubbleVal == 0f && bubbleSat == 0f) {
                    WiskeySurface3
                } else {
                    val colorInt = android.graphics.Color.HSVToColor(floatArrayOf(bubbleHue, bubbleSat, bubbleVal))
                    Color(colorInt)
                }

                val previewShape = when (bubbleShape) {
                    "Rounded" -> RoundedCornerShape(16.dp)
                    "Capsule" -> RoundedCornerShape(28.dp)
                    else -> CircleShape
                }

                Box(
                    modifier = Modifier
                        .size(bubbleSize.dp)
                        .alpha(bubbleOpacity)
                        .clip(previewShape)
                        .background(previewColor)
                        .border(1.5.dp, WiskeyBorderStrong, previewShape),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(6.dp)
                            .height(14.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(WiskeyTextPrimary)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Appearance
        WiskeyCard {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Appearance",
                    color = WiskeyTextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("Circle", "Rounded", "Capsule").forEach { shape ->
                        val isSelected = bubbleShape == shape
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSelected) WiskeyTextPrimary else WiskeySurface2)
                                .border(1.dp, if (isSelected) WiskeyTextPrimary else WiskeyBorderSubtle, RoundedCornerShape(8.dp))
                                .clickable { onShapeChange(shape) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = shape,
                                color = if (isSelected) WiskeyBlack else WiskeyTextSecondary,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(text = "Size", color = WiskeyTextSecondary, fontSize = 13.sp)
                    Text(text = "${bubbleSize.toInt()} dp", color = WiskeyTextPrimary, fontSize = 13.sp)
                }
                Slider(
                    value = bubbleSize,
                    onValueChange = onSizeChange,
                    valueRange = 36f..84f,
                    colors = SliderDefaults.colors(
                        thumbColor = WiskeyTextPrimary,
                        activeTrackColor = WiskeyTextPrimary,
                        inactiveTrackColor = WiskeySurface3
                    )
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(text = "Opacity", color = WiskeyTextSecondary, fontSize = 13.sp)
                    Text(text = "${(bubbleOpacity * 100).toInt()}%", color = WiskeyTextPrimary, fontSize = 13.sp)
                }
                Slider(
                    value = bubbleOpacity,
                    onValueChange = onOpacityChange,
                    valueRange = 0.20f..1.0f,
                    colors = SliderDefaults.colors(
                        thumbColor = WiskeyTextPrimary,
                        activeTrackColor = WiskeyTextPrimary,
                        inactiveTrackColor = WiskeySurface3
                    )
                )

                Spacer(modifier = Modifier.height(12.dp))

                WiskeySwitchRow("Shrink when idle", isIdleShrink, onToggleIdleShrink)
                WiskeySwitchRow("Magnetic edge snap", isEdgeSnap, onToggleEdgeSnap)
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Hybrid HSV Color Studio
        WiskeyCard {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Bubble Color Studio",
                        color = WiskeyTextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Reset",
                        color = WiskeyTextSecondary,
                        fontSize = 13.sp,
                        modifier = Modifier
                            .clickable { onHsvChange(0f, 0f, 0f) }
                            .padding(4.dp)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(text = "Hue", color = WiskeyTextSecondary, fontSize = 13.sp)
                    Text(text = "${bubbleHue.toInt()}°", color = WiskeyTextPrimary, fontSize = 13.sp)
                }
                Slider(
                    value = bubbleHue,
                    onValueChange = { onHsvChange(it, bubbleSat, bubbleVal) },
                    valueRange = 0f..360f,
                    colors = SliderDefaults.colors(thumbColor = WiskeyTextPrimary, activeTrackColor = WiskeyTextPrimary, inactiveTrackColor = WiskeySurface3)
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(text = "Saturation", color = WiskeyTextSecondary, fontSize = 13.sp)
                    Text(text = "${(bubbleSat * 100).toInt()}%", color = WiskeyTextPrimary, fontSize = 13.sp)
                }
                Slider(
                    value = bubbleSat,
                    onValueChange = { onHsvChange(bubbleHue, it, bubbleVal) },
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(thumbColor = WiskeyTextPrimary, activeTrackColor = WiskeyTextPrimary, inactiveTrackColor = WiskeySurface3)
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(text = "Brightness", color = WiskeyTextSecondary, fontSize = 13.sp)
                    Text(text = "${(bubbleVal * 100).toInt()}%", color = WiskeyTextPrimary, fontSize = 13.sp)
                }
                Slider(
                    value = bubbleVal,
                    onValueChange = { onHsvChange(bubbleHue, bubbleSat, it) },
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(thumbColor = WiskeyTextPrimary, activeTrackColor = WiskeyTextPrimary, inactiveTrackColor = WiskeySurface3)
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Gestures & 100% Silent Guarantee
        WiskeyCard {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Gestures & Feedback",
                    color = WiskeyTextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("Tap to Dictate", "Hold to Talk").forEach { mode ->
                        val isSelected = gestureMode == mode
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSelected) WiskeyTextPrimary else WiskeySurface2)
                                .border(1.dp, if (isSelected) WiskeyTextPrimary else WiskeyBorderSubtle, RoundedCornerShape(8.dp))
                                .clickable { onGestureModeChange(mode) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = mode,
                                color = if (isSelected) WiskeyBlack else WiskeyTextSecondary,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                WiskeySwitchRow("Haptic feedback", isHapticEnabled, onToggleHaptics)
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Terminal Compatibility Card
        WiskeyCard {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Terminal Compatibility",
                    color = WiskeyTextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                WiskeySwitchRow("No Auto-Enter Safety", isTerminalSafeMode, onToggleTerminalSafe)
                WiskeySwitchRow("Multiline Bracketed Paste", isBracketedPaste, onToggleBracketedPaste)
            }
        }

        Spacer(modifier = Modifier.height(30.dp))
    }
}

@Composable
fun WiskeyGateRow(
    step: String,
    title: String,
    isGranted: Boolean,
    onRequest: () -> Unit,
    isRecommendedOnly: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (isGranted) WiskeyTextPrimary else WiskeySurface3),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = step,
                    color = if (isGranted) WiskeyBlack else WiskeyTextSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(text = title, color = WiskeyTextPrimary, fontSize = 13.sp)
        }

        if (isGranted) {
            Text(
                text = if (isRecommendedOnly) "Exempt" else "Granted",
                color = WiskeyTextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        } else {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(WiskeySurface3)
                    .border(1.dp, WiskeyBorderSubtle, RoundedCornerShape(6.dp))
                    .clickable { onRequest() }
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = if (isRecommendedOnly) "Exempt" else "Grant",
                    color = WiskeyTextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
fun KeyDashboardScreen(
    isKeyEnabled: Boolean,
    isKeySelected: Boolean,
    onEnableKey: () -> Unit,
    onSelectKey: () -> Unit,
    selectedTheme: String,
    onSelectTheme: (String) -> Unit,
    charHue: Float,
    charSat: Float,
    charVal: Float,
    onCharHsvChange: (Float, Float, Float) -> Unit,
    enterHue: Float,
    enterSat: Float,
    enterVal: Float,
    onEnterHsvChange: (Float, Float, Float) -> Unit,
    isCtrlLatched: Boolean,
    isAltLatched: Boolean,
    isWinLatched: Boolean,
    isCapsLatched: Boolean,
    isSpaceLatched: Boolean,
    customShortcut: String,
    onToggleCtrl: () -> Unit,
    onToggleAlt: () -> Unit,
    onToggleWin: () -> Unit,
    onToggleCaps: () -> Unit,
    onToggleSpace: () -> Unit,
    onOpenCustomDialog: () -> Unit,
    onResetModifiers: () -> Unit,
    numberRow: Boolean,
    onToggleNumberRow: (Boolean) -> Unit,
    numberRowPasswords: Boolean,
    onToggleNumberRowPasswords: (Boolean) -> Unit,
    emojiKey: Boolean,
    onToggleEmojiKey: (Boolean) -> Unit,
    commaKey: Boolean,
    onToggleCommaKey: (Boolean) -> Unit,
    periodKey: Boolean,
    onTogglePeriodKey: (Boolean) -> Unit,
    doubleSpacePeriod: Boolean,
    onToggleDoubleSpacePeriod: (Boolean) -> Unit,
    suggestionStrip: Boolean,
    onToggleSuggestionStrip: (Boolean) -> Unit,
    keySound: Boolean,
    onToggleKeySound: (Boolean) -> Unit,
    keyVibration: Boolean,
    onToggleKeyVibration: (Boolean) -> Unit,
    keyPopup: Boolean,
    onToggleKeyPopup: (Boolean) -> Unit,
    autoCorrection: Boolean,
    onToggleAutoCorrection: (Boolean) -> Unit,
    autoCapitalization: Boolean,
    onToggleAutoCapitalization: (Boolean) -> Unit,
    spellCheck: Boolean,
    onToggleSpellCheck: (Boolean) -> Unit,
    nextWordSuggestions: Boolean,
    onToggleNextWordSuggestions: (Boolean) -> Unit,
    glideTyping: Boolean,
    onToggleGlideTyping: (Boolean) -> Unit,
    glideTrail: Boolean,
    onToggleGlideTrail: (Boolean) -> Unit,
    glideDelete: Boolean,
    onToggleGlideDelete: (Boolean) -> Unit,
    glideCursor: Boolean,
    onToggleGlideCursor: (Boolean) -> Unit,
    voiceTyping: Boolean,
    onToggleVoiceTyping: (Boolean) -> Unit,
    clipboardRetention: String,
    onSelectClipboardRetention: (String) -> Unit
) {
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp, vertical = 10.dp)
    ) {
        Text(
            text = "Wiskey",
            color = WiskeyTextPrimary,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.5).sp
        )
        Text(
            text = "Keyboard & Preferences",
            color = WiskeyTextSecondary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Normal,
            modifier = Modifier.padding(bottom = 20.dp)
        )

        // Keyboard Activation Card
        WiskeyCard {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Keyboard Activation",
                    color = WiskeyTextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = when {
                        !isKeyEnabled -> "Disabled in system settings"
                        !isKeySelected -> "Enabled (Not default keyboard)"
                        else -> "Active default keyboard"
                    },
                    color = if (isKeySelected) WiskeyTextPrimary else WiskeyTextSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(WiskeySurface2)
                            .border(1.dp, WiskeyBorderSubtle, RoundedCornerShape(8.dp))
                            .clickable { onEnableKey() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Enable in Settings",
                            color = WiskeyTextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(WiskeyTextPrimary)
                            .clickable { onSelectKey() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Select Keyboard",
                            color = WiskeyBlack,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Physical Keyboard Shortcut Strip (7 Distinct Items)
        WiskeyCard {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Physical Keyboard",
                    color = WiskeyTextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    WiskeyModifierKey("Ctrl", isCtrlLatched, onToggleCtrl)
                    WiskeyModifierKey("Alt", isAltLatched, onToggleAlt)
                    WiskeyModifierKey("Win/Meta", isWinLatched, onToggleWin)
                    WiskeyModifierKey("Space", isSpaceLatched, onToggleSpace)
                    WiskeyModifierKey("Caps Lock", isCapsLatched, onToggleCaps)
                    WiskeyModifierKey(
                        if (customShortcut.isEmpty()) "Custom" else "Custom ($customShortcut)",
                        customShortcut.isNotEmpty(),
                        onOpenCustomDialog
                    )
                    WiskeyModifierKey("Reset", false, onResetModifiers)
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Themes & Appearance Card (Exactly 5 Named Choices)
        WiskeyCard {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "OLED Themes",
                    color = WiskeyTextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                val themes = listOf("Black", "Default Black", "White", "Black-White", "OLED Black")
                themes.forEach { theme ->
                    val isSelected = selectedTheme == theme
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSelected) WiskeySurface3 else Color.Transparent)
                            .clickable { onSelectTheme(theme) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = theme,
                            color = if (isSelected) WiskeyTextPrimary else WiskeyTextSecondary,
                            fontSize = 14.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                        )
                        if (isSelected) {
                            Text(
                                text = "Active",
                                color = WiskeyTextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Keyboard Color Studio (Character & Enter Key Colors)
        WiskeyCard {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Keyboard Color Studio",
                    color = WiskeyTextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(text = "Character Legend Color", color = WiskeyTextSecondary, fontSize = 13.sp)
                    Text(text = "Reset", color = WiskeyTextSecondary, fontSize = 12.sp, modifier = Modifier.clickable { onCharHsvChange(0f, 0f, 1f) })
                }
                Slider(
                    value = charVal,
                    onValueChange = { onCharHsvChange(charHue, charSat, it) },
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(thumbColor = WiskeyTextPrimary, activeTrackColor = WiskeyTextPrimary, inactiveTrackColor = WiskeySurface3)
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(text = "Enter Key Color", color = WiskeyTextSecondary, fontSize = 13.sp)
                    Text(text = "Reset", color = WiskeyTextSecondary, fontSize = 12.sp, modifier = Modifier.clickable { onEnterHsvChange(0f, 0f, 0.12f) })
                }
                Slider(
                    value = enterVal,
                    onValueChange = { onEnterHsvChange(enterHue, enterSat, it) },
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(thumbColor = WiskeyTextPrimary, activeTrackColor = WiskeyTextPrimary, inactiveTrackColor = WiskeySurface3)
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Preferences Card
        WiskeyCard {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Preferences",
                    color = WiskeyTextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                WiskeySwitchRow("Number row", numberRow, onToggleNumberRow)
                WiskeySwitchRow("Number row for passwords", numberRowPasswords, onToggleNumberRowPasswords)
                WiskeySwitchRow("Emoji key", emojiKey, onToggleEmojiKey)
                WiskeySwitchRow("Comma key", commaKey, onToggleCommaKey)
                WiskeySwitchRow("Full stop / Period key", periodKey, onTogglePeriodKey)
                WiskeySwitchRow("Double-space full stop", doubleSpacePeriod, onToggleDoubleSpacePeriod)
                WiskeySwitchRow("Suggestion strip", suggestionStrip, onToggleSuggestionStrip)
                WiskeySwitchRow("Key pop-up", keyPopup, onToggleKeyPopup)
                WiskeySwitchRow("Sound on keypress", keySound, onToggleKeySound)
                WiskeySwitchRow("Vibration on keypress", keyVibration, onToggleKeyVibration)
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Text Correction Card
        WiskeyCard {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Text Correction",
                    color = WiskeyTextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                WiskeySwitchRow("Auto-correction", autoCorrection, onToggleAutoCorrection)
                WiskeySwitchRow("Auto-capitalization", autoCapitalization, onToggleAutoCapitalization)
                WiskeySwitchRow("Spell check", spellCheck, onToggleSpellCheck)
                WiskeySwitchRow("Next-word suggestions", nextWordSuggestions, onToggleNextWordSuggestions)
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Glide Typing Card
        WiskeyCard {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Glide Typing",
                    color = WiskeyTextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                WiskeySwitchRow("Enable glide typing", glideTyping, onToggleGlideTyping)
                WiskeySwitchRow("Show glide trail", glideTrail, onToggleGlideTrail)
                WiskeySwitchRow("Enable glide delete", glideDelete, onToggleGlideDelete)
                WiskeySwitchRow("Enable glide cursor control", glideCursor, onToggleGlideCursor)
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Voice Typing Card
        WiskeyCard {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Voice Typing",
                    color = WiskeyTextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                WiskeySwitchRow("Use voice typing", voiceTyping, onToggleVoiceTyping)
                Text(
                    text = "Backend: Google Gemini Rambler",
                    color = WiskeyTextSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Clipboard Card
        WiskeyCard {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Clipboard",
                    color = WiskeyTextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "Retention duration", color = WiskeyTextPrimary, fontSize = 14.sp)
                    Text(text = clipboardRetention, color = WiskeyTextSecondary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // About & Legal Card
        WiskeyCard {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "About Wiskey",
                    color = WiskeyTextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
                Text(
                    text = "Wiskey v1.0",
                    color = WiskeyTextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Developer: MD Hamee Ali",
                    color = WiskeyTextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 2.dp)
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Upstream Keyboard Foundation: PixelBoard (Akshay Kadam)",
                    color = WiskeyTextSecondary,
                    fontSize = 12.sp
                )
                Text(
                    text = "Underlying Keyboard Base: Google Gboard (18.6.3-arm64-v8a)",
                    color = WiskeyTextTertiary,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(30.dp))
    }
}

@Composable
fun WiskeyModifierKey(
    label: String,
    isLatched: Boolean,
    onToggle: () -> Unit
) {
    Box(
        modifier = Modifier
            .height(38.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (isLatched) WiskeyTextPrimary else WiskeySurface2)
            .border(1.dp, if (isLatched) WiskeyTextPrimary else WiskeyBorderSubtle, RoundedCornerShape(8.dp))
            .clickable { onToggle() }
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (isLatched) WiskeyBlack else WiskeyTextSecondary,
            fontSize = 12.sp,
            fontWeight = if (isLatched) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
fun WiskeyCustomShortcutDialog(
    currentShortcut: String,
    onSelectShortcut: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val options = listOf("Esc", "Tab", "Ctrl+C", "Ctrl+V", "Cmd+Space", "F1", "F5", "F12", "Alt+Tab", "Clear")
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.85f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onDismiss() }
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(WiskeySurface1)
                .border(1.dp, WiskeyBorderStrong, RoundedCornerShape(20.dp))
                .padding(20.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {},
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Custom Key / Shortcut",
                color = WiskeyTextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(16.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                options.chunked(2).forEach { rowOptions ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowOptions.forEach { opt ->
                            val isSelected = (opt == currentShortcut) || (opt == "Clear" && currentShortcut.isEmpty())
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSelected) WiskeyTextPrimary else WiskeySurface2)
                                    .border(1.dp, if (isSelected) WiskeyTextPrimary else WiskeyBorderSubtle, RoundedCornerShape(10.dp))
                                    .clickable {
                                        onSelectShortcut(if (opt == "Clear") "" else opt)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = opt,
                                    color = if (isSelected) WiskeyBlack else WiskeyTextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = WiskeySurface3)
            ) {
                Text(text = "Close", color = WiskeyTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun WiskeyCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(WiskeySurface1)
            .border(1.dp, WiskeyBorderSubtle, RoundedCornerShape(12.dp)),
        content = content
    )
}

@Composable
fun WiskeySwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = WiskeyTextPrimary,
            fontSize = 14.sp
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = WiskeyBlack,
                checkedTrackColor = WiskeyTextPrimary,
                uncheckedThumbColor = WiskeyTextTertiary,
                uncheckedTrackColor = WiskeySurface2,
                uncheckedBorderColor = WiskeyBorderSubtle
            )
        )
    }
}
