#!/bin/bash
# Runs every *Test class in src/test/java (pure core logic, plain main() methods that throw on failure). Fast, no game.
source "$(dirname "$0")/env.sh"; cd "$ROOT"; set -e
rm -rf out/test; mkdir -p out/test
javac -nowarn -proc:none --release 21 -d out/test -cp "out/classes:$(cat $MC/compile.cp)" $(find src/test/java -name '*.java')
for f in $(cd src/test/java && find . -name '*Test.java' | sort); do c=$(echo ${f#./} | sed 's/\.java$//;s#/#.#g'); java -cp "out/test:out/classes:src/main/resources:$(cat $MC/compile.cp)" $c || { echo "FAIL $c"; exit 1; }; echo "PASS $c"; done
