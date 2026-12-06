package gg.reze.client;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/** Waypoints, kept per world/server in config/reze-waypoints/. */
public final class Waypoints {
    private Waypoints() {}

    public static final int[] COLORS = {0xFFFF4F8B, 0xFFFFB347, 0xFF5CF2FF, 0xFF9B5CFF, 0xFF22D3A6, 0xFFC6F25C, 0xFFFFFFFF, 0xFFFF6B6B};

    public static final class Point {
        public String name, dim;
        public int x, y, z, color;
        public boolean visible = true, death;
    }

    private static final List<Point> POINTS = new ArrayList<>();
    private static String loadedFor = null;

    private static Path dir() {
        Path d;
        try { d = FabricLoader.getInstance().getConfigDir(); } catch (Throwable t) { d = Path.of("config"); }
        return d.resolve("reze-waypoints");
    }

    /** Waypoints for the current world, loading them when the world changes. */
    public static List<Point> all() {
        String id = MapData.worldId();
        if (!id.equals(loadedFor)) load(id);
        return POINTS;
    }

    public static List<Point> here() {
        String dim = MapData.dimension();
        List<Point> out = new ArrayList<>();
        for (Point p : all()) if (dim.equals(p.dim)) out.add(p);
        return out;
    }

    private static void load(String id) {
        POINTS.clear();
        loadedFor = id;
        Properties pr = new Properties();
        try (Reader r = Files.newBufferedReader(dir().resolve(id + ".properties"), StandardCharsets.UTF_8)) {
            pr.load(r);
        } catch (Exception ignored) {
            return;
        }
        for (int i = 0; pr.getProperty(i + ".name") != null; i++) {
            try {
                Point p = new Point();
                p.name = pr.getProperty(i + ".name");
                p.dim = pr.getProperty(i + ".dim", "overworld");
                p.x = Integer.parseInt(pr.getProperty(i + ".x"));
                p.y = Integer.parseInt(pr.getProperty(i + ".y"));
                p.z = Integer.parseInt(pr.getProperty(i + ".z"));
                p.color = (int) Long.parseLong(pr.getProperty(i + ".color", "FFFF4F8B"), 16);
                p.visible = !"false".equals(pr.getProperty(i + ".visible"));
                p.death = "true".equals(pr.getProperty(i + ".death"));
                POINTS.add(p);
            } catch (Exception ignored) {
                // skip a broken entry
            }
        }
    }

    public static void save() {
        if (loadedFor == null) return;
        Properties pr = new Properties();
        for (int i = 0; i < POINTS.size(); i++) {
            Point p = POINTS.get(i);
            pr.setProperty(i + ".name", p.name);
            pr.setProperty(i + ".dim", p.dim);
            pr.setProperty(i + ".x", String.valueOf(p.x));
            pr.setProperty(i + ".y", String.valueOf(p.y));
            pr.setProperty(i + ".z", String.valueOf(p.z));
            pr.setProperty(i + ".color", Integer.toHexString(p.color).toUpperCase());
            pr.setProperty(i + ".visible", String.valueOf(p.visible));
            pr.setProperty(i + ".death", String.valueOf(p.death));
        }
        try {
            Files.createDirectories(dir());
            Path f = dir().resolve(loadedFor + ".properties");
            try (Writer w = Files.newBufferedWriter(f, StandardCharsets.UTF_8)) {
                pr.store(w, "Reze waypoints");
            }
        } catch (Exception e) {
            System.err.println("[Reze] could not save waypoints: " + e);
        }
    }

    public static Point add(String name, int x, int y, int z, int color, boolean death) {
        all();
        Point p = new Point();
        p.name = name;
        p.dim = MapData.dimension();
        p.x = x; p.y = y; p.z = z;
        p.color = color;
        p.death = death;
        POINTS.add(p);
        save();
        return p;
    }

    public static void remove(Point p) {
        POINTS.remove(p);
        save();
    }

    public static int nextColor() { return COLORS[all().size() % COLORS.length]; }

    // ---- death point ----
    private static boolean wasDead;

    static void tick() {
        ClientPlayerEntity pl = MinecraftClient.getInstance().player;
        if (pl == null) { wasDead = false; return; }
        boolean dead = pl.isDead() || pl.getHealth() <= 0;
        if (dead && !wasDead && Config.bool("deathpoint.on", true)) {
            all().removeIf(p -> p.death);
            add("Death", pl.getBlockX(), pl.getBlockY(), pl.getBlockZ(), 0xFFFF6B6B, true);
        }
        wasDead = dead;
    }

    public static int distance(Point p) {
        ClientPlayerEntity pl = MinecraftClient.getInstance().player;
        if (pl == null) return 0;
        double dx = p.x + 0.5 - pl.getX(), dy = p.y - pl.getY(), dz = p.z + 0.5 - pl.getZ();
        return (int) Math.round(Math.sqrt(dx * dx + dy * dy + dz * dz));
    }
}
