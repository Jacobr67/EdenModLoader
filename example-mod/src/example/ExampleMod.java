package example;

import edenmod.api.EdenMod;
import edenmod.api.ModApi;

import java.util.List;

/**
 * Minimal code entry point for an Eden Mod Loader mod.
 *
 * How it is wired up:
 *  - mod.json has  "entrypoint": "example.ExampleMod"
 *  - the compiled class is in example-mod.jar, next to mod.json (every *.jar in the mod folder is loaded)
 *  - the loader creates ONE instance with the public no-argument constructor
 *
 * Rules:
 *  - Code mods are optional. Pieces and menu entries need no code at all (see data/).
 *  - The class is loaded by a classloader whose parent is the game's classloader, so game classes
 *    (net.osaris.alchemist.*, libGDX) can be used, but the game code is obfuscated and changes between builds.
 *  - Any exception thrown from a callback switches off ONLY this mod (the game keeps running);
 *    the reason is written to C:\EdenMods\logs\status.txt and the loader log.
 */
public class ExampleMod implements EdenMod {
    private static final String ID = "example-mod"; // must match "id" in mod.json

    public ExampleMod() {
        ModApi.log(ID, "Hello world! The entry point was created (loader " + ModApi.loaderVersion() + ").");
    }

    /** Called after the game (re)loaded its descriptors and the loader added this mod's data/descriptors. */
    @Override
    public void onDescriptorsLoaded() {
        ModApi.log(ID, "onDescriptorsLoaded: the game's item/building list is ready. Example sign uid = "
                + ModApi.descriptorUid(ID, "example_sign"));
    }

    /** Called while the build menu is built, after the loader added this mod's data/menu.json entries. */
    @Override
    public void onBuildMenu(List<Object> buildMenu) {
        // The F8 menu switch: when the player switches this mod off, its menu entries are not added
        // and code features should stop. Check it like this:
        boolean on = ModApi.isOn(ID);
        ModApi.log(ID, "onBuildMenu: build menu has " + buildMenu.size() + " entries; example-mod is "
                + (on ? "ON" : "OFF (switched off in the F8 menu)"));
    }

    private boolean firstFrame = true;

    /** Every rendered frame (loader API 2). Keep it cheap: this runs ~60 times per second. */
    @Override
    public void onFrame() {
        if (firstFrame) { firstFrame = false; ModApi.log(ID, "onFrame: first frame (hook ready: " + ModApi.hookReady("frame") + ")"); }
    }

    /** Type /hello in the game chat (loader API 2). Returning true means "handled": the game ignores the command. */
    @Override
    public boolean onChatCommand(String cmd) {
        if (!"hello".equalsIgnoreCase(cmd.trim()) || !ModApi.isOn(ID)) return false;
        ModApi.log(ID, "/hello typed in chat - hello from the example mod!");
        return true;
    }
}
