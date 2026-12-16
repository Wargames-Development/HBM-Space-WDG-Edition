package com.hbm.entity.logic;

import com.hbm.handler.radiation.RadiationSources;
import java.util.List;
import java.util.UUID;

import api.hbm.wgc.Integrations;
import com.hbm.interfaces.IExplosionRay;
import org.apache.logging.log4j.Level;

import com.hbm.config.BombConfig;
import com.hbm.config.GeneralConfig;
import com.hbm.entity.effect.EntityFalloutRain;
import com.hbm.explosion.ExplosionNukeGeneric;
import com.hbm.explosion.ExplosionNukeRayBatched;
import com.hbm.main.MainRegistry;
import com.hbm.saveddata.satellites.SatelliteDetector;
import com.hbm.saveddata.satellites.SatelliteDetector.BurstIntensity;
import com.hbm.util.ContaminationUtil;
import com.hbm.util.ContaminationUtil.ContaminationType;
import com.hbm.util.ContaminationUtil.HazardType;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

public class EntityNukeExplosionMK5 extends EntityExplosionChunkloading {

	//Strength of the blast
	public int strength;
	//How many rays are calculated per tick
	public int speed;
	public int length;
	private long explosionStart;
	public boolean fallout = true;
	public boolean salted = false;

	public UUID ownedParty;

	private int falloutAdd = 0;
	private int bunkerBusterPulseTicks;

	private IExplosionRay explosion;

	public EntityNukeExplosionMK5(World p_i1582_1_) {
		super(p_i1582_1_);
	}

	public EntityNukeExplosionMK5(World world, int strength, int speed, int length) {
		super(world);
		this.strength = strength;
		this.speed = speed;
		this.length = length;
	}

	@Override
	public void onUpdate() {

		if (strength == 0) {
			this.clearChunkLoader();
			this.setDead();
			return;
		}

		if (!worldObj.isRemote && bunkerBusterPulseTicks == 0) loadChunk((int) Math.floor(posX / 16D), (int) Math.floor(posZ / 16D));

		for (Object player : this.worldObj.playerEntities) {
			((EntityPlayer) player).triggerAchievement(MainRegistry.achManhattan);
		}

		if (bunkerBusterPulseTicks > 0) {
			if (!worldObj.isRemote) {
				ExplosionNukeGeneric.dealDamage(ownedParty, worldObj, posX, posY, posZ, length * 2, 250F, this);
				if (--bunkerBusterPulseTicks == 0) setDead();
			}
			return;
		}

		if (!worldObj.isRemote && fallout && explosion != null && this.ticksExisted < 10 && strength >= 75) {
			radiate(2_500_000F / (this.ticksExisted * 5 + 1), this.length * 2);
		}

		ExplosionNukeGeneric.dealDamage(ownedParty, this.worldObj, this.posX, this.posY, this.posZ, this.length * 2, 250F, this);

		if (explosion == null) {
			explosionStart = System.currentTimeMillis();
			//if(BombConfig.explosionAlgorithm == 1 || BombConfig.explosionAlgorithm == 2) {
			//	explosion = new ExplosionNukeRayParallelized(worldObj, posX, posY, posZ, strength, speed, length);
			//} else {
			explosion = new ExplosionNukeRayBatched(worldObj, (int)Math.floor(posX), (int)Math.floor(posY), (int)Math.floor(posZ), strength, speed, length, ownedParty);
			//}
			
			SatelliteDetector.reportEvent(worldObj, SatelliteDetector.DURATION_HIGH, BurstIntensity.HIGH, posX, posZ);
		}

		if (!explosion.isComplete()) {
			explosion.cacheChunksTick(BombConfig.mk5);
			explosion.destructionTick(BombConfig.mk5);
		} else {
			if (GeneralConfig.enableExtendedLogging && explosionStart != 0)
				MainRegistry.logger.log(Level.INFO, "[NUKE] Explosion complete. Time elapsed: {}ms", (System.currentTimeMillis() - explosionStart));
			if (fallout) {
				EntityFalloutRain fallout = new EntityFalloutRain(this.worldObj);
				fallout.posX = this.posX;
				fallout.posY = this.posY;
				fallout.posZ = this.posZ;
				fallout.owner = RadiationSources.party(worldObj, ownedParty);
				fallout.setScale((int) (this.length * 2.5 + falloutAdd) * BombConfig.falloutRange / 100);
				this.worldObj.spawnEntityInWorld(fallout);
			}
			this.clearChunkLoader();
			this.setDead();
		}
	}

