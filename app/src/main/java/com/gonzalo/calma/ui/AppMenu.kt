package com.gonzalo.calma.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.gonzalo.calma.data.AppEntry
import com.gonzalo.calma.data.LauncherSettings

/** Lo que aparece al mantener pulsada una app. */
@Composable
fun AppMenu(
    app: AppEntry,
    settings: LauncherSettings,
    onDismiss: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleDistracting: () -> Unit,
    onHide: () -> Unit,
    onInfo: () -> Unit,
    onUninstall: () -> Unit,
) {
    val favorite = app.key in settings.favorites
    val distracting = app.key in settings.distracting
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(Calma.Surface, RoundedCornerShape(24.dp))
                .padding(horizontal = 28.dp, vertical = 24.dp),
        ) {
            Text(app.label, color = Calma.Text, fontSize = 22.sp, fontWeight = FontWeight.Light)
            Spacer(Modifier.height(12.dp))
            MenuItem(if (favorite) "quitar de inicio" else "añadir a inicio", onToggleFavorite)
            MenuItem(if (distracting) "ya no es distractora" else "marcar como distractora", onToggleDistracting)
            MenuItem("ocultar", onHide)
            MenuItem("información de la app", onInfo)
            MenuItem("desinstalar", onUninstall)
        }
    }
}

@Composable
private fun MenuItem(text: String, onClick: () -> Unit) {
    Text(
        text,
        color = Calma.Dim,
        fontSize = 17.sp,
        modifier = Modifier
            .fillMaxWidth()
            .pressable(onClick = onClick)
            .padding(vertical = 12.dp),
    )
}
