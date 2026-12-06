package gg.reze.client;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;

/** The HUD minimap: block colours, height shading, cave mode, mob radar, waypoints, your arrow. */
public class Minimap extends Module {
    static final int TEX = 128;                 // texture pixels
    static final Identifier ID = Identifier.of("reze", "minimap");
    private static final RenderPipeline PIPE = RenderPipelines.GUI_TEXTURED;

    private NativeImageBackedTexture texture;
    private final int[] pixels = new int[TEX * TEX];
    private int lastX = Integer.MIN_VALUE, lastZ, lastScale;
    private long lastDraw;
    private boolean lastCave;

    public static final int[] ZOOMS = {1, 2, 4};

    public Minimap() { super("minimap", "Minimap", "Map of the area around you, with mobs and waypoints", "Map", true); }

    @Override public boolean isHud() { return true; }
    @Override public float defX() { return 0.995f; }
    @Override public float defY() { return 0.01f; }

    int size() { return Math.round(Config.num("minimap.size", 92)); }
    static int zoom() { return ZOOMS[Math.floorMod((int) Config.num("minimap.zoom", 1), ZOOMS.length)]; }
    static void cycleZoom(int d) { Config.setNum("minimap.zoom", Math.floorMod((int) Config.num("minimap.zoom", 1) + d, ZOOMS.length)); }

    @Override public int width(boolean p) { return size() + 8; }
    @Override public int height(boolean p) { return size() + 8 + (Config.bool("minimap.coords", true) ? 14 : 0); }

    private void ensureTexture() {
        if (texture != null) return;
        texture = new NativeImageBackedTexture(() -> "reze-minimap", TEX, TEX, false);
        MinecraftClient.getInstance().getTextureManager().registerTexture(ID, texture);
    }

    private void refresh(ClientPlayerEntity pl) {
        MinecraftClient mc = MinecraftClient.getInstance();
        int scale = zoom();
        int px = pl.getBlockX(), py = pl.getBlockY(), pz = pl.getBlockZ();
        boolean cave = Config.bool("caves.on", true) && MapData.underground(mc.world, px, py, pz);
        long now = System.currentTimeMillis();
        boolean moved = Math.abs(px - lastX) >= scale || Math.abs(pz - lastZ) >= scale;
        if (!moved && scale == lastScale && cave == lastCave && now - lastDraw < 1000) return;
        MapData.render(mc.world, px, py, pz, TEX, scale, cave, pixels);
        NativeImage img = texture.getImage();
        for (int y = 0; y < TEX; y++)
            for (int x = 0; x < TEX; x++) img.setColorArgb(x, y, pixels[y * TEX + x]);
        texture.upload();
        lastX = px; lastZ = pz; lastScale = scale; lastDraw = now; lastCave = cave;
    }

    @Override
    public void draw(DrawContext c, int x, int y, boolean preview) {
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientPlayerEntity pl = mc.player;
        int s = size();
        Ui.panel(c, x, y, s + 8, s + 8, 10, Ui.alpha(Ui.INK, 0xE6), Ui.alpha(Ui.s1(), 0x66));
        int mx = x + 4, my = y + 4;
        if (pl == null || mc.world == null) {
            Ui.round(c, mx, my, s, s, 6, 0xFF2A4A2E);
        } else {
            ensureTexture();
            refresh(pl);
            // show the middle `s` pixels of the texture, 1 texture pixel per GUI pixel
            int off = (TEX - s) / 2;
            c.drawTexture(PIPE, ID, mx, my, off, off, s, s, s, s, TEX, TEX, 0xFFFFFFFF);
            int cx = mx + s / 2, cy = my + s / 2, scale = zoom();

            // radar
            if (Config.bool("radar.on", true)) {
                for (Entity e : mc.world.getEntities()) {
                    if (e == pl) continue;
                    double dx = (e.getX() - pl.getX()) / scale, dz = (e.getZ() - pl.getZ()) / scale;
                    if (Math.abs(dx) > s / 2.0 - 2 || Math.abs(dz) > s / 2.0 - 2) continue;
                    if (Math.abs(e.getY() - pl.getY()) > 24) continue;
                    int col = e instanceof PlayerEntity ? 0xFFFFFFFF : e instanceof Monster ? 0xFFFF5A6E : 0xFFFFD35A;
                    if (!(e instanceof PlayerEntity) && !(e instanceof Monster) && !Config.bool("animals.on", true)) continue;
                    int ex = cx + (int) Math.round(dx), ez = cy + (int) Math.round(dz);
                    Ui.circle(c, ex, ez, e instanceof PlayerEntity ? 3 : 2, 0xC0000000);
                    Ui.circle(c, ex, ez, e instanceof PlayerEntity ? 2 : 1, col);
                }
            }

            // waypoints, kept at the edge when far away
            if (Config.bool("waypoints.on", true)) {
                for (Waypoints.Point w : Waypoints.here()) {
                    if (!w.visible) continue;
                    double dx = (w.x + 0.5 - pl.getX()) / scale, dz = (w.z + 0.5 - pl.getZ()) / scale;
                    double lim = s / 2.0 - 4, m = Math.max(Math.abs(dx), Math.abs(dz));
                    if (m > lim) { dx = dx / m * lim; dz = dz / m * lim; }
                    int wx = cx + (int) Math.round(dx), wz = cy + (int) Math.round(dz);
                    Ui.circle(c, wx, wz, 4, 0xD0000000);
                    Ui.circle(c, wx, wz, 3, w.color);
                }
            }

            // you: an arrow turned to where you look
            c.getMatrices().pushMatrix();
            c.getMatrices().translate(cx, cy);
            c.getMatrices().rotate((float) Math.toRadians(pl.getYaw() + 180));
            Ui.icon(c, "arrow", -6, -6, 12, 0xFFFFFFFF);
            c.getMatrices().popMatrix();

            // north marker
            Ui.circle(c, cx, my + 6, 5, Ui.alpha(Ui.INK, 0xE0));
            Ui.bold(c, "N", cx - Ui.widthBold("N") / 2, my + 3, Ui.s2());
            if (scale != 1) {
                String z = scale + "x";
                Ui.text(c, z, mx + s - Ui.width(z) - 3, my + s - 11, 0xCCFFFFFF);
            }
        }
        if (Config.bool("minimap.coords", true)) {
            String t = pl == null ? "120, 64, -35" : pl.getBlockX() + ", " + pl.getBlockY() + ", " + pl.getBlockZ();
            int tw = Ui.width(t) + 12, tx = x + (s + 8 - tw) / 2, ty = y + s + 10;
            Ui.round(c, tx, ty, tw, 12, 6, Modules.hudBg());
            Ui.text(c, t, tx + 6, ty + 3, Ui.TEXT);
        }
    }
}