	private void radiate(float rads, double range) {

		List<EntityLivingBase> entities = worldObj.getEntitiesWithinAABB(EntityLivingBase.class, AxisAlignedBB.getBoundingBox(posX, posY, posZ, posX, posY, posZ).expand(range, range, range));

		for (EntityLivingBase e : entities) {

			Vec3 vec = Vec3.createVectorHelper(e.posX - posX, (e.posY + e.getEyeHeight()) - posY, e.posZ - posZ);
			double len = vec.lengthVector();
			vec = vec.normalize();

			float res = 0;

			for (int i = 1; i < len; i++) {

				int ix = (int) Math.floor(posX + vec.xCoord * i);
				int iy = (int) Math.floor(posY + vec.yCoord * i);
				int iz = (int) Math.floor(posZ + vec.zCoord * i);

				res += worldObj.getBlock(ix, iy, iz).getExplosionResistance(null);
			}

			if (res < 1)
				res = 1;

			float eRads = rads;
			eRads /= (float) res;
			eRads /= (float) (len * len);
			if (e instanceof EntityPlayer) {
				if (!Integrations.canHarmPlayerWGC(ownedParty, e.getUniqueID(), worldObj)) {
					continue;
				}
			}
			if(RadiationSources.canExpose(ownedParty, e)) ContaminationUtil.contaminate(e, HazardType.RADIATION, ContaminationType.RAD_BYPASS, eRads);
		}
	}

	@Override
	public void setDead() {
		if (explosion != null)
			explosion.cancel();
		super.setDead();
	}

	@Override
	protected void readEntityFromNBT(NBTTagCompound nbt) {
		this.ticksExisted = nbt.getInteger("ticksExisted");
		if(nbt.hasKey("ownerMost")&&nbt.hasKey("ownerLeast"))
		{
		this.ownedParty = new UUID(
			nbt.getLong("ownerMost"),
			nbt.getLong("ownerLeast")
		);
		}
	}

	@Override
	protected void writeEntityToNBT(NBTTagCompound nbt) {
		nbt.setInteger("ticksExisted", this.ticksExisted);
		if (ownedParty != null) {
			nbt.setLong("ownerMost", ownedParty.getMostSignificantBits());
			nbt.setLong("ownerLeast", ownedParty.getLeastSignificantBits());
		}
	}


	public static EntityNukeExplosionMK5 statFac(World world, int r, double x, double y, double z, UUID party) {
		return statFac(world, r, x, y, z, party, true);
	}

	private static EntityNukeExplosionMK5 statFac(World world, int r, double x, double y, double z, UUID party,
			boolean loadCenterChunk) {

		if(GeneralConfig.enableExtendedLogging && !world.isRemote)
			MainRegistry.logger.log(Level.INFO, "[NUKE] Initialized explosion at {} / {} / {} with strength {}!", x, y, z, r);

		if(r == 0)
			r = 25;

		r *= 2;

		EntityNukeExplosionMK5 mk5 = new EntityNukeExplosionMK5(world);
		mk5.strength = (int)(r);
		mk5.speed = (int)Math.ceil(100000 / mk5.strength);
		mk5.setPosition(x, y, z);
		mk5.length = mk5.strength / 2;
		mk5.ownedParty = RadiationSources.party(mk5.worldObj, party);
        com.hbm.lib.CombatDamageSource.capture(mk5, party);
		if (loadCenterChunk) mk5.loadChunk((int) Math.floor(x / 16D), (int) Math.floor(z / 16D));
		return mk5;
	}

	public static EntityNukeExplosionMK5 statFacNoRad(World world, int r, double x, double y, double z, UUID party) {

		EntityNukeExplosionMK5 mk5 = statFac(world, r, x, y ,z, party);
		mk5.fallout = false;
		return mk5;
	}

	public static EntityNukeExplosionMK5 bunkerBusterPulse(World world, int r, double x, double y, double z, UUID party) {
		EntityNukeExplosionMK5 mk5 = statFac(world, r, x, y, z, party, false);
		mk5.fallout = false;
		// The former 45-strength crater took six ray batches and a completion tick at minimum.
		mk5.bunkerBusterPulseTicks = 7;
		if (!world.isRemote) SatelliteDetector.reportEvent(world, SatelliteDetector.DURATION_HIGH, BurstIntensity.HIGH, x, z);
		return mk5;
	}

	public static EntityNukeExplosionMK5 statFacSalted(World world, int r, double x, double y, double z, UUID party) {

		EntityNukeExplosionMK5 mk5 = statFac(world, r, x, y ,z, party);
		mk5.salted = true;
		return mk5;
	}

	public EntityNukeExplosionMK5 moreFallout(int fallout) {
		falloutAdd = fallout;
		return this;
	}
}
