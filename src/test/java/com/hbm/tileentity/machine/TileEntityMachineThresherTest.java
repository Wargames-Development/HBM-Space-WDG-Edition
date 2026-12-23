package com.hbm.tileentity.machine;

import java.util.ArrayList;
import java.util.Arrays;

import net.minecraft.block.Block;
import net.minecraft.block.BlockCrops;
import net.minecraft.block.BlockStem;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemSeeds;
import net.minecraft.item.ItemStack;
import net.minecraft.profiler.Profiler;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraftforge.common.IPlantable;
import net.minecraftforge.common.util.ForgeDirection;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;

public class TileEntityMachineThresherTest {
	private final Field world = new Field();
	private final TileEntityMachineThresher thresher = new TileEntityMachineThresher();
	private final Item food = new Item();
	private final Item seed = new ItemSeeds(world.crop, world.soil);

	@Before
	public void setup() {
		thresher.setWorldObj(world);
	}

	@Test
	public void lastSeedIsReplantedAndCancelledSpawnNeedsNoTracker() {
		world.acceptSpawns = false;
		harvest(new ItemStack(seed), new ItemStack(food));
		assertEquals(0, world.stage);
		assertEquals(1, world.attempts.size());
		assertSame(food, world.attempts.get(0).getEntityItem().getItem());
		assertEquals(0.4, world.attempts.get(0).motionX, 0.0001);
		assertEquals(10, world.attempts.get(0).delayBeforeCanPickup);
	}

	@Test
	public void keepsCropWhenNoMatchingSeedDrops() {
		Item otherSeed = new ItemSeeds(new BlockCrops() {}, world.soil);
		harvest(new ItemStack(otherSeed), new ItemStack(food));
		assertEquals(0, world.stage);
		assertEquals(2, world.attempts.size());
		assertSame(otherSeed, world.attempts.get(0).getEntityItem().getItem());
	}

	@Test
	public void skipsMalformedDropsAndReservesExactlyOneSeed() {
		harvest(null, new ItemStack((Item) null), new ItemStack(seed, 0), new ItemStack(seed, -1),
				new ItemStack(seed, 3), new ItemStack(seed));
		assertEquals(0, world.stage);
		assertEquals(2, world.attempts.size());
		assertEquals(2, world.attempts.get(0).getEntityItem().stackSize);
		assertEquals(1, world.attempts.get(1).getEntityItem().stackSize);
	}

	@Test
	public void skipsUnripeCropsAndStems() {
		world.stage = 6;
		assertTrue(TileEntityMachineThresher.shouldIgnore(world, 1, 1, 0, world.crop, 6));
		world.stage = 7;
		assertFalse(TileEntityMachineThresher.shouldIgnore(world, 1, 1, 0, world.crop, 7));
		assertTrue(TileEntityMachineThresher.shouldIgnore(world, 1, 1, 0, new BlockStem(world.crop) {}, 7));
	}

	@Test
	public void noPayoutWithoutARealHarvest() {
		world.isRemote = true;
		harvest(new ItemStack(food));
		world.isRemote = false;
		world.restoringBlockSnapshots = true;
		harvest(new ItemStack(food));
		world.restoringBlockSnapshots = false;
		harvest();
		world.allowChange = false;
		harvest(new ItemStack(food));
		assertEquals(7, world.stage);
		assertTrue(world.attempts.isEmpty());
	}

	private void harvest(ItemStack... drops) {
		world.drops = new ArrayList<>(Arrays.asList(drops));
		thresher.cutCrop(world.crop, world.stage, 1, 1, 0);
	}

	/** A single crop next to a west-facing thresher, with no entity tracker. */
	private static class Field extends World {
		int stage = 7;
		boolean allowChange = true;
		boolean acceptSpawns = true;
		ArrayList<ItemStack> drops;
		final ArrayList<EntityItem> attempts = new ArrayList<>();
		final Block soil = new Block(Material.ground) {
			@Override public boolean canSustainPlant(IBlockAccess w, int x, int y, int z, ForgeDirection dir, IPlantable plant) {
				return true;
			}
		};
		final Block crop = new BlockCrops() {
			@Override public ArrayList<ItemStack> getDrops(World w, int x, int y, int z, int meta, int fortune) {
				return drops;
			}
		};

		Field() {
			super(null, "field", new WorldProviderSurface(),
					new WorldSettings(0, WorldSettings.GameType.SURVIVAL, false, false, WorldType.DEFAULT), new Profiler());
		}

		@Override public Block getBlock(int x, int y, int z) { return y == 0 ? soil : crop; }
		@Override public int getBlockMetadata(int x, int y, int z) { return x == 0 ? 4 : stage; }
		@Override public boolean setBlockMetadataWithNotify(int x, int y, int z, int meta, int flags) {
			if(allowChange) stage = meta;
			return allowChange;
		}
		@Override public boolean spawnEntityInWorld(Entity entity) {
			attempts.add((EntityItem) entity);
			return acceptSpawns;
		}
		@Override protected IChunkProvider createChunkProvider() { return null; }
		@Override protected int func_152379_p() { return 0; }
		@Override public Entity getEntityByID(int id) { return null; }
	}
}
