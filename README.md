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

## Avisos en el viaje

Mientras el celular está conectado al auto (o con el monitoreo siempre activo), la app lee
cada 5 segundos la velocidad, las RPM y la temperatura del líquido refrigerante. Los avisos
se configuran en la tarjeta **Avisos en el viaje** y suenan con la voz aunque el celular
esté en silencio o en No molestar.

- **Recordatorio de luces:** si vas a **80 km/h** o más durante **1 minuto** seguido, dice
  **"Por favor, encender las luces"**. No sabe si ya están prendidas: el dato de las luces
  viaja por la red de carrocería, a la que un ELM327 común no llega. Avisa **una sola vez
  por viaje**: frenar y volver a acelerar no lo repite. Un viaje nuevo empieza al apagar el
  motor y volver a prenderlo (RPM en 0 o el auto sin contestar en dos lecturas seguidas), o
  si el celular estuvo más de 2 minutos sin leer al auto.
- **Motor caliente:** si el refrigerante llega a **110 °C**, avisa con la voz y con una
  notificación, diciendo la temperatura. Mientras siga arriba, repite cada 5 minutos; si
  baja 5 grados y vuelve a subir, avisa enseguida.

## Idiomas

La app elige sola el idioma del celular, si lo tiene (si no, usa inglés), y se puede
cambiar en la tarjeta **Idioma**. Los avisos hablados usan ese mismo idioma, si el motor
de texto a voz del celular lo tiene instalado.

Idiomas: español, inglés, portugués, italiano, ruso, ucraniano, persa, árabe, urdu, hindi,
bengalí, tailandés, chino, uzbeko y armenio (los de los países con más autos a GNC). En cada
uno se usa el nombre local del GNC: GNV en Brasil, metano en Italia, ГБО en Rusia y Ucrania,
NGV en Tailandia, etc. Las traducciones no fueron revisadas por hablantes nativos: si
encontrás un error, corregilo en el archivo del idioma.

Los textos en español e inglés están en `i18n/textos.py`; los demás idiomas, en
`i18n/idiomas/<idioma>.py`. Después de cambiarlos hay que correr
`python3 i18n/generar.py app/src/main/res`, que comprueba que no falte ningún texto y arma
los `strings.xml` de cada idioma, la tabla de descripciones de los códigos y la lista de
idiomas de la app. Para sumar un idioma, copiá uno de esos archivos con el nombre del nuevo.

## Compartir el registro

En **Historial → Compartir** se genera un `.txt` con los ajustes, el estado, el historial
y el registro técnico, y se puede mandar por WhatsApp, mail, etc. El registro técnico
anota cada conexión: los avisos del Bluetooth del auto, los comandos enviados al ELM327
con su respuesta y lo que tardaron, los reintentos y los errores.

## Estructura

```
core/   Kotlin puro, sin Android: protocolo ELM327, decodificación de códigos y la
        regla de cuándo borrar, y cómo abrir y mantener la conexión (reintentos, ATI
        para ver si sigue viva), y cuándo dar los avisos del viaje (luces y
        temperatura). Tiene pruebas con un adaptador simulado.
app/    App Android (Jetpack Compose): Bluetooth, servicio en segundo plano,
        notificaciones, historial y pantalla.
```

## Compilar

- **Desde GitHub:** cada push a `main` compila el APK y lo publica en la release
  **"ultima"** (`check-gnc.apk`). Para instalarlo hay que permitir "instalar apps
  desconocidas".
- **Firma:** para que cada versión se instale encima de la anterior, todas tienen que
  estar firmadas con la misma clave. La clave no está en el repositorio: GitHub la toma
  de tres secretos del repositorio, `FIRMA_ALMACEN_BASE64` (el `.jks` en base64),
  `FIRMA_CLAVE` y `FIRMA_ALIAS`. Sin ellos no se publica la release. Para compilar firmado
  en otra máquina, poné `check-gnc.jks` y `firma.properties` en `app/firma/` (git la ignora).
  **Guardá una copia de la clave fuera de GitHub:** los secretos no se pueden volver a leer,
  y si se pierde la clave la próxima versión no se va a poder instalar encima (hay que
  desinstalar la app y se pierde el historial).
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

## Licencia

GPL versión 3 o posterior: ver [LICENSE](LICENSE). Las bibliotecas que usa (AndroidX,
Jetpack Compose, Kotlin y kotlinx.coroutines) son Apache 2.0, compatible con la GPL 3.
