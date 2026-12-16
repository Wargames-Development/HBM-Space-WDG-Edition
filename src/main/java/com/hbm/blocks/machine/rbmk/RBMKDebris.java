package com.hbm.blocks.machine.rbmk;

import net.minecraft.world.World;
import com.hbm.handler.radiation.RadiationSources;
import cpw.mods.fml.client.registry.RenderingRegistry;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;

public class RBMKDebris extends Block {

	@Override
	public void breakBlock(World world, int x, int y, int z, net.minecraft.block.Block block, int meta) {
		RadiationSources.record(world, x, y, z, null);
		super.breakBlock(world, x, y, z, block, meta);
	}


	public RBMKDebris() {
		super(Material.iron);
	}

	public static int renderID = RenderingRegistry.getNextAvailableRenderId();
	
	@Override
	public int getRenderType(){
		return this.renderID;
	}

	@Override
	public boolean isOpaqueCube() {
		return false;
	}

	@Override
	public boolean renderAsNormalBlock() {
		return false;
	}
}
