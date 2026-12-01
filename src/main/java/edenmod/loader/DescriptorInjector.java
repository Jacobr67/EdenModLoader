package edenmod.loader;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Hashtable;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Adds mods' JSON descriptors (same format as the game's commons/json/events/descriptors) to the game registry. */
public final class DescriptorInjector {
    /** "modid:file" -> uid, stable between runs. */
    static final Map<String, Integer> MOD_UIDS = new ConcurrentHashMap<>();
    static volatile int lastAdded;

    private DescriptorInjector() {}

    /** uid given to a mod's descriptor file (without .json), or null if it was not added. */
    public static Integer uidOf(String modId, String base) { return MOD_UIDS.get(modId + ":" + base); }

    public static int stableUid(String modId, String base) {
        int h = ("edenmod:" + modId + ":" + base).hashCode();
        return (h & 0x1FFFFFFF) | 0x20000000; // always 0x20000000..0x3FFFFFFF: far from built-in ids
    }

    public static void run() throws Exception {
        if (!GameMap.contentReady || GameMap.gameLoader == null) return;
        ModelInjector.scan(); // knows which mod models exist even if the model hook did not run
        Object reg = Game.registry();
        if (reg == null) { Log.warn("Descriptor registry not created yet; skipping mod descriptors"); return; }
        Hashtable<String, Object> byName = Game.byName(reg);
        Object[] maps = Game.idMaps(reg, byName);
        if (maps == null) { Log.warn("Could not identify the descriptor id map; skipping mod descriptors"); return; }
        Object gson = null;
        java.util.List<Object> all = null;
        for (java.lang.reflect.Field fl : Game.cls(GameMap.registryClass).getDeclaredFields()) {
            if (fl.getType() == java.util.ArrayList.class && !java.lang.reflect.Modifier.isStatic(fl.getModifiers())) {
                if (all != null) { all = null; break; }
                fl.setAccessible(true);
                @SuppressWarnings("unchecked") java.util.List<Object> l = (java.util.List<Object>) fl.get(reg);
                all = l;
            }
        }
        Class<?> edClass = Game.cls(Game.EVENT_DESCRIPTOR);
        int added = 0;
        for (Mod m : ModManager.mods()) {
            if (m.failed) continue;
            for (String rel : m.descriptorDirs) {
                File dir = new File(m.dir, rel);
                File[] files = dir.isDirectory() ? dir.listFiles((d, n) -> n.toLowerCase().endsWith(".json")) : null;
                if (files == null) { Log.warn(m.id + ": descriptor folder not found: " + dir); continue; }
                Arrays.sort(files);
                for (File f : files) {
                    String base = f.getName().substring(0, f.getName().length() - 5);
                    try {
                        if (gson == null) gson = Game.gson();
                        Object d = Game.fromJson(gson, new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8), edClass);
                        int uid = stableUid(m.id, base);
                        Game.field(edClass, "uid").setInt(d, uid);
                        Object main = Game.field(edClass, "main").get(d);
                        int partUid = main == null ? 0 : Game.field(main.getClass(), "partUid").getInt(main);
                        if (ModelInjector.DECLARED.containsKey(partUid) && !ModelInjector.LOADED.contains(partUid)) {
                            Log.warn(m.id + ": " + base + " uses model " + ModelInjector.DECLARED.get(partUid) + " which did not load, piece skipped");
                            continue;
                        }
                        int behaviour = main == null ? 0 : Game.field(main.getClass(), "customBehaviourId").getInt(main);
                        Object modPart = ModelInjector.PARTS.get(partUid);
                        if (modPart != null && behaviour != 0) Game.field(modPart.getClass(), "baseBehaviourId").setInt(modPart, behaviour); // like the game's own parts
                        String key = "edenmod_" + m.id + "_" + base;
                        Object existing = Game.idGet(maps[0], uid);
                        if (existing != null && !key.equals(keyOf(byName, existing))) {
                            Log.warn(m.id + ": uid " + uid + " for " + base + " is already used by '" + Game.nameOf(existing) + "', skipped");
                            continue;
                        }
                        Game.idPut(maps[0], uid, d);
                        byName.put(key, d);
                        if (maps[1] != null) Game.idPut(maps[1], uid, key);
                        if (all != null && !all.contains(d)) all.add(d);
                        MOD_UIDS.put(m.id + ":" + base, uid);
                        added++;
                    } catch (Throwable t) {
                        Log.error(m.id + ": could not add descriptor " + f.getName(), t);
                    }
                }
            }
        }
        lastAdded = added;
        if (added > 0) Log.info("Added " + added + " mod descriptor(s) to the game registry");
    }

    private static String keyOf(Hashtable<String, Object> byName, Object v) {
        for (Map.Entry<String, Object> e : byName.entrySet()) if (e.getValue() == v) return e.getKey();
        return null;
    }
}
