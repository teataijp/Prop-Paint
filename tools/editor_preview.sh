#!/bin/bash
# Draws the paint editor with the shipped code in a ray traced room, without a client. Usage: tools/editor_preview.sh [folder] [name prefix]   Needs tools/build.sh first. ASSETS: another folder with fonts and sheets.
source "$(dirname "$0")/env.sh"; cd "$ROOT"; set -e
mkdir -p out/editor-preview-classes
javac -nowarn -proc:none --release 21 -d out/editor-preview-classes -cp "out/classes:$(cat $MC/compile.cp)" src/test/java/com/paintedprophunt/editor/client/*.java 2>&1 | grep -v '^Note\|warning\|sun.misc\|\^' || true
java ${ASSETS:+-Dassets=$ASSETS} -cp "out/editor-preview-classes:out/classes:src/main/resources:$(cat $MC/compile.cp)" com.paintedprophunt.editor.client.EditorPreviews "$@"
