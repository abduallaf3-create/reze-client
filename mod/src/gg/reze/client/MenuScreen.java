package gg.reze.client;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The Right Shift menu: a home page with categories, then a page per category. */
public class MenuScreen extends Screen {
    private static String lastView = "home";

    private String view = lastView;     // home | HUD | Visuals | Utility | Settings
    private String search = "";
    private float scroll = 0, scrollTarget = 0;
    private final long opened = System.currentTimeMillis();
    private long viewChanged = System.currentTimeMillis();

    private int px, py, pw, ph, bodyX, bodyY, bodyW, bodyH;
    private final List<Object[]> hits = new ArrayList<>(); // {id, int[]{x,y,w,h}, payload}
    private final Map<String, Float> hoverAnim = new HashMap<>();

    public MenuScreen() { super(Text.literal("Reze")); }

    @Override public boolean shouldPause() { return false; }

    private void go(String v) {
        view = v;
        lastView = v;
        scroll = scrollTarget = 0;
        viewChanged = System.currentTimeMillis();
    }

    private static boolean in(int[] b, double x, double y) {
        return b != null && x >= b[0] && x < b[0] + b[2] && y >= b[1] && y < b[1] + b[3];
    }

    private float hover(String id, boolean on) {
        float v = hoverAnim.getOrDefault(id, 0f);
        v += ((on ? 1f : 0f) - v) * 0.3f;
        hoverAnim.put(id, v);
        return v;
    }

    private void hit(String id, int x, int y, int w, int h, Object payload) {
        hits.add(new Object[]{id, new int[]{x, y, w, h}, payload});
    }

    private List<Module> modules() {
        List<Module> out = new ArrayList<>();
        String q = search.toLowerCase();
        for (Module m : Modules.ALL) {
            if (q.isEmpty() && !m.group.equals(view)) continue;
            if (!q.isEmpty() && !(m.name.toLowerCase().contains(q) || m.desc.toLowerCase().contains(q))) continue;
            out.add(m);
        }
        return out;
    }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        hits.clear();
        long now = System.currentTimeMillis();
        float open = Math.min(1f, (now - opened) / 180f);
        float ease = 1 - (1 - open) * (1 - open) * (1 - open);
        float pageIn = Math.min(1f, (now - viewChanged) / 160f);
        scroll += (scrollTarget - scroll) * 0.35f;

        c.fill(0, 0, width, height, Ui.alpha(0x070915, Math.round(0x9C * ease)));

        pw = Math.min(500, width - 24);
        ph = Math.min(310, height - 24);
        px = (width - pw) / 2;
        py = (height - ph) / 2 + Math.round(8 * (1 - ease));

        // panel: soft accent glow, border, body
        Ui.glow(c, px + pw / 2, py + ph / 2, Math.max(pw, ph) / 2 + 60, Ui.alpha(Ui.s1(), Math.round(28 * ease)));
        Ui.panel(c, px, py, pw, ph, 12, Ui.alpha(Ui.INK, Math.round(0xF4 * ease)), Ui.alpha(Ui.s1(), Math.round(0x55 * ease)));

        drawHeader(c, mx, my, now);

