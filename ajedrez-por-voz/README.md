# Ajedrez por Voz — Android

Proyecto independiente dentro del repositorio RadarLaboral.

## Compilación automática
El workflow `.github/workflows/build-ajedrez-apk.yml` compila este proyecto con Java 17, Android SDK 35 y Gradle 8.9. Se ejecuta cuando cambian archivos dentro de `ajedrez-por-voz/` o manualmente desde GitHub Actions.

## Descargar APK
En GitHub: Actions → Build Ajedrez por Voz APK → último run verde → Artifacts → AjedrezPorVoz-debug-apk.

## Arquitectura
- Android Activity + WebView local.
- Reconocimiento de voz nativo de Android en español (es-MX), con permiso de micrófono.
- chess.js valida legalidad de movimientos.
- La interfaz se encuentra en `app/src/main/assets/index.html`.

## Limitaciones actuales
- El servicio de reconocimiento del dispositivo puede necesitar conexión y un proveedor de voz configurado.
- La interfaz carga chess.js desde CDN, por lo que requiere internet para inicializar el motor.
- Esta es una compilación debug, no una APK de distribución firmada para Play Store.
- El reconocimiento usa el diálogo de voz del sistema Android; no mantiene el micrófono abierto continuamente.
