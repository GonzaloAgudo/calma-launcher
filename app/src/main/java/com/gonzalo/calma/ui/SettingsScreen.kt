package com.gonzalo.calma.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.gonzalo.calma.data.AppEntry
import com.gonzalo.calma.data.LauncherSettings
import com.gonzalo.calma.data.ScreenTime
import com.gonzalo.calma.data.SettingsStore

private enum class Page { Main, Favorites, Distracting, Hidden }

enum class GestureStatus { OFF, NEEDS_SYSTEM, ON }

private val PAUSE_OPTIONS = listOf(5, 10, 20, 30)
private val FOCUS_OPTIONS = listOf(25, 50, 90)

@Composable
fun SettingsScreen(
    settings: LauncherSettings,
    apps: List<AppEntry>,
    usageToday: Map<String, Long>,
    isDefaultLauncher: Boolean,
    hasUsageAccess: Boolean,
    gestureStatus: GestureStatus,
    onGestures: () -> Unit,
    onHomeSettings: () -> Unit,
    onUpdate: ((LauncherSettings) -> LauncherSettings) -> Unit,
    onMakeDefault: () -> Unit,
    onUsageAccess: () -> Unit,
    onSystemSettings: () -> Unit,
    onStartFocus: (minutes: Int) -> Unit,
) {
    var page by remember { mutableStateOf(Page.Main) }
    var confirmFocus by remember { mutableStateOf<Int?>(null) }
    var gestureHelp by remember { mutableStateOf(false) }
    BackHandler(enabled = page != Page.Main) { page = Page.Main }

    val byKey = remember(apps) { apps.associateBy { it.key } }
    val now = rememberNow(30_000L)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Calma.Bg)
            .systemBarsPadding()
            .padding(horizontal = 32.dp),
        contentPadding = PaddingValues(top = 40.dp, bottom = 40.dp),
    ) {
        when (page) {
            Page.Main -> mainPage(
                settings, apps, usageToday, isDefaultLauncher, hasUsageAccess, gestureStatus, now,
                onUpdate,
                onGestures = { if (gestureStatus == GestureStatus.NEEDS_SYSTEM) gestureHelp = true else onGestures() },
                onMakeDefault, onUsageAccess, onSystemSettings,
                onFocus = { confirmFocus = it },
                onPage = { page = it },
            )

            Page.Favorites -> {
                title("apps de inicio")
                hint("se muestran en este orden · máximo ${SettingsStore.MAX_FAVORITES}")
                val favorites = settings.favorites.mapNotNull { byKey[it] }
                items(favorites, key = { "fav-" + it.key }) { app ->
                    val index = settings.favorites.indexOf(app.key)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(app.label, color = Calma.Text, fontSize = 19.sp, fontWeight = FontWeight.Light,
                            maxLines = 1, modifier = Modifier.weight(1f).padding(vertical = 12.dp))
                        SmallAction("↑") { onUpdate { it.copy(favorites = it.favorites.move(index, -1)) } }
                        SmallAction("↓") { onUpdate { it.copy(favorites = it.favorites.move(index, 1)) } }
                        SmallAction("×") { onUpdate { it.copy(favorites = it.favorites - app.key) } }
                    }
                }
                if (settings.favorites.size < SettingsStore.MAX_FAVORITES) {
                    section("añadir")
                    val candidates = apps.filter { it.key !in settings.favorites && it.key !in settings.hidden }
                    items(candidates, key = { "add-" + it.key }) { app ->
                        AppRow(app.label, checked = null) {
                            onUpdate { it.copy(favorites = it.favorites + app.key) }
                        }
                    }
                }
            }

            Page.Distracting -> {
                title("apps distractoras")
                val locked = settings.focusActive(now)
                hint(
                    if (locked) "en modo foco solo puedes añadir, no quitar"
                    else "antes de abrirlas tendrás que esperar y elegir cuánto tiempo"
                )
                val sorted = apps.filter { it.key !in settings.hidden }
                    .sortedByDescending { it.key in settings.distracting }
                items(sorted, key = { "dis-" + it.key }) { app ->
                    val on = app.key in settings.distracting
                    AppRow(app.label, checked = on) {
                        if (!(on && locked)) {
                            onUpdate { it.copy(distracting = if (on) it.distracting - app.key else it.distracting + app.key) }
                        }
                    }
                }
            }

            Page.Hidden -> {
                title("apps ocultas")
                hint("no aparecen en la lista ni en el buscador · toca una para mostrarla")
                val hidden = apps.filter { it.key in settings.hidden }
                if (hidden.isEmpty()) item { Text("ninguna", color = Calma.Faint, fontSize = 16.sp) }
                items(hidden, key = { "hid-" + it.key }) { app ->
                    AppRow(app.label, checked = null) {
                        onUpdate { it.copy(hidden = it.hidden - app.key) }
                    }
                }
            }
        }
    }

    if (gestureHelp) {
        ConfirmDialog(
            text = "con calma como launcher predeterminado, hyperos pone la barra de botones.\n\n" +
                "elige el launcher de xiaomi como predeterminado: sus gestos funcionarán bien y " +
                "calma se pondrá encima solo cada vez que vuelvas al inicio.",
            confirm = "cambiar",
            onConfirm = {
                gestureHelp = false
                onHomeSettings()
            },
            onDismiss = { gestureHelp = false },
        )
    }

    confirmFocus?.let { minutes ->
        ConfirmDialog(
            text = "modo foco durante $minutes min.\n\nlas apps distractoras quedarán bloqueadas y no se puede cancelar.",
            confirm = "empezar",
            onConfirm = {
                confirmFocus = null
                onStartFocus(minutes)
            },
            onDismiss = { confirmFocus = null },
        )
    }
}

