#!/bin/bash
# Fetches the newest results of the client jobs side by side: out-ci/<lobby|tasks|items|fight|quick|server>/. Pass names to limit it.
cd "$(dirname "$0")/.."
for n in ${@:-lobby tasks items fight quick server}; do
  git fetch -q --depth=1 -f origin "ci-$n:refs/ci/$n" 2>/dev/null || continue
  rm -rf "out-ci/$n"; mkdir -p "out-ci/$n"; git archive "refs/ci/$n" | tar -x -C "out-ci/$n"
  echo "== $n: $(git log -1 --format='%s (%cr)' "refs/ci/$n"), $(find "out-ci/$n" -name '*.jpg' | wc -l) pictures"; grep -E 'STEP (FAIL|SKIP)|DECK|RECOVERY|SUITE|INTEGRATED' "out-ci/$n/SUMMARY.txt"
done
