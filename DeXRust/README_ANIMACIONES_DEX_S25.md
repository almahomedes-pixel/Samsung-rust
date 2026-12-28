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
- **Cristal esmerilado de verdad** (`DexBlur`): cada panel muestra el escritorio **desenfocado que hay
  detrás**, no un rectángulo pintado. Ver §5. El velo negro `dex_scrim` se eliminó; en el DeX del S25
  Ultra los paneles no oscurecen el escritorio, lo difuminan.
- **Tira de "mostrar el escritorio"** en el borde derecho de la barra (`dex_tray_show_desktop`): en el
  DeX del S25 Ultra es el gesto canónico para minimizar todo. Aquí es un toque, con `DexAnim.pulse`.
- **Bandeja reordenada** hacia el orden real: pastillas de apps → separador → batería y reloj (hora sobre
  fecha, con `lineSpacingMultiplier` 0.85) → campana → ajustes rápidos → tira del borde.
- **Cabecera del cajón** con el contador de aplicaciones instalado (`dex_app_count`) y botón de salida
  (`dex_drawer_power`): oculta paneles, minimiza ventanas y devuelve al launcher con `moveTaskToBack`.
- Las superficies esmeriladas (`GlassDrawable`, `LiquidGlassStyle`, `DexGlassUi`) pasaron de cristal
  blanco a cristal oscuro con reflejo superior y pelo de luz más intenso arriba que abajo.

## 5. Cristal esmerilado (`DexBlur`) sin `RenderEffect`

Android 10 no tiene `RenderEffect` (llega en Android 12), así que **no se puede** pedir al sistema que
desenfoque lo que hay detrás del panel. Se hace como se hacía antes de que existiera esa API:

1. Se fotografía el escritorio (`rootLayout.draw()`) muy reducido y con filtrado bilineal en dos etapas
   —primero a 1/6, luego a 1/3 de eso—. Un bilineal repetido es una aproximación barata de una gaussiana,
   y sobre una matriz de ~80×45 píxeles el coste es insignificante.
2. `GlassDrawable`, el fondo de cada panel, toma de ese mapa **el recorte que le corresponde**
   (`getLocationInWindow` + bounds del drawable), lo estira —el propio desenfoque hace de máscara— y le
   añade tinte según tu porcentaje de opacidad, velo si el panel va oscuro, reflejo cenital y pelo de luz.
3. El relleno se recorta con `clipPath` en el dibujo y con `ViewOutlineProvider` sobre el contenido, así
   que **lo que hay dentro del panel también sale con esquinas redondeadas** y no se desborda.

Cuándo se refresca la foto: al abrir un panel desde un escritorio despejado, al cerrar o minimizar una
ventana, al volver de Ajustes y al cambiar el fondo. **No** se refresca en cada cuadro de animación: en un
móvil de 2018 eso costaría fotogramas, y el panel no se mueve lo bastante como para notarse.

Dos detalles que hacen que esto se vea bien:

- Durante la captura los paneles se ponen `INVISIBLE`. Sin eso, cada refresco fotografiaría su propio
  vidrio y los paneles se irían oscureciendo hasta volver a ser losas negras.
- `opacity%` se traduce a un alfa de tinte entre `0x5A` (casi transparente, como el DeX real) y `0xD8`.
  Antes `applyLiquidGlass()` sobrescribía el fondo con `DexGlassUi.panel(...)` y **los seis controles de
  opacidad de Ajustes no afectaban a nada**; ahora sí.

El vidrio no se quedó en los paneles: `applyTitlebarGlass()` se lo aplica a la **barra de título de cada
ventana** (`attachWindowHandlers` al nacer, `focusWindow` al cambiar de app activa y `applyLiquidGlass`
cuando se mueve el interruptor). El marco sigue sólido porque el contenido tiene que leerse, igual que en
el DeX real; la ventana inactiva sube el tinte y baja el alfa a 200. Al terminar de arrastrar una ventana
se pide `refreshBackdropSoon()` para que los títulos que quedaron encima de la nueva posición vuelvan a
ver el escritorio correcto.

Aun así hay que decir lo que **no** es: no hay refracción de borde ni disperso (eso es `RenderEffect` +
Android 12), y el desenfoque no sigue al contenido en tiempo real mientras arrastras una ventana detrás
de un panel abierto. El resto del movimiento sí es equivalente al del S25 Ultra: los resortes son cálculo
propio y no dependen de la versión del sistema.

## 5.b Pantalla externa por HDMI / USB-C (`DesktopPresentation`)

Qué es honesto esperar: **una app de terceros no puede lanzar el DeX oficial**. Ese lo levanta un
componente del sistema (`com.samsung.desktop…`) con permisos de plataforma, y no hay API pública en
Android 10 para pedirlo desde fuera. Lo que sí se puede —y es literalmente el mecanismo que usa DeX por
dentro para dibujar en el monitor— es `android.app.Presentation`:

