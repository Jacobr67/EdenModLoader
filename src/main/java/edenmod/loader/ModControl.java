package edenmod.loader;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Live on/off switches used by the in-game mod menu (F8).
 *  - Loaded mods can be switched live: their content (pieces, models) stays loaded so saves are always safe,
 *    but their build-menu entries are removed/re-added and code mods see ModApi.isOn(id) == false and stop their features.
 *    Remembered in mod-switches.txt (one "id=off" per line).
 *  - Mods listed in disabled-mods.txt are not loaded at all; switching them only edits disabled-mods.txt
 *    and needs a full game restart.
 */
public final class ModControl {
    private static final Set<String> OFF = ConcurrentHashMap.newKeySet();
    /** restart-pending choices for hard switches: id -> wanted on/off */
    private static final Map<String, Boolean> PENDING = new ConcurrentHashMap<>();
    static volatile File switchesFile;

    private ModControl() {}

    static void init(Config cfg) {
        switchesFile = new File(cfg.home, "mod-switches.txt");
        if (!switchesFile.isFile()) return;
        try {
            for (String line : Files.readAllLines(switchesFile.toPath(), StandardCharsets.UTF_8)) {
                String t = line.trim();
                if (t.isEmpty() || t.startsWith("#") || !t.contains("=")) continue;
                String id = t.substring(0, t.indexOf('=')).trim().toLowerCase();
                if (t.substring(t.indexOf('=') + 1).trim().equalsIgnoreCase("off")) OFF.add(id);
            }
            if (!OFF.isEmpty()) Log.info("Switched off in the mod menu (content stays loaded): " + OFF);
        } catch (Exception e) { Log.error("Could not read mod-switches.txt", e); }
    }

    public static boolean isOn(String id) { return id != null && !OFF.contains(id.toLowerCase()); }


    /** Rows for the menu: {id, name, version, state, note}. state: on, off, failed, restart-on, restart-off */
    public static List<String[]> rows() {
        List<String[]> out = new ArrayList<>();
        for (Mod m : ModManager.mods()) {
            String st = m.failed ? "failed" : isOn(m.id) ? "on" : "off";
            if (PENDING.containsKey(m.id)) st = PENDING.get(m.id) ? "restart-on" : "restart-off";
            out.add(new String[]{m.id, m.name, m.version, st, m.failed ? m.failReason : (m.description == null ? "" : m.description)});
        }
        for (Mod m : ModManager.HARD_DISABLED) {
            boolean want = PENDING.getOrDefault(m.id, false);
            out.add(new String[]{m.id, m.name, m.version, want ? "restart-on" : "restart-off", "Listed in disabled-mods.txt (not loaded this session)"});
        }
        return out;
    }

    /** Toggle from the menu. Returns a short message for the player. Must be called on the game thread. */
    public static synchronized String toggle(String id) {
        Mod loaded = null, hard = null;
        for (Mod m : ModManager.mods()) if (m.id.equals(id)) loaded = m;
        for (Mod m : ModManager.HARD_DISABLED) if (m.id.equals(id)) hard = m;
        try {
            if (hard != null) {
                boolean want = !PENDING.getOrDefault(id, false);
                PENDING.put(id, want);
                setHardDisabled(id, !want);
                return hard.name + (want ? " will be ON" : " stays OFF") + " after a full game restart";
            }
            if (loaded == null) return "Unknown mod " + id;
            if (loaded.failed) return loaded.name + " failed to load - see logs\\status.txt";
            boolean nowOn = !isOn(id);
            if (nowOn) OFF.remove(id); else OFF.add(id);
            saveSwitches();
            MenuInjector.rebuild();
            Log.info("Mod menu: " + loaded + " switched " + (nowOn ? "ON" : "OFF") + " live");
            Status.write();
            return loaded.name + " is now " + (nowOn ? "ON" : "OFF") + (loaded.menuFiles.isEmpty() ? "" : " (build menu updated)");
        } catch (Throwable t) {
            Log.error("Mod menu toggle failed for " + id, t);
            return "Could not switch " + id + " - see logs";
        }
    }

    private static void saveSwitches() throws Exception {
        List<String> lines = new ArrayList<>();
        lines.add("# Written by the in-game mod menu (F8). id=off means: content stays loaded (saves are safe) but the mod's");
        lines.add("# build-menu entries and features are switched off. Delete a line (or set =on) to switch it back on.");
        for (String id : new TreeSet<>(OFF)) lines.add(id + "=off");
        Files.write(switchesFile.toPath(), lines, StandardCharsets.UTF_8);
    }

    private static void setHardDisabled(String id, boolean disabled) throws Exception {
        File f = ModManager.disabledFile;
        List<String> lines = f != null && f.isFile() ? new ArrayList<>(Files.readAllLines(f.toPath(), StandardCharsets.UTF_8)) : new ArrayList<>();
        lines.removeIf(l -> l.trim().equalsIgnoreCase(id));
        if (disabled) lines.add(id);
        Files.write(f.toPath(), lines, StandardCharsets.UTF_8);
        Log.info("Mod menu: " + id + (disabled ? " kept in" : " removed from") + " disabled-mods.txt (needs restart)");
    }
}
