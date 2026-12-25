#!/bin/bash
exec '/usr/lib/jvm/temurin-21-jdk-amd64/bin/java' '@/home/runner/work/Prop-Paint/Prop-Paint/build/moddev/serverRunClasspath.txt' '@/home/runner/work/Prop-Paint/Prop-Paint/build/moddev/serverRunVmArgs.txt' '-Dfml.modFolders=' $GAME_JVM 'net.neoforged.devlaunch.Main' '@/home/runner/work/Prop-Paint/Prop-Paint/build/moddev/serverRunProgramArgs.txt' "$@"
