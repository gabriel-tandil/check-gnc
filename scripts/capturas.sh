#!/usr/bin/env bash
# Saca las capturas de la ficha de F-Droid en un emulador, con datos de ejemplo
# (ver app/src/debug/.../Demostracion.kt). Uso: scripts/capturas.sh <apk de depuración> <carpeta de salida>
set -euo pipefail
APK=$1; SALIDA=$2
PAQ=ar.gncobd
# Que el emulador termine de arrancar del todo (si no, el lanzador muestra "no responde").
sleep 45
adb shell settings put global hide_error_dialogs 1
adb shell settings put secure anr_show_background 0
adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS > /dev/null
adb install -r "$APK"
for p in android.permission.POST_NOTIFICATIONS android.permission.BLUETOOTH_CONNECT; do
  adb shell pm grant $PAQ $p || true
done
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
# Barra de estado prolija (batería y señal fijas).
adb shell settings put global sysui_demo_allowed 1
adb shell am broadcast -a com.android.systemui.demo -e command enter
adb shell am broadcast -a com.android.systemui.demo -e command battery -e level 90 -e plugged false
adb shell am broadcast -a com.android.systemui.demo -e command network -e mobile show -e level 4 -e datatype none
adb shell am broadcast -a com.android.systemui.demo -e command notifications -e visible false

captura() { adb exec-out screencap -p > "$1"; }
# Oculta las notificaciones del sistema del emulador (consola serie, teclado, etc.).
ocultarAjenas() {
  for k in $(adb shell dumpsys notification | grep -o 'key=[^ ]*' | cut -d= -f2 | tr -d '\r' | grep -v "|$PAQ|" | sort -u); do
    adb shell "cmd notification snooze --for 3600000 '$k'" > /dev/null 2>&1 || true
  done
}
demo() { adb shell am broadcast -n $PAQ/.Demostracion "$@" > /dev/null; }

# Carpeta de la ficha → idioma de la app.
for par in en-US:en es:es pt-BR:pt it:it ru:ru uk:uk fa:fa ar:ar ur:ur hi:hi bn:bn th:th zh-CN:zh uz:uz hy:hy; do
  carpeta=${par%%:*}; idioma=${par##*:}
  dir="$SALIDA/$carpeta/images/phoneScreenshots"; mkdir -p "$dir"
  adb shell am force-stop $PAQ
  adb shell cmd notification cancel_all $PAQ 2>/dev/null || adb shell service call notification 1 > /dev/null || true
  demo --es idioma "$idioma"
  # También para el sistema, así el nombre de la app en las notificaciones sale en ese idioma.
  adb shell cmd locale set-app-locales $PAQ --locales "$idioma" > /dev/null 2>&1 || true
  # Los ajustes de ejemplo antes de abrir la pantalla, para que arranque como con el auto elegido.
  demo
  adb shell am force-stop $PAQ
  adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS > /dev/null
  adb shell am start -W -n $PAQ/.MainActivity > /dev/null
  sleep 3
  demo
  sleep 2
  captura "$dir/1.png"
  # Más abajo: el historial y los ajustes.
  adb shell input swipe 540 1800 540 500 600; sleep 1
  adb shell input swipe 540 1800 540 500 600; sleep 2
  captura "$dir/2.png"
  # Las notificaciones: el aviso fijo con el último borrado y una falla que no es del GNC.
  demo --es que notificaciones
  sleep 2
  ocultarAjenas
  adb shell cmd statusbar expand-notifications
  sleep 3
  # Android agrupa las notificaciones de la app: se abre el grupo (flecha a la derecha).
  adb shell input tap 945 642
  sleep 2
  captura "$dir/3.png"
  adb shell cmd statusbar collapse
  echo "$carpeta listo"
done
