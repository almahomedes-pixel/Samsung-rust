# DeXRust 0.26 — Animaciones con resortes y DeX del Galaxy S25 Ultra

Versión: `0.26.0-s25-ultra-dex` (versión de compilación 26). Sigue siendo `minSdk 29` / Android 10
y no añade dependencias: todo está hecho con APIs del marco (`Choreographer`, `ViewPropertyAnimator`,
`GradientDrawable`, `RippleDrawable`).

## 1. Motor nuevo: `DexSpring`

One UI 7 (el DeX del S25 Ultra) no anima con duraciones fijas: cada superficie se asienta con un
**resorte físico** y, si se interrumpe a mitad, continúa desde la velocidad que llevaba. Esto es lo
que hace que abrir y cerrar un panel rápido se sienta "vivo" y nunca cortado.

`DexSpring` lo implementa sin librerías:

- Integración semi-implícita del oscilador amortiguado, por sub-pasos de 1/240 s: **idéntica respuesta
  a 60, 90 o 120 Hz** (el escritorio ya pide la tasa más alta con `DisplayHz`).
- Un único bucle de `Choreographer` para todos los resortes vivos, con instantánea de la lista: se
  pueden crear o cancelar resortes desde los callbacks sin corromper la iteración.
- Propiedades animables: `alpha`, `translationX/Y`, `scaleX/Y`, `x/y`, `rotation`, `elevation` y
  **`width/height` reales** (modifican `LayoutParams`), así las ventanas se redimensionan de verdad
  y el contenido reflow, como en DeX, en lugar de estirarse con escala.
- Cada vista guarda su velocidad: al retocar el objetivo (p. ej. volver a pulsar el cajón) no hay
  salto ni rebote fantasma.
- Respeta **Ajustes del sistema → Animaciones desactivadas** (`ValueAnimator.getDurationScale()`):
  en ese caso el valor se aplica al instante.
- Cuando un resorte de opacidad termina en 0, la vista pasa a `GONE`: no quedan capas invisibles.

Ajustes usados, pareados con el comportamiento de One UI: `GLIDE` (desplazamientos largos, sin rebote),
`SETTLE` (valor por defecto), `BOUNCY` (iconos y tarjetas, rebote corto), `SNAP` (cierre y pulsación)
y `DRAG` (soltar un arrastre con la inercia del dedo).

## 2. Movimiento por superficie (`DexAnim`)

Cada panel tiene su propia firma, como en el DeX original:

| Superficie | Entrada | Salida |
| --- | --- | --- |
| Cajón de aplicaciones | sube desde la barra + escala 0,97, hijos escalonados | se hunde y se atenúa |
| Panel rápido | sube anclado a la esquina del reloj | más corto que la entrada |
| Notificaciones | entra desde el borde derecho | se desliza fuera |
| Recientes | zoom desde el centro, tarjetas escalonadas | fundido |
| Menú contextual / calendario | brota del punto tocado (pivote real) | retrocede al punto |
| Ventanas | nacen del icono de la barra, escala 0,88 → 1 con rebote | se encogen hacia su ficha, que pulsa |

Además: `pulse()` (retroalimentación táctil + resorte), `nudge()` (testigo de la barra),
`reveal()` (aparición escalonada), vibración háptica en la pulsación de iconos y cierre siempre más
rápido que apertura.

## 3. Animaciones nuevas o reescritas en el escritorio

- **Apertura de app**: la tarjeta crece desde el dedo hasta el tamaño de la ventana con resortes
  separados para posición, escala y opacidad; la app se lanza *durante* el vuelo (170 ms) para que
  la ventana real aparezca debajo, en vez de esperar 420 ms.
- **Maximizar / ajustar a mitad / soltar en zona**: antes el cambio era instantáneo (`setLayoutParams`).
  Ahora hay una sola función, `animateWindow()`, que mueve y redimensiona con resorte y avisa al núcleo
  Rust cuando la ventana se asienta.
- **Arrastrar ventanas**: la ventana se levanta (más sombra y 1,2 % de escala), la guía de ajuste
  **se deforma de una zona a otra** en vez de aparecer de golpe, y al soltarla sale con la inercia
  del dedo y se asienta dentro de los límites.
- **Recentrar/minimizar**: la ficha de la barra pulsa al recibir la ventana.
- **Barra de tareas**: arranque con subida desde abajo, bandeja escalonada y botón de aplicaciones
  que se infla; las fichas de apps crecen desde abajo al abrir y se encogen al cerrar.
- **Cajón de apps**: entrada escalonada (22 ms por icono) que además funciona al escribir en la búsqueda,
  porque los resortes se retoman desde su estado actual.
- **Panel rápido**: teselas en forma de píldora con icono y nombre (dos por fila); al cambiar de estado
  la pastilla se aplasta, rebota y su glifo se endereza.
- **Notificaciones**: cada aviso entra deslizándose desde el borde; al descartarlo sale con inercia.
- **Recientes**: las tarjetas se pueden **arrastrar hacia arriba para cerrarlas** (vuelven con resorte
  si no llegan al umbral) y tienen botón × con desaparición animada.
