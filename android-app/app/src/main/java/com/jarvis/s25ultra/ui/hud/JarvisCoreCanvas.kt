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
import androidx.compose.ui.graphics.drawscope.rotate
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

private data class HudParticle(
    var angle: Float,
    var radiusNorm: Float,
    var speed: Float,
    var size: Float,
    var alpha: Float,
    var layer: Int
)

private data class Shockwave(
    var progress: Float,
    val maxRadiusScale: Float
)

private const val PLASMA_AGSL_SHADER = """
uniform float2 uResolution;
uniform float uTime;
uniform float uAudio;
uniform float3 uColor;

half4 main(float2 fragCoord) {
    float2 uv = (fragCoord - 0.5 * uResolution) / min(uResolution.x, uResolution.y);
    float dist = length(uv);
    float angle = atan(uv.y, uv.x);

    float wave1 = sin(dist * 18.0 - uTime * 3.2 + sin(angle * 4.0 + uTime));
    float wave2 = cos(dist * 12.0 + uTime * 2.1 - cos(angle * 6.0 - uTime * 1.4));
    float plasma = (wave1 + wave2) * 0.5;

    float coreGlow = exp(-dist * (4.2 - uAudio * 1.4));
    float ringGlow = exp(-abs(dist - (0.31 + uAudio * 0.05)) * 28.0);
    float scanline = 0.92 + 0.08 * sin(fragCoord.y * 1.5 + uTime * 8.0);

    float intensity = (coreGlow * 0.55 + ringGlow * 0.45 + max(0.0, plasma) * coreGlow * 0.35) * scanline;
    float3 col = uColor * intensity;
    return half4(col, clamp(intensity * 0.85, 0.0, 0.9));
}
"""

