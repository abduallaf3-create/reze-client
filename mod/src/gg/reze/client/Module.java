package gg.reze.client;

import net.minecraft.client.gui.DrawContext;

/** One feature in the Reze menu. HUD modules also draw a box on screen. */
public abstract class Module {
    public final String id, name, desc, group;
    private final boolean defaultOn;
    public float anim; // 0..1 for the switch animation
    public float hover; // 0..1 hover animation in the menu

    /** Icon texture name (textures/gui/icons/<name>.png). */
    public String icon() { return id; }

    protected Module(String id, String name, String desc, String group, boolean defaultOn) {
        this.id = id;
        this.name = name;
        this.desc = desc;
        this.group = group;
        this.defaultOn = defaultOn;
        this.anim = isOn() ? 1 : 0;
    }

    public boolean isOn() { return Config.bool(id + ".on", defaultOn); }

    public void set(boolean on) {
        if (on == isOn()) return;
        Config.setBool(id + ".on", on);
        if (on) onEnable(); else onDisable();
    }

    public void toggle() { set(!isOn()); }

    protected void onEnable() {}
    protected void onDisable() {}
    public void tick() {}

    /** HUD modules override this. */
    public boolean isHud() { return false; }

    // ---- HUD box ----
    public float defX() { return 0.01f; }
    public float defY() { return 0.01f; }
    public float x() { return Config.num(id + ".x", defX()); }
    public float y() { return Config.num(id + ".y", defY()); }
    public void move(float x, float y) { Config.setNum(id + ".x", x); Config.setNum(id + ".y", y); }

    /** Size of the box in GUI pixels (preview = drawing in the HUD editor). */
    public int width(boolean preview) { return 0; }
    public int height(boolean preview) { return 0; }

    /** Draw at the given top-left corner. */
    public void draw(DrawContext c, int x, int y, boolean preview) {}

    public boolean visible(boolean preview) { return width(preview) > 0; }
}
