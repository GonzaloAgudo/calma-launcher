# Calma

Launcher minimalista para Android pensado para distraerse menos. Kotlin + Jetpack Compose.

- Inicio solo con hora, fecha y hasta 7 apps (texto con icono monocromo opcional).
- Cajón de apps con buscador (sin tildes, abre sola si queda una).
- Apps distractoras: pausa con cuenta atrás antes de abrirlas y sesión con tiempo limitado.
- Modo foco que bloquea las distractoras durante 25/50/90 min.
- Tiempo de pantalla de hoy (necesita acceso a datos de uso).
- Servicio de accesibilidad "Gestos de Calma" para la navegación por gestos en HyperOS.

De momento el modo launcher está apagado (`launcher_enabled` en `app/src/main/res/values/bools.xml`);
con `true` vuelve a registrarse como pantalla de inicio.

## Compilar e instalar

```bash
./gradlew assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk
```

La build release se firma con la clave de debug para poder instalarla directamente por USB.
