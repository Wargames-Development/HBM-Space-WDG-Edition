package com.hbm.entity.missile;

import java.util.ArrayList;
import java.util.List;

import com.google.common.collect.ImmutableSet;
import com.hbm.entity.logic.IChunkLoader;
import com.hbm.entity.projectile.EntityThrowableInterp;
import api.hbm.wgc.Integrations;
import com.hbm.explosion.ExplosionLarge;
import com.hbm.explosion.vanillant.ExplosionVNT;
import com.hbm.explosion.vanillant.standard.BlockAllocatorStandard;
import com.hbm.explosion.vanillant.standard.BlockProcessorStandard;
import com.hbm.explosion.vanillant.standard.EntityProcessorStandard;
import com.hbm.explosion.vanillant.standard.PlayerProcessorStandard;
import net.minecraft.entity.player.EntityPlayer;
import com.hbm.main.MainRegistry;
import com.hbm.tileentity.machine.TileEntityMachineRadarNT;

import api.hbm.entity.IRadarDetectable;
import api.hbm.entity.IRadarDetectableNT;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraftforge.common.ForgeChunkManager.Ticket;
import net.minecraftforge.common.ForgeChunkManager.Type;

public class EntityMissileAntiBallistic extends EntityThrowableInterp implements IChunkLoader, IRadarDetectable, IRadarDetectableNT {

	private Ticket loaderTicket;
	public Entity tracking;
	public double velocity;
	protected int activationTimer;

	public static double baseSpeed = 1.5D;

	public EntityMissileAntiBallistic(World world) {
		super(world);
		this.setSize(1.5F, 1.5F);
		this.motionY = baseSpeed;
	}

	@Override
	protected void entityInit() {
		super.entityInit();
		init(ForgeChunkManager.requestTicket(MainRegistry.instance, worldObj, Type.ENTITY));
	}

	@Override
	protected double motionMult() {
		return velocity;
	}

	@Override
	public boolean doesImpactEntities() {
		return false;
	}

	@Override
	public void onUpdate() {
		// Revalidate before movement, which can trigger onImpact in the superclass.
		if(!worldObj.isRemote && tracking != null && !canTrack(tracking)) {
			tracking = null;
			setDead();
			return;
		}
		super.onUpdate();

		if(!worldObj.isRemote) {

			if(velocity < 6) velocity += 0.1;

			if(activationTimer < 40) {
				activationTimer++;
				motionY = baseSpeed;
			} else {
				Entity prevTracking = this.tracking;

				if(this.tracking == null || this.tracking.isDead) this.targetMissile();

				if(prevTracking == null && this.tracking != null) {
					ExplosionLarge.spawnShock(worldObj, posX, posY, posZ, 24, 3F);
				}
				if(this.tracking != null && !this.tracking.isDead) {
					this.aimAtTarget();
				} else {
					if(this.ticksExisted > 600) this.setDead();
				}
			}

			loadNeighboringChunks((int) Math.floor(posX / 16), (int) Math.floor(posZ / 16));

			if(this.posY > 2000 && (this.tracking == null || this.tracking.isDead)) this.setDead();

		} else {

			Vec3 vec = Vec3.createVectorHelper(motionX, motionY, motionZ).normalize();
			NBTTagCompound data = new NBTTagCompound();
			data.setString("type", "ABMContrail");
			data.setDouble("posX", posX - vec.xCoord);
			data.setDouble("posY", posY - vec.yCoord);
			data.setDouble("posZ", posZ - vec.zCoord);
			MainRegistry.proxy.effectNT(data);
		}

		float f2 = MathHelper.sqrt_double(this.motionX * this.motionX + this.motionZ * this.motionZ);
		this.rotationYaw = (float) (Math.atan2(this.motionX, this.motionZ) * 180.0D / Math.PI);
		for(this.rotationPitch = (float) (Math.atan2(this.motionY, f2) * 180.0D / Math.PI) - 90; this.rotationPitch - this.prevRotationPitch < -180.0F; this.prevRotationPitch -= 360.0F);
		while(this.rotationPitch - this.prevRotationPitch >= 180.0F) this.prevRotationPitch += 360.0F;
		while(this.rotationYaw - this.prevRotationYaw < -180.0F) this.prevRotationYaw -= 360.0F;
		while(this.rotationYaw - this.prevRotationYaw >= 180.0F) this.prevRotationYaw += 360.0F;
	}

