package net.minecraft.client;
public class MinecraftClient {
  public net.minecraft.client.world.ClientWorld world; public net.minecraft.client.option.GameOptions options;
  public net.minecraft.client.network.ClientPlayerEntity player; public net.minecraft.client.gui.screen.Screen currentScreen;
  public net.minecraft.client.font.TextRenderer textRenderer;
  public static MinecraftClient getInstance(){return null;}
  public void setScreen(net.minecraft.client.gui.screen.Screen s){}
  public net.minecraft.client.util.Window getWindow(){return null;}
  public int getCurrentFps(){return 0;}
  public net.minecraft.client.network.ClientPlayNetworkHandler getNetworkHandler(){return null;}
  public net.minecraft.client.gui.hud.DebugHud getDebugHud(){return null;}
  public net.minecraft.client.network.ServerInfo getCurrentServerEntry(){return null;}
  public net.minecraft.client.texture.TextureManager getTextureManager(){return null;}
  public net.minecraft.server.integrated.IntegratedServer getServer(){return null;}
}
