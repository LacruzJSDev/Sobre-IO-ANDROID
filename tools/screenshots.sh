#!/usr/bin/env bash
# Captures the main screens of the debug app on a phone and a tablet emulator, in Spanish and English, light and dark,
# against the LOCAL Supabase stack seeded with the demo household (Sobre-IO-DB: tools/demo-seed.sh).
# Output: <OUT>/<lang>/<device>-<mode>-<screen>.png, ready to copy into Sobre-IO-WEB/src/assets/screens/<lang>/.
#
#   tools/screenshots.sh avds        create the two throwaway emulators (once)
#   tools/screenshots.sh             build, install and capture everything
#   tools/screenshots.sh --no-build  capture with the debug APK already built
#
# Variables: OUT (default build/screenshots), DEVICES ("phone tablet"), LANGS ("es en"), MODES ("light dark"),
#            DEMO_EMAIL / DEMO_PASSWORD (the demo user of Sobre-IO-DB, see its README).
# It only uses the AVDs "sobreio-shots-phone" and "sobreio-shots-tablet" and wipes THEIR data: never your own
# emulators or phone. It refuses to build when the development connection of local.properties (the DEV_… keys, or the
# old unprefixed ones; the debug build uses it) points to anything but the local stack, so the captures can never show
# real data. Needs python3, adb and the emulator from the Android SDK.
set -euo pipefail
cd "$(dirname "$0")/.."

SDK=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$(sed -n 's/^sdk.dir=//p' local.properties 2>/dev/null || true)}}
SDK=${SDK:-$HOME/Library/Android/sdk}
export PATH="$SDK/platform-tools:$SDK/emulator:$PATH"

OUT=${OUT:-build/screenshots}
DEVICES=${DEVICES:-"phone tablet"}
LANGS=${LANGS:-"es en"}
MODES=${MODES:-"light dark"}
DEMO_EMAIL=${DEMO_EMAIL:-marta.demo@sobre-io.test}
DEMO_PASSWORD=${DEMO_PASSWORD:-Demo-Sobre-IO-2026}
# The debug build's package: DEBUG_APPLICATION_ID_SUFFIX (optional, app/build.gradle.kts) adds e.g. ".dev"
APP=dev.lacruzjs.sobreio$(sed -n 's/^DEBUG_APPLICATION_ID_SUFFIX=[[:space:]]*//p' local.properties 2>/dev/null | tr -d '[:space:]' || true)
APK=app/build/outputs/apk/debug/app-debug.apk
GROUP_NAME=Casa

