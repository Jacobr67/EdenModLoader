package edenmod.api;

import edenmod.loader.DescriptorInjector;
import edenmod.loader.Dumper;
import edenmod.loader.GameCode;
import edenmod.loader.Config;
import edenmod.loader.Log;
import edenmod.loader.MenuInjector;
import edenmod.loader.Mod;
import edenmod.loader.ModManager;
import edenmod.loader.ModelInjector;
import edenmod.loader.Status;

import java.util.ArrayList;
import java.util.List;

/**
 * The only class the game's patched code calls. Every method swallows all errors so the game keeps running.
 * This class must not reference game types (it is loaded by the system classloader).
 * Game events are forwarded to the code mods ({@link EdenMod}) in load order.
 */
public final class Hooks {
    private static final ThreadLocal<Boolean> BUSY = ThreadLocal.withInitial(() -> false);

    private Hooks() {}

    public static void onDescriptorsLoaded() {
        if (BUSY.get()) return;
        BUSY.set(true);
        try {
            ModManager.loadEntrypointsOnce();
            DescriptorInjector.run();
            for (Mod m : ModManager.codeMods()) {
                if (m.failed) continue;
                try { ((EdenMod) m.instance).onDescriptorsLoaded(); } catch (Throwable t) { m.fail("error in onDescriptorsLoaded", t); }
            }
        } catch (Throwable t) {
            Log.error("onDescriptorsLoaded hook failed (game continues without mod content)", t);
        } finally {
            BUSY.set(false);
            Status.write();
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void onBuildMenu(ArrayList menu) {
        if (menu == null || BUSY.get()) return;
        BUSY.set(true);
        try {
            ModManager.loadEntrypointsOnce();
            MenuInjector.run((List<Object>) menu);
            for (Mod m : ModManager.codeMods()) {
                if (m.failed) continue;
                try { ((EdenMod) m.instance).onBuildMenu((List<Object>) menu); } catch (Throwable t) { m.fail("error in onBuildMenu", t); }
            }
        } catch (Throwable t) {
            Log.error("onBuildMenu hook failed (game continues with the normal build menu)", t);
        } finally {
            try { Dumper.dump((List<Object>) menu); } catch (Throwable t) { Log.error("registry dump failed", t); }
            BUSY.set(false);
            Status.write();
        }
    }

    public static void onModelPack(String pack) {
        try {
            ModManager.loadEntrypointsOnce();
            ModelInjector.onPack(pack);
        } catch (Throwable t) {
            Log.error("onModelPack hook failed (game continues without mod models)", t);
        } finally {
            Status.write();
        }
    }

    // ------------------------------------------------------------------ generic game events -> code mods
    private static volatile boolean menuBroken;

    /** Start of every rendered frame (game thread): loader mod menu hotkey, then mods' onFrame. */
    public static void onFrame() {
        if (!menuBroken) {
            try {
                GameCode.call("ModMenu", "onFrame", new Class<?>[0]);
            } catch (Throwable t) {
                menuBroken = true;
                Log.error("Mod menu helper failed; the " + Config.menuKeyLabel() + " mod menu is off for this session", t);
            }
        }
        for (Mod m : ModManager.codeMods()) {
            if (m.failed || m.hookOff(Mod.H_FRAME)) continue;
            try { ((EdenMod) m.instance).onFrame(); } catch (Throwable t) { m.hookFailed(Mod.H_FRAME, "onFrame", t); }
        }
    }

    /** Hooked behaviour: a placed part was used. true = handled by a mod (skip the game's own action). */
    public static boolean onPieceUse(int behaviourId, Object behaviour, Object part, Object user) {
        for (Mod m : ModManager.codeMods()) {
            if (m.failed || m.hookOff(Mod.H_USE)) continue;
            try { if (((EdenMod) m.instance).onPieceUse(behaviourId, behaviour, part, user)) return true; }
            catch (Throwable t) { m.hookFailed(Mod.H_USE, "onPieceUse", t); }
        }
        return false;
    }

    /** Hooked behaviour: end of one part's update. */
    public static void onPieceUpdate(int behaviourId, Object behaviour, Object part) {
        for (Mod m : ModManager.codeMods()) {
            if (m.failed || m.hookOff(Mod.H_UPDATE)) continue;
            try { ((EdenMod) m.instance).onPieceUpdate(behaviourId, behaviour, part); } catch (Throwable t) { m.hookFailed(Mod.H_UPDATE, "onPieceUpdate", t); }
        }
    }

    /** Hooked behaviour: sub-part render / collider matrix (every frame). */
    public static void onPieceMatrix(int behaviourId, Object behaviour, Object part, Object matrix) {
        for (Mod m : ModManager.codeMods()) {
            if (m.failed || m.hookOff(Mod.H_MATRIX)) continue;
            try { ((EdenMod) m.instance).onPieceMatrix(behaviourId, behaviour, part, matrix); } catch (Throwable t) { m.hookFailed(Mod.H_MATRIX, "onPieceMatrix", t); }
        }
    }

    /** End of the build placement target computation (game thread). */
    public static void onPlacementTarget() {
        for (Mod m : ModManager.codeMods()) {
            if (m.failed || m.hookOff(Mod.H_PLACEMENT)) continue;
            try { ((EdenMod) m.instance).onPlacementTarget(); } catch (Throwable t) { m.hookFailed(Mod.H_PLACEMENT, "onPlacementTarget", t); }
        }
    }

    /** End of a game compartment's neighbour lookup (all sides). */
    public static void onCompartmentNeighbours(Object compartment) {
        for (Mod m : ModManager.codeMods()) {
            if (m.failed || m.hookOff(Mod.H_NEIGHBOURS)) continue;
            try { ((EdenMod) m.instance).onCompartmentNeighbours(compartment); } catch (Throwable t) { m.hookFailed(Mod.H_NEIGHBOURS, "onCompartmentNeighbours", t); }
        }
    }

    /** Chat command typed as /something. true = handled by the loader or a mod. */
    public static boolean onChatCommand(String cmd) {
        if (cmd == null) return false;
        try {
            String c = cmd.trim().toLowerCase();
            if (c.equals("mods") || c.equals("edenmods") || c.equals("modmenu")) {
                Log.info("Chat command /" + c + ": opening the mod menu");
                GameCode.call("ModMenu", "requestOpen", new Class<?>[0]);
                return true;
            }
        } catch (Throwable t) {
            Log.error("Chat command hook failed", t);
            return false;
        }
        for (Mod m : ModManager.codeMods()) {
            if (m.failed || m.hookOff(Mod.H_CHAT)) continue;
            try { if (((EdenMod) m.instance).onChatCommand(cmd)) return true; } catch (Throwable t) { m.hookFailed(Mod.H_CHAT, "onChatCommand", t); }
        }
        return false;
    }

    // ------------------------------------------------------------------ loader API 3

    /** End of every rendered frame (after world + HUD, before the buffer swap). */
    public static void onFrameEnd() {
        for (Mod m : ModManager.codeMods()) {
            if (m.failed || m.hookOff(Mod.H_FRAME_END)) continue;
            try { ((EdenMod) m.instance).onFrameEnd(); } catch (Throwable t) { m.hookFailed(Mod.H_FRAME_END, "onFrameEnd", t); }
        }
    }

    /** The game's main camera was positioned for this frame (before camera.update(true)). */
    public static void onCamera(Object camera) {
        if (camera == null) return;
        for (Mod m : ModManager.codeMods()) {
            if (m.failed || m.hookOff(Mod.H_CAMERA)) continue;
            try { ((EdenMod) m.instance).onCamera(camera); } catch (Throwable t) { m.hookFailed(Mod.H_CAMERA, "onCamera", t); }
        }
    }

    // ------------------------------------------------------------------ loader API 4

    /** End of a land vehicle's drive step (every update, driven or parked, before it moves). */
    public static void onVehicleUpdate(Object vehicle, float dt) {
        if (vehicle == null) return;
        for (Mod m : ModManager.codeMods()) {
            if (m.failed || m.hookOff(Mod.H_VEHICLE)) continue;
            try { ((EdenMod) m.instance).onVehicleUpdate(vehicle, dt); } catch (Throwable t) { m.hookFailed(Mod.H_VEHICLE, "onVehicleUpdate", t); }
        }
    }

    // ------------------------------------------------------------------ loader API 5

    /** End of the game's deferred geometry pass, G-buffer still bound (loader 0.9.5). */
    public static void onGBufferPass() {
        for (Mod m : ModManager.codeMods()) {
            if (m.failed || m.hookOff(Mod.H_GBUFFER)) continue;
            try { ((EdenMod) m.instance).onGBufferPass(); } catch (Throwable t) { m.hookFailed(Mod.H_GBUFFER, "onGBufferPass", t); }
        }
    }
}
