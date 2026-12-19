package com.hbm.blocks.bomb;

import java.lang.reflect.Method;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.apache.logging.log4j.LogManager;

import api.hbm.wgc.Integrations;
import com.hbm.blocks.ModBlocks;
import com.hbm.config.ServerConfig;
import com.hbm.explosion.vanillant.ExplosionVNT;
import com.hbm.explosion.vanillant.standard.EntityProcessorCrossSmooth;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.EntityDamageSourceIndirect;
import net.minecraft.world.World;

/** Optional, server-side MCHELI bridge. Only the vehicle mod interprets its oriented armor boxes. */
public final class MineVehicleCompat {
	private static final Class<?> VEHICLE;
	private static final Method CONTACT;
	private static final float PLOW = -1F;
	private static boolean warnedContact;

	static {
		Class<?> vehicle = null;
		Method contact = null;
		try {
			vehicle = Class.forName("mcheli.aircraft.MCH_EntityAircraft", false, MineVehicleCompat.class.getClassLoader());
			contact = Class.forName("mcheli.MCH_HBMUtil").getMethod("landmineContact", Entity.class, AxisAlignedBB.class, boolean.class);
		} catch(ClassNotFoundException absent) {
			// NTM also runs on its own.
		} catch(NoSuchMethodException olderVersion) {
			LogManager.getLogger("HBM").warn("Update MCHELI for mine armor and plow support");
		}
		VEHICLE = vehicle;
		CONTACT = contact;
	}

	private MineVehicleCompat() {}

	private static boolean isVehicle(Entity e) {
		return VEHICLE != null && VEHICLE.isInstance(e);
	}

	public static boolean isVehicleOrPart(Entity e) {
		if(e == null || VEHICLE == null) return false;
		String name = e.getClass().getName();
		return isVehicle(e) || name.equals("mcheli.aircraft.MCH_EntityHitBox")
				|| name.equals("mcheli.aircraft.MCH_EntitySeat") || name.equals("mcheli.tank.MCH_EntityWheel");
	}

	private static AxisAlignedBB zone(Landmine mine, int x, int y, int z) {
		// Include the water block above a submerged mine so a hull floating on its surface can trigger it.
		if(mine == ModBlocks.mine_naval) return AxisAlignedBB.getBoundingBox(x - mine.range, y - mine.height,
				z - mine.range, x + 1 + mine.range, y + 1 + mine.height, z + 1 + mine.range);
		return AxisAlignedBB.getBoundingBox(x + 0.25, y, z + 0.25, x + 0.75, y + 1, z + 0.75);
	}

	private static List<Entity> nearby(World world, AxisAlignedBB zone) {
		// The M1150 blade extends over eight blocks from the entity, sometimes across a chunk boundary.
		return world.getEntitiesWithinAABB(VEHICLE, zone.expand(10, 0, 10));
	}

	private static float contact(Entity vehicle, AxisAlignedBB zone, boolean land) {
		if(vehicle.isDead) return Float.NaN;
		if(CONTACT == null) return vehicle.boundingBox.intersectsWith(zone) ? 1F : Float.NaN;
		try {
			return (Float) CONTACT.invoke(null, vehicle, zone, land);
		} catch(ReflectiveOperationException e) {
			if(!warnedContact) {
				LogManager.getLogger("HBM").warn("MCHELI mine contact unavailable, ignoring unresolved hits", e);
				warnedContact = true;
			}
			return Float.NaN;
		}
	}

	/** Resolve the plow before occupants can trigger the living-entity fuse. */
	public static boolean checkTrigger(World world, Landmine mine, int x, int y, int z) {
		if(VEHICLE == null) return false;
		AxisAlignedBB area = zone(mine, x, y, z);
		boolean trigger = false;
		for(Entity vehicle : nearby(world, area)) {
			float factor = contact(vehicle, area, mine != ModBlocks.mine_naval);
			if(Float.isNaN(factor)) continue;
			if(factor == PLOW) {
				Entity driver = vehicle.riddenByEntity;
				UUID operator = driver instanceof EntityPlayer ? driver.getUniqueID() : null;
				if(Integrations.canExplodeBlockWGC(operator, world, x, z)) {
					world.setBlockToAir(x, y, z);
					return true;
				}
				continue;
			}
			if(mine != ModBlocks.mine_ap) trigger = true;
		}
		if(trigger) mine.explode(world, x, y, z);
		return trigger;
	}

	/** Keep normal NTM splash for living entities and replace only direct vehicle contacts. */
	static final class Processor extends EntityProcessorCrossSmooth {
		private final Landmine mine;

		Processor(Landmine mine, double nodeDist, float damage) {
			super(nodeDist, damage);
			this.mine = mine;
		}

		@Override
		protected void onDetonate(ExplosionVNT blast, List<Entity> targets, float radius) {
			if(VEHICLE == null) {
				super.onDetonate(blast, targets, radius);
				return;
			}
			boolean ap = mine == ModBlocks.mine_ap;
			boolean naval = mine == ModBlocks.mine_naval;
			Map<Entity, Float> contacts = new IdentityHashMap<>();
			if(!ap && CONTACT != null) {
				AxisAlignedBB area = zone(mine, (int)Math.floor(blast.posX), (int)Math.floor(blast.posY), (int)Math.floor(blast.posZ));
				for(Entity vehicle : nearby(blast.world, area)) {
					float factor = contact(vehicle, area, !naval);
					if(Float.isNaN(factor)) continue;
					contacts.put(vehicle, factor);
					if(!targets.contains(vehicle)) targets.add(vehicle);
				}
			}
			super.onDetonate(blast, targets, radius);
			UUID owner = blast.getOwnerParty();
			float base = naval ? ServerConfig.MINE_NAVAL_VEHICLE_DAMAGE.get() : ServerConfig.MINE_HE_VEHICLE_DAMAGE.get();
			for(Map.Entry<Entity, Float> entry : contacts.entrySet()) {
				Entity vehicle = entry.getKey();
				float damage = base * entry.getValue();
				if(!targets.contains(vehicle) || damage <= 0 || !Float.isFinite(damage) || !allowed(owner, vehicle)) continue;
				EntityPlayer player = owner == null ? null : blast.world.func_152378_a(owner);
				vehicle.attackEntityFrom(new EntityDamageSourceIndirect("explosion.ntmMine", null, player).setExplosion(), damage);
			}
			// An auxiliary seat/hitbox or the generic explosion pass must never hit the same hull again.
			targets.removeIf(e -> isVehicleOrPart(e) && (ap || !isVehicle(e) || contacts.containsKey(e) || !allowed(owner, e)));
		}

		private static boolean allowed(UUID owner, Entity vehicle) {
			if(!Integrations.canExplodeBlockWGC(owner, vehicle.worldObj, vehicle.posX, vehicle.posZ)) return false;
			Entity driver = vehicle.riddenByEntity;
			return !(driver instanceof EntityPlayer) || Integrations.canHarmPlayerWGC(owner, driver.getUniqueID(), vehicle.worldObj);
		}
	}
}
