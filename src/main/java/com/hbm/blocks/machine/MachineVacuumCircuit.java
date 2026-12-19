package com.hbm.blocks.machine;

import java.util.Collections;

import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.ILookOverlay;
import com.hbm.tileentity.TileEntityProxyCombo;
import com.hbm.tileentity.machine.TileEntityMachineVacuumCircuit;
import com.hbm.util.BobMathUtil;
import com.hbm.util.i18n.I18nUtil;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderGameOverlayEvent.Pre;

public class MachineVacuumCircuit extends BlockDummyable implements ILookOverlay {

	public MachineVacuumCircuit(Material mat) {
		super(mat);
	}

	@Override
	public TileEntity createNewTileEntity(World world, int meta) {
		if(meta >= 12) return new TileEntityMachineVacuumCircuit();
		return new TileEntityProxyCombo().inventory().power().fluid();
	}

	@Override
	public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX, float hitY, float hitZ) {
		return this.standardOpenBehavior(world, x, y, z, player, 0);
	}

	@Override
	public int[] getDimensions() {
		return new int[] {0, 0, 1, 1, 1, 1};
	}

	@Override
	public int getOffset() {
		return 0;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void printHook(Pre event, World world, int x, int y, int z) {
		int[] pos = this.findCore(world, x, y, z);
		if(pos == null) return;

		TileEntity tile = world.getTileEntity(pos[0], pos[1], pos[2]);
		if(tile instanceof TileEntityMachineVacuumCircuit && !((TileEntityMachineVacuumCircuit) tile).canOperate) {
			printVacuumWarning(event, getUnlocalizedName());
		}
	}

	@SideOnly(Side.CLIENT)
	static void printVacuumWarning(Pre event, String blockName) {
		int color = BobMathUtil.getBlink() ? 0xff0000 : 0xffff00;
		String warning = "&[" + color + "&]! ! ! " + I18nUtil.resolveKey("atmosphere.noAir") + " ! ! !";
		ILookOverlay.printGeneric(event, I18nUtil.resolveKey(blockName + ".name"), 0xffff00, 0x404000, Collections.singletonList(warning));
	}

}
