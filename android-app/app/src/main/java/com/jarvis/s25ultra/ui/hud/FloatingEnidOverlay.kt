package com.jarvis.s25ultra.ui.hud

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.view.View
import kotlin.math.sin

/**
 * Sleek 22nd-century floating holographic E.N.I.D. capsule overlay shown over other apps
 * whenever Jay calls "Hi Enid" while using WhatsApp, YouTube, Instagram, or Home screen.
 */
class FloatingEnidOverlayView(context: Context) : View(context) {

    var statusTitle: String = "E.N.I.D. • LISTENING"
        set(value) {
            field = value
            invalidate()
        }
    var messageBody: String = "Haan bolo, main sun rahi hoon..."
        set(value) {
            field = value
            invalidate()
        }

    private var phase = 0f
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.parseColor("#EE070E1F")
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3.5f
    }
    private val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
    }
    private val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.parseColor("#00F0FF")
        textSize = 30f
        isFakeBoldText = true
    }
    private val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.parseColor("#F8FAFC")
        textSize = 34f
    }

    private val rect = RectF()
    private val spectrum = intArrayOf(
        AndroidColor.parseColor("#00F0FF"),
        AndroidColor.parseColor("#8B5CF6"),
        AndroidColor.parseColor("#EC4899"),
        AndroidColor.parseColor("#00F0FF")
    )

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val desiredH = (resources.displayMetrics.density * 116).toInt()
        setMeasuredDimension(w, desiredH)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        phase += 0.05f
        val pad = 26f
        rect.set(pad, 14f, w - pad, h - 14f)
        val radius = 38f

        canvas.drawRoundRect(rect, radius, radius, bgPaint)
        borderPaint.shader = LinearGradient(
            rect.left, rect.top, rect.right, rect.bottom,
            spectrum, null, Shader.TileMode.MIRROR
        )
        canvas.drawRoundRect(rect, radius, radius, borderPaint)

        // Animated mini E.N.I.D. holographic face orb on left
        val cx = rect.left + 64f
        val cy = rect.centerY()
        val pulse = 28f + sin(phase * 2.5f) * 3f
        orbPaint.color = AndroidColor.parseColor("#3300F0FF")
        canvas.drawCircle(cx, cy, pulse + 8f, orbPaint)
        orbPaint.color = AndroidColor.parseColor("#0B1A33")
        canvas.drawCircle(cx, cy, pulse, orbPaint)
        orbPaint.style = Paint.Style.STROKE
        orbPaint.strokeWidth = 3f
        orbPaint.color = AndroidColor.parseColor("#00F0FF")
        canvas.drawCircle(cx, cy, pulse, orbPaint)
        orbPaint.style = Paint.Style.FILL

        // Mini glowing cyber eyes
        canvas.drawCircle(cx - 9f, cy - 3f, 3.2f, eyePaint)
        canvas.drawCircle(cx + 9f, cy - 3f, 3.2f, eyePaint)

        // Text readout
        val textX = cx + 48f
        val textW = (rect.right - textX - 24f).toInt().coerceAtLeast(100)
        canvas.drawText(statusTitle, textX, rect.top + 42f, titlePaint)

        canvas.save()
        canvas.translate(textX, rect.top + 54f)
        val layout = StaticLayout.Builder.obtain(
            messageBody.take(140),
            0,
            minOf(messageBody.length, 140),
            bodyPaint,
            textW
        )
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(2)
            .build()
        layout.draw(canvas)
        canvas.restore()

        postInvalidateOnAnimation()
    }
}
