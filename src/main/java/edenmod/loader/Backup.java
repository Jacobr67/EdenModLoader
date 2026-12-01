package edenmod.loader;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Once a day, zips %APPDATA%\.edencrafters\saves into backups\saves-YYYYMMDD.zip (keeps the newest N). */
final class Backup {
    private Backup() {}

    static void startAsync(Config cfg) {
        if (!cfg.backupSaves) { Log.info("Save backups are off (backupSaves=false)"); return; }
        Thread t = new Thread(() -> run(cfg), "EdenModLoader-backup");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    static void run(Config cfg) {
        try {
            String appdata = System.getenv("APPDATA");
            File saves = appdata == null ? null : new File(appdata, ".edencrafters" + File.separator + "saves");
            if (saves == null || !saves.isDirectory()) saves = new File(System.getProperty("user.home"), ".edencrafters" + File.separator + "saves");
            if (!saves.isDirectory()) { Log.info("No saves folder found to back up"); return; }
            cfg.backupsDir.mkdirs();
            String day = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
            File out = new File(cfg.backupsDir, "saves-" + day + ".zip");
            if (out.isFile()) { Log.info("Today's save backup already exists: " + out); return; }
            File tmp = new File(cfg.backupsDir, "saves-" + day + ".zip.tmp");
            Path root = saves.toPath();
            long files = 0;
            try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(tmp)); Stream<Path> walk = Files.walk(root)) {
                for (Path p : (Iterable<Path>) walk::iterator) {
                    if (!Files.isRegularFile(p)) continue;
                    try {
                        byte[] data = Files.readAllBytes(p);
                        zip.putNextEntry(new ZipEntry("saves/" + root.relativize(p).toString().replace('\\', '/')));
                        zip.write(data);
                        zip.closeEntry();
                        files++;
                    } catch (Exception e) { Log.warn("Backup skipped " + p + ": " + e); }
                }
            }
            if (!tmp.renameTo(out)) { Log.warn("Could not rename backup " + tmp); return; }
            Log.info("Backed up " + files + " save file(s) to " + out);
            File[] old = cfg.backupsDir.listFiles((d, n) -> n.startsWith("saves-") && n.endsWith(".zip"));
            if (old != null && old.length > cfg.backupKeep) {
                Arrays.sort(old);
                for (int i = 0; i < old.length - cfg.backupKeep; i++) if (old[i].delete()) Log.info("Deleted old backup " + old[i].getName());
            }
        } catch (Throwable t) {
            Log.error("Save backup failed (game not affected)", t);
        }
    }
}
