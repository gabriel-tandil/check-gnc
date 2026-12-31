# Check GNC (CNG Check)

[English](#english) · [Español](#español)

## English

Android app that connects over Bluetooth to an **ELM327** OBD-II adapter and handles the
Check Engine light that a CNG (natural gas) conversion kit turns on.

**[How to install and use it](docs/ayuda/en.md)** (also in the app, with the Help button) · [other languages](docs/ayuda/)

- If the **only** fault present is the known CNG one, it clears it and the light turns off.
  Every clear is logged in the history.
- If **any other** fault shows up, it alerts you (by voice and with a notification) and
  **clears nothing**, so the light keeps working as a warning.
- **It doesn't hide the problem:** if the CNG fault shows up too often (4 times in a week), it
  tells you to have the kit calibrated, and records the fuel trim the car's computer was
  attempting.
- **Starts by itself when you get in the car:** when the phone connects to the car's
  Bluetooth (for example, the radio), it checks every 2, 5, 10 or 15 minutes, and stops when
  it disconnects. If the car's Bluetooth drops with the engine running (you walked away with
  the phone, or the radio connected to another phone), it keeps going directly with the OBD
  adapter until the car is turned off, since many radios don't reconnect by themselves. It
  also has an always-on mode and a "Check now" button.
- **While driving** it reads speed, RPM and coolant temperature every 5 seconds: it reminds
  you once per trip to turn on the headlights after driving fast for a while, and warns you
  by voice if the engine gets too hot. Optionally, it reminds you of the seat belt when the car
  starts moving, for cars without a seat belt warning.
- **Trip summary:** after each trip of 3 minutes or more, the history shows its duration, highest
  temperature and fuel trim (at least one trip alert must be on).
- **Add note button:** notes with the time. "Switched to petrol", "Switched to gas" and "Lacks
  power" are saved with one tap; anything else can be typed.

It should work with any OBD-II car with a CNG kit (any car sold since about 2001 in Europe
and Latin America, 1996 in the US) and any car audio or hands-free system with Bluetooth.

### Tested vehicles

| Vehicle | Engine | Protocol | Adapter | Result |
|---|---|---|---|---|
| Ford EcoSport 2014 (Argentina), with CNG kit | 2.0, gasoline + CNG | ISO 15765-4 CAN (11 bit, 500 kbaud) | ELM327 v1.5 and v2.1 clones, Bluetooth | Works: reads and clears codes (CNG code P0171), speed, RPM and coolant temperature. Starts with the Ford SYNC Bluetooth. |

If you try it on another car, please open an issue with the model, year, adapter and what
worked, so it can be added to the table.

### Why a single fault can't be cleared

OBD-II has a single clear command (mode 04), and it clears **all** codes at once. So the
app only clears when every active or pending code has been marked as "CNG". The first time
the CNG code shows up, the app reports it as unknown: tap **"It's CNG"** and from then on it
is cleared automatically. With CNG kits the usual codes are **P0171 / P0174** (lean mixture)
or **P0300–P0304** (misfires). If you decide an unknown fault doesn't matter, there is a
"Clear everything anyway…" button, which asks for confirmation.

### Use

1. Plug the ELM327 into the OBD port under the steering wheel and pair it in the phone's
   Bluetooth settings (PIN is usually 1234 or 0000).
2. Open the app, allow "nearby devices" and notifications, and choose the adapter.
3. With the ignition on, tap **Check now**.
4. Under **Start with the car**, choose the car's Bluetooth. From then on the app starts
   checking every time the phone connects to it, even if the app is closed.

Things to keep in mind: every clear resets the readiness monitors (turn monitoring off a few
days before an emissions inspection), some cars refuse to clear with the engine running, and
many ELM327 adapters keep drawing power with the car off.

### Languages and units

The app uses the phone's language if it has it (English otherwise), and it can be changed in
the **Settings** card. Languages: Spanish, English, Portuguese, Italian, Russian, Ukrainian,
Persian, Arabic, Urdu, Hindi, Bengali, Thai, Chinese, Uzbek and Armenian, the languages of the
countries with the most CNG cars. Each uses the local name for CNG (GNV, metano, ГБО, NGV…).
**Help wanted: translation review.** Apart from Spanish and English, the translations have
not been reviewed by native speakers yet, especially the spoken alerts. If you speak one of
these languages, please check `i18n/idiomas/<language>.py` and open an issue or a pull
request with corrections (after editing, run `python3 i18n/generar.py app/src/main/res`).

