package com.gonzalo.calma.gestures

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.app.ActivityOptions
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.database.ContentObserver
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.PointF
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import androidx.core.content.ContextCompat
import com.gonzalo.calma.R
import com.gonzalo.calma.ui.MainActivity

/**
 * Navegación por gestos propia. HyperOS solo hace bien los gestos con su launcher, así que aquí
 * se tapan sus zonas de gestos con franjas invisibles y se hace lo mismo a mano:
 * abajo = inicio (mantener = recientes, lateral = app anterior), bordes = atrás.
 */
class GestureService : AccessibilityService(), EdgeView.Callbacks {

    private lateinit var wm: WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private val edges = LinkedHashMap<Edge, EdgeView>()
    private var indicator: BackIndicatorView? = null
    private var active = true

    private var homePackages = emptySet<String>()
    private val launchable = HashMap<String, Boolean>()
    private val recentApps = ArrayDeque<String>()
    private var foreground: String? = null

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF) setActive(false) else refreshActive()
        }
    }

    private val navModeObserver = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) = refreshActive()
    }

    private val restoreTouch = Runnable { refreshActive() }

    override fun onServiceConnected() {
        wm = getSystemService(WindowManager::class.java)
        homePackages = queryHomePackages()
        val bounds = screenBounds()
        Edge.entries.forEach { edge ->
            val view = EdgeView(this, edge, this)
            wm.addView(view, edgeParams(edge, bounds, touchable = true))
            edges[edge] = view
        }
        indicator = BackIndicatorView(this).also {
            it.visibility = View.GONE
            wm.addView(it, indicatorParams(Edge.LEFT, 0f))
        }
        ContextCompat.registerReceiver(
            this,
            screenReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        contentResolver.registerContentObserver(Settings.Secure.getUriFor(NAV_MODE), false, navModeObserver)
        contentResolver.registerContentObserver(Settings.Global.getUriFor(FORCE_FSG), false, navModeObserver)
        Log.i(TAG, "conectado · ${navState(this)}")
        refreshActive()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        try {
            unregisterReceiver(screenReceiver)
        } catch (_: Exception) {
        }
        contentResolver.unregisterContentObserver(navModeObserver)
        (edges.values + listOfNotNull(indicator)).forEach {
            try {
                wm.removeView(it)
            } catch (_: Exception) {
            }
        }
        edges.clear()
        super.onDestroy()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val bounds = screenBounds()
        edges.forEach { (edge, view) -> wm.updateViewLayout(view, edgeParams(edge, bounds, active)) }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg in homePackages || pkg == packageName) {
            foreground = pkg
            if (pkg != packageName) onOtherHomeShown(event.className?.toString())
            return
        }
        if (!isLaunchable(pkg)) return // diálogos del sistema, teclado, panel de notificaciones...
        foreground = pkg
        recentApps.remove(pkg)
        recentApps.addFirst(pkg)
        while (recentApps.size > 8) recentApps.removeLast()
    }

    override fun onInterrupt() {}

    // --- Calma encima del launcher del sistema ---------------------------------------------

    private var lastTakeover = 0L

    /**
     * Si el launcher predeterminado sigue siendo el de Xiaomi (para que sus gestos funcionen bien),
     * cada vez que aparece su pantalla de inicio ponemos Calma encima, sin animación.
     */
    private fun onOtherHomeShown(className: String?) {
        refreshActive()
        if (!resources.getBoolean(R.bool.launcher_enabled)) return
        val home = defaultHomeActivity() ?: return
        Log.d(TAG, "inicio del sistema: $className (predeterminado ${home.className})")
        if (home.packageName == packageName || className != home.className) return
        val now = System.currentTimeMillis()
        if (now - lastTakeover < 400) return
        lastTakeover = now
        val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            startActivity(intent, ActivityOptions.makeCustomAnimation(this, 0, 0).toBundle())
        } catch (e: Exception) {
            Log.w(TAG, "no se pudo poner Calma encima", e)
        }
    }

    private fun defaultHomeActivity(): ComponentName? {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val info = packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo ?: return null
        if (info.packageName == "android") return null // no hay predeterminado: sale el selector
        return ComponentName(info.packageName, info.name)
    }

    // --- Gestos -------------------------------------------------------------------------------

    override fun onAction(action: NavAction) {
        Log.d(TAG, "gesto: $action")
        when (action) {
            NavAction.HOME -> performGlobalAction(GLOBAL_ACTION_HOME)
            NavAction.BACK -> performGlobalAction(GLOBAL_ACTION_BACK)
            NavAction.RECENTS -> performGlobalAction(GLOBAL_ACTION_RECENTS)
            NavAction.SWITCH -> switchToPreviousApp()
        }
    }

    override fun onBackDrag(edge: Edge, rawY: Float, progress: Float) {
        val view = indicator ?: return
        if (progress < 0f) {
            view.visibility = View.GONE
            return
        }
        if (view.visibility != View.VISIBLE) {
            view.edge = edge
            wm.updateViewLayout(view, indicatorParams(edge, rawY))
            view.visibility = View.VISIBLE
        }
        view.progress = progress
    }

    /** Devuelve a la app el toque que cayó en la franja: la quitamos un momento y lo repetimos. */
    override fun onPassThrough(view: EdgeView, stroke: List<PointF>, durationMs: Long) {
        if (stroke.isEmpty()) return
        Log.d(TAG, "toque devuelto a la app (${view.edge}, ${stroke.size} puntos, $durationMs ms)")
        setTouchable(view, false)
        val path = Path().apply {
            moveTo(stroke[0].x.coerceAtLeast(0f), stroke[0].y.coerceAtLeast(0f))
            stroke.drop(1).forEach { lineTo(it.x.coerceAtLeast(0f), it.y.coerceAtLeast(0f)) }
        }
        val duration = durationMs.coerceIn(1L, 3_000L)
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, duration))
            .build()
        handler.removeCallbacks(restoreTouch)
        handler.postDelayed(restoreTouch, duration + 600)
        // Damos un instante a que el sistema aplique el cambio antes de repetir el toque.
        handler.postDelayed({
            val sent = dispatchGesture(gesture, object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription) = restoreSoon()
                override fun onCancelled(gestureDescription: GestureDescription) = restoreSoon()
            }, handler)
            if (!sent) restoreSoon()
        }, 40)
    }

    private fun restoreSoon() {
        handler.removeCallbacks(restoreTouch)
        handler.postDelayed(restoreTouch, 60)
    }

    private fun switchToPreviousApp() {
        val target = if (foreground == recentApps.firstOrNull()) recentApps.getOrNull(1) else recentApps.firstOrNull()
        val intent = target?.let { packageManager.getLaunchIntentForPackage(it) } ?: return
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val options = ActivityOptions.makeCustomAnimation(this, android.R.anim.slide_in_left, android.R.anim.slide_out_right)
        try {
            startActivity(intent, options.toBundle())
        } catch (_: Exception) {
        }
    }

    // --- Estado ------------------------------------------------------------------------------

    /**
     * Las franjas de gestos propias solo hacen falta con Calma como launcher predeterminado y el
     * sistema en modo gestos. Con el launcher de Xiaomi de predeterminado, mandan sus gestos.
     */
    private fun refreshActive() {
        keepGestureMode(this)
        val locked = getSystemService(KeyguardManager::class.java).isKeyguardLocked
        val calmaIsDefault = defaultHomeActivity()?.packageName == packageName
        setActive(!locked && calmaIsDefault && systemInGestureMode(this))
    }

    private fun setActive(value: Boolean) {
        if (value != active) Log.i(TAG, if (value) "activo · ${navState(this)}" else "en pausa · ${navState(this)}")
        active = value
        edges.values.forEach { setTouchable(it, value) }
    }

    private fun setTouchable(view: EdgeView, touchable: Boolean) {
        val params = view.layoutParams as? LayoutParams ?: return
        val flags = if (touchable) params.flags and LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        else params.flags or LayoutParams.FLAG_NOT_TOUCHABLE
        if (flags == params.flags) return
        params.flags = flags
        try {
            wm.updateViewLayout(view, params)
        } catch (_: Exception) {
        }
    }

    private fun isLaunchable(pkg: String): Boolean =
        launchable.getOrPut(pkg) { packageManager.getLaunchIntentForPackage(pkg) != null }

    private fun queryHomePackages(): Set<String> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return packageManager.queryIntentActivities(intent, 0).map { it.activityInfo.packageName }.toSet()
    }

    // --- Ventanas ----------------------------------------------------------------------------

    private fun screenBounds(): Rect =
        if (Build.VERSION.SDK_INT >= 30) wm.maximumWindowMetrics.bounds
        else Rect(0, 0, resources.displayMetrics.widthPixels, resources.displayMetrics.heightPixels)

    private fun dp(value: Float) = (value * resources.displayMetrics.density).toInt()

    private fun edgeParams(edge: Edge, bounds: Rect, touchable: Boolean): LayoutParams {
        val bottomHeight = dp(BOTTOM_DP)
        val width = if (edge == Edge.BOTTOM) LayoutParams.MATCH_PARENT else dp(SIDE_DP)
        val height = if (edge == Edge.BOTTOM) bottomHeight else (bounds.height() * SIDE_FRACTION).toInt()
        return baseParams(width, height, if (touchable) 0 else LayoutParams.FLAG_NOT_TOUCHABLE).apply {
            gravity = when (edge) {
                Edge.BOTTOM -> Gravity.BOTTOM
                Edge.LEFT -> Gravity.BOTTOM or Gravity.LEFT
                Edge.RIGHT -> Gravity.BOTTOM or Gravity.RIGHT
            }
            y = if (edge == Edge.BOTTOM) 0 else bottomHeight
        }
    }

    private fun indicatorParams(edge: Edge, rawY: Float): LayoutParams =
        baseParams(dp(BackIndicatorView.WIDTH_DP), dp(BackIndicatorView.HEIGHT_DP), LayoutParams.FLAG_NOT_TOUCHABLE).apply {
            gravity = Gravity.TOP or if (edge == Edge.LEFT) Gravity.LEFT else Gravity.RIGHT
            y = (rawY - dp(BackIndicatorView.HEIGHT_DP) / 2f).toInt().coerceAtLeast(0)
        }

    private fun baseParams(width: Int, height: Int, extraFlags: Int) = LayoutParams(
        width,
        height,
        LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        LayoutParams.FLAG_NOT_FOCUSABLE or
            LayoutParams.FLAG_NOT_TOUCH_MODAL or
            LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            extraFlags,
        PixelFormat.TRANSLUCENT,
    ).apply {
        layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        if (Build.VERSION.SDK_INT >= 30) fitInsetsTypes = 0
    }

    companion object {
        private const val TAG = "CalmaGestos"
        private const val NAV_MODE = "navigation_mode"
        /** Interruptor de "gestos a pantalla completa" de MIUI/HyperOS. */
        private const val FORCE_FSG = "force_fsg_nav_bar"
        private const val BOTTOM_DP = 18f
        private const val SIDE_DP = 20f
        private const val SIDE_FRACTION = 0.72f

        /** Sin barra de botones: los gestos de MIUI (o los nuestros) son los que mandan. */
        fun systemInGestureMode(context: Context): Boolean {
            val fsg = readInt { Settings.Global.getInt(context.contentResolver, FORCE_FSG) }
            val nav = readInt { Settings.Secure.getInt(context.contentResolver, NAV_MODE) }
            return fsg == 1 || nav == 2
        }

        /** Con WRITE_SECURE_SETTINGS (se concede una vez por adb) podemos mantener el modo gestos. */
        fun canKeepGestureMode(context: Context): Boolean =
            context.checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

        /** HyperOS vuelve a poner los botones cuando el launcher no es el suyo: lo deshacemos. */
        fun keepGestureMode(context: Context) {
            if (!canKeepGestureMode(context)) return
            if (readInt { Settings.Global.getInt(context.contentResolver, FORCE_FSG) } == 1) return
            try {
                Settings.Global.putInt(context.contentResolver, FORCE_FSG, 1)
                Log.i(TAG, "modo gestos restaurado")
            } catch (e: Exception) {
                Log.w(TAG, "no se pudo restaurar el modo gestos", e)
            }
        }

        private fun navState(context: Context): String {
            val fsg = readInt { Settings.Global.getInt(context.contentResolver, FORCE_FSG) }
            val nav = readInt { Settings.Secure.getInt(context.contentResolver, NAV_MODE) }
            return "force_fsg_nav_bar=$fsg navigation_mode=$nav permiso=${canKeepGestureMode(context)}"
        }

        private inline fun readInt(block: () -> Int): Int? = try {
            block()
        } catch (_: Exception) {
            null
        }

        fun isEnabled(context: Context): Boolean {
            val enabled = Settings.Secure.getString(
                context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val me = ComponentName(context, GestureService::class.java)
            return enabled.split(':').any { ComponentName.unflattenFromString(it) == me }
        }
    }
}
