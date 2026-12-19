package com.hbm.entity.missile;

import api.hbm.wgc.Integrations;
import com.hbm.entity.missile.EntityRideableRocket.EntityRideableRocketDummy;
import com.hbm.handler.RocketStruct;
import com.hbm.items.ISatChip;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.MathHelper;
import net.minecraft.world.ChunkCoordIntPair;

import java.util.UUID;

/** Server-side launch ownership. The satellite's editable display name is never an identity. */
public final class SatelliteProtection {
	private SatelliteProtection() {}

	public static void bindLauncher(EntityRocketBase rocket, TileEntity launcher) {
		if(rocket.worldObj.isRemote) return;
		ChunkCoordIntPair chunk = new ChunkCoordIntPair(launcher.xCoord >> 4, launcher.zCoord >> 4);
		bind(rocket, Integrations.getChunkOwnerWGC(rocket.worldObj, chunk));
	}

	static void bind(Entity rocket, UUID faction) {
		if(faction == null) return;
		// Forge persists this data with the entity, independent of subsequent claim or membership changes.
		NBTTagCompound tag = rocket.getEntityData();
		tag.setLong("satFactionMost", faction.getMostSignificantBits());
		tag.setLong("satFactionLeast", faction.getLeastSignificantBits());
	}

	public static UUID factionOf(Entity rocket) {
		NBTTagCompound tag = rocket.getEntityData();
		if(!tag.hasKey("satFactionMost", 4) || !tag.hasKey("satFactionLeast", 4)) return null;
		return new UUID(tag.getLong("satFactionMost"), tag.getLong("satFactionLeast"));
	}

	public static boolean canTarget(UUID party, Entity target) {
		if(target instanceof EntityRideableRocketDummy) {
			target = ((EntityRideableRocketDummy) target).parent;
			if(target == null) return false;
		}
		if(target instanceof EntityRocketBase) {
			if(target instanceof EntityRocketSoyuz && ((EntityRocketSoyuz) target).mode != 0) return true;
			EntityRocketBase rocket = (EntityRocketBase) target;
			if(rocket.payload.length == 0 || rocket.payload[0] == null || !(rocket.payload[0].getItem() instanceof ISatChip)) return true;
		} else if(target instanceof EntityRideableRocket) {
			RocketStruct rocket = ((EntityRideableRocket) target).getRocket();
			if(rocket.capsule == null) return false;
			if(!(rocket.capsule.part instanceof ISatChip)) return true;
		} else {
			return true;
		}
		if(!Integrations.isWGCoreActive()) return true;
		return Integrations.canAttackSatellite(target.worldObj, party, factionOf(target))
				&& Integrations.canTargetBlockWGC(party, target.worldObj, MathHelper.floor_double(target.posX),
						MathHelper.floor_double(target.posY), MathHelper.floor_double(target.posZ));
	}
}
