package net.minecraft.client.gui;
public class DrawContext {
  public void fill(int a,int b,int c,int d,int color){}
  public void drawText(net.minecraft.client.font.TextRenderer t, String s, int x, int y, int color, boolean shadow){}
  public void drawItem(net.minecraft.item.ItemStack s, int x, int y){}
  public void drawStackOverlay(net.minecraft.client.font.TextRenderer t, net.minecraft.item.ItemStack s, int x, int y){}
  public org.joml.Matrix3x2fStack getMatrices(){return null;}
  public void enableScissor(int a,int b,int c,int d){} public void disableScissor(){}
}
