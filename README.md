# Check GNC

App Android que se conecta por Bluetooth a un adaptador OBD-II **ELM327** y controla
el Check Engine que prende el equipo de GNC.

- Si la **única** falla presente es la conocida del GNC, la borra y apaga la luz.
  Cada borrado queda registrado en el historial.
- Si aparece **cualquier otra** falla, te avisa con una notificación y **no borra nada**,
  así la luz sigue funcionando como alerta.
- **Arranca sola al subir al auto:** cuando el celular se conecta al Bluetooth del auto
  (SYNC), empieza a revisar cada 2, 5, 10 o 15 minutos. Al desconectarse, se detiene.
- También tiene un modo "siempre activo" y un botón "Revisar ahora".

Pensada para un Ford EcoSport 2014 2.0, que usa OBD-II por CAN, pero sirve para
cualquier auto con OBD-II.

## Por qué no se borra una falla sola

OBD-II tiene un único comando de borrado (modo 04) y ese comando borra **todos** los
códigos a la vez. Por eso la regla es:

| Códigos activos | Qué hace la app |
|---|---|
| Ninguno | Nada |
| Solo códigos marcados como "del GNC" (confirmados o pendientes) | Borra, verifica que la luz se apagó y lo registra |
| Al menos uno desconocido, confirmado o pendiente | Avisa, lo registra y **no borra** |

Los *pendientes* son códigos que la computadora detectó pero todavía no confirmó.
Ford suele confirmar una falla y prender la luz recién en el segundo viaje en que la
detecta. Si el pendiente es del GNC, borrarlo evita que la luz llegue a prenderse. Si es
desconocido, no se borra: borrarlo en cada viaje haría que nunca llegue a prender la luz
y la falla quedaría tapada.

Si después de revisarla decidís que la falla desconocida no importa, la pantalla tiene
un botón "Borrar todo igual…", que pide confirmación.

## Cómo aprende cuál es el código del GNC

No hace falta saberlo de antemano. La primera vez que aparezca, la app lo muestra como
falla desconocida: tocás **"Es del GNC"** y se borra en ese momento. De ahí en adelante
se borra solo.
También se pueden escribir los códigos a mano o quitarlos de la lista.

Con GNC lo más común es **P0171 / P0174** (mezcla pobre) o **P0300–P0304** (fallos de
encendido).

## Uso

1. Enchufá el ELM327 en el conector OBD, debajo del volante.
2. Emparejalo desde los ajustes de Bluetooth del celular. El PIN suele ser 1234 o 0000.
3. Abrí la app, aceptá los permisos de "dispositivos cercanos" y de notificaciones,
   y elegí el adaptador en la lista.
4. Con el contacto puesto, tocá **Revisar ahora**.
5. En **Arrancar con el auto (SYNC)**, elegí el Bluetooth del auto (el que usás para
   música o llamadas). Desde ahí, cada vez que el celular se conecte al SYNC la app
   empieza a revisar, aunque esté cerrada. Mientras revisa queda una notificación fija
   con el último resultado y un botón "Detener", que la pausa hasta la próxima conexión.
6. Opcional: **Monitoreo siempre activo** revisa cada N minutos aunque no estés en el
   auto.

Al conectarse con el auto, si el motor o el adaptador todavía no responden, la app
reintenta a los 30 segundos, hasta 3 veces, y después sigue con el intervalo elegido.

Con el contacto apagado, el adaptador suele seguir con corriente pero la computadora
del auto no contesta. La app lo muestra como "El auto no responde" y vuelve a probar
en el siguiente ciclo.

## A tener en cuenta

- **Monitores de preparación (readiness):** cada borrado los reinicia. Algunas
  verificaciones técnicas los revisan, así que conviene apagar el monitoreo unos días
  antes de una VTV/RTO para que se completen.
- **Adaptación de mezcla:** el borrado también reinicia parte de lo que la computadora
  aprendió sobre la mezcla. Es normal y se recupera andando.
- **Motor en marcha:** algunas computadoras rechazan el borrado con el motor en marcha.
  Si pasa, queda registrado como error y vas a ver el aviso.
- **Batería:** muchos ELM327 siguen consumiendo con el auto apagado. Si el auto queda
  parado muchos días, desenchufalo.
- **Ahorro de batería del celular:** si Android cierra el servicio, excluí la app de la
  optimización de batería (Ajustes → Apps → Check GNC → Batería → Sin restricciones).

## Segundo plano y avisos

- **Mantener activa siempre** (activada de fábrica): la app arranca al prender el celular
  y queda esperando la conexión con el auto, con una notificación fija "Check GNC
  activo". Solo revisa cuando el celular está conectado al SYNC o con el monitoreo
  siempre activo.
- **Quitar el ahorro de batería:** pide a Android que no cierre la app. En Xiaomi,
  Huawei u Oppo además hay que activar "Inicio automático" en los ajustes del celular.
