# Arquitectura de Check GNC

Este documento explica cómo está hecha la app por dentro: qué parte hace cada cosa, cómo se
comunican, y por qué se decidió hacerlo así. Está pensado para alguien que conoce la app
desde afuera y quiere entender (o modificar) el código.

## 1. La idea en una frase

Un **servicio de Android** que se despierta cuando el celular se conecta al Bluetooth del auto,
habla por Bluetooth con un **adaptador ELM327** enchufado en el conector OBD-II, lee los códigos
de falla del motor y **decide**: si son todos "del GNC" (los que el usuario marcó como tales,
típicamente P0171) los borra; si hay alguno desconocido avisa. Mientras dura el viaje, además, lee velocidad, RPM y temperatura cada 5
segundos para los avisos de luces y de motor caliente.

```mermaid
flowchart LR
    Auto[(Computadora del auto<br/>ECU)] -- bus OBD-II --> ELM[Adaptador ELM327]
    ELM -- Bluetooth serie --> App[Check GNC<br/>en el celular]
    Radio[Radio / manos libres<br/>del auto] -. "Bluetooth conectado<br/>(aviso de Android)" .-> App
    App --> Voz((Voz))
    App --> Notif((Notificaciones))
    App --> Pantalla((Pantalla))
```

## 2. Cómo está organizado el repositorio

```
core/            Lógica pura (Kotlin sin Android): protocolo OBD, decisiones, avisos de viaje.
  src/main/...   El código.
  src/test/...   Pruebas automáticas (66 casos), corren en cualquier computadora.
app/             La app Android: servicio, Bluetooth, pantalla, notificaciones, voz.
  src/main/...   El código de la app.
  src/debug/...  Solo en la versión de prueba: datos de demostración para las capturas.
  firma.gradle   Cómo se firma el APK (aparte, por F-Droid; ver §8).
i18n/            Los textos en 15 idiomas y el script que arma los strings.xml.
fastlane/        La ficha de la tienda (F-Droid): descripciones, capturas, novedades.
fdroid/          La receta para F-Droid (ar.gncobd.yml).
scripts/         capturas.sh: saca las capturas en un emulador.
.github/         Los procesos automáticos de GitHub Actions (compilar, capturas, reproducible).
docs/            Este documento.
```

### ¿Por qué dos módulos (`core` y `app`)?

Todo lo que se puede decidir **sin** Android (cómo interpretar una respuesta del ELM327, qué
códigos borrar, cuándo avisar de las luces) vive en `core`. Eso tiene dos ventajas:

- **Se puede probar** con pruebas automáticas, sin celular ni auto. Las pruebas simulan
  respuestas reales de adaptadores (incluidas las raras de clones baratos).
- **Queda separado** lo que es "regla del negocio" de lo que es "fontanería" de Android.

`app` usa `core` y le pone lo concreto: el Bluetooth real, el reloj, la pantalla.

## 3. El núcleo (`core`)

