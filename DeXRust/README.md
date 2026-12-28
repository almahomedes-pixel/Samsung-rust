# DeXRust Local 0.23.0-dev (Samsung DeX Original Full + 4K Engine)
Versión ligera y completa de **DeXRust** con interfaz Samsung DeX original, motor en Rust (`dexrust-core`) y soporte escalable hasta **4K UHD (3840x2160)**.

## Funciones de Samsung DeX incluidas
1. **Motor de resolución hasta 4K UHD (`3840x2160`)**: perfiles HD+, FHD, QHD y 4K UHD con detección automática y recálculo de ventanas en Rust.
2. **Menú contextual en escritorio (clic derecho / pulsación larga)**: *Nueva carpeta*, *Ordenar iconos*, *Cambiar fondo*, *Resolución 4K*, *Ajustes DeX*.
3. **Captura de pantalla DeX**: botón rápido en la bandeja inferior con vista previa y guardado en `Pictures/DeXRust`.
4. **Control de volumen y brillo en Ajustes Rápidos**: sliders interactivos + toggles de Wi-Fi, Bluetooth, No Molestar y Modo Escritorio.
5. **Selector de teclado / IME y bloqueador de ratón**: indicadores de bandeja estilo DeX.
6. **Vista de Tareas Recientes (Alt+Tab / Botón Recientes)**: miniaturas/tarjetas de ventanas abiertas con foco y cierre rápido.
7. **Centro de notificaciones interactivo**: botón *Limpiar todo* y notificaciones de ejemplo/sincronizables desde Rust.
8. **Escritorios virtuales / Workspaces (1 y 2)** en `dexrust-core` con cambio instantáneo.

## Mejoras precisas en 0.23.0-dev (sin romper base 0.20)
9. **Portapapeles DeX (`ClipboardManager`)**: copiar/pegar texto rápido y sincronización de estado desde `dexrust-core`.
10. **Ordenar accesos directos en escritorio**: botón en el menú contextual para reordenar y limpiar carpetas creadas.
11. **Sincronización visual de escritorios (1 y 2)**: oculta/muestra ventanas según el `workspace` activo y resalta el botón del escritorio seleccionado.
12. **Validación de límites en 4K**: re-anclaje seguro de ventanas y paneles para evitar que queden fuera del lienzo al cambiar entre FHD, QHD y 4K UHD.

## Pulido visual Samsung DeX en 0.23.0-dev
13. **Fix JNI en `RustBridge.java`**: se eliminó la declaración duplicada dentro del bloque `static`.
14. **Fondo DeX con gradiente (`dex_wallpaper_gradient.xml`)**: estética oscura azulada de Samsung DeX con viñeta suave.
15. **Píldoras de barra de tareas con icono y foco nítido**: borde activo en `#387BFF` y `dex_window_frame.xml` con sombra/borde más fiel a One UI DeX.
16. **Cajón de apps y paneles flotantes más compactos**: esquinas redondeadas consistentes y `dex_btn_apps` con estilo de botón DeX.

## Pulido preciso 0.23.0-dev (foco visual, puntero/ratón y cierre de menús)
17. **Indicador de foco en barra de título (`dex_win_titlebar_active.xml` / `dex_win_titlebar_inactive.xml`)**: la ventana activa resalta su barra superior con borde/acento `#387BFF`.
18. **Bloqueo / modo de ratón (`🖱` en bandeja)**: alterna entre modo puntero libre y bloqueo táctil/de ratón sincronizado con `dexrust-core`.
19. **Cierre automático de menús al tocar el escritorio**: tocar el lienzo cierra el cajón de apps, recientes, notificaciones, ajustes rápidos o menú contextual.
20. **Re-anclaje seguro al cambiar resolución (FHD/QHD/4K)**: ajusta ventanas visibles dentro del ancho y alto del lienzo sin dejarlas fuera.
