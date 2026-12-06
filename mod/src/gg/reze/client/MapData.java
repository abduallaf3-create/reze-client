package gg.reze.client;

import net.minecraft.block.BlockState;
import net.minecraft.block.MapColor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;

/** Reads block colours from the loaded world for the minimap and the world map. */
public final class MapData {
    private MapData() {}

    private static Heightmap.Type surface;
    private static final BlockPos.Mutable POS = new BlockPos.Mutable(0, 0, 0);

    static Heightmap.Type surface() {
        if (surface == null) {
            for (Heightmap.Type t : Heightmap.Type.values()) {
                if ("WORLD_SURFACE".equals(t.getId())) surface = t;
            }
        }
        return surface;
    }

    static int shade(int rgb, float f) {
        int r = Math.min(255, Math.round((rgb >> 16 & 255) * f));
        int g = Math.min(255, Math.round((rgb >> 8 & 255) * f));
        int b = Math.min(255, Math.round((rgb & 255) * f));
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    static int colorOf(ClientWorld w, int x, int y, int z) {
        BlockState st = w.getBlockState(POS.set(x, y, z));
        if (st == null || st.isAir()) return 0;
        MapColor mc = st.getMapColor(w, POS);
        return mc == null ? 0 : mc.color;
    }

    /** True when the player is under a roof (a cave or a building with a ceiling well above). */
    public static boolean underground(ClientWorld w, int px, int py, int pz) {
        Heightmap.Type t = surface();
        return t != null && w.getTopY(t, px, pz) > py + 4 && py < 62 + 8;
    }

    /**
     * Fill argb[size*size] with the area around (cx, cz), `scale` blocks per pixel.
     * Surface mode: top block colour shaded by height (like Minecraft's maps).
     * Cave mode: the first solid block at or below the player's level.
     */
    public static void render(ClientWorld w, int cx, int cy, int cz, int size, int scale, boolean cave, int[] argb) {
        Heightmap.Type t = surface();
        if (t == null) return;
        int half = size / 2;
        int[] heights = new int[size + 1];
        // heights of the row just north of the first row, for shading
        for (int px = 0; px < size; px++) {
            int x = cx + (px - half) * scale, z = cz + (-1 - half) * scale;
            heights[px] = w.isChunkLoaded(x >> 4, z >> 4) ? w.getTopY(t, x, z) : Integer.MIN_VALUE;
        }
        for (int pz = 0; pz < size; pz++) {
            for (int px = 0; px < size; px++) {
                int x = cx + (px - half) * scale, z = cz + (pz - half) * scale;
                int idx = pz * size + px;
                if (!w.isChunkLoaded(x >> 4, z >> 4)) {
                    argb[idx] = 0xFF10142A;
                    heights[px] = Integer.MIN_VALUE;
                    continue;
                }
                if (cave) {
                    int color = 0, depth = 0;
                    for (int y = cy + 1; y > cy - 12; y--) {
                        int c = colorOf(w, x, y, z);
                        if (c != 0) { color = c; break; }
                        depth++;
                    }
                    argb[idx] = color == 0 ? 0xFF07080F : shade(color, Math.max(0.35f, 1f - depth * 0.07f));
                    continue;
                }
                int top = w.getTopY(t, x, z);
                int color = colorOf(w, x, top - 1, z);
                int north = heights[px];
                heights[px] = top;
                if (color == 0) { argb[idx] = 0xFF10142A; continue; }
                float f = north == Integer.MIN_VALUE || top == north ? 0.88f : top > north ? 1.0f : 0.74f;
                if ((color & 0xFFFFFF) == 0x4040FF) { // water: show how deep it is
                    int d = 0;
                    while (d < 10 && colorOf(w, x, top - 2 - d, z) == color) d++;
                    f = 1.0f - d * 0.05f;
                }
                argb[idx] = shade(color, f);
            }
        }
    }

    /** Name of the world or server, used to keep waypoints apart. */
    public static String worldId() {
        MinecraftClient mc = MinecraftClient.getInstance();
        String base;
        if (mc.getCurrentServerEntry() != null && mc.getCurrentServerEntry().address != null) base = "mp_" + mc.getCurrentServerEntry().address;
        else if (mc.getServer() != null && mc.getServer().getSaveProperties() != null) base = "sp_" + mc.getServer().getSaveProperties().getLevelName();
        else base = "unknown";
        return base.replaceAll("[^A-Za-z0-9._-]", "_");
    }

    public static String dimension() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null || mc.world.getRegistryKey() == null) return "overworld";
        String d = String.valueOf(mc.world.getRegistryKey().getValue());
        return d.substring(d.indexOf(':') + 1);
    }
}