Speed and temperature follow the phone's country (mph and °F where they are used), and can
be chosen by hand in the **Settings** card.

### Build

How the app is built inside (in Spanish): [docs/ARQUITECTURA.md](docs/ARQUITECTURA.md).

Every push to `main` builds the APK and publishes it in the **"ultima"** release
(`check-gnc.apk`). Locally, with the Android SDK: `./gradlew :core:test` and
`./gradlew :app:assembleDebug`. The core (ELM327 protocol, code decoding and the clearing
rule) is plain Kotlin and can be tested without the SDK: `./gradlew -PsoloCore :core:test`.
The code and its comments are in Spanish.

### License

GPL version 3 or later: see [LICENSE](LICENSE).

## Español

App Android que se conecta por Bluetooth a un adaptador OBD-II **ELM327** y controla
el Check Engine que prende el equipo de GNC.

**[Cómo instalarla y usarla](docs/ayuda/es.md)** (también en la app, con el botón Ayuda) · [otros idiomas](docs/ayuda/)

- Si la **única** falla presente es la conocida del GNC, la borra y apaga la luz.
  Cada borrado queda registrado en el historial.
- Si aparece **cualquier otra** falla, te avisa con una notificación y **no borra nada**,
  así la luz sigue funcionando como alerta.
- **No tapa el problema:** si la falla del GNC aparece muy seguido (4 veces en una semana),
  avisa que conviene revisar la calibración del equipo, y anota la corrección de mezcla que
  intentaba la computadora.
- **Arranca sola al subir al auto:** cuando el celular se conecta al Bluetooth del auto
  (el equipo de audio o el manos libres), empieza a revisar cada 2, 5, 10 o 15 minutos. Al
  desconectarse, se detiene. Si se corta con el motor en marcha (te alejaste con el celular, o la
  radio se conectó a otro celular), sigue directamente con el adaptador OBD hasta que apagás
  el auto, porque muchas radios no se reconectan solas.
- También tiene un modo "siempre activo" y un botón "Revisar ahora".

Debería funcionar en cualquier auto con OBD-II y equipo de GNC (en Argentina y Europa, los
vendidos desde 2001 aproximadamente; en Estados Unidos, desde 1996) y con cualquier equipo de
audio o manos libres con Bluetooth.

### Vehículos probados

| Vehículo | Motor | Protocolo | Adaptador | Resultado |
|---|---|---|---|---|
| Ford EcoSport 2014 (Argentina), con equipo de GNC | 2.0, nafta + GNC | ISO 15765-4 CAN (11 bits, 500 kbaud) | Clones ELM327 v1.5 y v2.1, Bluetooth | Funciona: lee y borra códigos (el del GNC es P0171), velocidad, RPM y temperatura del refrigerante. Arranca con el Bluetooth del Ford SYNC. |

Si la probás en otro auto, abrí un issue con el modelo, el año, el adaptador y qué
funcionó, para sumarlo a la tabla.

### Por qué no se borra una falla sola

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
y la falla quedaría tapada. Un
pendiente desconocido se avisa solo con una notificación; el aviso hablado sale recién
cuando la falla se confirma y prende la luz.

Puede pasar que un código del GNC prenda la luz mientras hay otra falla desconocida que
todavía está pendiente. La app no borra, para no perder esa otra falla, pero avisa con la voz
y una notificación que la luz es del GNC y por qué no se borró.

Si después de revisarla decidís que la falla desconocida no importa, la pantalla tiene
un botón "Borrar todo igual…", que pide confirmación.

### Cómo aprende cuál es el código del GNC

No hace falta saberlo de antemano. La primera vez que aparezca, la app lo muestra como
falla desconocida: tocás **"Es del GNC"** y se borra en ese momento. De ahí en adelante
se borra solo.
También se pueden escribir los códigos a mano o quitarlos de la lista.

Con GNC lo más común es **P0171 / P0174** (mezcla pobre) o **P0300–P0304** (fallos de
encendido).

