#!/bin/sh
# Builds superior_skylines_replay.jar with plain javac (no Gradle).
# Needs: JDK 17+, the pack's superior_skylines.jar as $1, and a real Mixin jar as $2
# (e.g. META-INF/jarjar/fabric-mixin.jar from the Connector jar). Compiling against real
# Mixin matters: its annotation retention decides whether Mixin sees @Inject.
# stubs/ are compile-only stand-ins for Minecraft/Forge; they are not packaged.
set -e
SKY="$1"
MIXIN="$2"
rm -rf build && mkdir -p build/stubs build/classes
javac --release 17 -d build/stubs $(find stubs -name "*.java")
javac --release 17 -proc:none -nowarn -cp "build/stubs:$MIXIN:$SKY" -d build/classes $(find src -name "*.java")
(cd build/classes && jar --create --file ../../superior_skylines_replay.jar --manifest ../../MANIFEST.MF -C . .)
(cd src/main/resources && jar --update --file ../../../superior_skylines_replay.jar .)
echo built superior_skylines_replay.jar
