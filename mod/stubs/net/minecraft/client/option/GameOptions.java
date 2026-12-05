package net.minecraft.client.option;
public class GameOptions {
  public KeyBinding sprintKey, sneakKey, forwardKey, backKey, leftKey, rightKey, jumpKey, attackKey, useKey;
  public boolean hudHidden; public boolean smoothCameraEnabled;
  public SimpleOption<Integer> getFov(){return null;} public SimpleOption<Double> getGamma(){return null;}
  public SimpleOption<Double> getDamageTiltStrength(){return null;} public SimpleOption<Double> getDistortionEffectScale(){return null;} public SimpleOption<Double> getFovEffectScale(){return null;}
}
