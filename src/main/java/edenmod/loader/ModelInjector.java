package edenmod.loader;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Loads mods' compiled models (data.models folders, *.model files in the game's own compiled FBXPart format, type 1,
 * one part per file) into the game's static mesh right after pack4, before the big mesh is built.
 * Part id = "<file name> FBX", part uid = that string's hashCode (use it as PartUid in descriptors).
 */
public final class ModelInjector {
    static final String FBXPART = "net.osaris.alchemist.descriptors.FBXPart";
    /** part uids declared by mods (file found) -> "mod:file" */
    public static final Map<Integer, String> DECLARED = new ConcurrentHashMap<>();
    /** part uids that really loaded */
    public static final Set<Integer> LOADED = ConcurrentHashMap.newKeySet();
    /** uid -> the game's FBXPart object */
    static final Map<Integer, Object> PARTS = new ConcurrentHashMap<>();
    static volatile int lastLoaded;
    private static volatile boolean done;

    private ModelInjector() {}

    public static String partId(String fileBase) { return fileBase.replace('_', '-').replace(' ', '-') + " FBX"; }

    /** Collects declared model uids without touching the game (also used by the descriptor check). */
    static List<Object[]> scan() {
        List<Object[]> out = new ArrayList<>();
        for (Mod m : ModManager.mods()) {
            if (m.failed) continue;
            for (String rel : m.modelDirs) {
                File dir = new File(m.dir, rel);
                File[] fs = dir.isDirectory() ? dir.listFiles((d, n) -> n.toLowerCase().endsWith(".model")) : null;
                if (fs == null) { Log.warn(m.id + ": model folder not found: " + dir); continue; }
                Arrays.sort(fs);
                for (File f : fs) {
                    String id = partId(f.getName().substring(0, f.getName().length() - 6));
                    DECLARED.put(id.hashCode(), m.id + ":" + f.getName());
                    out.add(new Object[]{m, f, id});
                }
            }
        }
        return out;
    }

