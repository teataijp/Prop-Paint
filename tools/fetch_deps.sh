#!/bin/bash
# Fills libs/ with the exact third-party jars listed in tools/deps.lock. Nothing here is ever committed to a source branch.
# Usage: fetch_deps.sh [lock file] [target folder]      e.g. fetch_deps.sh tools/test-mods.lock test-mods
# Modrinth files are looked up by content hash and every file is verified, so a different build can never slip in.
# Set MODS_DIR to copy from a local folder instead. A jar that Modrinth does not host is taken from the official link in
# URL_RAGDOLLIFIED / URL_ZARITH, otherwise replaced by a signature-only stub: enough to compile and boot, no behaviour.
set -euo pipefail; cd "$(dirname "$0")/.."; LOCK=${1:-tools/deps.lock}; DIR=${2:-libs}; mkdir -p "$DIR"
UA="paintedprophunt-build/1.0"
URL_RAGDOLLIFIED="${URL_RAGDOLLIFIED:-https://edge.forgecdn.net/files/9437/499/ragdollified-neoforge-1.21.1-1.2.2.jar}"
URL_ZARITH="${URL_ZARITH:-https://edge.forgecdn.net/files/10047/901/zarith-neoforge-1.21.1-0.4.0.jar}"
ok() { echo "$sha512  $1" | sha512sum -c --quiet 2>/dev/null; }
while read -r name sha256 sha512 src; do
  [[ -z "$name" || "$name" == \#* ]] && continue
  if [ -f "$DIR/$name" ] && ok "$DIR/$name"; then echo "cached  $name"; continue; fi
  if [ -n "${MODS_DIR:-}" ]; then cp "$MODS_DIR/$name" "$DIR/$name.part"
  else
    key=${name%%-*}; var="URL_${key^^}"; rm -f "${DIR:?}/${key:?}-STUB.jar"
    url=$(curl -fsS --retry 4 -A "$UA" "https://api.modrinth.com/v2/version_file/$sha512?algorithm=sha512" 2>/dev/null \
      | python3 -I -c 'import json,sys; want=sys.argv[1]; print(next(f["url"] for f in json.load(sys.stdin)["files"] if f["hashes"]["sha512"]==want))' "$sha512" 2>/dev/null) || url=${!var:-}
    if [ -z "$url" ]; then
      [ -f "tools/stubs/$key.sig" ] || { echo "$name cannot be downloaded"; exit 1; }
      echo "::warning::$name is not on Modrinth: using a signature-only stub (no physics behaviour)"
      python3 -I tools/make_stubs.py jar "tools/stubs/$key.sig" "$DIR/$key-STUB.jar"; continue
    fi
    curl -fsSL --retry 4 -A "$UA" -o "$DIR/$name.part" "$url"
  fi
  ok "$DIR/$name.part" || { echo "$name does not match its hash"; exit 1; }
  [ "$sha256" = - ] || echo "$sha256  $DIR/$name.part" | sha256sum -c --quiet
  mv "$DIR/$name.part" "$DIR/$name"; echo "fetched $name"
done < "$LOCK"
