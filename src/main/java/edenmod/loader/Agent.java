package edenmod.loader;

import java.io.File;
import java.io.InputStream;
import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.ProtectionDomain;
import java.util.ArrayList;
import java.util.List;

/** Java agent entry (-javaagent:EdenModLoader.jar). Never lets an error escape into the game. */
public final class Agent {
    public static final String VERSION = "0.9.6";
    private static Config cfg;

    /** EdenLoader.jar is in the game folder (user.dir). */
    static volatile boolean edenLoaderJarPresent;
    /** Their main is actually running (combined launch). */
    static volatile boolean edenLoaderActive;
    /** Human-readable line for status.txt / logs. */
    static volatile String edenLoaderStatus = "not checked yet";

    private Agent() {}

    public static void premain(String args, Instrumentation inst) {
        try {
            File jar = new File(Agent.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            File base = jar.getParentFile();
            File home = BuildHome.choose(base);
            cfg = new Config(home);
            Log.init(cfg.logsDir, cfg.logKeep);
            Log.info("Folder choice: " + BuildHome.note);
            detectEdenLoader(cfg);
            Log.info("Eden Mod Loader " + VERSION + " starting. Java " + System.getProperty("java.version")
                    + ", game folder " + System.getProperty("user.dir") + ", loader folder " + home
                    + ", menu key " + Config.menuKeyLabel()
                    + ", " + edenLoaderStatus);
            if (new File(home, "DISABLED").exists() || new File(base, "DISABLED").exists()) { Log.info("DISABLED file found - not doing anything"); return; }
            Status.file = new File(cfg.logsDir, "status.txt");
            Dumper.enabled = cfg.dumpRegistry;
            Dumper.dir = cfg.logsDir;
            ModManager.discover(cfg);
            ModControl.init(cfg);
            Status.write();
            Backup.startAsync(cfg);
            if (ModManager.mods().isEmpty()) { Log.info("No mods to load - game will run unmodified"); return; }
            inst.addTransformer(new Transformer(), false);
            Log.info("Waiting for the game classes...");
        } catch (Throwable t) {
            Log.error("Loader failed to start; the game runs without mods", t);
        }
    }

    /**
     * Detect official EdenLoader without loading game classes. Looking at the game folder and the
     * JVM command line is enough; we never Class.forName a net.osaris.* type here.
     */
    static void detectEdenLoader(Config cfg) {
        String dir = System.getProperty("user.dir", "");
        File jar = new File(dir, "EdenLoader.jar");
        edenLoaderJarPresent = jar.isFile();
        String cmd = System.getProperty("sun.java.command", "");
        String cp = System.getProperty("java.class.path", "");
        // Their main, or a combined java -cp ...EdenLoader.jar launch from the game folder.
        boolean mainIsTheirs = containsIgnoreCase(cmd, "net.eden.loader.EdenLoader")
                || (edenLoaderJarPresent && containsIgnoreCase(cp, "EdenLoader.jar"));
        String mode = cfg == null ? "auto" : cfg.edenloader;
        if ("off".equals(mode)) {
            edenLoaderActive = false;
            edenLoaderStatus = edenLoaderJarPresent
                    ? "EdenLoader.jar is in the game folder, but ignored (edenloader=off)"
                    : "EdenLoader not used (edenloader=off)";
            return;
        }
        edenLoaderActive = mainIsTheirs;
        if (edenLoaderActive) {
            edenLoaderStatus = "EdenLoader detected and running (combined launch"
                    + (edenLoaderJarPresent ? ", jar in the game folder" : "")
                    + ")";
        } else if (edenLoaderJarPresent) {
            edenLoaderStatus = "EdenLoader.jar is in the game folder, but this start is the Steam exe path (not their main). "
                    + ("on".equals(mode)
                    ? "edenloader=on was set: start the game through launch.vbs so both loaders attach."
                    : "Start through launch.vbs (auto) after installing EdenLoader, or the exe path will not load their mods.");
        } else if ("on".equals(mode)) {
            edenLoaderStatus = "edenloader=on, but EdenLoader.jar was not found in " + dir;
        } else {
            edenLoaderStatus = "EdenLoader not installed (no EdenLoader.jar in the game folder)";
        }
    }

    private static boolean containsIgnoreCase(String hay, String needle) {
        return hay != null && needle != null && hay.toLowerCase(java.util.Locale.ROOT).contains(needle.toLowerCase(java.util.Locale.ROOT));
    }

    /**
     * When their main is running, game classes must be defined by their child-first ModClassLoader,
     * not by the system loader (AlchemistPGjar is also on the system -cp). Skip the unused system copy.
     */
    static boolean shouldHookLoader(ClassLoader loader) {
        if (loader == null) return false;
        if (!edenLoaderActive) return true;
        ClassLoader sys = ClassLoader.getSystemClassLoader();
        if (loader == sys) return false;
        // Also skip the platform loader / ancestors of the system loader.
        for (ClassLoader p = sys; p != null; p = p.getParent()) if (loader == p) return false;
        return true;
    }

    static final class Transformer implements ClassFileTransformer {
        private volatile boolean buildChecked;
        private volatile boolean loggedLoader;
        private volatile boolean elementDone, registryDone, modelDone, behaviourDone, appDone, chatDone, placementDone, compartmentDone, vehicleDone, screenDone;
        private volatile boolean elementFailed, registryFailed, modelFailed, behaviourFailed, appFailed, chatFailed, placementFailed, compartmentFailed, vehicleFailed, screenFailed;
        private final List<String> hooks = new ArrayList<>();

        @Override
        public byte[] transform(ClassLoader loader, String name, Class<?> redefined, ProtectionDomain pd, byte[] bytes) {
            if (name == null || loader == null || !name.startsWith("net/osaris/alchemist/") || redefined != null)
                return MeshBuffers.finish(null, name, bytes);
            if (!shouldHookLoader(loader)) return MeshBuffers.finish(null, name, bytes);
            try {
                if (!loggedLoader) {
                    loggedLoader = true;
                    Log.info("Hooking game classes from class loader " + loader.getClass().getName()
                            + " (EdenLoader active=" + edenLoaderActive + ")");
                }
                if (!buildChecked) checkBuild(loader, pd);
                if (!GameMap.buildAccepted) return MeshBuffers.finish(null, name, bytes);
                byte[] out = null;
                List<String> notes = new ArrayList<>();
                if (!elementDone && !elementFailed && Patcher.mayBeElementClass(bytes)) {
                    out = Patcher.patchElementClass(bytes, notes);
                    report("build menu", name, out != null, notes);
                    if (out != null) elementDone = true; else elementFailed = true;
                } else if (!registryDone && !registryFailed && Patcher.mayBeRegistryClass(bytes)) {
                    out = Patcher.patchRegistryClass(bytes, notes);
                    report("descriptor registry", name, out != null, notes);
                    if (out != null) registryDone = true; else registryFailed = true;
                } else if (!modelDone && !modelFailed && Patcher2.mayBeModelClass(bytes)) {
                    out = Patcher2.patchModelClass(bytes, notes);
                    report("custom models", name, out != null, notes);
                    if (out != null) modelDone = true; else modelFailed = true;
                } else if (!behaviourDone && !behaviourFailed && Patcher2.mayBeBehaviourClass(bytes)) {
                    out = Patcher2.patchBehaviourClass(bytes, notes);
                    report("piece behaviour 35 (use / update / matrix)", name, out != null, notes);
                    if (out != null) behaviourDone = true; else behaviourFailed = true;
                } else if (!placementDone && !placementFailed && GameMap.buildExact && Patcher2.mayBePlacementClass(bytes)) {
                    out = Patcher2.patchPlacementClass(bytes, notes);
                    report("build placement target", name, out != null, notes);
                    if (out != null) placementDone = true; else placementFailed = true;
                } else if (!compartmentDone && !compartmentFailed && GameMap.buildExact && Patcher2.COMPARTMENT.equals(name)) {
                    out = Patcher2.patchCompartmentClass(bytes, notes);
                    report("compartment neighbours", name, out != null, notes);
                    if (out != null) compartmentDone = true; else compartmentFailed = true;
                } else if (!vehicleDone && !vehicleFailed && GameMap.buildExact && Patcher2.VEHICLE.equals(name)) {
                    out = Patcher2.patchVehicleClass(bytes, notes);
                    report("land vehicle update", name, out != null, notes);
                    if (out != null) vehicleDone = true; else vehicleFailed = true;
                } else if (!chatDone && !chatFailed && Patcher2.mayBeChatClass(bytes)) {
                    out = Patcher2.patchChatClass(bytes, notes);
                    report("chat command /mods", name, out != null, notes);
                    if (out != null) chatDone = true; else chatFailed = true;
                } else if (!appDone && !appFailed && GameMap.buildExact && Patcher2.mayBeAppClass(bytes)) {
                    out = Patcher2.patchAppClass(bytes, notes);
                    boolean noise = notes.stream().anyMatch(x -> x.startsWith("frame: not the"));
                    if (out != null || !noise) report("frame tick (mod menu)", name, out != null, notes);
                    if (out != null) appDone = true;
                    else if (!noise) appFailed = true; // a look-alike with no inject point: stop; a "not the frame class" miss: keep looking
                }
                // G-buffer pass (0.9.6: its own check, NOT part of the else-if chain above. In 0.9.5 the app class
                // matched the screen pre-filter first, answered "not the screen", and the frame tick / F8 menu hook was never tried.)
                if (out == null && !screenDone && !screenFailed && GameMap.buildExact && Patcher2.mayBeScreenClass(bytes)) {
                    notes.clear();
                    out = Patcher2.patchScreenClass(bytes, notes);
                    boolean noise = notes.stream().anyMatch(x -> x.startsWith("gbuffer: not the screen"));
                    if (out != null || !noise) report("G-buffer pass", name, out != null, notes);
                    if (out != null) screenDone = true;
                    else if (!noise) screenFailed = true;
                }
                return MeshBuffers.finish(out, name, bytes);
            } catch (Throwable t) {
                Log.error("Error while looking at class " + name + " (left unchanged)", t);
                return MeshBuffers.finish(null, name, bytes);
            }
        }

        private void report(String what, String cls, boolean ok, List<String> notes) {
            if (ok) {
                Log.info("Hooked " + what + " in " + cls.replace('/', '.'));
                hooks.add(what + "@" + cls.replace('/', '.'));
                Status.hooks = hooks.isEmpty() ? "none yet" : String.join(", ", hooks);
                if (GameMap.menuReady && GameMap.contentReady) Log.info("Game map: " + GameMap.summary());
            } else {
                Log.warn("Could not hook " + what + " in " + cls.replace('/', '.')
                        + (edenLoaderActive ? " (after EdenLoader coremods, if any)" : "")
                        + ": " + String.join("; ", notes)
                        + " - that hook is off; other hooks and the game keep running");
            }
            Status.write();
        }

        private synchronized void checkBuild(ClassLoader loader, ProtectionDomain pd) {
            if (buildChecked) return;
            buildChecked = true;
            GameMap.gameLoader = loader;
            Path jar = jarFromDomain(pd);
            if (jar == null || !Files.isRegularFile(jar)) jar = Paths.get(System.getProperty("user.dir"), "AlchemistPGjar");
            if (jar == null || !Files.isRegularFile(jar)) jar = Paths.get(System.getProperty("user.dir"), "AlchemistPG.jar");
            GameMap.gameJar = jar.toString();
            try {
                MessageDigest md = MessageDigest.getInstance("SHA-256");
                try (InputStream in = Files.newInputStream(jar)) {
                    byte[] buf = new byte[1 << 16];
                    int n;
                    while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
                }
                StringBuilder sb = new StringBuilder();
                for (byte b : md.digest()) sb.append(String.format("%02x", b));
                GameMap.gameHash = sb.toString();
            } catch (Exception e) {
                Log.error("Could not read game jar " + jar, e);
            }
            String known = cfg.knownBuildName(GameMap.gameHash);
            if (known != null) {
                Log.info("Game build " + GameMap.gameHash + " is known: " + known);
                GameMap.buildAccepted = true;
                GameMap.buildExact = !"listed in loader.properties".equals(known);
            } else if (!cfg.strictVersion) {
                Log.warn("Game build " + GameMap.gameHash + " is NOT known (game updated?). strictVersion=false, so trying anyway.");
                GameMap.buildAccepted = true;
            } else {
                Log.warn("Game build " + GameMap.gameHash + " is NOT known (game updated?). Mods are OFF for safety. "
                        + "Set strictVersion=false in loader.properties to try anyway, or get an updated loader.");
                GameMap.buildAccepted = false;
            }
            Status.write();
        }

        /** Resolve a file path from a ProtectionDomain without loading further game classes. Handles file: and jar:file: URLs. */
        private static Path jarFromDomain(ProtectionDomain pd) {
            try {
                if (pd == null || pd.getCodeSource() == null || pd.getCodeSource().getLocation() == null) return null;
                URI u = pd.getCodeSource().getLocation().toURI();
                String scheme = u.getScheme();
                if ("jar".equalsIgnoreCase(scheme)) {
                    String s = u.toString(); // jar:file:/path/AlchemistPGjar!/
                    int bang = s.indexOf("!/");
                    if (s.startsWith("jar:") && bang > 4) u = URI.create(s.substring(4, bang));
                }
                if ("file".equalsIgnoreCase(u.getScheme())) return Paths.get(u);
            } catch (Exception ignored) {}
            return null;
        }
    }
}
