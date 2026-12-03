package edenmod.loader;

import java.io.File;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ModManager {
    public static final int LOADER_API = 5;
    private static volatile Mod[] CODE_MODS = new Mod[0];
    private static final List<Mod> MODS = new ArrayList<>();
    /** Mods listed in disabled-mods.txt: not loaded at all this session (shown in the mod menu as 'needs restart'). */
    static final List<Mod> HARD_DISABLED = new ArrayList<>();
    static volatile File disabledFile;
    private static volatile boolean entrypointsLoaded;

    private ModManager() {}

    public static List<Mod> mods() { return MODS; }

    /** Mods with a loaded edenmod.api.EdenMod entry point, in load order (empty until the entry points are loaded). */
    public static Mod[] codeMods() { return CODE_MODS; }

    static void discover(Config cfg) {
        Set<String> disabled = new HashSet<>();
        File dis = new File(cfg.home, "disabled-mods.txt");
        disabledFile = dis;
        if (dis.isFile()) {
            try {
                for (String line : Files.readAllLines(dis.toPath(), StandardCharsets.UTF_8)) {
                    String t = line.trim();
                    if (!t.isEmpty() && !t.startsWith("#")) disabled.add(t.toLowerCase());
                }
            } catch (Exception e) { Log.error("Could not read disabled-mods.txt", e); }
        }
        cfg.modsDir.mkdirs();
        File[] dirs = cfg.modsDir.listFiles(File::isDirectory);
        if (dirs == null) dirs = new File[0];
        java.util.Arrays.sort(dirs);
        Map<String, Mod> byId = new LinkedHashMap<>();
        for (File d : dirs) {
            String n = d.getName();
            if (n.startsWith("_") || n.startsWith(".")) { Log.info("Skipping disabled folder mods\\" + n); continue; }
            File mj = new File(d, "mod.json");
            if (!mj.isFile()) { Log.warn("Folder mods\\" + n + " has no mod.json, skipped"); continue; }
            try {
                Mod m = new Mod(d, MiniJson.obj(MiniJson.parse(new String(Files.readAllBytes(mj.toPath()), StandardCharsets.UTF_8))));
                if (disabled.contains(m.id)) { Log.info("Mod " + m + " is listed in disabled-mods.txt, skipped"); HARD_DISABLED.add(m); continue; }
                if (byId.containsKey(m.id)) { Log.warn("Duplicate mod id '" + m.id + "' in mods\\" + n + ", skipped"); continue; }
                if (m.loaderApi > LOADER_API) { Log.warn("Mod " + m + " needs loader API " + m.loaderApi + " (this loader has " + LOADER_API + "), skipped"); continue; }
                byId.put(m.id, m);
            } catch (Exception e) {
                Log.error("Could not read mods\\" + n + "\\mod.json, skipped", e);
            }
        }
        // order: dependencies first, then alphabetical
        List<String> ids = new ArrayList<>(byId.keySet());
        Collections.sort(ids);
        Set<String> done = new HashSet<>(), visiting = new HashSet<>();
        for (String id : ids) order(id, byId, done, visiting);
        for (Mod m : MODS) Log.info("Mod found: " + m + " from " + m.dir);
        if (MODS.isEmpty()) Log.info("No mods found in " + cfg.modsDir);
    }

    private static void order(String id, Map<String, Mod> byId, Set<String> done, Set<String> visiting) {
        if (done.contains(id)) return;
        Mod m = byId.get(id);
        if (m == null) return;
        if (!visiting.add(id)) { Log.warn("Dependency cycle at mod '" + id + "'"); return; }
        for (String dep : m.loadAfter) {
            if (!byId.containsKey(dep)) { Log.warn("Mod " + m + " needs '" + dep + "' which is not installed; it will still load but may not work"); continue; }
            order(dep, byId, done, visiting);
        }
        visiting.remove(id);
        done.add(id);
        MODS.add(m);
    }

    /** Called once the game's classloader is known: checks game build per mod and loads optional code entry points. */
    public static synchronized void loadEntrypointsOnce() {
        if (entrypointsLoaded) return;
        entrypointsLoaded = true;
        for (Mod m : MODS) {
            if (!m.gameBuilds.isEmpty() && GameMap.gameHash != null && !m.gameBuilds.contains("any")
                    && m.gameBuilds.stream().noneMatch(h -> h.toLowerCase().replace("sha256:", "").equals(GameMap.gameHash))) {
                m.fail("made for a different game build (game " + GameMap.gameHash.substring(0, 12) + "...)", null);
                continue;
            }
            if (m.entrypoint == null || m.entrypoint.isBlank()) continue;
            try {
                List<URL> urls = new ArrayList<>();
                File[] jars = m.dir.listFiles((d, n) -> n.toLowerCase().endsWith(".jar"));
                if (jars != null) for (File j : jars) urls.add(j.toURI().toURL());
                ClassLoader cl = new URLClassLoader("mod-" + m.id, urls.toArray(new URL[0]), GameMap.gameLoader);
                Class<?> c = Class.forName(m.entrypoint, true, cl);
                Object inst = c.getDeclaredConstructor().newInstance();
                if (!(inst instanceof edenmod.api.EdenMod)) { m.fail("entry point " + m.entrypoint + " does not implement edenmod.api.EdenMod", null); continue; }
                m.instance = inst;
                List<Mod> code = new ArrayList<>(java.util.Arrays.asList(CODE_MODS));
                code.add(m);
                CODE_MODS = code.toArray(new Mod[0]);
                Log.info("Loaded code entry point " + m.entrypoint + " for " + m);
            } catch (Throwable t) {
                m.fail("could not load entry point " + m.entrypoint, t);
            }
        }
    }
}
