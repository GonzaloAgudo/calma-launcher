package com.gonzalo.calma.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay

object Calma {
    val Bg = Color(0xFF000000)
    val Surface = Color(0xFF111111)
    val Text = Color(0xFFEDEDED)
    val Dim = Color(0xFF8C8C8C)
    val Faint = Color(0xFF3C3C3C)
}

@Composable
fun CalmaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            background = Calma.Bg,
            surface = Calma.Bg,
            onBackground = Calma.Text,
            onSurface = Calma.Text,
            primary = Calma.Text,
            onPrimary = Calma.Bg,
        ),
        content = content,
    )
}

/** Toque sin ripple: el texto se atenúa mientras lo pulsas. Encaja con el estilo sin adornos. */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.pressable(
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    this
        .alpha(if (pressed) 0.45f else 1f)
        .combinedClickable(
            interactionSource = interaction,
            indication = null,
            onLongClick = onLongClick,
            onClick = onClick,
        )
}

/** Hora actual que se refresca cada [periodMs] solo mientras la pantalla está visible. */
@Composable
fun rememberNow(periodMs: Long = 1_000L): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now = System.currentTimeMillis()
                delay(periodMs - now % periodMs)
            }
        }
    }
    return now
}

/** Botón de texto con contorno fino. [strong] para la opción que queremos que elijas. */
@Composable
fun PillButton(text: String, strong: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Text(
        text = text,
        color = if (strong) Calma.Text else Calma.Dim,
        fontSize = 17.sp,
        fontWeight = if (strong) FontWeight.Normal else FontWeight.Light,
        modifier = modifier
            .border(1.dp, if (strong) Calma.Text else Calma.Faint, RoundedCornerShape(50))
            .pressable(onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 12.dp),
    )
}

fun minutesLeft(until: Long, now: Long): Long = ((until - now + 59_999L) / 60_000L).coerceAtLeast(0L)
