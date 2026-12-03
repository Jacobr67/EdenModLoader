package edenmod.gamecode;

import com.badlogic.gdx.Gdx;

/** Per-frame tick: the configured menu key (default F8) opens/closes the mod menu while no other game window is open. /mods always works. */
public final class ModMenu {
    private ModMenu() {}

    /** libGDX 1.12 key codes in this game build: F1 = 131 ... F8 = 138 (older libGDX used 251). */
    static int menuKey() { return edenmod.loader.Config.menuKeyCode(); }
    static String menuKeyName() { return edenmod.loader.Config.menuKeyLabel(); }
    private static boolean firstFrame = true;
    private static volatile boolean pending;
    private static int pendingFrames;

    /** /mods chat command: open as soon as the chat window is closed. */
    public static void requestOpen() { pending = true; pendingFrames = 0; }

    public static void onFrame() {
        if (firstFrame) { firstFrame = false; edenmod.loader.Log.info("Frame tick running (" + menuKeyName() + " / chat command /mods open the mod menu)"); }
        if (Gdx.input == null) return;
        net.osaris.alchemist.i.m cur = net.osaris.alchemist.i.m.m;
        if (pending) {
            if (cur == null && net.osaris.alchemist.u.Z != null) { pending = false; open(); return; }
            if (++pendingFrames > 600) { pending = false; edenmod.loader.Log.info("Mod menu: another window stayed open, /mods ignored (" + cur.getClass().getName() + ")"); }
        }
        if (!Gdx.input.isKeyJustPressed(menuKey())) return;
        if (cur instanceof ModMenuUI) { cur.e(); return; }
        if (cur != null) {                                   // another game window is open
            edenmod.loader.Log.info(menuKeyName() + " pressed while window " + cur.getClass().getName() + " is open - close it first");
            return;
        }
        if (net.osaris.alchemist.u.Z == null) { edenmod.loader.Log.info(menuKeyName() + " pressed outside a world"); return; }
        open();
    }

    private static void open() {
        edenmod.loader.Log.info("Opening the mod menu");
        net.osaris.alchemist.i.m.a(new ModMenuUI());
    }
}