	public boolean canTrack(Entity target) {
		if(!SatelliteProtection.canTarget(getOwnerParty(), target)) return false;
		if(target instanceof EntityMissileBaseNT && !(target instanceof EntityRideableRocket)) return true;
		if(target instanceof EntityPlayer && !Integrations.canTargetPlayerWGC(getOwnerParty(), target.getUniqueID(), worldObj)) return false;
		return Integrations.canTargetBlockWGC(getOwnerParty(), worldObj, MathHelper.floor_double(target.posX),
				MathHelper.floor_double(target.posY), MathHelper.floor_double(target.posZ));
	}

	/** Detects and caches nearby EntityMissileBaseNT */
	protected void targetMissile() {

		Entity closest = null;
		double dist = 1_000;

		for(Entity e : TileEntityMachineRadarNT.matchingEntities) {
			if(e.dimension != this.dimension) continue;
			if(!(e instanceof EntityMissileBaseNT)) continue; //can only lock onto missiles
			if(e instanceof EntityMissileStealth) continue; //cannot lack onto missiles with stealth coating

			Vec3 vec = Vec3.createVectorHelper(e.posX - posX, e.posY - posY, e.posZ - posZ);

			if(vec.lengthVector() < dist && !e.isDead && canTrack(e)) {
				closest = e;
			}
		}

		this.tracking = closest;
	}

	/** Predictive targeting system */
	protected void aimAtTarget() {

		Vec3 delta = Vec3.createVectorHelper(tracking.posX - posX, tracking.posY - posY, tracking.posZ - posZ);
		double intercept = delta.lengthVector() / (this.baseSpeed * this.velocity);
		Vec3 predicted = Vec3.createVectorHelper(tracking.posX + (tracking.posX - tracking.lastTickPosX) * intercept, tracking.posY + (tracking.posY - tracking.lastTickPosY) * intercept, tracking.posZ + (tracking.posZ - tracking.lastTickPosZ) * intercept);
		Vec3 motion = Vec3.createVectorHelper(predicted.xCoord - posX, predicted.yCoord - posY, predicted.zCoord - posZ).normalize();

		if(delta.lengthVector() < 10 && activationTimer >= 40) {
			this.setDead();
			detonate(15F);

		}

		this.motionX = motion.xCoord * baseSpeed;
		this.motionY = motion.yCoord * baseSpeed;
		this.motionZ = motion.zCoord * baseSpeed;
	}

	private void detonate(float strength) {
		if(worldObj.isRemote) return;
		if(!Integrations.isWGCoreActive()) {
			ExplosionLarge.explodeUnchecked(worldObj, posX, posY, posZ, strength, true, false, false);
			return;
		}
		if(tracking != null && !canTrack(tracking)) return;
		if(!Integrations.canDetonateWGC(getOwnerParty(), worldObj, MathHelper.floor_double(posX),
				MathHelper.floor_double(posY), MathHelper.floor_double(posZ))) {
			// Automated missile defence can still intercept an incoming munition without an area blast.
			if(tracking instanceof EntityMissileBaseNT && !(tracking instanceof EntityRideableRocket) && !tracking.isDead) {
				double distance = getDistanceToEntity(tracking) / (2D * strength);
				if(distance < 1) {
					double density = worldObj.getBlockDensity(Vec3.createVectorHelper(posX, posY, posZ), tracking.boundingBox);
					double exposure = (1 - distance) * density;
					float damage = new EntityProcessorStandard().calculateDamage(distance, density, exposure, 2 * strength);
					tracking.attackEntityFrom(EntityProcessorStandard.setExplosionSource(null), damage);
				}
			}
			return;
		}
		ExplosionVNT blast = new ExplosionVNT(worldObj, posX, posY, posZ, strength, getOwnerParty(), this);
		blast.setBlockAllocator(new BlockAllocatorStandard());
		blast.setBlockProcessor(new BlockProcessorStandard());
		blast.setEntityProcessor(new EntityProcessorStandard());
		blast.setPlayerProcessor(new PlayerProcessorStandard());
		blast.explode();
		ExplosionLarge.spawnShock(worldObj, posX, posY, posZ, 24, 3F);
	}

