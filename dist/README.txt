EDEN MOD LOADER (standalone) - EdenMods
=======================================
Loader version 0.9.6 (loader API 5). Singleplayer only. Made and tested for the game build
installed on 2026-11-30 (v1.11, game jar SHA-256 be41d0ea...6d46). Also supports the Steam beta
build 27088052 (game jar of 2026-12-02, SHA-256 4d5b6abb...d976); its hooks were checked offline
against that jar.

This package is the bare loader with ONE small example mod (mods\example-mod). Content mods
(Perimeter, Elevators, Minecraft HUD, ...) are separate downloads.

The loader NEVER changes anything in the game folder. It is a Java agent that runs next to the
game while it plays, and only when the game is started through launch.vbs or launch.bat. Remove
the Steam launch line (or create a DISABLED file) and the game is 100% vanilla again.

Unofficial community project for Eden Crafters. Not affiliated with, endorsed by or supported by Osaris Games. Mods made with it
are used at your own risk; please follow the game's terms (the standard Steam EULA).


CONTENTS
--------
  EdenModLoader.jar       the loader (Java agent)
  launch.vbs              starts the game with the loader, no console window (recommended)
  launch.bat              optional; same as launch.vbs but with a console window (in the source package if missing)
  loader.properties       settings (see SETTINGS)
  mod-switches.txt        live on/off switches written by the F8 menu (starts empty)
  disabled-mods.txt       mods that are not loaded at all (starts empty)
  mods\example-mod\       a minimal, commented example mod (source + data; run build.cmd to compile it)
  modding\                files for modders: mod.json template, API source (EdenMod.java,
                          ModApi.java), descriptor notes
  README.txt              this file
Created at run time: logs\ (log files) and backups\ (save backups).


INSTALL
-------
1. Unzip the zip to C:\ . It contains one folder, EdenMods, so you get C:\EdenMods\launch.vbs.
   The path must not contain spaces. If you ALREADY have a C:\EdenMods with other mods, don't
   unzip over it (that would reset mod-switches.txt and disabled-mods.txt); just copy the
   mods\example-mod and modding folders into it.
2. Steam > right-click the game > Properties... > General > Launch Options. Paste exactly:

       "C:\Windows\System32\wscript.exe" "C:\EdenMods\launch.vbs" %command%

   (Alternative with a console window:  "C:\EdenMods\launch.bat" %command% )
3. Start the game from Steam as usual. What the launcher did is written to
   C:\EdenMods\logs\launch.log.
4. Load a singleplayer world. With the example mod, the build menu's Foundations tab gets an
   "Example mod" section with "Example Sign (1.5x)" (costs and unlocks like the normal Sign),
   and typing /hello in the chat writes a line to the newest C:\EdenMods\logs\loader-*.log.

For that one game start only, the launcher makes the game use its own bundled Java (the jre
folder in the game folder): it puts that folder first in PATH, removes other Java/JDK folders
from PATH and clears JAVA_HOME. If official EdenLoader is not installed, it starts the Steam
exe and adds -javaagent:C:\EdenMods\EdenModLoader.jar to JAVA_TOOL_OPTIONS. If EdenLoader.jar
is already in the game folder, it starts their java command instead, with our -javaagent added
(see EDENLOADER below). Nothing system-wide is changed, and nothing is written to the game
folder. The 32-bit EdenCrafters32.exe uses Java 8 and always starts without mods.

UPDATE FROM 0.7.x, 0.8.x, 0.9.0 OR 0.9.1
1. Close the game completely.
2. Copy ONLY EdenMods\EdenModLoader.jar from the zip into C:\EdenMods and replace the old file.
   Don't unzip the whole package over your existing folder: that resets mod-switches.txt and
   disabled-mods.txt.
3. The Steam launch options stay the same.
4. Start the game. C:\EdenMods\logs\status.txt should say loader 0.9.6, and its Hooks line should list
   "frame end", "camera", "land vehicle update" and "G-buffer pass".


