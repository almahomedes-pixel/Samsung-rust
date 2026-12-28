# DeX 1.0 — escritorio estilo Samsung DeX (One UI 7, S25 Ultra) en la pantalla del teléfono

Reescrito **desde cero**. El árbol anterior (`DeXRust/`, núcleo Rust, `openai-proxy`, el launcher que
venías arrastrando) está borrado del índice: la estructura era la de un launcher retocado, no la del
DeX, y arrastraba dos defectos que explican por qué «no funcionaba nada». Ver §4.

- Sin AndroidX, sin Kotlin, sin JNI, sin Rust: sólo APIs del marco de Android.
- `minSdk 29` / `targetSdk 29` (Galaxy S9 con Android 10), `compileSdk 29`.
- App: `applicationId com.dex25.desktop`, `versionCode 100`, `versionName 1.0-dex-s25`.

## 1. Estructura copiada de las capturas del DeX real (One UI 7)

Referencia: la imagen oficial de Samsung para *Access apps in Samsung DeX*, las capturas de
XDA (`samsung-dex-dual-windows`, `samsung-dex-open-windows`) y la de @iposdev del cajón. Con eso se
corrigieron tres cosas que había tomado de mi propio launcher en vez del DeX: la barra era una
pastilla flotante con márgenes, el orden empezaba en `[Apps][Buscar]` y el cajón era a pantalla
completa. Las tres están mal en el DeX.

| Pieza | Cómo está, según la captura |
| --- | --- |
| Barra | Pegada al borde inferior, ancho completo, opaca `#E60B0C0E` con un pelo de luz arriba. Sin esquinas redondeadas ni márgenes. |
| Izquierda | `[≡ recientes][○ inicio][‹ atrás]` — iconos pelados sobre círculo, sin placas |
| Centro | `[🔍 buscar][⊞ cajón]` + iconos de las apps abiertas; la tecla activa y la ventana enfocada llevan el anillo blanco |
| Derecha | `[proyección][volumen][burbuja][señal][wifi][batería en pastilla][11:57 / Sun, 5/4][tira mostrar escritorio]` |
| Cajón | **Tarjeta flotante clara** centrada (radio 18dp), rejilla de iconos pelados con el nombre debajo, campo **`Buscar` dentro de la tarjeta, abajo a la izquierda**, y la pastilla **`Captura de pantalla`** fuera de la tarjeta, abajo a la derecha |
| Ventanas | Barra plana `#2B2C30` de 38dp **sin texto de título**: `[icono][⌄]` a la izquierda (la chevrola abre el menú: ajustar izquierda/derecha, pantalla completa, centrar, fijar, cerrar) y `[—][⤢][⛶][✕]` a la derecha, el cerrar dentro de un anillo. Radio de ventana 4dp, sin borde de color. Una línea azul marca la ventana fijada |
| Pantalla completa | Ocupa el lienzo y **esconde la barra de título**, dejando una pastilla con `⛶` y `✕` para salir |
| Paneles | Notificaciones ancladas arriba a la izquierda, panel rápido arriba a la derecha; deslizar hacia abajo desde cada esquina los abre. Tarjetas osplanas `#F21B1C20`, radio 14dp |
| Cristal | Opcional y **apagado por defecto**: el DeX real no desenfoca detrás de la barra ni del título. Si se activa en Ajustes, `Glass` fotografía el escritorio reducido con filtrado bilineal y cada superficie dibuja su recorte + tinte + reflejo |
| Movimiento | `Spring`: muelles integrados por subpasos (1/240 s), interruptibles y con inercia heredada; si las animaciones del sistema están apagadas se escriben los valores finales |

## 2. Qué es mentira si te lo venden como cierto

- **No es el modo DeX del sistema.** Samsung no expone a apps de terceros ni el lanzador DeX ni la
  salida de escritorio; en un S9 con Android 10 eso es código de plataforma. Esto es una réplica.
- **Las ventanas no contienen otras apps.** Un lanzador no puede dibujar el proceso de otra app dentro
  de su ventana; la ventana muestra la ficha de la app y el botón para abrirla de verdad.
- El desenfoque **no** es `RenderEffect` (es de Android 12): es aproximación por reducción bilineal, y
  no sigue el contenido en tiempo real mientras arrastras una ventana *detrás* de un panel abierto.
- Sin permiso, **no** hay notificaciones ni botones que manden sobre otras apps: hacen falta
  *Acceso a notificaciones* y el servicio de *Accesibilidad*. La captura de pantalla usa
  `GLOBAL_ACTION_TAKE_SCREENSHOT`, que también depende de Accesibilidad.

## 3. Compilar e instalar

El APK se construye solo en Actions (`.github/workflows/android.yml`): **Actions → corrida verde →
Artifacts → `DeX-1.0-debug-apk`** → descomprimir → `adb install app-debug.apk`.

Para que sea la pantalla de inicio: **Ajustes del teléfono → Aplicaciones → Elegir aplicaciones
predeterminadas → Aplicación de inicio → DeX** (o el botón que pone *Ajustes* del escritorio).

## 4. Los dos defectos que se arreglaron y por qué nada respondía

1. **El APK anterior no se podía actualizar.** Cada corrida de Actions firmaba con su *debug keystore*
   efímero, la firma cambiaba y el teléfono rechazaba la instalación
   (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`): seguías ejecutando la versión vieja, que es literalmente el
   launcher anterior. Ahora el repositorio incluye un keystore fijo (`keystore/dex25.p12`, PKCS12) y
   `signingConfig` apunta a él, así que todas las compilaciones comparten firma y **sí** actualizan.
   Además el `applicationId` cambia a `com.dex25.desktop`, para que no quede ninguna duda de qué app
   estás viendo.
2. **Todo dependía de una librería nativa.** `RustBridge` hacía `System.loadLibrary("dexrust_core")`
   en un bloque `static` **sin try/catch**: si el `.so` faltaba o no cargaba, la inicialización de la
   clase fallaba y *cada* función que lo usaba reventaba en silencio. Aquí no hay JNI: Wi-Fi, Bluetooth,
   No molestar, rotación, brillo, volumen, batería, reloj y notificaciones se leen y escriben con APIs
   del marco.

## 5. Ficheros

```
app/src/main/AndroidManifest.xml          lanzador (HOME) + Ajustes + 2 servicios
app/src/main/java/com/dex25/desktop/
  DesktopActivity.java     shell del escritorio: barra, cajón, paneles, gestos, ventanas
  DexWindow.java           marco de ventana con los controles del DeX y arrastre con inercia
  Glass.java               cristal esmerilado (captura + bilineal + tinte + reflejo + Outline)
  Spring.java              muelles interruptibles y canales de propiedad
  DexApps.java             catálogo de apps instaladas
  SettingsActivity.java    cristal, opacidad, abrir a pantalla completa, permisos
  DexNotifListener.java    notificaciones reales del sistema
  DexA11y.java             Atrás / Inicio / Recientes / captura sobre otras apps
app/src/main/res/          45 dibujos (vector y shape), colors.xml, strings.xml, xml/dex_accessibility.xml
keystore/dex25.p12         firma estable para que el móvil actualice en vez de rechazar
```