	@Override
	protected void onImpact(MovingObjectPosition mop) {
		if(this.activationTimer >= 40) {
			this.setDead();
			detonate(20F);
		}
	}

	@Override
	public double getGravityVelocity() {
		return 0.0D;
	}

	@Override
	protected float getAirDrag() {
		return 1F;
	}

	@Override
	protected float getWaterDrag() {
		return 1F;
	}

	@Override
	public void readEntityFromNBT(NBTTagCompound nbt) {
		super.readEntityFromNBT(nbt);
		this.velocity = nbt.getDouble("veloc");
	}

	@Override
	public void writeEntityToNBT(NBTTagCompound nbt) {
		super.writeEntityToNBT(nbt);
		nbt.setDouble("veloc", this.velocity);
	}

	@Override
	public void init(Ticket ticket) {
		if(!worldObj.isRemote) {

			if(ticket != null) {

				if(loaderTicket == null) {

					loaderTicket = ticket;
					loaderTicket.bindEntity(this);
					loaderTicket.getModData();
				}

				ForgeChunkManager.forceChunk(loaderTicket, new ChunkCoordIntPair(chunkCoordX, chunkCoordZ));
			}
		}
	}

	List<ChunkCoordIntPair> loadedChunks = new ArrayList<ChunkCoordIntPair>();

	public void loadNeighboringChunks(int newChunkX, int newChunkZ) {
		if(!worldObj.isRemote && loaderTicket != null) {

			for(ChunkCoordIntPair chunk : ImmutableSet.copyOf(loaderTicket.getChunkList())) {
				ForgeChunkManager.unforceChunk(loaderTicket, chunk);
			}

			loadedChunks.clear();
			for(int i = -1; i <= 1; i++) for(int j = -1; j <= 1; j++) loadedChunks.add(new ChunkCoordIntPair(newChunkX + i, newChunkZ + j));

			for(ChunkCoordIntPair chunk : loadedChunks) {
				ForgeChunkManager.forceChunk(loaderTicket, chunk);
			}
		}
	}

	@Override
	public void setDead() {
		super.setDead();
		this.clearChunkLoader();
	}

	public void clearChunkLoader() {
		if(!worldObj.isRemote && loaderTicket != null) {
			ForgeChunkManager.releaseTicket(loaderTicket);
			this.loaderTicket = null;
		}
	}

	@Override
	@SideOnly(Side.CLIENT)
	public boolean isInRangeToRenderDist(double distance) {
		return true;
	}

	@Override
	public RadarTargetType getTargetType() {
		return RadarTargetType.MISSILE_AB;
	}

	@Override
	public String getUnlocalizedName() {
		return "radar.target.abm";
	}

	@Override
	public int getBlipLevel() {
		return IRadarDetectableNT.TIER_AB;
	}

	@Override
	public boolean canBeSeenBy(Object radar) {
		return true;
	}

	@Override
	public boolean paramsApplicable(RadarScanParams params) {
		return params.scanMissiles;
	}

	@Override
	public boolean suppliesRedstone(RadarScanParams params) {
		return false;
	}
}
