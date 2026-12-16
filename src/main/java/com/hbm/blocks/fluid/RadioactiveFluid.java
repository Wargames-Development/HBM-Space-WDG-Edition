package com.hbm.blocks.fluid;

import com.hbm.handler.radiation.RadiationSources;
import java.util.Random;
import java.util.UUID;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.world.World;
import net.minecraftforge.fluids.BlockFluidClassic;
import net.minecraftforge.fluids.Fluid;

/** Forge passes only the destination to flowIntoBlock. Keep the tick's origin through nested updates. */
public abstract class RadioactiveFluid extends BlockFluidClassic {
	private final ThreadLocal<Origin> current = new ThreadLocal<>();

	static final class Origin {
		final int x, z;
		final UUID party;

		Origin(World world, int x, int y, int z) {
			this.x = x;
			this.z = z;
			party = RadiationSources.at(world, x, y, z);
		}
	}

	protected RadioactiveFluid(Fluid fluid, Material material) {
		super(fluid, material);
	}

	boolean radioactive() {
		return true;
	}

	@Override
	public void updateTick(World world, int x, int y, int z, Random rand) {
		if(!radioactive()) {
			super.updateTick(world, x, y, z, rand);
			return;
		}
		if(!RadiationSources.active(world, x, y, z)) return;
		Origin previous = current.get();
		current.set(new Origin(world, x, y, z));
		try {
			super.updateTick(world, x, y, z, rand);
		} finally {
			if(previous == null) current.remove();
			else current.set(previous);
		}
	}

	@Override
	protected void flowIntoBlock(World world, int x, int y, int z, int meta) {
		Origin from = current.get();
		if(from != null && !RadiationSources.canMove(world, from.party, from.x, from.z, x, z)) return;
		boolean existed = world.getBlock(x, y, z) == this;
		super.flowIntoBlock(world, x, y, z, meta);
		if(from != null && !existed && world.getBlock(x, y, z) == this)
			RadiationSources.record(world, x, y, z, from.party);
	}

	@Override
	public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
		RadiationSources.record(world, x, y, z, null);
		super.breakBlock(world, x, y, z, block, meta);
	}
}
