package com.hbm.explosion;

import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import api.hbm.wgc.Integrations;
import net.minecraft.block.Block;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.passive.EntityOcelot;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.Vec3;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraft.world.WorldSettings.GameType;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.util.ForgeDirection;

import com.hbm.blocks.ModBlocks;
import com.hbm.config.VersatileConfig;
import com.hbm.entity.projectile.EntityBulletBaseNT;
import com.hbm.entity.grenade.EntityGrenadeUniversal;
import com.hbm.entity.projectile.EntityB92Beam;
import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.interfaces.Spaghetti;
import com.hbm.items.weapon.sedna.factory.ConfettiUtil;
import com.hbm.lib.Library;
import com.hbm.lib.ModDamageSource;
import com.hbm.util.Compat;
import com.hbm.util.EntityDamageUtil;

import api.hbm.energymk2.IEnergyHandlerMK2;
import cofh.api.energy.IEnergyProvider;

@Spaghetti("this sucks ass")
public class ExplosionNukeGeneric {

	private final static Random random = new Random();

	public static void empBlast(UUID party, World world, int x, int y, int z, int bombStartStrength) {
		int r = bombStartStrength;
		Set<ChunkCoordIntPair> protectedChunks = Integrations.getExplosionProtectedChunksWGC(party, world, x, z,r+16);
		int r2 = r * r;
		int r22 = r2 / 2;
		for (int xx = -r; xx < r; xx++) {
			int X = xx + x;
			int XX = xx * xx;
			for (int zz = -r; zz < r; zz++) {
				int Z = zz + z;
				if(protectedChunks.contains(new ChunkCoordIntPair(X>>4, Z>>4))) continue;
				int ZZ = XX + zz * zz;
				for (int yy = -r; yy < r; yy++) {
					int Y = yy + y;
					int YY = ZZ + yy * yy;
					if (YY < r22) {
							emp(world, X, Y, Z);
					}
				}
			}
		}
	}


	public static void dealDamage(UUID party, World world, double x, double y, double z, double radius) {
		dealDamage(party, world, x, y, z, radius, 250F);
	}

	public static void dealDamage(UUID party, World world, double x, double y, double z, double radius, float maxDamage) {
        dealDamage(party, world, x, y, z, radius, maxDamage, null);
    }
    public static void dealDamage(UUID party, World world, double x, double y, double z, double radius, float maxDamage, Entity source) {
        net.minecraft.util.DamageSource damageSource = com.hbm.lib.CombatDamageSource.enrich(ModDamageSource.nuclearBlast, source, party, world);
		List<Entity> list = world.getEntitiesWithinAABBExcludingEntity(null,
			AxisAlignedBB.getBoundingBox(x, y, z, x, y, z).expand(radius, radius, radius));

		for (Entity e : list) {
			if(e instanceof EntityPlayer && !Integrations.canHarmPlayerWGC(party, e.getUniqueID(), world)) continue;
			double dist = e.getDistance(x, y, z);
			if (dist <= radius) {
				double entX = e.posX, entY = e.posY + e.getEyeHeight(), entZ = e.posZ;

				if (!isExplosionExempt(e) && !Library.isObstructed(world, x, y, z, entX, entY, entZ)) {


					boolean doKnockback = true;
					double damage = maxDamage * (radius - dist) / radius;
					if(e instanceof EntityLivingBase && e.isEntityAlive()) {
						EntityLivingBase living = (EntityLivingBase) e;
						doKnockback = EntityDamageUtil.attackEntityFromNT(living, damageSource, (float) damage, true, true, 0, 100F, 0);
						if(!e.isEntityAlive()) ConfettiUtil.decideConfetti(living, damageSource);
					} else {
						e.attackEntityFrom(damageSource, (float) damage);
					}
					e.setFire(5);
                    com.hbm.lib.CombatDamageSource.ignite(e, damageSource.getSourceOfDamage(), 5);

					if(doKnockback) {
						double knockX = e.posX - x, knockY = e.posY + e.getEyeHeight() - y, knockZ = e.posZ - z;
						Vec3 knock = Vec3.createVectorHelper(knockX, knockY, knockZ).normalize();
						e.motionX += knock.xCoord * 0.2D;
						e.motionY += knock.yCoord * 0.2D;
						e.motionZ += knock.zCoord * 0.2D;
					}
				}
			}
		}
	}

