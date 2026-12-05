package gg.reze.client;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.MutableText;
import net.minecraft.text.Style;
import net.minecraft.text.StyleSpriteSource;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/** Drawing helpers in the Reze look: smooth rounded panels, the Inter font, tinted icons. */
public final class Ui {
    private Ui() {}

    public static final int INK = 0xFF151A33;
    public static final int DEEP = 0xFF10142A;
    public static final int CARD = 0xFF1E2546;
    public static final int CARD_HI = 0xFF27305A;
    public static final int RAISE = 0xFF2A335E;
    public static final int LINE = 0xFF313B68;
    public static final int TEXT = 0xFFF0F2FB;
    public static final int MUTE = 0xFF9AA2C6;
    public static final int DIM = 0xFF5F6890;
    public static final int ON_ACCENT = 0xFF1D1430;

    // theme: {glow (start), main (end)}
    private static final int[][] THEMES = {
            {0xFFFF4F8B, 0xFFFFB347}, // Fuse
            {0xFF9B5CFF, 0xFF5CF2FF}, // Neon
            {0xFF7CC8FF, 0xFFE6F6FF}, // Frost
            {0xFF22D3A6, 0xFFC6F25C}, // Venom
            {0xFF9A8FB0, 0xFFEFE9DF}, // Ash
    };
    public static final String[] THEME_NAMES = {"Fuse", "Neon", "Frost", "Venom", "Ash"};
    public static final String[] THEME_DESC = {"Pink spark to amber", "Violet into cyan", "Ice blue and white", "Teal and lime", "Soft grey and cream"};

    public static int s1() { return THEMES[Config.theme()][0]; }
    public static int s2() { return THEMES[Config.theme()][1]; }
    public static int s1(int t) { return THEMES[t][0]; }
    public static int s2(int t) { return THEMES[t][1]; }

    private static final Identifier ROUND = Identifier.of("reze", "textures/gui/round.png");
    private static final Identifier GLOW = Identifier.of("reze", "textures/gui/glow.png");
    private static final RenderPipeline TEX = RenderPipelines.GUI_TEXTURED;

    // ---------- fonts ----------
    private static Style ui, bold, title;

    private static Style style(String font) {
        return Style.EMPTY.withFont(new StyleSpriteSource.Font(Identifier.of("reze", font)));
    }

    public static boolean smooth() { return Config.bool("smoothFont", true); }

    public static Text t(String s) { return styled(s, 0); }
    public static Text b(String s) { return styled(s, 1); }
    public static Text h(String s) { return styled(s, 2); }

    private static Text styled(String s, int kind) {
        MutableText m = Text.literal(s);
        if (!smooth()) return m;
        if (ui == null) { ui = style("ui"); bold = style("bold"); title = style("title"); }
        return m.setStyle(kind == 0 ? ui : kind == 1 ? bold : title);
    }

    public static TextRenderer font() { return MinecraftClient.getInstance().textRenderer; }

    public static void text(DrawContext c, String s, int x, int y, int color) { c.drawText(font(), t(s), x, y, color, false); }
    public static void bold(DrawContext c, String s, int x, int y, int color) { c.drawText(font(), b(s), x, y, color, false); }
    public static void title(DrawContext c, String s, int x, int y, int color) { c.drawText(font(), h(s), x, y, color, false); }
    public static void shadow(DrawContext c, String s, int x, int y, int color) { c.drawText(font(), t(s), x, y, color, true); }

    public static int width(String s) { return font().getWidth(t(s)); }
    public static int widthBold(String s) { return font().getWidth(b(s)); }
    public static int widthTitle(String s) { return font().getWidth(h(s)); }

    public static String fit(String s, int max) { return fit(s, max, false); }

    public static String fit(String s, int max, boolean boldFont) {
        if ((boldFont ? widthBold(s) : width(s)) <= max) return s;
        while (s.length() > 1 && (boldFont ? widthBold(s + "...") : width(s + "...")) > max) s = s.substring(0, s.length() - 1);
        return s.trim() + "...";
    }

    // ---------- colour ----------
    public static int lerp(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        int aa = a >>> 24, ar = a >> 16 & 255, ag = a >> 8 & 255, ab = a & 255;
        int ba = b >>> 24, br = b >> 16 & 255, bg = b >> 8 & 255, bb = b & 255;
        return (int) (aa + (ba - aa) * t) << 24 | (int) (ar + (br - ar) * t) << 16
                | (int) (ag + (bg - ag) * t) << 8 | (int) (ab + (bb - ab) * t);
    }

