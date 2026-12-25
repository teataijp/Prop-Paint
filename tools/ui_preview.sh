#!/bin/bash
# Draws every screen and HUD state with the shipped code, without a client. Usage: tools/ui_preview.sh [folder] [name prefix]   Needs tools/build.sh first.
source "$(dirname "$0")/env.sh"; cd "$ROOT"; set -e
mkdir -p out/preview-classes
javac -nowarn -proc:none --release 21 -d out/preview-classes -cp "out/classes:$(cat $MC/compile.cp)" src/test/java/com/paintedprophunt/ui/client/{Headless,Scene,Previews}.java 2>&1 | grep -v '^Note\|warning\|sun.misc\|\^' || true
java -cp "out/preview-classes:out/classes:src/main/resources:$(cat $MC/compile.cp)" com.paintedprophunt.ui.client.Previews "$@"
