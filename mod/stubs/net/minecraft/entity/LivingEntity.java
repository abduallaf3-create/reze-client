package net.minecraft.entity;
public abstract class LivingEntity extends Entity {
  public java.util.Collection<net.minecraft.entity.effect.StatusEffectInstance> getStatusEffects(){return null;}
  public net.minecraft.item.ItemStack getEquippedStack(EquipmentSlot s){return null;}
  public boolean isDead(){return false;} public float getHealth(){return 0;} }
