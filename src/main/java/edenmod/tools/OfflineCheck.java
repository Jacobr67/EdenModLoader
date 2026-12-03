package edenmod.tools;

import edenmod.loader.GameMap;
import edenmod.loader.Patcher;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.util.CheckClassAdapter;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.reflect.Field;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

/**
 * Offline check against the real game jar: java -cp EdenModLoader.jar edenmod.tools.OfflineCheck <AlchemistPGjar> [descriptor.json ...]
 * 1. scans every class, 2. requires exactly one patched element class and one patched registry class,
 * 3. runs ASM's CheckClassAdapter data-flow verifier, 4. loads the patched classes in a real JVM classloader
 * (HotSpot verifier), 5. checks all GameMap fields exist, 6. parses descriptor JSON files with the game's Gson.
 */
public final class OfflineCheck {
    public static void main(String[] a) throws Exception {
        File jarFile = new File(a[0]);
        Map<String, byte[]> patched = new HashMap<>();
        int classes = 0, elemCand = 0, regCand = 0, screenCand = 0, screenPatched = 0;
        List<String> notes = new ArrayList<>();
        try (JarFile jar = new JarFile(jarFile)) {
            for (Enumeration<JarEntry> en = jar.entries(); en.hasMoreElements(); ) {
                JarEntry e = en.nextElement();
                if (!e.getName().endsWith(".class") || !e.getName().startsWith("net/osaris/alchemist/")) continue;
                classes++;
                byte[] b = read(jar.getInputStream(e));
                String n = e.getName().substring(0, e.getName().length() - 6);
                if (Patcher.mayBeElementClass(b)) {
                    elemCand++;
                    List<String> nn = new ArrayList<>();
                    byte[] p = Patcher.patchElementClass(b, nn);
                    System.out.println("element candidate " + n + " -> " + (p != null ? "PATCHED" : "skipped " + nn));
                    if (p != null) patched.put(n, p);
                }
                if (Patcher.mayBeRegistryClass(b)) {
                    regCand++;
                    List<String> nn = new ArrayList<>();
                    byte[] p = Patcher.patchRegistryClass(b, nn);
                    System.out.println("registry candidate " + n + " -> " + (p != null ? "PATCHED" : "skipped " + nn));
                    if (p != null) patched.put(n, p);
                }
                if (edenmod.loader.Patcher2Probe.screen(b)) {
                    screenCand++;
                    List<String> nn = new ArrayList<>();
                    byte[] p = edenmod.loader.Patcher2Probe.patchScreen(b, nn);
                    System.out.println("screen candidate " + n + " -> " + (p != null ? "PATCHED (G-buffer pass hook)" : "skipped " + nn)
                            + " earlierBranch=" + edenmod.loader.Patcher2Probe.earlier(b));
                    if (p != null) { patched.put(n, p); screenPatched++; }
                }
            }
        }
        System.out.println("scanned " + classes + " game classes; element candidates=" + elemCand + " registry candidates=" + regCand + " patched=" + patched.size());
        System.out.println("GameMap: " + GameMap.summary());
        System.out.println("G-buffer pass: screen candidates=" + screenCand + " patched=" + screenPatched + " class=" + GameMap.screenClass);
        boolean ok = patched.size() == 3 && screenPatched == 1 && GameMap.menuReady && GameMap.contentReady;

        // ASM verifier, with type info from the game jar + this loader
        URLClassLoader gameCl = new URLClassLoader(new URL[]{jarFile.toURI().toURL()}, OfflineCheck.class.getClassLoader());
        for (Map.Entry<String, byte[]> e : patched.entrySet()) {
            StringWriter sw = new StringWriter();
            CheckClassAdapter.verify(new ClassReader(e.getValue()), gameCl, false, new PrintWriter(sw));
            String r = sw.toString().trim();
            System.out.println("ASM verify " + e.getKey() + ": " + (r.isEmpty() ? "OK" : "PROBLEMS\n" + r));
            if (!r.isEmpty()) ok = false;
        }

        // HotSpot verifier: define patched classes in a child-first loader over the game jar
        ClassLoader jvmCl = new URLClassLoader(new URL[]{jarFile.toURI().toURL()}, OfflineCheck.class.getClassLoader()) {
            @Override protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                synchronized (getClassLoadingLock(name)) {
                    Class<?> c = findLoadedClass(name);
                    if (c == null) {
                        byte[] p = patched.get(name.replace('.', '/'));
                        if (p != null) c = defineClass(name, p, 0, p.length);
                        else if (name.startsWith("net.osaris.") || name.startsWith("com.google.gson.") || name.startsWith("com.badlogic.")) {
                            try { c = findClass(name); } catch (ClassNotFoundException ex) { c = super.loadClass(name, false); }
                        } else c = super.loadClass(name, false);
                    }
                    if (resolve) resolveClass(c);
                    return c;
                }
            }
        };
        for (String n : patched.keySet()) {
            String dn = n.replace('/', '.');
            try {
                Class<?> c = Class.forName(dn, false, jvmCl);
                c.getDeclaredFields();
                // forcing link: verification happens here (initialization may fail for unrelated reasons, e.g. no OpenGL)
                try { java.lang.invoke.MethodHandles.lookup().ensureInitialized(c); }
                catch (IllegalAccessException iae) {
                    try { Class.forName(dn, true, jvmCl); } catch (VerifyError ve) { throw ve; } catch (Throwable t) { System.out.println("  (init of " + dn + " stopped by " + t + " - after verification)"); }
                }
                System.out.println("JVM verify " + dn + ": OK (loaded/linked by HotSpot)");
            } catch (VerifyError ve) {
                System.out.println("JVM verify " + dn + ": VERIFY ERROR " + ve);
                ok = false;
            } catch (Throwable t) {
                System.out.println("JVM load " + dn + ": " + t + " (not a verify error)");
            }
        }

