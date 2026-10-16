package com.gonzalo.calma.util

import android.annotation.SuppressLint
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import com.gonzalo.calma.gestures.GestureService

/** Atajos a cosas del sistema. Todo con try/catch: cada fabricante tiene sus rarezas. */
object SystemActions {

    fun isDefaultLauncher(context: Context): Boolean {
        val roles = context.getSystemService(RoleManager::class.java)
        return roles.isRoleAvailable(RoleManager.ROLE_HOME) && roles.isRoleHeld(RoleManager.ROLE_HOME)
    }

    fun homeRoleIntent(context: Context): Intent? {
        val roles = context.getSystemService(RoleManager::class.java)
        return if (roles.isRoleAvailable(RoleManager.ROLE_HOME)) {
            roles.createRequestRoleIntent(RoleManager.ROLE_HOME)
        } else {
            null
        }
    }

    fun openHomeSettings(context: Context) {
        if (!start(context, Intent(Settings.ACTION_HOME_SETTINGS))) start(context, Intent(Settings.ACTION_SETTINGS))
    }

    @SuppressLint("WrongConstant")
    fun expandNotifications(context: Context) {
        try {
            val service = context.getSystemService("statusbar")
            Class.forName("android.app.StatusBarManager")
                .getMethod("expandNotificationsPanel")
                .invoke(service)
        } catch (_: Exception) {
        }
    }

    fun openAlarms(context: Context) = start(context, Intent(AlarmClock.ACTION_SHOW_ALARMS))

    fun openCalendar(context: Context) {
        val selector = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR)
        if (!start(context, selector)) {
            start(context, Intent(Intent.ACTION_VIEW, Uri.parse("content://com.android.calendar/time/")))
        }
    }

    fun openDialer(context: Context) = start(context, Intent(Intent.ACTION_DIAL))

    fun openCamera(context: Context) = start(context, Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))

    fun openUsageAccess(context: Context) = start(context, Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))

    fun openGestureSettings(context: Context) {
        val component = ComponentName(context, GestureService::class.java)
        val details = Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS")
            .putExtra(Intent.EXTRA_COMPONENT_NAME, component.flattenToString())
        if (!start(context, details)) start(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    fun openSystemSettings(context: Context) = start(context, Intent(Settings.ACTION_SETTINGS))

    fun uninstall(context: Context, packageName: String) =
        start(context, Intent(Intent.ACTION_DELETE, Uri.fromParts("package", packageName, null)))

    fun start(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: Exception) {
        false
    }

    fun toast(context: Context, text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
}
