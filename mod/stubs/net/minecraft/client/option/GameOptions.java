package net.minecraft.client.option;
public class GameOptions {
  public KeyBinding sprintKey, sneakKey, forwardKey, backKey, leftKey, rightKey, jumpKey, attackKey, useKey;
  public boolean hudHidden; public boolean smoothCameraEnabled;
  public SimpleOption<Integer> getFov(){return null;} public SimpleOption<Double> getGamma(){return null;}
  public SimpleOption<Double> getDamageTiltStrength(){return null;} public SimpleOption<Double> getDistortionEffectScale(){return null;} public SimpleOption<Double> getFovEffectScale(){return null;}
  public SimpleOption<Integer> getViewDistance(){return null;} public SimpleOption<Integer> getSimulationDistance(){return null;} public SimpleOption<Object> getCloudRenderMode(){return null;} public SimpleOption<Object> getParticles(){return null;} public SimpleOption<Boolean> getEntityShadows(){return null;} public SimpleOption<Integer> getBiomeBlendRadius(){return null;} public SimpleOption<Double> getEntityDistanceScaling(){return null;}
}
