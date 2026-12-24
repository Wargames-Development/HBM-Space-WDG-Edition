package com.hbm.items.armor;

import java.util.List;

import com.hbm.dim.CelestialBody;
import com.hbm.extprop.HbmPlayerProps;
import com.hbm.handler.threading.PacketThreading;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.packet.toclient.AuxParticlePacketNT;
import com.hbm.util.AstronomyUtil;
import com.hbm.util.ArmorUtil;

import cpw.mods.fml.common.network.NetworkRegistry.TargetPoint;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

public class JetpackBreak extends JetpackFueledBase {

	public static int maxFuel = 1200;

	public JetpackBreak(FluidType fuel, int maxFuel) {
		super(fuel, maxFuel);
	}

	@Override
	public String getArmorTexture(ItemStack stack, Entity entity, int slot, String type) {
		return "hbm:textures/models/JetPackBlue.png";
	}

	@Override
	protected void tickJetpack(World world, EntityPlayer player, ItemStack stack) {
		if(getFuel(stack) <= 0) return;

		Flight mode = fly(player, CelestialBody.getGravity(player), 1F, false);
		if(mode != Flight.OFF) useUpFuel(player, stack, mode == Flight.THRUST ? 5 : 10);
	}

	enum Flight { OFF, THRUST, HOVER }

	/** The standalone pack and the NASA suit share controls and movement. */
	static Flight fly(EntityPlayer player, float gravity, float power, boolean airExhaust) {
		HbmPlayerProps props = HbmPlayerProps.getData(player);
		if(!props.enableBackpack || power <= 0) return Flight.OFF;

		boolean active = props.isJetpackActive();
		boolean thrust = active && !player.isSneaking();
		boolean hover = !player.onGround && gravity > 0 && (active || !player.isSneaking());
		World world = player.worldObj;

		if(!world.isRemote && (hover || (airExhaust ? thrust : active))) {
			NBTTagCompound data = new NBTTagCompound();
			data.setString("type", airExhaust ? "jetpack_nasa" : "jetpack");
			if(airExhaust && gravity == 0) data.setInteger("mode", 1);
			data.setInteger("player", player.getEntityId());
			PacketThreading.createAllAroundThreadedPacket(new AuxParticlePacketNT(data, player.posX, player.posY, player.posZ), new TargetPoint(world.provider.dimensionId, player.posX, player.posY, player.posZ, 100));
		}

		if(!thrust && !hover) return Flight.OFF;

		// Reduce the lift left over after gravity, so a low-power pack can still hover.
		double lift = 0.1D * Math.max(gravity / AstronomyUtil.STANDARD_GRAVITY, 1) * power + gravity / 20D * (1 - power);
		if(thrust) {
			if(gravity == 0) {
				Vec3 look = player.getLookVec();
				player.motionX += look.xCoord * 0.05;
				player.motionY += look.yCoord * 0.05;
				player.motionZ += look.zCoord * 0.05;
			} else if(player.motionY < 0.4D * power) {
				player.motionY += lift;
			}
		} else {
			if(player.motionY < -10 * lift)
				player.motionY += 2 * lift;
			else if(player.motionY < -lift)
				player.motionY += lift;
			else if(player.motionY < 0)
				player.motionY = 0;

			player.motionX *= 1 + 0.025D * power;
			player.motionZ *= 1 + 0.025D * power;
		}

		player.fallDistance = 0;
		world.playSoundEffect(player.posX, player.posY, player.posZ, "hbm:weapon.flamethrowerShoot", 0.25F, 1.5F);
		ArmorUtil.resetFlightTime(player);
		return thrust ? Flight.THRUST : Flight.HOVER;
	}

	@SideOnly(Side.CLIENT)
	public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean ext) {

		list.add("Regular jetpack that will automatically hover mid-air.");
		list.add("Sneaking will stop hover mode.");
		list.add("Hover mode will consume less fuel and increase air-mobility.");

		super.addInformation(stack, player, list, ext);
	}
}
