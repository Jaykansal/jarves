package com.jarvis.s25ultra.ui.hud

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.s25ultra.ui.theme.JarvisColors
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun JarvisBootOverlay(
    visible: Boolean,
    onBootComplete: () -> Unit
) {
    val progress = remember { Animatable(0f) }
    var stageIndex by remember { mutableIntStateOf(0) }

    val stages = remember {
        listOf(
            "INITIALIZING NEURAL CORE KERNEL...",
            "LINKING GALAXY S25 ULTRA TELEMETRY...",
            "COMPILING AGSL PLASMA SHADERS...",
            "MOUNTING VOICE & TOOL MATRICES...",
            "J.A.R.V.I.S. ONLINE // SYSTEMS READY."
        )
    }

    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 2100, easing = FastOutSlowInEasing)
        )
        delay(280)
        onBootComplete()
    }

    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        for (i in stages.indices) {
            stageIndex = i
            delay(420)
        }
    }

    AnimatedVisibility(
        visible = visible,
        exit = fadeOut(tween(420)) + scaleOut(targetScale = 1.15f, animationSpec = tween(420))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(JarvisColors.VoidBlack),
            contentAlignment = Alignment.Center
        ) {
            val p = progress.value
            Canvas(modifier = Modifier.size(280.dp)) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val r = size.minDimension * 0.42f

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            JarvisColors.ArcCyan.copy(alpha = 0.24f * p),
                            Color.Transparent
                        ),
                        center = center,
                        radius = r * 1.4f
                    ),
                    radius = r * 1.4f,
                    center = center
                )

                // Sweeping outer calibration arc
                drawArc(
                    color = JarvisColors.ArcCyan,
                    startAngle = -90f + p * 360f,
                    sweepAngle = p * 300f,
                    useCenter = false,
                    topLeft = Offset(center.x - r, center.y - r),
                    size = Size(r * 2f, r * 2f),
                    style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                )

                // Counter-rotating inner ring
                val r2 = r * 0.72f
                drawArc(
                    color = JarvisColors.PlasmaBlue.copy(alpha = 0.85f),
                    startAngle = 180f - p * 540f,
                    sweepAngle = 210f,
                    useCenter = false,
                    topLeft = Offset(center.x - r2, center.y - r2),
                    size = Size(r2 * 2f, r2 * 2f),
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                )

                // Radar nodes
                for (i in 0 until 12) {
                    val deg = i * 30f + p * 180f
                    val rad = deg * PI / 180.0
                    val active = (i / 12f) <= p
                    val pt = Offset(
                        center.x + (cos(rad) * r * 0.86f).toFloat(),
                        center.y + (sin(rad) * r * 0.86f).toFloat()
                    )
                    drawCircle(
                        color = if (active) JarvisColors.ArcCyan else JarvisColors.ArcCyan.copy(alpha = 0.18f),
                        radius = if (active) 3.5.dp.toPx() else 2.dp.toPx(),
                        center = pt
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(top = 290.dp, start = 24.dp, end = 24.dp)
            ) {
                Text(
                    text = "J.A.R.V.I.S // S25 ULTRA HUD",
                    color = JarvisColors.ArcCyan,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 3.sp
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "${(p * 100).toInt()}%  •  ${stages[stageIndex]}",
                    color = JarvisColors.TextSecondary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.sp
                )
            }
        }
    }
}
