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

private data class MechaParticle(
    var angle: Float,
    var radiusNorm: Float,
    var speed: Float,
    var size: Float,
    var alpha: Float
)

private data class MechaShockwave(var progress: Float)

private const val MECHA_PLASMA_SHADER = """
uniform float2 uResolution;
uniform float uTime;
uniform float uAudio;
uniform float3 uColor;

half4 main(float2 fragCoord) {
    float2 uv = (fragCoord - 0.5 * uResolution) / min(uResolution.x, uResolution.y);
    float dist = length(uv);
    float angle = atan(uv.y, uv.x);
    float wave = sin(dist * 16.0 - uTime * 3.0 + sin(angle * 5.0 + uTime));
    float glow = exp(-dist * (3.8 - uAudio * 1.2));
    float ring = exp(-abs(dist - (0.36 + uAudio * 0.04)) * 24.0);
    float scan = 0.92 + 0.08 * sin(fragCoord.y * 1.4 + uTime * 9.0);
    float intensity = (glow * 0.52 + ring * 0.42 + max(0.0, wave) * glow * 0.3) * scan;
    return half4(uColor * intensity, clamp(intensity * 0.85, 0.0, 0.92));
}
"""

@Composable
fun CyberMechaHudCanvas(
    state: JarvisState,
    audioLevel: Float,
    onCoreTap: () -> Unit,
    modifier: Modifier = Modifier,
    compactMode: Boolean = false
) {
    val targetColor = when (state) {
        JarvisState.IDLE -> JarvisColors.ArcCyan
        JarvisState.LISTENING -> JarvisColors.PlasmaBlue
        JarvisState.THINKING -> JarvisColors.NeuralViolet
        JarvisState.SPEAKING -> JarvisColors.EmeraldSpeak
        JarvisState.EXECUTING -> JarvisColors.AmberExec
        JarvisState.ERROR -> JarvisColors.CrimsonAlert
    }

    val coreColor by animateColorAsState(targetColor, tween(420), label = "MechaColor")
    val smoothedAudio by animateFloatAsState(
        targetValue = audioLevel.coerceIn(0f, 1f),
        animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
        label = "MechaAudio"
    )
    val speedMult by animateFloatAsState(
        targetValue = when (state) {
            JarvisState.IDLE -> 1.0f
            JarvisState.LISTENING -> 1.9f
            JarvisState.THINKING -> 3.3f
            JarvisState.SPEAKING -> 2.3f
            JarvisState.EXECUTING -> 2.8f
            JarvisState.ERROR -> 0.5f
        },
        animationSpec = tween(450),
        label = "MechaSpeed"
    )

    val particles = remember {
        List(120) { idx ->
            MechaParticle(
                angle = Random.nextFloat() * 360f,
                radiusNorm = 0.28f + Random.nextFloat() * 0.7f,
                speed = (0.3f + Random.nextFloat() * 1.1f) * if (idx % 2 == 0) 1f else -1f,
                size = 1.3f + Random.nextFloat() * 2.8f,
                alpha = 0.25f + Random.nextFloat() * 0.7f
            )
        }
    }
    val shockwaves = remember { mutableStateListOf<MechaShockwave>() }
    var time by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(state) { shockwaves.add(MechaShockwave(0f)) }

    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last == 0L) last = now
                val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
                last = now
                time += dt

                val mult = speedMult + smoothedAudio * 1.4f
                for (p in particles) {
                    p.angle = (p.angle + p.speed * mult * dt * 26f) % 360f
                }
                val it = shockwaves.listIterator()
                while (it.hasNext()) {
                    val sw = it.next()
                    sw.progress += dt * 1.3f
                    if (sw.progress >= 1f) it.remove()
                }
            }
        }
    }

    val shader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(MECHA_PLASMA_SHADER) }.getOrNull()
        } else null
    }

    Box(
        modifier = modifier.pointerInput(Unit) {
            detectTapGestures(onTap = {
                shockwaves.add(MechaShockwave(0f))
                onCoreTap()
            })
        },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f - 8.dp.toPx())
            val baseR = size.minDimension * 0.43f

            // GPU Shader plasma backdrop
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && shader != null) {
                shader.setFloatUniform("uResolution", size.width, size.height)
                shader.setFloatUniform("uTime", time * speedMult)
                shader.setFloatUniform("uAudio", smoothedAudio)
                shader.setFloatUniform("uColor", coreColor.red, coreColor.green, coreColor.blue)
                drawRect(brush = ShaderBrush(shader))
            }

            // Shockwaves
            for (sw in shockwaves) {
                drawCircle(
                    color = coreColor.copy(alpha = (1f - sw.progress) * 0.7f),
                    radius = baseR * (0.28f + sw.progress * 0.95f),
                    center = center,
                    style = Stroke(width = 2.6.dp.toPx() * (1f - sw.progress * 0.5f))
                )
            }

            // Outer 3D gyroscope rings
            drawGyroRing(center, baseR * 0.96f, time * 22f * speedMult, coreColor, 6, 36f, 2.2.dp.toPx(), 0.72f)
            drawGyroRing(center, baseR * 0.84f, -time * 36f * speedMult, coreColor, 4, 58f, 3.2.dp.toPx(), 0.85f)

            // Orbital particles
            for (p in particles) {
                val rad = p.angle * PI / 180.0
                val dist = baseR * p.radiusNorm * (1f + smoothedAudio * 0.12f)
                drawCircle(
                    color = coreColor.copy(alpha = p.alpha),
                    radius = p.size * (0.9f + smoothedAudio * 0.45f),
                    center = Offset(
                        center.x + (cos(rad) * dist).toFloat(),
                        center.y + (sin(rad) * dist).toFloat()
                    )
                )
            }

            // 64-band outer radial spectrum
            val bars = 64
            val amp = when (state) {
                JarvisState.IDLE -> 0.12f
                JarvisState.LISTENING, JarvisState.SPEAKING -> 0.3f + smoothedAudio * 0.7f
                JarvisState.THINKING, JarvisState.EXECUTING -> 0.45f
                JarvisState.ERROR -> 0.18f
            }
            for (i in 0 until bars) {
                val rad = (i * 360f / bars) * PI / 180.0
                val h = (sin(i * 0.6f + time * 8f) * 0.5f + cos(i * 1.1f - time * 5f) * 0.5f) * 0.5f + 0.5f
                val len = 3.dp.toPx() + h * 18.dp.toPx() * amp
                drawLine(
                    color = coreColor.copy(alpha = 0.3f + h * 0.55f),
                    start = Offset(center.x + (cos(rad) * baseR * 0.72f).toFloat(), center.y + (sin(rad) * baseR * 0.72f).toFloat()),
                    end = Offset(center.x + (cos(rad) * (baseR * 0.72f + len)).toFloat(), center.y + (sin(rad) * (baseR * 0.72f + len)).toFloat()),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // 2050 Articulated Cyber-Mecha Armored Helmet + Chest Reactor
            drawCyberMechaSuit(
                center = center,
                scaleR = baseR * 0.62f,
                accent = coreColor,
                time = time,
                audio = smoothedAudio,
                state = state
            )
        }

        if (!compactMode) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 205.dp)
            ) {
                Text(
                    text = state.label,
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

private fun DrawScope.drawGyroRing(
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

private fun DrawScope.drawCyberMechaSuit(
    center: Offset,
    scaleR: Float,
    accent: Color,
    time: Float,
    audio: Float,
    state: JarvisState
) {
    val hoverY = sin(time * 2.6f) * 3.5.dp.toPx()
    val cx = center.x
    val cy = center.y + hoverY
    val jawDrop = if (state == JarvisState.SPEAKING || state == JarvisState.LISTENING) audio * 7.dp.toPx() else 0f

    // Outer holographic armor silhouette
    val headPath = Path().apply {
        moveTo(cx, cy - scaleR * 0.92f) // crown apex
        lineTo(cx + scaleR * 0.48f, cy - scaleR * 0.72f)
        lineTo(cx + scaleR * 0.66f, cy - scaleR * 0.22f)
        lineTo(cx + scaleR * 0.56f, cy + scaleR * 0.28f)
        lineTo(cx + scaleR * 0.26f, cy + scaleR * 0.60f + jawDrop)
        lineTo(cx, cy + scaleR * 0.68f + jawDrop)
        lineTo(cx - scaleR * 0.26f, cy + scaleR * 0.60f + jawDrop)
        lineTo(cx - scaleR * 0.56f, cy + scaleR * 0.28f)
        lineTo(cx - scaleR * 0.66f, cy - scaleR * 0.22f)
        lineTo(cx - scaleR * 0.48f, cy - scaleR * 0.72f)
        close()
    }

    drawPath(
        path = headPath,
        brush = Brush.verticalGradient(
            colors = listOf(
                accent.copy(alpha = 0.28f),
                Color(0xDD081224),
                accent.copy(alpha = 0.18f)
            )
        )
    )
    drawPath(
        path = headPath,
        color = accent.copy(alpha = 0.92f),
        style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
    )

    // Forehead neural crest plate
    val crestPath = Path().apply {
        moveTo(cx, cy - scaleR * 0.88f)
        lineTo(cx + scaleR * 0.20f, cy - scaleR * 0.34f)
        lineTo(cx, cy - scaleR * 0.18f)
        lineTo(cx - scaleR * 0.20f, cy - scaleR * 0.34f)
        close()
    }
    drawPath(crestPath, color = accent.copy(alpha = 0.24f))
    drawPath(crestPath, color = accent.copy(alpha = 0.8f), style = Stroke(width = 1.6.dp.toPx()))

    // Cheek armor ribs
    for (dir in listOf(-1f, 1f)) {
        val cheek = Path().apply {
            moveTo(cx + dir * scaleR * 0.60f, cy - scaleR * 0.14f)
            lineTo(cx + dir * scaleR * 0.28f, cy + scaleR * 0.08f)
            lineTo(cx + dir * scaleR * 0.24f, cy + scaleR * 0.44f + jawDrop * 0.5f)
        }
        drawPath(cheek, color = accent.copy(alpha = 0.65f), style = Stroke(width = 1.5.dp.toPx()))
    }

    // Twin Glowing Optical Cyber-Eyes
    val eyeGlowAlpha = 0.78f + 0.22f * sin(time * 5f)
    for (dir in listOf(-1f, 1f)) {
        val eyePath = Path().apply {
            moveTo(cx + dir * scaleR * 0.14f, cy - scaleR * 0.10f)
            lineTo(cx + dir * scaleR * 0.48f, cy - scaleR * 0.20f)
            lineTo(cx + dir * scaleR * 0.42f, cy - scaleR * 0.04f)
            lineTo(cx + dir * scaleR * 0.16f, cy - scaleR * 0.01f)
            close()
        }
        drawPath(eyePath, color = Color.White.copy(alpha = eyeGlowAlpha))
        drawPath(eyePath, color = accent, style = Stroke(width = 2.dp.toPx()))
    }

    // Articulated Vocalizer Grille (pulses with voice audio)
    val grilleY = cy + scaleR * 0.36f + jawDrop * 0.65f
    val mouthBars = 7
    val barSpacing = scaleR * 0.075f
    for (i in -3..3) {
        val bx = cx + i * barSpacing
        val distFactor = 1f - (kotlin.math.abs(i) / 4f)
        val bh = (3.dp.toPx() + audio * 12.dp.toPx() * distFactor) * (0.7f + 0.3f * sin(time * 12f + i))
        drawLine(
            color = accent.copy(alpha = 0.85f),
            start = Offset(bx, grilleY - bh / 2f),
            end = Offset(bx, grilleY + bh / 2f),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round
        )
    }

    // Shoulder Collar & Chest Tri-Core Reactor below helmet
    val collarY = cy + scaleR * 0.86f
    val collarPath = Path().apply {
        moveTo(cx - scaleR * 0.85f, collarY + scaleR * 0.18f)
        lineTo(cx - scaleR * 0.34f, collarY - scaleR * 0.08f)
        lineTo(cx + scaleR * 0.34f, collarY - scaleR * 0.08f)
        lineTo(cx + scaleR * 0.85f, collarY + scaleR * 0.18f)
    }
    drawPath(
        collarPath,
        color = accent.copy(alpha = 0.55f),
        style = Stroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 8f)))
    )

    val coreCenter = Offset(cx, collarY + scaleR * 0.12f)
    val coreR = scaleR * 0.19f * (1f + audio * 0.2f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color.White, accent, Color.Transparent),
            center = coreCenter,
            radius = coreR * 1.6f
        ),
        radius = coreR * 1.6f,
        center = coreCenter
    )
    drawGyroRing(coreCenter, coreR, time * 95f, Color.White, 3, 72f, 1.8.dp.toPx(), 0.9f)
}
