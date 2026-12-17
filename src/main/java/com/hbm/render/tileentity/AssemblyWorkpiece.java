package com.hbm.render.tileentity;

import java.nio.FloatBuffer;
import java.util.WeakHashMap;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import com.hbm.inventory.recipes.loader.GenericRecipe;
import com.hbm.inventory.recipes.loader.GenericRecipes.ChanceOutput;
import com.hbm.inventory.recipes.loader.GenericRecipes.ChanceOutputMulti;
import com.hbm.items.machine.ItemFluidIcon;
import com.hbm.tileentity.machine.TileEntityVacuumAssembler;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemRenderer;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraftforge.client.IItemRenderer;
import net.minecraftforge.client.IItemRenderer.ItemRenderType;
import net.minecraftforge.client.MinecraftForgeClient;

/** Stationary recipe output, in model pixels relative to the centre of the skid. */
final class AssemblyWorkpiece {
	private final WeakHashMap<ItemStack, Bounds> sizes = new WeakHashMap<>();
	private final RenderBlocks blocks = new RenderBlocks();
	private FloatBuffer feedback;
	private EntityItem sample;

	double draw(TileEntityVacuumAssembler tile, GenericRecipe recipe) {
		int index = tile.vacuumModule.displayIndex;
		boolean fluid = recipe.outputItem == null || index < 0;
		if(fluid && recipe.outputFluid == null) return 0;
		ItemStack product;
		if(fluid) {
			product = ItemFluidIcon.make(recipe.outputFluid[0]);
		} else {
			if(index >= recipe.outputItem.length) return 0;
			if(recipe.outputItem[index] instanceof ChanceOutput)
				product = ((ChanceOutput) recipe.outputItem[index]).stack;
			else product = ((ChanceOutputMulti) recipe.outputItem[index]).pool.get(0).stack;
		}
		ItemStack stack = product.copy();
		stack.stackSize = 1;
		GL11.glPushMatrix();
		GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
		try {
			GL11.glScaled(1D / 16, 1D / 16, 1D / 16);
			GL11.glEnable(GL11.GL_NORMALIZE);
			if(fluid) {
				GL11.glTranslated(18, 15.6, 12.32);
				icon(stack, 3, .1);
				return 0;
			}
			GL11.glTranslated(0, 14.22, 5.875);
			IItemRenderer renderer = MinecraftForgeClient.getItemRenderer(stack, ItemRenderType.ENTITY);
			if(renderer != null) {
				if(sample == null || sample.worldObj != tile.getWorldObj())
					sample = new EntityItem(tile.getWorldObj(), 0, 0, 0, stack);
				sample.setEntityItemStack(stack);
				sample.hoverStart = 0;
				sample.age = 0;
				Bounds size = sizes.get(product);
				if(size == null) {
					size = measure(renderer, stack);
					sizes.put(product, size);
				}
				if(size.valid()) {
					double height = size.fit();
					renderer.renderItem(ItemRenderType.ENTITY, stack, blocks, sample);
					return height - .48;
				}
			}
			icon(stack, 8, .48);
			return 0;
		} finally {
			GL11.glPopAttrib();
			GL11.glPopMatrix();
		}
	}

	private void icon(ItemStack stack, double width, double height) {
		Minecraft.getMinecraft().getTextureManager().bindTexture(stack.getItemSpriteNumber() == 0 ?
				TextureMap.locationBlocksTexture : TextureMap.locationItemsTexture);
		GL11.glTranslated(-width / 2, height, width / 2);
		GL11.glRotated(-90, 1, 0, 0);
		GL11.glScaled(width, width, width);
		for(int i = 0; i < stack.getItem().getRenderPasses(stack.getItemDamage()); i++) {
			IIcon icon = stack.getItem().getIcon(stack, i);
			if(icon == null) continue;
			int color = stack.getItem().getColorFromItemStack(stack, i);
			GL11.glColor3ub((byte) (color >> 16), (byte) (color >> 8), (byte) color);
			ItemRenderer.renderItemIn2D(Tessellator.instance, icon.getMaxU(), icon.getMinV(), icon.getMinU(),
					icon.getMaxV(), icon.getIconWidth(), icon.getIconHeight(), (float) (height / width));
			GL11.glTranslated(0, 0, .0001);
		}
	}

