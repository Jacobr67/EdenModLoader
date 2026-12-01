package edenmod.loader;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;

/** Tiny file logger. Never throws. Also mirrors to stderr (visible with --console). */
public final class Log {
    private static PrintWriter out;
    private static File file;
    private static final SimpleDateFormat TS = new SimpleDateFormat("HH:mm:ss.SSS");

    private Log() {}

    public static synchronized void init(File logDir, int keep) {
        try {
            logDir.mkdirs();
            String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date());
            file = new File(logDir, "loader-" + stamp + ".log");
            out = new PrintWriter(new OutputStreamWriter(new FileOutputStream(file, true), StandardCharsets.UTF_8), true);
            File[] old = logDir.listFiles((d, n) -> n.startsWith("loader-") && n.endsWith(".log"));
            if (old != null && old.length > keep) {
                Arrays.sort(old, Comparator.comparingLong(File::lastModified));
                for (int i = 0; i < old.length - keep; i++) old[i].delete();
            }
        } catch (Throwable t) {
            out = null;
        }
    }

    public static File file() { return file; }

    public static void info(String msg) { write("INFO ", msg, null); }
    public static void warn(String msg) { write("WARN ", msg, null); }
    public static void error(String msg, Throwable t) { write("ERROR", msg, t); }

    private static synchronized void write(String level, String msg, Throwable t) {
        String line = TS.format(new Date()) + " [" + level + "] " + msg;
        try { System.err.println("[EdenModLoader] " + msg); } catch (Throwable ignored) {}
        if (out == null) return;
        try {
            out.println(line);
            if (t != null) {
                StringWriter sw = new StringWriter();
                t.printStackTrace(new PrintWriter(sw));
                out.println(sw);
            }
            out.flush();
        } catch (Throwable ignored) {}
    }
}