private fun LazyListScope.mainPage(
    settings: LauncherSettings,
    apps: List<AppEntry>,
    usageToday: Map<String, Long>,
    isDefaultLauncher: Boolean,
    hasUsageAccess: Boolean,
    gestureStatus: GestureStatus,
    now: Long,
    onUpdate: ((LauncherSettings) -> LauncherSettings) -> Unit,
    onGestures: () -> Unit,
    onMakeDefault: () -> Unit,
    onUsageAccess: () -> Unit,
    onSystemSettings: () -> Unit,
    onFocus: (Int) -> Unit,
    onPage: (Page) -> Unit,
) {
    title("ajustes")
    if (!isDefaultLauncher && gestureStatus == GestureStatus.OFF) {
        item {
            PillButton("usar calma como launcher", strong = true, modifier = Modifier.padding(bottom = 12.dp), onClick = onMakeDefault)
        }
    }

    section("navegación")
    item {
        val value = when (gestureStatus) {
            GestureStatus.ON -> "activos"
            GestureStatus.NEEDS_SYSTEM -> "en pausa"
            GestureStatus.OFF -> "activar"
        }
        SettingRow("gestos de calma", value, onClick = onGestures)
    }

    section("modo foco")
    item {
        if (settings.focusActive(now)) {
            Text("activo · quedan ${minutesLeft(settings.focusUntil, now)} min", color = Calma.Text, fontSize = 18.sp,
                modifier = Modifier.padding(vertical = 10.dp))
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                FOCUS_OPTIONS.forEach { minutes -> PillButton("$minutes min") { onFocus(minutes) } }
            }
        }
    }

    section("pausa consciente")
    item {
        SettingRow("espera antes de abrir", "${settings.pauseSeconds} s") {
            val next = PAUSE_OPTIONS[(PAUSE_OPTIONS.indexOf(settings.pauseSeconds) + 1) % PAUSE_OPTIONS.size]
            onUpdate { it.copy(pauseSeconds = next) }
        }
    }
    item {
        val count = apps.count { it.key in settings.distracting }
        SettingRow("apps distractoras", "$count") { onPage(Page.Distracting) }
    }

    section("inicio")
    item { SettingRow("apps de inicio", "${settings.favorites.size}/${SettingsStore.MAX_FAVORITES}") { onPage(Page.Favorites) } }
    item {
        SettingRow("iconos", if (settings.showIcons) "sí" else "no") {
            onUpdate { it.copy(showIcons = !it.showIcons) }
        }
    }
    item {
        if (hasUsageAccess) {
            SettingRow("tiempo de pantalla", if (settings.showScreenTime) "sí" else "no") {
                onUpdate { it.copy(showScreenTime = !it.showScreenTime) }
            }
        } else {
            SettingRow("tiempo de pantalla", "dar permiso", onClick = onUsageAccess)
        }
    }

    section("buscador")
    item {
        SettingRow("abrir si solo queda una", if (settings.autoLaunch) "sí" else "no") {
            onUpdate { it.copy(autoLaunch = !it.autoLaunch) }
        }
    }
    item { SettingRow("apps ocultas", "${settings.hidden.size}") { onPage(Page.Hidden) } }

    if (usageToday.isNotEmpty()) {
        section("hoy")
        val labels = apps.associate { it.packageName to it.label }
        val top = usageToday.entries.sortedByDescending { it.value }.take(6)
        items(top, key = { "use-" + it.key }) { (pkg, ms) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                Text(labels[pkg] ?: pkg, color = Calma.Dim, fontSize = 16.sp, maxLines = 1, modifier = Modifier.weight(1f))
                Text(ScreenTime.format(ms), color = Calma.Dim, fontSize = 16.sp)
            }
        }
    }

    section("otros")
    item { SettingRow("ajustes del sistema", "", onClick = onSystemSettings) }
    item {
        Text("calma 1.0", color = Calma.Faint, fontSize = 13.sp, modifier = Modifier.padding(top = 32.dp))
    }
}

