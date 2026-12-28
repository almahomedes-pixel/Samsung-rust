# DeXRust 0.25 — Crystal Liquid Glass (Android 10)

## Diseño integrado
- Se incorpora el tema Crystal Liquid Glass en `SettingsActivity`.
- El tema usa superficies claras translúcidas, gradientes blancos, borde luminoso y elevación para simular profundidad.
- Se actualiza el fondo predeterminado a una paleta pastel azul/lila para que el cristal tenga contraste y se parezca a la demostración HTML aprobada.
- Se aplica a ajustes rápidos, recientes, menú de aplicaciones, calendario/reloj, notificaciones y barra de tareas.
- Las preferencias se guardan en `SharedPreferences` (`dex_wall`) y se vuelven a aplicar al regresar al escritorio.

## Controles
En Ajustes > Liquid Glass · Crystal:
- Activar/desactivar el efecto.
- Opacidad individual de ajustes rápidos, aplicaciones abiertas, calendario/reloj, menú de aplicaciones y notificaciones.
- El control de barra de tareas sigue disponible en su sección original.
- Un porcentaje menor hace la superficie más transparente; un porcentaje mayor la hace más opaca.

## Compatibilidad y límite técnico
- `minSdk 29` / Android 10.
- El efecto se implementa con APIs disponibles en Android 10: `GradientDrawable`, transparencia ARGB, bordes y elevación.
- Android 10 no dispone de la API nativa `RenderEffect` / backdrop blur introducida en Android 12. Por eso esta versión reproduce el aspecto Crystal con capas translúcidas y reflejos, pero no promete desenfoque real del contenido situado detrás de cada panel.
- No se modifica el motor Rust ni la lógica de ventanas.

## Verificación
- Se validaron los XML de recursos y el manifiesto.
- Se comprobó la integridad del ZIP.
- No se generó APK: este paquete de origen no incluye Gradle Wrapper, Android SDK/Build Tools, NDK ni `cargo-ndk` en el entorno de edición. La compilación final y prueba en el Galaxy S9 quedan pendientes.
