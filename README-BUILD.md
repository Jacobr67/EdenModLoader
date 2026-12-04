# Building EdenModLoader 0.9.6

## Requirements

- **JDK 17 or newer** (`javac` and `java` on your PATH). The released jar was built with Eclipse Adoptium 17.0.21.1.
- No Gradle, Maven or internet access is required. The official ASM 9.7.1 jars (BSD-3-Clause) are in `tools/lib/` (checksums in `tools/lib/SHA256SUMS`).
- **Do not** put the game's own jar, or any other game files, into this tree, and do not redistribute them.

## Default build (recommended)

Linux / macOS:

```
chmod +x build.sh
./build.sh
```

Windows (Command Prompt):

```
build.cmd
```

This compiles the loader, packs ASM into the jar under the relocated package `edenmod.shadow.asm`, and writes `EdenModLoader.jar` in this folder. Copy that file into `C:\EdenMods\` (with the game closed) to install or update.

The F8 in-game mod menu (`gen-resources/gamecode/*.bin` for the 2026-11-30 build and `gen-resources/gamecode-4d5b6abb/*.bin` for the Steam beta build 27088052) is already compiled and included. `Config.KNOWN_BUILDS` names the folder used for each build hash. Those files are our own menu classes, not game files. The default build uses them as-is.

## Optional: rebuild the F8 menu classes

Only needed if you change `src/gamecode/java` or `src/gamecode-4d5b6abb/java`. The two trees are the same menu; the beta tree only uses the beta's letters for the game's window classes (`i.m` instead of `i.l`, `i.fj` instead of `i.fi`). Compile each tree against its own game jar and copy the result into the matching `gen-resources` folder. This step needs a **local copy** of the game's jar (commonly `AlchemistPG.jar` in the game folder). Point at it; do not copy it into this repository and do not share it.

1. Build `tools/Unclash.java` against `tools/lib/asm-9.7.1.jar`, `asm-commons-9.7.1.jar` and `asm-tree-9.7.1.jar`.
2. Run `Unclash <path-to-game-jar> build/game-unclashed.jar`. This only renames a few classes whose names clash with packages, so `javac` can compile. The output is still the game's code: keep it private.
3. Compile the menu:

```
javac --release 17 -nowarn -d build/gc -cp build/game-unclashed.jar:build/classes \
  src/gamecode/java/edenmod/gamecode/ModMenu.java \
  src/gamecode/java/edenmod/gamecode/ModMenuUI.java
java -cp build/tools:tools/lib/asm-9.7.1.jar:tools/lib/asm-commons-9.7.1.jar:tools/lib/asm-tree-9.7.1.jar \
  Unclash --back build/gc
cp build/gc/edenmod/gamecode/*.class gen-resources/gamecode/
# rename .class -> .bin
```

4. Run `./build.sh` again.

You may also need the game's libGDX jars on the classpath if they are not inside the game jar.

## What the jar must contain

- `Premain-Class: edenmod.loader.Agent`
- `Implementation-Version: 0.9.6`
- Relocated ASM 9.7.1 at `edenmod.shadow.asm`
- `gamecode/ModMenu.bin` and `gamecode/ModMenuUI.bin` (2026-11-30 build be41d0ea...)
- `gamecode-4d5b6abb/ModMenu.bin` and `gamecode-4d5b6abb/ModMenuUI.bin` (Steam beta build 27088052, jar 4d5b6abb...)
- `edenmod.loader.MeshBuffers` (the 1.5× mesh buffer in 0.7.2), called from `Agent$Transformer.transform`

Piece IDs for mods are `("edenmod:" + modId + ":" + descriptorFile).hashCode()`, then `(hash & 0x1FFFFFFF) | 0x20000000`. Do not change this formula; existing saves depend on it.

## Packaging a release zip

The playable zip should contain:

```
EdenMods/EdenModLoader.jar
EdenMods/launch.vbs
EdenMods/loader.properties
EdenMods/README.txt
EdenMods/CREDITS-LICENSE.txt
EdenMods/disabled-mods.txt
EdenMods/mod-switches.txt          (empty)
EdenMods/mods/example-mod/         (source, data, mod.json, build.cmd — no prebuilt jar)
EdenMods/examples/ShowcaseExample/ (source: BUILD.txt, build.sh, MIT license, sources — no jars)
EdenMods/modding/                  (API sources and notes)
```

`launch.bat` is an optional console-window launcher. It lives in `dist/launch.bat` in this repository. The recommended Steam launch option uses `launch.vbs` and does not need the `.bat` file.

After `./build.sh`, `./package-release.sh <version>` writes `EdenModLoader-<version>.zip` with this layout (no `launch.bat`). Showcase Example is copied from [ExampleShowcase](https://github.com/Jacobr67/ExampleShowcase) at the commit pinned in `package-release.sh` and in `.github/workflows/publish-nexus.yml`. Its ASM tool jars are left out. Publishing that zip from a stable GitHub Release is described in [RELEASING.md](RELEASING.md).

## Tests you can do after building

- `C:\EdenMods\logs\status.txt` should say loader 0.9.6 and list `bigger mesh buffer`, `frame end`, `camera`, `land vehicle update` and `G-buffer pass`.
- Existing mods (Perimeter, Elevators, and others) still load, and placed pieces keep their IDs.