	@Spaghetti("just look at it")
	private static boolean isExplosionExempt(Entity e) {

		if(e instanceof EntityOcelot ||
			e instanceof EntityB92Beam ||
			e instanceof EntityBulletBaseNT ||
			e instanceof EntityBulletBaseMK4 ||
			e instanceof EntityGrenadeUniversal) return true;

		return e instanceof EntityPlayerMP && ((EntityPlayerMP) e).theItemInWorldManager.getGameType() == GameType.CREATIVE;
	}

	public static void vapor(UUID party, World world, int x, int y, int z, int bombStartStrength) {
		int r = bombStartStrength * 2;
		Set<ChunkCoordIntPair> protectedChunks = Integrations.getExplosionProtectedChunksWGC(party, world, x, z,r+16);
		int r2 = r * r;
		int r22 = r2 / 2;
		for (int xx = -r; xx < r; xx++) {
			int X = xx + x;
			int XX = xx * xx;
			for (int zz = -r; zz < r; zz++) {
				int Z = zz + z;
				if(protectedChunks.contains(new ChunkCoordIntPair(X>>4, Z>>4))) continue;
				int ZZ = XX + zz * zz;
				for (int yy = -r; yy < r; yy++) {
					int Y = yy + y;
					int YY = ZZ + yy * yy;
					if (YY < r22) {
							vaporDest(world, X, Y, Z);
					}
				}
			}
		}
	}

	public static int destruction(World world, int x, int y, int z) {
		int rand;
		if (!world.isRemote) {


			Block b = world.getBlock(x, y, z);
			if (b.getExplosionResistance(null) >= 200f) { // 500 is the resistance of liquids
				// blocks to be spared
				int protection = (int) (b.getExplosionResistance(null) / 300f);
				if (b == ModBlocks.brick_concrete) {
					rand = random.nextInt(8);
					if (rand == 0) {
						world.setBlock(x, y, z, Blocks.gravel, 0, 3);
						return 0;
					}
				} else if (b == ModBlocks.brick_light) {
					rand = random.nextInt(3);
					if (rand == 0) {
						world.setBlock(x, y, z, ModBlocks.waste_planks, 0, 3);
						return 0;
					} else if (rand == 1) {
						world.setBlock(x, y, z, ModBlocks.block_scrap, 0, 3);
						return 0;
					}
				} else if (b == ModBlocks.brick_obsidian) {
					rand = random.nextInt(20);
					if (rand == 0) {
						world.setBlock(x, y, z, Blocks.obsidian, 0, 3);
					}
				} else if (b == Blocks.obsidian) {
					world.setBlock(x, y, z, ModBlocks.gravel_obsidian, 0, 3);
					return 0;
				} else if (random.nextInt(protection + 3) == 0) {
					world.setBlock(x, y, z, ModBlocks.block_scrap, 0, 3);
				}
				return protection;
			} else { // otherwise, kill the block!
				world.setBlock(x, y, z, Blocks.air, 0, 2);
			}
		}
		return 0;
	}


