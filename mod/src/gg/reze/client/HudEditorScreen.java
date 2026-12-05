package gg.reze.client;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;

/** Drag HUD boxes around. Esc or Right Shift goes back to the menu. */
public class HudEditorScreen extends Screen {
    private final Screen parent;
    private Module dragging;
    private double offX, offY;

    public HudEditorScreen(Screen parent) {
        super(Text.literal("Reze HUD"));
        this.parent = parent;
    }

    @Override public boolean shouldPause() { return false; }

    private Module at(double x, double y) {
        for (int i = Modules.ALL.size() - 1; i >= 0; i--) {
            Module m = Modules.ALL.get(i);
            if (!m.isHud() || !m.isOn()) continue;
            int[] p = Modules.place(m, width, height, true);
            if (x >= p[0] && x < p[0] + p[2] && y >= p[1] && y < p[1] + p[3]) return m;
        }
        return null;
    }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        c.fill(0, 0, width, height, 0x5A070915);
        // centre guides
        c.fill(width / 2, 0, width / 2 + 1, height, 0x22FFFFFF);
        c.fill(0, height / 2, width, height / 2 + 1, 0x22FFFFFF);

        Module hover = dragging != null ? dragging : at(mx, my);
        for (Module m : Modules.ALL) {
            if (!m.isHud() || !m.isOn()) continue;
            int[] p = Modules.place(m, width, height, true);
            boolean hv = m == hover;
            Ui.round(c, p[0] - 3, p[1] - 3, p[2] + 6, p[3] + 6, 8, hv ? Ui.alpha(Ui.s1(), 0x55) : 0x22FFFFFF);
            m.draw(c, p[0], p[1], true);
            if (hv) {
                int tw = Ui.widthBold(m.name) + 12;
                int ty = p[1] - 18 < 2 ? p[1] + p[3] + 5 : p[1] - 18;
                Ui.round(c, p[0], ty, tw, 13, 6, Ui.s2());
                Ui.bold(c, m.name, p[0] + 6, ty + 3, Ui.ON_ACCENT);
            }
        }

        String tip = "Drag to move. Esc to go back.";
        int tw = Ui.width(tip) + 34;
        int tx = (width - tw) / 2, ty = height - 34;
        Ui.panel(c, tx, ty, tw, 22, 11, Ui.alpha(Ui.INK, 0xF0), Ui.alpha(Ui.s1(), 0x60));
        Ui.icon(c, "move", tx + 9, ty + 6, 10, Ui.s2());
        Ui.text(c, tip, tx + 24, ty + 7, Ui.TEXT);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        Module m = at(click.x(), click.y());
        if (m != null && click.button() == 0) {
            int[] p = Modules.place(m, width, height, true);
            dragging = m;
            offX = click.x() - p[0];
            offY = click.y() - p[1];
            return true;
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseDragged(Click click, double dx, double dy) {
        if (dragging == null) return super.mouseDragged(click, dx, dy);
        int w = dragging.width(true), h = dragging.height(true);
        double nx = click.x() - offX, ny = click.y() - offY;
        // snap to the edges and the centre
        if (Math.abs(nx) < 4) nx = 0;
        if (Math.abs(nx + w - width) < 4) nx = width - w;
        if (Math.abs(nx + w / 2.0 - width / 2.0) < 4) nx = (width - w) / 2.0;
        if (Math.abs(ny) < 4) ny = 0;
        if (Math.abs(ny + h - height) < 4) ny = height - h;
        float fx = width - w <= 0 ? 0 : (float) (nx / (width - w));
        float fy = height - h <= 0 ? 0 : (float) (ny / (height - h));
        dragging.move(Math.max(0, Math.min(1, fx)), Math.max(0, Math.min(1, fy)));
        return true;
    }

    @Override
    public boolean mouseReleased(Click click) {
        if (dragging != null) {
            dragging = null;
            Config.save();
            return true;
        }
        return super.mouseReleased(click);
    }

    @Override
    public boolean keyPressed(KeyInput key) {
        if (key.isEscape() || key.getKeycode() == 344) {
            client.setScreen(parent);
            return true;
        }
        return super.keyPressed(key);
    }
}
