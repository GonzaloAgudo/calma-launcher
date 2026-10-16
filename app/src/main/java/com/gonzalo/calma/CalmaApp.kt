package com.gonzalo.calma

import android.app.Application
import android.content.Context
import com.gonzalo.calma.data.AppRepository
import com.gonzalo.calma.data.IconLoader
import com.gonzalo.calma.data.OpenCounter
import com.gonzalo.calma.data.SettingsStore
import com.gonzalo.calma.session.SessionTimer

class CalmaApp : Application() {
    lateinit var settings: SettingsStore
        private set
    lateinit var apps: AppRepository
        private set
    lateinit var sessions: SessionTimer
        private set
    lateinit var opens: OpenCounter
        private set
    lateinit var icons: IconLoader
        private set

    override fun onCreate() {
        super.onCreate()
        settings = SettingsStore(this)
        apps = AppRepository(this)
        sessions = SessionTimer(this)
        opens = OpenCounter(this)
        icons = IconLoader(this)
        apps.start { loaded ->
            icons.clear() // una app actualizada puede traer icono nuevo
            settings.seedDistractingIfNeeded(loaded)
        }
    }
}

val Context.calma: CalmaApp get() = applicationContext as CalmaApp
