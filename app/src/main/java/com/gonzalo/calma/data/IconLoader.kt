package com.gonzalo.calma.data

import android.content.Context
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Iconos en estilo oscuro y minimalista:
 * - si la app trae icono monocromo (los "iconos temáticos" de Android 13+), se pinta ese glifo en gris claro;
 * - si no, el icono normal en escala de grises y algo atenuado, para que no grite.
 */
class IconLoader(context: Context) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val density = context.resources.displayMetrics.densityDpi
    private val cache = LruCache<String, ImageBitmap>(64)

    suspend fun load(app: AppEntry, sizePx: Int, tint: Int): ImageBitmap? {
        val cacheKey = "${app.key}:$sizePx:$tint"
        cache.get(cacheKey)?.let { return it }
        return withContext(Dispatchers.IO) {
            val info = try {
                launcherApps.getActivityList(app.packageName, app.user)
                    .firstOrNull { it.componentName == app.component }
            } catch (_: Exception) {
                null
            } ?: return@withContext null
            val icon = info.getIcon(density) ?: return@withContext null
            render(icon, sizePx, tint).asImageBitmap().also { cache.put(cacheKey, it) }
        }
    }

    fun clear() = cache.evictAll()

    private fun render(icon: Drawable, size: Int, tint: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val monochrome = if (Build.VERSION.SDK_INT >= 33 && icon is AdaptiveIconDrawable) icon.monochrome else null
        if (monochrome != null) {
            // Las capas adaptativas miden 108dp y solo se ven los 72dp centrales: se amplían 1,5x.
            val pad = size / 4
            monochrome.setBounds(-pad, -pad, size + pad, size + pad)
            monochrome.mutate().colorFilter = PorterDuffColorFilter(tint, PorterDuff.Mode.SRC_IN)
            monochrome.draw(canvas)
        } else {
            val inset = size / 12
            icon.setBounds(inset, inset, size - inset, size - inset)
            icon.mutate().colorFilter = ColorMatrixColorFilter(GRAYSCALE_DIMMED)
            icon.draw(canvas)
        }
        return bitmap
    }

    private companion object {
        val GRAYSCALE_DIMMED = ColorMatrix().apply {
            setSaturation(0f)
            postConcat(ColorMatrix().apply { setScale(0.75f, 0.75f, 0.75f, 1f) })
        }
    }
}