    public static synchronized void onPack(String pack) {
        if (done || !"pack4".equals(pack)) return;
        done = true;
        List<Object[]> todo = scan();
        if (todo.isEmpty()) return;
        if (!GameMap.buildExact) { Log.warn("Custom models skipped: game build is not one this loader was checked against"); return; }
        try {
            Class<?> fbx = Game.cls(FBXPART);
            Class<?> oc = Game.cls(GameMap.modelClass);
            Method make = null;
            for (Method mm : oc.getDeclaredMethods()) {
                Class<?>[] p = mm.getParameterTypes();
                if (Modifier.isStatic(mm.getModifiers()) && Modifier.isPublic(mm.getModifiers()) && p.length == 6 && mm.getReturnType() == fbx
                        && p[0].getSimpleName().equals("ModelData") && p[1] == String.class && p[2] == boolean.class && p[3] == int.class && p[5] == String.class) {
                    make = mm;
                }
            }
            if (make == null) { Log.warn("Custom models skipped: part factory not found in " + GameMap.modelClass); return; }
            Class<?> sc = make.getParameterTypes()[4];
            Field fIn = sf(fbx, "in"), fV = sf(fbx, "nbVertexTotal"), fT = sf(fbx, "nbTrianglesTotal"), fTg = sf(fbx, "nbTrianglesTotalGr"), fTl = sf(fbx, "nbTrianglesTotalGl");
            Field fVB = sf(fbx, "vertexB"), fIB = sf(fbx, "indicesB"), fIBr = sf(fbx, "indicesBGr"), fIBl = sf(fbx, "indicesBGl");
            Object savedIn = fIn.get(null);
            int loaded = 0;
            try {
                for (Object[] t : todo) {
                    Mod m = (Mod) t[0]; File f = (File) t[1]; String id = (String) t[2];
                    try {
                        byte[] b = Files.readAllBytes(f.toPath());
                        ByteBuffer bb = ByteBuffer.wrap(b); // big-endian like DataInputStream
                        if (b.length < 121 || bb.get(0) != 2) { Log.warn(m.id + ": " + f.getName() + " is not a compiled type-1 model, skipped"); continue; }
                        int nV = bb.getInt(1), nT = bb.getInt(5), nTl = bb.getInt(9), nTg = bb.getInt(13);
                        long expect = 1 + 16 + 24 + 16 + 64 + (long) nV * 32 + (long) (nT + nTl + nTg) * 6;
                        if (nV <= 0 || nT <= 0 || nV > 65535 || b.length != expect) { Log.warn(m.id + ": " + f.getName() + " has a bad size (" + b.length + " bytes, expected " + expect + "), skipped"); continue; }
                        int v0 = fV.getInt(null), t0 = fT.getInt(null), tg0 = fTg.getInt(null), tl0 = fTl.getInt(null);
                        int vcap = ((Buffer) fVB.get(null)).capacity() / 8;
                        if (v0 + nV > vcap || t0 + nT > ((Buffer) fIB.get(null)).capacity() / 3
                                || tg0 + nTg > ((Buffer) fIBr.get(null)).capacity() / 3 || tl0 + nTl > ((Buffer) fIBl.get(null)).capacity() / 3) { Log.warn(m.id + ": no room left in the game's mesh buffer for " + f.getName() + ", skipped"); continue; }
                        bb.putInt(41, v0); bb.putInt(45, t0); bb.putInt(49, tg0); bb.putInt(53, tl0);
                        fIn.set(null, new DataInputStream(new ByteArrayInputStream(b)));
                        Object settings = sc.getConstructor(String.class).newInstance(id);
                        sc.getField("i").setBoolean(settings, true); // no automatic descriptor; the mod brings its own
                        Object part = make.invoke(null, null, id, true, 1, settings, "pack4");
                        int uid = id.hashCode();
                        if (part == null || fV.getInt(null) != v0 + nV) { Log.warn(m.id + ": model " + f.getName() + " did not load (vertex total " + v0 + " -> " + fV.getInt(null) + ")"); continue; }
                        applyColliders(m, f, part);
                        LOADED.add(uid);
                        PARTS.put(uid, part);
                        try { // the game also keeps pack parts by name
                            Field fy = oc.getDeclaredField("y");
                            if (Map.class.isAssignableFrom(fy.getType())) { fy.setAccessible(true); @SuppressWarnings("unchecked") Map<Object, Object> y = (Map<Object, Object>) fy.get(null); if (y != null) y.put(id, part); }
                        } catch (NoSuchFieldException ignored) {}
                        loaded++;
                        Log.info(m.id + ": loaded model " + f.getName() + " as part '" + id + "' uid " + uid + " (" + nV + " vertices, " + nT + " triangles)");
                    } catch (Throwable e) {
                        Log.error(m.id + ": could not load model " + f.getName(), e);
                    }
                }
            } finally {
                fIn.set(null, savedIn);
            }
            lastLoaded = loaded;
        } catch (Throwable t) {
            Log.error("Custom models failed (game continues without them)", t);
        }
    }

    private static Field sf(Class<?> c, String n) throws NoSuchFieldException {
        Field f = c.getDeclaredField(n);
        f.setAccessible(true);
        return f;
    }

    /**
     * Optional "<model>.colliders" text file next to the model: one "x y z" collision point per line (model units,
     * '#' comments). The game's own colliders are spheres around points placed at every mesh vertex, which would block
     * door openings and fill rooms; hand-placed points keep doorways and interiors walkable.
     */
    private static void applyColliders(Mod m, File model, Object part) {
        File cf = new File(model.getParentFile(), model.getName().substring(0, model.getName().length() - 6) + ".colliders");
        if (!cf.isFile()) return;
        try {
            Class<?> v3 = Game.cls("com.badlogic.gdx.math.Vector3");
            java.lang.reflect.Constructor<?> ctor = v3.getConstructor(float.class, float.class, float.class);
            List<Object> pts = new ArrayList<>();
            for (String line : Files.readAllLines(cf.toPath())) {
                String t = line.replaceAll("#.*", "").trim();
                if (t.isEmpty()) continue;
                String[] p = t.split("[\\s,;]+");
                if (p.length != 3) { Log.warn(m.id + ": bad line in " + cf.getName() + ": " + line); continue; }
                pts.add(ctor.newInstance(Float.parseFloat(p[0]), Float.parseFloat(p[1]), Float.parseFloat(p[2])));
            }
            Object arr = java.lang.reflect.Array.newInstance(v3, pts.size());
            for (int i = 0; i < pts.size(); i++) java.lang.reflect.Array.set(arr, i, pts.get(i));
            Game.field(part.getClass(), "collidersBase").set(part, arr);
            Log.info(m.id + ": " + cf.getName() + ": " + pts.size() + " collision points");
        } catch (Throwable t) {
            Log.error(m.id + ": could not apply " + cf.getName() + " (game's automatic collision used)", t);
        }
    }
}