	public static int vaporDest(World world, int x, int y, int z) {
		if (!world.isRemote) {


			Block b = world.getBlock(x, y, z);
			if (b.getExplosionResistance(null) < 0.5f  // most light things
				|| b == Blocks.web || b == ModBlocks.red_cable
				|| b instanceof BlockLiquid) {
				world.setBlock(x, y, z, Blocks.air, 0, 2);
				return 0;
			} else if (b.getExplosionResistance(null) <= 3.0f && !b.isOpaqueCube()) {
				if (b != Blocks.chest && b != Blocks.farmland) {
					// destroy all medium resistance blocks that aren't chests or farmland
					world.setBlock(x, y, z, Blocks.air, 0, 2);
					return 0;
				}
			}

			if (b.isFlammable(world, x, y, z, ForgeDirection.UP)
				&& world.getBlock(x, y + 1, z) == Blocks.air) {

					world.setBlock(x, y + 1, z, Blocks.fire, 0, 2);
			}
			return (int)(b.getExplosionResistance(null) / 300f);
		}
		return 0;
	}


	public static void waste(UUID party, World world, int x, int y, int z, int radius) {
		int r = radius;
		Set<ChunkCoordIntPair> protectedChunks = new java.util.HashSet<>(Integrations.getContamProtectedChunksWGC(party, world, x, z, r + 16));
		protectedChunks.addAll(Integrations.getExplosionProtectedChunksWGC(party, world, x, z, r + 16));
		int r2 = r * r;
		int r22 = r2 / 2;
		for (int xx = -r; xx < r; xx++) {
			int X = xx + x;
			int XX = xx * xx;
			for (int zz = -r; zz < r; zz++) {
				int Z = zz + z;
				if(protectedChunks.contains(new ChunkCoordIntPair(X>>4, Z>>4))) continue;
				int ZZ = XX + zz * zz;
				for (int yy = -r; yy < r; yy++) {
					int Y = yy + y;
					int YY = ZZ + yy * yy;
					if (YY < r22+ world.rand.nextInt(r22 / 5)) {
							wasteDest(world, X, Y, Z);
					}
				}
			}
		}
	}


	public static void wasteDest(World world, int x, int y, int z) {
		if (!world.isRemote) {


			int rand;
			Block b = world.getBlock(x, y, z);
			if (b == Blocks.wooden_door || b == Blocks.iron_door) {
				world.setBlock(x, y, z, Blocks.air, 0, 2);
			}

			else if (b == Blocks.grass) {
				world.setBlock(x, y, z, ModBlocks.waste_earth);
			}

			else if (b == Blocks.mycelium) {
				world.setBlock(x, y, z, ModBlocks.waste_mycelium);
			}

			else if (b == Blocks.sand) {
				rand = random.nextInt(20);
				if (rand == 1 && world.getBlockMetadata(x, y, z) == 0) {
					world.setBlock(x, y, z, ModBlocks.waste_trinitite);
				}
				if (rand == 1 && world.getBlockMetadata(x, y, z) == 1) {
					world.setBlock(x, y, z, ModBlocks.waste_trinitite_red);
				}
			}

			else if (b == Blocks.clay) {
				world.setBlock(x, y, z, Blocks.hardened_clay);
			}

			else if (b == Blocks.mossy_cobblestone) {
				world.setBlock(x, y, z, Blocks.coal_ore);
			}

			else if (b == Blocks.coal_ore) {
				rand = random.nextInt(10);
				if (rand == 1 || rand == 2 || rand == 3) {
					world.setBlock(x, y, z, Blocks.diamond_ore);
				}
				if (rand == 9) {
					world.setBlock(x, y, z, Blocks.emerald_ore);
				}
			}

			else if (b == Blocks.log || b == Blocks.log2) {
				world.setBlock(x, y, z, ModBlocks.waste_log);
			}

			else if (b == Blocks.brown_mushroom_block) {
				if (world.getBlockMetadata(x, y, z) == 10) {
					world.setBlock(x, y, z, ModBlocks.waste_log);
				} else {
					world.setBlock(x, y, z, Blocks.air, 0, 2);
				}
			}

			else if (b == Blocks.red_mushroom_block) {
				if (world.getBlockMetadata(x, y, z) == 10) {
					world.setBlock(x, y, z, ModBlocks.waste_log);
				} else {
					world.setBlock(x, y, z, Blocks.air, 0, 2);
				}
			}

			else if (b.getMaterial() == Material.wood && b.isOpaqueCube() && b != ModBlocks.waste_log) {
				world.setBlock(x, y, z, ModBlocks.waste_planks);
			}

			else if (b == ModBlocks.ore_uranium) {
				rand = random.nextInt(VersatileConfig.getSchrabOreChance());
				if (rand == 1) {
					world.setBlock(x, y, z, ModBlocks.ore_schrabidium);
				} else {
					world.setBlock(x, y, z, ModBlocks.ore_uranium_scorched);
				}
			}

			else if (b == ModBlocks.ore_nether_uranium) {
				rand = random.nextInt(VersatileConfig.getSchrabOreChance());
				if (rand == 1) {
					world.setBlock(x, y, z, ModBlocks.ore_nether_schrabidium);
				} else {
					world.setBlock(x, y, z, ModBlocks.ore_nether_uranium_scorched);
				}
			}

			else if (b == ModBlocks.ore_gneiss_uranium) {
				rand = random.nextInt(VersatileConfig.getSchrabOreChance());
				if (rand == 1) {
					world.setBlock(x, y, z, ModBlocks.ore_gneiss_schrabidium);
				} else {
					world.setBlock(x, y, z, ModBlocks.ore_gneiss_uranium_scorched);
				}
			}
		}
	}