        bodyX = px + 14;
        bodyY = py + 52;
        bodyW = pw - 28;
        bodyH = ph - 52 - 12;
        c.enableScissor(bodyX - 2, bodyY, bodyX + bodyW + 2, bodyY + bodyH);
        int shift = Math.round(6 * (1 - pageIn));
        if (!search.isEmpty() || (!view.equals("home") && !view.equals("Settings"))) drawModules(c, mx, my, shift);
        else if (view.equals("home")) drawHome(c, mx, my, shift);
        else drawSettings(c, mx, my, shift);
        c.disableScissor();
    }

    // ---------------- header ----------------

    private void drawHeader(DrawContext c, int mx, int my, long now) {
        int hx = px + 16, hy = py + 14;
        String title, sub, icon;
        boolean home = view.equals("home") && search.isEmpty();
        if (!search.isEmpty()) { title = "Search"; sub = "Results for \"" + search + "\""; icon = "search"; }
        else if (home) { title = "Reze"; sub = "Right Shift menu"; icon = "spark"; }
        else if (view.equals("Settings")) { title = "Settings"; sub = "Theme and client"; icon = "settings"; }
        else {
            int gi = java.util.Arrays.asList(Modules.GROUPS).indexOf(view);
            title = view; sub = Modules.GROUP_DESC[gi]; icon = Modules.GROUP_ICON[gi];
        }

        if (!home) {
            boolean hb = mx >= hx && mx < hx + 24 && my >= hy && my < hy + 24;
            float hv = hover("back", hb);
            Ui.circle(c, hx + 12, hy + 12, 12, Ui.lerp(Ui.CARD, Ui.CARD_HI, hv));
            Ui.icon(c, "back", hx + 6, hy + 6, 12, Ui.TEXT);
            hit("back", hx, hy, 24, 24, null);
            hx += 30;
        }
        if (home) Ui.iconTile(c, "spark", hx, hy, 24, 1f);
        else Ui.iconTile(c, icon, hx, hy, 24, 0f);
        Ui.title(c, title, hx + 32, hy + 1, Ui.TEXT);
        Ui.text(c, Ui.fit(sub, 180), hx + 32, hy + 16, Ui.MUTE);

        // search pill
        int sw = Math.min(150, pw / 3), sx = px + pw - 16 - sw, sy = hy + 2;
        Ui.panel(c, sx, sy, sw, 20, 10, Ui.DEEP, search.isEmpty() ? Ui.LINE : Ui.alpha(Ui.s2(), 0xAA));
        Ui.icon(c, "search", sx + 7, sy + 5, 10, Ui.MUTE);
        boolean blink = (now / 500) % 2 == 0;
        if (search.isEmpty()) Ui.text(c, "Search", sx + 22, sy + 6, Ui.DIM);
        else Ui.text(c, Ui.fit(search, sw - 30) + (blink ? "|" : ""), sx + 22, sy + 6, Ui.TEXT);

        // "Edit layout" on the home and HUD pages
        if ((home || view.equals("HUD")) && search.isEmpty()) {
            String lbl = "Edit layout";
            int bw = Ui.widthBold(lbl) + 30, bx = sx - 8 - bw, by = sy;
            boolean hb = mx >= bx && mx < bx + bw && my >= by && my < by + 20;
            float hv = hover("edit", hb);
            Ui.glow(c, bx + bw / 2, by + 10, bw / 2 + 10, Ui.alpha(Ui.s1(), Math.round(40 + 50 * hv)));
            Ui.pill(c, bx, by, bw, 20, Ui.s2(), Ui.lerp(Ui.s2(), Ui.s1(), 0.6f));
            Ui.icon(c, "move", bx + 8, by + 5, 10, Ui.ON_ACCENT);
            Ui.bold(c, lbl, bx + 22, by + 6, Ui.ON_ACCENT);
            hit("edit", bx, by, bw, 20, null);
        }
        c.fill(px + 16, py + 46, px + pw - 16, py + 47, Ui.alpha(0xFFFFFF, 0x14));
    }

    // ---------------- home ----------------

    private void drawHome(DrawContext c, int mx, int my, int shift) {
        String[] names = {"HUD", "Map", "Visuals", "Utility", "Performance", "Settings"};
        String[] icons = {"hud", "map", "visuals", "utility", "sprint", "settings"};
        int gap = 8, cols = bodyW >= 420 ? 3 : 2;
        int cw = (bodyW - gap * (cols - 1)) / cols, ch = 52;
        for (int i = 0; i < names.length; i++) {
            int x = bodyX + (i % cols) * (cw + gap);
            int y = bodyY + 6 + shift + (i / cols) * (ch + gap);
            String g = names[i];
            int total = 0, on = 0;
            for (Module m : Modules.ALL) if (m.group.equals(g)) { total++; if (m.isOn()) on++; }
            String sub = g.equals("Settings") ? "Theme: " + Ui.THEME_NAMES[Config.theme()] : on + " of " + total + " on";
            boolean hv0 = mx >= x && mx < x + cw && my >= y && my < y + ch && my >= bodyY && my < bodyY + bodyH;
            float hv = hover("cat" + g, hv0);
            Ui.panel(c, x, y, cw, ch, 10, Ui.lerp(Ui.CARD, Ui.CARD_HI, hv), Ui.lerp(Ui.alpha(0xFFFFFF, 0x12), Ui.alpha(Ui.s1(), 0x70), hv));
            if (hv > 0.02f) Ui.glow(c, x + 26, y + 26, 30, Ui.alpha(Ui.s1(), Math.round(70 * hv)));
            Ui.round(c, x + 12, y + 12, 28, 28, 7, Ui.lerp(Ui.RAISE, Ui.lerp(Ui.RAISE, Ui.s2(), 0.25f), hv));
            Ui.icon(c, icons[i], x + 18, y + 18, 16, Ui.lerp(Ui.TEXT, Ui.s2(), hv));
            Ui.title(c, g, x + 50, y + 13, Ui.TEXT);
            Ui.text(c, Ui.fit(sub, cw - 70), x + 50, y + 29, Ui.MUTE);
            Ui.icon(c, "chevron", x + cw - 22 + Math.round(2 * hv), y + ch / 2 - 5, 10, Ui.lerp(Ui.DIM, Ui.s2(), hv));
            hit("cat", x, y, cw, ch, g);
        }
        int ty = bodyY + 6 + shift + ((names.length + cols - 1) / cols) * (ch + gap) + 6;
        Ui.text(c, "Type anywhere to search every module. B adds a waypoint, U lists them, M opens the world map.", bodyX + 2, ty, Ui.DIM);
    }

    // ---------------- module cards ----------------

    private void drawModules(DrawContext c, int mx, int my, int shift) {
        List<Module> list = modules();
        int gap = 8, cols = bodyW >= 330 ? 2 : 1;
        int cw = (bodyW - gap * (cols - 1)) / cols, ch = 44;
        int rows = (list.size() + cols - 1) / cols;
        int contentH = rows * (ch + gap) + 6;
        float max = Math.max(0, contentH - bodyH);
        scrollTarget = Math.max(0, Math.min(max, scrollTarget));
        for (int i = 0; i < list.size(); i++) {
            Module m = list.get(i);
            int x = bodyX + (i % cols) * (cw + gap);
            int y = bodyY + 6 + shift + (i / cols) * (ch + gap) - Math.round(scroll);
            if (y + ch < bodyY || y > bodyY + bodyH) continue;
            boolean hv0 = mx >= x && mx < x + cw && my >= y && my < y + ch && my >= bodyY && my < bodyY + bodyH;
            m.hover += ((hv0 ? 1f : 0f) - m.hover) * 0.3f;
            m.anim += ((m.isOn() ? 1f : 0f) - m.anim) * 0.3f;
            int border = Ui.lerp(Ui.alpha(0xFFFFFF, 0x12), Ui.alpha(Ui.s1(), 0x80), Math.max(m.anim * 0.8f, m.hover * 0.6f));
            Ui.panel(c, x, y, cw, ch, 10, Ui.lerp(Ui.CARD, Ui.CARD_HI, m.hover), border);
            Ui.iconTile(c, m.icon(), x + 10, y + 9, 26, m.anim);
            Ui.bold(c, Ui.fit(m.name, cw - 90, true), x + 44, y + 12, Ui.TEXT);
            Ui.text(c, Ui.fit(m.desc, cw - 86), x + 44, y + 25, Ui.MUTE);
            Ui.toggle(c, x + cw - 36, y + 16, m.anim);
            hit("mod", x, y, cw, ch, m);
        }
        if (list.isEmpty()) Ui.text(c, "Nothing matches \"" + search + "\".", bodyX + 2, bodyY + 10, Ui.MUTE);
        if (max > 0) {
            int barH = Math.max(20, bodyH * bodyH / contentH);
            int barY = bodyY + Math.round((bodyH - barH) * (scroll / max));
            Ui.round(c, px + pw - 7, barY, 3, barH, 1, Ui.alpha(0xFFFFFF, 0x30));
        }
    }

    // ---------------- settings ----------------

    private void drawSettings(DrawContext c, int mx, int my, int shift) {
        int y0 = bodyY + 6 + shift - Math.round(scroll);
        Ui.icon(c, "theme", bodyX + 2, y0, 10, Ui.MUTE);
        Ui.bold(c, "Theme", bodyX + 16, y0 + 1, Ui.MUTE);
        int gap = 8, cols = 3, cw = (bodyW - gap * 2) / cols, ch = 38;
        int n = Ui.THEME_NAMES.length;
        for (int i = 0; i < n; i++) {
            int x = bodyX + (i % cols) * (cw + gap);
            int y = y0 + 16 + (i / cols) * (ch + gap);
            boolean sel = Config.theme() == i;
            boolean hv0 = mx >= x && mx < x + cw && my >= y && my < y + ch && my >= bodyY;
            float hv = hover("theme" + i, hv0);
            int tint = Ui.lerp(Ui.CARD, Ui.s1(i), 0.16f + 0.08f * hv);
            Ui.panel(c, x, y, cw, ch, 10, tint, sel ? Ui.s2(i) : Ui.alpha(Ui.s1(i), 0x50 + Math.round(0x40 * hv)));
            Ui.circle(c, x + 15, y + ch / 2, 7, Ui.s1(i));
            Ui.circle(c, x + 24, y + ch / 2, 7, Ui.s2(i));
            Ui.bold(c, Ui.THEME_NAMES[i], x + 37, y + 10, Ui.TEXT);
            Ui.text(c, Ui.fit(Ui.THEME_DESC[i], cw - 44), x + 37, y + 22, Ui.MUTE);
            if (sel) {
                Ui.circle(c, x + cw - 12, y + 12, 6, Ui.s2(i));
                Ui.icon(c, "check", x + cw - 16, y + 8, 8, Ui.ON_ACCENT);
            }
            hit("theme", x, y, cw, ch, i);
        }
        int ry = y0 + 16 + ((n + cols - 1) / cols) * (ch + gap) + 8;
        Ui.icon(c, "settings", bodyX + 2, ry, 10, Ui.MUTE);
        Ui.bold(c, "Client", bodyX + 16, ry + 1, Ui.MUTE);
        ry += 16;
        ry = settingRow(c, mx, my, ry, "font", "Smooth font", "Inter for the menu and HUD. Off uses Minecraft's font", "smoothFont", true);
        ry = sliderRow(c, mx, my, ry, "hud", "HUD background", "How dark the boxes behind the HUD are", "hudOpacity", 0.62f);
        int contentH = ry - (bodyY + 6 + shift - Math.round(scroll));
        float max = Math.max(0, contentH - bodyH);
        scrollTarget = Math.max(0, Math.min(max, scrollTarget));
    }

    private int settingRow(DrawContext c, int mx, int my, int y, String icon, String name, String desc, String key, boolean def) {
        int x = bodyX, w = bodyW, h = 40;
        boolean on = Config.bool(key, def);
        float a = hover("set" + key, on);
        boolean hv0 = mx >= x && mx < x + w && my >= y && my < y + h && my >= bodyY;
        Ui.panel(c, x, y, w, h, 10, hv0 ? Ui.CARD_HI : Ui.CARD, Ui.alpha(0xFFFFFF, 0x12));
        Ui.iconTile(c, icon, x + 9, y + 8, 24, a);
        Ui.bold(c, name, x + 42, y + 10, Ui.TEXT);
        Ui.text(c, Ui.fit(desc, w - 90), x + 42, y + 23, Ui.MUTE);
        Ui.toggle(c, x + w - 36, y + 14, a);
        hit("bool", x, y, w, h, key + "|" + def);
        return y + h + 8;
    }

    private int sliderRow(DrawContext c, int mx, int my, int y, String icon, String name, String desc, String key, float def) {
        int x = bodyX, w = bodyW, h = 40;
        float v = Config.num(key, def);
        Ui.panel(c, x, y, w, h, 10, Ui.CARD, Ui.alpha(0xFFFFFF, 0x12));
        Ui.iconTile(c, icon, x + 9, y + 8, 24, 0);
        Ui.bold(c, name, x + 42, y + 10, Ui.TEXT);
        Ui.text(c, Ui.fit(desc, w - 170), x + 42, y + 23, Ui.MUTE);
        int sx = x + w - 120, sw = 84, sy = y + 19;
        Ui.round(c, sx, sy, sw, 3, 1, 0xFF353E6B);
        Ui.pill(c, sx, sy, Math.max(4, Math.round(sw * v)), 3, Ui.s1(), Ui.s2());
        Ui.circle(c, sx + Math.round(sw * v), sy + 1, 5, 0xFFFFFFFF);
        String pct = Math.round(v * 100) + "%";
        Ui.bold(c, pct, x + w - 12 - Ui.widthBold(pct), y + 16, Ui.TEXT);
        hit("slider", sx - 4, y, sw + 8, h, key);
        return y + h + 8;
    }

    // ---------------- input ----------------

    private String dragSlider;

    private void setSlider(String key, double mouseX) {
        for (Object[] hb : hits) {
            if ("slider".equals(hb[0]) && key.equals(hb[2])) {
                int[] b = (int[]) hb[1];
                float v = (float) ((mouseX - (b[0] + 4)) / (b[2] - 8));
                Config.setNum(key, Math.max(0, Math.min(1, v)));
            }
        }
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double x = click.x(), y = click.y();
        if (click.button() != 0) return super.mouseClicked(click, doubled);
        for (int i = hits.size() - 1; i >= 0; i--) {
            Object[] hb = hits.get(i);
            int[] b = (int[]) hb[1];
            if (!in(b, x, y)) continue;
            String id = (String) hb[0];
            boolean inBody = y >= bodyY && y < bodyY + bodyH;
            switch (id) {
                case "back": search = ""; go("home"); return true;
                case "edit": client.setScreen(new HudEditorScreen(this)); return true;
                case "cat": if (inBody) { search = ""; go((String) hb[2]); } return true;
                case "mod": if (inBody) ((Module) hb[2]).toggle(); return true;
                case "theme": if (inBody) Config.theme((Integer) hb[2]); return true;
                case "bool":
                    if (inBody) {
                        String[] kv = ((String) hb[2]).split("\\|");
                        Config.setBool(kv[0], !Config.bool(kv[0], Boolean.parseBoolean(kv[1])));
                    }
                    return true;
                case "slider": if (inBody) { dragSlider = (String) hb[2]; setSlider(dragSlider, x); } return true;
                default: break;
            }
        }
        if (x < px || x > px + pw || y < py || y > py + ph) { close(); return true; }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseDragged(Click click, double dx, double dy) {
        if (dragSlider != null) { setSlider(dragSlider, click.x()); return true; }
        return super.mouseDragged(click, dx, dy);
    }

    @Override
    public boolean mouseReleased(Click click) {
        if (dragSlider != null) { dragSlider = null; Config.save(); return true; }
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double h, double v) {
        scrollTarget -= (float) v * 26f;
        return true;
    }

    @Override
    public boolean keyPressed(KeyInput key) {
        int k = key.getKeycode();
        if (k == 344) { close(); return true; }                  // Right Shift
        if (k == 259) {                                            // Backspace
            if (!search.isEmpty()) { search = search.substring(0, search.length() - 1); scrollTarget = 0; }
            else if (!view.equals("home")) go("home");
            return true;
        }
        if (key.isEscape() && !search.isEmpty()) { search = ""; return true; }
        return super.keyPressed(key);
    }

    @Override
    public boolean charTyped(CharInput input) {
        if (input.isValidChar() && search.length() < 24) {
            search += input.asString();
            scroll = scrollTarget = 0;
            return true;
        }
        return super.charTyped(input);
    }

    @Override
    public void close() {
        Config.save();
        super.close();
    }
}
