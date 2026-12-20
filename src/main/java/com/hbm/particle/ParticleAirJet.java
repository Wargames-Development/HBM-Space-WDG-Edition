package com.hbm.particle;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.EntitySmokeFX;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.Vec3;

/** A short puff of air that dissipates before it can leave a smoke trail. */
public class ParticleAirJet extends EntitySmokeFX {

	private static final float OPACITY = 0.45F;

	public static void emit(EntityPlayer player, boolean zeroGravity) {
		Vec3 thrust = zeroGravity ? player.getLookVec() : Vec3.createVectorHelper(0, 1, 0);
		for(int side = -1; side <= 1; side += 2) {
			Vec3 offset = Vec3.createVectorHelper(side * 0.21, 0.72 - player.yOffset, -0.44);
			offset.rotateAroundY((float) -Math.toRadians(player.renderYawOffset));
			Minecraft.getMinecraft().effectRenderer.addEffect(new ParticleAirJet(player, offset, thrust));
		}
	}

	private ParticleAirJet(EntityPlayer player, Vec3 offset, Vec3 thrust) {
		// Start one movement step back so the first particle update lines up with the pack.
		super(player.worldObj, player.posX + offset.xCoord - player.motionX,
				player.posY + offset.yCoord - player.motionY, player.posZ + offset.zCoord - player.motionZ,
				player.motionX - thrust.xCoord * 0.1, player.motionY - thrust.yCoord * 0.1,
				player.motionZ - thrust.zCoord * 0.1, 0.55F);
		particleMaxAge = 5;
		setRBGColorF(1F, 1F, 1F);
		setAlphaF(OPACITY);
	}

	@Override
	public void onUpdate() {
		super.onUpdate();
		setAlphaF(OPACITY * Math.max(0F, 1F - (float) particleAge / particleMaxAge));
	}
}
