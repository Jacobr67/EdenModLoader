package edenmod.loader;

import java.io.File;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

/** logs/status.txt: a short human-readable summary of the last run. */
public final class Status {
    static volatile File file;
    static volatile String hooks = "none yet";

    private Status() {}

    public static synchronized void write() {
        if (file == null) return;
        try (PrintWriter w = new PrintWriter(file, StandardCharsets.UTF_8)) {
            w.println("Eden Mod Loader " + Agent.VERSION + " - status at " + LocalDateTime.now().withNano(0));
            w.println("Loader jar folder: " + BuildHome.base + "   data folder in use (mods, logs, switches): " + BuildHome.chosen);
            w.println("Game jar: " + GameMap.gameJar);
            w.println("EdenLoader: " + Agent.edenLoaderStatus);
            w.println("Game build: " + GameMap.gameHash + (GameMap.buildAccepted ? " (accepted)" : " (NOT accepted - mods inactive)"));
            w.println("Hooks: " + hooks);
            w.println("Build menu hook ready: " + GameMap.menuReady + ", descriptor hook ready: " + GameMap.contentReady);
            w.println("Mod descriptors added last time: " + DescriptorInjector.lastAdded);
            w.println("Build menu pieces added last time: " + MenuInjector.lastAdded + " (skipped " + MenuInjector.lastSkipped + ")");
            w.println("Custom models loaded: " + ModelInjector.lastLoaded + " of " + ModelInjector.DECLARED.size());
            w.println("Mod menu (" + Config.menuKeyLabel() + " or chat /mods): " + (GameMap.appClass != null ? "ready" : "not available"));
            w.println("Hooks for code mods (ModApi.hookReady): " + GameMap.hooksReady());
            w.println("Code mods: " + ModManager.codeMods().length);
            w.println("Mods:");
            for (Mod m : ModManager.mods()) w.println("  " + m + (m.failed ? "  FAILED: " + m.failReason : (ModControl.isOn(m.id) ? "  OK" : "  OK, switched OFF in the mod menu") + (m.failReason != null ? " (" + m.failReason + ")" : "")));
            for (Mod m : ModManager.HARD_DISABLED) w.println("  " + m + "  not loaded (disabled-mods.txt)");
            w.println("Log file: " + Log.file());
        } catch (Exception ignored) {}
    }
}
