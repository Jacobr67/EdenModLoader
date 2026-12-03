package edenmod.loader;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Game-bound helper classes of the loader itself (the F8 mod menu window) are compiled against this exact game build and stored in
 * the loader jar as .bin files, one folder per known build (gamecode/ for the 2026-11-30 build, gamecode-4d5b6abb/ for the
 * 2026-12-02 beta), so nothing tries to load them unless the build hash matches and only the set made for that build is used.
 */
public final class GameCode {
    private static volatile ClassLoader cl;
    private static volatile boolean failed;
    private static final Map<String, Method> METHODS = new ConcurrentHashMap<>();

    private GameCode() {}

    public static boolean ready() {
        if (cl != null) return true;
        if (failed || !GameMap.buildExact || GameMap.gameLoader == null) return false;
        synchronized (GameCode.class) {
            if (cl == null && !failed) {
                final String dir = Config.gameCodeDir(GameMap.gameHash);
                if (dir == null) { failed = true; Log.warn("No mod menu classes for game build " + GameMap.gameHash + ", F8 menu off"); return false; }
                cl = new ClassLoader("edenmod-gamecode", GameMap.gameLoader) {
                    @Override protected Class<?> findClass(String name) throws ClassNotFoundException {
                        if (!name.startsWith("edenmod.gamecode.")) throw new ClassNotFoundException(name);
                        try (InputStream in = GameCode.class.getClassLoader().getResourceAsStream(dir + "/" + name.substring(17).replace('.', '/') + ".bin")) {
                            if (in == null) throw new ClassNotFoundException(name);
                            byte[] b = in.readAllBytes();
                            return defineClass(name, b, 0, b.length);
                        } catch (java.io.IOException e) { throw new ClassNotFoundException(name, e); }
                    }
                };
            }
        }
        return true;
    }

    /** Calls a public static method of edenmod.gamecode.<cls>. Errors are logged once per method and disable it. */
    public static Object call(String cls, String method, Class<?>[] types, Object... args) {
        if (!ready()) return null;
        String key = cls + "." + method;
        Method m = METHODS.get(key);
        try {
            if (m == null) {
                m = Class.forName("edenmod.gamecode." + cls, true, cl).getMethod(method, types);
                METHODS.put(key, m);
            }
            return m.invoke(null, args);
        } catch (Throwable t) {
            Throwable c = t instanceof java.lang.reflect.InvocationTargetException ? t.getCause() : t;
            Log.error("Mod helper " + key + " failed", c);
            if (!(t instanceof java.lang.reflect.InvocationTargetException)) failed = true;
            throw new RuntimeException(c);
        }
    }
}
