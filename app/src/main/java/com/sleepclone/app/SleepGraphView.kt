package com.sleepclone.app

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.*

class SleepGraphView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    var mode = 0
    var centerMinutes = 8 * 60
    private var shift = 0f
    private var liveAmp = 0.2f

    private val backHill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0A2638"); style = Paint.Style.FILL }
    private val frontHill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0E364D"); style = Paint.Style.FILL }
    private val windowGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val cyanArc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#38BDF8"); style = Paint.Style.STROKE; strokeWidth = 7f; strokeCap = Paint.Cap.ROUND
    }
    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#648296"); strokeWidth = 3f }
    private val centerTickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; strokeWidth = 5f }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#8FA8B8"); textSize = 26f; textAlign = Paint.Align.CENTER
    }
    private val personPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL }

    init {
        ValueAnimator.ofFloat(0f, (2f * PI).toFloat()).apply {
            duration = 6000; repeatCount = ValueAnimator.INFINITE; interpolator = LinearInterpolator()
            addUpdateListener { shift = it.animatedValue as Float; liveAmp += (0.2f - liveAmp) * 0.08f; invalidate() }
            start()
        }
    }

    fun pushLive(v: Float) { liveAmp = v.coerceIn(0.2f, 1.0f) }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat(); val h = height.toFloat()
        if (w <= 0 || h <= 0) return

        val pBack = Path().apply {
            moveTo(0f, h)
            var x = 0f
            while (x <= w) {
                val y = h * 0.42f + sin(x / w * 4.2f + shift * 0.4f) * (h * 0.14f)
                lineTo(x, y); x += 12f
            }
            lineTo(w, h); close()
        }
        canvas.drawPath(pBack, backHill)

        if (mode >= 2) {
            val winW = w * 0.34f
            windowGlow.shader = LinearGradient(0f, 0f, 0f, h, Color.parseColor("#4438BDF8"), Color.parseColor("#00051622"), Shader.TileMode.CLAMP)
            canvas.drawRect(w / 2f - winW, h * 0.14f, w / 2f, h, windowGlow)
        }

        val pFront = Path()
        val arcPath = Path()
        var personX = w * 0.5f; var personY = h * 0.5f
        val mult = if (mode == 3) (0.6f + liveAmp * 0.8f) else 1f

        pFront.moveTo(0f, h)
        var x = 0f; var startedArc = false
        while (x <= w) {
            val nx = x / w
            val y = when (mode) {
                0 -> h * 0.46f - sin(nx * PI * 2.1f).toFloat() * (h * 0.22f)
                1 -> h * 0.52f - sin(nx * PI * 1.4f - 0.3f).toFloat() * (h * 0.26f)
                else -> h * 0.48f + sin(nx * 5f + shift).toFloat() * (h * 0.15f * mult)
            }
            pFront.lineTo(x, y)
            if (mode == 0 && nx in 0.02f..0.28f) {
                if (!startedArc) { arcPath.moveTo(x, y - 6f); startedArc = true } else arcPath.lineTo(x, y - 6f)
            }
            if (mode == 1 && nx in 0.12f..0.44f) {
                if (!startedArc) { arcPath.moveTo(x, y - 6f); startedArc = true } else arcPath.lineTo(x, y - 6f)
            }
            if ((mode == 0 && abs(nx - 0.66f) < 0.02f) || (mode == 1 && abs(nx - 0.46f) < 0.02f)) {
                personX = x; personY = y - 18f
            }
            x += 10f
        }
        pFront.lineTo(w, h); pFront.close()
        canvas.drawPath(pFront, frontHill)
        if (startedArc) canvas.drawPath(arcPath, cyanArc)

        if (mode == 0 || mode == 1) {
            canvas.drawCircle(personX - 24f, personY + 4f, 11f, personPaint)
            canvas.drawRoundRect(RectF(personX - 8f, personY - 8f, personX + 36f, personY + 14f), 14f, 14f, personPaint)
        }

        if (mode >= 2) {
            val baseY = h * 0.22f
            for (offset in -30..30 step 5) {
                val px = w / 2f + (offset / 30f) * (w * 0.44f)
                if (offset == 0) canvas.drawLine(px, baseY - 26f, px, baseY + 14f, centerTickPaint)
                else if (offset % 15 == 0) canvas.drawLine(px, baseY - 14f, px, baseY + 10f, tickPaint)
                else canvas.drawLine(px, baseY - 4f, px, baseY + 8f, tickPaint)
                if (offset % 15 == 0) {
                    val m = (centerMinutes + offset + 1440) % 1440
                    canvas.drawText(String.format("%02d:%02d", m / 60, m % 60), px, baseY + 42f, textPaint)
                }
            }
        }
    }
}
