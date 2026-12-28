# DeXRust 0.23 — Informe y Registro de Correcciones (Galaxy S9 SM-G9600, Android 10)

## 1. Errores críticos de compilación y JNI corregidos
- **RustBridge.java**: eliminado el bloque `static` roto y las declaraciones duplicadas; agregada `nativeClampWindowsToCanvas`.
- **DesktopActivity.java**: corregidas las cadenas partidas con `
`.
- **dexrust-core/src/lib.rs**: alineado el orden de parámetros de `nativeUpdateToggles` (`wifi, bt, dnd, brightness, volume, ime, wallpaper_idx`) y agregada `Java_com_dexrust_desktop_RustBridge_nativeClampWindowsToCanvas`.

## 2. Proyecto Android Studio completo
- Agregados `settings.gradle`, `build.gradle`, `app/build.gradle`, `AndroidManifest.xml`, `gradle/wrapper/gradle-wrapper.properties` y tarea `cargoBuildArm64` (`cargo ndk -t arm64-v8a`).
- Nota sobre `.so` precompilado: el entorno de generación no incluye Android NDK ni `cargo ndk`, por lo que `app/src/main/jniLibs/arm64-v8a/libdexrust_core.so` debe compilarse en tu máquina con el NDK instalado.

## 3. Estado real vs. limitaciones de Android 10
- **Resolución 4K**: corregido. Se modela como *lienzo virtual* sobre la pantalla real del S9; no muta `DisplayMetrics.density` ni anuncia 4K físico.
- **Ventanas de apps**: se mantiene el marco visual DeX (`dex_window_frame`) y se añade lanzamiento real de la actividad Android (`getLaunchIntentForPackage`). **Limitación Android 10**: una app de terceros sin privilegios de sistema Samsung no puede embeber un `Activity` ajeno dentro de un `FrameLayout` arbitrario.
- **Ajustes rápidos**: Wi-Fi abre `Settings.Panel.ACTION_WIFI` en Android 10 (no se puede encender/apagar en silencio desde apps normales); Bluetooth usa `ACTION_REQUEST_ENABLE` / `disable()`; No Molestar usa `NotificationManager.setInterruptionFilter` previa concesión; Volumen usa `AudioManager`; Brillo usa `Settings.System` si `canWrite`.
- **Bloqueador de ratón**: en modo activo filtra eventos táctiles en barras de título dejando pasar `TOOL_TYPE_MOUSE`.
- **Notificaciones**: añadido `DexNotificationListenerService` para leer/descartar notificaciones reales con permiso del usuario, combinado con notificaciones internas.
- **Carpetas / Ordenamiento**: `Nueva carpeta` usa SAF (`ACTION_OPEN_DOCUMENT_TREE`) y lista hijos; `Ordenar iconos` ordena alfabéticamente (A-Z) y persiste en `SharedPreferences`.
- **Portapapeles**: `OnPrimaryClipChangedListener` sincroniza con Rust y soporta copiar/limpiar.
- **Capturas**: guardadas vía `MediaStore` en `Pictures/DeXRust` con `bitmap.recycle()`.
- **Geometría de ventanas**: cálculo relativo a `desktopCanvas` con `getLocationOnScreen()` y sincronización de `clampWindowsToCanvas()` hacia Rust.
