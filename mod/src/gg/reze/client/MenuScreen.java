package gg.reze.client;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

/** The Right Shift menu. */
public class MenuScreen extends Screen {
    private String group = "All";
    private String search = "";
    private float scroll = 0, scrollTarget = 0;
    private final long opened = System.currentTimeMillis();

    // layout, worked out each frame
    private int px, py, pw, ph, railW, gridX, gridY, gridW, gridH, cardW, cardH, cols;
    private final List<int[]> navBoxes = new ArrayList<>();
    private final List<Object[]> cardBoxes = new ArrayList<>();
    private int[] editBox, themeBox, closeBox, searchBox;

    public MenuScreen() {
        super(Text.literal("Reze"));
    }

    @Override public boolean shouldPause() { return false; }

    private List<Module> shown() {
        List<Module> out = new ArrayList<>();
        String q = search.toLowerCase();
        for (Module m : Modules.ALL) {
            if (!group.equals("All") && !m.group.equals(group)) continue;
            if (!q.isEmpty() && !(m.name.toLowerCase().contains(q) || m.desc.toLowerCase().contains(q))) continue;
            out.add(m);
        }
        return out;
    }

    private void layout() {
        pw = Math.min(440, width - 24);
        ph = Math.min(270, height - 24);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        railW = 96;
        gridX = px + railW + 12;
        gridY = py + 40;
        gridW = pw - railW - 24;
        gridH = ph - 62;
        cols = gridW >= 290 ? 2 : 1;
        cardW = (gridW - (cols - 1) * 6) / cols;
        cardH = 34;
    }

    private static boolean in(int[] b, double x, double y) {
        return b != null && x >= b[0] && x < b[0] + b[2] && y >= b[1] && y < b[1] + b[3];
    }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        layout();
        long now = System.currentTimeMillis();
        float open = Math.min(1f, (now - opened) / 140f);
        scroll += (scrollTarget - scroll) * 0.35f;

        c.fill(0, 0, width, height, Ui.alpha(0x0A0E1A, (int) (0xA0 * open)));

        // panel with a thin accent line on top
        Ui.round(c, px - 1, py - 1, pw + 2, ph + 2, 4, Ui.LINE);
        Ui.round(c, px, py, pw, ph, 4, Ui.INK);
        Ui.round(c, px, py, railW, ph, 4, Ui.DEEP);
        c.fill(px + railW - 3, py, px + railW, py + ph, Ui.DEEP);
        c.fill(px + railW, py, px + railW + 1, py + ph, 0xFF1A2140);

        // brand
        Ui.big(c, "Reze", px + 12, py + 12, 2f, Ui.TEXT);
        Ui.spark(c, px + 12 + Ui.width("Reze") * 2 + 5, py + 13, now);
        Ui.text(c, "Client", px + 13, py + 31, Ui.MUTE);

        // groups
        navBoxes.clear();
        int ny = py + 50;
        for (String g : Modules.GROUPS) {
            int[] b = {px + 6, ny, railW - 12, 18};
            boolean on = g.equals(group), hover = in(b, mx, my);
            if (on || hover) Ui.round(c, b[0], b[1], b[2], b[3], 3, on ? Ui.PANEL : 0xFF161D36);
            if (on) c.fill(b[0], b[1] + 4, b[0] + 2, b[1] + 14, Ui.s2());
            int count = 0;
            for (Module m : Modules.ALL) if (g.equals("All") || m.group.equals(g)) count++;
            Ui.text(c, g, b[0] + 8, b[1] + 5, on ? Ui.TEXT : Ui.MUTE);
            String n = String.valueOf(count);
            Ui.text(c, n, b[0] + b[2] - 6 - Ui.width(n), b[1] + 5, 0xFF5A6488);
            navBoxes.add(new int[]{b[0], b[1], b[2], b[3], g.hashCode()});
            ny += 20;
        }

        // edit HUD + theme at the bottom of the rail
        editBox = new int[]{px + 6, py + ph - 46, railW - 12, 18};
        boolean eh = in(editBox, mx, my);
        Ui.gradient(c, editBox[0], editBox[1] + 1, editBox[2], editBox[3] - 2, Ui.s2(), Ui.s1());
        Ui.round(c, editBox[0], editBox[1], editBox[2], editBox[3], 3, eh ? 0x30FFFFFF : 0x00000000);
        String eLabel = "Edit HUD";
        Ui.text(c, eLabel, editBox[0] + (editBox[2] - Ui.width(eLabel)) / 2, editBox[1] + 5, 0xFF1A1530);

        themeBox = new int[]{px + 6, py + ph - 24, railW - 12, 18};
        boolean th = in(themeBox, mx, my);
        Ui.round(c, themeBox[0], themeBox[1], themeBox[2], themeBox[3], 3, th ? Ui.PANEL : 0xFF161D36);
        Ui.gradient(c, themeBox[0] + 6, themeBox[1] + 6, 8, 6, Ui.s1(), Ui.s2());
        Ui.text(c, "Theme: " + Ui.THEME_NAMES[Config.theme()], themeBox[0] + 18, themeBox[1] + 5, Ui.TEXT);

