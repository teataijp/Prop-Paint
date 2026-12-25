#!/bin/bash
# Every server fixture, one fresh server per group, because groups replace services with their own fakes. Usage: tools/all_servers.sh [group ...]
cd "$(dirname "$0")/.."; BAD=0
for g in ${@:-smoke game map form paint seeker camera view lobby taunt remains scenario review match}; do
  tools/server.sh "$g/" 590 | grep -E 'PPTEST\] (FAIL|SKIP|SUITE)' | cut -c1-240 | sed "s/^/$g  /"; [ "${PIPESTATUS[0]}" = 0 ] || BAD=1
done; exit $BAD
