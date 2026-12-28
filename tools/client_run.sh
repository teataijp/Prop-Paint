#!/bin/bash
# Real dedicated server plus two or three real clients (software OpenGL under Xvfb), driven by the Tour fixtures.
# Needs: ./gradlew assemble launchScripts, a filled libs/, xvfb, Mesa llvmpipe, ImageMagick.
# Usage: tools/client_run.sh <tour/NAME>[+sodium] [max-minutes]        Output: out-ci/
#        tools/client_run.sh server:<fixture prefixes> [max-minutes]   bots only, no clients; "server:restart" does both boots
# +shaders adds a shader pack (tools/test-shaders.lock) to what +sodium does. The server can start and kill clients, see ctl in TourReconnect.
# +sodium installs the jars of test-mods/ (Sodium and Iris, tools/test-mods.lock) on the clients. tour/solo has one client and no server.
# tour/spectate has three clients. Environment: CLIENTS, WIDTH, HEIGHT, RD (render distance), LATENCY (ms each way, through tools/relay.py).
set -uo pipefail; cd "$(dirname "$0")/.." || exit 1; ROOT=$PWD
WANT=${1:-tour/smoke}; MAX=$((${2:-18} * 60)); TOUR=${WANT%+*}; FLAVOUR=; [ "$TOUR" = "$WANT" ] || FLAVOUR=${WANT##*+}
W=${WIDTH:-1280}; H=${HEIGHT:-720}; RD=${RD:-8}; NAMES=(Actor Camera Third); CLIENTS=${CLIENTS:-2}
case "$TOUR" in tour/spectate|tour/museum-play) CLIENTS=3;; tour/solo) CLIENTS=1;; tour/reconnect) HEAP=1300m;; esac
R=$ROOT/build/clientrun; OUT=$ROOT/out-ci; rm -rf ./build/clientrun ./out-ci; mkdir -p "$R" "$OUT"
PIDS=(); cleanup() { for p in "${PIDS[@]}"; do kill "$p" 2>/dev/null; done; sleep 2; for p in "${PIDS[@]}"; do kill -9 "$p" 2>/dev/null; done; }; trap cleanup EXIT

