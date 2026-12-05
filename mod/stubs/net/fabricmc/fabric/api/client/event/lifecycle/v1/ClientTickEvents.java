package net.fabricmc.fabric.api.client.event.lifecycle.v1;
public final class ClientTickEvents {
  public static final net.fabricmc.fabric.api.event.Event<EndTick> END_CLIENT_TICK = null;
  @FunctionalInterface public interface EndTick { void onEndTick(net.minecraft.client.MinecraftClient client); } }
