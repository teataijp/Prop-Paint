#!/bin/bash
# Boots a real dedicated NeoForge server with all required mods, our jar and the dev fixtures, in a fresh world.
# Usage: tools/server.sh [test-filter] [max-seconds]   Extra JVM flags via SRV_OPTS. KEEP=1 keeps the existing world.
# The dev mod runs the selected fixtures and stops the server. Full log: run/out.log
source "$(dirname "$0")/env.sh"; cd "$ROOT"
# Two slots machine-wide; waits for a free one.
SLOT=; while [ -z "$SLOT" ]; do for i in 1 2; do exec 8>/tmp/pph-server$i.lock; if flock -n 8; then SLOT=$i; break; fi; done; [ -n "$SLOT" ] || sleep 2; done
mkdir -p run/mods; rm -f run/mods/*; [ -n "$KEEP" ] || rm -rf run/world
cp ${MODS:-$MC/mods}/*.jar run/mods/; cp out/paintedprophunt-1.1.0.jar out/paintedprophunt-dev.jar run/mods/
echo eula=true > run/eula.txt
printf 'online-mode=false\nuse-native-transport=false\nlevel-type=%s\nserver-port=25599\nmax-tick-time=-1\nview-distance=8\nsimulation-distance=8\nmax-players=20\nspawn-protection=0\n' "${LEVEL:-minecraft\\:flat}" > run/server.properties
sed -i "s/25599/2559$SLOT/" run/server.properties
cd run
tail -f /dev/null | timeout -k 5 "${2:-150}" java -Xmx1700m -Dpaintedprophunt.dev=true -Dpaintedprophunt.test="${1:-all}" $SRV_OPTS @$MC/server.args --nogui > out.log 2>&1 &
PID=$!; wait $PID; code=$?
grep -E '\[PPTEST\]' out.log | sed 's/.*\[PPTEST\]/[PPTEST]/'
grep -nE 'ERROR|FATAL|Exception|Caused by' out.log | grep -vE 'yggdrasil|Yggdrasil|No key layers|api.minecraft|update info|Tunnel failed|MinecraftClientException|UnknownHost' | cut -c1-260 | head -${ERRS:-25}
grep -qE 'PPTEST\] SUITE (PASS|SKIP)' out.log
