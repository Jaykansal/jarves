package com.jarvis.s25ultra.ui.hud

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.s25ultra.model.JarvisState
import com.jarvis.s25ultra.ui.theme.JarvisColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private data class EnidParticle(
    var angle: Float,
    var radiusNorm: Float,
    var speed: Float,
    var size: Float,
    var alpha: Float
)

private data class EnidShockwave(var progress: Float)

private const val ENID_PLASMA_SHADER = """
uniform float2 uResolution;
uniform float uTime;
uniform float uAudio;
uniform float3 uColor;

half4 main(float2 fragCoord) {
    float2 uv = (fragCoord - 0.5 * uResolution) / min(uResolution.x, uResolution.y);
    float dist = length(uv);
    float angle = atan(uv.y, uv.x);
    float wave = sin(dist * 14.0 - uTime * 2.6 + sin(angle * 4.0 + uTime));
    float glow = exp(-dist * (3.6 - uAudio * 1.1));
    float ring = exp(-abs(dist - (0.39 + uAudio * 0.04)) * 22.0);
    float scan = 0.93 + 0.07 * sin(fragCoord.y * 1.2 + uTime * 7.0);
    float intensity = (glow * 0.48 + ring * 0.36 + max(0.0, wave) * glow * 0.25) * scan;
    return half4(uColor * intensity, clamp(intensity * 0.80, 0.0, 0.88));
}
"""

