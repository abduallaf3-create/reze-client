package gg.reze.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.util.Identifier;

public class RezeClient implements ClientModInitializer {
    private static KeyBinding menuKey, addWaypointKey, waypointsKey, worldMapKey, zoomInKey, zoomOutKey;

    @Override
    public void onInitializeClient() {
        Config.load();
        KeyBinding.Category cat = KeyBinding.Category.create(Identifier.of("reze", "main"));
        menuKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.reze.menu", 344, cat)); // Right Shift
        Modules.zoomKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.reze.zoom", 67, cat)); // C
        addWaypointKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.reze.waypoint_add", 66, cat)); // B
        waypointsKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.reze.waypoints", 85, cat)); // U
        worldMapKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.reze.worldmap", 77, cat)); // M
        zoomInKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.reze.map_zoom_in", 93, cat)); // ]
        zoomOutKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.reze.map_zoom_out", 91, cat)); // [

        HudElementRegistry.addLast(Identifier.of("reze", "hud"), (context, tick) -> Modules.renderHud(context));
        ClientTickEvents.END_CLIENT_TICK.register(RezeClient::tick);
    }

    private static void tick(MinecraftClient mc) {
        while (menuKey.wasPressed()) {
            if (mc.currentScreen == null) mc.setScreen(new MenuScreen());
        }
        while (addWaypointKey.wasPressed()) {
            if (mc.currentScreen == null && mc.player != null && Modules.WAYPOINTS.isOn()) mc.setScreen(new MapScreens.AddWaypoint());
        }
        while (waypointsKey.wasPressed()) {
            if (mc.currentScreen == null && mc.player != null && Modules.WAYPOINTS.isOn()) mc.setScreen(new MapScreens.WaypointList());
        }
        while (worldMapKey.wasPressed()) {
            if (mc.currentScreen == null && mc.player != null && Modules.WORLDMAP.isOn()) mc.setScreen(new MapScreens.WorldMap());
        }
        while (zoomInKey.wasPressed()) Minimap.cycleZoom(-1);
        while (zoomOutKey.wasPressed()) Minimap.cycleZoom(1);
        try { Waypoints.tick(); } catch (Throwable t) { System.err.println("[Reze] waypoints: " + t); }
        for (Module m : Modules.ALL) {
            try {
                m.tick();
            } catch (Throwable t) {
                System.err.println("[Reze] " + m.name + ": " + t);
            }
        }
        Config.tick();
    }
}