	// Forge's ENTITY interface has no bounds API. Capture transformed polygons once, including
	// the renderer's item-frame offsets. Unsupported render paths fall back to the item sprite.
	private Bounds measure(IItemRenderer renderer, ItemStack stack) {
		if(GL11.glGetInteger(GL11.GL_RENDER_MODE) != GL11.GL_RENDER) return new Bounds();
		if(feedback == null) feedback = BufferUtils.createFloatBuffer(262144);
		feedback.clear();
		GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
		GL11.glViewport(0, 0, 1024, 1024);
		GL11.glDepthRange(0, 1);
		GL11.glMatrixMode(GL11.GL_PROJECTION);
		GL11.glPushMatrix();
		GL11.glLoadIdentity();
		GL11.glOrtho(-8, 8, -8, 8, -8, 8);
		GL11.glMatrixMode(GL11.GL_MODELVIEW);
		GL11.glPushMatrix();
		GL11.glLoadIdentity();
		GL11.glDisable(GL11.GL_CULL_FACE);
		GL11.glFeedbackBuffer(GL11.GL_3D, feedback);
		GL11.glRenderMode(GL11.GL_FEEDBACK);
		int count;
		try {
			renderer.renderItem(ItemRenderType.ENTITY, stack, blocks, sample);
		} finally {
			count = GL11.glRenderMode(GL11.GL_RENDER);
			GL11.glMatrixMode(GL11.GL_MODELVIEW);
			GL11.glPopMatrix();
			GL11.glMatrixMode(GL11.GL_PROJECTION);
			GL11.glPopMatrix();
			GL11.glPopAttrib();
		}
		Bounds bounds = new Bounds();
		for(int i = 0; i < count;) {
			if((int) feedback.get(i++) != GL11.GL_POLYGON_TOKEN || i >= count) return new Bounds();
			int vertices = (int) feedback.get(i++);
			if(vertices < 1 || vertices > (count - i) / 3) return new Bounds();
			for(int j = 0; j < vertices; j++) {
				bounds.add(0, feedback.get(i++) / 64D - 8);
				bounds.add(1, feedback.get(i++) / 64D - 8);
				bounds.add(2, 8 - feedback.get(i++) * 16D);
			}
		}
		return bounds;
	}

	private static final class Bounds {
		final double[] min = {8, 8, 8}, max = {-8, -8, -8};
		void add(int axis, double v) {
			min[axis] = Math.min(min[axis], v);
			max[axis] = Math.max(max[axis], v);
		}
		double length(int axis) { return max[axis] - min[axis]; }
		boolean valid() {
			for(int i = 0; i < 3; i++) if(!(length(i) > 0 && min[i] > -8 && max[i] < 8)) return false;
			return true;
		}
		double fit() {
			int thin = length(0) < length(1) ? 0 : 1;
			if(length(2) < length(thin)) thin = 2;
			int x = thin == 0 ? 1 : 0, z = thin == 2 ? 1 : 2;
			double scale = Math.min(1.16 / length(thin), Math.min(28 / Math.max(length(x), length(z)),
					10 / Math.min(length(x), length(z))));
			double height = length(thin) * scale;
			GL11.glTranslated(0, height / 2, 0);
			if(length(z) > length(x)) GL11.glRotated(90, 0, 1, 0);
			if(thin == 2) GL11.glRotated(-90, 1, 0, 0);
			if(thin == 0) GL11.glRotated(90, 0, 0, 1);
			GL11.glScaled(scale, scale, scale);
			GL11.glTranslated(-(max[0] + min[0]) / 2, -(max[1] + min[1]) / 2, -(max[2] + min[2]) / 2);
			return height;
		}
	}
}
