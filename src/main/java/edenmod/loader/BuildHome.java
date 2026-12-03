package edenmod.loader;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Picks the folder that holds loader.properties, mods\, logs\, disabled-mods.txt and mod-switches.txt for THIS game build.
 * The agent jar (and launch.vbs) stay where they are; only the data folder changes, so no launch option has to change.
 *
 * Built in: the Steam beta build (hash 4d5b6abb...) uses the folder "EdenMods [BETA]" next to the loader folder.
 * Override or extend with an optional file build-homes.txt next to EdenModLoader.jar, one line per build:
 *     <game jar sha256 or its first 8+ characters> = <folder, absolute or relative to the loader folder>
 *     <hash> = .          (use the loader folder itself for that build)
 * If the chosen folder does not exist, the loader folder is used (nothing breaks, mods of the other build just stay off).
 * Never throws.
 */
final class BuildHome {
    static final String BETA_HASH = "4d5b6abbbc2ae7a9a9ae0f150735ffbf01d37e331d906f701e791110d801d976";
    static final String BETA_FOLDER = "EdenMods [BETA]";

    /** What happened, for the log. */
    static volatile String note = "";
    static volatile String gameHash;
    static volatile File base;
    static volatile File chosen;

    private BuildHome() {}

    static File choose(File baseFolder) {
        base = baseFolder; chosen = baseFolder;
        try {
            File jar = findGameJar();
            if (jar == null) { note = "game jar not found yet, using the loader folder"; return baseFolder; }
            String hash = sha256(jar);
            gameHash = hash;
            String target = null;
            File custom = new File(baseFolder, "build-homes.txt");
            if (custom.isFile()) {
                for (String line : Files.readAllLines(custom.toPath(), StandardCharsets.UTF_8)) {
                    String t = line.trim();
                    if (t.isEmpty() || t.startsWith("#") || !t.contains("=")) continue;
                    String k = t.substring(0, t.indexOf('=')).trim().toLowerCase(Locale.ROOT);
                    String v = t.substring(t.indexOf('=') + 1).trim();
                    if (k.length() >= 8 && hash.startsWith(k) && !v.isEmpty()) target = v;
                }
            }
            if (target == null && hash.equals(BETA_HASH)) {
                File parent = baseFolder.getParentFile();
                target = new File(parent == null ? baseFolder : parent, BETA_FOLDER).getPath();
            }
            if (target == null || target.equals(".")) { note = "game build " + hash.substring(0, 8) + ": using the loader folder"; return baseFolder; }
            File f = new File(target);
            if (!f.isAbsolute()) f = new File(baseFolder, target);
            if (!f.isDirectory()) { note = "game build " + hash.substring(0, 8) + " should use " + f + " but that folder does not exist: using the loader folder"; return baseFolder; }
            chosen = f;
            note = "game build " + hash.substring(0, 8) + ": using folder " + f;
            return f;
        } catch (Throwable t) {
            note = "folder choice failed (" + t + "), using the loader folder";
            return baseFolder;
        }
    }

    private static File findGameJar() {
        String dir = System.getProperty("user.dir", ".");
        List<File> c = new ArrayList<>();
        c.add(new File(dir, "AlchemistPGjar"));
        c.add(new File(dir, "AlchemistPG.jar"));
        String cp = System.getProperty("java.class.path", "");
        for (String e : cp.split(File.pathSeparator)) {
            if (e.isEmpty()) continue;
            String n = new File(e).getName().toLowerCase(Locale.ROOT);
            if (n.equals("alchemistpgjar") || n.equals("alchemistpg.jar")) { File f = new File(e); c.add(f.isAbsolute() ? f : new File(dir, e)); }
        }
        for (File f : c) if (f.isFile()) return f;
        return null;
    }

    static String sha256(File f) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (InputStream in = Files.newInputStream(f.toPath())) {
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
        }
        StringBuilder sb = new StringBuilder();
        for (byte b : md.digest()) sb.append(String.format("%02x", b));
        return sb.toString();
    }
}