| Archivo | Qué hace |
|---|---|
| `SesionElm.kt` | El "diálogo" con el ELM327: lo inicializa (`ATZ`, `ATE0`, `ATSP0`…), lee códigos confirmados (modo `03`) y pendientes (modo `07`), los borra (modo `04`) y lee velocidad, RPM y temperatura (modo `01`, PIDs `0D`, `0C`, `05`). Define la interfaz `TransporteElm` ("mandá este texto y devolveme la respuesta"), que en la app implementa el Bluetooth. |
| `RespuestaObd.kt` | Interpreta el texto que contesta el adaptador: con o sin espacios, varias computadoras respondiendo a la vez, mensajes CAN partidos en varias líneas, y errores (`NO DATA`, `UNABLE TO CONNECT`, `CAN ERROR`…). |
| `Dtc.kt` | Convierte los dos bytes de un código en texto (`01 71` → `P0171`) y valida códigos escritos a mano. |
| `Politica.kt` | **La decisión central.** Con los códigos leídos y la lista de "conocidos del GNC" devuelve una de tres respuestas: `SinFallas`, `BorrarConocidas` o `HayDesconocidas`. |
| `ConexionElm.kt` | Las reglas para abrir la conexión: cuántas veces reintentar, cuándo probar otra forma de conectar, cómo saber si una conexión abierta sigue viva. |
| `Mezcla.kt` | La corrección de mezcla que intenta la computadora: promedio en marcha y qué lecturas vale la pena anotar en el registro. |
| `ResumenViaje.kt` | Junta las lecturas de un viaje y arma su resumen para el historial (duración, temperatura máxima, mezcla). |
| `VigiaViaje.kt` | Recibe cada lectura del viaje (velocidad, RPM, temperatura) y decide si hay que dar un aviso ahora. Lleva la cuenta del "viaje" (empieza al prender el motor). |
| `AvisoSinAuto.kt` | Decide cuándo anotar en el historial que el Bluetooth del auto se cortó con el motor en marcha: recién al minuto, si el motor sigue andando, y una vez por viaje. |
| `TextoVoz.kt` | Arma las frases a decir en voz alta (por ejemplo, deletrea `P 0 3 0 0`). |

### La regla de borrado (`Politica`)

OBD-II **no permite borrar un código solo**: el modo `04` borra todos juntos. Por eso:

- Si **todos** los códigos (confirmados y pendientes) son conocidos del GNC → se borran.
  Borrar también los pendientes evita que la luz llegue a prenderse.
- Si hay **alguno desconocido** → no se borra **nada**. Si se borrara, se perdería el aviso de
  la falla nueva, y un pendiente borrado en cada viaje nunca llegaría a prender la luz.
- Las desconocidas que todavía son solo **pendientes** se avisan con notificación; la **voz**
  avisa recién cuando la falla se confirma (prende el Check Engine).
- Si un código **del GNC** prende la luz mientras hay una desconocida **solo pendiente**, no se
  borra, pero se avisa con voz y notificación por qué (`avisarGncBloqueada`); si no, la luz
  quedaría prendida sin explicación, porque la desconocida no cambió. Se avisa una vez por
  código (`Almacen.gncBloqueadas`). Con una desconocida además se descartan los postergados
  (no son lo que prende la luz) y se deja de esperar el motor parado.
- **Una vez por viaje** (ajuste "Borrar los pendientes solo al empezar el viaje", activado de
  fábrica): un pendiente del GNC se borra en la primera revisión con respuesta de cada viaje; si
  reaparece en el mismo viaje se deja (`Revision.postergado`), porque un pendiente necesita un
  segundo viaje para prender la luz. Los confirmados se borran siempre enseguida. Empieza un
  viaje nuevo al conectarse al auto, al arrancar el monitoreo, cuando el motor se vuelve a
  prender (y ahí se revisa en el momento) o cuando el auto deja de contestar.
- **Autos que solo borran con el motor parado** (`Ajustes.borrarConMotorParado`, lo aprende la
  app): si el borrado se rechaza con el motor en marcha (RPM ≥ 300), se reintenta en la
  revisión siguiente; con `RECHAZOS_PARA_APRENDER` (2) rechazos seguidos (`Almacen.rechazosConMotor`)
  se activa el ajuste, se anota en el historial y se avisa con una notificación. Desde ahí, con
  el motor en marcha no se manda el `04` y se marca `borrarAlApagar`. Qué hacer al llegar se
  explica antes, con la voz y la notificación, con el motor en marcha (al apagar ya pueden estar
  sacando la llave y no se escucharía), una vez por viaje: si la luz está prendida, o si en la
  primera revisión del viaje el motor ya anda y el código sigue (no se pudo borrar ni al apagar
  ni al poner el contacto). La vigilancia del viaje corre aunque estén apagados los avisos de
  luces y temperatura; cuando ve que el motor se apaga, pone `motorParado` y
  `esperandoContacto`, muestra una notificación y el servicio revisa (y borra) en el momento.
  Al terminar, y verificado que el código ya no está, la voz dice "Listo, la falla del GNC
  quedó borrada. Ya podés apagar el contacto"; si no se llegó a borrar, la
  notificación lo dice y se intenta al empezar el viaje siguiente. Con el motor parado se borran
  también los
  pendientes. En la tarjeta de códigos del GNC, **Olvidar** (`Monitor.olvidarMotorParado`)
  vuelve al comportamiento normal.

