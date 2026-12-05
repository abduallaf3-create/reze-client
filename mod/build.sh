#!/bin/sh
# Builds build/reze-client.jar for Minecraft 1.21.11 (Fabric, intermediary names).
# Needs: JDK 21+, python3, and yarn mappings for 1.21.11 in $YARN_DIR (default /tmp/yarn/mappings):
#   git clone --depth 1 -b 1.21.11 https://github.com/FabricMC/yarn.git /tmp/yarn
set -e
cd "$(dirname "$0")"
export JAVA_TOOL_OPTIONS= _JAVA_OPTIONS=
rm -rf build && mkdir -p build/stubs build/classes build/out
javac -nowarn -d build/stubs $(find stubs -name "*.java")
javac --release 21 -g:source,lines -cp build/stubs -d build/classes $(find src -name "*.java")
python3 tools/remap.py build/classes build/out
(cd build/out && zip -q -r ../reze-client.jar .)
(cd res && zip -q -r ../build/reze-client.jar .)
echo "built build/reze-client.jar"
