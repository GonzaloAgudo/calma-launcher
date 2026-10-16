package com.gonzalo.calma.data

import android.content.ComponentName
import android.os.UserHandle

/** Una app que se puede abrir. [key] identifica actividad + perfil y es lo que se guarda en ajustes. */
data class AppEntry(
    val key: String,
    val label: String,
    val packageName: String,
    val component: ComponentName,
    val user: UserHandle,
)
