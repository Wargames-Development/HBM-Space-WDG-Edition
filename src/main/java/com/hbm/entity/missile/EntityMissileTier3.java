package com.hbm.entity.missile;

import api.hbm.wgc.Integrations;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.hbm.entity.logic.EntityNukeExplosionMK5;
import com.hbm.explosion.ExplosionChaos;
import com.hbm.explosion.BunkerBusterTerrain;
import com.hbm.explosion.ExplosionLarge;
import com.hbm.explosion.ExplosionNT;
import com.hbm.explosion.ExplosionNT.ExAttrib;
import com.hbm.items.ModItems;
import com.hbm.particle.helper.ExplosionCreator;

import api.hbm.entity.IRadarDetectableNT;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.ChunkPosition;
import net.minecraft.world.Explosion;
import net.minecraft.world.World;

public abstract class EntityMissileTier3 extends EntityMissileBaseNT {

	public EntityMissileTier3(World world) { super(world); }
	public EntityMissileTier3(World world, float x, float y, float z, int a, int b, UUID ownerParty) { super(world, x, y, z, a, b, ownerParty); }

	@Override
	public List<ItemStack> getDebris() {
		List<ItemStack> list = new ArrayList<ItemStack>();

		list.add(new ItemStack(ModItems.plate_steel, 16));
		list.add(new ItemStack(ModItems.plate_titanium, 10));
		list.add(new ItemStack(ModItems.thruster_large, 1));

		return list;
	}

	@Override
	public String getUnlocalizedName() {
		return "radar.target.tier3";
	}

	@Override
	public int getBlipLevel() {
		return IRadarDetectableNT.TIER3;
	}

	@Override
	protected void spawnContrail() {

		Vec3 thrust = Vec3.createVectorHelper(0, 0, 0.5);
		thrust.rotateAroundY((this.rotationYaw + 90) * (float) Math.PI / 180F);
		thrust.rotateAroundX(this.rotationPitch * (float) Math.PI / 180F);
		thrust.rotateAroundY(-(this.rotationYaw + 90) * (float) Math.PI / 180F);

		this.spawnContrailWithOffset(thrust.xCoord, thrust.yCoord, thrust.zCoord);
		this.spawnContrailWithOffset(-thrust.zCoord, thrust.yCoord, thrust.xCoord);
		this.spawnContrailWithOffset(-thrust.xCoord, -thrust.zCoord, -thrust.zCoord);
		this.spawnContrailWithOffset(thrust.zCoord, -thrust.zCoord, -thrust.xCoord);
	}

	public static class EntityMissileBurst extends EntityMissileTier3 {
		public EntityMissileBurst(World world) { super(world); }
		public EntityMissileBurst(World world, float x, float y, float z, int a, int b, UUID ownerParty) { super(world, x, y, z, a, b, ownerParty); }
		@Override public void onMissileImpact(MovingObjectPosition mop) {
			this.explodeStandard(50F, 48, false);
			ExplosionCreator.composeEffectLarge(worldObj, posX, posY, posZ);
		}
		@Override public ItemStack getDebrisRareDrop() { return new ItemStack(ModItems.warhead_generic_large); }
		@Override public ItemStack getMissileItemForInfo() { return new ItemStack(ModItems.missile_burst); }
	}

	public static class EntityMissileInferno extends EntityMissileTier3 {
		public EntityMissileInferno(World world) { super(world); }
		public EntityMissileInferno(World world, float x, float y, float z, int a, int b, UUID ownerParty) { super(world, x, y, z, a, b, ownerParty); }
		@Override public void onMissileImpact(MovingObjectPosition mop) {
			this.explodeStandard(50F, 48, true);
			ExplosionCreator.composeEffectLarge(worldObj, posX, posY, posZ);
			ExplosionChaos.igniteAllBlocks(ownerParty,this.worldObj, (int)this.posX, (int)this.posY, (int)this.posZ, 10);
			ExplosionChaos.igniteFlammableBlocks(ownerParty,this.worldObj, (int)this.posX, (int)this.posY, (int)this.posZ, 25);
		}
		@Override public ItemStack getDebrisRareDrop() { return new ItemStack(ModItems.warhead_incendiary_large); }
		@Override public ItemStack getMissileItemForInfo() { return new ItemStack(ModItems.missile_inferno); }
	}

