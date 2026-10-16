package com.gonzalo.calma.ui

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gonzalo.calma.R
import com.gonzalo.calma.calma
import com.gonzalo.calma.data.AppEntry
import com.gonzalo.calma.data.ScreenTime
import com.gonzalo.calma.data.SettingsStore
import com.gonzalo.calma.gestures.GestureService
import com.gonzalo.calma.util.SystemActions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface Screen {
    data object Home : Screen
    data object Drawer : Screen
    data object Settings : Screen
    data class Pause(val app: AppEntry, val attempt: Int) : Screen
    data class Blocked(val app: AppEntry) : Screen
    data class TimeUp(val label: String, val minutes: Int) : Screen
}

class MainActivity : ComponentActivity() {

    private var screen by mutableStateOf<Screen>(Screen.Home)
    private var resumeTick by mutableIntStateOf(0)

    private val homeRole = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        // Algunas capas (MIUI/HyperOS) no muestran el diálogo: en ese caso, a los ajustes de inicio.
        if (!SystemActions.isDefaultLauncher(this)) SystemActions.openHomeSettings(this)
        resumeTick++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        handleIntent(intent)
        setContent { CalmaTheme { LauncherRoot() } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        resumeTick++
    }

    override fun onStop() {
        super.onStop()
        // Al volver de una app, siempre a la pantalla de inicio limpia.
        if (screen is Screen.Drawer || screen is Screen.Pause || screen is Screen.Blocked) screen = Screen.Home
    }

    private fun handleIntent(intent: Intent?) {
        val label = intent?.getStringExtra(EXTRA_TIME_UP_LABEL)
        screen = if (label != null) {
            Screen.TimeUp(label, intent.getIntExtra(EXTRA_TIME_UP_MINUTES, 0))
        } else {
            Screen.Home // Botón de inicio: cierra lo que hubiera abierto.
        }
        intent?.removeExtra(EXTRA_TIME_UP_LABEL)
    }

    // --- Abrir apps ------------------------------------------------------------------------

    private fun requestLaunch(app: AppEntry) {
        val settings = calma.settings.value
        if (app.key in settings.distracting) {
            when {
                settings.focusActive() -> screen = Screen.Blocked(app)
                calma.sessions.isActive(app.key) -> launch(app)
                else -> screen = Screen.Pause(app, calma.opens.registerAttempt(app.key))
            }
        } else {
            launch(app)
        }
    }

    private fun launch(app: AppEntry) {
        if (!calma.apps.launch(app)) SystemActions.toast(this, "no se pudo abrir ${app.label}")
    }

    private fun toggleFavorite(app: AppEntry) {
        val favorites = calma.settings.value.favorites
        if (app.key !in favorites && favorites.size >= SettingsStore.MAX_FAVORITES) {
            SystemActions.toast(this, "máximo ${SettingsStore.MAX_FAVORITES} apps en inicio")
            return
        }
        calma.settings.update {
            it.copy(favorites = if (app.key in it.favorites) it.favorites - app.key else it.favorites + app.key)
        }
    }

    private fun makeDefault() {
        val intent = SystemActions.homeRoleIntent(this)
        if (intent != null) {
            try {
                homeRole.launch(intent)
                return
            } catch (_: Exception) {
            }
        }
        SystemActions.openHomeSettings(this)
    }

    // --- UI -------------------------------------------------------------------------------

