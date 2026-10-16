package com.gonzalo.calma.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gonzalo.calma.data.AppEntry
import kotlin.math.ceil

private val SESSION_OPTIONS = listOf(1, 5, 15)

/** La pausa antes de abrir una app distractora: esperas, y luego eliges cuánto tiempo. */
@Composable
fun PauseScreen(
    app: AppEntry,
    attempt: Int,
    seconds: Int,
    onChoose: (minutes: Int) -> Unit,
    onCancel: () -> Unit,
) {
    val progress = remember { Animatable(0f) }
    var done by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(seconds * 1000, easing = LinearEasing))
        done = true
    }
    val remaining = ceil(seconds * (1f - progress.value)).toInt()

    FullScreen {
        Text(app.label, color = Calma.Text, fontSize = 32.sp, fontWeight = FontWeight.Light, textAlign = TextAlign.Center)
        Spacer(Modifier.height(10.dp))
        Text(
            if (attempt <= 1) "primera vez hoy" else "es la $attempt.ª vez que intentas abrirla hoy",
            color = Calma.Dim,
            fontSize = 15.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(56.dp))
        Box(Modifier.size(170.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 2.dp.toPx()
                drawCircle(Calma.Faint, style = Stroke(stroke))
                drawArc(
                    color = Calma.Text,
                    startAngle = -90f,
                    sweepAngle = 360f * progress.value,
                    useCenter = false,
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
            Text(
                if (done) "·" else "$remaining",
                color = Calma.Text,
                fontSize = 52.sp,
                fontWeight = FontWeight.Thin,
            )
        }
        Spacer(Modifier.height(20.dp))
        Text(
            if (done) "¿cuánto tiempo, de verdad?" else "respira hondo",
            color = Calma.Dim,
            fontSize = 16.sp,
        )
        Spacer(Modifier.height(28.dp))
        Box(Modifier.height(52.dp), contentAlignment = Alignment.Center) {
            AnimatedVisibility(visible = done, enter = fadeIn()) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SESSION_OPTIONS.forEach { minutes ->
                        PillButton("$minutes min") { onChoose(minutes) }
                    }
                }
            }
        }
        Spacer(Modifier.height(48.dp))
        PillButton("mejor no", strong = true, onClick = onCancel)
    }
}

/** Con el modo foco activo, las apps distractoras directamente no se abren. */
@Composable
fun BlockedScreen(app: AppEntry, focusUntil: Long, onBack: () -> Unit) {
    val now = rememberNow()
    FullScreen {
        Text(app.label, color = Calma.Text, fontSize = 32.sp, fontWeight = FontWeight.Light, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        Text("estás en modo foco", color = Calma.Dim, fontSize = 17.sp)
        Spacer(Modifier.height(6.dp))
        Text("quedan ${minutesLeft(focusUntil, now)} min · puede esperar", color = Calma.Dim, fontSize = 15.sp)
        Spacer(Modifier.height(64.dp))
        PillButton("volver", strong = true, onClick = onBack)
    }
}

/** Se acabó el tiempo que te diste. */
@Composable
fun TimeUpScreen(label: String, minutes: Int, onBack: () -> Unit) {
    FullScreen {
        Text("tiempo", color = Calma.Text, fontSize = 52.sp, fontWeight = FontWeight.Thin)
        Spacer(Modifier.height(16.dp))
        Text(
            "tus $minutes min en $label se han acabado",
            color = Calma.Dim,
            fontSize = 17.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(64.dp))
        PillButton("vale", strong = true, onClick = onBack)
    }
}

@Composable
private fun FullScreen(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Calma.Bg)
            .systemBarsPadding()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        content()
    }
}