    public static int alpha(int color, int a) { return (Math.max(0, Math.min(255, a))) << 24 | (color & 0xFFFFFF); }

    public static int fade(int color, float f) { return alpha(color, Math.round((color >>> 24) * f)); }

    // ---------- shapes ----------
    private static void corner(DrawContext c, int x, int y, int r, float u, float v, int color) {
        c.drawTexture(TEX, ROUND, x, y, u, v, r, r, 32, 32, 64, 64, color);
    }

    /** Rounded rectangle with smooth corners. */
    public static void round(DrawContext c, int x, int y, int w, int h, int r, int color) {
        if (w <= 0 || h <= 0 || (color >>> 24) == 0) return;
        r = Math.min(r, Math.min(w, h) / 2);
        if (r <= 0) { c.fill(x, y, x + w, y + h, color); return; }
        corner(c, x, y, r, 0, 0, color);
        corner(c, x + w - r, y, r, 32, 0, color);
        corner(c, x, y + h - r, r, 0, 32, color);
        corner(c, x + w - r, y + h - r, r, 32, 32, color);
        c.fill(x + r, y, x + w - r, y + h, color);
        c.fill(x, y + r, x + r, y + h - r, color);
        c.fill(x + w - r, y + r, x + w, y + h - r, color);
    }

    /** Rounded rectangle with a 1px border. */
    public static void panel(DrawContext c, int x, int y, int w, int h, int r, int fill, int border) {
        round(c, x, y, w, h, r, border);
        round(c, x + 1, y + 1, w - 2, h - 2, Math.max(0, r - 1), fill);
    }

    public static void circle(DrawContext c, int cx, int cy, int r, int color) {
        c.drawTexture(TEX, ROUND, cx - r, cy - r, 0, 0, r * 2, r * 2, 64, 64, 64, 64, color);
    }

    public static void glow(DrawContext c, int cx, int cy, int r, int color) {
        c.drawTexture(TEX, GLOW, cx - r, cy - r, 0, 0, r * 2, r * 2, 64, 64, 64, 64, color);
    }

    public static void icon(DrawContext c, String name, int x, int y, int size, int color) {
        c.drawTexture(TEX, Identifier.of("reze", "textures/gui/icons/" + name + ".png"), x, y, 0, 0, size, size, 64, 64, 64, 64, color);
    }

    /** Horizontal gradient, drawn as thin vertical slices. */
    public static void gradient(DrawContext c, int x, int y, int w, int h, int from, int to) {
        if (w <= 0 || h <= 0) return;
        for (int i = 0; i < w; i++) c.fill(x + i, y, x + i + 1, y + h, lerp(from, to, (i + 0.5f) / w));
    }

    /** Pill with a gradient fill (accent buttons). */
    public static void pill(DrawContext c, int x, int y, int w, int h, int from, int to) {
        int r = h / 2;
        round(c, x, y, r * 2, h, r, from);
        round(c, x + w - r * 2, y, r * 2, h, r, to);
        gradient(c, x + r, y, w - 2 * r, h, lerp(from, to, (float) r / w), lerp(from, to, 1 - (float) r / w));
    }

    /** The on/off switch. t = 0..1 animation. */
    public static void toggle(DrawContext c, int x, int y, float t) {
        int w = 24, h = 13;
        round(c, x, y, w, h, h / 2, 0xFF353E6B);
        if (t > 0.01f) {
            int a = Math.round(255 * t);
            pill(c, x, y, w, h, alpha(s1(), a), alpha(s2(), a));
            glow(c, x + w - 6, y + h / 2, 12, alpha(s2(), Math.round(70 * t)));
        }
        int knobX = x + 6 + Math.round((w - 12) * t);
        circle(c, knobX, y + h / 2, 4, lerp(0xFFD6DAEE, 0xFFFFFFFF, t));
    }

    /** Icon in a rounded tile; lit tiles get the accent and a glow. */
    public static void iconTile(DrawContext c, String icon, int x, int y, int size, float lit) {
        if (lit > 0.02f) glow(c, x + size / 2, y + size / 2, Math.round(size * 0.95f), alpha(s1(), Math.round(110 * lit)));
        int bg = lerp(RAISE, s2(), lit);
        round(c, x, y, size, size, Math.max(3, size / 4), bg);
        int is = Math.round(size * 0.56f);
        icon(c, icon, x + (size - is) / 2, y + (size - is) / 2, is, lerp(TEXT, ON_ACCENT, lit));
    }
}
