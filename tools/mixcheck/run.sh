#!/bin/bash
# run.sh <worktree> <configs> <targets...>
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS; W=$1; shift
MC=/home/claude/mcdev; X=$MC/x
java -cp "/tmp/mixcheck/out:$W/out/classes:$W/src/main/resources:$(cat $MC/compile.cp):$EXTRA" MixCheck "$@"