    @Composable
    private fun LauncherRoot() {
        val settings by calma.settings.state.collectAsStateWithLifecycle()
        val apps by calma.apps.apps.collectAsStateWithLifecycle()
        var menuApp by remember { mutableStateOf<AppEntry?>(null) }

        val tick = resumeTick
        val hasUsageAccess = remember(tick) { ScreenTime.hasPermission(this) }
        val isDefault = remember(tick) { SystemActions.isDefaultLauncher(this) }
        val gestureStatus = remember(tick) {
            when {
                !GestureService.isEnabled(this) -> GestureStatus.OFF
                isDefault && !GestureService.systemInGestureMode(this) -> GestureStatus.NEEDS_SYSTEM
                else -> GestureStatus.ON
            }
        }
        val usage by produceState(emptyMap<String, Long>(), tick, hasUsageAccess) {
            value = if (hasUsageAccess) withContext(Dispatchers.IO) { ScreenTime.usageToday(this@MainActivity) } else emptyMap()
        }
        val byKey = remember(apps) { apps.associateBy { it.key } }
        val favorites = remember(settings.favorites, byKey) { settings.favorites.mapNotNull { byKey[it] } }

        BackHandler { if (screen != Screen.Home) screen = Screen.Home }

        AnimatedContent(
            targetState = screen,
            contentKey = { it::class },
            transitionSpec = {
                if (targetState is Screen.Drawer) {
                    (slideInVertically(tween(220)) { it / 10 } + fadeIn(tween(220))) togetherWith fadeOut(tween(120))
                } else {
                    fadeIn(tween(200)) togetherWith fadeOut(tween(120))
                }
            },
            label = "screen",
        ) { current ->
            when (current) {
                Screen.Home -> HomeScreen(
                    settings = settings,
                    favorites = favorites,
                    screenTimeMs = if (hasUsageAccess && settings.showScreenTime) usage.values.sum() else null,
                    onOpenApp = ::requestLaunch,
                    onAppLongPress = { menuApp = it },
                    onOpenDrawer = { screen = Screen.Drawer },
                    onOpenSettings = { screen = Screen.Settings },
                    onSwipeDown = { SystemActions.expandNotifications(this@MainActivity) },
                    onClock = { SystemActions.openAlarms(this@MainActivity) },
                    onDate = { SystemActions.openCalendar(this@MainActivity) },
                    onPhone = { SystemActions.openDialer(this@MainActivity) },
                    onCamera = { SystemActions.openCamera(this@MainActivity) },
                )

                Screen.Drawer -> DrawerScreen(
                    apps = apps,
                    settings = settings,
                    onOpenApp = ::requestLaunch,
                    onAppLongPress = { menuApp = it },
                    onClose = { screen = Screen.Home },
                )

                Screen.Settings -> SettingsScreen(
                    settings = settings,
                    apps = apps,
                    usageToday = usage,
                    // Con el modo launcher apagado no tiene sentido ofrecer hacerlo predeterminado.
                    isDefaultLauncher = isDefault || !resources.getBoolean(R.bool.launcher_enabled),
                    hasUsageAccess = hasUsageAccess,
                    gestureStatus = gestureStatus,
                    onGestures = { SystemActions.openGestureSettings(this@MainActivity) },
                    onHomeSettings = { SystemActions.openHomeSettings(this@MainActivity) },
                    onUpdate = calma.settings::update,
                    onMakeDefault = ::makeDefault,
                    onUsageAccess = { SystemActions.openUsageAccess(this@MainActivity) },
                    onSystemSettings = { SystemActions.openSystemSettings(this@MainActivity) },
                    onStartFocus = { minutes ->
                        calma.sessions.cancelAll()
                        calma.settings.update { it.copy(focusUntil = System.currentTimeMillis() + minutes * 60_000L) }
                        screen = Screen.Home
                    },
                )

                is Screen.Pause -> PauseScreen(
                    app = current.app,
                    attempt = current.attempt,
                    seconds = settings.pauseSeconds,
                    onChoose = { minutes ->
                        calma.sessions.start(current.app, minutes)
                        launch(current.app)
                    },
                    onCancel = { screen = Screen.Home },
                )

                is Screen.Blocked -> BlockedScreen(current.app, settings.focusUntil) { screen = Screen.Home }

                is Screen.TimeUp -> TimeUpScreen(current.label, current.minutes) { screen = Screen.Home }
            }
        }

        menuApp?.let { app ->
            AppMenu(
                app = app,
                settings = settings,
                onDismiss = { menuApp = null },
                onToggleFavorite = { toggleFavorite(app); menuApp = null },
                onToggleDistracting = {
                    if (app.key in settings.distracting && settings.focusActive()) {
                        SystemActions.toast(this@MainActivity, "no mientras dure el modo foco")
                    } else {
                        calma.settings.update {
                            it.copy(distracting = if (app.key in it.distracting) it.distracting - app.key else it.distracting + app.key)
                        }
                    }
                    menuApp = null
                },
                onHide = {
                    calma.settings.update { it.copy(hidden = it.hidden + app.key, favorites = it.favorites - app.key) }
                    menuApp = null
                },
                onInfo = { calma.apps.openDetails(app); menuApp = null },
                onUninstall = { SystemActions.uninstall(this, app.packageName); menuApp = null },
            )
        }
    }

    companion object {
        const val EXTRA_TIME_UP_LABEL = "time_up_label"
        const val EXTRA_TIME_UP_MINUTES = "time_up_minutes"
    }
}
