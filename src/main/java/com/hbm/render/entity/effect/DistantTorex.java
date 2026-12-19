package com.hbm.render.entity.effect;

import java.util.LinkedHashMap;
import java.util.Map;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;

import com.hbm.entity.effect.EntityNukeTorex;
import com.hbm.lib.RefStrings;
import com.hbm.render.shader.Shader;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;

@SideOnly(Side.CLIENT)
public final class DistantTorex {
	private static final int FULL_DETAIL_RANGE = 384;
	private static final Map<Integer, TorexLod> clouds = new LinkedHashMap<>();
	private static World world;
	private static Shader shader;

	private static void updateWorld(World current) {
		if(world != current) {
			clouds.clear();
			world = current;
		}
	}

	public static synchronized void receive(World current, NBTTagCompound data, double x, double y, double z) {
		if(current.provider.dimensionId != data.getInteger("dimension")) return;
		float scale = data.getFloat("scale");
		int age = data.getInteger("age");
		int range = data.getInteger("range");
		if(!Double.isFinite(x + y + z) || !(scale >= 0.5F && scale <= 5F) ||
				age < 0 || age >= 900 * scale || range <= 0 || range > 16384) return;

		updateWorld(current);
		int id = data.getInteger("id");
		TorexLod cloud = clouds.get(id);
		if(cloud != null) {
			cloud.age = Math.max(cloud.age, age);
			return;
		}
		if(clouds.size() >= 32) clouds.remove(clouds.keySet().iterator().next());
		clouds.put(id, new TorexLod(x, y, z, scale, data.getInteger("variant"), data.getBoolean("vacuum"), range, age));
	}

	public static synchronized void tick(World current, boolean paused) {
		updateWorld(current);
		if(!paused) clouds.values().removeIf(cloud -> ++cloud.age >= cloud.lifetime);
	}

	// The original simulation needs its entire history. Never start it halfway through
	// the blast or replay local sound/flash when the client first loads a distant chunk.
	public static synchronized boolean useLodOnly(EntityNukeTorex entity) {
		TorexLod cloud = clouds.get(entity.getEntityId());
		if(world != entity.worldObj || cloud == null) return false;
		Entity view = Minecraft.getMinecraft().renderViewEntity;
		return cloud.age > 10 || (view != null && cloud.range >= 1000 &&
				entity.getDistanceSqToEntity(view) > FULL_DETAIL_RANGE * FULL_DETAIL_RANGE);
	}

	// Only suppress the fallback if a nearby entity actually reached its renderer this frame.
	static synchronized boolean drawNative(EntityNukeTorex entity, double x, double y, double z) {
		if(entity.distantOnly || (entity.ticksExisted == 0 && useLodOnly(entity))) return false;
		TorexLod cloud = clouds.get(entity.getEntityId());
		if(world != entity.worldObj || cloud == null) return true;
		double limit = Math.min(FULL_DETAIL_RANGE, Minecraft.getMinecraft().gameSettings.renderDistanceChunks * 16);
		double distance = Math.sqrt(x*x + y*y + z*z);
		if(distance > limit && distance < cloud.range - 64) return false;
		cloud.drawn = true;
		return true;
	}

	public static synchronized void render(float partial) {
		Minecraft mc = Minecraft.getMinecraft();
		Entity view = mc.renderViewEntity;
		if(world != mc.theWorld || view == null || clouds.isEmpty() || TorexDepth.shadowPass()) return;
		double x = view.lastTickPosX + (view.posX - view.lastTickPosX) * partial;
		double y = view.lastTickPosY + (view.posY - view.lastTickPosY) * partial;
		double z = view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * partial;
		boolean started = false;
		try {
			for(TorexLod cloud : clouds.values()) {
				if(cloud.drawn) {
					cloud.drawn = false;
					continue;
				}
				double dx = cloud.x - x, dy = cloud.y - y, dz = cloud.z - z;
				double distance = Math.sqrt(dx*dx + dy*dy + dz*dz);
				if(distance >= cloud.range) continue;
				if(!started) {
					if(shader == null) shader = new Shader(new ResourceLocation(RefStrings.MODID, "shaders/torex.vert"),
							new ResourceLocation(RefStrings.MODID, "shaders/torex.frag"));
					GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT |
							GL11.GL_TEXTURE_BIT | GL11.GL_CURRENT_BIT);
					started = true;
					RenderTorex.prepare();
					GL11.glDepthFunc(GL11.GL_LEQUAL);
					GL11.glDisable(GL11.GL_CULL_FACE);
					OpenGlHelper.setActiveTexture(GL13.GL_TEXTURE0);
					GL11.glEnable(GL11.GL_TEXTURE_2D);
					shader.use();
					TorexDepth.bind(shader);
				}
				draw(mc, cloud, dx, dy, dz, distance, partial);
			}
		} finally {
			if(started) {
				shader.stop();
				GL11.glPopAttrib();
			}
		}
	}

	private static void draw(Minecraft mc, TorexLod cloud, double x, double y, double z, double distance, float partial) {
		Tessellator tess = Tessellator.instance;
		GL11.glPushMatrix();
		try {
			if(!shader.isLoaded()) {
				// Fixed-function fallback keeps angular size even beyond the vanilla far plane.
				double ratio = Math.min(1, 12.0 * mc.gameSettings.renderDistanceChunks / Math.max(1, distance));
				GL11.glScaled(ratio, ratio, ratio);
			}
			GL11.glTranslated(x, y, z);
			OpenGlHelper.glBlendFunc(770, 771, 1, 0);
			mc.getTextureManager().bindTexture(RenderTorex.cloudlet);
			tess.startDrawingQuads();
			cloud.emit(distance, partial, (px, py, pz, size, r, g, b, a) -> {
				tess.setColorRGBA_F(r, g, b, a);
				RenderTorex.billboard(tess, px, py, pz, size);
			});
			tess.draw();
			double t = cloud.age + partial;
			if(t < 100) {
				mc.getTextureManager().bindTexture(RenderTorex.flash);
				GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
				tess.startDrawingQuads();
				tess.setColorRGBA_F(1, 1, 1, (float) (1 - t / 100) * cloud.opacity(distance, partial));
				RenderTorex.billboard(tess, 0, cloud.vacuum ? 0 : cloud.height(t), 0, (25 + t * 0.4) * cloud.scale);
				tess.draw();
			}
		} finally {
			GL11.glPopMatrix();
		}
	}
}
