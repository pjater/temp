#!/bin/sh
# Rebuilds src/main/resources/META-INF/jars/pane-modmenu-api.jar. Written against intermediary names, so it needs
# only a JDK.
set -e
cd "$(dirname "$0")"
out=$(mktemp -d)
javac --release 21 -d "$out" stubs/net/minecraft/*.java src/com/terraformersmc/modmenu/api/*.java \
	src/com/terraformersmc/modmenu/gui/*.java
rm -rf "$out/net"
cp fabric.mod.json "$out/"
mkdir -p ../src/main/resources/META-INF/jars
jar --create --file ../src/main/resources/META-INF/jars/pane-modmenu-api.jar -C "$out" .
rm -rf "$out"
