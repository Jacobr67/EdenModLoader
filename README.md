# EdenModLoader (EdenMods)

A standalone Java-agent mod loader for a commercial Java/libGDX game. It never writes to the game folder. Mods live in `C:\EdenMods\mods\` and are started through a Steam launch option that runs `launch.vbs`.

**Version 0.9.6** (loader API 5). Singleplayer only.

0.9.6 is a fix for 0.9.5: the F8 mod menu (frame-tick hook) is available again on both supported game builds. In 0.9.5 the new G-buffer hook check ran in the same chain as the frame-tick hook and stopped the menu hook from installing, so F8 looked like it did nothing. The G-buffer check is now its own test; both hooks install. Nothing else changed.

0.9.5 added the `gbufferPass` hook (loader API 5): code mods can draw their own textured, animated 3D meshes into the game's deferred geometry pass, so they get the game's own lighting, fog and post effects. Everything from 0.9.4 is unchanged.

0.9.4 can keep a separate data folder per game build: when the game jar is the Steam beta build 27088052, the loader (still started from `C:\EdenMods` by the same launcher) reads `loader.properties`, `mods\`, `disabled-mods.txt`, `mod-switches.txt`, logs and backups from the folder `EdenMods [BETA]` next to it, so regular and beta mods never mix. Other builds keep using the loader folder. An optional `build-homes.txt` (`<game jar sha256 or first 8+ characters> = <folder>`) overrides this per build. If the chosen folder is missing the loader folder is used.

0.9.3 adds beta support: the Steam beta build 27088052 (game jar of 2026-12-02) is a known build with its own F8 menu classes; every hook was checked offline against that jar. strictVersion stays on by default.

0.9.2 pages the in-game mod menu (F8) when more than six mods are installed, so every loaded mod is listed. 0.9.1 added scrolling, which 0.9.2 replaces with pages. 0.9.0 added a land-vehicle hook for code mods: `onVehicleUpdate(vehicle, dt)` runs after the game's drive step of every rover and car, so mods can tune handling, seats and floating. `ModApi.addGameSounds(...)` puts a mod's own sound files into free slots of the game's sound table, for example a vehicle's engine-sound bank. Mods made for 0.7.x and 0.8.x work unchanged.

0.8.0 added two hooks for code mods: `onFrameEnd()` (draw overlays and take clean screenshots after the game's frame and HUD) and `onCamera(camera)` (move the main camera, for photo modes and free cameras). It keeps the 1.5× model buffer from 0.7.2 and is backward compatible with mods made for 0.7.x.

## If you just want to play

Download the release zip from Nexus Mods (or the Releases page), unzip it to `C:\`, and follow `README.txt` inside the zip. To update from 0.7.x, 0.8.x or 0.9.x, close the game and copy only `EdenModLoader.jar` into `C:\EdenMods` (the same jar also serves `C:\EdenMods [BETA]\` — that folder is only for mods and settings). Do not unzip the whole package over an existing folder: that resets `mod-switches.txt` and `disabled-mods.txt`.

## This repository

This is the source for the 0.9.6 loader, including the example mod (source only) and the launchers. See [README-BUILD.md](README-BUILD.md) for how to build `EdenModLoader.jar` with JDK 17.

## License

See [LICENSE](LICENSE) and [CREDITS-LICENSE.txt](CREDITS-LICENSE.txt). The loader itself is all rights reserved unless stated otherwise. It bundles ASM 9.7.1 under the BSD-3-Clause license.

Unofficial community project for Eden Crafters. Not affiliated with, endorsed by or supported by Osaris Games. All game content and trademarks belong to Osaris Games.
