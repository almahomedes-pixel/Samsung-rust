# Samsung-rust — DeXRust

Clon del escritorio **Samsung DeX** hecho en Rust (`dexrust-core`) con una app de Android (Java,
Android 10 / API 29) que imita el DeX del **Galaxy S25 Ultra** (One UI 7).

## Dónde está el proyecto

| Ruta | Qué contiene |
| --- | --- |
| `DeXRust/` | Proyecto Android completo (fuente de trabajo), versión **0.26.0-s25-ultra-dex**. |
| `DeXRust-liquid-glass-popup-y-android12.zip` | Subida original (0.25, liquid glass). |
| `DeXRust-0.26-S25Ultra-Animaciones.zip` | Paquete actualizado: motor de resortes, **cristal esmerilado real** (`DexBlur`) y estética DeX del S25 Ultra. |
| `.github/workflows/android.yml` | Actions que compila el `.so` de Rust y arma el APK; el artefacto se llama `DeXRust-debug-apk`. |

Dentro del proyecto:

- `app/src/main/java/com/dexrust/desktop/` — `DesktopActivity` (escritorio), `DexSpring` (motor de
  animación), `DexAnim` (movimiento por superficie), `DexGlassUi`/`LiquidGlassStyle` (superficies),
  `WindowSystem`, `SplashIntroActivity`, `SettingsActivity`, servicios de accesibilidad/notificaciones.
- `app/src/main/res/` — maquetado del escritorio, teselas y drawables del tema.
- `dexrust-core/` — núcleo Rust (ventanas, espacios de trabajo, portapapeles) compilado con `cargo-ndk`.
- `openai-proxy/` — proxy del asistente.

## Notas por versión

- `README_ANIMACIONES_DEX_S25.md` — **0.26**: animaciones con resortes (One UI 7) y puesta a punto
  visual del DeX del S25 Ultra.
- `README_LIQUID_GLASS_0.25.md`, `README_QUICK_SETTINGS_TILE_0.26.md`, `README_CAMBIOS_CLIMA_Y_RELOJ.md`,
  `README_CORRECCION_PANEL_APLICACIONES.md`, `README_CORRECCIONES_0.23.md`, `README_INTERFAZ_NUEVA.md`,
  `README_LIMITACIONES_Y_VERIFICACION.md` — versiones anteriores.

## Compilar

```bash
cd dexrust-core && cargo ndk -t arm64-v8a -o ../app/src/main/jniLibs build --release
cd .. && ./gradlew :app:assembleDebug
```

Requiere Android SDK (build-tools 29+), NDK y `cargo-ndk`. El proyecto no desenfoque real del fondo:
en Android 10 no existe `RenderEffect`, las superficies esmeriladas se simulan con capas ARGB.
