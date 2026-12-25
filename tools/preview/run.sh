#!/bin/bash
# Runs the real client geometry code on the real vanilla models without a window or graphics card. After tools/build.sh.
#   tools/preview/run.sh mixins            applies paintedprophunt.render.mixins.json offline (SODIUM=1: together with Sodium's own)
#   tools/preview/run.sh check             every vanilla block state and model layer: names, ids, canvases, positions
#   tools/preview/run.sh pictures outdir   a few painted forms as PNG
here="$(cd "$(dirname "$0")" && pwd)"; source "$here/../env.sh"; b="$ROOT/out/preview"; rm -rf "$b"; mkdir -p "$b/src" "$b/shim" "$b/cls/META-INF/services"
python3 -I "$here/genshim.py" "$b/src"
for s in IMixinServiceBootstrap:Boot IMixinService:Service IGlobalPropertyService:Props; do echo "MixinCheck\$${s#*:}" > "$b/cls/META-INF/services/org.spongepowered.asm.service.${s%:*}"; done
CP="$ROOT/out/classes:$ROOT/src/main/resources:$(cat $MC/compile.cp)"
[ -n "$SODIUM" ] && { CP="$CP:$MC/x/sodium_mod:$(ls $MC/x/sodium/META-INF/jarjar/*.jar | tr '\n' ':')"; EXTRA="sodium-common.mixins.json sodium-neoforge.mixins.json"; }
javac -nowarn -proc:none --enable-preview --release 21 -d "$b/shim" $(find "$b/src" -name '*.java') 2>&1 | grep -v '^Note'
javac -nowarn -proc:none --enable-preview --source 21 -d "$b/cls" -cp "$b/shim:$CP" "$here"/*.java 2>&1 | grep -vE '^Note|warning|^ .*Unsafe|^ *\^$'
[ "$1" = pictures ] && set -- pictures "$(realpath -m "$2")"; cd "$b"
case "$1" in
  mixins) java --enable-preview -cp "$b/cls:$b/shim:$CP" MixinCheck $EXTRA paintedprophunt.render.mixins.json ;;
  *) java --enable-preview -Xmx2500m $OPTS -Djava.awt.headless=true -cp "$b/cls:$b/shim:$CP" Launch "$@" ;;
esac
