package com.hbm.entity.projectile;

import com.hbm.handler.radiation.RadiationSources;
import api.hbm.wgc.Integrations;
import com.hbm.blocks.ModBlocks;
import com.hbm.explosion.ExplosionNT;
import com.hbm.explosion.ExplosionNT.ExAttrib;
import com.hbm.lib.ModDamageSource;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityThrowable;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.World;

import java.util.UUID;

public class EntityShrapnel extends EntityThrowable {
	public UUID owner;
    public com.hbm.util.NaturalHazardSource naturalSource;
	public EntityShrapnel(World world) {
		super(world);
		this.isImmuneToFire = true;
	}

	public EntityShrapnel(World world, EntityLivingBase entity) {
		super(world, entity);
	}

	@Override
	public void entityInit() {
		this.dataWatcher.addObject(16, Byte.valueOf((byte) 0));
	}

	public EntityShrapnel(World world, double posX, double posY, double posZ) {
		super(world, posX, posY, posZ);
	}

	@Override
	public void onUpdate() {
		super.onUpdate();

		if(worldObj.isRemote && this.dataWatcher.getWatchableObjectByte(16) == 1)
			worldObj.spawnParticle("flame", posX, posY, posZ, 0.0, 0.0, 0.0);
	}

	@Override
	protected void onImpact(MovingObjectPosition mop) {
		if(worldObj.isRemote) return;
		if(mop.entityHit != null) {
			byte b0 = 15;
            boolean canHarm = owner == null && naturalSource != null
                    ? naturalSource.canAffect(worldObj,net.minecraft.util.MathHelper.floor_double(mop.entityHit.posX),net.minecraft.util.MathHelper.floor_double(mop.entityHit.posZ),"DAMAGE")
                    : !(mop.entityHit instanceof EntityPlayer) || Integrations.canHarmPlayerWGC(owner,mop.entityHit.getUniqueID(),worldObj);
            if(canHarm) mop.entityHit.attackEntityFrom(ModDamageSource.shrapnel,b0);
		}

		if(this.ticksExisted <= 5) return;
		// A protected impact must still consume the projectile.
		this.setDead();
		if(mop.entityHit != null) return;

		boolean canExplodeBlock = owner == null && naturalSource != null ? naturalSource.canAffect(worldObj,mop.blockX,mop.blockZ,"DEBRIS") : Integrations.canExplodeBlockWGC(owner, worldObj, mop.blockX, mop.blockZ);
		if(canExplodeBlock) {

			int b = this.dataWatcher.getWatchableObjectByte(16);
			if(b == 2 || b == 4) {

				if(motionY < -0.2D) {

					if(worldObj.getBlock(mop.blockX, mop.blockY + 1, mop.blockZ).isReplaceable(worldObj, mop.blockX, mop.blockY + 1, mop.blockZ))
						if(b == 2 || (owner == null && naturalSource != null))
							worldObj.setBlock(mop.blockX, mop.blockY + 1, mop.blockZ, b == 2 ? ModBlocks.volcanic_lava_block : ModBlocks.rad_lava_block);
						else RadiationSources.place(worldObj, mop.blockX, mop.blockY + 1, mop.blockZ, ModBlocks.rad_lava_block, owner);

					for(int x = mop.blockX - 1; x <= mop.blockX + 1; x++) {
						for(int y = mop.blockY; y <= mop.blockY + 2; y++) {
							for(int z = mop.blockZ - 1; z <= mop.blockZ + 1; z++) {
								if((owner == null && naturalSource != null ? naturalSource.canAffect(worldObj,x,z,"CONTAMINATION") : Integrations.canContaminateBlockWGC(owner, worldObj, x, z)) && worldObj.getBlock(x, y, z) == Blocks.air)
									worldObj.setBlock(x, y, z, ModBlocks.gas_monoxide);
							}
						}
					}
				}

				if(motionY > 0) {
					ExplosionNT explosion = new ExplosionNT(worldObj, null, mop.blockX + 0.5, mop.blockY + 0.5, mop.blockZ + 0.5, 7, owner);
					if(owner == null) explosion.setNaturalSource(naturalSource);
                    explosion.addAttrib(ExAttrib.NODROP);
					explosion.addAttrib(b == 2 ? ExAttrib.LAVA_V : ExAttrib.LAVA_R);
					explosion.addAttrib(ExAttrib.NOSOUND);
					explosion.addAttrib(ExAttrib.ALLMOD);
					explosion.addAttrib(ExAttrib.NOHURT);
					explosion.explode();
				}

			} else if(this.dataWatcher.getWatchableObjectByte(16) == 3) {

				if(worldObj.getBlock(mop.blockX, mop.blockY + 1, mop.blockZ).isReplaceable(worldObj, mop.blockX, mop.blockY + 1, mop.blockZ)) {
					RadiationSources.place(worldObj, mop.blockX, mop.blockY + 1, mop.blockZ, ModBlocks.mud_block, owner);
				}

			} else {

				for(int i = 0; i < 5; i++) worldObj.spawnParticle("lava", posX, posY, posZ, 0.0, 0.0, 0.0);
			}

			worldObj.playSoundEffect(posX, posY, posZ, "random.fizz", 1.0F, 1.0F);
		}
	}

	public void setTrail(boolean b) {
		this.dataWatcher.updateObject(16, (byte) (b ? 1 : 0));
	}

	public void setVolcano(boolean b) {
		this.dataWatcher.updateObject(16, (byte) (b ? 2 : 0));
	}

	public void setWatz(boolean b) {
		this.dataWatcher.updateObject(16, (byte) (b ? 3 : 0));
	}

	public void setRadVolcano(boolean b) {
		this.dataWatcher.updateObject(16, (byte) (b ? 4 : 0));
	}

	@Override
	public boolean writeToNBTOptional(NBTTagCompound nbt) {
		return false;
	}

	@Override
	public void readEntityFromNBT(NBTTagCompound nbt) {
		super.readEntityFromNBT(nbt);
		this.setDead();
	}
}
