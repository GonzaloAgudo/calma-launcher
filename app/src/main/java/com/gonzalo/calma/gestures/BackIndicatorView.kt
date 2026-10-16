package com.gonzalo.calma.gestures

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import kotlin.math.min

/** La "gota" con flecha que sale del borde mientras haces el gesto de atrás. */
class BackIndicatorView(context: Context) : View(context) {
    var edge: Edge = Edge.LEFT
    var progress: Float = 0f
        set(value) {
            field = value
            invalidate()
        }

    private val density = resources.displayMetrics.density
    private val path = Path()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(225, 0, 0, 0) }
    private val arrow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 2.5f * density
        strokeCap = Paint.Cap.ROUND
    }

    override fun onDraw(canvas: Canvas) {
        val p = progress.coerceIn(0f, 1.15f)
        if (p <= 0f) return
        val left = edge == Edge.LEFT
        fun x(v: Float) = if (left) v else width - v

        val bulge = MAX_BULGE_DP * density * p
        val cy = height / 2f
        val half = height / 2f
        path.reset()
        path.moveTo(x(0f), cy - half)
        path.cubicTo(x(0f), cy - half * 0.45f, x(bulge), cy - half * 0.35f, x(bulge), cy)
        path.cubicTo(x(bulge), cy + half * 0.35f, x(0f), cy + half * 0.45f, x(0f), cy + half)
        path.close()
        canvas.drawPath(path, fill)

        arrow.alpha = if (p >= 1f) 255 else (140 * min(1f, p)).toInt()
        val ax = x(bulge * 0.55f)
        val size = 6f * density
        val dir = if (left) 1f else -1f
        canvas.drawLine(ax + dir * size * 0.5f, cy - size, ax - dir * size * 0.5f, cy, arrow)
        canvas.drawLine(ax - dir * size * 0.5f, cy, ax + dir * size * 0.5f, cy + size, arrow)
    }

    companion object {
        const val MAX_BULGE_DP = 34f
        const val WIDTH_DP = 48f
        const val HEIGHT_DP = 190f
    }
}
