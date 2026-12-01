# EdenModLoader (EdenMods)

A standalone Java-agent mod loader for a commercial Java/libGDX game. It never writes to the game folder. Mods live in `C:\EdenMods\mods\` and are started through a Steam launch option that runs `launch.vbs`.

**Version 0.7.2** (loader API 2). Singleplayer only.

0.7.2 gives mods a 1.5× bigger shared model buffer, so large mods load completely. It is backward compatible with mods made for 0.7.0 / 0.7.1.

## If you just want to play

Download the release zip from Nexus Mods (or the Releases page), unzip it to `C:\`, and follow `README.txt` inside the zip. To update from 0.7.x, close the game and copy only `EdenModLoader.jar` into `C:\EdenMods`. Do not unzip the whole package over an existing folder: that resets `mod-switches.txt` and `disabled-mods.txt`.

## This repository

This is the source for the 0.7.2 loader, including the example mod (source only) and the launchers. See [README-BUILD.md](README-BUILD.md) for how to build `EdenModLoader.jar` with JDK 17.

## License

See [LICENSE](LICENSE) and [CREDITS-LICENSE.txt](CREDITS-LICENSE.txt). The loader itself is all rights reserved unless stated otherwise. It bundles ASM 9.7.1 under the BSD-3-Clause license.

Unofficial community project for Eden Crafters. Not affiliated with, endorsed by or supported by Osaris Games. All game content and trademarks belong to Osaris Games.
