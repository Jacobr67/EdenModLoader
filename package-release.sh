#!/bin/sh
# Pack the Nexus / GitHub Release zip. Run ./build.sh first.
# Usage: ./package-release.sh <version>
# Writes EdenModLoader-<version>.zip in this directory.
# Layout matches README-BUILD.md: EdenMods/ with the loader jar, launch.vbs,
# README, license, settings, modding notes, example mod source, and
# Showcase Example source from ExampleShowcase at SHOWCASE_REV.
# launch.bat, nested jars, and .class files are refused.
set -eu
cd "$(dirname "$0")"

# Jacobr67/ExampleShowcase tag v1.0.0. The workflow checks this commit out too.
SHOWCASE_REPO=https://github.com/Jacobr67/ExampleShowcase.git
SHOWCASE_REV=0631b0dad60c774fc45f44512ec9303d432ffdbf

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

# Showcase Example: source only, at the path used by the hand-built Nexus zip.
# Prefer a checkout already at examples/ShowcaseExample (CI). Otherwise clone the pin.
SHOWCASE_DST="$ROOT/examples/ShowcaseExample"
if [ -f examples/ShowcaseExample/build.sh ]; then
  SHOWCASE_SRC=examples/ShowcaseExample
  if [ -d examples/ShowcaseExample/.git ]; then
    got=$(git -C examples/ShowcaseExample rev-parse HEAD)
    if [ "$got" != "$SHOWCASE_REV" ]; then
      echo "examples/ShowcaseExample is $got, expected pinned $SHOWCASE_REV." >&2
      exit 1
    fi
  fi
else
  SHOWCASE_SRC="$STAGE/showcase-src"
  mkdir -p "$SHOWCASE_SRC"
  GIT_TERMINAL_PROMPT=0
  export GIT_TERMINAL_PROMPT
  git init -q "$SHOWCASE_SRC"
  git -C "$SHOWCASE_SRC" remote add origin "$SHOWCASE_REPO"
  git -C "$SHOWCASE_SRC" fetch --depth 1 origin "$SHOWCASE_REV"
  git -C "$SHOWCASE_SRC" checkout -q --detach FETCH_HEAD
  got=$(git -C "$SHOWCASE_SRC" rev-parse HEAD)
  if [ "$got" != "$SHOWCASE_REV" ]; then
    echo "Cloned ExampleShowcase $got, expected pinned $SHOWCASE_REV." >&2
    exit 1
  fi
fi

mkdir -p "$SHOWCASE_DST"
showcase_files="$STAGE/showcase-files"
(
  cd "$SHOWCASE_SRC"
  find . -type d -name .git -prune -o -type f \
    ! -name '.*' \
    ! -name '*.jar' \
    ! -name '*.class' \
    ! -name 'launch.bat' \
    ! -path './pkg/*' \
    ! -path './build/*' \
    ! -path './build-classes/*' \
    ! -path '*/__pycache__/*' \
    -print
) > "$showcase_files"
while IFS= read -r rel; do
  [ -n "$rel" ] || continue
  rel=${rel#./}
  mkdir -p "$SHOWCASE_DST/$(dirname "$rel")"
  cp "$SHOWCASE_SRC/$rel" "$SHOWCASE_DST/$rel"
done < "$showcase_files"

# The pinned build.sh expects tools/lib/*.jar on disk. This zip leaves those
# optional ASM jars out, so the packaged build.sh downloads them from Maven
# Central and checks tools/lib/SHA256SUMS.
cat > "$SHOWCASE_DST/tools/fetch-asm.sh" << 'EOF'
#!/bin/sh
# Download the build-time ASM jars when the release zip left them out.
# Checksums are tools/lib/SHA256SUMS. Maven Central artifact path is
# org/ow2/asm/<artifact>/<version>/<file>.
ensure_asm() {
  lib=tools/lib
  sums=$lib/SHA256SUMS
  if [ ! -f "$sums" ]; then
    echo "Missing $sums" >&2
    exit 1
  fi
  mkdir -p "$lib"
  while read -r sum name _; do
    case "$sum" in
      ""|\#*) continue ;;
    esac
    case "$name" in
      *.jar) ;;
      *) continue ;;
    esac
    ver=$(printf '%s\n' "$name" | sed -n 's/^.*-\([0-9][0-9.]*\)\.jar$/\1/p')
    art=$(printf '%s\n' "$name" | sed "s/-${ver}\\.jar\$//")
    if [ -z "$ver" ] || [ -z "$art" ]; then
      echo "Cannot parse $name in $sums" >&2
      exit 1
    fi
    dest=$lib/$name
    url="https://repo1.maven.org/maven2/org/ow2/asm/${art}/${ver}/${name}"
    if [ ! -f "$dest" ]; then
      echo "Downloading $url"
      curl -fsSL -o "$dest.partial" "$url"
      mv "$dest.partial" "$dest"
    fi
    if command -v sha256sum >/dev/null 2>&1; then
      got=$(sha256sum "$dest" | awk '{print $1}')
    else
      got=$(shasum -a 256 "$dest" | awk '{print $1}')
    fi
    if [ "$got" != "$sum" ]; then
      echo "SHA-256 mismatch for $name" >&2
      echo "expected $sum" >&2
      echo "got      $got" >&2
      rm -f "$dest"
      exit 1
    fi
  done < "$sums"
}
EOF

python3 - "$SHOWCASE_DST/build.sh" << 'PY'
import pathlib, sys
path = pathlib.Path(sys.argv[1])
text = path.read_text(encoding="utf-8")
needle = 'cd "$(dirname "$0")"\n'
insert = needle + (
    "# Optional ASM jars in tools/lib are not in the loader release zip.\n"
    ". ./tools/fetch-asm.sh\n"
    "ensure_asm\n"
)
if needle not in text:
    sys.exit("Showcase build.sh has no cd line to attach the ASM download")
if "ensure_asm" in text:
    sys.exit("Showcase build.sh already calls ensure_asm; pin may have changed")
path.write_text(text.replace(needle, insert, 1), encoding="utf-8")
PY
chmod +x "$SHOWCASE_DST/build.sh" "$SHOWCASE_DST/tools/fetch-asm.sh"

cat > "$SHOWCASE_DST/BUILD.txt" << EOF
Showcase Example source only.

Pinned from ${SHOWCASE_REPO}
commit ${SHOWCASE_REV} (tag v1.0.0).

This folder contains build.sh, the MIT license (LICENSE), and the sources.
It does not contain prebuilt jars. The optional ASM tool jars are not included.
build.sh downloads org.ow2.asm 9.7.1 from Maven Central and checks
tools/lib/SHA256SUMS before compiling.

See README.md and build.sh for how to build.
EOF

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
  EdenMods/modding/mod-template.json \
  EdenMods/examples/ShowcaseExample/BUILD.txt \
  EdenMods/examples/ShowcaseExample/build.sh \
  EdenMods/examples/ShowcaseExample/LICENSE \
  EdenMods/examples/ShowcaseExample/README.md \
  EdenMods/examples/ShowcaseExample/mod.json \
  EdenMods/examples/ShowcaseExample/src/example/showcase/ShowcaseMod.java \
  EdenMods/examples/ShowcaseExample/tools/fetch-asm.sh \
  EdenMods/examples/ShowcaseExample/tools/lib/SHA256SUMS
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
