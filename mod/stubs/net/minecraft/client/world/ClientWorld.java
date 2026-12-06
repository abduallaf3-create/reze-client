package net.minecraft.client.world;
public class ClientWorld implements net.minecraft.world.BlockView {
  public int getTopY(net.minecraft.world.Heightmap.Type t, int x, int z){return 0;}
  public boolean isChunkLoaded(int cx, int cz){return false;}
  public int getBottomY(){return 0;}
  public net.minecraft.block.BlockState getBlockState(net.minecraft.util.math.BlockPos p){return null;}
  public Iterable<net.minecraft.entity.Entity> getEntities(){return null;}
  public net.minecraft.registry.RegistryKey<?> getRegistryKey(){return null;}
}
