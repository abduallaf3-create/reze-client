package gg.reze.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.option.SimpleOption;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.ItemStack;

import java.lang.reflect.Field;
import java.time.LocalTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/** Every Reze module. */
public final class Modules {
    private Modules() {}

    public static final List<Module> ALL = new ArrayList<>();
    public static final String[] GROUPS = {"All", "HUD", "Visuals", "Utility"};

    static MinecraftClient mc() { return MinecraftClient.getInstance(); }

    /** Text HUD box: label in accent colour, value in white, on a dark pill. */
    abstract static class TextHud extends Module {
        private final float dx, dy;

        TextHud(String id, String name, String desc, boolean on, float dx, float dy) {
            super(id, name, desc, "HUD", on);
            this.dx = dx;
            this.dy = dy;
        }

        @Override public boolean isHud() { return true; }
        @Override public float defX() { return dx; }
        @Override public float defY() { return dy; }

        abstract String value(boolean preview);
        String label() { return null; }

        private String full(boolean preview) {
            String v = value(preview);
            if (v == null) return null;
            String l = label();
            return l == null ? v : l + " " + v;
        }

        @Override public int width(boolean preview) {
            String s = full(preview);
            return s == null ? 0 : Ui.width(s) + 10;
        }

        @Override public int height(boolean preview) { return 16; }

        @Override public void draw(DrawContext c, int x, int y, boolean preview) {
            String v = value(preview);
            if (v == null) return;
            int w = width(preview);
            Ui.round(c, x, y, w, 16, 2, 0x99101528);
            c.fill(x, y + 4, x + 1, y + 12, Ui.s2());
            String l = label();
            int tx = x + 5;
            if (l != null) {
                Ui.text(c, l, tx, y + 4, Ui.s2());
                tx += Ui.width(l + " ");
            }
            Ui.text(c, v, tx, y + 4, Ui.TEXT);
        }
    }

    // ---------------- HUD ----------------

    static final TextHud FPS = new TextHud("fps", "FPS", "Frames per second", true, 0.005f, 0.01f) {
        String label() { return "FPS"; }
        String value(boolean p) { return String.valueOf(mc().getCurrentFps()); }
    };

    static final Deque<Long> CLICKS_L = new ArrayDeque<>(), CLICKS_R = new ArrayDeque<>();
    static boolean wasL, wasR;

    static void pollClicks() {
        GameOptions o = mc().options;
        if (o == null) return;
        long now = System.currentTimeMillis();
        boolean l = o.attackKey.isPressed(), r = o.useKey.isPressed();
        if (l && !wasL) CLICKS_L.addLast(now);
        if (r && !wasR) CLICKS_R.addLast(now);
        wasL = l;
        wasR = r;
        while (!CLICKS_L.isEmpty() && now - CLICKS_L.peekFirst() > 1000) CLICKS_L.pollFirst();
        while (!CLICKS_R.isEmpty() && now - CLICKS_R.peekFirst() > 1000) CLICKS_R.pollFirst();
    }

    static final TextHud CPS = new TextHud("cps", "CPS", "Clicks per second, left and right", true, 0.005f, 0.045f) {
        String label() { return "CPS"; }
        String value(boolean p) { return CLICKS_L.size() + " | " + CLICKS_R.size(); }
    };

    static final TextHud PING = new TextHud("ping", "Ping", "Your connection to the server", true, 0.005f, 0.08f) {
        String label() { return "Ping"; }
        String value(boolean p) {
            ClientPlayerEntity pl = mc().player;
            if (pl == null || mc().getNetworkHandler() == null) return p ? "42 ms" : null;
            PlayerListEntry e = mc().getNetworkHandler().getPlayerListEntry(pl.getUuid());
            return e == null ? (p ? "0 ms" : null) : e.getLatency() + " ms";
        }
    };

    static final TextHud COORDS = new TextHud("coords", "Coordinates", "Where you are and which way you face", false, 0.005f, 0.115f) {
        String value(boolean p) {
            ClientPlayerEntity pl = mc().player;
            if (pl == null) return p ? "XYZ 120 64 -35  north" : null;
            String face = pl.getHorizontalFacing().getId();
            return "XYZ " + (int) Math.floor(pl.getX()) + " " + (int) Math.floor(pl.getY()) + " "
                    + (int) Math.floor(pl.getZ()) + "  " + face;
        }
    };

    static final TextHud CLOCK = new TextHud("clock", "Clock", "The time on your computer", false, 0.92f, 0.01f) {
        String value(boolean p) {
            LocalTime t = LocalTime.now();
            return String.format("%02d:%02d", t.getHour(), t.getMinute());
        }
    };

