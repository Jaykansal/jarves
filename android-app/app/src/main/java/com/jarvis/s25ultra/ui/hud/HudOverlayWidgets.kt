package com.jarvis.s25ultra.ui.hud

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.s25ultra.model.AiProvider
import com.jarvis.s25ultra.model.ChatMessage
import com.jarvis.s25ultra.model.DeviceTelemetry
import com.jarvis.s25ultra.model.JarvisState
import com.jarvis.s25ultra.model.MessageRole
import com.jarvis.s25ultra.ui.theme.JarvisColors
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun HudTelemetryBar(
    telemetry: DeviceTelemetry,
    provider: AiProvider,
    modelName: String,
    onOpenBrain: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pulseTransition = rememberInfiniteTransition(label = "HudPulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "PulseAlpha"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.horizontalGradient(
                    colors = listOf(Color(0xDD0A1428), Color(0xDD111632), Color(0xDD0A1428))
                )
            )
            .border(1.dp, Brush.horizontalGradient(listOf(JarvisColors.ArcCyan.copy(alpha = 0.55f), JarvisColors.NeuralViolet.copy(alpha = 0.55f))), RoundedCornerShape(20.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(JarvisColors.ArcCyan.copy(alpha = pulseAlpha))
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "E.N.I.D. // S25 ULTRA",
                    color = JarvisColors.TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (provider == AiProvider.INDEPENDENT) "NEURAL CORE • AUTONOMOUS" else "NEURAL CORE • LINKED",
                    color = JarvisColors.ArcCyan,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.width(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = if (telemetry.isCharging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd,
                contentDescription = "Battery",
                tint = if (telemetry.batteryPercent > 20) JarvisColors.EmeraldSpeak else JarvisColors.CrimsonAlert,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(2.dp))
            Text(
                text = "${telemetry.batteryPercent}%",
                color = JarvisColors.TextPrimary,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
            Spacer(modifier = Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF131E36))
                    .border(1.dp, JarvisColors.NeuralViolet.copy(alpha = 0.6f), CircleShape)
                    .clickable { onOpenBrain() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Psychology,
                    contentDescription = "Personal Brain Vault",
                    tint = JarvisColors.NeuralViolet,
                    modifier = Modifier.size(19.dp)
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF131E36))
                    .border(1.dp, JarvisColors.ArcCyan.copy(alpha = 0.6f), CircleShape)
                    .clickable { onOpenSettings() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = "Settings",
                    tint = JarvisColors.ArcCyan,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

@Composable
fun AnimatedMessageCard(
    message: ChatMessage,
    onSpeakMessage: (String) -> Unit
) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(message.id) { visible = true }

    val accent = when (message.role) {
        MessageRole.USER -> JarvisColors.PlasmaBlue
        MessageRole.JARVIS -> JarvisColors.ArcCyan
        MessageRole.TOOL -> JarvisColors.AmberExec
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(240)) + slideInVertically(
            animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
            initialOffsetY = { it / 3 }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalArrangement = if (message.role == MessageRole.USER) Arrangement.End else Arrangement.Start
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth(if (message.role == MessageRole.TOOL) 0.96f else 0.88f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                accent.copy(alpha = 0.18f),
                                Color(0xE0070D1D)
                            )
                        )
                    )
                    .border(1.dp, accent.copy(alpha = 0.52f), RoundedCornerShape(18.dp))
                    .padding(horizontal = 14.dp, vertical = 11.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = when (message.role) {
                                MessageRole.USER -> Icons.Rounded.GraphicEq
                                MessageRole.JARVIS -> Icons.Rounded.AutoAwesome
                                MessageRole.TOOL -> Icons.Rounded.Build
                            },
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = when (message.role) {
                                MessageRole.USER -> "JAY"
                                MessageRole.JARVIS -> "E.N.I.D."
                                MessageRole.TOOL -> "SYSTEM ACTION"
                            },
                            color = accent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 1.4.sp
                        )
                    }

                    if (message.role == MessageRole.JARVIS && message.text.isNotBlank()) {
                        Icon(
                            imageVector = Icons.Rounded.VolumeUp,
                            contentDescription = "Speak",
                            tint = JarvisColors.TextSecondary,
                            modifier = Modifier
                                .size(16.dp)
                                .clickable { onSpeakMessage(message.text) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(5.dp))
                Text(
                    text = message.text,
                    color = JarvisColors.TextPrimary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
            }
        }
    }
}

@Composable
fun QuickCommandStrip(
    onCommandSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val commands = remember {
        listOf(
            "Timetable" to "Mera timetable dikhao",
            "Flashlight ON" to "Turn on my flashlight",
            "Device Status" to "Check my S25 Ultra battery, storage and time",
            "Open Camera" to "Open the camera app",
            "5m Timer" to "Set a timer for 5 minutes",
            "Screenshot" to "Take a screenshot",
            "Live News" to "Search the web for today's top tech news"
        )
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        commands.forEach { (label, prompt) ->
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xBB0D182D))
                    .border(1.dp, JarvisColors.ArcCyan.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                    .clickable { onCommandSelected(prompt) }
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Text(
                    text = label,
                    color = JarvisColors.ArcCyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

@Composable
fun HolographicWaveformBar(
    state: JarvisState,
    audioLevel: Float,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "WavePhase")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 6.28318f,
        animationSpec = infiniteRepeatable(tween(1400), RepeatMode.Restart),
        label = "Phase"
    )
    val accent = when (state) {
        JarvisState.IDLE -> JarvisColors.ArcCyan
        JarvisState.LISTENING -> JarvisColors.PlasmaBlue
        JarvisState.THINKING -> JarvisColors.NeuralViolet
        JarvisState.SPEAKING -> JarvisColors.EmeraldSpeak
        JarvisState.EXECUTING -> JarvisColors.AmberExec
        JarvisState.ERROR -> JarvisColors.CrimsonAlert
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(22.dp)
    ) {
        val barCount = 36
        val spacing = size.width / barCount
        val midY = size.height / 2f
        val energy = when (state) {
            JarvisState.IDLE -> 0.18f
            JarvisState.LISTENING, JarvisState.SPEAKING -> (0.35f + audioLevel * 0.65f).coerceIn(0.2f, 1f)
            JarvisState.THINKING, JarvisState.EXECUTING -> 0.72f
            JarvisState.ERROR -> 0.3f
        }
        for (i in 0 until barCount) {
            val wave = (sin(phase * 2f + i * 0.45f) * 0.5f + cos(phase * 1.5f - i * 0.3f) * 0.5f) * 0.5f + 0.5f
            val h = (3.dp.toPx() + wave * size.height * 0.85f * energy) / 2f
            val x = spacing * i + spacing / 2f
            drawLine(
                color = accent.copy(alpha = 0.45f + wave * 0.5f),
                start = Offset(x, midY - h),
                end = Offset(x, midY + h),
                strokeWidth = 2.4.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}