	public static void wasteNoSchrab(UUID party, World world, int x, int y, int z, int radius) {
		int r = radius;
		Set<ChunkCoordIntPair> protectedChunks = new java.util.HashSet<>(Integrations.getContamProtectedChunksWGC(party, world, x, z, r + 16));
		protectedChunks.addAll(Integrations.getExplosionProtectedChunksWGC(party, world, x, z, r + 16));
		int r2 = r * r;
		int r22 = r2 / 2;
		for (int xx = -r; xx < r; xx++) {
			int X = xx + x;
			int XX = xx * xx;
			for (int zz = -r; zz < r; zz++) {
				int Z = zz + z;
				if(protectedChunks.contains(new ChunkCoordIntPair(X>>4, Z>>4))) continue;
				int ZZ = XX + zz * zz;
				for (int yy = -r; yy < r; yy++) {
					int Y = yy + y;
					int YY = ZZ + yy * yy;
					if (YY < r22+ world.rand.nextInt(r22 / 5)) {
							wasteDestNoSchrab(world, X, Y, Z);
					}
				}
			}
		}
	}


	public static void wasteDestNoSchrab(World world, int x, int y, int z) {
		if (!world.isRemote) {


			int rand;

			if (world.getBlock(x, y, z) == Blocks.glass || world.getBlock(x, y, z) == Blocks.stained_glass
				|| world.getBlock(x, y, z) == Blocks.wooden_door || world.getBlock(x, y, z) == Blocks.iron_door
				|| world.getBlock(x, y, z) == Blocks.leaves || world.getBlock(x, y, z) == Blocks.leaves2) {
				world.setBlock(x, y, z, Blocks.air);
			}

			else if (world.getBlock(x, y, z) == Blocks.grass) {
				world.setBlock(x, y, z, ModBlocks.waste_earth);
			}

			else if (world.getBlock(x, y, z) == Blocks.mycelium) {
				world.setBlock(x, y, z, ModBlocks.waste_mycelium);
			}

			else if (world.getBlock(x, y, z) == Blocks.sand) {
				rand = random.nextInt(20);
				if (rand == 1 && world.getBlockMetadata(x, y, z) == 0) {
					world.setBlock(x, y, z, ModBlocks.waste_trinitite);
				}
				if (rand == 1 && world.getBlockMetadata(x, y, z) == 1) {
					world.setBlock(x, y, z, ModBlocks.waste_trinitite_red);
				}
			}

			else if (world.getBlock(x, y, z) == Blocks.clay) {
				world.setBlock(x, y, z, Blocks.hardened_clay);
			}

			else if (world.getBlock(x, y, z) == Blocks.mossy_cobblestone) {
				world.setBlock(x, y, z, Blocks.coal_ore);
			}

			else if (world.getBlock(x, y, z) == Blocks.coal_ore) {
				rand = random.nextInt(30);
				if (rand == 1 || rand == 2 || rand == 3) {
					world.setBlock(x, y, z, Blocks.diamond_ore);
				}
				if (rand == 29) {
					world.setBlock(x, y, z, Blocks.emerald_ore);
				}
			}

			else if (world.getBlock(x, y, z) == Blocks.log || world.getBlock(x, y, z) == Blocks.log2) {
				world.setBlock(x, y, z, ModBlocks.waste_log);
			}

			else if (world.getBlock(x, y, z) == Blocks.planks) {
				world.setBlock(x, y, z, ModBlocks.waste_planks);
			}

			else if (world.getBlock(x, y, z) == Blocks.brown_mushroom_block) {
				if (world.getBlockMetadata(x, y, z) == 10) {
					world.setBlock(x, y, z, ModBlocks.waste_log);
				} else {
					world.setBlock(x, y, z, Blocks.air, 0, 2);
				}
			}

			else if (world.getBlock(x, y, z) == Blocks.red_mushroom_block) {
				if (world.getBlockMetadata(x, y, z) == 10) {
					world.setBlock(x, y, z, ModBlocks.waste_log);
				} else {
					world.setBlock(x, y, z, Blocks.air, 0, 2);
				}
			}
		}
	}