Un código que todavía no prendió la luz (pendiente) necesita un segundo viaje para prenderla.
Por eso, de fábrica, la app lo borra **una sola vez por viaje**, en la primera revisión, y si
reaparece en el mismo viaje lo deja para el próximo. Si la luz ya se prendió, lo borra
enseguida. Se cambia en la tarjeta de códigos del GNC: **Borrar los pendientes solo al
empezar el viaje**.

Hay autos que no dejan borrar los códigos con el motor en marcha. Si el auto rechaza el
borrado dos veces seguidas con el motor andando, la app lo aprende y lo avisa con una
notificación. Desde ahí borra con el motor parado: al poner el contacto antes de arrancar, o
cuando se apaga el motor. Para que no saquen la llave antes de tiempo, lo explica con la voz
durante el viaje, con el motor andando (al apagar ya puede ser tarde para escucharlo): "cuando
llegues, apagá el motor y dejá el contacto puesto unos segundos, hasta que te avise". Lo dice
una vez por viaje si la luz ya está prendida, o si el código no se pudo borrar ni al apagar ni
al poner el contacto (porque arrancaron de una). Al terminar de borrar, y después de verificar que
la falla ya no está, dice "Listo, la falla del GNC quedó borrada. Ya podés apagar el contacto". Lo aprendido se ve en la tarjeta de códigos del GNC, con un botón
**Olvidar** para volver a probar con el motor en marcha.

### Uso

1. Enchufá el ELM327 en el conector OBD, debajo del volante.
2. Emparejalo desde los ajustes de Bluetooth del celular. El PIN suele ser 1234 o 0000.
3. Abrí la app, aceptá los permisos de "dispositivos cercanos" y de notificaciones,
   y elegí el adaptador en la lista.
4. Con el contacto puesto, tocá **Revisar ahora**.
5. En **Arrancar con el auto**, elegí el Bluetooth del auto: el del equipo de audio o el
   manos libres, el que usás para música o llamadas (en Ford se llama SYNC; en otras marcas,
   por ejemplo, MyLink, Uconnect o Media Nav). Desde ahí, cada vez que el celular se conecte la app
   empieza a revisar, aunque esté cerrada. Mientras revisa queda una notificación fija
   con el último resultado y un botón "Detener", que la pausa hasta la próxima conexión.
6. Opcional: **Revisar siempre, aunque no estés en el auto** revisa cada N minutos en
   segundo plano. Solo se puede activar sin el Bluetooth del auto elegido, y gasta más
   batería.

Al conectarse con el auto, si el motor o el adaptador todavía no responden, la app
reintenta a los 30 segundos, hasta 3 veces, y después sigue con el intervalo elegido.

Con el contacto apagado, el adaptador suele seguir con corriente pero la computadora
del auto no contesta. La app lo muestra como "El auto no responde" y vuelve a probar
en el siguiente ciclo.

### A tener en cuenta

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

### Segundo plano y avisos

- **Arrancar sola al prender el celular** (activada de fábrica): la app queda esperando en
  segundo plano, casi sin gastar batería, con una notificación fija, y se activa sola
  cuando el celular se conecta al auto. Apagada, igual intenta arrancar al conectarse al
  auto, pero algunos celulares no la dejan.
- **Quitar el ahorro de batería:** pide a Android que no cierre la app. En Xiaomi,
  Huawei u Oppo además hay que activar "Inicio automático" en los ajustes del celular.
