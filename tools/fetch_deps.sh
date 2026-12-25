#!/bin/bash
# Fills libs/ with the exact third-party jars listed in tools/deps.lock. Nothing here is ever committed to a source branch.
# Modrinth files are looked up by content hash, so a different build can never slip in. Stalker (the repo owner's own mod)
# comes from the orphan branch ci-deps of this repository. Set MODS_DIR to copy from a local folder instead.
# A jar that Modrinth does not host is taken from the official link in URL_RAGDOLLIFIED / URL_ZARITH when the owner has set
# one (still checked against the lock), otherwise replaced by a signature-only stub: enough to compile and boot, no behaviour.
set -euo pipefail; cd "$(dirname "$0")/.."; mkdir -p libs
UA="paintedprophunt-build/1.0"
# Official CurseForge CDN files, always checked against tools/deps.lock.
URL_RAGDOLLIFIED="${URL_RAGDOLLIFIED:-https://edge.forgecdn.net/files/9437/499/ragdollified-neoforge-1.21.1-1.2.2.jar}"
URL_ZARITH="${URL_ZARITH:-https://edge.forgecdn.net/files/10047/901/zarith-neoforge-1.21.1-0.4.0.jar}"
while read -r name sha256 sha512 src; do
  [[ -z "$name" || "$name" == \#* ]] && continue
  if [ -f "libs/$name" ] && echo "$sha256  libs/$name" | sha256sum -c --quiet 2>/dev/null; then echo "cached  $name"; continue; fi
  if [ -n "${MODS_DIR:-}" ]; then cp "$MODS_DIR/$name" "libs/$name.part"
  elif [ "$src" = branch ]; then
    git fetch -q --depth=1 origin ci-deps
    git show "FETCH_HEAD:$name" > "libs/$name.part"
  else
    key=${name%%-*}; var="URL_${key^^}"; rm -f "libs/$key-STUB.jar"
    url=$(curl -fsS --retry 4 -A "$UA" "https://api.modrinth.com/v2/version_file/$sha512?algorithm=sha512" 2>/dev/null \
      | python3 -I -c 'import json,sys; want=sys.argv[1]; print(next(f["url"] for f in json.load(sys.stdin)["files"] if f["hashes"]["sha512"]==want))' "$sha512" 2>/dev/null) || url=${!var:-}
    if [ -z "$url" ]; then
      echo "::warning::$name is not on Modrinth: using a signature-only stub (no physics behaviour)"
      python3 -I tools/make_stubs.py jar "tools/stubs/$key.sig" "libs/$key-STUB.jar"; continue
    fi
    curl -fsSL --retry 4 -A "$UA" -o "libs/$name.part" "$url"
  fi
  echo "$sha256  libs/$name.part" | sha256sum -c --quiet
  mv "libs/$name.part" "libs/$name"; echo "fetched $name ($src)"
done < tools/deps.lock
