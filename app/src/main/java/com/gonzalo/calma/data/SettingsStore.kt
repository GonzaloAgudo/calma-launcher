package com.gonzalo.calma.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class LauncherSettings(
    val favorites: List<String> = emptyList(),
    val hidden: Set<String> = emptySet(),
    val distracting: Set<String> = emptySet(),
    val pauseSeconds: Int = 10,
    val autoLaunch: Boolean = true,
    val showScreenTime: Boolean = true,
    val showIcons: Boolean = true,
    val focusUntil: Long = 0L,
) {
    fun focusActive(now: Long = System.currentTimeMillis()) = focusUntil > now
}

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("calma", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<LauncherSettings> = _state
    val value: LauncherSettings get() = _state.value

    fun update(transform: (LauncherSettings) -> LauncherSettings) {
        val next = transform(_state.value)
        _state.value = next
        prefs.edit()
            .putString(K_FAVORITES, next.favorites.joinToString("\n"))
            .putStringSet(K_HIDDEN, next.hidden)
            .putStringSet(K_DISTRACTING, next.distracting)
            .putInt(K_PAUSE, next.pauseSeconds)
            .putBoolean(K_AUTOLAUNCH, next.autoLaunch)
            .putBoolean(K_SCREEN_TIME, next.showScreenTime)
            .putBoolean(K_ICONS, next.showIcons)
            .putLong(K_FOCUS_UNTIL, next.focusUntil)
            .apply()
    }

    /** La primera vez marca como distractoras las redes sociales típicas que haya instaladas. */
    fun seedDistractingIfNeeded(apps: List<AppEntry>) {
        if (prefs.getBoolean(K_SEEDED, false) || apps.isEmpty()) return
        val keys = apps.filter { it.packageName in KNOWN_DISTRACTING }.map { it.key }
        update { it.copy(distracting = it.distracting + keys) }
        prefs.edit().putBoolean(K_SEEDED, true).apply()
    }

    private fun load() = LauncherSettings(
        favorites = prefs.getString(K_FAVORITES, null)?.split("\n")?.filter { it.isNotBlank() }.orEmpty(),
        hidden = prefs.getStringSet(K_HIDDEN, null)?.toSet().orEmpty(),
        distracting = prefs.getStringSet(K_DISTRACTING, null)?.toSet().orEmpty(),
        pauseSeconds = prefs.getInt(K_PAUSE, 10),
        autoLaunch = prefs.getBoolean(K_AUTOLAUNCH, true),
        showScreenTime = prefs.getBoolean(K_SCREEN_TIME, true),
        showIcons = prefs.getBoolean(K_ICONS, true),
        focusUntil = prefs.getLong(K_FOCUS_UNTIL, 0L),
    )

    companion object {
        const val MAX_FAVORITES = 7

        private const val K_FAVORITES = "favorites"
        private const val K_HIDDEN = "hidden"
        private const val K_DISTRACTING = "distracting"
        private const val K_PAUSE = "pause_seconds"
        private const val K_AUTOLAUNCH = "auto_launch"
        private const val K_SCREEN_TIME = "show_screen_time"
        private const val K_ICONS = "show_icons"
        private const val K_FOCUS_UNTIL = "focus_until"
        private const val K_SEEDED = "seeded"

        private val KNOWN_DISTRACTING = setOf(
            "com.instagram.android",
            "com.instagram.barcelona", // Threads
            "com.zhiliaoapp.musically", // TikTok
            "com.ss.android.ugc.trill",
            "com.google.android.youtube",
            "app.revanced.android.youtube",
            "app.rvx.android.youtube",
            "com.twitter.android",
            "com.facebook.katana",
            "com.facebook.lite",
            "com.reddit.frontpage",
            "com.snapchat.android",
            "tv.twitch.android.app",
            "com.pinterest",
            "com.tumblr",
            "com.bereal.ft",
            "com.netflix.mediaclient",
        )
    }
}