### El vigía del viaje (`VigiaViaje`)

- **Luces:** como el auto no informa si las luces están prendidas, avisa **una vez por viaje**
  cuando se va un rato seguido (de fábrica, 1 minuto) a cierta velocidad o más (80 km/h).
- **Cinturón** (si está activado): tampoco se sabe si está puesto; avisa **una vez por viaje** la
  primera vez que se pasa la velocidad elegida (de fábrica, 10 km/h).
- **Motor caliente:** avisa cuando el refrigerante llega a la temperatura elegida (110 °C);
  repite cada 5 minutos mientras siga arriba; si baja 5 grados, se "rearma".
- **Viaje nuevo:** cuando el motor se apaga (RPM 0 en dos lecturas seguidas) o pasan 2 minutos
  sin lecturas.
- Una lectura que falla no cuenta ni a favor ni en contra.

## 4. La app (`app`)

### Las piezas y quién habla con quién

```mermaid
flowchart TB
    subgraph Android
        BT[ConexionAutoReceiver<br/>Bluetooth del auto conectado/desconectado]
        Boot[ArranqueReceiver<br/>celular prendido / app actualizada]
    end
    UI[Pantalla<br/>MainActivity y Tarjeta*.kt]
    Serv[ServicioMonitor<br/>servicio en primer plano]
    Mon[Monitor<br/>estado compartido + revisión]
    Core[[core<br/>SesionElm · Politica · VigiaViaje]]
    TB[TransporteBluetooth]
    Alm[(Almacen<br/>ajustes, historial, registro técnico)]
    Avisos[Notificaciones · Voz · Frases]

    BT --> Serv
    Boot --> Serv
    UI -- órdenes --> Serv
    UI -- lee estado --> Mon
    Serv --> Mon
    Mon --> Core
    Mon --> TB
    Mon --> Alm
    Mon --> Avisos
```

