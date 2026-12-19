package com.hbm.blocks.bomb;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import api.hbm.wgc.Integrations;

import org.apache.logging.log4j.Level;

import com.hbm.blocks.ModBlocks;
import com.hbm.config.GeneralConfig;
import com.hbm.config.ServerConfig;
import com.hbm.explosion.ExplosionLarge;
import com.hbm.explosion.vanillant.ExplosionVNT;
import com.hbm.explosion.vanillant.standard.*;
import com.hbm.interfaces.IBomb;
import com.hbm.items.ModItems;
import com.hbm.main.MainRegistry;
import com.hbm.items.weapon.sedna.factory.XFactoryCatapult;
import com.hbm.main.NTMSounds;
import com.hbm.packet.PacketDispatcher;
import com.hbm.packet.toclient.AuxParticlePacketNT;
import com.hbm.saveddata.satellites.SatelliteDetector;
import com.hbm.saveddata.satellites.SatelliteDetector.BurstIntensity;
import com.hbm.tileentity.bomb.TileEntityLandmine;

import cpw.mods.fml.common.network.NetworkRegistry.TargetPoint;
import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.BlockFence;
import net.minecraft.block.material.Material;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

public class Landmine extends BlockContainer implements IBomb {
	public static boolean safeMode = false;

	protected static final ThreadLocal<UUID> explosionOwnerCache = new ThreadLocal<>();

	public double range;
	public double height;

	public Landmine(Material mat, double range, double height) {
		super(mat);
		this.range = range;
		this.height = height;
	}

	@Override
	public TileEntity createNewTileEntity(World world, int i) {
		return new TileEntityLandmine();
	}

	@Override public int getRenderType() { return -1; }
	@Override public boolean isOpaqueCube() { return false; }
	@Override public boolean renderAsNormalBlock() { return false; }

	@Override
	public Item getItemDropped(int i, Random rand, int j) {
		return null;
	}