IN-GAME MOD MENU (F8 or /mods)
------------------------------
Press F8 while playing (no other window open; on laptops maybe Fn+F8) or type /mods (also
/modmenu or /edenmods) in the chat. The "Eden Mods" window lists every loaded mod; click one to switch it. If more than six mods are installed, the list is split into pages of six. Use Prev/Next, the left/right or page keys, or [ and ].
The key is set in loader.properties as menuKey=F8 (F1–F12, or a libGDX key number). /mods always
works. Change it to F7 or F9 if another mod also uses F8 (for example PROJECTZ GiveMenu).
- Loaded mods switch ON/OFF live. OFF removes the mod's build-menu entries (re-open the build
  menu) and code mods should stop their features (check ModControl.isOn("<id>")). The mod's
  pieces stay loaded, so saves and already placed pieces are always safe.
  The choice is saved in mod-switches.txt as lines like  example-mod=off
- Mods listed in disabled-mods.txt are not loaded at all; they show "OFF (needs restart)".
  Clicking edits disabled-mods.txt, and the change takes effect after a full restart.
- F8 (or your menuKey) or Esc closes the window.


USING EDENLOADER AT THE SAME TIME
---------------------------------
This loader does not copy, change or bundle official EdenLoader
(https://www.nexusmods.com/edencrafters/mods/5). If you have already installed it
with their app (so <game>\EdenLoader.jar exists), one Steam launch can run both:

1. Install EdenLoader (Player) and any Nexus mods (for example Unlimited Stamina)
   with their app, as their page describes. Their files stay in the game folder.
2. Keep the same Steam launch option as above. Do not change it.
3. Start the game from Steam. launch.vbs sees their jar and starts their java
   command with -javaagent:C:\EdenMods\EdenModLoader.jar added, so both loaders
   run in one process. Your mods (in C:\EdenMods\mods) and their mods
   (in the game's mods folder) load together.
4. Check C:\EdenMods\logs\status.txt: it should say "EdenLoader detected and
   running (combined launch...)". launch.log shows "mode: combined".

If you start the game with Steam's Play button without the launch option, or with
their EdenCraftersModded.bat alone, only one loader runs. Set edenloader=off in
loader.properties to always use the old exe path (their mods will not load).
This loader still never writes into the game folder.

Simple EdenLoader mods (Unlimited Stamina, Superflat, Fast Machines, Craft Reach)
should work next to yours. PROJECTZ GiveMenu also uses F8 — set menuKey=F7 if so.
Teleport Belt adds /tele commands; if /mods or /tele misbehaves, report it.


TURNING IT OFF / UNINSTALL
--------------------------
- Kill switch: create an empty file named DISABLED (no extension) in C:\EdenMods. The loader
  then does nothing at all and the game starts vanilla. Delete the file to turn it back on.
  Use this before playing multiplayer.
- One mod: F8 (live), or its id on its own line in disabled-mods.txt, or rename its folder so
  it starts with _ (for example mods\_example-mod).
- Uninstall: delete the Steam launch option, then delete C:\EdenMods (keep the backups folder
  if you want). Nothing else needs undoing because the game folder was never changed.
- If you remove a mod whose pieces are placed in a save, the save still loads but those
  pieces show as "Missing item". Switching a mod OFF with F8 does not do this.


BACKUPS AND LOGS
----------------
- Once a day, at the first start, the loader zips %APPDATA%\.edencrafters\saves into
  C:\EdenMods\backups (the newest 5 are kept; see SETTINGS). Restore by unzipping one back.
- C:\EdenMods\logs\:
    status.txt          summary: game build accepted?, which hooks were found, each mod OK/failed
    loader-*.log        full log of each start (newest 10 kept); mods' Log.info lines go here
    launch.log          what the launcher did, and the game's exit code
    menu-dump.txt       the whole build menu as the game sees it
    registry-dump.tsv   every item/building descriptor: key, name, uid, in the menu or not
                        (use these names / uids in your menu.json)


SETTINGS (loader.properties)
----------------------------
  strictVersion=true     Only run mods on the exact game build this loader knows (default).
                         After a game update the game starts normally WITHOUT mods and the log
                         says "Game build ... is NOT known". false = try anyway: hooks are found
                         by text anchors, anything that doesn't match is skipped and logged.
  extraKnownBuilds=      Extra game-jar SHA-256 hashes to accept (comma separated; the log
                         prints the hash). On such builds JSON content works, but the features
                         compiled against the exact build (F8 window, "exact build" hooks) stay off.
  backupSaves=true       Daily save backup. backupKeep=5 how many zips to keep.
  logKeep=10             How many loader-*.log files to keep.
  dumpRegistry=true      Write registry-dump.tsv and menu-dump.txt every time the menu is built.
  menuKey=F8             Key that opens the in-game mod menu (F1–F12, or a libGDX key number).
                         /mods always works. Change this if another mod already uses F8.
  edenloader=auto        How to work with official EdenLoader if it is installed in the game
                         folder (see EDENLOADER below). auto / off / on.
  (Also: modsDir, logsDir, backupsDir, default mods / logs / backups next to the jar.)


FOR MODDERS
===========

MOD FOLDER FORMAT
-----------------
A mod is a folder in C:\EdenMods\mods\ that contains mod.json. Folders starting with _ or .
are ignored. Mods load in alphabetical order of id, after anything listed in loadAfter.

  mods\my-mod\
    mod.json                 required (template: modding\mod-template.json)
    data\menu.json           optional: build-menu entries
    data\descriptors\*.json  optional: new pieces (same format as the game's descriptors)
    data\models\*.model      optional: new 3D models (+ optional *.colliders)
    *.jar                    optional: code; every jar in the folder is on the mod's classpath

mod.json fields:
  "id"               REQUIRED. lowercase letters, digits, _ or -, max 40. Must be unique and
                     should never change (piece ids in saves are derived from it).
  "name"             shown in the F8 menu and logs (default: id)
  "version"          free text (default "0")
  "author"           free text (informational)
  "description"      shown in the F8 menu
  "loaderApi"        1, 2, 3 or 4 (2 = loader API 2 hooks, loader 0.7.0+; 3 = onFrameEnd / onCamera,
                     loader 0.8.0+; 4 = onVehicleUpdate / ModApi.addGameSounds, loader 0.9.0+).
                     A mod asking for a higher number than the loader has is skipped.
  "gameBuild"        optional list of game-jar SHA-256 hashes the mod works on (or "any").
                     If given and the running game isn't listed, the mod is switched off.
                     Leave it out for data-only mods that should survive game updates.
  "singleplayerOnly" true/false (informational)
  "loadAfter"        optional list of mod ids to load first ("dependencies" works too)
  "entrypoint"       optional fully qualified class name implementing edenmod.api.EdenMod
  "data"             { "menu": [files], "descriptors": [folders], "models": [folders] }
                     paths are relative to the mod folder; each can be one string or a list

data/menu.json:
  { "category": "My section", "insertBefore": "Blocks", "entries": [ {...}, ... ] }
  or { "categories": [ {category...}, {category...} ] }
  "category"     section header in the build menu. If a section with that title already
                 exists (from the game or another mod) the pieces are appended to it.
  "insertBefore" header to insert a new section before (default: end of the menu)
  entry fields:
    "piece"        what to add: "mod:<descriptor file name without .json>" (your own piece),
                   "#<uid>", or a descriptor name from logs\registry-dump.tsv
                   (spaces/underscores and a trailing " FBX" don't matter)
    "like"         REQUIRED. A piece that is already in the normal build menu. Its cost and
                   unlock requirement are copied, so costs stay normal. "A|B|#161" = first
                   one found wins. If none is in the menu, the piece is skipped.
    "name"         optional display name
    "description"  optional description
    "costScale"    optional, e.g. 1.5 = the template's cost x1.5, rounded up
    "previewScale" optional build-menu preview size relative to the "like" piece
  Pieces that don't exist in this game build, or are already in the menu, are skipped and logged.

data/descriptors/*.json:
  Same JSON format as the game's own descriptors (commons/json/events/descriptors inside the
  game jar). Each file gets a fixed new uid from the mod id + file name (the file's "Uid" is
  ignored); refer to it as "mod:<file name>" in menu.json. The easiest start is copying an
  existing descriptor and changing Main.PartUid (which model), Scale, Angle*/Offset*, Name and
  Description. See modding\descriptor-notes.txt.

data/models:
  *.model files are extra 3D models in the game's own compiled FBXPart format (type 1, one part
  per file). Name.model becomes part "Name FBX"; its PartUid is the Java String.hashCode() of
  "Name FBX". Name.colliders (optional) = collision points, one "x y z" per line; without it
  the game puts collision around every vertex. If a model can't load, descriptors that use it
  are skipped. There is no FBX/OBJ converter included; you need your own tool that writes the
  game's format.

CODE MODS (API)
---------------
Set "entrypoint" in mod.json to a class implementing edenmod.api.EdenMod and put your jar in
the mod folder. Full documentation is in modding\EdenMod.java and modding\ModApi.java.
The loader creates one instance (public no-argument constructor) and forwards game events to
it. Every method has an empty default, so implement only what you need.

Callbacks (edenmod.api.EdenMod)                  hook name               loader API
  onDescriptorsLoaded()                          descriptors             1
      after the game (re)loaded its descriptors and all mods' JSON descriptors were added
  onBuildMenu(List<Object> buildMenu)            buildMenu               1
      each time the build menu is built, after the menu.json entries were added
  onFrame()                                      frame                   2  (exact build)
      start of every rendered frame: per-frame logic, moving things, player position /
      velocity / collision corrections (the player is net.osaris.alchemist.u.Z)
  onPieceUse(behaviourId, behaviour, part, user) pieceUse                2
      a placed piece with a hooked game behaviour was used; return true = handled (the game's
      own action is skipped). Hooked now: behaviour 35 = the game's Elevator behaviour
      (ModApi.BEHAVIOUR_ELEVATOR), i.e. any descriptor with "CustomBehaviourId": 35
  onPieceUpdate(behaviourId, behaviour, part)    pieceUpdate             2
      end of that behaviour's update of one placed piece
  onPieceMatrix(behaviourId, behaviour, part, matrix)  pieceMatrix       2
      render + collider transform (libGDX Matrix4) of one sub-part, every frame: move, rotate
      or hide sub-parts. Called very often, keep it cheap
  onPlacementTarget()                            placement               2  (exact build)
      end of the build-placement target computation while the player holds a piece (snapping)
  onCompartmentNeighbours(compartment)           compartmentNeighbours   2  (exact build)
      end of a base compartment's neighbour lookup: add stand-in neighbours so walls open/join
  onChatCommand(cmd)                             chat                    2
      /cmd typed in the chat (without the slash); return true = handled.
      /mods, /modmenu and /edenmods belong to the loader
  onFrameEnd()                                   frameEnd                3  (exact build)
      end of every frame, after the world AND the game's HUD were drawn, right before the frame
      is shown: draw your own overlays (own libGDX SpriteBatch) or read the finished frame
      (screenshots). Also runs on loading screens: check that a world is running
  onCamera(camera)                               camera                  3  (exact build)
      the game positioned its main PerspectiveCamera for this frame (right before
      camera.update(true)): change position / direction / up / fieldOfView for free cameras or
      photo modes. Position is in render space (world position + the game's floating origin)
  onVehicleUpdate(vehicle, dt)                   vehicle                 4  (exact build)
      end of the game's drive step of one land vehicle (net.osaris.alchemist.c.eb: rover, car and
      mod vehicles with "ClassId": 8 or 9), for every placed vehicle: change handling, seats,
      engine-sound bank, height (floating). Called often, keep it cheap

Helpers (edenmod.api.ModApi):
  isOn(modId)                   false while the mod is switched OFF in the F8 menu
  descriptorUid(modId, file)    the fixed uid of one of your data/descriptors files
  modFolder(modId)              your mod folder
  hookReady(name)               whether a hook (names above) was installed in this game build
  exactGameBuild(), gameBuild() exact known build?, SHA-256 of the running game jar
  loaderVersion(), LOADER_API, BEHAVIOUR_ELEVATOR
  addGameSounds(modId, files...)  loader 0.9.0+: load your sound files (ogg / wav) into free slots of
                                the game's sound table (108..127); returns the first slot or -1. A
                                vehicle engine bank of 4 files (idle, low, mid, high) = first slot - 49
  log / warn / error(modId, ...)  write to the loader log
Rules:
- Callbacks run on the game thread. They are delivered even while your mod is switched OFF in
  the F8 menu (so placed pieces can keep looking right); check ModApi.isOn(id) before doing
  gameplay things. When a hook passes a game object, it may belong to another mod or the game:
  check that it is yours (for example by descriptor uid) and return false / do nothing if not.
- An exception from a callback turns only that callback off for your mod for the session
  (logged, shown in logs\status.txt). onDescriptorsLoaded / onBuildMenu errors turn the whole
  mod off. The game keeps running.
- Your classes are loaded by a classloader whose parent is the game's, so game classes
  (net.osaris.alchemist.*, libGDX) are usable, but the game code is obfuscated and names change
  between game builds. Use "gameBuild" in mod.json if your code depends on them.
- Compile for Java 17 (the game's bundled Java):  javac --release 17 -cp EdenModLoader.jar
  See mods\example-mod\src and mods\example-mod\build.cmd. Any JDK 17 or newer can build it.
- Only edenmod.api.* (and edenmod.loader.Log) are the public API; the rest of the loader may
  change.
- Real-world example: the Elevators mod (separate download, mods\elevators\elevators.jar) is built
  only on these hooks.

WHAT THE LOADER PATCHES (IN MEMORY ONLY)
----------------------------------------
While the game runs, the loader adds calls into game classes in memory: descriptor loading,
build menu, model pack loading, frame tick and frame end, the main camera, chat, the game's Elevator behaviour (use / update /
sub-part matrix), the land-vehicle drive step, the build placement target and the base compartment neighbour lookup. With
no code mod listening these calls do nothing. Every hook is found by text anchors, checked
against the game build, and wrapped so an error only switches that part off; the game keeps
running. Nothing is ever written to the game folder. The loader contains no mod-specific code.

VERSION HISTORY
- 0.9.6: fix for 0.9.5, which lost the F8 mod menu (frame tick hook) on both game builds because the G-buffer hook check swallowed the game class that carries the frame hook. Nothing else changed.
- 0.9.5: loader API 5 - onGBufferPass: code mods can draw their own 3D meshes in the game's deferred geometry pass (lit, fogged and depth-sorted like game objects). The hook is found by text anchors on both supported builds and switches itself off on any error. Keeps the per-build data folders of 0.9.4. Backward compatible.
- 0.9.4: one data folder per game build. On the Steam beta build (jar sha256 4d5b6abb...) the loader started from C:\EdenMods uses the folder "EdenMods [BETA]" next to it for loader.properties, mods, disabled-mods.txt, mod-switches.txt, logs and backups; every other build keeps using the loader folder. Optional build-homes.txt overrides this. No launch option changes. Same loader API 4. Backward compatible.
- 0.9.3: beta support - the Steam beta build 27088052 (game jar of 2026-12-02) is a known build, with its own F8 menu classes. Same loader API 4. Backward compatible.
- 0.9.2: the F8 mod menu uses pages when more than six mods are installed, so every loaded mod is listed. Same loader API 4 as 0.9.0. Backward compatible.
- 0.9.1: the F8 mod menu could scroll when more than six mods were installed. Replaced by pages in 0.9.2. Same loader API 4 as 0.9.0.
- 0.9.0: loader API 4 - onVehicleUpdate (land vehicles) and ModApi.addGameSounds. Backward compatible.
- 0.8.0: loader API 3 - onFrameEnd (overlays, screenshots) and onCamera (free cameras). Backward compatible.
- 0.7.2: bigger mesh buffer, so large mods load completely (see below). Backward compatible.
- 0.7.0: loader API 2 - frame, use, update, matrix, placement, neighbour and chat hooks for code mods.

CHANGES IN 0.9.3
- Beta support: the Steam beta build 27088052 (game jar of 2026-12-02, SHA-256 4d5b6abb...d976) is
  now a known game build. Every loader hook was checked offline against that jar and finds the same
  methods as on the 2026-11-30 build. Not yet tested in a running beta game.
- The beta renamed many of the game's window classes, so the F8 mod menu ships one set of menu
  classes per known build and uses the one made for the build that is running.
- strictVersion stays on by default: unknown builds still start without mods.
- Mods: a mod whose mod.json lists "gameBuild" only runs on the builds listed there. Code mods that use
  the game's window or console classes need an update for the beta; ask the mod author.
- Same loader API as 0.9.0 (API 4). Mods made for 0.7.x to 0.9.2 work unchanged on the 2026-11-30 build.

CHANGES IN 0.9.2
- The in-game mod menu (F8 or /mods) uses pages when more than six mods are installed. Use Prev/Next,
  the left/right or page keys, or [ and ]. The window size is unchanged. This replaces the scrollbar
  in 0.9.1.
- Same loader API as 0.9.0 (API 4). Mods made for 0.7.x, 0.8.x, 0.9.0 and 0.9.1 work unchanged.

CHANGES IN 0.9.1
- The in-game mod menu (F8 or /mods) scrolled when more than six mods were installed. Replaced by
  pages in 0.9.2.
- Same loader API as 0.9.0 (API 4). Mods made for 0.7.x, 0.8.x and 0.9.0 work unchanged.

CHANGES IN 0.9.0
- New hook for code mods (loader API 4): onVehicleUpdate(vehicle, dt) runs after the game's drive step
  of every land vehicle (rover, car, and mod vehicles built on them), so mods can change handling,
  seats, engine sound and how a vehicle sits on water. status.txt lists it under Hooks as
  "land vehicle update".
- ModApi.addGameSounds(modId, files...) loads a mod's own sound files into free slots of the game's
  sound table, so the game's own systems can play them (for example a vehicle's engine-sound bank).
- Mods made for 0.7.x and 0.8.x work unchanged. Mods with "loaderApi": 4 need 0.9.0 (older loaders
  skip them and say why in the log).

CHANGES IN 0.8.0
- Two new hooks for code mods (loader API 3): onFrameEnd() runs after the whole frame, HUD included,
  is drawn, so mods can draw their own on-screen displays and take clean screenshots; onCamera(camera)
  runs after the game placed its main camera, so mods can move the view (photo modes, free cameras).
- Mods made for 0.7.x work unchanged. Mods with "loaderApi": 3 need 0.8.0 (older loaders skip them
  and say why in the log).

CHANGES IN 0.7.2
- Bigger model buffer for mods. The game puts every static model into one shared vertex buffer and one
  index buffer whose sizes are fixed when the game starts. The game's own models fill them almost
  completely, so big mods ran out of room: the log said "no room left in the game's mesh buffer for
  <model>, skipped" and pieces using those models were missing from the build menu. 0.7.2 makes those
  two buffers 1.5 times bigger (about 400,000 more vertices, about 38 MB instead of 26 MB of memory).
  Nothing else changes; mods made for 0.7.0 / 0.7.1 work unchanged. status.txt lists it under Hooks as
  "bigger mesh buffer".

IMPORTANT
---------
- Singleplayer only. Use the DISABLED file before multiplayer.
- After a game update mods turn off by themselves until the loader is updated (strictVersion).
- Back up your saves yourself too before trying new mods.
