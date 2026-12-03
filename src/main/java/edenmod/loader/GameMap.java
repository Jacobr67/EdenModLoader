package edenmod.loader;

/**
 * Obfuscated game names resolved from the game's bytecode at load time (by anchors, not by hard-coded names).
 * Filled in by {@link Patcher}; read by the runtime injectors.
 */
public final class GameMap {
    private GameMap() {}

    // --- build menu / element class (net.osaris.alchemist.b.f in build be41d0ea...) ---
    public static volatile boolean menuReady;
    public static String elementClass;      // internal name with dots
    public static String menuListField;     // static ArrayList of build-menu entries (cH)
    public static String lookupMethod;      // static (int) -> element  (c)
    public static String nameField;         // String  display name   (ev)
    public static String descField;         // String  description    (do)
    public static String kindField;         // int     11=tab 12=header (dp)
    public static String descriptorField;   // EventDescriptor (ep)
    public static String costField;         // Cost    (ec)
    public static String unlockField;       // milestone requirement (dj)
    public static String unlockFlagField;   // boolean (di)
    public static String milestoneField;    // milestone unlocked by building it (dk)
    public static String zoomField;         // float preview zoom in the build menu (fd), optional
    public static String idMapGetMethod;    // name of q.get(int) used by element lookup

    // --- descriptor registry (net.osaris.alchemist.d.g) ---
    public static volatile boolean contentReady;
    public static String registryClass;
    public static String registryDescriptorsField; // static registry instance for EventDescriptors (b)
    public static String registryByNameField;      // Hashtable<String, T> (g)
    public static String idMapClass;               // q
    public static String[] registryIdMapFields;    // instance fields of type q (e, f)

    // --- phase 2 ---
    public static volatile String modelClass;     // o: compiled model packs
    public static volatile String screenClass;         // in-game screen (u): G-buffer pass hook (0.9.5)
    public static volatile String behaviourClass;      // e.a.u: the game's Elevator behaviour (id 35): use / update / matrix hooks
    public static volatile String compartmentClass;    // b.i: base compartment neighbour lookup hook
    public static volatile String placementClass;      // l: build placement target hook
    public static volatile String appClass;            // a: ApplicationListener (frame tick)
    public static volatile String vehicleClass;        // c.eb: land vehicle drive step (loader 0.9.0)
    /** names of installed hooks, see edenmod.api.ModApi.hookReady */
    private static final java.util.Set<String> HOOKS = java.util.concurrent.ConcurrentHashMap.newKeySet();
    public static void hookInstalled(String name) { HOOKS.add(name); }
    public static boolean hookReady(String name) { return name != null && HOOKS.contains(name); }
    public static String hooksReady() { return String.join(", ", new java.util.TreeSet<>(HOOKS)); }
    /** true only when the game jar hash is one this loader was checked against (game-bound code may run). */
    public static volatile boolean buildExact;

    public static volatile ClassLoader gameLoader;
    public static volatile String gameJar;
    public static volatile String gameHash;
    public static volatile boolean buildAccepted;

    public static String summary() {
        return "element=" + elementClass + " menu=" + menuListField + " lookup=" + lookupMethod
                + " name=" + nameField + " desc=" + descField + " kind=" + kindField + " descriptor=" + descriptorField
                + " cost=" + costField + " unlock=" + unlockField + "/" + unlockFlagField + " milestone=" + milestoneField
                + " zoom=" + zoomField + " idGet=" + idMapGetMethod
                + " | registry=" + registryClass + " descriptors=" + registryDescriptorsField + " byName=" + registryByNameField
                + " idMap=" + idMapClass + " idMapFields=" + (registryIdMapFields == null ? null : String.join(",", registryIdMapFields));
    }
}
