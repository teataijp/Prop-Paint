#!/bin/bash
# Real dedicated server plus two real clients (software OpenGL under Xvfb), driven by the Tour fixture.
# Needs: ./gradlew assemble devJar launchScripts, a filled libs/, xvfb, Mesa llvmpipe, ImageMagick.
# Usage: tools/client_run.sh [tour/lobby|tour/tasks|tour/items|tour/fight|tour/quick] [max-minutes]      Output: out-ci/
# tour/items runs behind tools/relay.py, which can add latency; tour/fight uses render distance 12; tour/lobby ends in singleplayer.
#        tools/client_run.sh server:<fixture prefixes> [max-minutes]   bots only, no clients; "server:restart" does both boots
set -uo pipefail; cd "$(dirname "$0")/.."; ROOT=$PWD
TOUR=${1:-tour/quick}; MAX=$((${2:-18} * 60)); W=${WIDTH:-1280}; H=${HEIGHT:-720}
RD=${RD:-10}; [ "$TOUR" = tour/fight ] && RD=12
R=$ROOT/build/clientrun; OUT=$ROOT/out-ci; rm -rf "$R" "$OUT"; mkdir -p "$OUT"
PIDS=(); cleanup() { for p in "${PIDS[@]}"; do kill "$p" 2>/dev/null; done; sleep 2; for p in "${PIDS[@]}"; do kill -9 "$p" 2>/dev/null; done; }; trap cleanup EXIT

