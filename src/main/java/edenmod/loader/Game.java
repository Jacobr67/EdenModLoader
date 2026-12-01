package edenmod.loader;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Hashtable;
import java.util.List;
import java.util.Map;

/** Reflection access to game objects, using the names in {@link GameMap}. */
final class Game {
    private Game() {}

    static final String EVENT_DESCRIPTOR = "net.osaris.alchemist.descriptors.EventDescriptor";
    static final String COST = "net.osaris.alchemist.descriptors.Cost";

    static Class<?> cls(String name) throws ClassNotFoundException {
        ClassLoader cl = GameMap.gameLoader;
        // Never fall back to the system loader: when EdenLoader is running, AlchemistPGjar is also on the
        // system -cp and a system Class.forName would define an unhooked second copy of the class.
        if (cl == null) throw new ClassNotFoundException(name + " (game class loader not ready)");
        return Class.forName(name, false, cl);
    }

    private static final java.util.Map<String, Field> FIELDS = new java.util.concurrent.ConcurrentHashMap<>();

    /** Declared field of c or one of its superclasses (EventDescriptor keeps uid/name/cost in a superclass). */
    static Field field(Class<?> c, String name) throws NoSuchFieldException {
        String key = c.getName() + "#" + name + "@" + System.identityHashCode(c.getClassLoader());
        Field cached = FIELDS.get(key);
        if (cached != null) return cached;
        for (Class<?> k = c; k != null; k = k.getSuperclass()) {
            try {
                Field f = k.getDeclaredField(name);
                f.setAccessible(true);
                FIELDS.put(key, f);
                return f;
            } catch (NoSuchFieldException ignored) {}
        }
        throw new NoSuchFieldException(c.getName() + "." + name);
    }

    static Method method(Class<?> c, String name, Class<?>... params) throws NoSuchMethodException {
        Method m = c.getDeclaredMethod(name, params);
        m.setAccessible(true);
        return m;
    }

    // -------- element (build menu entry) access
    static Class<?> elementClass() throws ClassNotFoundException { return cls(GameMap.elementClass); }

    static Object lookupElement(int uid) throws Exception {
        return method(elementClass(), GameMap.lookupMethod, int.class).invoke(null, uid);
    }

    /** The game's "nothing" element returned for unknown uids. */
    static Object noneElement() throws Exception { return lookupElement(Integer.MIN_VALUE + 7717); }

    static Object get(Object o, String field) throws Exception { return field(o.getClass(), field).get(o); }

    static Object getE(Object element, String field) throws Exception { return field(elementClass(), field).get(element); }
    static void setE(Object element, String field, Object v) throws Exception { field(elementClass(), field).set(element, v); }

    static Object newHeader(String title) throws Exception {
        Constructor<?> c = elementClass().getDeclaredConstructor(String.class, boolean.class);
        c.setAccessible(true);
        return c.newInstance(title, true);
    }

    static int uidOf(Object descriptor) throws Exception { return field(cls(EVENT_DESCRIPTOR), "uid").getInt(descriptor); }
    static String nameOf(Object descriptor) throws Exception { Object n = field(cls(EVENT_DESCRIPTOR), "name").get(descriptor); return n == null ? null : n.toString(); }

    // -------- descriptor registry access
    static Object registry() throws Exception {
        return field(cls(GameMap.registryClass), GameMap.registryDescriptorsField).get(null);
    }

    @SuppressWarnings("unchecked")
    static Hashtable<String, Object> byName(Object registry) throws Exception {
        return (Hashtable<String, Object>) field(cls(GameMap.registryClass), GameMap.registryByNameField).get(registry);
    }

    /** Returns {descriptorsById, namesById} id maps of the registry (found by checking what they contain). */
    static Object[] idMaps(Object registry, Hashtable<String, Object> byName) throws Exception {
        Class<?> q = cls(GameMap.idMapClass);
        Method get = method(q, GameMap.idMapGetMethod, int.class);
        Object sample = null;
        for (Object v : byName.values()) { if (v != null && cls(EVENT_DESCRIPTOR).isInstance(v)) { sample = v; break; } }
        if (sample == null) return null;
        int uid = uidOf(sample);
        Object byId = null, names = null;
        for (String spec : GameMap.registryIdMapFields) {
            String name = spec.substring(0, spec.indexOf(':'));
            String desc = spec.substring(spec.indexOf(':') + 1);
            if (!desc.equals("L" + GameMap.idMapClass.replace('.', '/') + ";")) continue;
            Object map = field(cls(GameMap.registryClass), name).get(registry);
            if (map == null) continue;
            Object got = get.invoke(map, uid);
            if (got == sample) byId = map;
            else if (got instanceof String) names = map;
        }
        return byId == null ? null : new Object[]{byId, names};
    }

    static Object idGet(Object idMap, int id) throws Exception { return method(cls(GameMap.idMapClass), GameMap.idMapGetMethod, int.class).invoke(idMap, id); }

    static void idPut(Object idMap, int id, Object v) throws Exception {
        Class<?> q = cls(GameMap.idMapClass);
        List<Method> puts = new ArrayList<>();
        for (Method m : q.getDeclaredMethods()) {
            Class<?>[] p = m.getParameterTypes();
            if (p.length == 2 && p[0] == int.class && p[1] == Object.class && m.getReturnType() == Object.class && !m.isBridge()) puts.add(m);
        }
        if (puts.size() != 1) throw new IllegalStateException("id-map put(int,Object) found " + puts.size() + " times");
        Method m = puts.get(0);
        m.setAccessible(true);
        m.invoke(idMap, id, v);
    }

    static Object gson() throws Exception {
        Class<?> gb = cls("com.google.gson.GsonBuilder");
        Object b = gb.getConstructor().newInstance();
        gb.getMethod("disableHtmlEscaping").invoke(b);
        gb.getMethod("serializeSpecialFloatingPointValues").invoke(b);
        Class<?> policy = cls("com.google.gson.FieldNamingPolicy");
        @SuppressWarnings({"unchecked", "rawtypes"})
        Object upper = Enum.valueOf((Class) policy, "UPPER_CAMEL_CASE");
        gb.getMethod("setFieldNamingPolicy", policy).invoke(b, upper);
        return gb.getMethod("create").invoke(b);
    }

    static Object fromJson(Object gson, String json, Class<?> type) throws Exception {
        return gson.getClass().getMethod("fromJson", String.class, Class.class).invoke(gson, json, type);
    }

    static String norm(String s) {
        if (s == null) return "";
        String t = s.replace('_', ' ').trim().toLowerCase().replaceAll("\\s+", " ");
        if (t.endsWith(" fbx")) t = t.substring(0, t.length() - 4).trim();
        return t;
    }

    /** name (normalized) -> descriptor, from both the registry keys and the descriptor names. */
    static Map<String, Object> nameIndex(Hashtable<String, Object> byName) throws Exception {
        Map<String, Object> idx = new java.util.HashMap<>();
        Class<?> ed = cls(EVENT_DESCRIPTOR);
        for (Map.Entry<String, Object> e : byName.entrySet()) {
            Object d = e.getValue();
            if (!ed.isInstance(d)) continue;
            idx.putIfAbsent(norm(nameOf(d)), d);
            idx.putIfAbsent(norm(e.getKey()), d);
        }
        return idx;
    }
}