@Composable
fun JarvisCoreCanvas(
    state: JarvisState,
    audioLevel: Float,
    onCoreTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val targetColor = when (state) {
        JarvisState.IDLE -> JarvisColors.ArcCyan
        JarvisState.LISTENING -> JarvisColors.PlasmaBlue
        JarvisState.THINKING -> JarvisColors.NeuralViolet
        JarvisState.SPEAKING -> JarvisColors.EmeraldSpeak
        JarvisState.EXECUTING -> JarvisColors.AmberExec
        JarvisState.ERROR -> JarvisColors.CrimsonAlert
    }

    val coreColor by animateColorAsState(
        targetValue = targetColor,
        animationSpec = tween(durationMillis = 450),
        label = "CoreColor"
    )

    val smoothedAudio by animateFloatAsState(
        targetValue = audioLevel.coerceIn(0f, 1f),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "AudioLevel"
    )

    val speedMultiplier by animateFloatAsState(
        targetValue = when (state) {
            JarvisState.IDLE -> 1.0f
            JarvisState.LISTENING -> 1.85f
            JarvisState.THINKING -> 3.4f
            JarvisState.SPEAKING -> 2.1f
            JarvisState.EXECUTING -> 2.8f
            JarvisState.ERROR -> 0.5f
        },
        animationSpec = tween(500),
        label = "SpeedMultiplier"
    )

    val particles = remember {
        List(140) { idx ->
            HudParticle(
                angle = Random.nextFloat() * 360f,
                radiusNorm = 0.24f + Random.nextFloat() * 0.68f,
                speed = (0.35f + Random.nextFloat() * 1.15f) * if (idx % 2 == 0) 1f else -1f,
                size = 1.4f + Random.nextFloat() * 3.2f,
                alpha = 0.25f + Random.nextFloat() * 0.75f,
                layer = idx % 3
            )
        }
    }

    val shockwaves = remember { mutableStateListOf<Shockwave>() }
    var elapsedSeconds by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(state) {
        shockwaves.add(Shockwave(progress = 0f, maxRadiusScale = 0.96f))
    }

    LaunchedEffect(Unit) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos == 0L) lastNanos = frameNanos
                val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                lastNanos = frameNanos
                elapsedSeconds += dt

                val mult = speedMultiplier + smoothedAudio * 1.5f
                for (p in particles) {
                    p.angle = (p.angle + p.speed * mult * dt * 28f) % 360f
                }

                val iter = shockwaves.listIterator()
                while (iter.hasNext()) {
                    val sw = iter.next()
                    sw.progress += dt * 1.35f
                    if (sw.progress >= 1f) {
                        iter.remove()
                    }
                }
            }
        }
    }

    val runtimeShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(PLASMA_AGSL_SHADER) }.getOrNull()
        } else {
            null
        }
    }

    Box(
        modifier = modifier.pointerInput(Unit) {
            detectTapGestures(
                onTap = {
                    shockwaves.add(Shockwave(progress = 0f, maxRadiusScale = 1.0f))
                    onCoreTap()
                }
            )
        },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val minDim = size.minDimension
            val baseR = minDim * 0.44f

            // 1. Background holographic grid + subtle corner targeting brackets + laser scanline
            drawHudGridAndBrackets(center, size, coreColor, elapsedSeconds)

            // 1b. Hexagonal neural shield lattice + orbiting satellite telemetry nodes
            drawHexLatticeAndSatellites(center, baseR, coreColor, elapsedSeconds, speedMultiplier, smoothedAudio)

            // 2. GPU AGSL Shader Plasma (Android 13+ / S25 Ultra) or Radial Gradient fallback
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && runtimeShader != null) {
                runtimeShader.setFloatUniform("uResolution", size.width, size.height)
                runtimeShader.setFloatUniform("uTime", elapsedSeconds * speedMultiplier)
                runtimeShader.setFloatUniform("uAudio", smoothedAudio)
                runtimeShader.setFloatUniform("uColor", coreColor.red, coreColor.green, coreColor.blue)
                drawRect(brush = ShaderBrush(runtimeShader))
            } else {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            coreColor.copy(alpha = 0.28f + smoothedAudio * 0.22f),
                            coreColor.copy(alpha = 0.08f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = baseR * 1.25f
                    ),
                    radius = baseR * 1.25f,
                    center = center
                )
            }

            // 3. Expanding shockwave rings on state change or tap
            for (sw in shockwaves) {
                val r = baseR * (0.22f + sw.progress * sw.maxRadiusScale)
                val alpha = (1f - sw.progress).coerceIn(0f, 1f) * 0.7f
                drawCircle(
                    color = coreColor.copy(alpha = alpha),
                    radius = r,
                    center = center,
                    style = Stroke(width = 3.dp.toPx() * (1f - sw.progress * 0.6f))
                )
            }

            // 4. Radar sweep wedge
            val radarAngle = (elapsedSeconds * 55f * speedMultiplier) % 360f
            drawArc(
                brush = Brush.sweepGradient(
                    0.0f to Color.Transparent,
                    0.75f to Color.Transparent,
                    0.96f to coreColor.copy(alpha = 0.16f),
                    1.0f to coreColor.copy(alpha = 0.35f),
                    center = center
                ),
                startAngle = radarAngle,
                sweepAngle = 70f,
                useCenter = true,
                topLeft = Offset(center.x - baseR * 0.94f, center.y - baseR * 0.94f),
                size = Size(baseR * 1.88f, baseR * 1.88f)
            )

            // 5. Outer telemetry protractor tick ring
            drawProtractorTicks(center, baseR * 0.95f, coreColor, elapsedSeconds * 8f)

            // 6. Multiple counter-rotating segmented Arc Reactor rings
            drawSegmentedReactorRing(
                center = center,
                radius = baseR * 0.84f,
                rotationDeg = elapsedSeconds * 24f * speedMultiplier,
                color = coreColor,
                segments = 6,
                sweepDeg = 38f,
                strokePx = 2.6.dp.toPx(),
                alpha = 0.72f
            )

            drawSegmentedReactorRing(
                center = center,
                radius = baseR * 0.71f,
                rotationDeg = -elapsedSeconds * 38f * speedMultiplier,
                color = coreColor,
                segments = 4,
                sweepDeg = 62f,
                strokePx = 4.dp.toPx(),
                alpha = 0.85f
            )

            // Dashed orbital track
            rotate(degrees = elapsedSeconds * 16f, pivot = center) {
                drawCircle(
                    color = coreColor.copy(alpha = 0.4f),
                    radius = baseR * 0.59f,
                    center = center,
                    style = Stroke(
                        width = 1.6.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 18f), 0f)
                    )
                )
            }

            // 7. 64-band radial spectrum analyzer
            drawRadialSpectrum(
                center = center,
                baseRadius = baseR * 0.44f,
                color = coreColor,
                time = elapsedSeconds,
                audio = smoothedAudio,
                state = state
            )

            // 8. Orbital particle swarm
            for (p in particles) {
                val rad = (p.angle * PI / 180.0)
                val pulse = 1f + smoothedAudio * 0.14f * (p.layer + 1) * 0.4f
                val dist = baseR * p.radiusNorm * pulse
                val px = center.x + (cos(rad) * dist).toFloat()
                val py = center.y + (sin(rad) * dist).toFloat()
                drawCircle(
                    color = coreColor.copy(alpha = p.alpha * (0.65f + smoothedAudio * 0.35f)),
                    radius = p.size * (0.85f + smoothedAudio * 0.5f),
                    center = Offset(px, py)
                )
            }

            // 9. Energy lightning arcs when THINKING or EXECUTING
            if (state == JarvisState.THINKING || state == JarvisState.EXECUTING || smoothedAudio > 0.45f) {
                drawEnergyArcs(center, baseR * 0.25f, baseR * 0.72f, coreColor, elapsedSeconds)
            }

            // 10. Inner pulsing Arc Reactor core
            val corePulse = 1f + sin(elapsedSeconds * 4.5f) * 0.05f + smoothedAudio * 0.22f
            val innerR = baseR * 0.24f * corePulse
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.95f),
                        coreColor.copy(alpha = 0.9f),
                        coreColor.copy(alpha = 0.2f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = innerR * 1.5f
                ),
                radius = innerR * 1.5f,
                center = center
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.9f),
                radius = innerR * 0.55f,
                center = center,
                style = Stroke(width = 2.dp.toPx())
            )
            drawSegmentedReactorRing(
                center = center,
                radius = innerR * 1.1f,
                rotationDeg = elapsedSeconds * 70f * speedMultiplier,
                color = Color.White,
                segments = 3,
                sweepDeg = 75f,
                strokePx = 2.2.dp.toPx(),
                alpha = 0.9f
            )
        }

        // Crisp center status readout
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(top = 190.dp)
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

