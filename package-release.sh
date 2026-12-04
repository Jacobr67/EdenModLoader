#!/bin/sh
# Pack the Nexus / GitHub Release zip. Run ./build.sh first.
# Usage: ./package-release.sh <version>
# Writes EdenModLoader-<version>.zip in this directory.
# Layout matches README-BUILD.md: EdenMods/ with the loader jar, launch.vbs,
# README, license, settings, modding notes, and example mod source.
# launch.bat, nested jars, and .class files are refused.
set -eu
cd "$(dirname "$0")"

VERSION=${1:-}
case "$VERSION" in
  ""|v*|V*)
    echo "Usage: ./package-release.sh <version>" >&2
    echo "Pass the version without a leading v, for example 0.9.6." >&2
    exit 1
    ;;
  *[!0-9A-Za-z._+-]*)
    echo "Version must be letters, digits, and . _ + - only." >&2
    exit 1
    ;;
esac

if [ ! -f EdenModLoader.jar ]; then
  echo "EdenModLoader.jar is missing. Run ./build.sh first." >&2
  exit 1
fi

STAGE=$(mktemp -d)
trap 'rm -rf "$STAGE"' EXIT
ROOT="$STAGE/EdenMods"
mkdir -p "$ROOT/mods"

cp EdenModLoader.jar "$ROOT/EdenModLoader.jar"
cp dist/launch.vbs "$ROOT/launch.vbs"
cp dist/README.txt "$ROOT/README.txt"
cp dist/CREDITS-LICENSE.txt "$ROOT/CREDITS-LICENSE.txt"
cp dist/loader.properties "$ROOT/loader.properties"
cp dist/disabled-mods.txt "$ROOT/disabled-mods.txt"
cp dist/mod-switches.txt "$ROOT/mod-switches.txt"
cp -a modding "$ROOT/modding"
cp -a example-mod "$ROOT/mods/example-mod"

forbidden=$(find "$ROOT" \( -name 'launch.bat' -o -name '*.class' -o \( -name '*.jar' ! -name 'EdenModLoader.jar' \) \) -print)
if [ -n "$forbidden" ]; then
  echo "Refusing to package launch.bat, nested jars, or loose .class files:" >&2
  printf '%s\n' "$forbidden" >&2
  exit 1
fi

for required in \
  EdenMods/EdenModLoader.jar \
  EdenMods/launch.vbs \
  EdenMods/README.txt \
  EdenMods/CREDITS-LICENSE.txt \
  EdenMods/loader.properties \
  EdenMods/disabled-mods.txt \
  EdenMods/mod-switches.txt \
  EdenMods/mods/example-mod/mod.json \
  EdenMods/mods/example-mod/build.cmd \
  EdenMods/mods/example-mod/src/example/ExampleMod.java \
  EdenMods/mods/example-mod/data/menu.json \
  EdenMods/mods/example-mod/data/descriptors/example_sign.json \
  EdenMods/modding/EdenMod.java \
  EdenMods/modding/ModApi.java \
  EdenMods/modding/descriptor-notes.txt \
  EdenMods/modding/mod-template.json
do
  if [ ! -f "$STAGE/$required" ]; then
    echo "Release zip is missing $required" >&2
    exit 1
  fi
done

OUT="$PWD/EdenModLoader-${VERSION}.zip"
rm -f "$OUT"
(
  cd "$STAGE"
  zip -r -X "$OUT" EdenMods
)

echo "Wrote $OUT"
unzip -l "$OUT"
