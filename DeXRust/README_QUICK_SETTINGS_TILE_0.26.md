# DeXRust 0.26 — acceso desde Ajustes rápidos

Se añadió `DeXRustQuickSettingsTile`, un servicio `TileService` compatible con Android 10 (API 29).

## Cómo usarlo en el Galaxy S9
1. Instala la APK compilada de DeXRust.
2. Desliza hacia abajo dos veces para abrir los Ajustes rápidos.
3. Pulsa el botón de editar (lápiz o menú de tres puntos, según la versión de One UI).
4. Busca **DeXRust** en los botones disponibles y arrástralo al panel.
5. Pulsa **DeXRust** para abrir directamente `DesktopActivity`.

## Alcance
El botón inicia el escritorio DeXRust. Una aplicación normal no puede sustituir ni invocar con privilegios el botón del Samsung DeX original del firmware. Para activar el DeX auténtico se necesita la integración privilegiada de Samsung.

## Estado de compilación
Este cambio añade el código fuente, el servicio y el icono. No se incluye una APK compilada. El proyecto original no contiene `gradlew`, `gradle-wrapper.jar` ni `libdexrust_core.so`; requiere completar el entorno de compilación antes de instalarlo.

## DeXRust 0.27 — icono e introducción
- El icono del botón ahora usa una silueta de monitor inspirada en el acceso DeX, con monograma propio.
- El botón y el icono de la aplicación abren primero `SplashIntroActivity`.
- La introducción dura aproximadamente 5 segundos: fondo AMOLED negro, estrellas blancas discretas, letras D/e/X apareciendo por separado, logo completo y desvanecimiento al escritorio.
- Es una recreación propia de la secuencia solicitada; no copia ni integra recursos propietarios de Samsung.
