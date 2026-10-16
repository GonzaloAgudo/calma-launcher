package com.gonzalo.calma.data

import android.content.Context
import android.content.pm.LauncherApps
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.Collator

/** Lista de apps instaladas, siempre al día gracias al callback de LauncherApps. */
class AppRepository(private val context: Context) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val _apps = MutableStateFlow<List<AppEntry>>(emptyList())
    val apps: StateFlow<List<AppEntry>> = _apps

    private var onLoaded: ((List<AppEntry>) -> Unit)? = null
    private var reloadJob: Job? = null

    private val callback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String?, user: UserHandle?) = reload()
        override fun onPackageAdded(packageName: String?, user: UserHandle?) = reload()
        override fun onPackageChanged(packageName: String?, user: UserHandle?) = reload()
        override fun onPackagesAvailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) = reload()
        override fun onPackagesUnavailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) = reload()
    }

    fun start(onLoaded: (List<AppEntry>) -> Unit) {
        this.onLoaded = onLoaded
        launcherApps.registerCallback(callback, Handler(Looper.getMainLooper()))
        reload()
    }

    fun reload() {
        reloadJob?.cancel()
        reloadJob = scope.launch {
            val list = withContext(Dispatchers.IO) { query() }
            _apps.value = list
            onLoaded?.invoke(list)
        }
    }

    private fun query(): List<AppEntry> {
        val collator = Collator.getInstance().apply { strength = Collator.PRIMARY }
        val mainUser = Process.myUserHandle()
        return launcherApps.profiles.flatMap { user ->
            val isMain = user == mainUser
            val suffix = if (isMain) "" else "@" + userManager.getSerialNumberForUser(user)
            launcherApps.getActivityList(null, user)
                .filter { it.componentName.packageName != context.packageName }
                .map { info ->
                    AppEntry(
                        key = info.componentName.flattenToShortString() + suffix,
                        label = info.label.toString().trim() + if (isMain) "" else " · trabajo",
                        packageName = info.componentName.packageName,
                        component = info.componentName,
                        user = user,
                    )
                }
        }.sortedWith(compareBy(collator) { it.label })
    }

    fun launch(app: AppEntry, bounds: Rect? = null): Boolean = try {
        launcherApps.startMainActivity(app.component, app.user, bounds, null)
        true
    } catch (e: Exception) {
        false
    }

    fun openDetails(app: AppEntry) {
        try {
            launcherApps.startAppDetailsActivity(app.component, app.user, null, null)
        } catch (_: Exception) {
        }
    }
}
