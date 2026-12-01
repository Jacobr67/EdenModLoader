package edenmod.loader;

import java.io.File;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Writes logs/registry-dump.tsv (every descriptor) and logs/menu-dump.txt (the build menu) for mod authors. */
public final class Dumper {
    static volatile boolean enabled = true;
    static volatile File dir;

    private Dumper() {}

    public static void dump(List<Object> menu) throws Exception {
        if (!enabled || dir == null || !GameMap.menuReady || GameMap.gameLoader == null) return;
        Object reg = Game.registry();
        if (reg == null) return;
        Map<String, Object> byName = new TreeMap<>(Game.byName(reg));
        Set<Object> inMenu = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Object o : menu) if (o != null) inMenu.add(o);
        Class<?> ed = Game.cls(Game.EVENT_DESCRIPTOR);
        Object none = Game.noneElement();
        try (PrintWriter w = new PrintWriter(new File(dir, "registry-dump.tsv"), StandardCharsets.UTF_8)) {
            w.println("key\tname\tuid\tclassId\ttypeUid\thidden\tisBlock\tinBuildMenu\tmenuName");
            for (Map.Entry<String, Object> e : byName.entrySet()) {
                Object d = e.getValue();
                if (!ed.isInstance(d)) continue;
                int uid = Game.uidOf(d);
                Object el = Game.lookupElement(uid);
                boolean has = el != null && el != none;
                w.println(e.getKey() + "\t" + Game.nameOf(d) + "\t" + uid + "\t" + Game.field(ed, "classId").get(d) + "\t" + Game.field(ed, "typeUid").get(d)
                        + "\t" + Game.field(ed, "hidden").get(d) + "\t" + Game.field(ed, "isBlock").get(d)
                        + "\t" + (has && inMenu.contains(el)) + "\t" + (has ? Game.getE(el, GameMap.nameField) : ""));
            }
        }
        try (PrintWriter w = new PrintWriter(new File(dir, "menu-dump.txt"), StandardCharsets.UTF_8)) {
            for (Object o : menu) {
                if (o == null) { w.println("(null)"); continue; }
                Object k = Game.getE(o, GameMap.kindField);
                Object n = Game.getE(o, GameMap.nameField);
                Object d = Game.getE(o, GameMap.descriptorField);
                if (Integer.valueOf(11).equals(k)) w.println("== TAB: " + n);
                else if (Integer.valueOf(12).equals(k)) w.println("  -- " + n);
                else w.println("      " + n + (d != null ? "   [uid " + Game.uidOf(d) + ", " + Game.nameOf(d) + "]" : ""));
            }
        }
    }
}
