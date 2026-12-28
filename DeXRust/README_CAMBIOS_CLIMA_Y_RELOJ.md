# Cambios solicitados: reloj y clima en panel rápido

- Se quitó el fondo tipo chip/burbuja Liquid Glass detrás de la hora de la barra de tareas; la hora queda limpia, sin cápsula.
- Se añadió una tarjeta de clima al panel de ajustes rápidos con temperatura, descripción, sensación térmica, humedad y viento.
- El botón «Usar ubicación» solicita permiso de ubicación Android (precisa o aproximada).
- Consulta condiciones actuales mediante Open-Meteo por internet. El permiso se pide al usuario y no se usa ubicación hasta que la autoriza.
- Incluye mensajes para ubicación no disponible, permiso denegado y errores de conexión.

Compatibilidad de código prevista: Android 10 / API 29. No se compiló ni probó en dispositivo en esta sesión. Para obtener clima necesita conexión a internet y que Android tenga una ubicación reciente disponible.
