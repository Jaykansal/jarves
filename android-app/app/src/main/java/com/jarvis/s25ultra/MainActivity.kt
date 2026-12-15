package com.jarvis.s25ultra

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.jarvis.s25ultra.model.JarvisState
import com.jarvis.s25ultra.system.JarvisAlwaysOnService
import com.jarvis.s25ultra.ui.BrainMemoryScreen
import com.jarvis.s25ultra.ui.JarvisViewModel
import com.jarvis.s25ultra.ui.SettingsScreen
import com.jarvis.s25ultra.ui.hud.AnimatedMessageCard
import com.jarvis.s25ultra.ui.hud.CyberMechaHudCanvas
import com.jarvis.s25ultra.ui.hud.HolographicWaveformBar
import com.jarvis.s25ultra.ui.hud.HudTelemetryBar
import com.jarvis.s25ultra.ui.hud.JarvisBootOverlay
import com.jarvis.s25ultra.ui.hud.QuickCommandStrip
import com.jarvis.s25ultra.ui.hud.VibrantSideGridsOverlay
import com.jarvis.s25ultra.ui.theme.JarvisColors
import com.jarvis.s25ultra.ui.theme.JarvisTheme

class MainActivity : ComponentActivity() {
    private val viewModel: JarvisViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleWakeIntent(intent)
        setContent {
            JarvisTheme {
                JarvisRootApp(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWakeIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        JarvisAlwaysOnService.pauseMicForForeground(this)
    }

    override fun onStop() {
        super.onStop()
        JarvisAlwaysOnService.resumeMicAfterForeground(this)
    }

    private fun handleWakeIntent(intent: Intent?) {
        if (intent == null) return
        val cmd = intent.getStringExtra(JarvisAlwaysOnService.EXTRA_INITIAL_COMMAND).orEmpty()
        val woke = intent.getBooleanExtra(JarvisAlwaysOnService.EXTRA_VOICE_WAKE, false)
        if (cmd.isNotBlank()) {
            viewModel.dismissBootOverlay()
            viewModel.sendMessage(cmd)
        } else if (woke) {
            viewModel.dismissBootOverlay()
            viewModel.greetJaySirAndListen()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun JarvisRootApp(viewModel: JarvisViewModel) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    var showSettings by remember { mutableStateOf(false) }
    var showBrainVault by remember { mutableStateOf(false) }
    var inputText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val imeVisible = WindowInsets.isImeVisible
    val avatarHeight by animateDpAsState(
        targetValue = if (imeVisible) 105.dp else 230.dp,
        label = "AvatarHeight"
    )

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.ensureBackgroundServiceIfPermitted()
    }

    val cameraPreviewLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            viewModel.attachBitmap(bitmap)
        }
    }

    val restoreMemoryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importMemoriesFromUri(uri)
        }
    }

    LaunchedEffect(Unit) {
        val base = mutableListOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.CALL_PHONE,
            Manifest.permission.CAMERA
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            base.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val needed = base.filter {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }
        if (needed.isNotEmpty()) {
            permLauncher.launch(needed.toTypedArray())
        } else {
            viewModel.ensureBackgroundServiceIfPermitted()
        }
    }

    LaunchedEffect(state.messages.size, imeVisible) {
        if (state.messages.isNotEmpty()) {
            listState.animateScrollToItem(state.messages.lastIndex)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF020612),
                        Color(0xFF060E24),
                        Color(0xFF02050E)
                    )
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        if (showBrainVault) {
            BrainMemoryScreen(
                brainState = state.brainState,
                memories = state.memories,
                timetable = state.timetable,
                offlineModel = state.offlineModel,
                onDownloadOfflineModel = { viewModel.startOfflineModelDownload() },
                onAddMemory = { k, v, cat -> viewModel.addManualMemory(k, v, cat) },
                onRestoreMemories = { restoreMemoryLauncher.launch(arrayOf("application/json", "*/*")) },
                onAddTimetableSlot = { h, m, title -> viewModel.addTimetableSlot(h, m, title) },
                onDeleteTimetableSlot = { id -> viewModel.deleteTimetableSlot(id) },
                onBack = { showBrainVault = false }
            )
        } else if (showSettings) {
            SettingsScreen(
                currentConfig = state.config,
                accessibilityActive = state.telemetry.accessibilityActive,
                ownerVoiceEnrolled = state.ownerVoiceEnrolled,
                isEnrollingVoice = state.isEnrollingVoice,
                wakePhraseEnrolled = state.wakePhraseEnrolled,
                isEnrollingWakePhrase = state.isEnrollingWakePhrase,
                offlineModel = state.offlineModel,
                onSwitchProvider = { viewModel.switchProviderDefaults(it) },
                onSave = { viewModel.saveConfig(it) },
                onDownloadOfflineModel = { viewModel.startOfflineModelDownload() },
                onEnrollWakePhrase = { viewModel.enrollWakePhrase() },
                onEnrollVoice = { viewModel.enrollOwnerVoice() },
                onClearVoice = { viewModel.clearOwnerVoice() },
                onOpenAppInfo = { viewModel.openDevicePanel("app_info") },
                onOpenAccessibility = { viewModel.openDevicePanel("accessibility") },
                onOpenDefaultAssistant = { viewModel.openDevicePanel("assistant") },
                onOpenOverlayPermission = { viewModel.openDevicePanel("overlay") },
                onOpenBatteryUnrestricted = { viewModel.openDevicePanel("battery_ignore") },
                onLaunchStandbyRobot = {
                    context.startActivity(Intent(context, LockScreenJarvisActivity::class.java))
                },
                onClearChat = { viewModel.clearChat() },
                onBack = { showSettings = false }
            )
        } else {
            VibrantSideGridsOverlay(
                enabled = state.config.vibrantSideGridsEnabled,
                audioLevel = state.audioLevel
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                HudTelemetryBar(
                    telemetry = state.telemetry,
                    provider = state.config.provider,
                    modelName = state.config.model,
                    onOpenBrain = { showBrainVault = true },
                    onOpenSettings = { showSettings = true }
                )

                // 2050 Holographic ENID Face + Core HUD (shrinks smoothly when keyboard opens)
                CyberMechaHudCanvas(
                    state = state.jarvisState,
                    audioLevel = state.audioLevel,
                    onCoreTap = { viewModel.toggleVoiceInput() },
                    compactMode = imeVisible,
                    sensorTiltX = state.sensorTiltX,
                    sensorTiltY = state.sensorTiltY,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(avatarHeight)
                )

                HolographicWaveformBar(
                    state = state.jarvisState,
                    audioLevel = state.audioLevel,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    val liveOn = state.config.continuousListening
                    Text(
                        text = if (liveOn) "● LIVE HANDS-FREE VOICE: ON" else "○ TAP FOR LIVE HANDS-FREE VOICE",
                        color = if (liveOn) JarvisColors.EmeraldSpeak else JarvisColors.ArcCyan,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (liveOn) Color(0x3310B981) else Color(0xFF0C162B))
                            .border(
                                1.dp,
                                if (liveOn) JarvisColors.EmeraldSpeak else JarvisColors.ArcCyan.copy(alpha = 0.4f),
                                RoundedCornerShape(14.dp)
                            )
                            .clickable { viewModel.toggleContinuousLiveVoice() }
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }

                AnimatedVisibility(
                    visible = state.liveTranscript.isNotBlank() || !state.statusBanner.isNullOrBlank(),
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    val banner = state.liveTranscript.ifBlank { state.statusBanner.orEmpty() }
                    Text(
                        text = ">> $banner",
                        color = JarvisColors.ArcCyan,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    items(state.messages, key = { it.id }) { msg ->
                        AnimatedMessageCard(
                            message = msg,
                            onSpeakMessage = { viewModel.speakMessage(it) }
                        )
                    }
                }

                if (!imeVisible) {
                    QuickCommandStrip(
                        onCommandSelected = { prompt -> viewModel.sendMessage(prompt) },
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                }

                if (state.pendingImageBase64 != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF0E1B30))
                            .border(1.dp, JarvisColors.ArcCyan.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "VISION FRAME READY FOR ANALYSIS",
                            color = JarvisColors.ArcCyan,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Remove image",
                            tint = JarvisColors.TextSecondary,
                            modifier = Modifier
                                .size(18.dp)
                                .clickable { viewModel.clearAttachedImage() }
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(28.dp))
                        .background(Color(0xDD081022))
                        .border(
                            1.dp,
                            Brush.horizontalGradient(
                                listOf(JarvisColors.ArcCyan.copy(alpha = 0.5f), JarvisColors.NeuralViolet.copy(alpha = 0.5f))
                            ),
                            RoundedCornerShape(28.dp)
                        )
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { cameraPreviewLauncher.launch(null) },
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF101C36))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CameraAlt,
                            contentDescription = "Attach Camera Vision",
                            tint = JarvisColors.ArcCyan
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        placeholder = {
                            Text(
                                "Talk to ENID or command S25 Ultra...",
                                color = JarvisColors.TextSecondary,
                                fontSize = 13.sp
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (inputText.isNotBlank() || state.pendingImageBase64 != null) {
                                    viewModel.sendMessage(inputText)
                                    inputText = ""
                                }
                            }
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent,
                            focusedTextColor = JarvisColors.TextPrimary,
                            unfocusedTextColor = JarvisColors.TextPrimary,
                            cursorColor = JarvisColors.ArcCyan,
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent
                        ),
                        modifier = Modifier.weight(1f)
                    )

                    Spacer(modifier = Modifier.width(6.dp))

                    val isListeningOrSpeaking =
                        state.jarvisState == JarvisState.LISTENING || state.jarvisState == JarvisState.SPEAKING

                    IconButton(
                        onClick = {
                            if (inputText.isNotBlank() || state.pendingImageBase64 != null) {
                                viewModel.sendMessage(inputText)
                                inputText = ""
                            } else {
                                viewModel.toggleVoiceInput()
                            }
                        },
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    colors = if (isListeningOrSpeaking) {
                                        listOf(JarvisColors.CrimsonAlert, Color(0xFFEC4899))
                                    } else {
                                        listOf(JarvisColors.ArcCyan, JarvisColors.NeuralViolet)
                                    }
                                )
                            )
                    ) {
                        Icon(
                            imageVector = when {
                                inputText.isNotBlank() || state.pendingImageBase64 != null -> Icons.AutoMirrored.Rounded.Send
                                isListeningOrSpeaking -> Icons.Rounded.Stop
                                else -> Icons.Rounded.Mic
                            },
                            contentDescription = "Send or Voice",
                            tint = Color.White
                        )
                    }
                }
            }
        }

        JarvisBootOverlay(
            visible = state.showBootOverlay,
            onBootComplete = { viewModel.dismissBootOverlay() }
        )
    }
}
