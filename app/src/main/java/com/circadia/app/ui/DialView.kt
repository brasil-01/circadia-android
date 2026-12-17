package com.circadia.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import com.circadia.app.core.CircadianCurve
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Mostrador circadiano de 24 h — mesmo desenho do site:
 * anel segmentado com a temperatura de cor de cada hora,
 * ponteiro marcando o "agora" e rótulos 0h/6h/12h/18h.
 */
class DialView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyle: Int = 0
) : View(context, attrs, defStyle) {

    private val segments = 96
    private var nowMinutes: Double = 0.0
    private var phaseText: String = ""

    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.BUTT
    }
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.parseColor("#141A2E")
        strokeCap = Paint.Cap.BUTT
    }
    private val handPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#ECEAF4")
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 4f
    }
    private val knobPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }
    private val knobBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0A0D18")
        style = Paint.Style.STROKE
        strokeWidth = 5f
    }
    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#6F7488")
        textSize = 26f
        textAlign = Paint.Align.CENTER
    }
    private val centerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }

    fun setTime(minutes: Double, phase: String) {
        nowMinutes = minutes
        phaseText = phase
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f
        val cy = h / 2f
        val radius = min(cx, cy) - 34f
        val stroke = 16f

        ringPaint.strokeWidth = stroke
        trackPaint.strokeWidth = stroke

        val rect = RectF(cx - radius, cy - radius, cx + radius, cy + radius)

        // trilho de fundo
        canvas.drawArc(rect, 0f, 360f, false, trackPaint)

        // segmentos com a cor de cada hora
        val segAngle = 360f / segments
        for (i in 0 until segments) {
            val minutes = i * 1440.0 / segments
            val (k, _) = CircadianCurve.at(minutes)
            val op = CircadianCurve.tintOpacity(k).toFloat()
            // no anel, quanto mais quente a cor, mais "acesa" ela fica
            val base = CircadianCurve.kelvinToColor(k, 255)
            val r = Color.red(base)
            val g = Color.green(base)
            val b = Color.blue(base)
            val alpha = (60 + op * 195).toInt().coerceIn(60, 255)
            ringPaint.color = Color.argb(alpha, r, g, b)
            val start = -90f + i * segAngle
            canvas.drawArc(rect, start, segAngle + 0.6f, false, ringPaint)
        }

        // ponteiro "agora"
        val frac = ((nowMinutes % 1440.0) + 1440.0) % 1440.0 / 1440.0
        val ang = Math.toRadians(frac * 360.0 - 90.0)
        val inner = radius - stroke / 2f - 10f
        val outer = radius + stroke / 2f + 6f
        val hx = cx + (cos(ang) * inner).toFloat()
        val hy = cy + (sin(ang) * inner).toFloat()
        val tx = cx + (cos(ang) * outer).toFloat()
        val ty = cy + (sin(ang) * outer).toFloat()
        canvas.drawLine(hx, hy, tx, ty, handPaint)
        canvas.drawCircle(tx, ty, 9f, knobBorderPaint)
        canvas.drawCircle(tx, ty, 9f, knobPaint)

        // rótulos
        drawTick(canvas, cx, cy, radius, 0.0, "0h")
        drawTick(canvas, cx, cy, radius, 6.0, "6h")
        drawTick(canvas, cx, cy, radius, 12.0, "12h")
        drawTick(canvas, cx, cy, radius, 18.0, "18h")

        // centro: relógio + kelvin + fase
        val clock = formatClock(nowMinutes)
        val (kNow, _) = CircadianCurve.at(nowMinutes)

        centerPaint.textSize = 64f
        centerPaint.color = Color.parseColor("#ECEAF4")
        centerPaint.typeface = android.graphics.Typeface.create("serif", android.graphics.Typeface.BOLD)
        canvas.drawText(clock, cx, cy - 6f, centerPaint)

        centerPaint.textSize = 30f
        centerPaint.color = CircadianCurve.kelvinToColor(kNow)
        centerPaint.typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        canvas.drawText("${kNow.toInt()} K", cx, cy + 34f, centerPaint)

        centerPaint.textSize = 24f
        centerPaint.color = Color.parseColor("#A3A8BD")
        canvas.drawText(phaseText, cx, cy + 66f, centerPaint)
    }

    private fun drawTick(canvas: Canvas, cx: Float, cy: Float, radius: Float, hour: Double, label: String) {
        val ang = Math.toRadians(hour / 24.0 * 360.0 - 90.0)
        val r = radius + 34f
        val x = cx + (cos(ang) * r).toFloat()
        val y = cy + (sin(ang) * r).toFloat() + tickPaint.textSize / 3f
        canvas.drawText(label, x, y, tickPaint)
    }

    private fun formatClock(minutes: Double): String {
        val total = ((minutes % 1440.0) + 1440.0) % 1440.0
        val hh = (total / 60).toInt()
        val mm = (total % 60).toInt()
        return String.format("%02d:%02d", hh, mm)
    }
}
