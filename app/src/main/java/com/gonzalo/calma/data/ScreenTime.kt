package com.gonzalo.calma.data

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Process
import java.util.Calendar

/** Tiempo de pantalla a partir de los eventos de uso. Necesita "Acceso a datos de uso". */
object ScreenTime {

    fun hasPermission(context: Context): Boolean {
        val appOps = context.getSystemService(AppOpsManager::class.java)
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /** Milisegundos en primer plano por paquete desde las 00:00, sin contar launchers. */
    fun usageToday(context: Context): Map<String, Long> {
        if (!hasPermission(context)) return emptyMap()
        val usm = context.getSystemService(UsageStatsManager::class.java)
        val now = System.currentTimeMillis()
        val events = usm.queryEvents(startOfToday(), now)
        val event = UsageEvents.Event()
        val openSince = HashMap<String, Long>() // "paquete|clase" -> inicio
        val totals = HashMap<String, Long>()

        fun close(key: String, at: Long) {
            val start = openSince.remove(key) ?: return
            val pkg = key.substringBefore('|')
            totals[pkg] = (totals[pkg] ?: 0L) + (at - start).coerceAtLeast(0L)
        }

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val key = event.packageName + "|" + event.className
            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> openSince[key] = event.timeStamp
                UsageEvents.Event.ACTIVITY_PAUSED,
                UsageEvents.Event.ACTIVITY_STOPPED -> close(key, event.timeStamp)
                UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                UsageEvents.Event.DEVICE_SHUTDOWN -> openSince.keys.toList().forEach { close(it, event.timeStamp) }
            }
        }
        // Lo que sigue abierto ahora mismo: solo cuenta la actividad más reciente.
        openSince.maxByOrNull { it.value }?.let { close(it.key, now) }

        val ignored = homePackages(context) + context.packageName
        return totals.filterKeys { it !in ignored }.filterValues { it >= 1_000L }
    }

    /** Paquete que está en primer plano según los eventos recientes, o null si no se sabe. */
    fun foregroundPackage(context: Context): String? {
        if (!hasPermission(context)) return null
        val usm = context.getSystemService(UsageStatsManager::class.java)
        val now = System.currentTimeMillis()
        val events = usm.queryEvents(now - 6 * 60 * 60 * 1000L, now)
        val event = UsageEvents.Event()
        var last: String? = null
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) last = event.packageName
        }
        return last
    }

    fun startOfToday(): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun homePackages(context: Context): Set<String> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return context.packageManager.queryIntentActivities(intent, 0)
            .map { it.activityInfo.packageName }
            .toSet()
    }

    fun format(ms: Long): String {
        val minutes = ms / 60_000L
        return when {
            minutes < 1 -> "menos de 1 min"
            minutes < 60 -> "$minutes min"
            else -> "${minutes / 60} h ${minutes % 60} min"
        }
    }
}
