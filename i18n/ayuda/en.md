# Check GNC help

Check GNC is a free Android app for cars with a CNG (natural gas) system. With a Bluetooth OBD-II adapter it clears the CNG fault on its own (usually P0171, system too lean) before the Check Engine light comes on. If another fault shows up, it clears nothing and warns you by voice and with a notification.

**Important:** the app doesn't replace calibrating the CNG system. With a well-calibrated system this fault should be rare. If it shows up often (the app warns if it's cleared 4 or more times in a week) or also on petrol, have it checked. When it clears, it records in the history the fuel trim the car's computer was attempting, while running and when clearing. If the CNG system doesn't follow that signal, it corrects nothing on gas: the value shows that the computer sees a lean mixture, not how much gas is missing. Sequential injection systems (5th generation) normally do follow it: there, a very positive long value only on gas usually means the system needs checking or calibrating.

## What you need

- A phone with Android 8 or newer.
- A **classic Bluetooth ELM327** adapter, the cheap kind. It is usually called OBDII, OBD2 or V-LINK. **Bluetooth LE (BLE) or Wi-Fi adapters do not work.**

## Install

1. Download [check-gnc.apk](https://github.com/gabriel-tandil/check-gnc/releases/latest/download/check-gnc.apk).
2. Open the file. Android warns that the app comes from an unknown source, because it is not from the Play Store: allow installing apps from that source (the browser or the file manager).
3. New versions install the same way, over the previous one, keeping your settings.

## The first time

1. Plug the adapter into the car's OBD port, under the steering wheel, and turn the ignition on.
2. In the phone's Bluetooth settings, pair the adapter (usual PIN: 1234 or 0000).
3. Open Check GNC and accept the permissions it asks for. If one is missing, the **{{permisos_titulo}}** card appears.
4. In **{{adaptador_titulo}}**, choose the adapter. If it is not in the list, tap **{{actualizar_lista}}**.
5. In **{{auto_titulo}}**, choose the car's Bluetooth (the radio or the hands-free system). The app then starts on its own every time the phone connects to the car, and stops when you get out.
6. Tap **{{revisar_ahora}}**. At the top, the status card shows whether the car's Bluetooth and the adapter are connected.
7. When the code caused by the CNG system shows up, tap **{{es_del_gnc}}**. From then on it is cleared automatically. You can also type it in **{{conocidos_titulo}}**.

## Day to day

You don't need to open the app. While the phone is connected to the car:

- It checks every few minutes. If there are only CNG codes, it clears them and checks that the Check Engine light went off.
- If another fault shows up, **it clears nothing**, because clearing removes all codes together and the warning would be lost. It tells you by voice and with a notification. If you already know what it is, the screen has **{{borrar_todo_igual}}**.
- **{{viaje_titulo}}** has the headlights reminder on the road and the hot engine warning. There is also the **{{cinturon_titulo}}**, off by default, for cars that don't warn about an unfastened belt.
- After each trip of 3 minutes or more, it adds a summary to **{{historial}}**: duration, highest temperature and fuel trim. At least one trip alert must be on.
- With **{{anotar}}** (at the top of the screen) you leave a note with the time of something the app can't know by itself. With one tap: **{{nota_nafta}}**, **{{nota_gas}}**, **{{nota_fuerza}}**. You can also type something else, such as how much water you added. If you are driving, let a passenger do it.

### Cars that only clear with the engine off

Some cars don't allow clearing codes with the engine running. The app notices on its own, tells you, and shows it in **{{conocidos_titulo}}** ("{{motor_parado_titulo}}"). In those cars, when the app asks you to, turn the engine off when you arrive and **leave the ignition on for a few seconds**, until the voice says you can turn it off.

## Settings

- **{{segundo_titulo}}**: "{{mantener_activa}}" and "{{monitoreo_siempre}}".
- **{{conocidos_titulo}}**: the codes that are cleared automatically, and "{{borrar_inicio_titulo}}" (on: it clears at most once per trip).
- **{{config_titulo}}**: language and units.
- **{{app_activa_corto}}** (at the top, in {{estado}}): turn it off if you don't want the app to start or check. **{{borrar_auto_titulo}}** (in {{conocidos_titulo}}): when off, it only reads and clears nothing; useful before an inspection or a visit to the mechanic.
- Some phones (Xiaomi, Samsung, Huawei and others) close apps that work in the background. If the app stops starting on its own, remove it from battery optimization in the phone's settings.

## Common problems

- **"{{adaptador_no_encontrado}}"**: check that the adapter is plugged in, the ignition is on, and it is paired with the phone.
- **"{{adaptador_no_contesta}}"**: unplug the adapter and plug it back in; some of them hang.
- **"{{auto_no_responde}}"**: the adapter works, but the car's computer doesn't answer. Turn the ignition on.
- **"{{con_sigue_obd}}"**: the car's Bluetooth dropped with the engine running (you walked away with the phone, or the radio connected to another phone). Many radios don't reconnect by themselves until the next start; meanwhile the app keeps following the trip directly through the adapter, and stops when you turn the car off.
- If the adapter is BLE or Wi-Fi, it won't work: you need a classic Bluetooth one.

## If something doesn't work

In **{{historial}}**, tap **{{compartir}}** and send the file. It includes the adapter and car details (without the car's serial number) and what happened in each check, so the problem can be found. Send it to whoever gave you the app, or open an issue on [GitHub](https://github.com/gabriel-tandil/check-gnc/issues).
