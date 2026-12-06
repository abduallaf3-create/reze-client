package gg.reze.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.CloudRenderMode;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.SimpleOption;
import net.minecraft.particle.ParticlesMode;

/**
 * FPS Mode: Light, Strong or Maximum. Turns down the settings that cost the most FPS,
 * remembers yours, and puts them back when it's off. Only one level is on at a time.
 */
public class FpsMode extends Module {
    final int level; // 1 light, 2 strong, 3 maximum

    FpsMode(int level, String name, String desc) {
        super("fpsmode" + level, name, desc, "Performance", false);
        this.level = level;
    }

    @Override public String icon() { return "fps"; }

    static GameOptions opt() { return MinecraftClient.getInstance().options; }

    /** Set an option only when its current value has the type we expect. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static void set(SimpleOption o, Object v) {
        try {
            Object cur = o.getValue();
            if (cur != null && v != null && cur.getClass() == v.getClass() && !cur.equals(v)) o.setValue(v);
        } catch (Throwable t) {
            System.err.println("[Reze] FPS Mode skipped an option: " + t);
        }
    }

    static Object enumAt(Object[] values, int i) { return values != null && i < values.length ? values[i] : null; }

    private static void remember() {
        if (Config.bool("fps.saved", false)) return;
        GameOptions o = opt();
        Config.setNum("fps.view", ((Number) o.getViewDistance().getValue()).floatValue());
        Config.setNum("fps.sim", ((Number) o.getSimulationDistance().getValue()).floatValue());
        Config.setNum("fps.clouds", ordinal(o.getCloudRenderMode().getValue()));
        Config.setNum("fps.particles", ordinal(o.getParticles().getValue()));
        Config.setBool("fps.shadows", (Boolean) o.getEntityShadows().getValue());
        Config.setNum("fps.blend", ((Number) o.getBiomeBlendRadius().getValue()).floatValue());
        Config.setNum("fps.entdist", ((Number) o.getEntityDistanceScaling().getValue()).floatValue());
        Config.setBool("fps.saved", true);
    }

    static int ordinal(Object e) { return e instanceof Enum ? ((Enum<?>) e).ordinal() : 0; }

    static void restore() {
        if (!Config.bool("fps.saved", false) || opt() == null) return;
        GameOptions o = opt();
        set(o.getViewDistance(), Math.round(Config.num("fps.view", 12)));
        set(o.getSimulationDistance(), Math.round(Config.num("fps.sim", 8)));
        set(o.getCloudRenderMode(), enumAt(CloudRenderMode.values(), Math.round(Config.num("fps.clouds", 2))));
        set(o.getParticles(), enumAt(ParticlesMode.values(), Math.round(Config.num("fps.particles", 0))));
        set(o.getEntityShadows(), Config.bool("fps.shadows", true));
        set(o.getBiomeBlendRadius(), Math.round(Config.num("fps.blend", 2)));
        set(o.getEntityDistanceScaling(), (double) Config.num("fps.entdist", 1));
        Config.setBool("fps.saved", false);
    }

    void apply() {
        GameOptions o = opt();
        if (o == null) return;
        remember();
        int view = Math.round(Config.num("fps.view", 12)), sim = Math.round(Config.num("fps.sim", 8));
        // clouds: OFF, FAST, FANCY. particles: ALL, DECREASED, MINIMAL.
        set(o.getCloudRenderMode(), enumAt(CloudRenderMode.values(), level >= 2 ? 0 : 1));
        set(o.getParticles(), enumAt(ParticlesMode.values(), level >= 2 ? 2 : 1));
        set(o.getEntityShadows(), Boolean.FALSE);
        set(o.getBiomeBlendRadius(), level >= 2 ? 0 : 1);
        if (level >= 2) {
            set(o.getViewDistance(), Math.min(view, level == 3 ? 6 : 10));
            set(o.getSimulationDistance(), Math.min(sim, level == 3 ? 5 : 6));
            set(o.getEntityDistanceScaling(), level == 3 ? 0.5 : 0.75);
        }
    }

    @Override protected void onEnable() {
        for (Module m : Modules.ALL) if (m instanceof FpsMode && m != this && m.isOn()) Config.setBool(m.id + ".on", false);
        apply();
    }

    @Override protected void onDisable() {
        for (Module m : Modules.ALL) if (m instanceof FpsMode && m.isOn()) return;
        restore();
    }

    private boolean applied;

    @Override public void tick() {
        if (isOn() && !applied && opt() != null && MinecraftClient.getInstance().player != null) { apply(); applied = true; }
    }
}
