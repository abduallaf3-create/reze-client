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
    public static final String[] GROUPS = {"HUD", "Map", "Visuals", "Utility", "Performance"};
    public static final String[] GROUP_DESC = {"What you see on screen", "Minimap, waypoints, world map", "Light, shake and wobble", "Zoom, sprint and view", "FPS Mode levels"};
    public static final String[] GROUP_ICON = {"hud", "map", "visuals", "utility", "sprint"};

    static final Module FPS_LIGHT = new FpsMode(1, "FPS Mode: Light", "Fast clouds, fewer particles, no entity shadows");
    static final Module FPS_STRONG = new FpsMode(2, "FPS Mode: Strong", "Also: no clouds, fewest particles, 10 chunks");
    static final Module FPS_MAX = new FpsMode(3, "FPS Mode: Maximum", "Everything lowest for weak PCs and big fights");

    /** A switch with no code of its own: other parts of Reze read its setting. */
    static Module flag(String id, String name, String desc, String group, String icon, boolean on) {
        return new Module(id, name, desc, group, on) {
            @Override public String icon() { return icon; }
        };
    }

    static final Module MINIMAP = new Minimap();
    static final Module COMPASS = new MapScreens.Compass();
    static final Module WAYPOINTS = flag("waypoints", "Waypoints", "Save spots with B, see them all with U", "Map", "pin", true);
    static final Module DEATHPOINT = flag("deathpoint", "Death Point", "A waypoint where you last died", "Map", "skull", true);
    static final Module RADAR = flag("radar", "Mob Radar", "Mobs and players on the minimap", "Map", "radar", true);
    static final Module ANIMALS = flag("animals", "Animals on Radar", "Show passive mobs too, in yellow", "Map", "paw", true);
    static final Module CAVES = flag("caves", "Cave Mode", "Underground, the map shows the cave you are in", "Map", "cave", true);
    static final Module WORLDMAP = flag("worldmap", "World Map", "Press M for a big map of the loaded area", "Map", "map", true);

    /** HUD background opacity, 0..1. */
    static int hudBg() { return Ui.alpha(0x0E1226, Math.round(255 * Config.num("hudOpacity", 0.62f))); }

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
            String v = value(preview);
            if (v == null) return 0;
            String l = label();
            return 22 + (l == null ? 0 : Ui.widthBold(l) + 4) + Ui.width(v) + 7;
        }

        @Override public int height(boolean preview) { return 17; }

        @Override public void draw(DrawContext c, int x, int y, boolean preview) {
            String v = value(preview);
            if (v == null) return;
            int w = width(preview);
            Ui.round(c, x, y, w, 17, 6, hudBg());
            Ui.icon(c, icon(), x + 6, y + 4, 10, Ui.s2());
            int tx = x + 22;
            String l = label();
            if (l != null) {
                Ui.bold(c, l, tx, y + 5, Ui.s2());
                tx += Ui.widthBold(l) + 4;
            }
            Ui.text(c, v, tx, y + 5, Ui.TEXT);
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

    static final TextHud CPS = new TextHud("cps", "CPS", "Clicks per second, left and right", true, 0.005f, 0.065f) {
        String label() { return "CPS"; }
        String value(boolean p) { return CLICKS_L.size() + " | " + CLICKS_R.size(); }
    };

    static final TextHud PING = new TextHud("ping", "Ping", "Your connection to the server", true, 0.005f, 0.12f) {
        String label() { return "Ping"; }
        String value(boolean p) {
            ClientPlayerEntity pl = mc().player;
            if (pl == null || mc().getNetworkHandler() == null) return p ? "42 ms" : null;
            PlayerListEntry e = mc().getNetworkHandler().getPlayerListEntry(pl.getUuid());
            return e == null ? (p ? "0 ms" : null) : e.getLatency() + " ms";
        }
    };

    static final TextHud COORDS = new TextHud("coords", "Coordinates", "Where you are and which way you face", false, 0.005f, 0.175f) {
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

    static final TextHud MEMORY = new TextHud("memory", "Memory", "How much memory the game uses", false, 0.005f, 0.23f) {
        String label() { return "RAM"; }
        String value(boolean p) {
            Runtime r = Runtime.getRuntime();
            long used = (r.totalMemory() - r.freeMemory()) >> 20, max = r.maxMemory() >> 20;
            return used + " / " + max + " MB";
        }
    };

    static final TextHud SERVER = new TextHud("server", "Server", "The server you are on", false, 0.5f, 0.01f) {
        String value(boolean p) {
            net.minecraft.client.network.ServerInfo si = mc().getCurrentServerEntry();
            if (si == null || si.address == null) return p ? "play.example.net" : null;
            return si.address;
        }
    };

    static final Module KEYS = new Module("keys", "Keystrokes", "Keys and clicks on screen", "HUD", true) {
        @Override public boolean isHud() { return true; }
        @Override public float defX() { return 0.005f; }
        @Override public float defY() { return 0.6f; }
        @Override public int width(boolean p) { return 62; }
        @Override public int height(boolean p) { return 72; }

        private final float[] glowAnim = new float[7];

        private void key(DrawContext c, int i, int x, int y, int w, int h, String s, boolean down) {
            glowAnim[i] += ((down ? 1f : 0f) - glowAnim[i]) * 0.35f;
            float t = glowAnim[i];
            Ui.round(c, x, y, w, h, 5, Ui.lerp(hudBg(), Ui.alpha(Ui.s2(), 235), t));
            int tw = Ui.widthBold(s);
            Ui.bold(c, s, x + (w - tw) / 2, y + (h - 8) / 2 + 1, Ui.lerp(Ui.TEXT, Ui.ON_ACCENT, t));
        }

        @Override public void draw(DrawContext c, int x, int y, boolean p) {
            GameOptions o = mc().options;
            boolean w = o != null && o.forwardKey.isPressed(), a = o != null && o.leftKey.isPressed();
            boolean s = o != null && o.backKey.isPressed(), d = o != null && o.rightKey.isPressed();
            boolean j = o != null && o.jumpKey.isPressed();
            boolean l = o != null && o.attackKey.isPressed(), r = o != null && o.useKey.isPressed();
            key(c, 0, x + 21, y, 20, 20, "W", w);
            key(c, 1, x, y + 21, 20, 20, "A", a);
            key(c, 2, x + 21, y + 21, 20, 20, "S", s);
            key(c, 3, x + 42, y + 21, 20, 20, "D", d);
            key(c, 4, x, y + 42, 30, 18, CLICKS_L.size() + " CPS", l);
            key(c, 5, x + 32, y + 42, 30, 18, CLICKS_R.size() + " CPS", r);
            glowAnim[6] += ((j ? 1f : 0f) - glowAnim[6]) * 0.35f;
            Ui.round(c, x, y + 62, 62, 10, 4, Ui.lerp(hudBg(), Ui.alpha(Ui.s2(), 235), glowAnim[6]));
            Ui.round(c, x + 22, y + 66, 18, 2, 1, Ui.lerp(Ui.TEXT, Ui.ON_ACCENT, glowAnim[6]));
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
                    Ui.round(c, x, y + i * 18, 52, 17, 6, hudBg());
                    Ui.icon(c, "armor", x + 4, y + i * 18 + 3, 11, Ui.s2());
                    Ui.text(c, "100%", x + 21, y + i * 18 + 5, Ui.TEXT);
                }
                return;
            }
            for (int i = 0; i < st.size(); i++) {
                ItemStack s = st.get(i);
                int iy = y + i * 18;
                Ui.round(c, x, iy, 52, 17, 6, hudBg());
                c.drawItem(s, x + 1, iy);
                c.drawStackOverlay(Ui.font(), s, x, iy);
                if (s.isDamageable() && s.getMaxDamage() > 0) {
                    int pct = Math.round(100f * (s.getMaxDamage() - s.getDamage()) / s.getMaxDamage());
                    int col = pct > 50 ? Ui.TEXT : pct > 20 ? 0xFFFFD37A : 0xFFFF6B81;
                    Ui.text(c, pct + "%", x + 21, iy + 5, col);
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
            for (String[] r : rows(p)) w = Math.max(w, Ui.width(r[0]) + Ui.widthBold(r[1]) + 34);
            return w;
        }

        @Override public int height(boolean p) { return rows(p).size() * 19; }

        @Override public void draw(DrawContext c, int x, int y, boolean p) {
            int w = width(p);
            int i = 0;
            for (String[] r : rows(p)) {
                int ry = y + i * 19;
                Ui.round(c, x, ry, w, 17, 6, hudBg());
                Ui.icon(c, "potions", x + 5, ry + 3, 11, Ui.s2());
                Ui.text(c, r[0], x + 21, ry + 5, Ui.TEXT);
                Ui.bold(c, r[1], x + w - 7 - Ui.widthBold(r[1]), ry + 5, Ui.s2());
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

    /** A module that pins one video option to a value while on, and puts it back when off. */
    static Module optionModule(String id, String name, String desc, String group, String icon,
                               java.util.function.Function<GameOptions, SimpleOption<?>> get, Object value) {
        return new Module(id, name, desc, group, false) {
            Object before;
            @Override public String icon() { return icon; }
            @Override public void tick() {
                if (!isOn() || mc().options == null) return;
                SimpleOption<?> o = get.apply(mc().options);
                if (!value.equals(o.getValue())) {
                    if (before == null) before = o.getValue();
                    forceOption(o, value);
                }
            }
            @Override protected void onDisable() {
                if (mc().options != null && before != null) forceOption(get.apply(mc().options), before);
                before = null;
            }
        };
    }

    static final Module NO_SHAKE = optionModule("noshake", "No Hurt Shake", "The camera stays still when you get hit", "Visuals",
            "shake", GameOptions::getDamageTiltStrength, 0.0);
    static final Module NO_WOBBLE = optionModule("nowobble", "No Wobble", "No screen wobble from nausea or portals", "Visuals",
            "wobble", GameOptions::getDistortionEffectScale, 0.0);
    static final Module STEADY_FOV = optionModule("steadyfov", "Steady FOV", "Sprinting and speed don't change your view", "Utility",
            "fov", GameOptions::getFovEffectScale, 0.0);

    static KeyBinding zoomKey;

    static final Module ZOOM = new Module("zoom", "Zoom", "Hold C to zoom in. Change the key in Controls", "Utility", true) {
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
        ALL.add(MEMORY);
        ALL.add(SERVER);
        ALL.add(FULLBRIGHT);
        ALL.add(ZOOM);
        ALL.add(FPS_LIGHT);
        ALL.add(FPS_STRONG);
        ALL.add(FPS_MAX);
        ALL.add(MINIMAP);
        ALL.add(COMPASS);
        ALL.add(WAYPOINTS);
        ALL.add(DEATHPOINT);
        ALL.add(RADAR);
        ALL.add(ANIMALS);
        ALL.add(CAVES);
        ALL.add(WORLDMAP);
        ALL.add(NO_SHAKE);
        ALL.add(NO_WOBBLE);
        ALL.add(SPRINT);
        ALL.add(STEADY_FOV);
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