- `DexDisplays.pickExternal()` busca las pantallas de la categoría `DISPLAY_CATEGORY_PRESENTATION` y se
  queda con la de más píxeles (descarta la del propio teléfono).
- `DesktopPresentation` pinta en ese monitor un escritorio suyo: nebulosa azul de fondo, reloj y fecha
  grandes a la izquierda, etiqueta de sesión arriba a la derecha y una **barra inferior con las ventanas
  abiertas**; tocar una tarjeta trae esa ventana al frente del escritorio del teléfono.
- `DesktopActivity` se registra como `DisplayListener`: si conectas o desconectas el monitor mientras la
  app está abierta, el escritorio aparece o desaparece solo. La lista de ventanas se refresca cada vez
  que se rehace la foto del fondo (abrir, cerrar, arrastrar, volver de Ajustes).
- Interruptor en **Ajustes → Pantalla externa (HDMI / USB-C)**, activado por defecto.

Los límites, para que no parezca más de lo que es:

| Lo que hopedabas | Lo que hay |
| --- | --- |
| Que el monitor muestre las apps de Android en ventanas | El monitor muestra las ventanas de DeXRust: una app no puede dibujar otras apps en otra pantalla |
| Ratón y teclado del PC del monitor | Solo hay entrada en la pantalla donde se conectan; con Bluetooth funcionan en ambos |
| El DeX oficial con su launcher y su modo | Una réplica del escritorio hecha por la app |

Además el desenfoque de `DexBlur` **no** se usa en el monitor: su mapa de fondo está capturado en las
coordenadas de la pantalla del teléfono, así que allí las superficies se resuelven con degradados.

## 6. Verificación

- **El APK se compila, incluido el cristal esmerilado**: corrida verde
  `https://github.com/almahomedes-pixel/Samsung-rust/actions/runs/52211932250`, artefacto
  `DeXRust-debug-apk` (392 033 bytes, arm64). Antes de ésa, la referencia sin `DexBlur` era
  `https://github.com/almahomedes-pixel/Samsung-rust/actions/runs/52207367533` (379 KB).
- Los 19 fuentes Java pasan el analizador sintáctico y todos los recursos (`R.id`, `R.drawable`,
  `R.anim`, `R.layout`, `R.color`) están declarados.
- Para leer un fallo desde fuera: el log crudo vive en un host que no responde, pero las anotaciones
  sí se pueden pedir → `gh api repos/:owner/:repo/commits/<sha>/check-runs` para el id del check-run y
  luego `gh api repos/:owner/:repo/check-runs/<id>/annotations` (el listado de check-runs **no** trae
  las anotaciones dentro; hay que pedir ese endpoint aparte, y los mensajes vienen con `%3A` escapado).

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
| `DesktopActivity` | `glassPanel` llamaba a `dp(elevationDp)`, y el `dp()` del activity recibe `int`: con un `float` javac lo rechaza por pérdida de precisión → se multiplica por `getDisplayMetrics().density` |

### Escenario negro tras la intro (corregido en la corrida 52208576663)

Android engancha la jerarquía de vistas a la ventana **después** de `onCreate`. El motor
eliminaba cualquier resorte cuya vista todavía no estaba enganchada, y como la intro del
escritorio arranca al final de `onCreate`, el resorte que devolvía la raíz a `alpha = 1` se
descartaba en el primer cuadro: se veía la animación del logo y luego pantalla negra (lo mismo
dejaba vacío el cajón de apps). Ahora esos resortes se congelan hasta que la vista se engancha,
con un tope de ~2,5 s, y `bootSafetyNet` devuelve a estado visible cualquier capa que haya
quedado a media opacidad 1,4 s después del arranque.

### Esta pasada: del rectángulo negro al vidrio

- Nuevo `DexBlur.java` (captura + desenfoque + `GlassDrawable` con recorte, tinte, reflejo y esquinas).
- Fuera `res/drawable/dex_scrim.xml` y la vista `@+id/dex_scrim`: el propio cristal es el aviso visual de
  que un panel está abierto. `setScrim()` se queda vacío a propósito.
- Las seis superficies (cajón, ajustes rápidos, notificaciones, reloj, menú contextual, recientes) y la
  barra pasan por `glassPanel(...)`, que aplica `clipToOutline()` **desde Java** —en XML es API 31 y el
  objetivo es API 29— con `ViewOutlineProvider.BACKGROUND`.
- Cajón a 506 dp y hasta 6 columnas. Los respaldos translúcidos (`dx_panel`, `dex_panel_bg`, `dx_card`,
  `dex_recents_scrim`, `DexGlassUi.SURFACE`) bajan de opacidad: si el cristal se apaga, el panel sigue
  pareciendo vidrio y no losa.

### Pendiente de tu lado

Probar en el teléfono. Lo primero que conviene mirar: el arranque, la apertura del cajón, el panel
rápido, y el arrastre/maximizado de ventanas (ahí es donde se nota el cambio de duraciones fijas a
resortes).