@Composable
fun CyberMechaHudCanvas(
    state: JarvisState,
    audioLevel: Float,
    onCoreTap: () -> Unit,
    modifier: Modifier = Modifier,
    compactMode: Boolean = false,
    sensorTiltX: Float = 0f,
    sensorTiltY: Float = 0f
) {
    val targetColor = when (state) {
        JarvisState.IDLE -> JarvisColors.ArcCyan
        JarvisState.LISTENING -> JarvisColors.PlasmaBlue
        JarvisState.THINKING -> JarvisColors.NeuralViolet
        JarvisState.SPEAKING -> JarvisColors.EmeraldSpeak
        JarvisState.EXECUTING -> JarvisColors.AmberExec
        JarvisState.ERROR -> JarvisColors.CrimsonAlert
    }

    val coreColor by animateColorAsState(targetColor, tween(420), label = "EnidColor")
    val smoothedAudio by animateFloatAsState(
        targetValue = audioLevel.coerceIn(0f, 1f),
        animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
        label = "EnidAudio"
    )
    val speedMult by animateFloatAsState(
        targetValue = when (state) {
            JarvisState.IDLE -> 1.0f
            JarvisState.LISTENING -> 1.75f
            JarvisState.THINKING -> 2.9f
            JarvisState.SPEAKING -> 2.1f
            JarvisState.EXECUTING -> 2.5f
            JarvisState.ERROR -> 0.5f
        },
        animationSpec = tween(450),
        label = "EnidSpeed"
    )

    val particles = remember {
        List(95) { idx ->
            EnidParticle(
                angle = Random.nextFloat() * 360f,
                radiusNorm = 0.34f + Random.nextFloat() * 0.65f,
                speed = (0.28f + Random.nextFloat() * 0.9f) * if (idx % 2 == 0) 1f else -1f,
                size = 1.2f + Random.nextFloat() * 2.3f,
                alpha = 0.22f + Random.nextFloat() * 0.65f
            )
        }
    }
    val shockwaves = remember { mutableStateListOf<EnidShockwave>() }
    var time by remember { mutableFloatStateOf(0f) }
    var pointerOffsetNorm by remember { mutableStateOf(Offset.Zero) }

    val smoothLookX by animateFloatAsState((pointerOffsetNorm.x * 0.6f + sensorTiltX * 0.65f).coerceIn(-1f, 1f), spring(Spring.DampingRatioLowBouncy), label = "LookX")
    val smoothLookY by animateFloatAsState((pointerOffsetNorm.y * 0.6f + sensorTiltY * 0.65f).coerceIn(-1f, 1f), spring(Spring.DampingRatioLowBouncy), label = "LookY")

    LaunchedEffect(state) { shockwaves.add(EnidShockwave(0f)) }

    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last == 0L) last = now
                val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
                last = now
                time += dt

                val mult = speedMult + smoothedAudio * 1.2f
                for (p in particles) {
                    p.angle = (p.angle + p.speed * mult * dt * 22f) % 360f
                }
                val it = shockwaves.listIterator()
                while (it.hasNext()) {
                    val sw = it.next()
                    sw.progress += dt * 1.25f
                    if (sw.progress >= 1f) it.remove()
                }
            }
        }
    }

    val shader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(ENID_PLASMA_SHADER) }.getOrNull()
        } else null
    }

    Box(
        modifier = modifier.pointerInput(Unit) {
            detectTapGestures(onTap = { tapPos ->
                val nx = ((tapPos.x / size.width.toFloat()) - 0.5f) * 2f
                val ny = ((tapPos.y / size.height.toFloat()) - 0.5f) * 2f
                pointerOffsetNorm = Offset(nx.coerceIn(-1f, 1f), ny.coerceIn(-1f, 1f))
                shockwaves.add(EnidShockwave(0f))
                onCoreTap()
            })
        },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f - 10.dp.toPx())
            val baseR = size.minDimension * 0.43f

            // GPU Shader aura
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && shader != null) {
                shader.setFloatUniform("uResolution", size.width, size.height)
                shader.setFloatUniform("uTime", time * speedMult)
                shader.setFloatUniform("uAudio", smoothedAudio)
                shader.setFloatUniform("uColor", coreColor.red, coreColor.green, coreColor.blue)
                drawRect(brush = ShaderBrush(shader))
            }

            // Tap/State shockwaves
            for (sw in shockwaves) {
                drawCircle(
                    color = coreColor.copy(alpha = (1f - sw.progress) * 0.65f),
                    radius = baseR * (0.35f + sw.progress * 0.90f),
                    center = center,
                    style = Stroke(width = 2.4.dp.toPx() * (1f - sw.progress * 0.5f))
                )
            }

            // Delicate outer orbital halos
            drawArcRing(center, baseR * 0.98f, time * 18f * speedMult, coreColor, 6, 42f, 1.8.dp.toPx(), 0.62f)
            drawArcRing(center, baseR * 0.89f, -time * 28f * speedMult, coreColor, 3, 86f, 2.5.dp.toPx(), 0.78f)

            // Orbital particles
            for (p in particles) {
                val rad = p.angle * PI / 180.0
                val dist = baseR * p.radiusNorm * (1f + smoothedAudio * 0.1f)
                drawCircle(
                    color = coreColor.copy(alpha = p.alpha),
                    radius = p.size * (0.85f + smoothedAudio * 0.4f),
                    center = Offset(
                        center.x + (cos(rad) * dist).toFloat(),
                        center.y + (sin(rad) * dist).toFloat()
                    )
                )
            }

            // 64-band outer voice spectrum
            val bars = 64
            val amp = when (state) {
                JarvisState.IDLE -> 0.10f
                JarvisState.LISTENING, JarvisState.SPEAKING -> 0.30f + smoothedAudio * 0.70f
                JarvisState.THINKING, JarvisState.EXECUTING -> 0.42f
                JarvisState.ERROR -> 0.15f
            }
            for (i in 0 until bars) {
                val rad = (i * 360f / bars) * PI / 180.0
                val h = (sin(i * 0.6f + time * 7.5f) * 0.5f + cos(i * 1.1f - time * 5f) * 0.5f) * 0.5f + 0.5f
                val len = 2.5.dp.toPx() + h * 15.dp.toPx() * amp
                drawLine(
                    color = coreColor.copy(alpha = 0.28f + h * 0.52f),
                    start = Offset(center.x + (cos(rad) * baseR * 0.78f).toFloat(), center.y + (sin(rad) * baseR * 0.78f).toFloat()),
                    end = Offset(center.x + (cos(rad) * (baseR * 0.78f + len)).toFloat(), center.y + (sin(rad) * (baseR * 0.78f + len)).toFloat()),
                    strokeWidth = 1.8.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Sleek 2050 Real-Time Interactive Robot Visage (ENID)
            drawEnidHologramFace(
                center = center,
                scaleR = baseR * 0.66f,
                accent = coreColor,
                time = time,
                audio = smoothedAudio,
                state = state,
                lookNorm = Offset(smoothLookX, smoothLookY)
            )
        }

        if (!compactMode) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 208.dp)
            ) {
                val statusLabel = when (state) {
                    JarvisState.IDLE -> "E.N.I.D. // STANDBY"
                    JarvisState.LISTENING -> "E.N.I.D. // LISTENING"
                    JarvisState.THINKING -> "E.N.I.D. // THINKING"
                    JarvisState.SPEAKING -> "E.N.I.D. // SPEAKING"
                    JarvisState.EXECUTING -> "E.N.I.D. // EXECUTING"
                    JarvisState.ERROR -> "E.N.I.D. // ALERT"
                }
                Text(
                    text = statusLabel,
                    color = coreColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 2.sp
                )
            }
        }
    }
}