	@Override
	public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
		float f = 0.0625F;
		if(this == ModBlocks.mine_ap) this.setBlockBounds(5 * f, 0.0F, 5 * f, 11 * f, 1 * f, 11 * f);
		if(this == ModBlocks.mine_he) this.setBlockBounds(4 * f, 0.0F, 4 * f, 12 * f, 2 * f, 12 * f);
		if(this == ModBlocks.mine_shrap) this.setBlockBounds(5 * f, 0.0F, 5 * f, 11 * f, 1 * f, 11 * f);
		if(this == ModBlocks.mine_fat) this.setBlockBounds(5 * f, 0.0F, 4 * f, 11 * f, 6 * f, 12 * f);}

	@Override
	public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
		setBlockBoundsBasedOnState(world, x, y, z);
		return AxisAlignedBB.getBoundingBox(x + this.minX, y + this.minY, z + this.minZ, x + this.maxX, y + this.maxY, z + this.maxZ);
	}

	public boolean canPlaceBlockAt(World world, int x, int y, int z) {
		return World.doesBlockHaveSolidTopSurface(world, x, y - 1, z) || BlockFence.func_149825_a(world.getBlock(x, y - 1, z));
	}

	public void onNeighborBlockChange(World world, int x, int y, int z, Block block) {

		if(world.isBlockIndirectlyGettingPowered(x, y, z)) {
			explode(world, x, y, z);
			return;
		}

		if(!World.doesBlockHaveSolidTopSurface(world, x, y - 1, z) && !BlockFence.func_149825_a(world.getBlock(x, y - 1, z))) {
			if(!safeMode) {
				explode(world, x, y, z);
			} else {
				world.setBlockToAir(x, y, z);
			}
		}
	}
	@Override
	public void breakBlock(World world, int x, int y, int z, Block block, int i) {
		explosionOwnerCache.set(getOwnerParty(world, x, y, z));
		super.breakBlock(world, x, y, z, block, i);
	}

	@Override
	public void onBlockDestroyedByPlayer(World world, int x, int y, int z, int meta) {

		if(!safeMode) {
			explode(world, x, y, z);
		}

		super.onBlockDestroyedByPlayer(world, x, y, z, meta);
	}

	public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int i, float fx, float fy, float fz) {
		if(player.getHeldItem() != null && player.getHeldItem().getItem() == ModItems.defuser) {

			safeMode = true;
			world.setBlockToAir(x, y, z);

			ItemStack itemstack = new ItemStack(this, 1);
			float f = world.rand.nextFloat() * 0.6F + 0.2F;
			float f1 = world.rand.nextFloat() * 0.2F;
			float f2 = world.rand.nextFloat() * 0.6F + 0.2F;

			EntityItem entityitem = new EntityItem(world, x + f, y + f1 + 1, z + f2, itemstack);

			float f3 = 0.05F;
			entityitem.motionX = (float) world.rand.nextGaussian() * f3;
			entityitem.motionY = (float) world.rand.nextGaussian() * f3 + 0.2F;
			entityitem.motionZ = (float) world.rand.nextGaussian() * f3;

			if(!world.isRemote)
				world.spawnEntityInWorld(entityitem);

			safeMode = false;
			return true;
		}

		return false;
	}

	public boolean isWaterAbove(World world, int x, int y, int z) {
		for(int xo = -1; xo <= 1; xo++) {
			for(int zo = -1; zo <= 1; zo++) {
				Block blockAbove = world.getBlock(x + xo, y + 1, z + zo);
				if(blockAbove == Blocks.water || blockAbove == Blocks.flowing_water) {
					return true;
				}
			}
		}
		return false;
	}

	/** Called by MCHELI even for line charges that do not break terrain. */
	public static void triggerNearby(World world, UUID shooter, double x, double y, double z, float strength) {
		if(world == null || world.isRemote || !Float.isFinite(strength) || strength <= 0) return;
		if(!Integrations.canDetonateWGC(shooter, world, MathHelper.floor_double(x), MathHelper.floor_double(y), MathHelper.floor_double(z))) return;
		double radius = Math.min(16, strength);
		List<TileEntityLandmine> mines = new ArrayList<>();
		for(int cx = MathHelper.floor_double(x - radius) >> 4; cx <= MathHelper.floor_double(x + radius) >> 4; cx++) {
			for(int cz = MathHelper.floor_double(z - radius) >> 4; cz <= MathHelper.floor_double(z + radius) >> 4; cz++) {
				if(!world.getChunkProvider().chunkExists(cx, cz)) continue;
				for(Object tile : world.getChunkFromChunkCoords(cx, cz).chunkTileEntityMap.values()) {
					if(!(tile instanceof TileEntityLandmine)) continue;
					TileEntityLandmine mine = (TileEntityLandmine) tile;
					if(mine.isArmed() && mine.getDistanceFrom(x, y, z) <= radius * radius) mines.add(mine);
				}
			}
		}
		// Detonation can invalidate other tiles, so leave the chunk maps before changing the world.
		for(TileEntityLandmine mine : mines) {
			int mx = mine.xCoord, my = mine.yCoord, mz = mine.zCoord;
			if(mine.isInvalid() || world.getTileEntity(mx, my, mz) != mine) continue;
			Block block = world.getBlock(mx, my, mz);
			if(!(block instanceof Landmine) || block == ModBlocks.mine_naval) continue;
			if(Integrations.canExplodeBlockWGC(shooter, world, mx, mz) && Integrations.canDetonateWGC(mine.getOwner(), world, mx, my, mz)) {
				((Landmine) block).explode(world, mx, my, mz);
			}
		}
	}

	@Override
	public BombReturnCode explode(World world, int x, int y, int z) {

		if(!world.isRemote) {
			UUID party = getOwnerParty(world, x, y, z);
			if(party == null && world.getBlock(x, y, z) != this) party = explosionOwnerCache.get();
			explosionOwnerCache.remove();
			boolean previousSafeMode = safeMode;
			safeMode = true;
			try {
				world.func_147480_a(x, y, z, false);
			} finally {
				safeMode = previousSafeMode;
				explosionOwnerCache.remove();
			}
			if(this == ModBlocks.mine_ap) {
				ExplosionVNT vnt = new ExplosionVNT(world, x + 0.5, y + 0.5, z + 0.5, 3F, party);
				vnt.setEntityProcessor(new MineVehicleCompat.Processor(this, 0.5, ServerConfig.MINE_AP_DAMAGE.get()).setupPiercing(5F, 0.2F));
				vnt.setPlayerProcessor(new PlayerProcessorStandard());
				vnt.setSFX(new ExplosionEffectWeapon(5, 1F, 0.5F));
				vnt.explode();
			} else if(this == ModBlocks.mine_he) {
				ExplosionVNT vnt = new ExplosionVNT(world, x + 0.5, y + 0.5, z + 0.5, 4F, party);
				vnt.setBlockAllocator(new BlockAllocatorStandard());
				vnt.setBlockProcessor(new BlockProcessorStandard());
				vnt.setEntityProcessor(new MineVehicleCompat.Processor(this, 1, ServerConfig.MINE_HE_DAMAGE.get()).setupPiercing(15F, 0.2F));
				vnt.setPlayerProcessor(new PlayerProcessorStandard());
				vnt.setSFX(new ExplosionEffectWeapon(15, 3.5F, 1.25F));
				vnt.explode();
			} else if(this == ModBlocks.mine_shrap) {
				ExplosionVNT vnt = new ExplosionVNT(world, x + 0.5, y + 0.5, z + 0.5, 3F, party);
				vnt.setEntityProcessor(new EntityProcessorCrossSmooth(0.5, ServerConfig.MINE_SHRAP_DAMAGE.get()));
				vnt.setPlayerProcessor(new PlayerProcessorStandard());
				vnt.setSFX(new ExplosionEffectWeapon(5, 1F, 0.5F));
				vnt.explode();

				ExplosionLarge.spawnShrapnelShower(world, x + 0.5, y + 0.5, z + 0.5, 0, 1D, 0, 45, 0.2D,party);
				ExplosionLarge.spawnShrapnels(world, x + 0.5, y + 0.5, z + 0.5, 5,party);
			} else if(this == ModBlocks.mine_naval) {
				ExplosionVNT vnt = new ExplosionVNT(world, x + 0.5, y + 0.5, z + 0.5, 25F, party);
				vnt.setBlockAllocator(new BlockAllocatorWater(32));
				vnt.setBlockProcessor(new BlockProcessorStandard());
				vnt.setEntityProcessor(new MineVehicleCompat.Processor(this, 0.5, ServerConfig.MINE_NAVAL_DAMAGE.get()).setupPiercing(5F, 0.2F));
				vnt.setPlayerProcessor(new PlayerProcessorStandard());
				vnt.setSFX(new ExplosionEffectWeapon(10, 1F, 0.5F));
				vnt.explode();

				ExplosionLarge.spawnParticlesRadial(world, x + 0.5, y + 2, z + 0.5, 30);
				ExplosionLarge.spawnRubble(world,x + 0.5, y + 0.5, z + 0.5, 5 );

				// Only spawn water effects if there's water above the mine
				if (isWaterAbove(world, x, y, z)) {
					ExplosionLarge.spawnFoam(world, x + 0.5, y + 0.5, z + 0.5, 60);
				}

			} else if(this == ModBlocks.mine_fat) {

				ExplosionVNT vnt = new ExplosionVNT(world, x + 0.5, y + 0.5, z + 0.5, 10, party);
				vnt.setBlockAllocator(new BlockAllocatorStandard(64));
				vnt.setBlockProcessor(new BlockProcessorStandard());
				vnt.setEntityProcessor(new EntityProcessorCrossSmooth(2, ServerConfig.MINE_NUKE_DAMAGE.get()).withRangeMod(1.5F));
				vnt.setPlayerProcessor(new PlayerProcessorStandard());
				vnt.explode();

				XFactoryCatapult.incrementRad(party, world, x, y, z, 1.5F);
				NBTTagCompound data = new NBTTagCompound();
				data.setString("type", "muke");
				data.setBoolean("balefire", MainRegistry.polaroidID == 11 || world.rand.nextInt(100) == 0);
				PacketDispatcher.wrapper.sendToAllAround(new AuxParticlePacketNT(data, x + 0.5, y + 0.5, z + 0.5), new TargetPoint(world.provider.dimensionId, x + 0.5, y + 0.5, z + 0.5, 250));

				SatelliteDetector.reportEvent(world, SatelliteDetector.DURATION_LOW, BurstIntensity.LOW, x + 0.5, z + 0.5);
				world.playSoundEffect(x + 0.5, y + 0.5, z + 0.5, NTMSounds.GUN_MINI_NUKE_EXPLOSION, 25.0F, 0.9F); // this has to be the single worst solution ever
			}
		}

		return BombReturnCode.DETONATED;
	}

	@Override
	public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase player, ItemStack itemStack) {
		if(!world.isRemote) {
			BlockPartyOwned.setOwner(world,x,y,z,player.getUniqueID());
			if(GeneralConfig.enableExtendedLogging) {
				MainRegistry.logger.log(Level.INFO, "[BOMBPL]" + this.getLocalizedName() + " placed at " + x + " / " + y + " / " + z + "! " + "by "+ player.getCommandSenderName());
			}
		}
	}
	public UUID getOwnerParty(World world, int x, int y, int z) {
		return BlockPartyOwned.getOwner(world, x, y, z);
	}
}
