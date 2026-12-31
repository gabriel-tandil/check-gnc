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
adb root > /dev/null; sleep 5; adb wait-for-device
adb shell locksettings set-disabled true > /dev/null 2>&1 || true
adb install -r "$APK"
# Los permisos se dan de nuevo después de cada cambio de idioma: el reinicio de la interfaz
# puede perder los que todavía no se guardaron.
permisos() {
  for p in android.permission.POST_NOTIFICATIONS android.permission.BLUETOOTH_CONNECT; do
    adb shell pm grant $PAQ $p || true
  done
}
# Animaciones y barra de estado prolija (batería y señal fijas). Se repite después de cada
# cambio de idioma del sistema, que reinicia la interfaz.
prepararPantalla() {
  adb shell settings put global window_animation_scale 0
  adb shell settings put global transition_animation_scale 0
  adb shell settings put global animator_duration_scale 0
  adb shell settings put global sysui_demo_allowed 1
  adb shell am broadcast -a com.android.systemui.demo -e command enter > /dev/null
  adb shell am broadcast -a com.android.systemui.demo -e command battery -e level 90 -e plugged false > /dev/null
  adb shell am broadcast -a com.android.systemui.demo -e command network -e mobile show -e level 4 -e datatype none > /dev/null
  adb shell am broadcast -a com.android.systemui.demo -e command notifications -e visible false > /dev/null
}
# Cambia el idioma de todo el sistema (hace falta root: imagen google_apis) y espera a que
# vuelva a arrancar la interfaz.
idiomaSistema() {
  adb shell "setprop persist.sys.locale $1; setprop ctl.restart zygote"
  sleep 10
  adb wait-for-device
  until adb shell pidof com.android.systemui > /dev/null 2>&1 && adb shell cmd package list packages $PAQ 2>/dev/null | grep -q $PAQ; do sleep 3; done
  sleep 25
  adb shell wm dismiss-keyguard > /dev/null 2>&1 || true
  adb shell input keyevent 82 > /dev/null 2>&1 || true
  adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS > /dev/null
  prepararPantalla
}

captura() { adb exec-out screencap -p > "$1"; }
# Oculta las notificaciones del sistema del emulador (consola serie, teclado, etc.).
ocultarAjenas() {
  for k in $(adb shell dumpsys notification | grep -o 'key=[^ ]*' | cut -d= -f2 | tr -d '\r' | grep -v "|$PAQ|" | sort -u); do
    adb shell "cmd notification snooze --for 3600000 '$k'" > /dev/null 2>&1 || true
  done
}
# Texto de la app en un idioma: texto <clave> <idioma> (el inglés es el de values/).
texto() {
  local d=app/src/main/res/values-$2
  [ -d "$d" ] && [ "$2" != en ] || d=app/src/main/res/values
  python3 -c 'import sys, xml.etree.ElementTree as E
print(next(s.text for s in E.parse(sys.argv[1]).getroot() if s.get("name") == sys.argv[2]))' "$d/strings.xml" "$1"
}
# Toca en la pantalla el elemento que tiene exactamente ese texto; falla si no está.
tocarTexto() {
  local xy
  adb shell uiautomator dump /sdcard/pantalla.xml > /dev/null
  xy=$(adb exec-out cat /sdcard/pantalla.xml | python3 -c 'import re, sys, xml.etree.ElementTree as E
for n in E.fromstring(sys.stdin.read()).iter("node"):
    if n.get("text") == sys.argv[1]:
        a, b, c, d = map(int, re.findall(r"\d+", n.get("bounds")))
        print((a + c) // 2, (b + d) // 2); break' "$1")
  [ -n "$xy" ] && adb shell input tap $xy
}
demo() { adb shell am broadcast -n $PAQ/.Demostracion "$@" > /dev/null; }

# Carpeta de la ficha : idioma de la app : idioma del sistema.
for par in en-US:en:en-US es:es:es-AR pt-BR:pt:pt-BR it:it:it-IT ru:ru:ru-RU uk:uk:uk-UA fa:fa:fa-IR ar:ar:ar-EG \
           ur:ur:ur-PK hi:hi:hi-IN bn:bn:bn-BD th:th:th-TH zh-CN:zh:zh-CN uz:uz:uz-UZ hy:hy:hy-AM; do
  IFS=: read -r carpeta idioma sistema <<< "$par"
  idiomaSistema "$sistema"
  permisos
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
  # La ventana del botón "Anotar": se busca por su texto, que cambia con el idioma.
  if tocarTexto "$(texto anotar "$idioma")"; then
    sleep 2
    captura "$dir/4.png"
    adb shell input keyevent 4; sleep 1
  else
    echo "$carpeta: no se encontró el botón Anotar"; exit 1
  fi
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
  case $idioma in ar|fa|ur) x=135 ;; *) x=945 ;; esac # De derecha a izquierda, la flecha va a la izquierda.
  adb shell input tap $x 642
  sleep 2
  captura "$dir/3.png"
  adb shell cmd statusbar collapse
  echo "$carpeta listo"
done
