#!/bin/bash
# Fetches the newest results of the client jobs side by side into out-ci/<name>/. Names are tours without "tour/": core forms core-sodium
# server-perf ... Without names: everything there is.
cd "$(dirname "$0")/.." || exit 1
[ $# -gt 0 ] || set -- $(git ls-remote --heads origin 'ci-*' | sed 's#.*refs/heads/ci-##')
for n in "$@"; do
  git fetch -q --depth=1 -f origin "ci-$n:refs/ci/$n" 2>/dev/null || { echo "== $n: no results"; continue; }
  rm -rf "./out-ci/${n:?}"; mkdir -p "out-ci/$n"; git archive "refs/ci/$n" | tar -x -C "out-ci/$n"
  echo "== $n: $(git log -1 --format='%s (%cr)' "refs/ci/$n"), $(find "out-ci/$n" -name '*.jpg' | wc -l) pictures"; grep -E 'STEP (FAIL|SKIP)|PERF|LAYOUT.*\[|TOUR|SUITE|FAILED|LIMIT' "out-ci/$n/SUMMARY.txt"
done