        // header: group title, search, close
        Ui.text(c, group.equals("All") ? "All modules" : group, gridX, py + 15, Ui.TEXT);
        searchBox = new int[]{px + pw - 12 - 18 - 6 - 130, py + 10, 130, 18};
        Ui.round(c, searchBox[0], searchBox[1], searchBox[2], searchBox[3], 3, Ui.PANEL);
        boolean blink = (now / 500) % 2 == 0;
        if (search.isEmpty()) Ui.text(c, "Type to search", searchBox[0] + 7, searchBox[1] + 5, 0xFF5A6488);
        else Ui.text(c, Ui.fit(search, searchBox[2] - 16) + (blink ? "_" : ""), searchBox[0] + 7, searchBox[1] + 5, Ui.TEXT);

        closeBox = new int[]{px + pw - 12 - 18, py + 10, 18, 18};
        boolean ch = in(closeBox, mx, my);
        Ui.round(c, closeBox[0], closeBox[1], 18, 18, 3, ch ? 0xFFC4314B : Ui.PANEL);
        Ui.text(c, "x", closeBox[0] + 6, closeBox[1] + 4, Ui.TEXT);

        // cards
        cardBoxes.clear();
        List<Module> list = shown();
        int rows = (list.size() + cols - 1) / cols;
        int contentH = rows * (cardH + 6) - 6;
        float maxScroll = Math.max(0, contentH - gridH);
        scrollTarget = Math.max(0, Math.min(maxScroll, scrollTarget));
        c.enableScissor(gridX, gridY, gridX + gridW, gridY + gridH);
        for (int i = 0; i < list.size(); i++) {
            Module m = list.get(i);
            int cx = gridX + (i % cols) * (cardW + 6);
            int cy = gridY + (i / cols) * (cardH + 6) - Math.round(scroll);
            if (cy + cardH < gridY || cy > gridY + gridH) continue;
            boolean hover = mx >= gridX && mx < gridX + gridW && my >= gridY && my < gridY + gridH
                    && mx >= cx && mx < cx + cardW && my >= cy && my < cy + cardH;
            m.anim += ((m.isOn() ? 1f : 0f) - m.anim) * 0.3f;
            int bg = hover ? 0xFF29335A : Ui.PANEL;
            Ui.round(c, cx, cy, cardW, cardH, 3, bg);
            if (m.anim > 0.02f) c.fill(cx, cy + 6, cx + 2, cy + cardH - 6, Ui.alpha(Ui.s2(), (int) (255 * m.anim)));
            // icon tile with the first letter
            int tile = Ui.lerp(Ui.RAISE, Ui.s2(), m.anim * 0.85f);
            Ui.round(c, cx + 7, cy + 7, 20, 20, 3, tile);
            String letter = m.name.substring(0, 1);
            Ui.text(c, letter, cx + 7 + (20 - Ui.width(letter)) / 2, cy + 13, m.anim > 0.5f ? 0xFF1A1530 : Ui.TEXT);
            Ui.text(c, Ui.fit(m.name, cardW - 68), cx + 33, cy + 7, Ui.TEXT);
            Ui.text(c, Ui.fit(m.desc, cardW - 40), cx + 33, cy + 20, Ui.MUTE);
            Ui.toggle(c, cx + cardW - 28, cy + 6, m.anim);
            cardBoxes.add(new Object[]{m, new int[]{cx, cy, cardW, cardH}});
        }
        if (list.isEmpty()) Ui.text(c, "Nothing matches \"" + search + "\"", gridX, gridY + 6, Ui.MUTE);
        c.disableScissor();

        // scroll bar
        if (maxScroll > 0) {
            int barH = Math.max(18, gridH * gridH / (contentH));
            int barY = gridY + Math.round((gridH - barH) * (scroll / maxScroll));
            c.fill(px + pw - 6, barY, px + pw - 4, barY + barH, Ui.LINE);
        }

        Ui.text(c, "Right Shift closes", px + pw - 12 - Ui.width("Right Shift closes"), py + ph - 13, 0xFF4A5478);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double x = click.x(), y = click.y();
        if (click.button() != 0) return super.mouseClicked(click, doubled);
        for (int[] b : navBoxes) {
            if (in(b, x, y)) {
                for (String g : Modules.GROUPS) if (g.hashCode() == b[4]) group = g;
                scrollTarget = 0;
                return true;
            }
        }
        if (in(closeBox, x, y)) { close(); return true; }
        if (in(editBox, x, y)) { client.setScreen(new HudEditorScreen(this)); return true; }
        if (in(themeBox, x, y)) { Config.theme(Config.theme() + 1); return true; }
        if (x >= gridX && x < gridX + gridW && y >= gridY && y < gridY + gridH) {
            for (Object[] cb : cardBoxes) {
                if (in((int[]) cb[1], x, y)) { ((Module) cb[0]).toggle(); return true; }
            }
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double h, double v) {
        scrollTarget -= (float) v * 24f;
        return true;
    }

    @Override
    public boolean keyPressed(KeyInput key) {
        int k = key.getKeycode();
        if (k == 344) { close(); return true; }                // Right Shift
        if (k == 259 && !search.isEmpty()) {                     // Backspace
            search = search.substring(0, search.length() - 1);
            scrollTarget = 0;
            return true;
        }
        return super.keyPressed(key);
    }

    @Override
    public boolean charTyped(CharInput input) {
        if (input.isValidChar() && search.length() < 24) {
            search += input.asString();
            scrollTarget = 0;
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