| Archivo | Qué hace |
|---|---|
| `Monitor.kt` | **El corazón de la app.** Un objeto único que guarda el estado que ven la pantalla y el servicio (último resultado, ajustes, historial, datos en vivo, estado del adaptador) y hace la revisión: conecta, consulta, decide, borra, registra y avisa. Un candado (`Mutex`) asegura que nunca haya dos conversaciones con el adaptador al mismo tiempo. |
| `ServicioMonitor.kt` | El servicio en primer plano (el de la notificación fija). Maneja los **dos bucles**: la revisión de códigos cada N minutos y la vigilancia del viaje cada 5 segundos. Recibe órdenes ("revisar ahora", "borrar todo", "detener", "auto conectado"). |
| `ConexionAutoReceiver.kt` | Escucha el aviso de Android "se conectó/desconectó un dispositivo Bluetooth". Si es el del auto, arranca o corta la revisión. Funciona aunque la app esté cerrada. Un corte cuenta recién si dura 8 s (muchas radios se desconectan y reconectan en menos de un segundo al dar arranque). Si se corta con el motor en marcha (la última lectura lo vio andando hace poco), no corta: sigue el viaje directo con el adaptador (`Ajustes.siguePorAdaptador`), buscándolo cada 30 s, hasta que el auto deja de contestar o pasan 30 min sin encontrarlo; muchas radios no se reconectan solas. En el historial se anota recién si el corte dura 1 minuto con el motor en marcha (`AvisoSinAuto.kt`): al arrancar la radio puede tardar unos 20 s en quedar conectada, y al bajarse puede apagarse antes que el motor. "Revisar ahora" con el motor en marcha y sin la radio también lo activa. |
| `ArranqueReceiver.kt` | Al prender el celular o actualizar la app, vuelve a levantar el servicio si corresponde, y se fija si el auto ya estaba conectado. |
| `TransporteBluetooth.kt` | La conexión Bluetooth real con el adaptador (perfil serie, SPP). Implementa `TransporteElm` de `core`. |
| `Almacen.kt` | Guarda los ajustes (`SharedPreferences`), el historial (`historial.json`, hasta 1000 eventos) y el registro técnico (`tecnico.log`, hasta ~400 KB). Define `Ajustes`. |
| `Notificaciones.kt` | Los canales y las notificaciones: la fija del servicio, fallas, borrados, errores, luces, temperatura. |
| `Voz.kt` | Los avisos hablados (texto a voz de Android). Salen por el **canal de alarma**: suenan aunque el celular esté en silencio. Si el volumen de alarma está muy bajo, lo sube mientras habla y lo restaura. |
| `Frases.kt` | Las frases de voz: la original de cada idioma, o la que escribió el usuario. |
| `Descripciones.kt` | La descripción de los ~56 códigos más comunes, en el idioma de la app. |
| `Idioma.kt`, `Idiomas.kt` | El idioma de la app (el del celular o uno elegido). |
| `Unidades.kt` | km/h ↔ mph y °C ↔ °F. Por dentro todo va en km/h y °C; solo se convierte para mostrar y decir. |
| `Compartir.kt` | Arma un `.txt` con un resumen del auto y del adaptador, ajustes, historial y registro técnico para mandar por WhatsApp/mail cuando algo falla. El resumen lo arma `Monitor.guardarInfo` en cada conexión con `SesionElm.leerInfo` (`core/InfoAuto.kt`): ATI, AT@1, ATRV, ATDP, VIN (09 02, solo los primeros 11 caracteres) y nombre de la computadora (09 0A). |
| `Ayuda.kt` | La ayuda dentro de la app (botón "Ayuda" de la barra de arriba), sin internet. Se muestra en lugar de la pantalla principal y no en un diálogo, porque en un diálogo los botones de navegación del celular tapaban el final; "Atrás" la cierra: lee `assets/ayuda/<idioma>.md` y muestra ese Markdown sencillo. |

**La pantalla** (Jetpack Compose) está repartida en:

| Archivo | Contenido |
|---|---|
| `MainActivity.kt` | La actividad, los permisos y la lista de tarjetas (`Pantalla`). |
| `TarjetaEstado.kt` | Estado: recuadros de conexión, resultado, datos en vivo, códigos y botones. |
| `TarjetasDispositivos.kt` | Elegir el adaptador OBD y el Bluetooth del auto. |
| `TarjetaViaje.kt` | Avisos en el viaje y la edición de los textos hablados. |
| `TarjetasAjustes.kt` | Segundo plano, códigos del GNC, Configuración y Acerca de. |
| `Componentes.kt` | Piezas comunes: tarjeta, tarjeta plegable, campo numérico, fila del historial. |

### Cómo fluye el estado

`Monitor` expone el estado como `StateFlow` (valores "observables"). La pantalla y la
notificación fija **se suscriben**: cuando la revisión cambia algo, se redibujan solas. Nadie
le pregunta nada al servicio; todos miran a `Monitor`.

Dos propiedades de `Ajustes` resumen todo el comportamiento del servicio:

- `debeMonitorear`: **hay que estar revisando.** Con el Bluetooth del auto elegido, solo mientras
  está conectado; si no, cuando está "Revisar siempre" activado.
