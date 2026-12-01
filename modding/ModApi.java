package edenmod.api;

import edenmod.loader.Agent;
import edenmod.loader.DescriptorInjector;
import edenmod.loader.GameMap;
import edenmod.loader.Log;
import edenmod.loader.Mod;
import edenmod.loader.ModControl;
import edenmod.loader.ModManager;

import java.io.File;

/** Helpers for code mods (loader API 2). All methods are safe to call from any callback. */
public final class ModApi {
    private ModApi() {}

    /** Loader API level of this loader (mods may ask for up to this in mod.json "loaderApi"). */
    public static final int LOADER_API = ModManager.LOADER_API;
    /** The game's Elevator behaviour id ("CustomBehaviourId": 35); its use / update / matrix are hooked. */
    public static final int BEHAVIOUR_ELEVATOR = 35;

    public static String loaderVersion() { return Agent.VERSION; }

    /** false while the mod is switched OFF in the F8 mod menu (its content stays loaded). */
    public static boolean isOn(String modId) { return ModControl.isOn(modId); }

    /** The fixed uid the loader gave a mod's descriptor file (file name without .json), or null if it was not added. */
    public static Integer descriptorUid(String modId, String descriptorFile) { return DescriptorInjector.uidOf(modId, descriptorFile); }

    /** The mod's folder, or null. */
    public static File modFolder(String modId) {
        for (Mod m : ModManager.mods()) if (m.id.equals(modId)) return m.dir;
        return null;
    }

    /** true when the running game build is one this loader was checked against (game-bound hooks active). */
    public static boolean exactGameBuild() { return GameMap.buildExact; }

    /** SHA-256 of the running game jar (lowercase hex), or null before the game classes loaded. */
    public static String gameBuild() { return GameMap.gameHash; }

    /** Whether a hook was installed in the game: "descriptors", "buildMenu", "models", "frame", "chat",
     *  "pieceUse", "pieceUpdate", "pieceMatrix", "placement", "compartmentNeighbours". */
    public static boolean hookReady(String hook) { return GameMap.hookReady(hook); }

    public static void log(String modId, String msg) { Log.info("[" + modId + "] " + msg); }
    public static void warn(String modId, String msg) { Log.warn("[" + modId + "] " + msg); }
    public static void error(String modId, String msg, Throwable t) { Log.error("[" + modId + "] " + msg, t); }
}