        // all mapped members exist
        try {
            Class<?> el = Class.forName(GameMap.elementClass, false, jvmCl);
            for (String f : new String[]{GameMap.menuListField, GameMap.nameField, GameMap.descField, GameMap.kindField, GameMap.descriptorField,
                    GameMap.costField, GameMap.unlockField, GameMap.unlockFlagField, GameMap.milestoneField}) {
                Field fl = el.getDeclaredField(f);
                System.out.println("  element field " + f + " : " + fl.getType().getName());
            }
            System.out.println("  lookup " + el.getDeclaredMethod(GameMap.lookupMethod, int.class));
            System.out.println("  header ctor " + el.getDeclaredConstructor(String.class, boolean.class));
            Class<?> rg = Class.forName(GameMap.registryClass, false, jvmCl);
            System.out.println("  registry field " + rg.getDeclaredField(GameMap.registryDescriptorsField));
            System.out.println("  registry byName " + rg.getDeclaredField(GameMap.registryByNameField));
            Class<?> q = Class.forName(GameMap.idMapClass, false, jvmCl);
            System.out.println("  idMap get " + q.getDeclaredMethod(GameMap.idMapGetMethod, int.class));
            Class<?> cost = Class.forName("net.osaris.alchemist.descriptors.Cost", false, jvmCl);
            System.out.println("  Cost copy ctor " + cost.getConstructor(cost));
        } catch (Throwable t) { System.out.println("MEMBER CHECK FAILED " + t); ok = false; }

        // descriptor JSON through the game's own Gson setup
        for (int i = 1; i < a.length; i++) {
            try {
                Class<?> gb = Class.forName("com.google.gson.GsonBuilder", true, jvmCl);
                Object b = gb.getConstructor().newInstance();
                gb.getMethod("disableHtmlEscaping").invoke(b);
                gb.getMethod("serializeSpecialFloatingPointValues").invoke(b);
                Class<?> pol = Class.forName("com.google.gson.FieldNamingPolicy", true, jvmCl);
                @SuppressWarnings({"unchecked", "rawtypes"}) Object up = Enum.valueOf((Class) pol, "UPPER_CAMEL_CASE");
                gb.getMethod("setFieldNamingPolicy", pol).invoke(b, up);
                Object gson = gb.getMethod("create").invoke(b);
                Class<?> ed = Class.forName("net.osaris.alchemist.descriptors.EventDescriptor", false, jvmCl);
                Object d = gson.getClass().getMethod("fromJson", String.class, Class.class).invoke(gson, Files.readString(new File(a[i]).toPath()), ed);
                Object main = ed.getField("main").get(d);
                System.out.println("descriptor " + a[i] + ": name=" + ed.getField("name").get(d) + " classId=" + ed.getField("classId").get(d)
                        + " main.scale=" + (main == null ? null : main.getClass().getField("scale").get(main))
                        + " main.partUid=" + (main == null ? null : main.getClass().getField("partUid").get(main)));
            } catch (Throwable t) {
                Throwable c = t.getCause() != null ? t.getCause() : t;
                System.out.println("descriptor " + a[i] + ": FAILED " + c);
                ok = false;
            }
        }
        System.out.println(ok ? "RESULT: PASS" : "RESULT: FAIL");
        System.exit(ok ? 0 : 1);
    }

    private static byte[] read(InputStream in) throws Exception {
        try (in) { ByteArrayOutputStream o = new ByteArrayOutputStream(); in.transferTo(o); return o.toByteArray(); }
    }
}
