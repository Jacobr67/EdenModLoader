import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;

import java.io.BufferedOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/** Remaps org.objectweb.asm -> edenmod.shadow.asm and writes a reproducible loader jar. */
public final class PackLoader {
    static final Remapper R = new Remapper() {
        @Override public String map(String n) {
            if (n == null) return null;
            if (n.equals("org/objectweb/asm") || n.startsWith("org/objectweb/asm/"))
                return "edenmod/shadow/asm" + n.substring("org/objectweb/asm".length());
            return n;
        }
    };

    static int indexOf(byte[] hay, String needle) {
        byte[] n = needle.getBytes(StandardCharsets.UTF_8);
        outer: for (int i = 0; i + n.length <= hay.length; i++) {
            for (int j = 0; j < n.length; j++) if (hay[i + j] != n[j]) continue outer;
            return i;
        }
        return -1;
    }

    static byte[] remap(byte[] in) {
        ClassReader cr = new ClassReader(in);
        ClassWriter cw = new ClassWriter(0);
        cr.accept(new ClassRemapper(cw, R), 0);
        return cw.toByteArray();
    }

    static void put(ZipOutputStream z, String name, byte[] data) throws Exception {
        ZipEntry e = new ZipEntry(name);
        e.setTimeLocal(LocalDateTime.of(2026, 12, 1, 0, 0));
        e.setTime(LocalDateTime.of(2026, 12, 1, 0, 0).toInstant(ZoneOffset.UTC).toEpochMilli());
        z.putNextEntry(e);
        z.write(data);
        z.closeEntry();
    }

    record E(String name, byte[] data) {}

    public static void main(String[] a) throws Exception {
        if (a.length < 3) throw new IllegalArgumentException("usage: PackLoader <classesDir> <outJar> <asmJar>...");
        Path classes = Path.of(a[0]);
        Path out = Path.of(a[1]);
        List<E> all = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(classes)) {
            for (Path p : (Iterable<Path>) walk.filter(Files::isRegularFile)::iterator) {
                String rel = classes.relativize(p).toString().replace('\\', '/');
                byte[] b = Files.readAllBytes(p);
                if (rel.endsWith(".class") && indexOf(b, "org/objectweb/asm") >= 0) b = remap(b);
                all.add(new E(rel, b));
            }
        }
        for (int i = 2; i < a.length; i++) {
            try (ZipFile z = new ZipFile(a[i])) {
                z.stream().filter(e -> !e.isDirectory()).forEach(e -> {
                    String n = e.getName();
                    if (n.startsWith("META-INF/") || n.equals("module-info.class")) return;
                    if (!n.endsWith(".class")) return;
                    try {
                        byte[] b = remap(z.getInputStream(e).readAllBytes());
                        String internal = n.substring(0, n.length() - 6);
                        String mapped = R.map(internal);
                        all.add(new E((mapped == null ? internal : mapped) + ".class", b));
                    } catch (Exception ex) { throw new RuntimeException(ex); }
                });
            }
        }
        all.sort(Comparator.comparing(e -> e.name));
        String manifest = "Manifest-Version: 1.0\r\n"
                + "Premain-Class: edenmod.loader.Agent\r\n"
                + "Can-Retransform-Classes: false\r\n"
                + "Implementation-Title: EdenModLoader\r\n"
                + "Implementation-Version: 0.9.6\r\n"
                + "Created-By: 17.0.21.1 (Eclipse Adoptium)\r\n"
                + "\r\n";
        if (out.getParent() != null) Files.createDirectories(out.getParent());
        try (ZipOutputStream z = new ZipOutputStream(new BufferedOutputStream(Files.newOutputStream(out)))) {
            put(z, "META-INF/MANIFEST.MF", manifest.getBytes(StandardCharsets.UTF_8));
            String prev = "META-INF/MANIFEST.MF";
            for (E e : all) {
                if (e.name.equals(prev)) continue;
                put(z, e.name, e.data);
                prev = e.name;
            }
        }
        System.out.println("wrote " + out + " (" + Files.size(out) + " bytes, " + all.size() + " entries)");
    }
}