- `servicioNecesario`: **el servicio tiene que estar vivo** (revise o no): si está "Arrancar sola
  al prender el celular" o si hay que monitorear.

## 5. Qué pasa al subir al auto (paso a paso)

```mermaid
sequenceDiagram
    participant A as Android
    participant R as ConexionAutoReceiver
    participant S as ServicioMonitor
    participant M as Monitor
    participant E as ELM327
    A->>R: Bluetooth del auto conectado
    R->>M: autoConectado = true
    R->>S: AUTO_CONECTADO
    S->>S: espera 6 s (el Bluetooth está ocupado con audio y llamadas)
    S->>M: revisar()
    M->>E: conectar (hasta 3 formas, hasta 3 intentos)
    M->>E: ATZ, ATE0, … 0100 (busca protocolo)
    M->>E: 03 (confirmados), 07 (pendientes)
    M->>M: Politica.decidir()
    alt todos conocidos
        M->>E: 04 (borrar) y vuelve a leer para verificar
    else hay desconocidos
        M->>M: notificación (+ voz si está confirmada)
    end
    loop cada 5 s mientras dure el viaje
        S->>M: vigilarViaje()
        M->>E: 010D, 010C, 0105
        M->>M: VigiaViaje.actualizar() → ¿aviso de luces o temperatura?
    end
    loop cada N minutos
        S->>M: revisar()
    end
    A->>R: Bluetooth del auto desconectado
    R->>S: cortar revisión, cerrar conexión
```

Detalles que costaron y vale la pena saber:

- **La conexión con el adaptador queda abierta** durante el viaje y se reutiliza (antes de usarla
  se manda `ATI` para ver si sigue viva). Abrirla cada vez era lento y fallaba más.
- **Tres formas de conectar** (segura, insegura y "canal 1"): muchos clones de ELM327 solo
  aceptan alguna. Se recuerda la que funcionó y se prueba primero.
- **"Despertar" sin mandar nada**: algunos adaptadores toman cualquier caracter como Enter y
  repiten el último comando; por eso al conectar primero se escucha y después se habla.
- **Reintentos al subir:** si el motor o el adaptador tardan, se reintenta 3 veces cada 30 s antes
  de pasar al intervalo normal.
- **Errores sueltos** en la vigilancia del viaje se reintentan a los 5 s; recién después de varios
  seguidos espera 30 s. Los últimos datos en vivo quedan a la vista (apagados si son viejos).
- **Si la app se entera tarde** (se actualizó o abrió con el celular ya conectado), comprueba
  el estado real del Bluetooth (`Monitor.comprobarAuto`).
- **"Detener"** en la notificación pausa hasta la próxima conexión con el auto.

## 6. Idiomas (`i18n/`)

Los textos **no** se editan en los `strings.xml` (se generan). La fuente es:

- `i18n/textos.py`: cada texto con su clave, en español y en inglés (inglés es el idioma por
  defecto de Android, el que se usa si el celular está en un idioma que la app no tiene).
- `i18n/idiomas/<idioma>.py`: los otros 13 idiomas, clave → texto, más las descripciones de
  códigos.

`python3 i18n/generar.py app/src/main/res` arma todos los `strings.xml` y **verifica** que cada
idioma tenga todas las claves y los mismos huecos (`%1$s`, `%1$d`). Si falta algo, falla.

La **ayuda** sale de `i18n/ayuda/<idioma>.md`, plantillas donde `{{clave}}` es el texto de la
app (así nombra los botones igual que la pantalla). `python3 i18n/generar_ayuda.py` arma las
páginas de GitHub (`docs/ayuda/`) y la copia de la app (`app/src/main/assets/ayuda/`). Hay que
correrlo cuando cambia una plantilla o un texto que la ayuda nombra.

## 7. Datos guardados

Todo queda **en el celular**, nada se manda a internet (la app ni siquiera pide permiso de
internet).

