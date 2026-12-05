package net.minecraft.client.option;
public class KeyBinding {
  public KeyBinding(String id, int code, Category cat){}
  public boolean isPressed(){return false;} public boolean wasPressed(){return false;} public void setPressed(boolean b){}
  public static final class Category { public static Category create(net.minecraft.util.Identifier id){return null;} }
}