    static final Module KEYS = new Module("keys", "Keystrokes", "Keys and clicks on screen", "HUD", true) {
        @Override public boolean isHud() { return true; }
        @Override public float defX() { return 0.005f; }
        @Override public float defY() { return 0.6f; }
        @Override public int width(boolean p) { return 62; }
        @Override public int height(boolean p) { return 72; }

        private void key(DrawContext c, int x, int y, int w, int h, String s, boolean down) {
            Ui.round(c, x, y, w, h, 2, down ? Ui.alpha(Ui.s2(), 0xDD) : 0x99101528);
            Ui.text(c, s, x + (w - Ui.width(s)) / 2, y + (h - 8) / 2, down ? 0xFF1A1530 : Ui.TEXT);
        }

        @Override public void draw(DrawContext c, int x, int y, boolean p) {
            GameOptions o = mc().options;
            boolean w = o != null && o.forwardKey.isPressed(), a = o != null && o.leftKey.isPressed();
            boolean s = o != null && o.backKey.isPressed(), d = o != null && o.rightKey.isPressed();
            boolean j = o != null && o.jumpKey.isPressed();
            boolean l = o != null && o.attackKey.isPressed(), r = o != null && o.useKey.isPressed();
            key(c, x + 21, y, 20, 20, "W", w);
            key(c, x, y + 21, 20, 20, "A", a);
            key(c, x + 21, y + 21, 20, 20, "S", s);
            key(c, x + 42, y + 21, 20, 20, "D", d);
            key(c, x, y + 42, 30, 18, CLICKS_L.size() + " LMB", l);
            key(c, x + 32, y + 42, 30, 18, CLICKS_R.size() + " RMB", r);
            Ui.round(c, x, y + 62, 62, 10, 2, j ? Ui.alpha(Ui.s2(), 0xDD) : 0x99101528);
            c.fill(x + 22, y + 66, x + 40, y + 67, j ? 0xFF1A1530 : Ui.TEXT);
        }
    };

    static final Module ARMOR = new Module("armor", "Armor", "Durability of your armor", "HUD", true) {
        final String[] slots = {"head", "chest", "legs", "feet"};

        @Override public boolean isHud() { return true; }
        @Override public float defX() { return 0.995f; }
        @Override public float defY() { return 0.55f; }

        List<ItemStack> stacks() {
            List<ItemStack> out = new ArrayList<>();
            ClientPlayerEntity pl = mc().player;
            if (pl == null) return out;
            for (String s : slots) {
                ItemStack st = pl.getEquippedStack(EquipmentSlot.byName(s));
                if (st != null && !st.isEmpty()) out.add(st);
            }
            return out;
        }

        @Override public int width(boolean p) { return (p || !stacks().isEmpty()) ? 52 : 0; }
        @Override public int height(boolean p) { int n = stacks().size(); return (p && n == 0 ? 4 : n) * 18; }

        @Override public void draw(DrawContext c, int x, int y, boolean p) {
            List<ItemStack> st = stacks();
            if (st.isEmpty() && p) {
                for (int i = 0; i < 4; i++) {
                    Ui.round(c, x, y + i * 18, 16, 16, 2, 0x99101528);
                    Ui.shadow(c, "100%", x + 20, y + i * 18 + 4, Ui.TEXT);
                }
                return;
            }
            for (int i = 0; i < st.size(); i++) {
                ItemStack s = st.get(i);
                int iy = y + i * 18;
                c.drawItem(s, x, iy);
                c.drawStackOverlay(Ui.font(), s, x, iy);
                if (s.isDamageable() && s.getMaxDamage() > 0) {
                    int pct = Math.round(100f * (s.getMaxDamage() - s.getDamage()) / s.getMaxDamage());
                    int col = pct > 50 ? Ui.TEXT : pct > 20 ? 0xFFFFD37A : 0xFFFF6B81;
                    Ui.shadow(c, pct + "%", x + 20, iy + 4, col);
                }
            }
        }
    };

    static String roman(int n) {
        String[] r = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
        return n >= 0 && n < r.length ? r[n] : String.valueOf(n);
    }

    static final Module POTIONS = new Module("potions", "Potions", "Active effects and time left", "HUD", true) {
        @Override public boolean isHud() { return true; }
        @Override public float defX() { return 0.995f; }
        @Override public float defY() { return 0.12f; }

        List<String[]> rows(boolean p) {
            List<String[]> out = new ArrayList<>();
            ClientPlayerEntity pl = mc().player;
            if (pl != null) {
                for (Object o : pl.getStatusEffects()) {
                    StatusEffectInstance e = (StatusEffectInstance) o;
                    String name = e.getEffectType().value().getName().getString();
                    if (e.getAmplifier() > 0) name += " " + roman(e.getAmplifier() + 1);
                    String time;
                    if (e.isInfinite()) time = "**:**";
                    else {
                        int sec = e.getDuration() / 20;
                        time = String.format("%d:%02d", sec / 60, sec % 60);
                    }
                    out.add(new String[]{name, time});
                }
            }
            if (out.isEmpty() && p) {
                out.add(new String[]{"Speed II", "1:30"});
                out.add(new String[]{"Strength", "0:45"});
            }
            return out;
        }

        @Override public int width(boolean p) {
            int w = 0;
            for (String[] r : rows(p)) w = Math.max(w, Ui.width(r[0]) + Ui.width(r[1]) + 18);
            return w;
        }

        @Override public int height(boolean p) { return rows(p).size() * 13; }

        @Override public void draw(DrawContext c, int x, int y, boolean p) {
            int w = width(p);
            int i = 0;
            for (String[] r : rows(p)) {
                int ry = y + i * 13;
                Ui.round(c, x, ry, w, 12, 2, 0x99101528);
                Ui.text(c, r[0], x + 4, ry + 2, Ui.TEXT);
                Ui.text(c, r[1], x + w - 4 - Ui.width(r[1]), ry + 2, Ui.s2());
                i++;
            }
        }
    };

