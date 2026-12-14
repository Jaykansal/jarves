package com.jarvis.s25ultra.ui.hud

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.LinearGradient
import android.graphics.Paint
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import kotlin.math.sin

private val NEON_SPECTRUM = listOf(
    Color(0xFF00F0FF),
    Color(0xFF38BDF8),
    Color(0xFFA855F7),
    Color(0xFFEC4899),
    Color(0xFF10B981),
    Color(0xFFF59E0B),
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
        val edgeWidth = 18.dp.toPx() + audioLevel * 8.dp.toPx()
        val shift = (phase * 140f) % size.height

        val leftBrush = Brush.verticalGradient(
            colors = NEON_SPECTRUM,
            startY = -size.height + shift,
            endY = size.height + shift
        )
        val rightBrush = Brush.verticalGradient(
            colors = NEON_SPECTRUM.reversed(),
            startY = -size.height + shift,
            endY = size.height + shift
        )

        // Glowing multi-color edge rails
        drawRect(brush = leftBrush, topLeft = Offset.Zero, size = Size(edgeWidth, size.height), alpha = 0.22f + audioLevel * 0.18f)
        drawRect(brush = rightBrush, topLeft = Offset(size.width - edgeWidth, 0f), size = Size(edgeWidth, size.height), alpha = 0.22f + audioLevel * 0.18f)

        // Crisp neon edge border lines
        drawLine(brush = leftBrush, start = Offset(2.dp.toPx(), 0f), end = Offset(2.dp.toPx(), size.height), strokeWidth = 2.6.dp.toPx(), cap = StrokeCap.Round)
        drawLine(brush = rightBrush, start = Offset(size.width - 2.dp.toPx(), 0f), end = Offset(size.width - 2.dp.toPx(), size.height), strokeWidth = 2.6.dp.toPx(), cap = StrokeCap.Round)

        // Perspective grid rungs on left and right edges
        val step = 28.dp.toPx()
        var y = (phase * 48f) % step
        var idx = 0
        while (y < size.height) {
            val wave = 0.45f + 0.55f * (sin(phase * 4f + idx * 0.5f) * 0.5f + 0.5f)
            val rungLen = edgeWidth * (0.45f + wave * 0.65f)
            val col = NEON_SPECTRUM[idx % NEON_SPECTRUM.size].copy(alpha = 0.55f + wave * 0.35f)
            drawLine(col, Offset(0f, y), Offset(rungLen, y - 6.dp.toPx()), strokeWidth = 1.5.dp.toPx())
            drawLine(col, Offset(size.width, y), Offset(size.width - rungLen, y - 6.dp.toPx()), strokeWidth = 1.5.dp.toPx())
            y += step
            idx++
        }
    }
}

/**
 * Lightweight native Android View for system-wide multi-color vibrant side grids
 * displayed over other apps when Always-On HUD overlay permission is granted.
 */
class SystemSideGridView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 5f }
    private var phase = 0f
    private val spectrumInts = intArrayOf(
        AndroidColor.parseColor("#00F0FF"),
        AndroidColor.parseColor("#38BDF8"),
        AndroidColor.parseColor("#A855F7"),
        AndroidColor.parseColor("#EC4899"),
        AndroidColor.parseColor("#10B981"),
        AndroidColor.parseColor("#F59E0B"),
        AndroidColor.parseColor("#00F0FF")
    )

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        phase += 0.03f
        val shift = (phase * 60f) % h
        val shader = LinearGradient(0f, -h + shift, 0f, h + shift, spectrumInts, null, Shader.TileMode.REPEAT)

        paint.shader = shader
        paint.alpha = 52
        val railW = 24f
        canvas.drawRect(0f, 0f, railW, h, paint)
        canvas.drawRect(w - railW, 0f, w, h, paint)

        linePaint.shader = shader
        linePaint.alpha = 210
        canvas.drawLine(3f, 0f, 3f, h, linePaint)
        canvas.drawLine(w - 3f, 0f, w - 3f, h, linePaint)

        val step = 68f
        var y = (phase * 40f) % step
        var idx = 0
        while (y < h) {
            val wave = 0.5f + 0.5f * sin(phase * 3f + idx * 0.6f)
            val rung = 14f + wave * 18f
            linePaint.alpha = (120 + wave * 120).toInt()
            canvas.drawLine(0f, y, rung, y - 10f, linePaint)
            canvas.drawLine(w, y, w - rung, y - 10f, linePaint)
            y += step
            idx++
        }

        postInvalidateOnAnimation()
    }
}
