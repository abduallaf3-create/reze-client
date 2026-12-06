package gg.reze.client;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;

/** Compass bar, the waypoint screens, and the world map. */
public final class MapScreens {
    private MapScreens() {}

    static boolean in(int[] b, double x, double y) { return b != null && x >= b[0] && x < b[0] + b[2] && y >= b[1] && y < b[1] + b[3]; }

    static void button(DrawContext c, int[] b, String label, boolean primary, boolean hover) {
        if (primary) {
            Ui.pill(c, b[0], b[1], b[2], b[3], Ui.s2(), Ui.lerp(Ui.s2(), Ui.s1(), 0.6f));
            if (hover) Ui.round(c, b[0], b[1], b[2], b[3], b[3] / 2, 0x26FFFFFF);
            Ui.bold(c, label, b[0] + (b[2] - Ui.widthBold(label)) / 2, b[1] + (b[3] - 8) / 2, Ui.ON_ACCENT);
        } else {
            Ui.panel(c, b[0], b[1], b[2], b[3], b[3] / 2, hover ? Ui.CARD_HI : Ui.CARD, Ui.LINE);
            Ui.bold(c, label, b[0] + (b[2] - Ui.widthBold(label)) / 2, b[1] + (b[3] - 8) / 2, Ui.TEXT);
        }
    }

    // ---------------- compass bar (HUD) ----------------

    public static class Compass extends Module {
        public Compass() { super("compass", "Compass", "A bar with north, south and your waypoints", "Map", false); }
        @Override public boolean isHud() { return true; }
        @Override public float defX() { return 0.5f; }
        @Override public float defY() { return 0.0f; }
        @Override public int width(boolean p) { return 190; }
        @Override public int height(boolean p) { return 20; }

        @Override public void draw(DrawContext c, int x, int y, boolean p) {
            ClientPlayerEntity pl = MinecraftClient.getInstance().player;
            float yaw = pl == null ? 0 : pl.getYaw();
            int w = 190, cx = x + w / 2;
            Ui.round(c, x, y + 3, w, 16, 8, Modules.hudBg());
            c.enableScissor(x + 6, y, x + w - 6, y + 20);
            float pxPerDeg = 1.4f;
            String[] names = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};
            for (int d = -180; d <= 540; d += 15) {
                float rel = wrap(d - yaw);
                int tx = cx + Math.round(rel * pxPerDeg);
                if (tx < x || tx > x + w) continue;
                if (d % 45 == 0) {
                    String n = names[Math.floorMod(d / 45, 8)];
                    boolean main = n.length() == 1;
                    int col = n.equals("N") ? Ui.s2() : main ? Ui.TEXT : Ui.MUTE;
                    if (main) Ui.bold(c, n, tx - Ui.widthBold(n) / 2, y + 7, col);
                    else Ui.text(c, n, tx - Ui.width(n) / 2, y + 7, col);
                } else {
                    c.fill(tx, y + 10, tx + 1, y + 13, 0x66FFFFFF);
                }
            }
            if (pl != null) {
                for (Waypoints.Point wp : Waypoints.here()) {
                    if (!wp.visible) continue;
                    double ang = Math.toDegrees(Math.atan2(-(wp.x + 0.5 - pl.getX()), wp.z + 0.5 - pl.getZ()));
                    float rel = wrap((float) ang - yaw);
                    int tx = cx + Math.round(rel * pxPerDeg);
                    if (tx < x + 4 || tx > x + w - 4) continue;
                    Ui.circle(c, tx, y + 6, 3, wp.color);
                }
            }
            c.disableScissor();
            c.fill(cx, y + 2, cx + 1, y + 6, Ui.s2());
        }