private fun DrawScope.drawHudGridAndBrackets(
    center: Offset,
    size: Size,
    color: Color,
    time: Float
) {
    val step = 42.dp.toPx()
    val gridColor = color.copy(alpha = 0.055f)
    var x = center.x % step
    while (x < size.width) {
        drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
        x += step
    }
    var y = center.y % step
    while (y < size.height) {
        drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
        y += step
    }

    val pad = 16.dp.toPx()
    val len = 24.dp.toPx()
    val bracketAlpha = 0.45f + 0.2f * sin(time * 2.5f)
    val bColor = color.copy(alpha = bracketAlpha)
    val stroke = 2.dp.toPx()

    // Top-left
    drawLine(bColor, Offset(pad, pad), Offset(pad + len, pad), stroke)
    drawLine(bColor, Offset(pad, pad), Offset(pad, pad + len), stroke)
    // Top-right
    drawLine(bColor, Offset(size.width - pad, pad), Offset(size.width - pad - len, pad), stroke)
    drawLine(bColor, Offset(size.width - pad, pad), Offset(size.width - pad, pad + len), stroke)
    // Bottom-left
    drawLine(bColor, Offset(pad, size.height - pad), Offset(pad + len, size.height - pad), stroke)
    drawLine(bColor, Offset(pad, size.height - pad), Offset(pad, size.height - pad - len), stroke)
    // Bottom-right
    drawLine(bColor, Offset(size.width - pad, size.height - pad), Offset(size.width - pad - len, size.height - pad), stroke)
    drawLine(bColor, Offset(size.width - pad, size.height - pad), Offset(size.width - pad, size.height - pad - len), stroke)

    // Sweeping vertical holographic scanbeam
    val scanY = ((time * 110f) % (size.height + 160f)) - 80f
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.Transparent,
                color.copy(alpha = 0.08f),
                color.copy(alpha = 0.22f),
                Color.Transparent
            ),
            startY = scanY - 40f,
            endY = scanY + 40f
        ),
        topLeft = Offset(0f, scanY - 40f),
        size = Size(size.width, 80f)
    )
}

private fun DrawScope.drawHexLatticeAndSatellites(
    center: Offset,
    baseR: Float,
    color: Color,
    time: Float,
    speed: Float,
    audio: Float
) {
    // Rotating hexagonal holographic shield
    val hexR = baseR * (0.98f + audio * 0.06f)
    val hexPath = Path()
    val rotOffset = time * 14f * speed
    for (i in 0..5) {
        val deg = i * 60f + rotOffset
        val rad = deg * PI / 180.0
        val pt = Offset(
            center.x + (cos(rad) * hexR).toFloat(),
            center.y + (sin(rad) * hexR).toFloat()
        )
        if (i == 0) hexPath.moveTo(pt.x, pt.y) else hexPath.lineTo(pt.x, pt.y)
    }
    hexPath.close()
    drawPath(
        path = hexPath,
        color = color.copy(alpha = 0.20f + audio * 0.15f),
        style = Stroke(width = 1.3.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f))
    )

    // 4 Orbiting satellite nodes with neural tether lines
    val satOrbitR = baseR * 0.90f
    val satPoints = List(4) { idx ->
        val deg = idx * 90f - time * 26f * speed
        val rad = deg * PI / 180.0
        Offset(
            center.x + (cos(rad) * satOrbitR).toFloat(),
            center.y + (sin(rad) * satOrbitR).toFloat()
        )
    }
    for (i in satPoints.indices) {
        val p = satPoints[i]
        val next = satPoints[(i + 1) % satPoints.size]
        drawLine(color.copy(alpha = 0.14f), p, next, strokeWidth = 1f)
        drawCircle(color.copy(alpha = 0.25f), radius = 8.dp.toPx(), center = p)
        drawCircle(color.copy(alpha = 0.9f), radius = 3.2.dp.toPx(), center = p)
    }
}

