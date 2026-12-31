<!-- Generado desde i18n/ayuda/es.md: editá la plantilla y corré i18n/generar_ayuda.py. -->
# Ayuda de Check GNC

Check GNC es una app gratuita para Android pensada para autos con GNC. Con un adaptador OBD-II Bluetooth borra sola la falla del GNC (normalmente P0171, mezcla demasiado pobre) antes de que se prenda el Check Engine. Si aparece otra falla, no borra nada y avisa con la voz y una notificación.

**Importante:** la app no reemplaza la calibración del equipo. Con un equipo bien calibrado esta falla debería ser rara. Si aparece seguido (la app avisa si se borra 4 veces o más en una semana) o también andando a nafta, hacelo revisar. Cuando borra, anota en el historial la corrección de mezcla que intentaba la computadora, en marcha y al borrar. Si el equipo de GNC no toma esa señal, a gas no corrige nada: el valor indica que ve la mezcla pobre, no cuánto gas falta. Los equipos de inyección secuencial (5ª generación) normalmente sí la toman: ahí, un largo muy positivo solo a gas suele indicar que hay que revisar o calibrar el equipo.

## Qué necesitás

- Un celular con Android 8 o más nuevo.
- Un adaptador **ELM327 Bluetooth clásico**, de los baratos. Suele llamarse OBDII, OBD2 o V-LINK. Los adaptadores **Bluetooth LE (BLE) o Wi-Fi no funcionan**.

## Instalar

1. Descargá [check-gnc.apk](https://github.com/gabriel-tandil/check-gnc/releases/latest/download/check-gnc.apk).
2. Abrí el archivo. Android avisa que es una app de origen desconocido, porque no viene de Play Store: aceptá instalar apps desde esa fuente (el navegador o el administrador de archivos).
3. Las versiones nuevas se instalan igual, encima de la anterior, sin perder la configuración.

## La primera vez

1. Enchufá el adaptador en el conector OBD del auto, debajo del volante, y poné el contacto.
2. En los ajustes de Bluetooth del celular, emparejá el adaptador (PIN habitual: 1234 o 0000).
3. Abrí Check GNC y aceptá los permisos que pide. Si falta alguno, aparece la tarjeta **Faltan permisos**.
4. En **Adaptador OBD**, elegí el adaptador. Si no está en la lista, tocá **Actualizar lista**.
5. En **Arrancar con el auto (su Bluetooth)**, elegí el Bluetooth del auto (el de la radio o el manos libres). Así la app arranca sola cada vez que el celular se conecta al auto, y se detiene cuando te bajás.
6. Tocá **Revisar ahora**. Arriba, en la tarjeta de estado, se ve si están conectados el Bluetooth del auto y el adaptador.
7. Cuando aparezca el código que genera el GNC, tocá **Es del GNC**. Desde ahí se borra solo. También se puede escribir a mano en **Códigos del GNC (se borran solos)**.

## En el día a día

No hace falta abrir la app. Mientras el celular está conectado al auto:

- Revisa cada pocos minutos. Si solo hay códigos del GNC, los borra y verifica que el Check Engine quedó apagado.
- Si aparece otra falla, **no borra nada**, porque el borrado se lleva todos los códigos juntos y se perdería el aviso. Avisa con la voz y una notificación. Si ya sabés qué es, en la pantalla está **Borrar todo igual…**.
- En **Avisos en el viaje** están el recordatorio de luces en ruta y el aviso de motor caliente. También está el **Recordatorio del cinturón**, apagado de entrada, para autos que no avisan cuando falta el cinturón.
- Al terminar cada viaje de 3 minutos o más, anota en **Historial** un resumen: duración, temperatura máxima y corrección de mezcla. Hace falta tener activado algún aviso del viaje.
- Con **Anotar** (arriba en la pantalla) dejás una nota con la hora de algo que la app no puede saber sola. Con un toque: **Pasé a nafta**, **Pasé a gas**, **Le falta fuerza**. También podés escribir otra cosa, por ejemplo cuánta agua agregaste. Si vas manejando, que lo haga un acompañante.

### Autos que solo borran con el motor apagado

Algunos autos no dejan borrar los códigos con el motor en marcha. La app se da cuenta sola, lo avisa y lo muestra en **Códigos del GNC (se borran solos)** ("Este auto borra solo con el motor parado"). En esos autos, cuando la app te lo pida, al llegar apagá el motor y **dejá el contacto puesto unos segundos**, hasta que la voz diga que ya podés apagarlo.

## Ajustes

- **Segundo plano y avisos**: "Arrancar sola al prender el celular" y "Revisar siempre, aunque no estés en el auto".
- **Códigos del GNC (se borran solos)**: los códigos que se borran solos y "Borrar los pendientes solo al empezar el viaje" (activado, borra como mucho una vez por viaje).
- **Configuración**: idioma y unidades.
- **Activa** (arriba, en Estado): apagala si no querés que la app arranque ni revise. **Borrar solas las fallas del GNC** (en Códigos del GNC (se borran solos)): apagado, solo lee y no borra nada; útil antes de la VTV o para llevar el auto al taller.
- Algunos celulares (Xiaomi, Samsung, Huawei y otros) cierran las apps que trabajan en segundo plano. Si la app deja de arrancar sola, sacala de la optimización de batería en los ajustes del celular.

## Problemas frecuentes

- **"No se encontró el adaptador (¿auto apagado o lejos?)"**: revisá que el adaptador esté enchufado, con el contacto puesto, y emparejado en el celular.
- **"El adaptador no contesta: se conecta por Bluetooth pero no responde"**: desenchufá el adaptador y volvé a enchufarlo; algunos se cuelgan.
- **"El auto no responde (¿contacto apagado?)"**: el adaptador anda, pero la computadora del auto no contesta. Poné el contacto.
- **"cortado, sigue por OBD"**: el Bluetooth del auto se cortó con el motor en marcha (te alejaste con el celular, o la radio se conectó a otro celular). Muchas radios no se reconectan solas hasta el próximo arranque; mientras tanto la app sigue el viaje directamente con el adaptador, y deja de hacerlo cuando apagás el auto.
- Si el adaptador es BLE o Wi-Fi, no va a funcionar: hace falta uno Bluetooth clásico.

## Si algo no anda

En **Historial**, tocá **Compartir** y mandá el archivo. Trae los datos del adaptador y del auto (sin el número de serie del auto) y lo que pasó en cada revisión, para poder encontrar el problema. Podés mandarlo a quien te pasó la app o abrir un aviso en [GitHub](https://github.com/gabriel-tandil/check-gnc/issues).

---

[العربية](ar.md) · [বাংলা](bn.md) · [English](en.md) · [فارسی](fa.md) · [हिन्दी](hi.md) · [Հայերեն](hy.md) · [Italiano](it.md) · [Português](pt.md) · [Русский](ru.md) · [ไทย](th.md) · [Українська](uk.md) · [اردو](ur.md) · [Oʻzbekcha](uz.md) · [中文](zh.md)
