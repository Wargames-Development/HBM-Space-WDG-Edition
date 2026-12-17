package com.hbm.render.tileentity;

import org.lwjgl.opengl.GL11;

import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.ModBlocks;
import com.hbm.inventory.recipes.loader.GenericRecipe;
import com.hbm.main.MainRegistry;
import com.hbm.main.ResourceManager;
import com.hbm.render.item.ItemRenderBase;
import com.hbm.tileentity.machine.TileEntityVacuumAssembler;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraftforge.client.IItemRenderer;
import net.minecraftforge.common.util.ForgeDirection;

public class RenderVacuumAssembler extends TileEntitySpecialRenderer implements IItemRendererProvider {

	// Blender v6, 240 frames at 60 fps. Angles are absolute, in degrees.
	private static final int[] START = {5, 54, 102, 153, 201};
	private static final int[] END = {28, 71, 122, 170, 231};
	private static final double[][] POSES = {
		{12, 4, -9}, {-28.8, 10, 0}, {-32.4, 4, 0}, {-30.5, -1.5, 0}, {-28.7, 7.5, 0}, {12, 4, -9}
	};
	private static final int[] HITS = {35, 41, 47, 77, 83, 89, 95, 128, 134, 140, 146, 176, 182, 188, 194};
	private final AssemblyWorkpiece workpiece = new AssemblyWorkpiece();

	@Override public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float partial) {
		TileEntityVacuumAssembler machine = (TileEntityVacuumAssembler) tile;
		ForgeDirection facing = ForgeDirection.getOrientation(tile.getBlockMetadata() - BlockDummyable.offset);
		int end = machine.animationTick < machine.previousTick ? 80 : machine.animationTick;
		double tick = machine.previousTick + (end - machine.previousTick) * partial;
		double engaged = (machine.previousEngagement + (machine.engagement - machine.previousEngagement) * partial) / 8D;
		GL11.glPushMatrix();
		GL11.glTranslated(x + .5 - .5 * facing.offsetX, y, z + .5 - .5 * facing.offsetZ);
		GL11.glRotated(Math.toDegrees(Math.atan2(facing.offsetX, facing.offsetZ)), 0, 1, 0);
		double height = 0;
		GenericRecipe recipe = machine.vacuumModule.getRecipe();
		if(recipe != null && MainRegistry.proxy.me().getDistanceSq(tile.xCoord, tile.yCoord, tile.zCoord) < 35 * 35) {
			height = workpiece.draw(machine, recipe);
		}
		renderMachine(1 + tick * 3, smooth(engaged), height);
		GL11.glPopMatrix();
	}

	private static double smooth(double t) { return t * t * t * (10 + t * (6 * t - 15)); }

	private static void translate(double x, double y, double z) {
		GL11.glTranslated(x / 16D, y / 16D, z / 16D);
	}

	private void renderMachine(double frame, double engaged, double height) {
		bindTexture(ResourceManager.assembly_machine_tex);
		ResourceManager.vacuum_assembler.renderPart("BaseAssembly");
		bindTexture(ResourceManager.vac_cir_station_tex);
		ResourceManager.vacuum_assembler.renderPart("BaseVacuum");
		bindTexture(ResourceManager.vacuum_assembler_tex);
		ResourceManager.vacuum_assembler.renderPart("Base");
		GL11.glPushMatrix();
		translate(19.38, 24.23, -9);
		GL11.glRotated((frame - 1) * 7.5, 0, 1, 0);
		ResourceManager.vacuum_assembler.renderPart("Rotor");
		GL11.glPopMatrix();

		int move = 0;
		while(move < END.length - 1 && frame >= END[move]) move++;
		double t = Math.max(0, Math.min(1, (frame - START[move]) / (END[move] - START[move])));
		double arc = Math.sin(Math.PI * t);
		double shoulder = angle(move, 0, smooth(t), engaged);
		double reach = angle(move, 1, smooth(t), engaged) + (move == 0 || move == 4 ? 8 : 4) * arc * arc * engaged;
		double tilt = angle(move, 2, smooth(t), engaged);
		double wrist = 17.85 + 10.5 * Math.cos(Math.toRadians(shoulder)) + 7 * Math.sin(Math.toRadians(reach));
		for(int side = -1; side <= 1; side += 2) {
			String suffix = side < 0 ? "L" : "R";
			GL11.glPushMatrix();
			translate(side * 19, 17.85, 5);
			GL11.glRotated(-side * shoulder, 0, 0, 1);
			link("Shoulder" + suffix);
			translate(0, 10.5, 0);
			GL11.glRotated(-side * (reach - shoulder), 0, 0, 1);
			link("Elbow" + suffix);
			translate(-side * 7, 0, 0);
			GL11.glRotated(-side * (tilt - reach), 0, 0, 1);
			ResourceManager.vacuum_assembler.renderPart("Wrist" + suffix + "Assembly");
			double strike = impact(frame, side) * engaged;
			translate(0, 4.05 + (28.711 - wrist - 4.05) * strike + height, 0);
			ResourceManager.vacuum_assembler.renderPart("Toolslide" + suffix + "Assembly");
			GL11.glPopMatrix();
		}
	}

	private void link(String name) {
		bindTexture(ResourceManager.vacuum_assembler_tex);
		ResourceManager.vacuum_assembler.renderPart(name);
		bindTexture(ResourceManager.assembly_machine_tex);
		ResourceManager.vacuum_assembler.renderPart(name + "Assembly");
	}

	private static double angle(int move, int axis, double fraction, double engaged) {
		double a = POSES[move][axis], b = POSES[move + 1][axis], home = POSES[0][axis];
		return home + (a + (b - a) * fraction - home) * engaged;
	}

	private static double impact(double frame, int side) {
		for(int i = side < 0 ? 0 : 1; i < HITS.length; i += 2) {
			double x = frame - HITS[i];
			if(x >= -3 && x <= 0) return Math.pow((x + 3) / 3, 1.65);
			if(x > 0 && x <= 6) return Math.pow(1 - x / 6, 2);
		}
		return 0;
	}

	@Override public Item getItemForRenderer() { return Item.getItemFromBlock(ModBlocks.machine_vacuum_assembler); }

	@Override public IItemRenderer getRenderer() {
		return new ItemRenderBase() {
			@Override public void renderInventory() {
				GL11.glTranslated(0, -2.75, 0);
				GL11.glScaled(4.5, 4.5, 4.5);
			}
			@Override public void renderCommonWithStack(ItemStack stack) {
				GL11.glScaled(.75, .75, .75);
				renderMachine(1, 0, 0);
			}
		};
	}
}