private fun LazyListScope.title(text: String) = item {
    Text(text, color = Calma.Text, fontSize = 36.sp, fontWeight = FontWeight.Thin, modifier = Modifier.padding(bottom = 20.dp))
}

private fun LazyListScope.hint(text: String) = item {
    Text(text, color = Calma.Dim, fontSize = 14.sp, modifier = Modifier.padding(bottom = 16.dp))
}

private fun LazyListScope.section(text: String) = item {
    Text(text.uppercase(), color = Calma.Faint, fontSize = 12.sp, letterSpacing = 1.5.sp,
        modifier = Modifier.padding(top = 28.dp, bottom = 4.dp))
}

@Composable
private fun SettingRow(label: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().pressable(onClick = onClick).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Calma.Text, fontSize = 18.sp, fontWeight = FontWeight.Light, modifier = Modifier.weight(1f))
        Text(value, color = Calma.Dim, fontSize = 16.sp)
    }
}

@Composable
private fun AppRow(label: String, checked: Boolean?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().pressable(onClick = onClick).padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = if (checked == false) Calma.Dim else Calma.Text, fontSize = 18.sp,
            fontWeight = FontWeight.Light, maxLines = 1, modifier = Modifier.weight(1f))
        when (checked) {
            true -> Text("●", color = Calma.Text, fontSize = 14.sp)
            false -> Text("○", color = Calma.Faint, fontSize = 14.sp)
            null -> Text("+", color = Calma.Dim, fontSize = 18.sp)
        }
    }
}

@Composable
private fun SmallAction(text: String, onClick: () -> Unit) {
    Text(text, color = Calma.Dim, fontSize = 20.sp,
        modifier = Modifier.pressable(onClick = onClick).padding(horizontal = 10.dp, vertical = 8.dp))
}

@Composable
private fun ConfirmDialog(text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(Calma.Surface, RoundedCornerShape(24.dp))
                .padding(28.dp),
        ) {
            Text(text, color = Calma.Text, fontSize = 17.sp, fontWeight = FontWeight.Light, lineHeight = 23.sp)
            Spacer(Modifier.height(28.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                PillButton("cancelar", onClick = onDismiss)
                Spacer(Modifier.width(10.dp))
                PillButton(confirm, strong = true, onClick = onConfirm)
            }
        }
    }
}

private fun List<String>.move(index: Int, delta: Int): List<String> {
    val target = index + delta
    if (index !in indices || target !in indices) return this
    return toMutableList().apply { add(target, removeAt(index)) }
}
