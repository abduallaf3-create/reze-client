package gg.reze.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.util.Identifier;

public class RezeClient implements ClientModInitializer {
    private static KeyBinding menuKey;

    @Override
    public void onInitializeClient() {
        Config.load();
        KeyBinding.Category cat = KeyBinding.Category.create(Identifier.of("reze", "main"));
        menuKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.reze.menu", 344, cat)); // Right Shift
        Modules.zoomKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.reze.zoom", 67, cat)); // C

        HudElementRegistry.addLast(Identifier.of("reze", "hud"), (context, tick) -> Modules.renderHud(context));
        ClientTickEvents.END_CLIENT_TICK.register(RezeClient::tick);
    }

    private static void tick(MinecraftClient mc) {
        while (menuKey.wasPressed()) {
            if (mc.currentScreen == null) mc.setScreen(new MenuScreen());
        }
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
