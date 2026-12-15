package com.jarvis.s25ultra.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Assistant
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.s25ultra.data.OfflineModelState
import com.jarvis.s25ultra.data.OfflineModelStatus
import com.jarvis.s25ultra.model.AiConfig
import com.jarvis.s25ultra.model.AiProvider
import com.jarvis.s25ultra.ui.theme.JarvisColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    currentConfig: AiConfig,
    accessibilityActive: Boolean,
    ownerVoiceEnrolled: Boolean,
    isEnrollingVoice: Boolean,
    wakePhraseEnrolled: Boolean,
    isEnrollingWakePhrase: Boolean,
    offlineModel: OfflineModelStatus,
    onSwitchProvider: (AiProvider) -> AiConfig,
    onSave: (AiConfig) -> Unit,
    onDownloadOfflineModel: () -> Unit,
    onEnrollWakePhrase: () -> Unit,
    onEnrollVoice: () -> Unit,
    onClearVoice: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onOpenAccessibility: () -> Unit,
    onOpenDefaultAssistant: () -> Unit,
    onOpenOverlayPermission: () -> Unit,
    onOpenBatteryUnrestricted: () -> Unit,
    onLaunchStandbyRobot: () -> Unit,
    onClearChat: () -> Unit,
    onBack: () -> Unit
) {
    var draft by remember(currentConfig) { mutableStateOf(currentConfig) }
    var showKey by remember { mutableStateOf(false) }
    var showCloudOptions by remember { mutableStateOf(currentConfig.provider != AiProvider.INDEPENDENT) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = JarvisColors.ArcCyan,
        unfocusedBorderColor = JarvisColors.PanelBorder,
        focusedTextColor = JarvisColors.TextPrimary,
        unfocusedTextColor = JarvisColors.TextPrimary,
        focusedLabelColor = JarvisColors.ArcCyan,
        unfocusedLabelColor = JarvisColors.TextSecondary,
        cursorColor = JarvisColors.ArcCyan
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(JarvisColors.VoidBlack)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = JarvisColors.ArcCyan
                )
            }
            Text(
                text = "E.N.I.D. CONTROL CENTER",
                color = JarvisColors.ArcCyan,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.4.sp
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // ENID Autonomous Offline Neural Core Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(JarvisColors.PanelDark)
                .border(1.dp, JarvisColors.ArcCyan.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                .padding(14.dp)
        ) {
            Text(
                text = "ENID AUTONOMOUS BRAIN",
                color = JarvisColors.EmeraldSpeak,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = offlineModel.detail,
                color = JarvisColors.TextPrimary,
                fontSize = 12.sp
            )
            if (offlineModel.state == OfflineModelState.DOWNLOADING) {
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { offlineModel.progressPercent / 100f },
                    color = JarvisColors.ArcCyan,
                    trackColor = Color(0xFF1E293B),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            if (offlineModel.state == OfflineModelState.READY) {
                Text(
                    text = "✓ DEEP NEURAL BRAIN PERMANENTLY INTEGRATED",
                    color = JarvisColors.EmeraldSpeak,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            } else if (offlineModel.state != OfflineModelState.DOWNLOADING) {
                Button(
                    onClick = onDownloadOfflineModel,
                    colors = ButtonDefaults.buttonColors(containerColor = JarvisColors.NeuralViolet, contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("INSTALL DEEP OFFLINE BRAIN (1.5 GB)", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Natural Girl Voice Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(JarvisColors.PanelDark)
                .border(1.dp, JarvisColors.PanelBorder, RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Natural Girl Voice", color = JarvisColors.TextPrimary, fontWeight = FontWeight.Medium)
                    Text("Realistic female Hindi & English vocal synthesis", color = JarvisColors.TextSecondary, fontSize = 12.sp)
                }
                Switch(
                    checked = draft.femaleVoiceEnabled,
                    onCheckedChange = {
                        draft = draft.copy(
                            femaleVoiceEnabled = it,
                            voicePitch = if (it) 1.08f else 0.92f,
                            voiceSpeed = if (it) 0.99f else 1.00f
                        )
                    },
                    colors = SwitchDefaults.colors(checkedThumbColor = JarvisColors.VoidBlack, checkedTrackColor = JarvisColors.ArcCyan)
                )
            }
            if (draft.femaleVoiceEnabled) {
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        Triple("Real Girl", 1.08f, 0.99f),
                        Triple("Soft Sweet", 1.15f, 0.98f),
                        Triple("Warm Calm", 1.02f, 0.96f)
                    ).forEach { (label, p, s) ->
                        val active = kotlin.math.abs(draft.voicePitch - p) < 0.025f
                        Text(
                            text = label,
                            color = if (active) JarvisColors.VoidBlack else JarvisColors.ArcCyan,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) JarvisColors.ArcCyan else Color(0xFF0E172A))
                                .border(1.dp, JarvisColors.ArcCyan.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                                .clickable { draft = draft.copy(voicePitch = p, voiceSpeed = s) }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Voice Pitch: ${"%.2f".format(draft.voicePitch)}x  •  Pace: ${"%.2f".format(draft.voiceSpeed)}x",
                    color = JarvisColors.ArcCyan,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
                Slider(
                    value = draft.voicePitch,
                    onValueChange = { draft = draft.copy(voicePitch = it) },
                    valueRange = 0.92f..1.35f,
                    colors = SliderDefaults.colors(thumbColor = JarvisColors.ArcCyan, activeTrackColor = JarvisColors.ArcCyan)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(JarvisColors.PanelDark)
                .border(1.dp, JarvisColors.PanelBorder, RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Auto-Speak Answers", color = JarvisColors.TextPrimary, fontWeight = FontWeight.Medium)
                Text("ENID speaks her replies aloud automatically", color = JarvisColors.TextSecondary, fontSize = 12.sp)
            }
            Switch(
                checked = draft.autoSpeak,
                onCheckedChange = { draft = draft.copy(autoSpeak = it) },
                colors = SwitchDefaults.colors(checkedThumbColor = JarvisColors.VoidBlack, checkedTrackColor = JarvisColors.ArcCyan)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "VOICE LANGUAGE (HINDI / HINGLISH / ENGLISH)",
            color = JarvisColors.TextSecondary,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 1.1.sp
        )
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "en-IN" to "Auto Hinglish + EN",
                "hi-IN" to "Hindi (हिंदी)",
                "en-US" to "English (US)"
            ).forEach { (tag, label) ->
                val selected = draft.speechLocale == tag
                Text(
                    text = label,
                    color = if (selected) JarvisColors.VoidBlack else JarvisColors.ArcCyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) JarvisColors.ArcCyan else Color(0xFF0E172A))
                        .border(1.dp, JarvisColors.ArcCyan.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .clickable { draft = draft.copy(speechLocale = tag) }
                        .padding(horizontal = 10.dp, vertical = 7.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(JarvisColors.PanelDark)
                .border(1.dp, JarvisColors.PanelBorder, RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Background Wake ('Hi Enid')", color = JarvisColors.TextPrimary, fontWeight = FontWeight.Medium)
                Text("Runs in background even over other apps or screen locked", color = JarvisColors.TextSecondary, fontSize = 12.sp)
            }
            Switch(
                checked = draft.alwaysOnWakeWord,
                onCheckedChange = { draft = draft.copy(alwaysOnWakeWord = it) },
                colors = SwitchDefaults.colors(checkedThumbColor = JarvisColors.VoidBlack, checkedTrackColor = JarvisColors.ArcCyan)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(JarvisColors.PanelDark)
                .border(1.dp, JarvisColors.PanelBorder, RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Hands-Free Conversation Loop", color = JarvisColors.TextPrimary, fontWeight = FontWeight.Medium)
                Text("Re-open microphone after ENID finishes speaking", color = JarvisColors.TextSecondary, fontSize = 12.sp)
            }
            Switch(
                checked = draft.continuousListening,
                onCheckedChange = { draft = draft.copy(continuousListening = it) },
                colors = SwitchDefaults.colors(checkedThumbColor = JarvisColors.VoidBlack, checkedTrackColor = JarvisColors.ArcCyan)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(JarvisColors.PanelDark)
                .border(1.dp, JarvisColors.PanelBorder, RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Vibrant Multi-Color Side Grids", color = JarvisColors.TextPrimary, fontWeight = FontWeight.Medium)
                Text("Neon spectrum grids along both S25 Ultra curved edges", color = JarvisColors.TextSecondary, fontSize = 12.sp)
            }
            Switch(
                checked = draft.vibrantSideGridsEnabled,
                onCheckedChange = { draft = draft.copy(vibrantSideGridsEnabled = it) },
                colors = SwitchDefaults.colors(checkedThumbColor = JarvisColors.VoidBlack, checkedTrackColor = JarvisColors.ArcCyan)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(JarvisColors.PanelDark)
                .border(1.dp, JarvisColors.PanelBorder, RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Off-Screen E.N.I.D. Hologram Animation", color = JarvisColors.TextPrimary, fontWeight = FontWeight.Medium)
                Text("Shows E.N.I.D. OLED animation automatically when screen locks/off", color = JarvisColors.TextSecondary, fontSize = 12.sp)
            }
            Switch(
                checked = draft.lockScreenStandbyAnim,
                onCheckedChange = { draft = draft.copy(lockScreenStandbyAnim = it) },
                colors = SwitchDefaults.colors(checkedThumbColor = JarvisColors.VoidBlack, checkedTrackColor = JarvisColors.ArcCyan)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(JarvisColors.PanelDark)
                .border(1.dp, JarvisColors.PanelBorder, RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Jay Voice Calibration", color = JarvisColors.TextPrimary, fontWeight = FontWeight.Medium)
                Text(
                    if (ownerVoiceEnrolled) "Voice signature calibrated for Jay"
                    else "Enroll your voice signature below",
                    color = JarvisColors.TextSecondary,
                    fontSize = 12.sp
                )
            }
            Switch(
                checked = draft.ownerVoiceLockEnabled,
                onCheckedChange = { draft = draft.copy(ownerVoiceLockEnabled = it) },
                colors = SwitchDefaults.colors(checkedThumbColor = JarvisColors.VoidBlack, checkedTrackColor = JarvisColors.ArcCyan)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
            onClick = onEnrollWakePhrase,
            enabled = !isEnrollingWakePhrase,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, tint = JarvisColors.EmeraldSpeak)
            Spacer(modifier = Modifier.padding(4.dp))
            Text(
                text = when {
                    isEnrollingWakePhrase -> "Say 'Hi Enid' now..."
                    wakePhraseEnrolled -> "✓ 'Hi Enid' Screen-Off Wake Calibrated (Re-Calibrate)"
                    else -> "Calibrate 'Hi Enid' Screen-Off Wake (Recommended)"
                },
                color = if (wakePhraseEnrolled) JarvisColors.EmeraldSpeak else JarvisColors.ArcCyan,
                fontSize = 12.sp
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = onEnrollVoice,
                enabled = !isEnrollingVoice,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, tint = JarvisColors.ArcCyan)
                Spacer(modifier = Modifier.padding(3.dp))
                Text(
                    text = if (isEnrollingVoice) "Listening..." else if (ownerVoiceEnrolled) "Re-Enroll Voice" else "Enroll Jay Voice",
                    color = JarvisColors.ArcCyan,
                    fontSize = 12.sp
                )
            }
            if (ownerVoiceEnrolled) {
                OutlinedButton(onClick = onClearVoice) {
                    Text("Reset", color = JarvisColors.CrimsonAlert, fontSize = 12.sp)
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Button(
            onClick = {
                onSave(draft)
                onBack()
            },
            colors = ButtonDefaults.buttonColors(containerColor = JarvisColors.ArcCyan, contentColor = JarvisColors.VoidBlack),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("SAVE & APPLY SETTINGS", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
        }

        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = "GALAXY S25 ULTRA SYSTEM INTEGRATION",
            color = JarvisColors.TextSecondary,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 1.2.sp
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "If Android says 'Restricted setting' for Accessibility: tap Step 1 (App Info) -> tap top-right 3 dots (⋮) -> 'Allow restricted settings' -> then tap Step 2.",
            color = JarvisColors.AmberExec,
            fontSize = 11.sp,
            lineHeight = 15.sp
        )
        Spacer(modifier = Modifier.height(8.dp))

        OutlinedButton(
            onClick = onOpenAppInfo,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.Security, contentDescription = null, tint = JarvisColors.AmberExec)
            Spacer(modifier = Modifier.padding(4.dp))
            Text("1. Unlock Restricted Setting (App Info)", color = JarvisColors.AmberExec)
        }

        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
            onClick = onOpenAccessibility,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.AccessibilityNew, contentDescription = null, tint = JarvisColors.ArcCyan)
            Spacer(modifier = Modifier.padding(4.dp))
            Text(
                text = if (accessibilityActive) "2. ENID Device Control: ACTIVE" else "2. Enable ENID Accessibility Control",
                color = if (accessibilityActive) JarvisColors.EmeraldSpeak else JarvisColors.ArcCyan
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
            onClick = onOpenDefaultAssistant,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.Assistant, contentDescription = null, tint = JarvisColors.PlasmaBlue)
            Spacer(modifier = Modifier.padding(4.dp))
            Text("Set ENID as Default Digital Assistant", color = JarvisColors.PlasmaBlue)
        }

        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
            onClick = onOpenOverlayPermission,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.Layers, contentDescription = null, tint = JarvisColors.NeuralViolet)
            Spacer(modifier = Modifier.padding(4.dp))
            Text("Enable Side Grids Over Other Apps", color = JarvisColors.NeuralViolet)
        }

        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
            onClick = onOpenBatteryUnrestricted,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.BatteryChargingFull, contentDescription = null, tint = JarvisColors.EmeraldSpeak)
            Spacer(modifier = Modifier.padding(4.dp))
            Text("Set Battery Unrestricted (Background Wake)", color = JarvisColors.EmeraldSpeak)
        }

        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
            onClick = onLaunchStandbyRobot,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.Lock, contentDescription = null, tint = JarvisColors.ArcCyan)
            Spacer(modifier = Modifier.padding(4.dp))
            Text("Preview Lock-Screen Standby HUD", color = JarvisColors.ArcCyan)
        }

        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
            onClick = onClearChat,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = JarvisColors.CrimsonAlert)
            Spacer(modifier = Modifier.padding(4.dp))
            Text("Clear Conversation Log", color = JarvisColors.CrimsonAlert)
        }

        Spacer(modifier = Modifier.height(14.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF0B1222))
                .clickable { showCloudOptions = !showCloudOptions }
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Advanced Neural Core Routing (Optional)",
                color = JarvisColors.TextSecondary,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace
            )
            Icon(
                imageVector = if (showCloudOptions) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = JarvisColors.TextSecondary
            )
        }

        if (showCloudOptions) {
            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AiProvider.entries.forEach { provider ->
                    val selected = draft.provider == provider
                    Text(
                        text = provider.displayName,
                        color = if (selected) JarvisColors.VoidBlack else JarvisColors.ArcCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) JarvisColors.ArcCyan else Color(0xFF0E172A))
                            .border(1.dp, JarvisColors.ArcCyan.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                            .clickable {
                                draft = onSwitchProvider(provider).copy(
                                    customPersona = draft.customPersona,
                                    autoSpeak = draft.autoSpeak,
                                    continuousListening = draft.continuousListening
                                )
                            }
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }
            }
            if (draft.provider != AiProvider.INDEPENDENT) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = draft.apiKey,
                    onValueChange = { draft = draft.copy(apiKey = it) },
                    label = { Text("Endpoint Key") },
                    singleLine = true,
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showKey = !showKey }) {
                            Icon(
                                imageVector = if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = "Toggle key",
                                tint = JarvisColors.ArcCyan
                            )
                        }
                    },
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = draft.model,
                    onValueChange = { draft = draft.copy(model = it) },
                    label = { Text("Model ID") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = draft.baseUrl,
                    onValueChange = { draft = draft.copy(baseUrl = it) },
                    label = { Text("Endpoint Base URL") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}