- **Aviso hablado para fallas que no son del GNC** (activado de fábrica): la voz del
  celular dice el código deletreado y qué es la falla (por ejemplo "Código P 0 3 0 0:
  fallo de encendido…"), y lo repite una vez si son una o dos fallas. Sale por el canal
  de alarma: suena aunque el celular esté en silencio o en No molestar; si el volumen de
  alarma está muy bajo, lo sube mientras habla. Hay un botón "Probar la voz". Con No
  molestar en "Silencio total" ni las alarmas suenan.
- **Borrados del GNC:** notificación normal, que respeta el volumen y el modo del celular.

## Exploración de luces (en prueba)

Objetivo: que la app avise si vas a más de cierta velocidad con las luces bajas apagadas.
Las luces no son un dato OBD-II estándar, así que primero hay que encontrar en la red CAN
del auto el mensaje que las informa. El adaptador ELM327 común solo llega a la HS-CAN; si
el dato está solo en la MS-CAN (donde suele estar el módulo de carrocería de Ford), hará
falta un adaptador con llave HS/MS.

Botón **Luces** (arriba a la derecha):

- **Grabar en cada revisión** (activado de fábrica): en cada revisión escucha la red unos
  30 segundos y guarda los mensajes junto con la velocidad y las RPM. Solo escucha: el
  modo monitor del ELM327 (`ATMA`) no manda nada al auto.
- **Grabación guiada:** con el auto quieto, grabar con luces apagadas, después con luces
  bajas, y repetir. La app muestra los bits que cambian siempre igual con las luces.
- Las grabaciones se mandan con **Compartir** (archivo `exploracion.jsonl`).

### Consultas a los módulos

El estado de las luces viaja por la red de carrocería (MS-CAN), a la que un ELM327 sin llave
no llega: escuchando la red del motor no aparece (lo que parecía el dato, el byte 7 del
mensaje 211, resultó ser un contador). Por eso la app también puede hacer consultas de
diagnóstico de solo lectura (UDS, servicio 22) a los módulos Ford por la red del motor:

1. **Buscar módulos**: pregunta a carrocería (726), tablero (720), SYNC (7D0), motor, frenos, etc.
2. **Buscar datos** en carrocería o tablero: prueba los datos 4000-4FFF y D000-DFFF
   (unos 15 minutos) y guarda los que contestan.
3. En cada grabación guiada se leen esos datos y se analizan junto con lo escuchado.

El análisis descarta los bytes que cambian solos (contadores, mediciones) y un candidato
recién se puede usar para el aviso con dos grabaciones de cada caso.

### Aviso de luces apagadas

Una vez elegido el mensaje de las luces (**"Usar para el aviso"** en un candidato), mientras
el celular está conectado al auto la app deja abierta la conexión con el adaptador y cada
5 segundos lee la velocidad (PID 0D) y escucha ese mensaje. Si vas a **80 km/h o más**
durante **15 segundos** con las luces apagadas (las dos cosas se configuran en la
pantalla Luces), dice con la voz del celular **"Por favor, encender las luces"** y lo
repite cada minuto mientras siga igual. La voz sale por el canal de alarma: suena aunque
el celular esté en silencio o en No molestar. Si no se puede leer la velocidad o las
luces, no avisa.

## Compartir el registro

En **Historial → Compartir** se genera un `.txt` con los ajustes, el estado, el historial
y el registro técnico, y se puede mandar por WhatsApp, mail, etc. El registro técnico
anota cada conexión: los avisos del Bluetooth del auto, los comandos enviados al ELM327
con su respuesta y lo que tardaron, los reintentos y los errores.

## Estructura

```
core/   Kotlin puro, sin Android: protocolo ELM327, decodificación de códigos y la
        regla de cuándo borrar, y cómo abrir y mantener la conexión (reintentos, ATI
        para ver si sigue viva). Tiene pruebas con un adaptador simulado.
app/    App Android (Jetpack Compose): Bluetooth, servicio en segundo plano,
        notificaciones, historial y pantalla.
```

## Compilar

- **Desde GitHub:** cada push a `main` compila el APK y lo publica en la release
  **"ultima"** (`check-gnc.apk`). Para instalarlo hay que permitir "instalar apps
  desconocidas".
- **Firma:** para que cada versión se instale encima de la anterior, todas tienen que
  estar firmadas con la misma clave. Por ahora la clave está en `app/firma/`
  (`check-gnc.jks` y `firma.properties`), porque el repositorio es privado. **Si el
  repositorio se hace público, antes hay que sacarla de ahí** y cargarla en tres secretos
  de GitHub: `FIRMA_ALMACEN_BASE64` (el `.jks` en base64), `FIRMA_CLAVE` y `FIRMA_ALIAS`.
  Además, la clave queda en el historial de git, así que habría que limpiarlo o
  cambiar de clave.
  **Guardá una copia de la clave:** si se pierde, la próxima versión no se va a poder
  instalar encima y habrá que desinstalar la app (se pierde el historial).
- **Local**, con Android Studio o con el SDK de Android instalado:

  ```bash
  ./gradlew :core:test           # pruebas del núcleo
  ./gradlew :app:assembleDebug   # APK en app/build/outputs/apk/debug/
  ```

  Sin SDK de Android se puede probar solo el núcleo: `./gradlew -PsoloCore :core:test`.

## Detalle del protocolo

Inicialización: `ATZ`, `ATE0`, `ATL0`, `ATS1`, `ATH0`, `ATAT1`, `ATSP0`, después `0100`
para detectar el protocolo y `ATDPN` para saber cuál es. En cada revisión:

- `03`: códigos confirmados, los que prenden la luz. Son los que deciden.
- `07`: códigos pendientes. Solo se muestran.
- `04`: borrado. Después se vuelve a leer `03` para verificar que la luz se apagó.

La lectura entiende respuestas CAN de un cuadro y de varios cuadros, respuestas de
varias ECU y los protocolos anteriores a CAN.
