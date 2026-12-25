#!/bin/bash
# Stops a real server in awkward moments, N rounds of all, and fails when a stop does not finish within 30 s. Usage: tools/stop_test.sh [rounds] [moments...]
cd "$(dirname "$0")/.."; N=${1:-2}; shift; M=${*:-revived prepare discard desk match}; bad=0
for ((i = 1; i <= N; i++)); do for m in $M; do
  rm -f run/out.log; tools/server.sh stop/$m 150 > out/stop.txt 2>&1 & w=$!; state=ok; seen=
  while kill -0 $w 2>/dev/null; do
    if grep -q "\[minecraft/MinecraftServer\]: Stopping server" run/out.log 2>/dev/null && grep -q "stop/$m" run/out.log; then seen=${seen:-$(date +%s)}
      if [ $(($(date +%s) - seen)) -gt 30 ]; then state=HANGS; for p in $(pgrep -x java); do [ "$(readlink /proc/$p/cwd)" = "$PWD/run" ] && { jstack $p > out/hang-$m.txt 2>/dev/null; kill -9 $p; }; done; break; fi
    fi; sleep 1
  done; wait $w 2>/dev/null
  grep -q "PASS stop/$m" run/out.log || state="$state, fixture did not pass"; grep -q "All dimensions are saved" run/out.log || state="$state, worlds not saved"
  [ "$state" = ok ] || bad=1; echo "$i $m: $state, $((${seen:+$(date +%s) - $seen})) s"
done; done; exit $bad