    // ---------------- Visuals ----------------

    static Field optionValue;

    static void forceOption(SimpleOption<?> opt, Object value) {
        try {
            if (optionValue == null) {
                Class<?> cls = SimpleOption.class;
                try {
                    optionValue = cls.getDeclaredField("field_37868"); // intermediary name of SimpleOption.value
                } catch (NoSuchFieldException e) {
                    optionValue = cls.getDeclaredField("value");
                }
                optionValue.setAccessible(true);
            }
            optionValue.set(opt, value);
        } catch (Exception e) {
            System.err.println("[Reze] could not change option: " + e);
        }
    }

    static final Module FULLBRIGHT = new Module("fullbright", "Fullbright", "See in caves and at night", "Visuals", false) {
        Double before = null;

        @Override public void tick() {
            if (!isOn() || mc().options == null) return;
            SimpleOption<Double> g = mc().options.getGamma();
            Object v = g.getValue();
            if (!(v instanceof Double) || (Double) v < 15.0) {
                if (before == null && v instanceof Double) before = (Double) v;
                forceOption(g, 15.0);
            }
        }

        @Override protected void onDisable() {
            if (mc().options != null) forceOption(mc().options.getGamma(), before == null ? 0.5 : before);
            before = null;
        }
    };

    // ---------------- Utility ----------------

    static final Module SPRINT = new Module("sprint", "Toggle Sprint", "Always sprint without holding the key", "Utility", false) {
        @Override public void tick() {
            if (isOn() && mc().options != null && mc().player != null && mc().currentScreen == null)
                mc().options.sprintKey.setPressed(true);
        }

        @Override protected void onDisable() {
            if (mc().options != null) mc().options.sprintKey.setPressed(false);
        }
    };

    static KeyBinding zoomKey;

    static final Module ZOOM = new Module("zoom", "Zoom", "Hold C to zoom in. Change the key in Controls", "Visuals", true) {
        Integer fovBefore = null;
        boolean smoothBefore;
        float current = 1f;

        @Override public void tick() {
            if (mc().options == null || zoomKey == null) return;
            boolean held = isOn() && zoomKey.isPressed() && mc().currentScreen == null;
            float target = held ? 0.25f : 1f;
            current += (target - current) * 0.5f;
            if (Math.abs(current - target) < 0.02f) current = target;
            SimpleOption<Integer> fov = mc().options.getFov();
            if (current < 1f) {
                if (fovBefore == null) {
                    fovBefore = fov.getValue();
                    smoothBefore = mc().options.smoothCameraEnabled;
                    mc().options.smoothCameraEnabled = true;
                }
                forceOption(fov, Math.max(1, Math.round(fovBefore * current)));
            } else if (fovBefore != null) {
                forceOption(fov, fovBefore);
                mc().options.smoothCameraEnabled = smoothBefore;
                fovBefore = null;
            }
        }
    };

    static {
        ALL.add(FPS);
        ALL.add(CPS);
        ALL.add(PING);
        ALL.add(KEYS);
        ALL.add(ARMOR);
        ALL.add(POTIONS);
        ALL.add(COORDS);
        ALL.add(CLOCK);
        ALL.add(FULLBRIGHT);
        ALL.add(ZOOM);
        ALL.add(SPRINT);
    }

    // ---------------- HUD placement ----------------

    /** Screen position of a HUD module: x/y are fractions of the free space, so boxes stay on screen. */
    public static int[] place(Module m, int sw, int sh, boolean preview) {
        int w = m.width(preview), h = m.height(preview);
        int x = Math.round(m.x() * (sw - w));
        int y = Math.round(m.y() * (sh - h));
        return new int[]{Math.max(0, Math.min(sw - w, x)), Math.max(0, Math.min(sh - h, y)), w, h};
    }

    public static void renderHud(DrawContext c) {
        MinecraftClient mc = mc();
        if (mc.options == null || mc.options.hudHidden || mc.player == null) return;
        if (mc.getDebugHud() != null && mc.getDebugHud().shouldShowDebugHud()) return;
        if (mc.currentScreen instanceof HudEditorScreen) return;
        pollClicks();
        int sw = mc.getWindow().getScaledWidth(), sh = mc.getWindow().getScaledHeight();
        for (Module m : ALL) {
            if (!m.isHud() || !m.isOn() || !m.visible(false)) continue;
            int[] p = place(m, sw, sh, false);
            m.draw(c, p[0], p[1], false);
        }
    }
}
