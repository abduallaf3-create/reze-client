package net.minecraft.client.gui.screen;
public abstract class Screen {
  public int width, height; protected net.minecraft.client.font.TextRenderer textRenderer; protected net.minecraft.client.MinecraftClient client;
  protected Screen(net.minecraft.text.Text title){}
  public void render(net.minecraft.client.gui.DrawContext c, int mx, int my, float d){}
  public boolean mouseClicked(net.minecraft.client.gui.Click c, boolean dbl){return false;}
  public boolean mouseReleased(net.minecraft.client.gui.Click c){return false;}
  public boolean mouseDragged(net.minecraft.client.gui.Click c, double dx, double dy){return false;}
  public boolean mouseScrolled(double x, double y, double h, double v){return false;}
  public boolean keyPressed(net.minecraft.client.input.KeyInput k){return false;}
  public boolean charTyped(net.minecraft.client.input.CharInput c){return false;}
  public boolean shouldPause(){return true;}
  public void close(){}
}
