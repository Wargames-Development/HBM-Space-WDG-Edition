package com.hbm.render.entity.effect;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Random;

import org.lwjgl.opengl.GL11;

import com.hbm.entity.effect.EntityNukeTorex;
import com.hbm.entity.effect.EntityNukeTorex.Cloudlet;
import com.hbm.lib.RefStrings;
import com.hbm.main.MainRegistry;
import com.hbm.main.ModEventHandlerClient;

import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Vec3;

public class RenderTorex extends Render {

	static final ResourceLocation cloudlet = new ResourceLocation(RefStrings.MODID + ":textures/particle/particle_base.png");
	static final ResourceLocation flash = new ResourceLocation(RefStrings.MODID + ":textures/particle/flare.png");

	@Override
	public void doRender(Entity entity, double x, double y, double z, float f0, float interp) {

		EntityNukeTorex cloud = (EntityNukeTorex) entity;
		if(TorexDepth.shadowPass()) return;
		boolean nativeCloud = DistantTorex.drawNative(cloud, x, y, z);
		if(!cloud.distantOnly && cloud.ticksExisted > 0) updateLocalEffects(cloud);
		if(!nativeCloud) return;

		GL11.glPushMatrix();
		GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_TEXTURE_BIT | GL11.GL_CURRENT_BIT);
		try {
			GL11.glTranslated(x, y, z);
			prepare();
			cloudletWrapper(cloud, interp);
			if(cloud.ticksExisted < 101) flashWrapper(cloud, interp);
		} finally {
			GL11.glPopAttrib();
			GL11.glPopMatrix();
		}

	}

	private void updateLocalEffects(EntityNukeTorex cloud) {
		if(cloud.ticksExisted < 10 && System.currentTimeMillis() - ModEventHandlerClient.flashTimestamp > 1_000) ModEventHandlerClient.flashTimestamp = System.currentTimeMillis();
		if(cloud.didPlaySound && !cloud.didShake && System.currentTimeMillis() - ModEventHandlerClient.shakeTimestamp > 1_000) {
			ModEventHandlerClient.shakeTimestamp = System.currentTimeMillis();
			cloud.didShake = true;
			EntityPlayer player = MainRegistry.proxy.me();
			player.hurtTime = 15;
			player.maxHurtTime = 15;
			player.attackedAtYaw = 0F;
		}
	}

	static void prepare() {
		GL11.glDisable(GL11.GL_FOG);
		GL11.glDisable(GL11.GL_LIGHTING);
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glEnable(GL11.GL_DEPTH_TEST);
		GL11.glDepthMask(false);
		GL11.glAlphaFunc(GL11.GL_GREATER, 0);
		GL11.glDisable(GL11.GL_ALPHA_TEST);
		OpenGlHelper.glBlendFunc(770, 771, 1, 0);
	}

	private final Comparator<Cloudlet> cloudSorter = Comparator.comparingDouble((Cloudlet p) ->
			MainRegistry.proxy.me().getDistanceSq(p.posX, p.posY, p.posZ)).reversed();

	private void cloudletWrapper(EntityNukeTorex cloud, float interp) {
		bindTexture(cloudlet);

		Tessellator tess = Tessellator.instance;
		tess.startDrawingQuads();
		tess.setBrightness(0xF000F0);

		ArrayList<Cloudlet> cloudlets = new ArrayList<>(cloud.cloudlets);
		cloudlets.sort(cloudSorter);

		for(Cloudlet cloudlet : cloudlets) {
			Vec3 vec = cloudlet.getInterpPos(interp);
			double x = vec.xCoord - cloud.posX;
			double y = vec.yCoord - cloud.posY;
			double z = vec.zCoord - cloud.posZ;
			tessellateCloudlet(tess, x, y, z, cloudlet, interp);
		}

		tess.draw();
	}

	private void flashWrapper(EntityNukeTorex cloud, float interp) {

		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
		bindTexture(flash);

		Tessellator tess = Tessellator.instance;
		tess.startDrawingQuads();
		tess.setBrightness(0xF000F0);

		double age = Math.min(cloud.ticksExisted + interp, 100);
		float alpha = (float) ((100D - age) / 100F);

		Random rand = new Random(cloud.getEntityId());

		for(int i = 0; i < 3; i++) {
			float x = (float) (rand.nextGaussian() * 0.5F * cloud.rollerSize);
			float y = (float) (rand.nextGaussian() * 0.5F * cloud.rollerSize);
			float z = (float) (rand.nextGaussian() * 0.5F * cloud.rollerSize);
			tess.setColorRGBA_F(1F, 1F, 1F, alpha);
			billboard(tess, x, y + cloud.coreHeight, z, 25 * cloud.rollerSize);
		}

		tess.draw();
	}

	private void tessellateCloudlet(Tessellator tess, double posX, double posY, double posZ, Cloudlet cloud, float interp) {

		float alpha = cloud.getAlpha();
		float scale = cloud.getScale();

		float brightness = cloud.type == cloud.type.CONDENSATION ? 0.9F : 0.75F * cloud.colorMod;
		Vec3 color = cloud.getInterpColor(interp);
		tess.setColorRGBA_F((float)color.xCoord * brightness, (float)color.yCoord * brightness, (float)color.zCoord * brightness, alpha);

		billboard(tess, posX, posY, posZ, scale);
	}

	static void billboard(Tessellator tess, double posX, double posY, double posZ, double scale) {
		float f1 = ActiveRenderInfo.rotationX;
		float f2 = ActiveRenderInfo.rotationZ;
		float f3 = ActiveRenderInfo.rotationYZ;
		float f4 = ActiveRenderInfo.rotationXY;
		float f5 = ActiveRenderInfo.rotationXZ;

		tess.addVertexWithUV((double) (posX - f1 * scale - f3 * scale), (double) (posY - f5 * scale), (double) (posZ - f2 * scale - f4 * scale), 1, 1);
		tess.addVertexWithUV((double) (posX - f1 * scale + f3 * scale), (double) (posY + f5 * scale), (double) (posZ - f2 * scale + f4 * scale), 1, 0);
		tess.addVertexWithUV((double) (posX + f1 * scale + f3 * scale), (double) (posY + f5 * scale), (double) (posZ + f2 * scale + f4 * scale), 0, 0);
		tess.addVertexWithUV((double) (posX + f1 * scale - f3 * scale), (double) (posY - f5 * scale), (double) (posZ + f2 * scale - f4 * scale), 0, 1);

	}

	@Override
	protected ResourceLocation getEntityTexture(Entity p_110775_1_) {
		return null;
	}
}
