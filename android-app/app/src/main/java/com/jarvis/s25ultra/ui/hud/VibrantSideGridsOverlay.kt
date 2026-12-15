package com.jarvis.s25ultra.ui.hud

import android.content.Context
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.Shader
import android.view.View
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.sin

private val HYPER_SPECTRUM = listOf(
    Color(0xFF00F0FF),
    Color(0xFF3B82F6),
    Color(0xFF8B5CF6),
    Color(0xFFEC4899),
    Color(0xFFF43F5E),
    Color(0xFFF59E0B),
    Color(0xFF10B981),
    Color(0xFF00F0FF)
)

@Composable
fun VibrantSideGridsOverlay(
    enabled: Boolean,
    audioLevel: Float,
    modifier: Modifier = Modifier
) {
    if (!enabled) return
    var phase by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last == 0L) last = now
                val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
                last = now
                phase += dt
            }
        }
    }

    ComposeCanvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val bloomW = 28.dp.toPx() + audioLevel * 12.dp.toPx()
        val shift = (phase * 180f) % h

        val leftBrush = Brush.verticalGradient(
            colors = HYPER_SPECTRUM,
            startY = -h + shift,
            endY = h + shift
        )
        val rightBrush = Brush.verticalGradient(
            colors = HYPER_SPECTRUM.reversed(),
            startY = -h + shift,
            endY = h + shift
        )

        // 1. Soft 22nd-century plasma edge bloom
        drawRect(
            brush = Brush.horizontalGradient(listOf(Color(0xFF00F0FF).copy(alpha = 0.20f + audioLevel * 0.14f), Color.Transparent), 0f, bloomW),
            topLeft = Offset.Zero,
            size = Size(bloomW, h)
        )
        drawRect(
            brush = Brush.horizontalGradient(listOf(Color.Transparent, Color(0xFFA855F7).copy(alpha = 0.20f + audioLevel * 0.14f)), w - bloomW, w),
            topLeft = Offset(w - bloomW, 0f),
            size = Size(bloomW, h)
        )

        // 2. Dual chromatic laser rails along curved S25 Ultra edges
        drawLine(leftBrush, Offset(2.2.dp.toPx(), 0f), Offset(2.2.dp.toPx(), h), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
        drawLine(rightBrush, Offset(w - 2.2.dp.toPx(), 0f), Offset(w - 2.2.dp.toPx(), h), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
        drawLine(leftBrush, Offset(7.dp.toPx(), 0f), Offset(7.dp.toPx(), h), strokeWidth = 1.dp.toPx(), alpha = 0.5f)
        drawLine(rightBrush, Offset(w - 7.dp.toPx(), 0f), Offset(w - 7.dp.toPx(), h), strokeWidth = 1.dp.toPx(), alpha = 0.5f)

        // 3. Angled 22nd-century circuit grid traces & pulsing nodes
        val step = 24.dp.toPx()
        var y = (phase * 58f) % step
        var idx = 0
        while (y < h) {
            val wave = 0.4f + 0.6f * (sin(phase * 4.2f + idx * 0.55f) * 0.5f + 0.5f)
            val rungLen = 11.dp.toPx() + wave * (11.dp.toPx() + audioLevel * 8.dp.toPx())
            val col = HYPER_SPECTRUM[idx % HYPER_SPECTRUM.size]

            val leftTrace = Path().apply {
                moveTo(2.dp.toPx(), y)
                lineTo(rungLen * 0.65f, y - 4.dp.toPx())
                lineTo(rungLen, y - 4.dp.toPx())
            }
            drawPath(leftTrace, col.copy(alpha = 0.45f + wave * 0.45f), style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round))
            drawCircle(Color.White.copy(alpha = 0.65f * wave), radius = 1.6.dp.toPx(), center = Offset(rungLen, y - 4.dp.toPx()))

            val rightTrace = Path().apply {
                moveTo(w - 2.dp.toPx(), y)
                lineTo(w - rungLen * 0.65f, y - 4.dp.toPx())
                lineTo(w - rungLen, y - 4.dp.toPx())
            }
            drawPath(rightTrace, HYPER_SPECTRUM[(idx + 3) % HYPER_SPECTRUM.size].copy(alpha = 0.45f + wave * 0.45f), style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round))
            drawCircle(Color.White.copy(alpha = 0.65f * wave), radius = 1.6.dp.toPx(), center = Offset(w - rungLen, y - 4.dp.toPx()))

            y += step
            idx++
        }

        // 4. Traveling light comets racing along both side rails
        for (c in 0..2) {
            val cometY = ((phase * (220f + c * 90f) + c * h * 0.33f) % h)
            val cometCol = HYPER_SPECTRUM[(c * 2) % HYPER_SPECTRUM.size]
            drawCircle(cometCol.copy(alpha = 0.4f), radius = 9.dp.toPx(), center = Offset(3.dp.toPx(), cometY))
            drawCircle(Color.White, radius = 2.6.dp.toPx(), center = Offset(3.dp.toPx(), cometY))
            drawCircle(cometCol.copy(alpha = 0.4f), radius = 9.dp.toPx(), center = Offset(w - 3.dp.toPx(), h - cometY))
            drawCircle(Color.White, radius = 2.6.dp.toPx(), center = Offset(w - 3.dp.toPx(), h - cometY))
        }
    }
}

