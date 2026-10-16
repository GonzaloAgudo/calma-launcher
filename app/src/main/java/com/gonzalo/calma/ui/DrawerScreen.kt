package com.gonzalo.calma.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gonzalo.calma.data.AppEntry
import com.gonzalo.calma.data.LauncherSettings
import java.text.Normalizer

@Composable
fun DrawerScreen(
    apps: List<AppEntry>,
    settings: LauncherSettings,
    onOpenApp: (AppEntry) -> Unit,
    onAppLongPress: (AppEntry) -> Unit,
    onClose: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var autoLaunched by remember { mutableStateOf<String?>(null) }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    val visible = remember(apps, settings.hidden) { apps.filter { it.key !in settings.hidden } }
    val results = remember(visible, query) { search(visible, query) }
    val focusOn = settings.focusActive()

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        keyboard?.show()
    }
    // Si al escribir solo queda una app, se abre sola.
    LaunchedEffect(results) {
        val only = results.singleOrNull()
        if (settings.autoLaunch && query.isNotBlank() && only != null && only.key != autoLaunched) {
            autoLaunched = only.key
            onOpenApp(only)
        }
    }

    // Tirar hacia abajo cuando la lista ya está arriba cierra el cajón.
    val currentOnClose by rememberUpdatedState(onClose)
    val closeThreshold = with(LocalDensity.current) { 110.dp.toPx() }
    val pullToClose = remember {
        object : NestedScrollConnection {
            var pulled = 0f
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput) {
                    if (available.y > 0f) {
                        pulled += available.y
                        if (pulled > closeThreshold) {
                            pulled = 0f
                            currentOnClose()
                        }
                    } else if (consumed.y != 0f) {
                        pulled = 0f
                    }
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                pulled = 0f
                return Velocity.Zero
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Calma.Bg)
            .systemBarsPadding()
            .imePadding()
            .padding(horizontal = 32.dp),
    ) {
        Spacer(Modifier.height(40.dp))
        Box {
            if (query.isEmpty()) {
                Text("buscar", color = Calma.Faint, fontSize = 24.sp, fontWeight = FontWeight.Light)
            }
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                cursorBrush = SolidColor(Calma.Text),
                textStyle = TextStyle(color = Calma.Text, fontSize = 24.sp, fontWeight = FontWeight.Light),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Go,
                ),
                keyboardActions = KeyboardActions(onGo = { results.firstOrNull()?.let(onOpenApp) }),
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
            )
        }
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Calma.Faint))

        if (results.isEmpty()) {
            Text(
                if (query.isBlank()) "no hay apps" else "nada por aquí",
                color = Calma.Faint,
                fontSize = 16.sp,
                modifier = Modifier.padding(top = 24.dp),
            )
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().nestedScroll(pullToClose),
            contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
        ) {
            items(results, key = { it.key }) { app ->
                val distracting = app.key in settings.distracting
                Text(
                    text = app.label,
                    color = when {
                        distracting && focusOn -> Calma.Faint
                        distracting -> Calma.Dim
                        else -> Calma.Text
                    },
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Light,
                    maxLines = 1,
                    modifier = Modifier
                        .fillMaxWidth()
                        .pressable(onLongClick = { onAppLongPress(app) }) { onOpenApp(app) }
                        .padding(vertical = 11.dp),
                )
            }
        }
    }
}

private fun normalize(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .lowercase()

/** Coincidencias por nombre sin tildes; las que empiezan por el texto van primero. */
private fun search(apps: List<AppEntry>, query: String): List<AppEntry> {
    val q = normalize(query.trim())
    if (q.isEmpty()) return apps
    val matches = apps.filter { normalize(it.label).contains(q) }
    val (starts, rest) = matches.partition { label ->
        normalize(label.label).let { it.startsWith(q) || it.split(' ').any { word -> word.startsWith(q) } }
    }
    return starts + rest
}