private fun DrawScope.drawProtractorTicks(
    center: Offset,
    radius: Float,
    color: Color,
    rotationDeg: Float
) {
    val ticks = 72
    for (i in 0 until ticks) {
        val deg = i * (360f / ticks) + rotationDeg
        val rad = deg * PI / 180.0
        val isMajor = i % 6 == 0
        val len = if (isMajor) 10.dp.toPx() else 4.dp.toPx()
        val alpha = if (isMajor) 0.7f else 0.28f
        val start = Offset(
            center.x + (cos(rad) * (radius - len)).toFloat(),
            center.y + (sin(rad) * (radius - len)).toFloat()
        )
        val end = Offset(
            center.x + (cos(rad) * radius).toFloat(),
            center.y + (sin(rad) * radius).toFloat()
        )
        drawLine(color.copy(alpha = alpha), start, end, strokeWidth = if (isMajor) 2f else 1f)
    }
}

private fun DrawScope.drawSegmentedReactorRing(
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
    val topLeft = Offset(center.x - radius, center.y - radius)
    val arcSize = Size(radius * 2f, radius * 2f)
    for (i in 0 until segments) {
        drawArc(
            color = color.copy(alpha = alpha),
            startAngle = rotationDeg + i * gap,
            sweepAngle = sweepDeg,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokePx, cap = StrokeCap.Round)
        )
    }
}

private fun DrawScope.drawRadialSpectrum(
    center: Offset,
    baseRadius: Float,
    color: Color,
    time: Float,
    audio: Float,
    state: JarvisState
) {
    val bars = 64
    val baseAmp = when (state) {
        JarvisState.IDLE -> 0.08f
        JarvisState.LISTENING -> 0.22f + audio * 0.75f
        JarvisState.SPEAKING -> 0.28f + audio * 0.65f
        JarvisState.THINKING -> 0.35f
        JarvisState.EXECUTING -> 0.42f
        JarvisState.ERROR -> 0.15f
    }

    for (i in 0 until bars) {
        val deg = i * (360f / bars)
        val rad = deg * PI / 180.0
        val harmonic = (
            sin(i * 0.55f + time * 7.5f) * 0.5f +
                cos(i * 1.15f - time * 5.0f) * 0.5f
            ) * 0.5f + 0.5f
        val barLen = (4.dp.toPx() + harmonic * 28.dp.toPx() * baseAmp)
        val start = Offset(
            center.x + (cos(rad) * baseRadius).toFloat(),
            center.y + (sin(rad) * baseRadius).toFloat()
        )
        val end = Offset(
            center.x + (cos(rad) * (baseRadius + barLen)).toFloat(),
            center.y + (sin(rad) * (baseRadius + barLen)).toFloat()
        )
        drawLine(
            color = color.copy(alpha = 0.35f + harmonic * 0.55f),
            start = start,
            end = end,
            strokeWidth = 2.2.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawEnergyArcs(
    center: Offset,
    innerR: Float,
    outerR: Float,
    color: Color,
    time: Float
) {
    val boltCount = 3
    for (b in 0 until boltCount) {
        val baseAngle = (time * 120f + b * 120f) * PI / 180.0
        val path = Path()
        val steps = 6
        for (s in 0..steps) {
            val frac = s / steps.toFloat()
            val r = innerR + (outerR - innerR) * frac
            val jitter = if (s == 0 || s == steps) 0f else sin(time * 24f + s * 4.3f + b) * 0.18f
            val a = baseAngle + jitter
            val pt = Offset(
                center.x + (cos(a) * r).toFloat(),
                center.y + (sin(a) * r).toFloat()
            )
            if (s == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
        }
        drawPath(
            path = path,
            color = color.copy(alpha = 0.65f),
            style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}
