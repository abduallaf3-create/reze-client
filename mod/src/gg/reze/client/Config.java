package gg.reze.client;

import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** Settings saved to config/reze-client.properties: which modules are on, HUD positions, theme. */
public final class Config {
    private Config() {}

    private static final Properties P = new Properties();
    private static long dirtyAt = 0;

    private static Path file() {
        Path dir;
        try {
            dir = FabricLoader.getInstance().getConfigDir();
        } catch (Throwable t) {
            dir = Path.of("config");
        }
        return dir.resolve("reze-client.properties");
    }

    public static void load() {
        try (Reader r = Files.newBufferedReader(file(), StandardCharsets.UTF_8)) {
            P.load(r);
        } catch (Exception ignored) {
            // first start or unreadable file: defaults are used
        }
    }

    public static void save() {
        try {
            Path f = file();
            Files.createDirectories(f.getParent());
            Path tmp = f.resolveSibling(f.getFileName() + ".tmp");
            try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                P.store(w, "Reze Client");
            }
            Files.move(tmp, f, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            System.err.println("[Reze] could not save settings: " + e);
        }
        dirtyAt = 0;
    }

    /** Save a moment after the last change, so dragging does not write every frame. */
    public static void markDirty() { dirtyAt = System.currentTimeMillis(); }

    public static void tick() {
        if (dirtyAt != 0 && System.currentTimeMillis() - dirtyAt > 800) save();
    }

    public static boolean bool(String key, boolean def) {
        String v = P.getProperty(key);
        return v == null ? def : v.equals("true");
    }

    public static void setBool(String key, boolean v) { P.setProperty(key, Boolean.toString(v)); markDirty(); }

    public static float num(String key, float def) {
        try { return Float.parseFloat(P.getProperty(key)); } catch (Exception e) { return def; }
    }

    public static void setNum(String key, float v) { P.setProperty(key, Float.toString(v)); markDirty(); }

    public static int theme() { return Math.floorMod((int) num("theme", 0), Ui.THEME_NAMES.length); }

    public static void theme(int t) { setNum("theme", t); }
}
