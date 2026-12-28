# DeXRust 0.23 — verificación y límites

## Correcciones aplicadas
- Se repararon tres literales Java que contenían saltos de línea físicos en `DesktopActivity.java` (texto de carpeta, unión de elementos y normalización de etiquetas).
- Se hizo `folderName` efectivamente final antes de usarlo en el listener lambda.
- Se corrigieron las expresiones `split` de `DexPrefsManager.java`: `\\|` no es un escape válido en un literal Java; ahora se usa `Pattern.quote("||")`.
- Se fijó compatibilidad de compilación Java 8 en Gradle.

## Verificaciones realizadas
- El ZIP original pasa la prueba CRC.
- Los XML de recursos/manifest se pueden parsear como XML.
- Se revisó la correspondencia de declaraciones JNI entre `RustBridge.java` y `dexrust-core/src/lib.rs`.

## Pendiente para una compilación real
- Este paquete no contiene `gradle-wrapper.jar`, `gradlew`, `gradlew.bat` ni `libdexrust_core.so`.
- La compilación requiere JDK, Android SDK/Build Tools, Android NDK, Rust y `cargo-ndk`. No se declara APK compilado ni probado en dispositivo.
- Debe ejecutarse una compilación completa y probarse en el modelo/ROM objetivo para descubrir fallos de integración y ejecución.

## Compatibilidad Samsung DeX
DeX original no es una app independiente: depende de componentes privilegiados de Samsung, framework/servicios del sistema, permisos de firma y comportamiento del firmware. Los APK/JAR de Samsung aportados sirven como material de referencia para identificar interfaces y recursos, pero no convierten esta app en DeX original ni autorizan a copiar/reempaquetar componentes propietarios. En Android 10 genérico, una app normal no puede reproducir funciones del sistema como ventanas multi-actividad reales, integración completa de barra de estado, ni controles privilegiados.

DeXRust puede aproximar la interfaz y ofrecer ventanas-marco que lanzan apps por separado; no puede prometer ser idéntico al DeX original ni funcionar sin errores en todos los dispositivos.
