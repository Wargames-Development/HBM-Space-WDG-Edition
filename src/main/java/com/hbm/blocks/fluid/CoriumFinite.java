package com.hbm.blocks.fluid;

import com.hbm.handler.radiation.RadiationSources;
import java.util.Random;

import com.hbm.blocks.ModBlocks;
import com.hbm.lib.ModDamageSource;
import com.hbm.util.ContaminationUtil;
import com.hbm.util.ContaminationUtil.ContaminationType;
import com.hbm.util.ContaminationUtil.HazardType;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fluids.Fluid;

public class CoriumFinite extends GenericFiniteFluid {

	private final ThreadLocal<RadioactiveFluid.Origin> current = new ThreadLocal<>();

	// Finite fluids redistribute into air even when displacement returned false.
	private boolean allowed(World world, int x, int z) {
		RadioactiveFluid.Origin origin = current.get();
		if(origin == null || ((origin.x >> 4) == (x >> 4) && (origin.z >> 4) == (z >> 4))) return true;
		return RadiationSources.canMove(world, origin.party, origin.x, origin.z, x, z);
	}

	@Override
	public int getQuantaValue(IBlockAccess world, int x, int y, int z) {
		if(world instanceof World && !allowed((World) world, x, z)) return -1;
		return super.getQuantaValue(world, x, y, z);
	}

	@Override
	public void onBlockAdded(World world, int x, int y, int z) {
		super.onBlockAdded(world, x, y, z);
		RadioactiveFluid.Origin origin = current.get();
		if(origin != null) RadiationSources.record(world, x, y, z, origin.party);
	}

	@Override
	public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
		RadiationSources.record(world, x, y, z, null);
		super.breakBlock(world, x, y, z, block, meta);
	}

	public CoriumFinite(Fluid fluid, Material material) {
		super(fluid, material, "corium_still", "corium_flowing");
		setQuantaPerBlock(5);
		this.tickRate = 30;
	}

	@Override
	public boolean canDisplace(IBlockAccess world, int x, int y, int z) {
		Block b = world.getBlock(x, y, z);
		float res = (float) (Math.sqrt(b.getExplosionResistance(null)) * 3);
		
		if(res < 1)
			return true;
		Random rand = new Random();
		
		return b.getMaterial().isLiquid() || rand.nextInt((int) res) == 0;
	}

	@Override
	public boolean displaceIfPossible(World world, int x, int y, int z) {

		if(!allowed(world, x, z) || world.getBlock(x, y, z).getMaterial().isLiquid()) {
			return false;
		}
		return canDisplace(world, x, y, z);
	}

	@Override
	public void onEntityCollidedWithBlock(World world, int x, int y, int z, Entity entity) {
		if(!RadiationSources.active(world, x, y, z)) return;
		entity.setInWeb();
		entity.setFire(3);
		entity.attackEntityFrom(ModDamageSource.radiation, 2F);
		
		if(entity instanceof EntityLivingBase)
			ContaminationUtil.contaminate((EntityLivingBase)entity, HazardType.RADIATION, ContaminationType.CREATIVE, 1F);
	}
	
	@Override
	public void updateTick(World world, int x, int y, int z, Random rand) {

		// COFH core apparently replaces the water block class with an incompatible type which breaks
		// the finite fluid implementation. can't recreate the issue, but according to the provided log
		// it seems like this shitty band aid might work
		if(!RadiationSources.active(world, x, y, z)) return;
		RadioactiveFluid.Origin previous = current.get();
		RadioactiveFluid.Origin source = new RadioactiveFluid.Origin(world, x, y, z);
		current.set(source);
		try {
			super.updateTick(world, x, y, z, rand);
		} catch(ClassCastException ex) {
			if(!world.isRemote) world.setBlockToAir(x, y, z);
		} finally {
			if(previous == null) current.remove();
			else current.set(previous);
		}
		
		if(!world.isRemote && world.getBlock(x, y, z) == this && rand.nextInt(10) == 0 && world.getBlock(x, y - 1, z) != this) {
			
			if(rand.nextInt(3) == 0)
				world.setBlock(x, y, z, ModBlocks.block_corium);
			else
				world.setBlock(x, y, z, ModBlocks.block_corium_cobble);
			RadiationSources.record(world, x, y, z, source.party);
		}
	}
	
	@Override
	@SideOnly(Side.CLIENT)
	public int getRenderBlockPass() {
		return 0;
	}

	@Override
	public boolean isReplaceable(IBlockAccess world, int x, int y, int z) {
		return false;
	}
}
