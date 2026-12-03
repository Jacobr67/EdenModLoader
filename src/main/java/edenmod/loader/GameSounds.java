package edenmod.loader;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Loader 0.9.0: puts mods' own sound files into free slots of the game's sound table (exact build only), so game code
 * that plays sounds by number can play them, e.g. a land vehicle's engine bank (4 looping layers at slots 49+bank ..
 * 52+bank). Slots 108..127 are unused by the game; they are handed out first come, first served, never twice.
 */
public final class GameSounds {
    private GameSounds() {}
    static final int FIRST = 108, LAST = 127;
    private static final Map<String, Integer> GIVEN = new ConcurrentHashMap<>();
    private static final boolean[] TAKEN = new boolean[128];

    /** loads the files into consecutive free slots; returns the first slot, or -1 (logged). Same files again: same slot. */
    public static synchronized int add(String modId, File... files) {
        if (files == null || files.length == 0) return -1;
        StringBuilder key = new StringBuilder(modId);
        for (File f : files) key.append('|').append(f.getAbsolutePath());
        Integer had = GIVEN.get(key.toString());
        if (had != null) return had;
        if (!GameMap.buildExact || GameMap.gameLoader == null) { Log.warn(modId + ": game sounds need the exact game build, not added"); return -1; }
        try {
            Class<?> soundCls = Class.forName("com.badlogic.gdx.audio.Sound", false, GameMap.gameLoader);
            Field tf = Class.forName("net.osaris.alchemist.aj", true, GameMap.gameLoader).getField("n");
            Object[] table = (Object[]) tf.get(null);
            if (table == null || table.length != 128 || table.getClass().getComponentType() != soundCls) { Log.warn(modId + ": game sound table not recognised, sounds not added"); return -1; }
            int start = -1;
            for (int s = FIRST; s + files.length - 1 <= LAST && start < 0; s++) {
                boolean free = true;
                for (int i = 0; i < files.length; i++) if (TAKEN[s + i] || table[s + i] != null) { free = false; break; }
                if (free) start = s;
            }
            if (start < 0) { Log.warn(modId + ": no " + files.length + " free game sound slots left, sounds not added"); return -1; }
            Class<?> gdx = Class.forName("com.badlogic.gdx.Gdx", true, GameMap.gameLoader);
            Object audio = gdx.getField("audio").get(null), fs = gdx.getField("files").get(null);
            if (audio == null || fs == null) { Log.warn(modId + ": audio not ready yet, call addGameSounds again later"); return -1; }
            Method absolute = fs.getClass().getMethod("absolute", String.class);
            Method newSound = null;
            for (Method m : audio.getClass().getMethods()) if (m.getName().equals("newSound") && m.getParameterCount() == 1) newSound = m;
            if (newSound == null) { Log.warn(modId + ": audio.newSound not found"); return -1; }
            Object[] loaded = new Object[files.length];
            for (int i = 0; i < files.length; i++) {
                if (!files[i].isFile()) { Log.warn(modId + ": sound file not found: " + files[i]); return -1; }
                loaded[i] = newSound.invoke(audio, absolute.invoke(fs, files[i].getAbsolutePath()));
            }
            for (int i = 0; i < files.length; i++) { table[start + i] = loaded[i]; TAKEN[start + i] = true; }
            GIVEN.put(key.toString(), start);
            Log.info(modId + ": " + files.length + " sound(s) added to game sound slots " + start + ".." + (start + files.length - 1));
            return start;
        } catch (Throwable t) {
            Log.error(modId + ": could not add game sounds", t);
            return -1;
        }
    }
}