prepare() { mkdir -p "$1/mods" "$1/config"; cp "$ROOT"/libs/*.jar "$ROOT"/build/libs/paintedprophunt-neoforge-*.jar "$1/mods/" || exit 1; printf 'earlyWindowControl = false\n' > "$1/config/fml.toml"; }

voice() { mkdir -p "$1/config/voicechat"; printf 'onboarding_finished=true\nmuted=true\n' > "$1/config/voicechat/voicechat-client.properties"; }

SERVER_ONLY=; case "$TOUR" in server:*) SERVER_ONLY=1; TOUR=${TOUR#server:};; esac
prepare "$R/server"
cd "$R/server"; echo eula=true > eula.txt; mkdir -p config/voicechat; echo "port=24454" > config/voicechat/voicechat-server.properties
printf 'online-mode=false\nuse-native-transport=false\nlevel-type=paintedprophunt\\:asterion\nserver-port=25565\nmax-tick-time=-1\nview-distance=%s\nsimulation-distance=8\nmax-players=20\nspawn-protection=0\nenforce-secure-profile=false\n' "$RD" > server.properties
if [ -n "$SERVER_ONLY" ]; then
  FILTERS=("$TOUR"); [ "$TOUR" = restart ] && FILTERS=(restart/a restart/b); BAD=
  for f in "${FILTERS[@]}"; do
    L="$OUT/server-${f//[^a-z0-9]/_}.log"
    tail -f /dev/null | GAME_JVM="-Xmx3g -Dpaintedprophunt.dev=true -Dpaintedprophunt.test=$f" timeout -k 10 "$MAX" "$ROOT/build/launch/server.sh" --nogui > "$L" 2>&1 & SRV=$!
    wait $SRV; grep -h '\[PPTEST\]' "$L" | sed 's/.*\[PPTEST\]/[PPTEST]/' | tee -a "$OUT/SUMMARY.txt"; grep -q 'PPTEST\] SUITE PASS' "$L" || BAD=1
  done
  cp -r crash-reports "$OUT/" 2>/dev/null; pkill -P $$ tail 2>/dev/null; trap - EXIT; [ -z "$BAD" ]; exit
fi
PORT=25565; RELAY=
if [ "$TOUR" = tour/items ]; then
  echo 0 > "$R/delay"; python3 -I "$ROOT/tools/relay.py" 25566 25565 "$R/delay" > "$OUT/relay.log" 2>&1 & PIDS+=($!); PORT=25566; RELAY="-Dpaintedprophunt.delayFile=$R/delay"
fi
tail -f /dev/null | GAME_JVM="-Xmx1300m $RELAY -Dpaintedprophunt.dev=true -Dpaintedprophunt.test=$TOUR" "$ROOT/build/launch/server.sh" --nogui > "$OUT/server.log" 2>&1 &
SRV=$!; PIDS+=($SRV); T0=$SECONDS
until grep -qE 'Done \([0-9.,]+s\)!' "$OUT/server.log"; do
  if ! kill -0 $SRV 2>/dev/null || [ $((SECONDS - T0)) -gt 240 ]; then echo "SERVER DID NOT START"; tail -60 "$OUT/server.log"; exit 1; fi; sleep 1; done
echo "server up after $((SECONDS - T0)) s"

# Sound really plays: into nothing, or for tour/sound what Camera hears is recorded (Camera.ogg).
DRIVER=null
if [ "$TOUR" = tour/sound ] && command -v pulseaudio > /dev/null; then
  pulseaudio -n --daemonize=yes --exit-idle-time=-1 -L module-native-protocol-unix -L "module-null-sink sink_name=Camera rate=44100" 2> "$OUT/pulse.log" && sleep 1 && DRIVER=pulse
  [ $DRIVER = pulse ] && for n in Camera; do parec -d $n.monitor --rate=44100 --channels=2 --format=s16le > "$R/$n.pcm" 2>> "$OUT/pulse.log" & PIDS+=($!); done
fi
client() { # name display
  prepare "$R/$1"; voice "$R/$1"; cd "$R/$1"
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
realmsNotifications:false
O
  Xvfb ":$2" -screen 0 "${W}x${H}x24" +extension GLX +render -noreset > /dev/null 2>&1 & PIDS+=($!); sleep 2
  DISPLAY=":$2" LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=llvmpipe ALSOFT_DRIVERS=$([ "$1" = Camera ] && echo $DRIVER || echo null) GAME_JVM="-Xmx1500m -Dpaintedprophunt.dev=true -Dpaintedprophunt.skipGuide=true ${SOLO:-}" \
    "$ROOT/build/launch/client.sh" --username "$1" --width "$W" --height "$H" "${@:3}" > "$OUT/client-$1.log" 2>&1 &
  eval "PID_$1=$!"; PIDS+=($!)
}
client Actor 91 --quickPlayMultiplayer "127.0.0.1:$PORT"; client Camera 92 --quickPlayMultiplayer "127.0.0.1:$PORT"; cd "$ROOT"

while kill -0 $SRV 2>/dev/null; do
  if [ $((SECONDS - T0)) -gt $MAX ]; then echo "TIME LIMIT"; TIMED_OUT=1; break; fi
  if ! kill -0 $PID_Actor 2>/dev/null && ! kill -0 $PID_Camera 2>/dev/null; then for i in $(seq 30); do kill -0 $SRV 2>/dev/null || break; sleep 1; done; break; fi
  if ! grep -q 'STEP ' "$OUT/server.log" && grep -hE 'Client disconnected with reason|Mod loading has failed|Preparing crash report' "$OUT"/client-*.log; then echo "CLIENT FAILED TO JOIN"; sleep 5; TIMED_OUT=1; break; fi
  sleep 2
done
free -m | tee "$OUT/memory.txt"
# Integrated server: open a copy of the station world in singleplayer (T01). The dev jar takes one screenshot and quits.
if [ "$TOUR" = tour/lobby ] && [ -z "${TIMED_OUT:-}" ] && [ $((SECONDS - T0)) -lt $((MAX - 150)) ]; then
  cleanup; PIDS=(); mkdir -p "$R/Solo/saves"; cp -r "$R/server/world" "$R/Solo/saves/station"; rm -f "$R/Solo/saves/station/session.lock"
  SOLO=-Dpaintedprophunt.solo=true client Solo 93 --quickPlaySingleplayer station; cd "$ROOT"
  for i in $(seq 140); do kill -0 $PID_Solo 2>/dev/null || break; sleep 1; done
  [ -f "$R/Solo/screenshots/integrated.png" ] && echo "INTEGRATED SERVER OK" | tee "$OUT/solo.txt" || { echo "INTEGRATED SERVER FAILED" | tee "$OUT/solo.txt"; DISPLAY=:93 import -window root "$OUT/screen-Solo.png" 2>/dev/null; }
fi
if [ -n "${TIMED_OUT:-}" ] || ! grep -q 'shot ' "$OUT/server.log"; then # what do the windows show?
  for n in Actor:91 Camera:92; do DISPLAY=:${n#*:} import -window root "$OUT/screen-${n%:*}.png" 2>/dev/null; jcmd "$(pgrep -f -- "--username ${n%:*}" | head -1)" Thread.print > "$OUT/threads-${n%:*}.txt" 2>/dev/null; done
fi
cleanup; trap - EXIT

for n in Actor Camera Solo; do
  [ -d "$R/$n" ] || continue
  mkdir -p "$OUT/$n"; for f in "$R/$n"/screenshots/*.png; do [ -f "$f" ] && convert "$f" -quality 88 "$OUT/$n/$(basename "${f%.png}").jpg"; done
  cp -r "$R/$n/crash-reports" "$OUT/$n/" 2>/dev/null; cp "$R/$n"/hs_err* "$OUT/$n/" 2>/dev/null
done
for n in Actor Camera; do [ -s "$R/$n.pcm" ] && ffmpeg -v error -y -f s16le -ar 44100 -ac 2 -i "$R/$n.pcm" -q:a 5 "$OUT/$n.ogg"; done
cp -r "$R/server/crash-reports" "$OUT/server-crash-reports" 2>/dev/null
FILTER='yggdrasil|Yggdrasil|api.minecraft|MinecraftClientException|UnknownHost|authlib|Realms|No key layers|narrator|flite|Microphone|TargetDataLine'
{ echo "commit ${GITHUB_SHA:-local}  tour $TOUR  $(date -u +%FT%TZ)"
  ls libs | sed 's/^/mod /'
  grep -hE '\[PPTEST\]|\[body\]' "$OUT/server.log" | sed -E 's/.*\[(PPTEST|body)\]/[\1]/'
  cat "$OUT/solo.txt" 2>/dev/null
  for l in server client-Actor client-Camera client-Solo; do [ -f "$OUT/$l.log" ] || continue; echo "--- errors in $l"; grep -nE '/(ERROR|FATAL)\]|Exception|OpenGL debug message' "$OUT/$l.log" | grep -vE "$FILTER" | cut -c1-300 | sort -u -k2 | sort -n | head -40; done
} > "$OUT/SUMMARY.txt"
cat "$OUT/SUMMARY.txt"
grep -q 'PPTEST\] SUITE PASS' "$OUT/server.log" && ! grep -q FAILED "$OUT/solo.txt" 2>/dev/null