	public static class EntityMissileRain extends EntityMissileTier3 {
		public static final int DETHEIGHT = 50;
		public EntityMissileRain(World world) { super(world); }
		public EntityMissileRain(World world, float x, float y, float z, int a, int b, UUID ownerParty) { super(world, x, y, z, a, b, ownerParty);this.isCluster = true; }
		@Override public void onMissileImpact(MovingObjectPosition mop) {
			if(!this.canDetonateHere()) return;
			if(mop == null) {
				ExplosionChaos.cluster(ownerParty, this.worldObj, this.posX, this.posY, this.posZ, 100, this.rotationYaw, this.rotationPitch, (float) Math.PI * 0.25F, (float) Math.PI * 0.25F, 1F);
				this.killMissile();
			}
			else {
				this.explodeStandard(25F, 50, true);
				ExplosionChaos.cluster(ownerParty, this.worldObj, this.posX, this.posY, this.posZ, 100, this.rotationYaw, this.rotationPitch, (float) Math.PI * 0.25F, (float) Math.PI * 0.25F, 1F);
			}
		}
		@Override public void cluster() { com.hbm.lib.CombatDamageSource.impact(this, null); }
		@Override public void airburstCheck(Vec3 pos, Vec3 nextPos){
			if(checkForAirburst(pos, nextPos, DETHEIGHT)) {
				com.hbm.lib.CombatDamageSource.impact(this, null);
			}
		}
		@Override public ItemStack getDebrisRareDrop() { return new ItemStack(ModItems.warhead_cluster_large); }
		@Override public ItemStack getMissileItemForInfo() { return new ItemStack(ModItems.missile_rain); }
	}

	public static class EntityMissileDrill extends EntityMissileTier3 {
		private static final int TERRAIN_STRENGTH = 130;
		public EntityMissileDrill(World world) {
			super(world);
		}
		public EntityMissileDrill(World world, float x, float y, float z, int a, int b, UUID ownerParty) {
			super(world, x, y, z, a, b, ownerParty);
		}
		@Override public void onMissileImpact(MovingObjectPosition mop) {
			boolean deferredTerrain = Integrations.supportsBunkerBusterTerrain();
			if(deferredTerrain) {
				EntityNukeExplosionMK5 pulse = EntityNukeExplosionMK5.bunkerBusterPulse(worldObj,
						TERRAIN_STRENGTH, posX, posY, posZ, ownerParty);
				worldObj.spawnEntityInWorld(pulse);
				Explosion explosion = new Explosion(worldObj, this, posX, posY, posZ, TERRAIN_STRENGTH);
				BunkerBusterTerrain.enqueue(worldObj, ownerParty, explosion, TERRAIN_STRENGTH, false, blocks -> {
					for (ChunkPosition block : blocks) {
						worldObj.setBlockToAir(block.chunkPosX, block.chunkPosY, block.chunkPosZ);
					}
				});
			} else {
				worldObj.spawnEntityInWorld(EntityNukeExplosionMK5.statFacNoRad(worldObj, 90, posX, posY, posZ, ownerParty));
			}
			ExplosionLarge.spawnParticles(worldObj, this.posX, this.posY, this.posZ, 8);
			ExplosionLarge.spawnShrapnels(worldObj, this.posX, this.posY, this.posZ, 8,ownerParty);
			ExplosionLarge.spawnRubble(worldObj, this.posX, this.posY, this.posZ, 8);
			if(deferredTerrain) {
				ExplosionLarge.joltVisual(worldObj, posX, posY, posZ, 10, 50, 1);
			} else {
				ExplosionLarge.jolt(worldObj, posX, posY, posZ, 10, 50, 1);
			}
		}
		@Override protected double maxBunkerBusterHealth() { return 1000D; }
		@Override public ItemStack getDebrisRareDrop() { return new ItemStack(ModItems.warhead_buster_large); }
		@Override public ItemStack getMissileItemForInfo() { return new ItemStack(ModItems.missile_drill); }
	}
}
