# Liquid Glass para menú emergente y perfil moderno

- En Ajustes se agregó una tarjeta para la ventana que aparece al mantener presionada la pantalla de inicio.
- Permite activar/desactivar Liquid Glass y ajustar la transparencia del menú mediante un deslizador (0–100%).
- Se agregó un perfil «Liquid Glass · Android 12+» con un interruptor para un acabado moderno. El proyecto mantiene primitivas compatibles con Android 10 para no introducir llamadas a APIs exclusivas de Android 12; en Android 12 y posteriores el mismo perfil se puede usar sin bloquear la app.
- La configuración se guarda en `dex_wall` (`glass_home_popup`, `glass_home_popup_opacity`, `glass_modern_profile`).
- `DesktopActivity` aplica el fondo cristal al menú contextual real del escritorio.

No compilado ni probado en dispositivo. Para verificar: abrir Ajustes, cambiar transparencia, volver al escritorio y mantener pulsado un área vacía.
