package edenmod.loader;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.HashSet;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;

public final class Config {
    /** Game builds this loader version was checked against (SHA-256 of AlchemistPGjar): hash, name, folder of the F8 menu classes
     *  compiled for that build. The game re-letters some obfuscated classes between builds, so each build gets its own set. */
    public static final String[][] KNOWN_BUILDS = {
        {"be41d0ea44900656b1d3a60fe7a11c987a99dfae6a1a53f04749ef7200669d46", "game build installed 2026-11-30 (v1.11)", "gamecode"},
        {"4d5b6abbbc2ae7a9a9ae0f150735ffbf01d37e331d906f701e791110d801d976", "Steam beta buildid 27088052, jar 2026-12-02", "gamecode-4d5b6abb"},
    };

    /** Resource folder of the F8 menu classes for a known build, or null (menu off) for builds only listed in loader.properties. */
    public static String gameCodeDir(String hash) {
        for (String[] k : KNOWN_BUILDS) if (k[0].equalsIgnoreCase(hash)) return k[2];
        return null;
    }

    /** libGDX 1.12 key code for F8 in this game build (F1=131 … F12=142). */
    public static final int DEFAULT_MENU_KEY = 138;
    public static final String DEFAULT_MENU_KEY_NAME = "F8";

    /** Latest constructed config (set in the constructor). Used by the in-game menu. */
    public static volatile Config current;

    public final File home;
    public final File modsDir;
    public final File logsDir;
    public final File backupsDir;
    public final boolean strictVersion;
    public final boolean backupSaves;
    public final int backupKeep;
    public final int logKeep;
    public final boolean dumpRegistry;
    public final Set<String> extraKnownBuilds = new HashSet<>();
    /** auto = start with EdenLoader when its jar is in the game folder; off = always use the Steam exe path; on = prefer EdenLoader (fall back if missing). */
    public final String edenloader;
    public final int menuKey;
    public final String menuKeyName;

    Config(File home) {
        this.home = home;
        Properties p = new Properties();
        File f = new File(home, "loader.properties");
        if (f.isFile()) {
            try (InputStream in = new FileInputStream(f)) { p.load(in); } catch (Exception ignored) {}
        }
        modsDir = resolve(p.getProperty("modsDir", "mods"));
        logsDir = resolve(p.getProperty("logsDir", "logs"));
        backupsDir = resolve(p.getProperty("backupsDir", "backups"));
        strictVersion = Boolean.parseBoolean(p.getProperty("strictVersion", "true").trim());
        backupSaves = Boolean.parseBoolean(p.getProperty("backupSaves", "true").trim());
        backupKeep = parseInt(p.getProperty("backupKeep", "5"), 5);
        logKeep = parseInt(p.getProperty("logKeep", "10"), 10);
        dumpRegistry = Boolean.parseBoolean(p.getProperty("dumpRegistry", "true").trim());
        for (String s : p.getProperty("extraKnownBuilds", "").split("[,; ]+")) if (!s.isBlank()) extraKnownBuilds.add(s.trim().toLowerCase(Locale.ROOT));
        edenloader = parseEdenloader(p.getProperty("edenloader", "auto"));
        int[] key = parseMenuKey(p.getProperty("menuKey", DEFAULT_MENU_KEY_NAME));
        menuKey = key[0];
        menuKeyName = key[1] != 0 ? ("F" + key[1]) : ("key " + key[0]);
        current = this;
    }

    private File resolve(String path) {
        File f = new File(path.trim());
        return f.isAbsolute() ? f : new File(home, path.trim());
    }

    private static int parseInt(String s, int d) { try { return Integer.parseInt(s.trim()); } catch (Exception e) { return d; } }

    static String parseEdenloader(String raw) {
        if (raw == null) return "auto";
        String v = raw.trim().toLowerCase(Locale.ROOT);
        if ("off".equals(v) || "false".equals(v) || "no".equals(v)) return "off";
        if ("on".equals(v) || "true".equals(v) || "yes".equals(v) || "force".equals(v)) return "on";
        return "auto";
    }

    /**
     * Parse menuKey=F8 / f7 / 138. Returns {libGDX key code, function-key number or 0}.
     * Unknown values fall back to F8.
     */
    public static int[] parseMenuKey(String raw) {
        if (raw == null || raw.isBlank()) return new int[]{DEFAULT_MENU_KEY, 8};
        String v = raw.trim().toUpperCase(Locale.ROOT);
        if (v.startsWith("KEY")) v = v.substring(3).trim();
        if (v.matches("F([1-9]|1[012])")) {
            int n = Integer.parseInt(v.substring(1));
            return new int[]{130 + n, n};
        }
        try {
            int code = Integer.parseInt(v);
            if (code >= 0 && code <= 255) {
                int fn = (code >= 131 && code <= 142) ? (code - 130) : 0;
                return new int[]{code, fn};
            }
        } catch (NumberFormatException ignored) {}
        return new int[]{DEFAULT_MENU_KEY, 8};
    }

    public static int menuKeyCode() {
        Config c = current;
        return c == null ? DEFAULT_MENU_KEY : c.menuKey;
    }

    public static String menuKeyLabel() {
        Config c = current;
        return c == null ? DEFAULT_MENU_KEY_NAME : c.menuKeyName;
    }

    public String knownBuildName(String hash) {
        for (String[] k : KNOWN_BUILDS) if (k[0].equalsIgnoreCase(hash)) return k[1];
        if (hash != null && extraKnownBuilds.contains(hash.toLowerCase(Locale.ROOT))) return "listed in loader.properties";
        return null;
    }
}