        static float wrap(float a) {
            a %= 360;
            if (a > 180) a -= 360;
            if (a < -180) a += 360;
            return a;
        }
    }

    // ---------------- add waypoint (B) ----------------

    public static class AddWaypoint extends Screen {
        private String name;
        private int color = Waypoints.nextColor();
        private final int x, y, z;
        private int[] save, cancel;
        private final List<int[]> swatches = new ArrayList<>();
        private final long opened = System.currentTimeMillis();

        public AddWaypoint() {
            super(Text.literal("Add waypoint"));
            ClientPlayerEntity pl = MinecraftClient.getInstance().player;
            x = pl == null ? 0 : pl.getBlockX();
            y = pl == null ? 0 : pl.getBlockY();
            z = pl == null ? 0 : pl.getBlockZ();
            name = "Waypoint " + (Waypoints.all().size() + 1);
        }

        @Override public boolean shouldPause() { return false; }

        @Override public void render(DrawContext c, int mx, int my, float d) {
            c.fill(0, 0, width, height, 0x80070915);
            int w = 240, h = 132, px = (width - w) / 2, py = (height - h) / 2;
            Ui.panel(c, px, py, w, h, 12, Ui.alpha(Ui.INK, 0xF4), Ui.alpha(Ui.s1(), 0x66));
            Ui.iconTile(c, "pin", px + 14, py + 14, 24, 1);
            Ui.title(c, "Add waypoint", px + 46, py + 15, Ui.TEXT);
            Ui.text(c, x + ", " + y + ", " + z + "  in the " + MapData.dimension().replace("the_", ""), px + 46, py + 30, Ui.MUTE);
            // name field
            Ui.panel(c, px + 14, py + 50, w - 28, 22, 8, Ui.DEEP, Ui.alpha(color, 0xAA));
            boolean blink = (System.currentTimeMillis() - opened) / 500 % 2 == 0;
            Ui.text(c, Ui.fit(name, w - 50) + (blink ? "|" : ""), px + 22, py + 57, Ui.TEXT);
            // colours
            swatches.clear();
            for (int i = 0; i < Waypoints.COLORS.length; i++) {
                int sx = px + 14 + i * 20, sy = py + 80;
                if (Waypoints.COLORS[i] == color) Ui.circle(c, sx + 8, sy + 8, 9, 0xFFFFFFFF);
                Ui.circle(c, sx + 8, sy + 8, 7, Waypoints.COLORS[i]);
                swatches.add(new int[]{sx, sy, 16, 16, i});
            }
            save = new int[]{px + w - 14 - 70, py + h - 32, 70, 20};
            cancel = new int[]{px + w - 14 - 70 - 8 - 64, py + h - 32, 64, 20};
            button(c, cancel, "Cancel", false, in(cancel, mx, my));
            button(c, save, "Save", true, in(save, mx, my));
        }

        private void done() {
            if (!name.isBlank()) Waypoints.add(name.trim(), x, y, z, color, false);
            close();
        }

        @Override public boolean mouseClicked(Click click, boolean dbl) {
            double cx = click.x(), cy = click.y();
            if (in(save, cx, cy)) { done(); return true; }
            if (in(cancel, cx, cy)) { close(); return true; }
            for (int[] s : swatches) if (in(s, cx, cy)) { color = Waypoints.COLORS[s[4]]; return true; }
            return super.mouseClicked(click, dbl);
        }

        @Override public boolean keyPressed(KeyInput k) {
            int code = k.getKeycode();
            if (code == 257 || code == 335) { done(); return true; }                 // Enter
            if (code == 259) { if (!name.isEmpty()) name = name.substring(0, name.length() - 1); return true; }
            return super.keyPressed(k);
        }

        @Override public boolean charTyped(CharInput in) {
            if (in.isValidChar() && name.length() < 32) { name += in.asString(); return true; }
            return super.charTyped(in);
        }
    }

    // ---------------- waypoint list (U) ----------------

    public static class WaypointList extends Screen {
        private final List<Object[]> hits = new ArrayList<>();
        private float scroll, scrollTarget;

        public WaypointList() { super(Text.literal("Waypoints")); }

        @Override public boolean shouldPause() { return false; }

        @Override public void render(DrawContext c, int mx, int my, float d) {
            hits.clear();
            scroll += (scrollTarget - scroll) * 0.35f;
            c.fill(0, 0, width, height, 0x9C070915);
            int w = Math.min(360, width - 24), h = Math.min(280, height - 24), px = (width - w) / 2, py = (height - h) / 2;
            Ui.panel(c, px, py, w, h, 12, Ui.alpha(Ui.INK, 0xF4), Ui.alpha(Ui.s1(), 0x66));
            Ui.iconTile(c, "pin", px + 14, py + 14, 24, 0);
            Ui.title(c, "Waypoints", px + 46, py + 15, Ui.TEXT);
            List<Waypoints.Point> list = Waypoints.here();
            Ui.text(c, list.size() + " in the " + MapData.dimension().replace("the_", ""), px + 46, py + 30, Ui.MUTE);
            int[] add = {px + w - 14 - 96, py + 17, 96, 20};
            button(c, add, "Add here", true, in(add, mx, my));
            hits.add(new Object[]{"add", add, null});
            c.fill(px + 14, py + 48, px + w - 14, py + 49, 0x14FFFFFF);

            int bodyY = py + 56, bodyH = h - 66;
            float max = Math.max(0, list.size() * 34 - bodyH);
            scrollTarget = Math.max(0, Math.min(max, scrollTarget));
            c.enableScissor(px + 10, bodyY, px + w - 10, bodyY + bodyH);
            for (int i = 0; i < list.size(); i++) {
                Waypoints.Point p = list.get(i);
                int ry = bodyY + i * 34 - Math.round(scroll), rx = px + 14, rw = w - 28;
                if (ry + 30 < bodyY || ry > bodyY + bodyH) continue;
                boolean hv = mx >= rx && mx < rx + rw && my >= ry && my < ry + 30 && my >= bodyY && my < bodyY + bodyH;
                Ui.panel(c, rx, ry, rw, 30, 8, hv ? Ui.CARD_HI : Ui.CARD, Ui.alpha(0xFFFFFF, 0x10));
                Ui.circle(c, rx + 15, ry + 15, 6, p.visible ? p.color : Ui.alpha(p.color, 0x55));
                if (p.death) Ui.icon(c, "skull", rx + 10, ry + 10, 10, Ui.ON_ACCENT);
                Ui.bold(c, Ui.fit(p.name, rw - 150, true), rx + 28, ry + 6, p.visible ? Ui.TEXT : Ui.MUTE);
                Ui.text(c, p.x + ", " + p.y + ", " + p.z, rx + 28, ry + 18, Ui.MUTE);
                String dist = Waypoints.distance(p) + " m";
                Ui.bold(c, dist, rx + rw - 62 - Ui.widthBold(dist), ry + 11, Ui.s2());
                int[] eye = {rx + rw - 52, ry + 5, 20, 20}, del = {rx + rw - 28, ry + 5, 20, 20};
                if (in(eye, mx, my)) Ui.round(c, eye[0], eye[1], 20, 20, 6, Ui.RAISE);
                if (in(del, mx, my)) Ui.round(c, del[0], del[1], 20, 20, 6, 0x40FF4F6E);
                Ui.icon(c, p.visible ? "eye" : "eyeoff", eye[0] + 4, eye[1] + 4, 12, Ui.MUTE);
                Ui.icon(c, "trash", del[0] + 4, del[1] + 4, 12, in(del, mx, my) ? 0xFFFF8FA3 : Ui.MUTE);
                hits.add(new Object[]{"eye", eye, p});
                hits.add(new Object[]{"del", del, p});
            }
            if (list.isEmpty()) Ui.text(c, "No waypoints here yet. Press B or Add here to save this spot.", px + 16, bodyY + 6, Ui.MUTE);
            c.disableScissor();
        }

        @Override public boolean mouseClicked(Click click, boolean dbl) {
            for (Object[] hb : hits) {
                if (!in((int[]) hb[1], click.x(), click.y())) continue;
                Waypoints.Point p = (Waypoints.Point) hb[2];
                switch ((String) hb[0]) {
                    case "add": client.setScreen(new AddWaypoint()); return true;
                    case "eye": p.visible = !p.visible; Waypoints.save(); return true;
                    case "del": Waypoints.remove(p); return true;
                    default: break;
                }
            }
            return super.mouseClicked(click, dbl);
        }

        @Override public boolean mouseScrolled(double x, double y, double h, double v) { scrollTarget -= (float) v * 24; return true; }
    }

    // ---------------- world map (M) ----------------

    public static class WorldMap extends Screen {
        static final int SIZE = 512;
        static final Identifier ID = Identifier.of("reze", "worldmap");
        private static NativeImageBackedTexture tex;
        private static final RenderPipeline PIPE = RenderPipelines.GUI_TEXTURED;
        private final int originX, originZ;
        private float zoom = 1f, panX, panZ;  // pan in blocks from the player
        private double dragX, dragY;
        private boolean dragging;

        public WorldMap() {
            super(Text.literal("World map"));
            MinecraftClient mc = MinecraftClient.getInstance();
            ClientPlayerEntity pl = mc.player;
            originX = pl == null ? 0 : pl.getBlockX();
            originZ = pl == null ? 0 : pl.getBlockZ();
            if (pl != null && mc.world != null) {
                if (tex == null) {
                    tex = new NativeImageBackedTexture(() -> "reze-worldmap", SIZE, SIZE, false);
                    mc.getTextureManager().registerTexture(ID, tex);
                }
                int[] px = new int[SIZE * SIZE];
                MapData.render(mc.world, originX, pl.getBlockY(), originZ, SIZE, 1,
                        MapData.underground(mc.world, originX, pl.getBlockY(), originZ), px);
                NativeImage img = tex.getImage();
                for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) img.setColorArgb(x, y, px[y * SIZE + x]);
                tex.upload();
            }
        }

        @Override public boolean shouldPause() { return false; }

        @Override public void render(DrawContext c, int mx, int my, float d) {
            MinecraftClient mc = MinecraftClient.getInstance();
            ClientPlayerEntity pl = mc.player;
            c.fill(0, 0, width, height, 0xF010142A);
            int cx = width / 2, cy = height / 2;
            if (tex != null) {
                // the 512 block texture drawn at `zoom` GUI pixels per block, centred on (originX+panX, originZ+panZ)
                int size = Math.round(SIZE * zoom);
                int x0 = cx - Math.round((SIZE / 2f + panX) * zoom), y0 = cy - Math.round((SIZE / 2f + panZ) * zoom);
                c.drawTexture(PIPE, ID, x0, y0, 0, 0, size, size, SIZE, SIZE, SIZE, SIZE, 0xFFFFFFFF);
                if (pl != null) {
                    for (Waypoints.Point w : Waypoints.here()) {
                        if (!w.visible) continue;
                        int wx = cx + Math.round((w.x - originX - panX) * zoom), wz = cy + Math.round((w.z - originZ - panZ) * zoom);
                        Ui.circle(c, wx, wz, 5, 0xD0000000);
                        Ui.circle(c, wx, wz, 4, w.color);
                        Ui.shadow(c, w.name, wx + 7, wz - 4, Ui.TEXT);
                    }
                    int ppx = cx + Math.round((float) (pl.getX() - originX - panX) * zoom), ppz = cy + Math.round((float) (pl.getZ() - originZ - panZ) * zoom);
                    c.getMatrices().pushMatrix();
                    c.getMatrices().translate(ppx, ppz);
                    c.getMatrices().rotate((float) Math.toRadians(pl.getYaw() + 180));
                    Ui.icon(c, "arrow", -7, -7, 14, 0xFFFFFFFF);
                    c.getMatrices().popMatrix();
                }
            }
            // header
            Ui.panel(c, 12, 12, 250, 34, 10, Ui.alpha(Ui.INK, 0xEE), Ui.alpha(Ui.s1(), 0x55));
            Ui.icon(c, "map", 22, 21, 14, Ui.s2());
            Ui.bold(c, "World map", 42, 18, Ui.TEXT);
            int bx = Math.round(originX + panX - (cx - mx) / zoom), bz = Math.round(originZ + panZ - (cy - my) / zoom);
            Ui.text(c, "Mouse at " + bx + ", " + bz + "   Drag to move, scroll to zoom", 42, 30, Ui.MUTE);
            String tip = "Loaded area around you. Esc to close.";
            Ui.text(c, tip, width - Ui.width(tip) - 14, height - 16, Ui.MUTE);
        }

        @Override public boolean mouseClicked(Click click, boolean dbl) {
            dragging = true; dragX = click.x(); dragY = click.y();
            return true;
        }

        @Override public boolean mouseDragged(Click click, double dx, double dy) {
            if (!dragging) return false;
            panX -= (float) (click.x() - dragX) / zoom;
            panZ -= (float) (click.y() - dragY) / zoom;
            dragX = click.x(); dragY = click.y();
            panX = Math.max(-SIZE / 2f, Math.min(SIZE / 2f, panX));
            panZ = Math.max(-SIZE / 2f, Math.min(SIZE / 2f, panZ));
            return true;
        }

        @Override public boolean mouseReleased(Click click) { dragging = false; return true; }

        @Override public boolean mouseScrolled(double x, double y, double h, double v) {
            zoom = Math.max(0.25f, Math.min(6f, zoom * (v > 0 ? 1.25f : 0.8f)));
            return true;
        }

        @Override public boolean keyPressed(KeyInput k) {
            if (k.getKeycode() == 77) { close(); return true; } // M closes it again
            return super.keyPressed(k);
        }
    }
}
