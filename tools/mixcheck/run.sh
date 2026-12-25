#!/bin/bash
# Applies our mixins to the real classes offline and verifies them. run.sh <config[,config]> <target class...>   Run tools/build.sh first. EXTRA adds class path.
source "$(dirname "$0")/../env.sh"; O=$ROOT/out/mixcheck; mkdir -p "$O"
javac -nowarn -proc:none --release 21 -d "$O" -cp "$(cat $MC/compile.cp)" "$ROOT"/tools/mixcheck/*.java || exit 1
cp -r "$ROOT/tools/mixcheck/META-INF" "$O/"; cd "$O"; java -cp "$O:$ROOT/out/classes:$ROOT/src/main/resources:$(cat $MC/compile.cp):$EXTRA" MixCheck "$@"