	public static void emp(World world, int x, int y, int z) {
		if (!world.isRemote) {

			TileEntity te = Compat.getTileStandard(world, x, y, z);
			if(te == null) return;

			if (te instanceof IEnergyHandlerMK2) {
				((IEnergyHandlerMK2)te).setPower(0);
				if (random.nextInt(5) < 1) world.setBlock(x, y, z, ModBlocks.block_electrical_scrap);
			}
			if (te instanceof IEnergyProvider) {

				((IEnergyProvider)te).extractEnergy(ForgeDirection.UP, ((IEnergyProvider)te).getEnergyStored(ForgeDirection.UP), false);
				((IEnergyProvider)te).extractEnergy(ForgeDirection.DOWN, ((IEnergyProvider)te).getEnergyStored(ForgeDirection.DOWN), false);
				((IEnergyProvider)te).extractEnergy(ForgeDirection.NORTH, ((IEnergyProvider)te).getEnergyStored(ForgeDirection.NORTH), false);
				((IEnergyProvider)te).extractEnergy(ForgeDirection.SOUTH, ((IEnergyProvider)te).getEnergyStored(ForgeDirection.SOUTH), false);
				((IEnergyProvider)te).extractEnergy(ForgeDirection.EAST, ((IEnergyProvider)te).getEnergyStored(ForgeDirection.EAST), false);
				((IEnergyProvider)te).extractEnergy(ForgeDirection.WEST, ((IEnergyProvider)te).getEnergyStored(ForgeDirection.WEST), false);

				if (random.nextInt(5) <= 1)
					world.setBlock(x, y, z, ModBlocks.block_electrical_scrap);
			}
		}
	}


	public static void solinium(World world, int x, int y, int z) {
		if (!world.isRemote) {


			Block b = world.getBlock(x,y,z);
			Material m = b.getMaterial();

			if(b == Blocks.grass || b == Blocks.mycelium || b == ModBlocks.waste_earth || b == ModBlocks.waste_mycelium) {
				world.setBlock(x, y, z, Blocks.dirt);
				return;
			}

			if(m == Material.cactus || m == Material.coral || m == Material.leaves || m == Material.plants || m == Material.sponge || m == Material.vine || m == Material.gourd || m == Material.wood) {
				world.setBlockToAir(x, y, z);
			}
		}
	}

}