prepare() { mkdir -p "$1/mods" "$1/config"; cp "$ROOT"/libs/*.jar "$ROOT"/build/libs/paintedprophunt-neoforge-*.jar "$1/mods/" || exit 1; printf 'earlyWindowControl = false\n' > "$1/config/fml.toml"; }
JAR=$(ls "$ROOT"/build/libs/paintedprophunt-neoforge-*.jar | grep -v -- -dev | head -1)
PRESET=minecraft:flat; unzip -Z1 "$JAR" | grep '^data/paintedprophunt/worldgen/world_preset/painted_prop_hunt.json$' > /dev/null && PRESET=paintedprophunt:painted_prop_hunt

SERVER_ONLY=; case "$TOUR" in server:*) SERVER_ONLY=1; TOUR=${TOUR#server:};; esac
LOGS=(server); SRV=; T0=$SECONDS; MAIN=$OUT/server.log
if [ "$TOUR" != tour/solo ]; then
  prepare "$R/server"; cd "$R/server" || exit 1; echo eula=true > eula.txt
  printf 'online-mode=false\nuse-native-transport=false\nlevel-type=%s\nserver-port=25565\nmax-tick-time=-1\nview-distance=%s\nsimulation-distance=8\nmax-players=40\nspawn-protection=0\nenforce-secure-profile=false\n' "${PRESET/:/\\:}" "$RD" > server.properties
fi
if [ -n "$SERVER_ONLY" ]; then
  FILTERS=("$TOUR"); [ "$TOUR" = restart ] && FILTERS=(restart/a restart/b); BAD=
  for f in "${FILTERS[@]}"; do
    L="$OUT/server-${f//[^a-z0-9]/_}.log"
    tail -f /dev/null | GAME_JVM="-Xmx3g -Dpaintedprophunt.dev=true -Dpaintedprophunt.test=$f" timeout -k 10 "$MAX" "$ROOT/build/launch/server.sh" --nogui > "$L" 2>&1 & SRV=$!
    wait $SRV; grep -h '\[PPTEST\]' "$L" | sed 's/.*\[PPTEST\]/[PPTEST]/' | tee -a "$OUT/SUMMARY.txt"; grep -qE 'PPTEST\] SUITE (PASS|SKIP)' "$L" || BAD=1
  done
  cp -r crash-reports "$OUT/" 2>/dev/null; pkill -P $$ tail 2>/dev/null; trap - EXIT; [ -z "$BAD" ]; exit
fi
PORT=25565
if [ -n "${LATENCY:-}" ]; then echo "$LATENCY" > "$R/delay"; python3 -I "$ROOT/tools/relay.py" 25566 25565 "$R/delay" > "$OUT/relay.log" 2>&1 & PIDS+=($!); PORT=25566; fi
if [ "$TOUR" != tour/solo ]; then
  tail -f /dev/null | GAME_JVM="-Xmx1300m -Dpaintedprophunt.dev=true -Dpaintedprophunt.test=$TOUR -Dpaintedprophunt.clients=$CLIENTS -Dpaintedprophunt.control=$R -Dpaintedprophunt.flavour=$FLAVOUR" "$ROOT/build/launch/server.sh" --nogui > "$OUT/server.log" 2>&1 &
  SRV=$!; PIDS+=($SRV)
  until grep -qE 'Done \([0-9.,]+s\)!' "$OUT/server.log"; do
    if ! kill -0 $SRV 2>/dev/null || [ $((SECONDS - T0)) -gt 240 ]; then echo "SERVER DID NOT START" | tee "$OUT/SUMMARY.txt"; tail -60 "$OUT/server.log"; exit 1; fi; sleep 1; done
  echo "server up after $((SECONDS - T0)) s, level type $PRESET"
else MAIN=$OUT/client-Actor.log; fi

# Sound really plays: into nothing, or for tour/hud (taunts) what Camera hears is recorded (Camera.ogg).
DRIVER=null
if [ "$TOUR" = tour/hud ] && command -v pulseaudio > /dev/null; then
  pulseaudio -n --daemonize=yes --exit-idle-time=-1 -L module-native-protocol-unix -L "module-null-sink sink_name=Camera rate=44100" 2> "$OUT/pulse.log" && sleep 1 && DRIVER=pulse
  [ $DRIVER = pulse ] && { parec -d Camera.monitor --rate=44100 --channels=2 --format=s16le > "$R/Camera.pcm" 2>> "$OUT/pulse.log" & PIDS+=($!); }
fi
declare -A PID
client() { # label display [game arguments]; the label is the player name plus a number for a second process of the same player
  prepare "$R/$1"; if [ -n "$FLAVOUR" ]; then cp "$ROOT"/test-mods/*.jar "$R/$1/mods/" || exit 1; fi; cd "$R/$1" || exit 1
  if [ "$FLAVOUR" = shaders ]; then mkdir -p shaderpacks; cp "$ROOT"/test-shaders/*.zip shaderpacks/ || exit 1; printf 'enableShaders=true\nshaderPack=%s\n' "$(basename "$(ls shaderpacks/*.zip)")" > config/iris.properties; fi
  cat > options.txt <<O
onboardAccessibility:false
skipMultiplayerWarning:true
joinedFirstServer:true
tutorialStep:none
pauseOnLostFocus:false
narrator:0
renderDistance:$RD
simulationDistance:5
maxFps:60
enableVsync:false
guiScale:2
fov:0.0
bobView:true
glDebugVerbosity:2
soundCategory_master:1.0
soundCategory_music:0.0
realmsNotifications:false
O
  Xvfb ":$2" -screen 0 2560x1440x24 +extension GLX +render -noreset > /dev/null 2>&1 & PIDS+=($!); sleep 2
  DISPLAY=":$2" LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=llvmpipe ALSOFT_DRIVERS=$([ "${1%%[0-9]*}" = Camera ] && echo $DRIVER || echo null) GAME_JVM="-Xmx${HEAP:-1500m} -Dpaintedprophunt.dev=true -Dorg.lwjgl.system.SharedLibraryExtractPath=$R/lwjgl-$1 ${SOLO:-} ${WAIT:-}" \
    "$ROOT/build/launch/client.sh" --username "${1%%[0-9]*}" --width "$W" --height "$H" "${@:3}" > "$OUT/client-$1.log" 2>&1 &
  PID[$1]=$!; PIDS+=($!); LOGS+=("client-$1"); cd "$ROOT" || exit 1
}
if [ "$TOUR" = tour/solo ]; then HEAP=2500m; SOLO="-Dpaintedprophunt.solo=true -Dpaintedprophunt.test=tour/solo"; client Actor 91
else [ "$CLIENTS" -gt 2 ] && HEAP=1300m; for ((i = 0; i < CLIENTS; i++)); do client "${NAMES[i]}" $((91 + i)) --quickPlayMultiplayer "127.0.0.1:$PORT"; done; fi

clients_alive() { for p in "${PID[@]}"; do kill -0 "$p" 2>/dev/null && return 0; done; return 1; }
running() { if [ -n "$SRV" ]; then kill -0 "$SRV" 2>/dev/null; else clients_alive; fi; }
TIMED_OUT=; DONE=0; NEXT=100
control() { # new "[PPCTL] prepare LABEL | kill LABEL | expect LABEL" lines of the server: a waiting client, a hard kill, a client that will leave by itself
  local lines; mapfile -t lines < <(grep -o '\[PPCTL\] .*' "$OUT/server.log")
  while [ $DONE -lt ${#lines[@]} ]; do
    read -r _ what label <<< "${lines[$DONE]}"; DONE=$((DONE + 1)); echo "control: $what $label"
    case $what in
      prepare) HEAP=1300m WAIT="-Dpaintedprophunt.wait=$R/$label -Dpaintedprophunt.address=127.0.0.1:$PORT" client "$label" $NEXT; NEXT=$((NEXT + 1));;
      kill) kill -9 "${PID[$label]}"; unset "PID[$label]";;
      expect) unset "PID[$label]";;
    esac
  done
}
while running; do
  [ -z "$SRV" ] || control
  if [ $((SECONDS - T0)) -gt $MAX ]; then echo "TIME LIMIT" | tee "$OUT/limit.txt"; TIMED_OUT=1; break; fi
  if ! clients_alive; then for i in $(seq 30); do running || break; sleep 1; done; break; fi
  for n in "${!PID[@]}"; do # a client that died makes the rest of a tour worthless
    if [ -n "$SRV" ] && ! kill -0 "${PID[$n]}" 2>/dev/null && ! grep -q 'TOUR ok=' "$MAIN"; then
      sleep 12; if grep -q 'TOUR ok=' "$MAIN"; then break; fi
      { echo "CLIENT DIED: $n"; grep -m3 -A8 -E 'Description:|OutOfMemoryError|/FATAL\]' "$OUT/client-$n.log" | cut -c1-240; } | tee "$OUT/limit.txt"; TIMED_OUT=1; break
    fi
  done; [ -z "$TIMED_OUT" ] || break
  if ! grep -q 'STEP ' "$MAIN" && grep -hE 'Client disconnected with reason|Mod loading has failed|Preparing crash report' "$OUT"/client-*.log; then echo "CLIENT FAILED TO JOIN" | tee "$OUT/limit.txt"; sleep 5; TIMED_OUT=1; break; fi
  sleep 1
done
free -m | tee "$OUT/memory.txt"
if [ -n "$TIMED_OUT" ] || ! grep -q 'shot ' "$MAIN"; then # what do the windows show?
  for ((i = 0; i < CLIENTS; i++)); do n=${NAMES[i]}; DISPLAY=:$((91 + i)) import -window root "$OUT/screen-$n.png" 2>/dev/null; jcmd "$(pgrep -f -- "--username $n" | head -1)" Thread.print > "$OUT/threads-$n.txt" 2>/dev/null; done
fi
cleanup; trap - EXIT

for d in "$R"/*/screenshots; do n=$(basename "$(dirname "$d")")
  mkdir -p "$OUT/$n"; for f in "$R/$n"/screenshots/*.png; do [ -f "$f" ] && convert "$f" -quality 88 "$OUT/$n/$(basename "${f%.png}").jpg"; done
  cp -r "$R/$n/crash-reports" "$OUT/$n/" 2>/dev/null; cp "$R/$n"/hs_err* "$OUT/$n/" 2>/dev/null
done
[ -s "$R/Camera.pcm" ] && ffmpeg -v error -y -f s16le -ar 44100 -ac 2 -i "$R/Camera.pcm" -q:a 5 "$OUT/Camera.ogg"
cp -r "$R/server/crash-reports" "$OUT/server-crash-reports" 2>/dev/null
FILTER='yggdrasil|Yggdrasil|api.minecraft|MinecraftClientException|UnknownHost|authlib|Realms|No key layers|narrator|flite|Microphone|TargetDataLine|mixin/\]: Error loading class'
{ echo "commit ${GITHUB_SHA:-local}  $WANT  level type $PRESET  $(date -u +%FT%TZ)"
  ls "$R/${NAMES[0]}/mods" | sed 's/^/mod /'; cat "$OUT/limit.txt" 2>/dev/null
  grep -hE '\[PPTEST\]' "$MAIN" | sed -E 's/.*\[PPTEST\]/[PPTEST]/'
  for l in "${LOGS[@]}"; do [ -f "$OUT/$l.log" ] || continue; echo "--- errors in $l"; grep -nE '/(ERROR|FATAL)\]|Exception|OpenGL debug message' "$OUT/$l.log" | grep -vE "$FILTER" | cut -c1-300 | sort -u -k2 | sort -n | head -40; done
} > "$OUT/SUMMARY.txt"
cat "$OUT/SUMMARY.txt"
grep -qE 'PPTEST\] SUITE (PASS|SKIP)' "$MAIN"
