package com.hbm.blocks.machine;

import com.hbm.blocks.ILookOverlay;
import com.hbm.tileentity.TilePort.PortDef;
import com.hbm.tileentity.machine.TileEntityVacuumAssembler;
import com.hbm.tileentity.machine.TileEntityVacuumAssembler.Environment;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.material.Material;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderGameOverlayEvent.Pre;
import net.minecraftforge.common.util.ForgeDirection;

public class MachineVacuumAssembler extends MachineAssemblyMachine implements ILookOverlay {

	public MachineVacuumAssembler(Material material) { super(material); }

	@Override public TileEntity createNewTileEntity(World world, int meta) {
		return meta >= 12 ? new TileEntityVacuumAssembler() : super.createNewTileEntity(world, meta);
	}

	@Override @SideOnly(Side.CLIENT)
	public void printHook(Pre event, World world, int x, int y, int z) {
		int[] pos = findCore(world, x, y, z);
		if(pos == null) return;

		TileEntity tile = world.getTileEntity(pos[0], pos[1], pos[2]);
		if(!(tile instanceof TileEntityVacuumAssembler)) return;

		Environment state = ((TileEntityVacuumAssembler) tile).environment;
		if(state == Environment.AIR || state == Environment.ORBIT) {
			MachineVacuumCircuit.printVacuumWarning(event, getUnlocalizedName());
		}
	}

	// Core in the middle of the front row. The rear row extends opposite the facing.
	@Override public int[] getDimensions() { return new int[] {2, 0, 1, 0, 1, 1}; }
	@Override public int getOffset() { return 0; }

	@Override public int[][] getAllPorts(ForgeDirection dir) {
		return rotatePorts(new int[][] {
			{-1, 0, 0, 3}, {0, 0, 0, 3}, {1, 0, 0, 3},
			{-1, 0, -1, 2}, {0, 0, -1, 2}, {1, 0, -1, 2},
			{-1, 0, 0, 4}, {-1, 0, -1, 4}, {1, 0, 0, 5}, {1, 0, -1, 5}
		}, dir);
	}

	/** Group corner faces by block so each proxy has a single network position. */
	public PortDef[] getNetworkPorts(int x, int y, int z, ForgeDirection dir) {
		int[][] faces = getAllPorts(dir);
		PortDef[] ports = new PortDef[6];
		for(int i = 0; i < ports.length; i++) {
			int[] face = faces[i];
			ForgeDirection outward = ForgeDirection.getOrientation(face[3]);
			ForgeDirection side = null;
			for(int j = 6; j < faces.length; j++) {
				if(faces[j][0] == face[0] && faces[j][2] == face[2]) side = ForgeDirection.getOrientation(faces[j][3]);
			}
			ports[i] = side == null ? PortDef.make(x + face[0], y, z + face[2], outward)
					: PortDef.make(x + face[0], y, z + face[2], outward, side);
		}
		return ports;
	}
}
