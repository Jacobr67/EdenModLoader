package edenmod.loader;

import java.io.File;
import java.lang.reflect.Constructor;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Adds menu.json categories to the build menu. Every added piece copies the build cost and unlock
 * requirement of a "like" template piece that is already in the normal build menu, so costs stay normal.
 */
public final class MenuInjector {
    static volatile int lastAdded, lastSkipped;
    /** the game's build-menu list we last changed, and what each mod added to it (for live switching) */
    private static volatile List<Object> lastMenu;
    private static final Map<String, List<Object>> ADDED = new java.util.LinkedHashMap<>();

    private MenuInjector() {}

    /** Re-applies all switched-on mods to the remembered build menu (mod menu toggle). */
    static synchronized void rebuild() throws Exception {
        if (lastMenu != null) run(lastMenu);
    }

    public static synchronized void run(List<Object> menu) throws Exception {
        lastAdded = 0; lastSkipped = 0;
        lastMenu = menu;
        if (!ADDED.isEmpty()) {
            Set<Object> mine = Collections.newSetFromMap(new IdentityHashMap<>());
            for (List<Object> l : ADDED.values()) mine.addAll(l);
            menu.removeIf(mine::contains);
            ADDED.clear();
        }
        if (!GameMap.menuReady || GameMap.gameLoader == null) return;
        Object reg = Game.registry();
        if (reg == null) { Log.warn("No descriptor registry yet; build menu left unchanged"); return; }
        Map<String, Object> index = Game.nameIndex(Game.byName(reg));
        Object none = Game.noneElement();
        Class<?> costClass = Game.cls(Game.COST);
        Constructor<?> costCopy = costClass.getConstructor(costClass);
        Class<?> edClass = Game.cls(Game.EVENT_DESCRIPTOR);

        for (Mod m : ModManager.mods()) {
            if (m.failed) continue;
            if (!ModControl.isOn(m.id)) { Log.info(m.id + ": switched off in the mod menu, build menu entries not added"); continue; }
            for (String rel : m.menuFiles) {
                File f = new File(m.dir, rel);
                if (!f.isFile()) { Log.warn(m.id + ": menu file not found: " + f); continue; }
                Map<String, Object> doc;
                try {
                    doc = MiniJson.obj(MiniJson.parse(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8)));
                } catch (Exception e) { Log.error(m.id + ": could not read " + f.getName(), e); continue; }
                List<Object> cats = MiniJson.arr(doc.get("categories"));
                if (cats == null) cats = Collections.singletonList(doc);
                for (Object co : cats) {
                    Map<String, Object> cat = MiniJson.obj(co);
                    if (cat == null) continue;
                    try { addCategory(m, cat, menu, index, none, costCopy, edClass); }
                    catch (Throwable t) { Log.error(m.id + ": could not add category " + MiniJson.str(cat, "category"), t); }
                }
            }
        }
    }

    private static void addCategory(Mod m, Map<String, Object> cat, List<Object> menu, Map<String, Object> index, Object none,
                                    Constructor<?> costCopy, Class<?> edClass) throws Exception {
        String title = MiniJson.str(cat, "category");
        if (title == null) title = m.name;
        List<Object> entries = MiniJson.arr(cat.get("entries"));
        if (entries == null || entries.isEmpty()) return;

        Set<Object> inMenu = Collections.newSetFromMap(new IdentityHashMap<>());
        inMenu.addAll(menu);
        List<Object> toAdd = new ArrayList<>();
        int skipped = 0;
        for (Object eo : entries) {
            Map<String, Object> e = MiniJson.obj(eo);
            if (e == null) continue;
            String piece = MiniJson.str(e, "piece");
            String like = MiniJson.str(e, "like");
            try {
                Object el = resolveElement(m, piece, index, none);
                if (el == null) { Log.info(m.id + ": piece '" + piece + "' not found in this game build, skipped"); skipped++; continue; }
                if (inMenu.contains(el)) { Log.info(m.id + ": '" + piece + "' is already in the build menu, skipped"); skipped++; continue; }
                Object tpl = null;
                if (like != null) {
                    for (String alt : like.split("\\|")) {               // "A|B|#161": first template found in the menu wins
                        Object t = resolveElement(m, alt, index, none);
                        if (t == null || !inMenu.contains(t)) t = menuByName(menu, alt);
                        if (t != null && inMenu.contains(t)) { tpl = t; break; }
                    }
                }
                if (tpl == null || !inMenu.contains(tpl)) {
                    Log.warn(m.id + ": cost template '" + like + "' for '" + piece + "' is not in the normal build menu, piece skipped (keeps costs normal)");
                    skipped++; continue;
                }
                Object tplCost = Game.getE(tpl, GameMap.costField);
                if (tplCost == null) { Log.warn(m.id + ": template '" + like + "' has no cost, '" + piece + "' skipped"); skipped++; continue; }
                Object cost = costCopy.newInstance(tplCost);
                Number cs = MiniJson.num(e, "costScale");               // e.g. 1.5 = template cost + half (rounded up)
                if (cs != null && cs.floatValue() > 0f) {
                    java.lang.reflect.Field af = cost.getClass().getField("amount");
                    int[] am = (int[]) af.get(cost);
                    if (am != null) for (int i = 0; i < am.length; i++) am[i] = Math.max(1, (int) Math.ceil(am[i] * cs.doubleValue() - 1e-6));
                }
                Game.setE(el, GameMap.costField, cost);
                Object ed = Game.getE(el, GameMap.descriptorField);
                if (ed != null) Game.field(edClass, "cost").set(ed, cost);
                Game.setE(el, GameMap.unlockField, Game.getE(tpl, GameMap.unlockField));
                Game.setE(el, GameMap.unlockFlagField, Game.getE(tpl, GameMap.unlockFlagField));
                Game.setE(el, GameMap.milestoneField, Game.getE(tpl, GameMap.milestoneField));
                String name = MiniJson.str(e, "name");
                String desc = MiniJson.str(e, "description");
                if (name != null && !name.isBlank()) Game.setE(el, GameMap.nameField, name);
                if (desc != null) Game.setE(el, GameMap.descField, desc);
                Number ps = MiniJson.num(e, "previewScale");
                if (ps != null) {
                    if (GameMap.zoomField == null) Log.warn(m.id + ": previewScale for '" + piece + "' ignored (zoom field unknown)");
                    else {
                        float tz = Game.field(Game.elementClass(), GameMap.zoomField).getFloat(tpl);
                        Game.field(Game.elementClass(), GameMap.zoomField).setFloat(el, tz * ps.floatValue());
                    }
                }
                toAdd.add(el);
                inMenu.add(el);
            } catch (Throwable t) {
                Log.error(m.id + ": could not add '" + piece + "'", t);
                skipped++;
            }
        }
        lastSkipped += skipped;
        if (toAdd.isEmpty()) { Log.warn(m.id + ": category '" + title + "' has no usable pieces, not added"); return; }

        List<Object> track = ADDED.computeIfAbsent(m.id, k -> new ArrayList<>());
        // a category with this title already exists (vanilla or another mod): append to it, no second header
        for (int i = 0; i < menu.size(); i++) {
            Object o = menu.get(i);
            if (o == null || !isHeader(o) || !title.equalsIgnoreCase(String.valueOf(Game.getE(o, GameMap.nameField)))) continue;
            int end = i + 1;
            while (end < menu.size() && (menu.get(end) == null || !isHeader(menu.get(end)))) end++;
            menu.addAll(end, toAdd);
            track.addAll(toAdd);
            lastAdded += toAdd.size();
            Log.info(m.id + ": added " + toAdd.size() + " piece(s) to the existing build menu category '" + title + "', " + skipped + " skipped");
            return;
        }
        Object header = Game.newHeader(title);
        String before = MiniJson.str(cat, "insertBefore");
        int at = menu.size();
        if (before != null) {
            for (int i = 0; i < menu.size(); i++) {
                Object o = menu.get(i);
                if (o == null) continue;
                Object k = Game.getE(o, GameMap.kindField);
                if (k instanceof Integer && (Integer) k == 12 && before.equalsIgnoreCase(String.valueOf(Game.getE(o, GameMap.nameField)))) { at = i; break; }
            }
            if (at == menu.size()) Log.warn(m.id + ": header '" + before + "' not found, '" + title + "' added at the end of the build menu");
        }
        List<Object> block = new ArrayList<>();
        block.add(header);
        block.addAll(toAdd);
        menu.addAll(at, block);
        track.addAll(block);
        lastAdded += toAdd.size();
        Log.info(m.id + ": added build menu category '" + title + "' with " + toAdd.size() + " piece(s), " + skipped + " skipped, at position " + at);
    }

    /** A piece already in the build menu by its display name (for templates that are not descriptors, e.g. compartments). */
    static Object menuByName(List<Object> menu, String name) {
        if (name == null || name.isBlank() || name.trim().startsWith("#") || name.trim().startsWith("mod:")) return null;
        try {
            for (Object o : menu) {
                if (o == null || isHeader(o)) continue;
                if (name.trim().equalsIgnoreCase(String.valueOf(Game.getE(o, GameMap.nameField)))) return o;
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static boolean isHeader(Object o) throws Exception {
        Object k = Game.getE(o, GameMap.kindField);
        return k instanceof Integer && (Integer) k == 12;
    }

    /** "#123" = uid, "mod:file" = this mod's descriptor file, "other:file" with a mod id, otherwise a descriptor name. */
    static Object resolveElement(Mod m, String ref, Map<String, Object> index, Object none) throws Exception {
        if (ref == null || ref.isBlank()) return null;
        ref = ref.trim();
        Integer uid = null;
        if (ref.startsWith("#")) {
            uid = Integer.parseInt(ref.substring(1).trim());
        } else if (ref.startsWith("mod:")) {
            uid = DescriptorInjector.MOD_UIDS.get(m.id + ":" + ref.substring(4));
        } else {
            Object d = index.get(Game.norm(ref));
            if (d != null) uid = Game.uidOf(d);
        }
        if (uid == null) return null;
        Object el = Game.lookupElement(uid);
        return (el == null || el == none) ? null : el;
    }
}
