#!/bin/sh
# Builds superior_skylines_replay.jar with plain javac (no Gradle).
# Needs: JDK 17+, and the pack's superior_skylines.jar passed as $1.
# stubs/ are compile-only stand-ins for Minecraft/Forge/Mixin; they are not packaged.
set -e
SKY="$1"
rm -rf build && mkdir -p build/stubs build/classes
javac --release 17 -d build/stubs $(find stubs -name "*.java")
javac --release 17 -nowarn -cp "build/stubs:$SKY" -d build/classes $(find src -name "*.java")
(cd build/classes && jar --create --file ../../superior_skylines_replay.jar --manifest ../../MANIFEST.MF -C . .)
(cd src/main/resources && jar --update --file ../../../superior_skylines_replay.jar .)
echo built superior_skylines_replay.jar
