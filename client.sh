#!/bin/bash
exec '/usr/lib/jvm/temurin-21-jdk-amd64/bin/java' '@/home/runner/work/Prop-Paint/Prop-Paint/build/moddev/clientRunClasspath.txt' '@/home/runner/work/Prop-Paint/Prop-Paint/build/moddev/clientRunVmArgs.txt' '-Dfml.modFolders=' $GAME_JVM 'net.neoforged.devlaunch.Main' '@/home/runner/work/Prop-Paint/Prop-Paint/build/moddev/clientRunProgramArgs.txt' "$@"
