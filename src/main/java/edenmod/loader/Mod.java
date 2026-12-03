package edenmod.loader;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** One mod folder with a mod.json manifest. */
public final class Mod {
    public final File dir;
    public final String id, name, version, entrypoint;
    public final int loaderApi;
    public final List<String> gameBuilds = new ArrayList<>();
    public final List<String> loadAfter = new ArrayList<>();
    public final List<String> menuFiles = new ArrayList<>();
    public final List<String> descriptorDirs = new ArrayList<>();
    public final List<String> modelDirs = new ArrayList<>();
    public final String description;
    public final boolean singleplayerOnly;
    public volatile boolean failed;
    public volatile String failReason;
    public Object instance; // optional entrypoint instance (edenmod.api.EdenMod)

    // per-hook switches for code mods: an exception in one callback turns only that callback off
    public static final int H_FRAME = 1, H_USE = 2, H_UPDATE = 4, H_MATRIX = 8, H_PLACEMENT = 16, H_NEIGHBOURS = 32, H_CHAT = 64, H_FRAME_END = 128, H_CAMERA = 256, H_VEHICLE = 512, H_GBUFFER = 1024;
    private volatile int hooksOff;
    public boolean hookOff(int h) { return (hooksOff & h) != 0; }
    public synchronized void hookFailed(int h, String what, Throwable t) {
        hooksOff |= h;
        Log.error("Mod '" + id + "': " + what + " failed, that callback is off for this session (the rest of the mod keeps running)", t);
        failReason = (failReason == null ? "" : failReason + "; ") + what + " off after an error";
        Status.write();
    }

    Mod(File dir, Map<String, Object> m) {
        this.dir = dir;
        id = req(m, "id");
        name = MiniJson.str(m, "name") == null ? id : MiniJson.str(m, "name");
        version = MiniJson.str(m, "version") == null ? "0" : MiniJson.str(m, "version");
        entrypoint = MiniJson.str(m, "entrypoint");
        Number api = MiniJson.num(m, "loaderApi");
        loaderApi = api == null ? 1 : api.intValue();
        singleplayerOnly = MiniJson.bool(m, "singleplayerOnly", false);
        description = MiniJson.str(m, "description");
        addAll(gameBuilds, m.get("gameBuild"));
        addAll(loadAfter, m.get("loadAfter"));
        addAll(loadAfter, m.get("dependencies"));
        Map<String, Object> data = MiniJson.obj(m.get("data"));
        if (data != null) {
            addAll(menuFiles, data.get("menu"));
            addAll(descriptorDirs, data.get("descriptors"));
            addAll(modelDirs, data.get("models"));
        }
        if (!id.matches("[a-z0-9_\\-]{1,40}")) throw new IllegalArgumentException("mod id must be lowercase letters, digits, _ or - : " + id);
    }

    private static String req(Map<String, Object> m, String k) {
        String v = MiniJson.str(m, k);
        if (v == null || v.isBlank()) throw new IllegalArgumentException("mod.json is missing \"" + k + "\"");
        return v.trim();
    }

    private static void addAll(List<String> out, Object o) {
        if (o instanceof String) out.add((String) o);
        List<Object> l = MiniJson.arr(o);
        if (l != null) for (Object x : l) if (x != null) out.add(String.valueOf(x));
    }

    public void fail(String why, Throwable t) {
        failed = true;
        failReason = why;
        Log.error("Mod '" + id + "' disabled: " + why, t);
    }

    @Override public String toString() { return name + " " + version + " (" + id + ")"; }
}