private fun DrawScope.drawArcRing(
    center: Offset,
    radius: Float,
    rotationDeg: Float,
    color: Color,
    segments: Int,
    sweepDeg: Float,
    strokePx: Float,
    alpha: Float
) {
    val gap = 360f / segments
    val tl = Offset(center.x - radius, center.y - radius)
    val sz = Size(radius * 2f, radius * 2f)
    for (i in 0 until segments) {
        drawArc(
            color = color.copy(alpha = alpha),
            startAngle = rotationDeg + i * gap,
            sweepAngle = sweepDeg,
            useCenter = false,
            topLeft = tl,
            size = sz,
            style = Stroke(width = strokePx, cap = StrokeCap.Round)
        )
    }
}

private fun DrawScope.drawEnidHologramFace(
    center: Offset,
    scaleR: Float,
    accent: Color,
    time: Float,
    audio: Float,
    state: JarvisState,
    lookNorm: Offset
) {
    val floatY = sin(time * 2.1f) * 3.dp.toPx()
    val cx = center.x + lookNorm.x * scaleR * 0.06f
    val cy = center.y + floatY + lookNorm.y * scaleR * 0.04f

    // Real-time robotic ear-fin servo transmitters that flare dynamically with speech/audio
    val finFlare = audio * scaleR * 0.14f
    for (dir in listOf(-1f, 1f)) {
        val earBaseX = cx + dir * scaleR * 0.52f
        val earTipX = cx + dir * (scaleR * 0.84f + finFlare)
        val earPath = Path().apply {
            moveTo(earBaseX, cy - scaleR * 0.22f)
            lineTo(earTipX, cy - scaleR * 0.44f - finFlare * 0.4f)
            lineTo(earTipX - dir * scaleR * 0.08f, cy + scaleR * 0.10f)
            lineTo(earBaseX, cy + scaleR * 0.16f)
            close()
        }
        drawPath(earPath, color = accent.copy(alpha = 0.22f))
        drawPath(earPath, color = accent.copy(alpha = 0.88f), style = Stroke(width = 1.7.dp.toPx()))
    }

    // Flowing holographic hair/aura waves framing both sides of the face
    for (dir in listOf(-1f, 1f)) {
        val sway = sin(time * 2.4f + dir) * scaleR * 0.04f
        val hairOuter = Path().apply {
            moveTo(cx, cy - scaleR * 0.96f)
            cubicTo(
                cx + dir * scaleR * 0.72f, cy - scaleR * 0.95f,
                cx + dir * scaleR * 0.92f + sway, cy - scaleR * 0.15f,
                cx + dir * scaleR * 0.74f + sway, cy + scaleR * 0.62f
            )
            cubicTo(
                cx + dir * scaleR * 0.60f, cy + scaleR * 0.35f,
                cx + dir * scaleR * 0.62f, cy - scaleR * 0.25f,
                cx + dir * scaleR * 0.50f, cy - scaleR * 0.55f
            )
        }
        drawPath(
            path = hairOuter,
            color = accent.copy(alpha = 0.42f),
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        )

        val hairInner = Path().apply {
            moveTo(cx + dir * scaleR * 0.15f, cy - scaleR * 0.88f)
            cubicTo(
                cx + dir * scaleR * 0.65f, cy - scaleR * 0.78f,
                cx + dir * scaleR * 0.82f - sway, cy - scaleR * 0.05f,
                cx + dir * scaleR * 0.64f - sway, cy + scaleR * 0.48f
            )
        }
        drawPath(
            path = hairInner,
            color = JarvisColors.NeuralViolet.copy(alpha = 0.35f),
            style = Stroke(width = 1.4.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f)))
        )
    }

    // Smooth, sculpted feminine oval face silhouette using cubic Beziers
    val facePath = Path().apply {
        moveTo(cx, cy - scaleR * 0.78f) // crown forehead
        cubicTo(
            cx + scaleR * 0.44f, cy - scaleR * 0.78f,
            cx + scaleR * 0.54f, cy - scaleR * 0.30f,
            cx + scaleR * 0.47f, cy + scaleR * 0.08f
        )
        cubicTo(
            cx + scaleR * 0.42f, cy + scaleR * 0.40f,
            cx + scaleR * 0.18f, cy + scaleR * 0.62f,
            cx, cy + scaleR * 0.65f
        )
        cubicTo(
            cx - scaleR * 0.18f, cy + scaleR * 0.62f,
            cx - scaleR * 0.42f, cy + scaleR * 0.40f,
            cx - scaleR * 0.47f, cy + scaleR * 0.08f
        )
        cubicTo(
            cx - scaleR * 0.54f, cy - scaleR * 0.30f,
            cx - scaleR * 0.44f, cy - scaleR * 0.78f,
            cx, cy - scaleR * 0.78f
        )
        close()
    }

    drawPath(
        path = facePath,
        brush = Brush.verticalGradient(
            colors = listOf(
                accent.copy(alpha = 0.20f),
                Color(0xDC081226),
                accent.copy(alpha = 0.14f)
            )
        )
    )
    drawPath(
        path = facePath,
        color = accent.copy(alpha = 0.90f),
        style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
    )

    // Delicate cybernetic forehead tiara / neural jewel + cheekbones
    drawCircle(color = Color.White.copy(alpha = 0.9f), radius = 2.6.dp.toPx(), center = Offset(cx, cy - scaleR * 0.52f))
    drawCircle(color = accent.copy(alpha = 0.4f), radius = 7.dp.toPx(), center = Offset(cx, cy - scaleR * 0.52f))

    for (dir in listOf(-1f, 1f)) {
        val cheekCenter = Offset(cx + dir * scaleR * 0.28f, cy + scaleR * 0.14f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x38FF6EC7), Color.Transparent),
                center = cheekCenter,
                radius = scaleR * 0.16f
            ),
            radius = scaleR * 0.16f,
            center = cheekCenter
        )
        val cheekContour = Path().apply {
            moveTo(cx + dir * scaleR * 0.45f, cy + scaleR * 0.04f)
            quadraticTo(cx + dir * scaleR * 0.32f, cy + scaleR * 0.24f, cx + dir * scaleR * 0.18f, cy + scaleR * 0.34f)
        }
        drawPath(cheekContour, color = accent.copy(alpha = 0.38f), style = Stroke(width = 1.2.dp.toPx()))
    }

    // Natural periodic eye blink every ~3.6 seconds
    val blinkCycle = time % 3.6f
    val eyeOpen = if (blinkCycle > 3.42f) {
        val t = (blinkCycle - 3.42f) / 0.18f
        kotlin.math.abs(cos(t * PI)).toFloat().coerceIn(0.12f, 1f)
    } else 1f

    // Expressive almond eyes with real-time pupil tracking, glowing iris & arched brows
    val lookX = (sin(time * 0.9f) * 0.35f + lookNorm.x * 0.65f) * scaleR * 0.045f
    val lookY = lookNorm.y * scaleR * 0.025f
    for (dir in listOf(-1f, 1f)) {
        val ex = cx + dir * scaleR * 0.21f
        val ey = cy - scaleR * 0.10f
        val ew = scaleR * 0.15f
        val eh = scaleR * 0.085f * eyeOpen

        // Graceful arched eyebrow
        val brow = Path().apply {
            moveTo(ex - dir * ew * 0.95f, ey - scaleR * 0.12f)
            quadraticTo(ex, ey - scaleR * 0.17f, ex + dir * ew * 1.05f, ey - scaleR * 0.10f)
        }
        drawPath(brow, color = accent.copy(alpha = 0.82f), style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round))

        // Almond eye contour
        val eyePath = Path().apply {
            moveTo(ex - ew, ey)
            quadraticTo(ex, ey - eh * 1.45f, ex + ew, ey)
            quadraticTo(ex, ey + eh * 1.15f, ex - ew, ey)
            close()
        }
        drawPath(eyePath, color = Color(0xFF040A17))
        drawPath(eyePath, color = accent.copy(alpha = 0.92f), style = Stroke(width = 1.7.dp.toPx()))

        if (eyeOpen > 0.28f) {
            val irisCenter = Offset(ex + lookX, ey + lookY)
            val irisR = scaleR * 0.056f * eyeOpen
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White, accent, accent.copy(alpha = 0.2f)),
                    center = irisCenter,
                    radius = irisR * 1.3f
                ),
                radius = irisR * 1.1f,
                center = irisCenter
            )
            drawCircle(color = Color(0xFF020612), radius = irisR * 0.42f, center = irisCenter)
            drawCircle(color = Color.White, radius = irisR * 0.18f, center = Offset(irisCenter.x - irisR * 0.25f, irisCenter.y - irisR * 0.25f))
        }
    }

    // Subtle holographic nasal bridge highlight + real-time thinking scanline
    drawLine(
        color = accent.copy(alpha = 0.35f),
        start = Offset(cx, cy - scaleR * 0.05f),
        end = Offset(cx, cy + scaleR * 0.16f),
        strokeWidth = 1.3.dp.toPx(),
        cap = StrokeCap.Round
    )
    if (state == JarvisState.THINKING || state == JarvisState.EXECUTING) {
        val scanOffset = sin(time * 6f) * scaleR * 0.48f
        drawLine(
            color = Color.White.copy(alpha = 0.72f),
            start = Offset(cx - scaleR * 0.42f, cy + scanOffset),
            end = Offset(cx + scaleR * 0.42f, cy + scanOffset),
            strokeWidth = 1.4.dp.toPx()
        )
    }

    // Smooth reactive lips (gentle smile at rest, naturally opens & pulses when speaking)
    val mouthY = cy + scaleR * 0.36f
    val mouthW = scaleR * 0.16f
    val speakOpen = if (state == JarvisState.SPEAKING || state == JarvisState.LISTENING) {
        (audio * scaleR * 0.085f).coerceIn(1.5.dp.toPx(), scaleR * 0.09f)
    } else 0f

    val upperLip = Path().apply {
        moveTo(cx - mouthW, mouthY)
        quadraticTo(cx - mouthW * 0.4f, mouthY - 2.5.dp.toPx(), cx, mouthY - 1.dp.toPx())
        quadraticTo(cx + mouthW * 0.4f, mouthY - 2.5.dp.toPx(), cx + mouthW, mouthY)
    }
    val lowerLip = Path().apply {
        moveTo(cx - mouthW, mouthY)
        quadraticTo(cx, mouthY + 4.dp.toPx() + speakOpen * 1.4f, cx + mouthW, mouthY)
    }
    if (speakOpen > 1.dp.toPx()) {
        val innerMouth = Path().apply {
            moveTo(cx - mouthW * 0.78f, mouthY)
            quadraticTo(cx, mouthY + speakOpen * 1.25f, cx + mouthW * 0.78f, mouthY)
            quadraticTo(cx, mouthY - speakOpen * 0.25f, cx - mouthW * 0.78f, mouthY)
            close()
        }
        drawPath(innerMouth, color = accent.copy(alpha = 0.55f))
    }
    drawPath(upperLip, color = Color.White.copy(alpha = 0.85f), style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round))
    drawPath(lowerLip, color = accent.copy(alpha = 0.90f), style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round))

    // Articulated robotic neck & luminous servo collar core below chin
    val collarY = cy + scaleR * 0.86f
    drawLine(accent.copy(alpha = 0.45f), Offset(cx - scaleR * 0.14f, cy + scaleR * 0.62f), Offset(cx - scaleR * 0.18f, collarY), 1.6.dp.toPx())
    drawLine(accent.copy(alpha = 0.45f), Offset(cx + scaleR * 0.14f, cy + scaleR * 0.62f), Offset(cx + scaleR * 0.18f, collarY), 1.6.dp.toPx())
    val shoulderArc = Path().apply {
        moveTo(cx - scaleR * 0.76f, collarY + scaleR * 0.16f)
        quadraticTo(cx, collarY - scaleR * 0.06f, cx + scaleR * 0.76f, collarY + scaleR * 0.16f)
    }
    drawPath(shoulderArc, color = accent.copy(alpha = 0.6f), style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round))

    val coreCenter = Offset(cx, collarY + scaleR * 0.06f)
    val coreR = scaleR * 0.13f * (1f + audio * 0.22f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color.White, accent, Color.Transparent),
            center = coreCenter,
            radius = coreR * 1.7f
        ),
        radius = coreR * 1.7f,
        center = coreCenter
    )
    drawArcRing(coreCenter, coreR, time * 75f, Color.White, 3, 72f, 1.5.dp.toPx(), 0.88f)
}