- **Cambio de escritorio**: las ventanas entran y salen deslizándose lateralmente.
- **Fondo**: fundido cruzado al cambiar de wallpaper; el reloj de la bandeja salta al cambiar el minuto.
- **Arranque**: la intro pasó de 5 s a 2,35 s, con halo azul, anillo trazándose, wordmark letra a letra
  y salto cruzado al escritorio (`R.anim.dex_fade_in/out`). Se puede saltar tocando.

## 4. Aspecto del DeX del S25 Ultra

- **Adiós al naranja** `#FF8A5B`: el acento ahora es el azul de One UI 7 (`#4D8DFF` / `#1F5FE0`),
  aplicado a la barra, testigos de apps, teselas activas, deslizadores, guía de ajuste y botón del cajón.
- **Pantallas oscuras y frías** (`#080C14` → `#232C3D`) en lugar del lila anterior, con fondo de
  degradado nocturno y dos halos radiales, como el wallpaper del DeX.
- **Barra de tareas flotante en píldora** (radio 22 dp) con separadores de un pelo de luz; los iconos
  de las apps en ejecución muestran **solo el icono**, y el nombre aparece únicamente en la app activa.
- **Fichas de la barra con icono de la app** (antes solo texto).
- **Marco de ventana**: esquinas de 18 dp, barra de título de 40 dp con icono de la app, degradado
  cenital, controles circulares con ripple y línea divisoria sutil; cambia de tono al perder el foco.
- **Cajón anclado a la barra** con encabezado, buscador en píldora con lupa y placas redondeadas bajo
  los iconos; panel de **notificaciones añadido** (el código ya lo referenciaba pero faltaba en el XML,
  por lo que tocar la campana reventaba la app).
- **Velo de profundidad** (`dex_scrim`) detrás de los paneles, como el desenfoque del escritorio.
- Todas las superficies esmeriladas (`LiquidGlassStyle`, `DexGlassUi`) pasaron de cristal blanco a
  cristal oscuro con reflejo superior; siguen respetando los porcentajes de opacidad de Ajustes.

## 5. Límite técnico

Android 10 no tiene `RenderEffect`, así que el "vidrio" se simula con capas ARGB, degradados, bordes
y elevación; no hay desenfoque real del contenido de detrás. El resto del movimiento sí es equivalente:
los resortes son cálculo propio, no dependen de la versión del sistema.

## 6. Verificación

- **El APK se compila**: el flujo `APK DeXRust` de GitHub Actions (`.github/workflows/android.yml`)
  terminó en verde y publicó el artefacto `DeXRust-debug-apk` (~379 KB, arm64).
  Corrida de referencia: `https://github.com/almahomedes-pixel/Samsung-rust/actions/runs/52207367533`.
- Los 18 fuentes Java pasan el analizador sintáctico y todos los recursos (`R.id`, `R.drawable`,
  `R.anim`, `R.layout`, `R.color`) están declarados.

### Fallos previos a la compilación que aparecieron al armar el CI

El proyecto nunca había pasado por `javac`, así que la primera compilación real reveló errores que no
tenían nada que ver con las animaciones y que también se corrigieron:

| Archivo | Problema |
| --- | --- |
| `dex_window_frame.xml` | `android:clipToOutline` sólo existe desde API 31 → se aplica con `setClipToOutline(true)` |
| `res/anim/*.xml` | `fromAlpha="0f"`: el sufijo `f` es de Java, no de recursos |
| `DesktopActivity` | `setTextAllCaps(false)` no existe en API 29 → `setAllCaps(false)` (como ya hacía `SettingsActivity`) |
| `DesktopActivity` | dos literales `0x332FFFFFF` con 9 dígitos hex ("integer number too large") |
| `DesktopActivity` | `rootLayout` era `View` y `Wallpaper()` pide `ViewGroup` |
| `DexAccessibilityService` | `performBack()` / `performHome()` los llamaba el asistente y no estaban declarados |
| `LiquidGlassStyle` | `GradientDrawable.setStroke(float,int)` no existe en API 29 → cast a `int` |
| `DexSpring` | `ValueAnimator.getDurationScale()` es API oculta → se lee `Settings.Global.ANIMATOR_DURATION_SCALE` |

### Escenario negro tras la intro (corregido en la corrida 52208576663)

Android engancha la jerarquía de vistas a la ventana **después** de `onCreate`. El motor
eliminaba cualquier resorte cuya vista todavía no estaba enganchada, y como la intro del
escritorio arranca al final de `onCreate`, el resorte que devolvía la raíz a `alpha = 1` se
descartaba en el primer cuadro: se veía la animación del logo y luego pantalla negra (lo mismo
dejaba vacío el cajón de apps). Ahora esos resortes se congelan hasta que la vista se engancha,
con un tope de ~2,5 s, y `bootSafetyNet` devuelve a estado visible cualquier capa que haya
quedado a media opacidad 1,4 s después del arranque.

### Pendiente de tu lado

Probar en el teléfono. Lo primero que conviene mirar: el arranque, la apertura del cajón, el panel
rápido, y el arrastre/maximizado de ventanas (ahí es donde se nota el cambio de duraciones fijas a
resortes).
