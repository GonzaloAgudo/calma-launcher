package com.gonzalo.calma.data

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Cuántas veces has intentado abrir cada app distractora hoy. Se reinicia cada día. */
class OpenCounter(context: Context) {
    private val prefs = context.getSharedPreferences("calma_opens", Context.MODE_PRIVATE)

    fun registerAttempt(key: String): Int {
        val today = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
        if (prefs.getString(K_DAY, null) != today) {
            prefs.edit().clear().putString(K_DAY, today).apply()
        }
        val count = prefs.getInt(key, 0) + 1
        prefs.edit().putInt(key, count).apply()
        return count
    }

    private companion object {
        const val K_DAY = "day"
    }
}
