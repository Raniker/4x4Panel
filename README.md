# Panel 4x4

Instrumentos para manejar fuera de carretera, en un panel flotante sobre tu app de mapas (Google Maps, Maps.me, OsmAnd…). Funciona sin señal celular: usa los sensores y el GPS del teléfono.

<p>
  <img src="docs/panel.png" width="380" alt="Panel con inclinación, velocidad, rumbo y destino">
  <img src="docs/alarma.png" width="380" alt="Alarma de inclinación lateral">
</p>

> **Aviso de seguridad.** Los ángulos de inclinación son una referencia, no una garantía. El vuelco real depende de la carga, la suspensión, la velocidad y el terreno, y las aceleraciones (curvas, frenadas, saltos) alteran la lectura por momentos. Ajusta la app con el carro detenido y no la uses como única fuente de decisión.

## Qué muestra

| | |
|---|---|
| **Inclinación** lateral y frontal | Con carritos que giran, pendiente en grados y porcentaje, y alarma configurable |
| **Velocidad y rumbo** | Rumbo por GPS en movimiento y por brújula detenido |
| **Altitud** | Sobre el nivel del mar, desde los datos NMEA del GPS |
| **Parcial** | Odómetro con centésimas para seguir un roadbook; se pone en cero con pulsación larga |
| **Al inicio** | Distancia y flecha al punto de partida |
| **Luz restante** | Tiempo hasta el atardecer (o hasta el amanecer) |
| **Destino** | Desde coordenadas o un enlace de Google Maps compartido a la app |
| **Ruta grabada** | Se graba sola; **Regresar** te guía de vuelta por el mismo camino y avisa si te sales |
| **Puntos guardados** | Marca un vado o un desvío con un toque; luego úsalo como destino |
| **Máximos del día** | Inclinaciones, velocidad, altitud y distancia; solo cuentan las inclinaciones sostenidas más de un segundo |

Exporta la ruta y los puntos en **GPX** para OsmAnd, Organic Maps o Google Earth.

<p>
  <img src="docs/panel-abierto.png" width="380" alt="Panel abierto con los botones">
  <img src="docs/noche.png" width="380" alt="Modo noche">
  <img src="docs/mini.png" width="150" alt="Panel reducido">
</p>

## Uso

1. Fija el teléfono al soporte con la pantalla hacia ti.
2. En la app, concede la ubicación precisa y el permiso para mostrarse sobre otras apps, y toca **Mostrar panel**.
3. En terreno plano, toca el panel y mantén presionado **Nivelar**. Repítelo si cambias el teléfono de posición.
4. Abre tu app de mapas. Arrastra el panel para moverlo, tócalo para ver los botones y usa **Ocultar** para dejar solo los ángulos.

Para fijar un destino, en Google Maps toca **Compartir → Panel 4x4**, o pega unas coordenadas en la app (`4.6058, -74.0555`). Los enlaces cortos (`maps.app.goo.gl`) necesitan internet una vez para abrirse; guarda el destino antes de salir.

## Privacidad

- Todo se guarda solo en el teléfono: no hay cuentas, servidores ni analítica.
- La app usa internet únicamente para abrir un enlace de mapas que no trae coordenadas, y solo si es de Google Maps. Si el enlace solo trae un nombre, lo busca con el servicio de direcciones de Android y pide confirmar el punto.
- La ruta grabada sale del teléfono solo si tú la exportas.

## Compilar

Requisitos: JDK 17 y el SDK de Android (plataforma 36). Lo más simple es abrir la carpeta con Android Studio.

```sh
./gradlew assembleDebug        # APK en app/build/outputs/apk/debug/
./gradlew pruebas              # pruebas de los cálculos, sin emulador
```

La app está escrita en Java, sin librerías externas, y funciona desde Android 8.

### Instalar en el teléfono

Pasa el APK al teléfono y ábrelo; Android pedirá permitir apps de origen desconocido. En Samsung puede hacer falta apagar un momento el *Bloqueador automático* y, después de instalar, usar **Permitir ajustes restringidos** en la información de la app para conceder el permiso de mostrarse sobre otras apps. Quita también la restricción de batería para que el sistema no cierre el panel en ruta.

## Estructura

| Archivo | Qué hace |
|---|---|
| `PanelService` | Servicio en primer plano: sensores, GPS, ruta, odómetro, máximos y la ventana flotante |
| `PanelView` | Dibuja el panel y maneja los toques |
| `MainActivity` | Permisos, destino, puntos, ruta, máximos y ajustes |
| `Tilt` | Inclinación del vehículo a partir de la postura en que se niveló el teléfono |
| `Geo` | Distancias, rumbos, salida y puesta del sol, altitud NMEA |
| `Destination`, `LinkResolver` | Coordenadas y enlaces de mapas |
| `Track`, `Odometer`, `Peak` | Ruta y regreso, distancia sin ruido del GPS, máximos sostenidos |

## Licencia

[GPL-3.0](LICENSE). Puedes usarla, modificarla y compartirla; las versiones modificadas que distribuyas deben publicarse con la misma licencia.
