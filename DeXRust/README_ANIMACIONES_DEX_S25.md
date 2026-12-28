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

## 4. La estructura del DeX del S25 Ultra (One UI 7), no un retocado del launcher

Hasta aquí se estaba **retocando la piel** del launcher anterior (colores, cristal, resortes) y eso no
convierte nada en DeX: la **estructura** era la equivocada. Reescrito contra lo que documentan Samsung y
las comparativas de One UI 7/8:

| Pieza | Como estaba (launcher anterior) | Como está (DeX de One UI 7) |
| --- | --- | --- |
| Orden de la barra | `[Apps] │ [Atrás Inicio Recientes IA] │ apps │ [tray]` | `[Apps][Buscar] │ [Recientes][Inicio][Atrás] │ apps abiertas │ [campana][captura][ajustes rápidos][batería][reloj][tira]` |
| Botón de IA en la barra | presente | **oculto**: no existe en la barra del DeX |
| Cajón de apps | panel de 506×392 dp centrado, buscador **arriba** —y el código lo recortaba a 440×360 en el centro de la pantalla | **pantalla completa** sobre la barra, rejilla arriba y buscador **abajo** |
| Celdas del cajón | 102×100 dp, icono 60 dp | 84×92 dp, icono 52 dp, hasta 9 columnas según el ancho real |
| Barra de título | `[icono][título][ajustar izq][ajustar der][min][max][cerrar]` | `[icono → menú][título][fijar][minimizar][pantalla completa][cerrar]`: el ajuste a izquierda/derecha **vive en el menú del icono**, no en el título |
| App activa | pastilla de fondo | **círculo/testigo bajo el icono** de la barra |
| Notificaciones y panel rápido | un solo gesto de borde | **separados** como en One UI 7: esquina superior **izquierda** = notificaciones, esquina superior **derecha** = panel rápido |
| Ventana fijada | no existía | botón de fijar (`pinnedWindows`), Z 30/44 sin robar el estado de "activa" |

Fuera del árbol el recorte heredado del launcher (el bloque de `onCreate` que medía el cajón a 440×360 dp
centrado): ahora manda el layout. El cajón se ve como el de DeX porque **es** el cajón de DeX en
estructura, no porque tenga el mismo color.

Qué sigue siendo mentira si te lo venden como cierto: en un **S9 con Android 10** esto es una réplica del
entorno, no el modo DeX del sistema —Samsung no expone a apps de terceros ni el lanzador DeX ni la salida
de escritorio, y las ventanas de DeXRust muestran su propio contenido, no el de las apps de Android en
ventanas de sistema. Para que los botones Atrás/Inicio/Recientes manden sobre otras apps hace falta el
servicio de accesibilidad activado.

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

## 5.b Todo en la pantalla del teléfono (fuera la ruta del monitor)

La versión anterior llevaba el escritorio a un monitor por HDMI/USB-C con `android.app.Presentation`.
**Se retiró**: lo que se quiere es el sistema completo **en la pantalla del S9**. Borradas
`DesktopPresentation` y `DexDisplays` y su cableado, sin dejar código muerto. Esto es lo que quedó en su
lugar:

- **`DesktopActivity` es `HOME`** en el manifest (`category.HOME` + `DEFAULT`, `launchMode="singleTask"`):
  puede ser el launcher del móvil. Pulsa Inicio, elige DeXRust y «Siempre».
- **Atrás no cierra el escritorio** (`onBackPressed`): primero cierra paneles, después minimiza la ventana
  que esté delante, y con el escritorio despejado no hace nada. Un launcher que se cierra con Atrás deja
  el móvil sin pantalla de inicio.
- **Gestos de borde** (`dex_edge_top`, `dex_edge_right`, `attachEdgeSwipe`): deslizar hacia abajo desde el
  borde superior abre las notificaciones; deslizar hacia la izquierda desde el borde derecho abre el panel
  rápido (un toque en esa tira también). Son tiras de 20–24 dp con elevación 34 dp por encima de las
  ventanas, así que no estorban al arrastrar. Arriba hace falta **arrastrar** de verdad (umbral de 26 dp),
  como la barra de estado de Android, para no abrir notificaciones con un toque tonto.
- **Orientación elegible**: Ajustes → *Pantalla del teléfono* → «Usar el escritorio en vertical». El
  manifest arranca en horizontal y `applyPhoneOrientation()` la cambia con `setRequestedOrientation`; la
  intro lee el mismo ajuste para no dar el salto de orientación.
- **Paneles medidos contra la pantalla real** (`fitPanelsToScreen` + `resizePanel`): el cajón de 506 dp,
  el panel rápido de 386 dp, notificaciones de 348 dp y el calendario de 320 dp estaban pensados para un
  monitor —en vertical un S9 tiene unos 360 dp y se salían de la pantalla. Ahora se recortan al ancho útil
  y las columnas del cajón se recalculan. Se re-mide al nacer, al volver a primer plano y en
  `onConfigurationChanged`; por eso el `configChanges` del manifest incluye `orientation|screenSize`: girar
  el móvil no debe recrear el escritorio.
- **Batería visible en la barra**: `dex_tray_battery` estaba en `gone`; en un móvil que hace de escritorio
  es lo primero que se mira.

Lo que honestamente **no** puede hacer una app en Android 10, ni siquiera siendo el launcher: tapar la
barrilla de navegación del sistema, contestar llamadas, o impedir que el usuario salga con Atrás largo.
Para que los botones Atrás/Casilla/Recientes del escritorio manden sobre otras apps sigue haciendo falta
el **servicio de accesibilidad** (Ajustes del sistema → Accesibilidad → DeXRust).

## 6. Verificación## 6. Verificación

- **El APK se compila**: 0.27 verde en `https://github.com/almahomedes-pixel/Samsung-rust/actions/runs/52218831770`
  → artefacto `DeXRust-debug-apk` (**397 072 bytes**, arm64). La del cambio de estructura: `52218374322`.
  Referencias anteriores: `52216525866` (395 790), `52215895711`, `52214124098`.
- **Cómo comprobar que lo que ves es esta compilación**: la intro dice
  `Escritorio Samsung DeX · 0.27.0-dex-s25-ultra` y la cabecera del cajón muestra `DeX · 0.27.0-…`.
  Desde el ordenador: `adb shell dumpsys package com.dexrust.desktop | grep versionName`.
- **Un solo icono de lanzador**: antes `SettingsActivity` también declaraba `category.LAUNCHER`, así que
  en el cajón había dos DeXRust y según cuál abrieras veías otra interfaz (motivo clásico de «sigo viendo
  lo de antes»). Ahora Ajustes se abre desde el propio escritorio.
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