- **Aviso hablado para fallas que no son del GNC** (activado de fábrica): la voz del
  celular dice el código deletreado y qué es la falla (por ejemplo "Código P 0 3 0 0:
  fallo de encendido…"), y lo repite una vez si son una o dos fallas. Sale por el canal
  de alarma: suena aunque el celular esté en silencio o en No molestar; si el volumen de
  alarma está muy bajo, lo sube mientras habla. Hay un botón "Probar la voz". Con No
  molestar en "Silencio total" ni las alarmas suenan.
- **No reemplaza la calibración:** con un equipo bien calibrado el P0171 debería ser raro. Si la
  falla del GNC se borra 4 veces o más en 7 días, la app avisa (notificación, como mucho una vez
  por semana) que conviene revisar la calibración. Antes de cada borrado lee la corrección de
  mezcla del banco 1 (PIDs 06 y 07, corto y largo plazo) y la anota en el historial, porque el
  borrado suele reiniciar la de largo plazo. Como casi siempre se borra recién arrancado, cuando la
  de corto plazo todavía da 0, también la lee cada 30 segundos en marcha, solo con la sonda
  regulando (PID 03, lazo cerrado), y anota el promedio de las últimas 10 lecturas desde el
  borrado anterior. En el registro técnico (Compartir) quedan esas lecturas con las rpm, la
  velocidad y la temperatura: cada 30 segundos si algo cambió y, si no, cada 5 minutos. También van la carga
  del motor y la presión y temperatura de admisión, para ver si falta más gas al exigirlo.
- **Condiciones de la falla:** antes de borrar lee el cuadro congelado (modo 02), si el auto lo
  guardó, y lo anota en el registro técnico.
- **Resumen de cada viaje** de 3 minutos o más en el historial: duración, temperatura máxima y
  corrección de mezcla promedio y máxima. Necesita algún aviso del viaje activado.
- **Botón "Anotar":** en la barra de arriba, notas con la hora. "Pasé a nafta", "Pasé a gas" y "Le falta
  fuerza" se guardan con un toque; para lo demás hay un campo de texto.
- **Qué dice esa corrección:** la computadora corrige el tiempo de los inyectores de nafta.
  - En los equipos de inyección secuencial (5ª generación), el equipo de GNC normalmente parte de
    ese tiempo, así que la corrección llega al gas. Una de largo plazo muy positiva solo a gas
    suele indicar que hay que revisar o calibrar el equipo.
  - Si el equipo no toma esa señal (aspirados o con mezclador), a gas no corrige nada: la
    computadora sigue viendo pobre y la de largo plazo puede subir hasta el tope. Indica que la
    mezcla está pobre, no cuánto gas falta.
- **Solo lectura:** con "Borrar solas las fallas del GNC" apagado, la app revisa igual pero no
  borra nada: muestra las fallas del GNC (sin voz, una vez cada una en el historial) y las otras
  avisan como siempre. Sirve antes de la VTV (cada borrado reinicia los monitores de
  preparación) o para llevar el auto al taller. Para borrar a mano, el botón "Borrar todo igual…"
  de la tarjeta Estado aparece en ese modo con cualquier falla (normalmente, solo con una que
  no es del GNC).
- **Apagar la app:** el interruptor "Activa" de la tarjeta Estado la apaga del todo: no arranca
  con el celular ni al subir al auto, no revisa, no borra y no queda la notificación fija.
- **Textos de los avisos hablados:** cada aviso (luces, motor caliente y fallas) tiene un
  botón "Cambiar el texto". En el de la temperatura, `{temp}` marca dónde va la temperatura;
  en el de las fallas se cambia la frase del principio, y después se dicen los códigos.
  "Volver al original" deshace el cambio.
- **Borrados del GNC:** no tienen un aviso aparte. Se ven en la notificación fija: al
  expandirla aparece "Último borrado del GNC: P0171, 08:06".

### Avisos en el viaje

Mientras el celular está conectado al auto (o con el monitoreo siempre activo), la app lee
cada 5 segundos la velocidad, las RPM y la temperatura del líquido refrigerante. Los avisos
se configuran en la tarjeta **Avisos en el viaje** y suenan con la voz aunque el celular
esté en silencio o en No molestar.

- **Recordatorio de luces:** si vas a **80 km/h** o más durante **1 minuto** seguido, dice
  **"Por favor, encendé las luces"**. No sabe si ya están prendidas: el dato de las luces
  viaja por la red de carrocería, a la que un ELM327 común no llega. Avisa **una sola vez
  por viaje**: frenar y volver a acelerar no lo repite. Un viaje nuevo empieza al apagar el
  motor y volver a prenderlo (RPM en 0 o el auto sin contestar en dos lecturas seguidas), o
  si el celular estuvo más de 2 minutos sin leer al auto.
- **Recordatorio del cinturón** (apagado de fábrica): dice **"Acordate de ponerte el cinturón
  de seguridad"** una vez por viaje, la primera vez que el auto pasa los 10 km/h (se puede cambiar). Tampoco sabe
  si está puesto (es otro dato de la red de carrocería): sirve para autos que no avisan, o
  para que lo escuchen los de atrás. Solo habla, no deja nada en el historial.
- **Motor caliente:** si el refrigerante llega a **110 °C**, avisa con la voz y con una
  notificación, diciendo la temperatura. Mientras siga arriba, repite cada 5 minutos; si
  baja 5 grados y vuelve a subir, avisa enseguida.

### Idiomas

La app elige sola el idioma del celular, si lo tiene (si no, usa inglés), y se puede
cambiar en la tarjeta **Configuración**. Los avisos hablados usan ese mismo idioma, si el motor
de texto a voz del celular lo tiene instalado.

Idiomas: español, inglés, portugués, italiano, ruso, ucraniano, persa, árabe, urdu, hindi,
bengalí, tailandés, chino, uzbeko y armenio (los de los países con más autos a GNC). En cada
uno se usa el nombre local del GNC: GNV en Brasil, metano en Italia, ГБО en Rusia y Ucrania,
NGV en Tailandia, etc.

**Se busca ayuda para revisar las traducciones.** Salvo el español y el inglés, ningún
hablante nativo las revisó todavía, sobre todo las de los avisos hablados. Si hablás alguno
de estos idiomas, revisá `i18n/idiomas/<idioma>.py` y abrí un issue o un pull request con las
correcciones.

Los textos en español e inglés están en `i18n/textos.py`; los demás idiomas, en
`i18n/idiomas/<idioma>.py`. Después de cambiarlos hay que correr
`python3 i18n/generar.py app/src/main/res`, que comprueba que no falte ningún texto y arma
los `strings.xml` de cada idioma, la tabla de descripciones de los códigos y la lista de
idiomas de la app. Para sumar un idioma, copiá uno de esos archivos con el nombre del nuevo.

### Unidades

La velocidad y la temperatura se muestran y se dicen en las unidades del país donde está el
celular (el de la red celular o el de la SIM; si no hay, el del idioma del celular):
mph en Estados Unidos, el Reino Unido y algunos países más, y °F en Estados Unidos y unos
pocos países. En la tarjeta **Configuración** se pueden elegir a mano (km/h o mph, °C o °F).
Por dentro la app trabaja siempre en km/h y °C, que es lo que da el auto.

### Compartir el registro

En **Historial → Compartir** se genera un `.txt` con los ajustes, el estado, el historial
y el registro técnico, y se puede mandar por WhatsApp, mail, etc. El registro técnico
anota cada conexión: los avisos del Bluetooth del auto, los comandos enviados al ELM327
con su respuesta y lo que tardaron, los reintentos y los errores.

Arriba de todo va un resumen **Auto y adaptador**, de la última conexión: versión y descripción
del adaptador, voltaje de la batería, protocolo, nombre de la computadora del motor, qué datos
en vivo informa, y cuántos borrados aceptó y rechazó el auto. También el **VIN sin el número de
serie**: solo los primeros 11 caracteres, que dicen fabricante, modelo y año; los últimos 6
identifican a ese auto en particular y no se guardan.

### Estructura

```
core/   Kotlin puro, sin Android: protocolo ELM327, decodificación de códigos y la
        regla de cuándo borrar, y cómo abrir y mantener la conexión (reintentos, ATI
        para ver si sigue viva), y cuándo dar los avisos del viaje (luces y
        temperatura). Tiene pruebas con un adaptador simulado.
app/    App Android (Jetpack Compose): Bluetooth, servicio en segundo plano,
        notificaciones, historial y pantalla.
```

La explicación completa de cómo está hecha la app (piezas, flujos, decisiones de diseño,
compilación y publicación) está en [docs/ARQUITECTURA.md](docs/ARQUITECTURA.md).

### Compilar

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

### Detalle del protocolo

Inicialización: `ATZ`, `ATE0`, `ATL0`, `ATS1`, `ATH0`, `ATAT1`, `ATSP0`, después `0100`
para detectar el protocolo y `ATDPN` para saber cuál es. En cada revisión:

- `03`: códigos confirmados, los que prenden la luz. Son los que deciden.
- `07`: códigos pendientes. Solo se muestran.
- `04`: borrado. Después se vuelve a leer `03` para verificar que la luz se apagó.

La lectura entiende respuestas CAN de un cuadro y de varios cuadros, respuestas de
varias ECU y los protocolos anteriores a CAN.

### Licencia

GPL versión 3 o posterior: ver [LICENSE](LICENSE). Las bibliotecas que usa (AndroidX,
Jetpack Compose, Kotlin y kotlinx.coroutines) son Apache 2.0, compatible con la GPL 3.
