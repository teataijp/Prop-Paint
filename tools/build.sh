#!/bin/bash
# Full compile + production jar. Output: out/paintedprophunt-1.1.0.jar and out/paintedprophunt-dev.jar. Exits non-zero on errors.
source "$(dirname "$0")/env.sh"; cd "$ROOT"; set -e
rm -rf out/classes out/dev; mkdir -p out/classes out/dev
exec 9>/tmp/pph-javac.lock; flock 9
find src/main/java -name '*.java' > out/src.txt
javac -nowarn -proc:none -Xmaxerrs 60 -encoding UTF-8 --release 21 -d out/classes -cp "$(cat $MC/compile.cp)" @out/src.txt 2>&1 | grep -v '^Note:' || true
[ "${PIPESTATUS[0]}" = 0 ]
if find src/dev/java -name '*.java' | grep -q .; then
  find src/dev/java -name '*.java' > out/devsrc.txt
  javac -nowarn -proc:none -Xmaxerrs 60 -encoding UTF-8 --release 21 -d out/dev -cp "out/classes:$(cat $MC/compile.cp)" @out/devsrc.txt 2>&1 | grep -v '^Note:' || true
  [ "${PIPESTATUS[0]}" = 0 ]
fi
flock -u 9
printf 'Manifest-Version: 1.0\n' > out/MANIFEST.MF
mkdir -p out/lang/assets/paintedprophunt/lang
python3 -I -c "
import json,glob,sys
o={}
for f in sorted(glob.glob(sys.argv[1]+'/src/main/lang/*.json')): o.update(json.load(open(f,encoding='utf8')))
json.dump(o,open(sys.argv[1]+'/out/lang/assets/paintedprophunt/lang/en_us.json','w',encoding='utf8'),indent=1,ensure_ascii=False)" "$ROOT"
jar cfm out/paintedprophunt-1.1.0.jar out/MANIFEST.MF -C out/classes . -C src/main/resources . -C out/lang .
jar cf out/paintedprophunt-dev.jar -C out/dev . -C src/dev/resources .
echo "BUILD OK  $(ls -la out/paintedprophunt-1.1.0.jar | awk '{print $5}') bytes"