/**
 * System-wide 22nd-Century Hyper-Neon Multi-Color Edge Lighting & Circuit Grid Overlay.
 */
class SystemSideGridView(context: Context) : View(context) {
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        maskFilter = BlurMaskFilter(18f, BlurMaskFilter.Blur.NORMAL)
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 5.5f }
    private val tracePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        strokeCap = Paint.Cap.ROUND
    }
    private val cometPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var phase = 0f
    private val spectrumInts = intArrayOf(
        AndroidColor.parseColor("#00F0FF"),
        AndroidColor.parseColor("#3B82F6"),
        AndroidColor.parseColor("#8B5CF6"),
        AndroidColor.parseColor("#EC4899"),
        AndroidColor.parseColor("#F43F5E"),
        AndroidColor.parseColor("#F59E0B"),
        AndroidColor.parseColor("#10B981"),
        AndroidColor.parseColor("#00F0FF")
    )

    init {
        setLayerType(LAYER_TYPE_SOFTWARE, null)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        phase += 0.032f
        val shift = (phase * 85f) % h
        val shader = LinearGradient(0f, -h + shift, 0f, h + shift, spectrumInts, null, Shader.TileMode.REPEAT)

        glowPaint.shader = shader
        glowPaint.alpha = 90
        canvas.drawRect(0f, 0f, 18f, h, glowPaint)
        canvas.drawRect(w - 18f, 0f, w, h, glowPaint)

        linePaint.shader = shader
        linePaint.alpha = 235
        canvas.drawLine(4f, 0f, 4f, h, linePaint)
        canvas.drawLine(w - 4f, 0f, w - 4f, h, linePaint)

        tracePaint.shader = shader
        val step = 62f
        var y = (phase * 46f) % step
        var idx = 0
        val path = AndroidPath()
        while (y < h) {
            val wave = 0.45f + 0.55f * sin(phase * 3.4f + idx * 0.6f)
            val rung = 14f + wave * 20f
            tracePaint.alpha = (115 + wave * 130).toInt()
            path.reset()
            path.moveTo(4f, y)
            path.lineTo(rung * 0.65f, y - 8f)
            path.lineTo(rung, y - 8f)
            canvas.drawPath(path, tracePaint)

            path.reset()
            path.moveTo(w - 4f, y)
            path.lineTo(w - rung * 0.65f, y - 8f)
            path.lineTo(w - rung, y - 8f)
            canvas.drawPath(path, tracePaint)
            y += step
            idx++
        }

        // Traveling neon edge comets
        for (c in 0..1) {
            val cy = ((phase * (130f + c * 60f) + c * h * 0.5f) % h)
            cometPaint.color = spectrumInts[(c * 3) % spectrumInts.size]
            cometPaint.alpha = 220
            canvas.drawCircle(5f, cy, 7f, cometPaint)
            canvas.drawCircle(w - 5f, h - cy, 7f, cometPaint)
        }

        postInvalidateOnAnimation()
    }
}
