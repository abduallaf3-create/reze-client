package net.minecraft.client.gui;
public class DrawContext {
  public void fill(int a,int b,int c,int d,int color){}
  public void drawText(net.minecraft.client.font.TextRenderer t, String s, int x, int y, int color, boolean shadow){}
  public void drawText(net.minecraft.client.font.TextRenderer t, net.minecraft.text.Text s, int x, int y, int color, boolean shadow){}
  public void drawTexture(com.mojang.blaze3d.pipeline.RenderPipeline p, net.minecraft.util.Identifier id, int x, int y, float u, float v, int w, int h, int rw, int rh, int tw, int th, int color){}
  public int getScaledWindowWidth(){return 0;} public int getScaledWindowHeight(){return 0;}
  public void drawItem(net.minecraft.item.ItemStack s, int x, int y){}
  public void drawStackOverlay(net.minecraft.client.font.TextRenderer t, net.minecraft.item.ItemStack s, int x, int y){}
  public org.joml.Matrix3x2fStack getMatrices(){return null;}
  public void enableScissor(int a,int b,int c,int d){} public void disableScissor(){}
}
