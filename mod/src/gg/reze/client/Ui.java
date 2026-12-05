package gg.reze.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

/** Drawing helpers in the Reze look: deep navy panels, a fuse gradient for "on". */
public final class Ui {
    private Ui() {}

    public static final int INK = 0xFF141A2E;
    public static final int DEEP = 0xFF0F1424;
    public static final int PANEL = 0xFF1B2340;
    public static final int RAISE = 0xFF232C4E;
    public static final int LINE = 0xFF2B355A;
    public static final int TEXT = 0xFFE9ECF8;
    public static final int MUTE = 0xFF8F98BB;

    // Accent pairs per theme: {spark start (pink), spark end (amber)}
    private static final int[][] THEMES = {
            {0xFFFF4F8B, 0xFFFFB347}, // fuse
            {0xFF9B5CFF, 0xFF5CF2FF}, // neon
            {0xFF7CC8FF, 0xFFE6F6FF}, // frost
            {0xFF22D3A6, 0xFFC6F25C}, // venom
            {0xFF9A8FB0, 0xFFEFE9DF}, // ash
    };
    public static final String[] THEME_NAMES = {"Fuse", "Neon", "Frost", "Venom", "Ash"};

    public static int s1() { return THEMES[Config.theme()][0]; }
    public static int s2() { return THEMES[Config.theme()][1]; }

    public static TextRenderer font() { return MinecraftClient.getInstance().textRenderer; }

    public static int lerp(int a, int b, float t) {
        int aa = a >>> 24, ar = a >> 16 & 255, ag = a >> 8 & 255, ab = a & 255;
        int ba = b >>> 24, br = b >> 16 & 255, bg = b >> 8 & 255, bb = b & 255;
        return (int) (aa + (ba - aa) * t) << 24 | (int) (ar + (br - ar) * t) << 16
                | (int) (ag + (bg - ag) * t) << 8 | (int) (ab + (bb - ab) * t);
    }

    public static int alpha(int color, int a) { return (a & 255) << 24 | (color & 0xFFFFFF); }

    /** Rectangle with softly cut corners (radius 1-3 px). */
    public static void round(DrawContext c, int x, int y, int w, int h, int r, int color) {
        if (w <= 0 || h <= 0) return;
        r = Math.min(r, Math.min(w, h) / 2);
        if (r <= 0) { c.fill(x, y, x + w, y + h, color); return; }
        c.fill(x, y + r, x + w, y + h - r, color);
        for (int i = 0; i < r; i++) {
            int inset = r - (int) Math.round(Math.sqrt(r * r - (r - i - 0.5) * (r - i - 0.5)));
            c.fill(x + inset, y + i, x + w - inset, y + i + 1, color);
            c.fill(x + inset, y + h - i - 1, x + w - inset, y + h - i, color);
        }
    }

    public static void outline(DrawContext c, int x, int y, int w, int h, int color) {
        c.fill(x, y, x + w, y + 1, color);
        c.fill(x, y + h - 1, x + w, y + h, color);
        c.fill(x, y + 1, x + 1, y + h - 1, color);
        c.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
    }

    /** Horizontal gradient bar, drawn as thin vertical slices. */
    public static void gradient(DrawContext c, int x, int y, int w, int h, int from, int to) {
        if (w <= 0) return;
        int step = Math.max(1, w / 24);
        for (int i = 0; i < w; i += step) {
            int sw = Math.min(step, w - i);
            c.fill(x + i, y, x + i + sw, y + h, lerp(from, to, (i + sw / 2f) / w));
        }
    }

    /** The on/off switch: a pill with a fuse gradient when on. t = 0..1 animation. */
    public static void toggle(DrawContext c, int x, int y, float t) {
        int w = 20, h = 10;
        round(c, x, y, w, h, 3, 0xFF323C66);
        if (t > 0.01f) {
            int gw = Math.round((w - 2) * t);
            gradient(c, x + 1, y + 2, gw, h - 4, s1(), s2());
            gradient(c, x + 2, y + 1, Math.max(0, gw - 2), h - 2, s1(), s2());
        }
        int knob = x + 1 + Math.round((w - 10) * t);
        round(c, knob, y + 1, 8, 8, 3, lerp(0xFFC9CFE6, 0xFFFFFFFF, t));
    }

    public static void text(DrawContext c, String s, int x, int y, int color) {
        c.drawText(font(), s, x, y, color, false);
    }

    public static void shadow(DrawContext c, String s, int x, int y, int color) {
        c.drawText(font(), s, x, y, color, true);
    }

    public static int width(String s) { return font().getWidth(s); }

    public static String fit(String s, int max) {
        if (width(s) <= max) return s;
        while (s.length() > 1 && width(s + "...") > max) s = s.substring(0, s.length() - 1);
        return s + "...";
    }

    /** Big text: drawn scaled up around (x, y). */
    public static void big(DrawContext c, String s, int x, int y, float scale, int color) {
        c.getMatrices().pushMatrix();
        c.getMatrices().translate(x, y);
        c.getMatrices().scale(scale, scale);
        c.drawText(font(), s, 0, 0, color, false);
        c.getMatrices().popMatrix();
    }

    /** The Reze mark: a small spark. */
    public static void spark(DrawContext c, int cx, int cy, long time) {
        float f = 0.8f + 0.2f * (float) Math.sin(time / 60.0);
        int r = Math.round(3 * f);
        c.fill(cx - r, cy, cx + r + 1, cy + 1, s2());
        c.fill(cx, cy - r, cx + 1, cy + r + 1, s2());
        c.fill(cx - 1, cy - 1, cx + 2, cy + 2, 0xFFFFFFFF);
    }
}
