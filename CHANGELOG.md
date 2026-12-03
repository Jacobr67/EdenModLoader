# Changelog

## 0.9.6

- Fixes the F8 mod menu on both supported game builds. In 0.9.5 the G-buffer hook check ran in the same chain as the frame-tick hook and stopped the menu hook from installing. The G-buffer check is now its own test; both hooks install. Nothing else changed.

## 0.9.5

- Loader API 5: `onGBufferPass`, so code mods can draw their own textured, animated 3D meshes into the game's deferred geometry pass (lit, fogged and depth-sorted like game objects). The hook is found by text anchors on both supported builds and switches itself off on any error. Keeps the per-build data folders of 0.9.4. Backward compatible.

## 0.9.4

- One data folder per game build. On the Steam beta build (jar sha256 4d5b6abb...) the loader started from `C:\EdenMods` uses the folder `EdenMods [BETA]` next to it for `loader.properties`, `mods`, `disabled-mods.txt`, `mod-switches.txt`, logs and backups; every other build keeps using the loader folder. Optional `build-homes.txt` overrides this. No launch option changes. Same loader API 4. Backward compatible.

## 0.9.3

- The Steam beta build 27088052 (game jar of 2026-12-02) is a known build, with its own F8 menu classes. Same loader API 4. Backward compatible.

## 0.9.2

- The in-game mod menu (F8) uses pages when more than six mods are installed, so every loaded mod is listed. Replaces the scrolling added in 0.9.1.

## 0.9.1

- Scrolling in the F8 mod menu (replaced by pages in 0.9.2).

## 0.9.0

- Loader API 4: `onVehicleUpdate(vehicle, dt)` after the game's drive step of every rover and car, so mods can tune handling, seats and floating. `ModApi.addGameSounds(...)` puts a mod's own sound files into free slots of the game's sound table. Mods made for 0.7.x and 0.8.x work unchanged.

## 0.8.0

- Loader API 3: `onFrameEnd()` (draw overlays and take clean screenshots after the game's frame and HUD) and `onCamera(camera)` (move the main camera, for photo modes and free cameras). Keeps the 1.5× model buffer from 0.7.2. Backward compatible with mods made for 0.7.x.

## 0.7.2

- 1.5× bigger shared model buffer, so large mods load completely. Backward compatible with mods made for 0.7.0 / 0.7.1. This is the version first published on GitHub.

Unofficial community project for Eden Crafters. Not affiliated with, endorsed by or supported by Osaris Games.
