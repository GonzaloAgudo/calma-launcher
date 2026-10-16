package com.gonzalo.calma.session

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import com.gonzalo.calma.data.AppEntry
import com.gonzalo.calma.data.ScreenTime
import com.gonzalo.calma.ui.MainActivity

/**
 * Sesiones con tiempo limitado para las apps distractoras. Cuando se acaba el tiempo, si la app
 * sigue delante, el launcher vuelve a primer plano y te lo dice.
 */
class SessionTimer(private val context: Context) {
    private val handler = Handler(Looper.getMainLooper())
    private val endsAt = HashMap<String, Long>()
    private val pending = HashMap<String, Runnable>()

    fun isActive(key: String) = (endsAt[key] ?: 0L) > System.currentTimeMillis()

    fun start(app: AppEntry, minutes: Int) {
        cancel(app.key)
        val duration = minutes * 60_000L
        endsAt[app.key] = System.currentTimeMillis() + duration
        val task = Runnable { expire(app, minutes) }
        pending[app.key] = task
        handler.postDelayed(task, duration)
    }

    fun cancelAll() {
        pending.values.forEach(handler::removeCallbacks)
        pending.clear()
        endsAt.clear()
    }

    private fun cancel(key: String) {
        pending.remove(key)?.let(handler::removeCallbacks)
        endsAt.remove(key)
    }

    private fun expire(app: AppEntry, minutes: Int) {
        endsAt.remove(app.key)
        pending.remove(app.key)
        // Si sabemos qué hay en pantalla y ya no es esa app, no molestamos.
        val foreground = ScreenTime.foregroundPackage(context)
        if (foreground != null && foreground != app.packageName) return
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(MainActivity.EXTRA_TIME_UP_LABEL, app.label)
            .putExtra(MainActivity.EXTRA_TIME_UP_MINUTES, minutes)
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
        }
    }
}