| Qué | Dónde | Límite |
|---|---|---|
| Ajustes | `SharedPreferences` "gncobd" | — |
| Historial (lo que se ve en pantalla) | `historial.json` | 1000 eventos |
| Registro técnico (cada comando y respuesta, para diagnosticar) | `tecnico.log` | ~400 KB, se recorta lo más viejo |

## 8. Compilación, firma y publicación

Todo pasa en **GitHub Actions** (`.github/workflows/`):

| Proceso | Cuándo | Qué hace |
|---|---|---|
| `build.yml` "Compilar APK" | En cada cambio a `main` | Corre las pruebas de `core`, compila, firma con la clave fija, publica la release `vX.Y` con `check-gnc-X.Y.apk`, actualiza la release `ultima` y crea la etiqueta. |
| `reproducible.yml` | En cada cambio a `main` | Compila dos veces en condiciones distintas (otro JDK, otra carpeta) y comprueba con `apksigcopier` que salga el mismo APK. Es lo que pide F-Droid para publicar con nuestra firma. |
| `capturas.yml` | A mano | Levanta un emulador, carga datos de demostración y saca las capturas en los 15 idiomas (`scripts/capturas.sh`). Las deja en la release `capturas`. |

- **Versión:** en `app/build.gradle.kts` (`versionCode` y `versionName`). Cada número nuevo
  lleva su archivo de novedades en `fastlane/metadata/android/<idioma>/changelogs/<versionCode>.txt`.
- **Firma:** la configuración está en `app/firma.gradle`, separada a propósito: F-Droid borra
  las líneas de firma de `build.gradle.kts` antes de compilar y eso rompía el archivo. La clave
  está en los secretos del repositorio, nunca en el código. Todas las versiones van firmadas con
  la misma clave, por eso se instalan una encima de otra.
- **F-Droid:** la receta está en `fdroid/ar.gncobd.yml`. El pedido quedó en espera por la regla
  de F-Droid de 6 meses de antigüedad del proyecto.

## 9. Pruebas

`./gradlew -PsoloCore :core:test` corre las pruebas de `core` sin necesitar el SDK de Android.
Cubren la interpretación de respuestas (incluidas las de clones raros), la decodificación de
códigos, la política de borrado, la conexión con reintentos, el vigía del viaje y las frases.
La parte Android (Bluetooth, servicio, pantalla) no tiene pruebas automáticas: se prueba en el
auto, y para eso está el **registro técnico** que se comparte desde la app.

## 10. Cambios comunes

- **Cambiar o agregar un texto:** editarlo en `i18n/textos.py` y en cada `i18n/idiomas/*.py`,
  correr `python3 i18n/generar.py app/src/main/res`.
- **Agregar la descripción de un código:** `i18n/textos.py` (tabla `DTC`), los idiomas y la
  lista de `Descripciones.kt`. La lista de códigos "del GNC" no viene de fábrica: la arma cada
  usuario desde la app (botón "Es del GNC" o la tarjeta de códigos), y se guarda en los ajustes.
- **Sacar una versión:** subir `versionCode`/`versionName`, renombrar los changelogs al nuevo
  `versionCode`, subir a `main`. Actions hace el resto.
- **Cambiar una regla** (qué se borra, cuándo avisa): en `core`, con su prueba en `core/src/test`.

## 11. Limitaciones conocidas

- Solo Android, y solo adaptadores **Bluetooth clásico** (no BLE ni Wi-Fi), que es lo que no
  funciona con iPhone.
- Saber si el celular ya está conectado al auto usa un método oculto de Android; en algunos
  celulares no está y la app depende del aviso de conexión.
- Algunas marcas (Xiaomi, Huawei, Oppo) cierran apps en segundo plano aunque se les pida que no.
- El modo `04` borra todos los códigos y reinicia los monitores de preparación (readiness): si
  justo hay que pasar una verificación técnica que los revise, conviene no borrar antes.