# --- The throwaway emulators -------------------------------------------------------------------------------------
make_avd() { # name width height density orientation
  local dir="${ANDROID_AVD_HOME:-$HOME/.android/avd}" src="$HOME/.android/avd"
  [ -d "$dir/$1.avd" ] && return 0
  local base; base=$(ls -d "$src"/*.avd 2>/dev/null | grep -v sobreio-shots | head -1) || true
  [ -n "$base" ] || { echo "Create any emulator in Android Studio first: it is the template." >&2; exit 1; }
  mkdir -p "$dir/$1.avd"
  sed -e "s#^hw.lcd.width=.*#hw.lcd.width=$2#; s#^hw.lcd.height=.*#hw.lcd.height=$3#; s#^hw.lcd.density=.*#hw.lcd.density=$4#" \
      -e "s#^hw.initialOrientation=.*#hw.initialOrientation=$5#; s#^AvdId=.*#AvdId=$1#; s#^avd.ini.displayname=.*#avd.ini.displayname=$1#" \
      -e '/^skin\./d; /^showDeviceFrame/d' "$base/config.ini" > "$dir/$1.avd/config.ini"
  local target; target=$(sed -n 's/^target=//p' "${base%.avd}.ini")
  printf 'avd.ini.encoding=UTF-8\npath=%s/%s.avd\npath.rel=avd/%s.avd\ntarget=%s\n' "$dir" "$1" "$1" "$target" > "$dir/$1.ini"
  echo "Created emulator $1"
}
if [ "${1:-}" = avds ]; then
  make_avd sobreio-shots-phone 1080 2400 420 portrait
  make_avd sobreio-shots-tablet 2560 1600 320 landscape
  exit 0
fi

# --- Build ---------------------------------------------------------------------------------------------------------
if [ "${1:-}" != --no-build ]; then
  # Same rule as shared/build.gradle.kts: any DEV_ connection key means the DEV_ set is used whole
  prefix=
  grep -qE '^DEV_(SUPABASE_URL|SUPABASE_URL_IOS|SUPABASE_PUBLISHABLE_KEY|GOOGLE_WEB_CLIENT_ID)=[[:space:]]*[^[:space:]]' local.properties 2>/dev/null && prefix=DEV_
  url=$(sed -n "s/^${prefix}SUPABASE_URL=//p" local.properties 2>/dev/null | tr -d '\\' || true)
  case "${url:-http://10.0.2.2:54321}" in
    http://127.0.0.1:*|http://localhost:*|http://10.0.2.2:*) ;;
    *) echo "local.properties points to $url, not to the local stack. Fix it (README, \"Conectar con Supabase\") and try again." >&2; exit 1 ;;
  esac
  ./gradlew :app:assembleDebug -q
fi
[ -f "$APK" ] || { echo "No debug APK: run without --no-build" >&2; exit 1; }
curl -sf -m 5 -o /dev/null http://127.0.0.1:54321/auth/v1/health || { echo "The local Supabase stack is not running (supabase start, then Sobre-IO-DB/tools/demo-seed.sh)." >&2; exit 1; }

# --- Helpers ---------------------------------------------------------------------------------------------------------
UI=$(mktemp -t sobreio-ui).py; trap 'rm -f "$UI"' EXIT
cat > "$UI" <<'PY'
import re, subprocess, sys, xml.etree.ElementTree as ET
# ui.py find REGEX [lowest]  -> "x y" of the first node whose text or description matches (the last one with "last")
out = subprocess.run(['adb', '-s', sys.argv[1], 'exec-out', 'sh', '-c', 'uiautomator dump /sdcard/u.xml >/dev/null 2>&1; cat /sdcard/u.xml'],
                     capture_output=True, text=True).stdout
try:
    root = ET.fromstring(out[:out.index('</hierarchy>') + 12])
except ValueError:
    sys.exit(2)
rx = re.compile(sys.argv[2]); hits = []
for n in root.iter('node'):
    if rx.search(n.get('text') or '') or rx.search(n.get('content-desc') or ''):
        x1, y1, x2, y2 = map(int, re.findall(r'\d+', n.get('bounds')))
        hits.append(((x1 + x2) // 2, (y1 + y2) // 2))
if not hits:
    sys.exit(1)
print(*(hits[-1] if len(sys.argv) > 3 and sys.argv[3] == 'last' else hits[0]))
PY

S=""   # serial of the running emulator
a() { adb -s "$S" "$@"; }
find_node() { python3 "$UI" "$S" "$@"; }
tap_text() { # regex [last]: waits up to ~24 s for the node, then taps it
  local xy
  for _ in 1 2 3 4 5 6 7 8 9 10 11 12; do
    if xy=$(find_node "$@"); then a shell input tap $xy; return 0; fi
    sleep 2
  done
  echo "  not found on screen: $1" >&2; return 1
}
wait_text() { for _ in 1 2 3 4 5 6 7 8; do find_node "$1" >/dev/null && return 0; sleep 2; done; return 1; }
SLOW=1   # the tablet emulator is slower: every wait is multiplied
settle() { sleep $(( ${1:-2} * SLOW )); }
shot() { # name
  settle 3
  mkdir -p "$OUT/$LG"
  a exec-out screencap -p > "$OUT/$LG/$DEVICE-$MODE-$1.png"
  echo "  $LG/$DEVICE-$MODE-$1.png"
}

boot() { # avd
  local e # reuse this AVD when it is already running (a run stopped halfway); never another emulator
  for e in $(adb devices | awk '/^emulator-/ && $2=="device" {print $1}'); do
    [ "$(adb -s "$e" emu avd name 2>/dev/null | head -1 | tr -d '\r')" = "$1" ] && { S=$e; echo "Reusing $1 ($e)"; return 0; }
  done
  pkill -f "emulator.*@?$1( |$)" 2>/dev/null || true
  make_avd "$1" "$([ "$1" = sobreio-shots-tablet ] && echo '2560 1600 320 landscape' || echo '1080 2400 420 portrait')"
  echo "Starting $1 (its data is wiped)"
  nohup emulator -avd "$1" -wipe-data -no-snapshot -no-boot-anim -no-audio >/tmp/"$1".log 2>&1 &
  for _ in $(seq 1 60); do
    S=$(adb devices | awk '/^emulator-/ && $2=="device" {print $1; exit}')
    [ -n "$S" ] && [ "$(a shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && return 0
    sleep 5
  done
  echo "The emulator did not boot" >&2; exit 1
}

clean_status_bar() { # a fixed clock, full battery and wifi, no notification icons
  a shell settings put global sysui_demo_allowed 1
  local c
  for c in "enter" "clock -e hhmm 0941" "battery -e level 100 -e plugged false" \
           "network -e wifi show -e level 4 -e fully true" "network -e mobile hide" "notifications -e visible false"; do
    a shell am broadcast -a com.android.systemui.demo -e command $c >/dev/null
  done
}

launch() { a shell am force-stop $APP; a shell am start -n $APP/dev.lacruzjs.sobreio.MainActivity >/dev/null; settle 4; }

sign_in() {
  wait_text 'Iniciar sesión|Sign in' || { echo "No sign-in screen" >&2; exit 1; }
  # The soft keyboard hides the second field from uiautomator: move with Tab instead of tapping it
  tap_text 'Correo electrónico|^Email'; settle 2; a shell input text "$DEMO_EMAIL"; settle 1
  a shell input keyevent KEYCODE_TAB; settle 1; a shell input text "$DEMO_PASSWORD"; settle 1
  a shell input keyevent 4; settle 2
  tap_text '^(Iniciar sesión|Sign in)$' last
  wait_text "^$GROUP_NAME\$" || { echo "Sign-in failed: is the demo data seeded?" >&2; exit 1; }
}

open_group() { # from the groups list
  find_node "^$GROUP_NAME\$" >/dev/null && tap_text "^$GROUP_NAME\$" || true
  wait_text 'Libre de verdad hoy|Really free today'
}

tab() { # label regex; if a detail screen closed the app on Back, open it again
  if ! find_node "^($1)\$" last >/dev/null; then launch; open_group || true; fi
  tap_text "^($1)\$" last || true; settle 3
}
back() { [ "$DEVICE" = tablet ] || a shell input keyevent 4; settle 2; }  # on a tablet the detail is a pane: the tabs stay

capture_language() {
  case $LG in
    es) T_ACCOUNTS=Cuentas; T_ENV=Sobres; T_MOV=Movimientos; T_GROUP=Grupo; L_GROUPS='^Grupos$'; L_REVIEW='Revisar'; L_ACC='Cuenta corriente'; L_ENV='Comida'; L_LOCALE=es-ES ;;
    en) T_ACCOUNTS=Accounts; T_ENV=Envelopes; T_MOV=Movements; T_GROUP=Group; L_GROUPS='^Groups$'; L_REVIEW='Review'; L_ACC='Cuenta corriente'; L_ENV='Comida'; L_LOCALE=en-US ;;
  esac
  a shell cmd locale set-app-locales $APP --locales $L_LOCALE >/dev/null
  launch
  for MODE in $MODES; do
    a shell cmd uimode night $([ "$MODE" = dark ] && echo yes || echo no) >/dev/null
    settle 2
    launch
    open_group || true
    echo "$DEVICE · $LG · $MODE"
    # Groups list
    if tap_text "$L_GROUPS" 2>/dev/null; then settle 2; shot groups; open_group || true; fi
    tab "$T_GROUP"; shot group
    a shell input swipe $((W / 2)) $((H * 7 / 10)) $((W / 2)) $((H * 3 / 10)) 400; shot group-scrolled
    a shell input swipe $((W / 2)) $((H * 3 / 10)) $((W / 2)) $((H * 8 / 10)) 400
    if tap_text "$L_REVIEW" 2>/dev/null; then shot review; back; fi
    tab "$T_ACCOUNTS"; shot accounts
    if tap_text "$L_ACC" 2>/dev/null; then shot account-detail; back; fi
    tab "$T_ENV"; shot envelopes
    if tap_text "$L_ENV" 2>/dev/null; then shot envelope-detail; back; fi
    tab "$T_MOV"; shot movements
    tab "$T_GROUP"
  done
}

for DEVICE in $DEVICES; do
  boot sobreio-shots-$DEVICE
  a shell input keyevent KEYCODE_WAKEUP; a shell wm dismiss-keyguard >/dev/null 2>&1 || true
  clean_status_bar
  a reverse tcp:54321 tcp:54321 >/dev/null
  a install -r "$APK" >/dev/null
  [ "$DEVICE" = tablet ] && SLOW=2 || SLOW=1
  size=$(a shell wm size | awk '{print $3}'); W=${size%x*}; H=${size#*x}
  echo "$DEVICE: $size"
  a shell cmd locale set-app-locales $APP --locales es-ES >/dev/null 2>&1 || true
  launch
  sign_in
  for LG in $LANGS; do capture_language; done
  a emu kill >/dev/null 2>&1 || true
  sleep 3
done
echo "Done: $OUT. Copy each <lang> folder to Sobre-IO-WEB/src/assets/screens/<lang>/"
