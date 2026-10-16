package com.gonzalo.calma.gestures

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PointF
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import kotlin.math.abs
import kotlin.math.hypot

enum class Edge { BOTTOM, LEFT, RIGHT }

enum class NavAction { HOME, BACK, RECENTS, SWITCH }

/**
 * Franja invisible en un borde de la pantalla que reconoce los gestos de navegación.
 * Lo que no es un gesto (un toque, una pulsación larga, un scroll pegado al borde) se le
 * devuelve a la app de debajo con [Callbacks.onPassThrough].
 */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class EdgeView(context: Context, val edge: Edge, private val callbacks: Callbacks) : View(context) {

    interface Callbacks {
        fun onAction(action: NavAction)
        /** Progreso del gesto de atrás (1 = se ejecutará al soltar). Negativo = ocultar indicador. */
        fun onBackDrag(edge: Edge, rawY: Float, progress: Float)
        fun onPassThrough(view: EdgeView, stroke: List<PointF>, durationMs: Long)
    }

    private val density = resources.displayMetrics.density
    private val stroke = ArrayList<PointF>()
    private var velocity: VelocityTracker? = null
    private var downX = 0f
    private var downY = 0f
    private var downTime = 0L
    private var lastX = 0f
    private var lastY = 0f
    private var anchorX = 0f
    private var anchorY = 0f
    private var armed = false
    private var done = false

    /** Deslizar hacia arriba y quedarse quieto: recientes, sin esperar a soltar. */
    private val hold = Runnable {
        if (!done && upDistance() > HOLD_MIN_DP * density) {
            done = true
            haptic()
            callbacks.onAction(NavAction.RECENTS)
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val x = e.rawX
        val y = e.rawY
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = x; downY = y; lastX = x; lastY = y; anchorX = x; anchorY = y
                downTime = e.eventTime
                armed = false
                done = false
                stroke.clear()
                stroke.add(PointF(x, y))
                velocity?.recycle()
                velocity = VelocityTracker.obtain().also { it.addMovement(e) }
            }

            MotionEvent.ACTION_MOVE -> {
                lastX = x; lastY = y
                if (stroke.size < MAX_POINTS) stroke.add(PointF(x, y))
                velocity?.addMovement(e)
                if (done) return true
                if (edge == Edge.BOTTOM) {
                    updateArmed(upDistance() > HOME_DP * density)
                    if (hypot(x - anchorX, y - anchorY) > HOLD_SLOP_DP * density) {
                        anchorX = x; anchorY = y
                        removeCallbacks(hold)
                        postDelayed(hold, HOLD_MS)
                    }
                } else {
                    val progress = inward() / (BACK_DP * density)
                    updateArmed(progress >= 1f)
                    callbacks.onBackDrag(edge, downY, progress)
                }
            }

            MotionEvent.ACTION_UP -> {
                removeCallbacks(hold)
                velocity?.addMovement(e)
                velocity?.computeCurrentVelocity(1000)
                stroke.add(PointF(x, y))
                if (!done) finish(e.eventTime - downTime)
                release()
            }

            MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(hold)
                if (edge != Edge.BOTTOM) callbacks.onBackDrag(edge, downY, -1f)
                release()
            }
        }
        return true
    }

    private fun finish(duration: Long) {
        val dx = lastX - downX
        val dy = downY - lastY // hacia arriba, positivo
        val moved = hypot(dx, dy)
        val isTap = moved < TAP_SLOP_DP * density

        if (edge == Edge.BOTTOM) {
            val upSpeed = -(velocity?.yVelocity ?: 0f)
            when {
                dy > HOME_DP * density || (dy > FLING_MIN_DP * density && upSpeed > FLING_SPEED_DP * density) ->
                    callbacks.onAction(NavAction.HOME)
                abs(dx) > SWITCH_DP * density && abs(dx) > abs(dy) * 1.5f -> {
                    haptic()
                    callbacks.onAction(NavAction.SWITCH)
                }
                isTap -> callbacks.onPassThrough(this, stroke.toList(), duration)
            }
        } else {
            callbacks.onBackDrag(edge, downY, -1f)
            val inward = inward()
            val inwardSpeed = (velocity?.xVelocity ?: 0f) * if (edge == Edge.LEFT) 1f else -1f
            val backDistance = inward >= BACK_DP * density ||
                (inward > FLING_MIN_DP * density && inwardSpeed > FLING_SPEED_DP * density)
            when {
                backDistance && inward > abs(dy) * 0.7f -> callbacks.onAction(NavAction.BACK)
                // Un toque o un scroll vertical que empezó pegado al borde: es de la app.
                isTap || abs(dy) > 2f * abs(inward) -> callbacks.onPassThrough(this, stroke.toList(), duration)
            }
        }
    }

    private fun updateArmed(now: Boolean) {
        if (now && !armed) haptic()
        armed = now
    }

    private fun upDistance() = downY - lastY

    private fun inward() = if (edge == Edge.LEFT) lastX - downX else downX - lastX

    private fun haptic() {
        val type = if (Build.VERSION.SDK_INT >= 34) {
            HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE
        } else {
            HapticFeedbackConstants.VIRTUAL_KEY
        }
        performHapticFeedback(type)
    }

    private fun release() {
        velocity?.recycle()
        velocity = null
    }

    private companion object {
        const val HOME_DP = 56f
        const val BACK_DP = 44f
        const val SWITCH_DP = 90f
        const val HOLD_MIN_DP = 110f
        const val HOLD_SLOP_DP = 10f
        const val HOLD_MS = 280L
        const val TAP_SLOP_DP = 12f
        const val FLING_MIN_DP = 22f
        const val FLING_SPEED_DP = 700f
        const val MAX_POINTS = 120
    }
}
