package com.gonzalo.calma.ui

import android.text.format.DateFormat
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import com.gonzalo.calma.calma
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gonzalo.calma.data.AppEntry
import com.gonzalo.calma.data.LauncherSettings
import com.gonzalo.calma.data.ScreenTime
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    settings: LauncherSettings,
    favorites: List<AppEntry>,
    screenTimeMs: Long?,
    onOpenApp: (AppEntry) -> Unit,
    onAppLongPress: (AppEntry) -> Unit,
    onOpenDrawer: () -> Unit,
    onOpenSettings: () -> Unit,
    onSwipeDown: () -> Unit,
    onClock: () -> Unit,
    onDate: () -> Unit,
    onPhone: () -> Unit,
    onCamera: () -> Unit,
) {
    val now = rememberNow()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                var total = 0f
                val threshold = 80.dp.toPx()
                detectVerticalDragGestures(
                    onDragStart = { total = 0f },
                    onVerticalDrag = { _, dy -> total += dy },
                    onDragEnd = {
                        if (total < -threshold) onOpenDrawer()
                        else if (total > threshold) onSwipeDown()
                    },
                )
            }
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onLongClick = onOpenSettings,
                onClick = {},
            )
            .systemBarsPadding()
            .padding(horizontal = 32.dp),
    ) {
        Column(Modifier.fillMaxSize()) {
            Spacer(Modifier.height(56.dp))
            Clock(now, onClock, onDate)

            if (settings.focusActive(now)) {
                Spacer(Modifier.height(14.dp))
                Text(
                    "modo foco · quedan ${minutesLeft(settings.focusUntil, now)} min",
                    color = Calma.Text,
                    fontSize = 14.sp,
                )
            }
            if (screenTimeMs != null) {
                Spacer(Modifier.height(6.dp))
                Text("${ScreenTime.format(screenTimeMs)} de pantalla hoy", color = Calma.Dim, fontSize = 14.sp)
            }

            Column(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.Center,
            ) {
                if (favorites.isEmpty()) {
                    Text(
                        "desliza hacia arriba para ver tus apps\n\nmantén pulsada una app para traerla aquí\n\nmantén pulsado el fondo para los ajustes",
                        color = Calma.Faint,
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                    )
                } else {
                    favorites.forEach { app ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .pressable(onLongClick = { onAppLongPress(app) }) { onOpenApp(app) }
                                .padding(vertical = 10.dp),
                        ) {
                            if (settings.showIcons) {
                                AppIcon(app, size = 30.dp)
                                Spacer(Modifier.width(18.dp))
                            }
                            Text(
                                text = app.label,
                                color = Calma.Text,
                                fontSize = 27.sp,
                                fontWeight = FontWeight.Light,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("teléfono", color = Calma.Dim, fontSize = 15.sp,
                    modifier = Modifier.pressable(onClick = onPhone).padding(vertical = 12.dp))
                Text("cámara", color = Calma.Dim, fontSize = 15.sp,
                    modifier = Modifier.pressable(onClick = onCamera).padding(vertical = 12.dp))
            }
        }
    }
}

@Composable
private fun AppIcon(app: AppEntry, size: Dp) {
    val context = LocalContext.current
    val sizePx = with(LocalDensity.current) { size.roundToPx() }
    val icon by produceState<ImageBitmap?>(null, app.key, sizePx) {
        value = context.calma.icons.load(app, sizePx, Calma.Text.toArgb())
    }
    Box(Modifier.size(size)) {
        icon?.let { Image(it, contentDescription = null, modifier = Modifier.size(size)) }
    }
}

@Composable
private fun Clock(now: Long, onClock: () -> Unit, onDate: () -> Unit) {
    val context = LocalContext.current
    val locale = Locale.getDefault()
    val is24h = DateFormat.is24HourFormat(context)
    val timeFormat = remember(is24h) { SimpleDateFormat(if (is24h) "HH:mm" else "h:mm", locale) }
    val dateFormat = remember(locale) {
        SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM"), locale)
    }
    val date = Date(now)
    Text(
        text = timeFormat.format(date),
        color = Calma.Text,
        fontSize = 76.sp,
        fontWeight = FontWeight.Thin,
        modifier = Modifier.pressable(onClick = onClock),
    )
    Text(
        text = dateFormat.format(date),
        color = Calma.Dim,
        fontSize = 17.sp,
        fontWeight = FontWeight.Light,
        modifier = Modifier.pressable(onClick = onDate).padding(vertical = 2.dp),
    )
}
