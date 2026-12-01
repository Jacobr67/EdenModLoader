#!/bin/sh
# Builds EdenModLoader.jar from this source tree. Requires JDK 17 or newer (javac + jar).
# Usage: ./build.sh
# The built jar is written to EdenModLoader.jar in this folder.
set -e
cd "$(dirname "$0")"

if ! command -v javac >/dev/null 2>&1; then
  echo "JDK 17 or newer is required (javac not found on PATH)." >&2
  exit 1
fi

JAVA_VER=$(javac -version 2>&1 | sed -n 's/javac \([0-9]*\).*/\1/p')
if [ -n "$JAVA_VER" ] && [ "$JAVA_VER" -lt 17 ]; then
  echo "JDK 17 or newer is required (found javac $JAVA_VER)." >&2
  exit 1
fi

LIB=tools/lib
CP="$LIB/asm-9.7.1.jar:$LIB/asm-tree-9.7.1.jar:$LIB/asm-analysis-9.7.1.jar:$LIB/asm-util-9.7.1.jar"
PACK_CP="$LIB/asm-9.7.1.jar:$LIB/asm-commons-9.7.1.jar:$LIB/asm-tree-9.7.1.jar"

rm -rf build
mkdir -p build/classes build/tools

# PackLoader (build-time only; not shipped inside the loader jar)
javac --release 17 -encoding UTF-8 -cp "$PACK_CP" -d build/tools tools/PackLoader.java

# Loader sources. Full debug (-g) matches the historical builds.
javac --release 17 -encoding UTF-8 -g -cp "$CP" -d build/classes $(find src/main/java -name '*.java')

# Prebuilt F8 menu classes (our code). Rebuild them only if you have the game jar; see README-BUILD.md.
cp -a gen-resources/. build/classes/

java -cp "build/tools:$PACK_CP" PackLoader build/classes EdenModLoader.jar \
  "$LIB/asm-9.7.1.jar" "$LIB/asm-tree-9.7.1.jar" "$LIB/asm-analysis-9.7.1.jar" "$LIB/asm-util-9.7.1.jar"

echo "Built EdenModLoader.jar"
