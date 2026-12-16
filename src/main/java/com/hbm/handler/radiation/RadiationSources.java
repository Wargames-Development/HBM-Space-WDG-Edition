package com.hbm.handler.radiation;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

import api.hbm.wgc.Integrations;
import com.hbm.blocks.generic.BlockOutgas;
import com.hbm.blocks.machine.pile.BlockGraphiteDrilledTE;
import com.hbm.blocks.fluid.RadioactiveFluid;
import com.hbm.blocks.fluid.CoriumFinite;
import com.hbm.blocks.machine.rbmk.RBMKDebris;
import com.hbm.blocks.gas.BlockGasRadonTomb;
import com.hbm.blocks.generic.BlockFallout;
import com.hbm.blocks.generic.BlockFallingRad;
import com.hbm.blocks.generic.BlockHazard;
import com.hbm.blocks.generic.BlockHazardFalling;
import com.hbm.blocks.gas.BlockGasMeltdown;
import com.hbm.blocks.gas.BlockGasRadon;
import com.hbm.blocks.gas.BlockGasRadonDense;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;

/** Position ownership for emitters without their own persistent owner field. Server thread only. */
public final class RadiationSources {
	private static final String KEY = "hbm_radiation_emitters";
	private static final Map<Chunk, Map<Integer, UUID>> sources = new WeakHashMap<>();

	private RadiationSources() { }

	public static UUID party(World world, UUID actor) {
		if(actor == null || world.isRemote || !Integrations.isWGCoreActive()) return null;
		UUID faction = Integrations.getPlayerFaction(world, actor);
		return faction != null ? faction : actor;
	}

	public static boolean tracked(Block b) {
		return b instanceof BlockOutgas || b instanceof BlockGraphiteDrilledTE || b instanceof RadioactiveFluid
				|| b instanceof CoriumFinite || b instanceof RBMKDebris
				|| b instanceof BlockFallout || b instanceof BlockHazard || b instanceof BlockFallingRad
				|| b instanceof BlockHazardFalling || gas(b);
	}

	public static boolean gas(Block b) {
		return b instanceof BlockGasRadonTomb || b instanceof BlockGasMeltdown || b instanceof BlockGasRadon || b instanceof BlockGasRadonDense;
	}

	private static int key(int x, int y, int z) {
		return y << 8 | (z & 15) << 4 | (x & 15);
	}

	public static void record(World world, int x, int y, int z, UUID party) {
		if(world.isRemote || !world.blockExists(x, y, z)) return;
		Chunk chunk = world.getChunkFromBlockCoords(x, z);
		if(party == null) {
			Map<Integer, UUID> map = sources.get(chunk);
			if(map == null || map.remove(key(x, y, z)) == null) return;
		} else {
			sources.computeIfAbsent(chunk, k -> new HashMap<>()).put(key(x, y, z), party);
		}
		chunk.isModified = true;
	}

	public static UUID at(World world, int x, int y, int z) {
		if(world.isRemote || !world.blockExists(x, y, z)) return null;
		Map<Integer, UUID> map = sources.get(world.getChunkFromBlockCoords(x, z));
		return map == null ? null : map.get(key(x, y, z));
	}

	/** Existing reactors predate placement records. Use their origin claim, never the target. */
	public static UUID machine(World world, int x, int y, int z) {
		UUID party = at(world, x, y, z);
		return party != null || world.isRemote ? party : Integrations.getChunkOwnerWGC(world, new ChunkCoordIntPair(x >> 4, z >> 4));
	}

	public static boolean active(World world, int x, int y, int z) {
		UUID party = at(world, x, y, z);
		return party == null || Integrations.canContaminateBlockWGC(party, world, x, z);
	}

	public static boolean canExposeFrom(World world, int x, int y, int z, Entity target) {
		UUID party = machine(world, x, y, z);
		if(party != null) return canExpose(party, target);
		return canMove(world, null, x, z, (int)Math.floor(target.posX), (int)Math.floor(target.posZ));
	}

	public static boolean canExpose(UUID actor, Entity target) {
		return Integrations.canIrradiateWGC(actor, target.worldObj, (int)Math.floor(target.posX) >> 4, (int)Math.floor(target.posZ) >> 4);
	}

	public static boolean canDamage(World world, UUID party, int x, int z, int tx, int tz) {
		return party != null ? Integrations.canExplodeBlockWGC(party, world, tx, tz)
				: canMove(world, null, x, z, tx, tz);
	}

	public static boolean canMove(World world, UUID party, int x, int z, int tx, int tz) {
		if(party != null) return Integrations.canContaminateBlockWGC(party, world, x, z)
				&& Integrations.canContaminateBlockWGC(party, world, tx, tz);
		return Integrations.canCrossContaminateWGC(world, new ChunkCoordIntPair(x >> 4, z >> 4),
				new ChunkCoordIntPair(tx >> 4, tz >> 4));
	}

	public static void spread(World world, int x, int y, int z, int tx, int ty, int tz, Block block) {
		UUID party = at(world, x, y, z);
		if(canMove(world, party, x, z, tx, tz) && world.setBlock(tx, ty, tz, block))
			record(world, tx, ty, tz, party);
	}

	public static void place(World world, int x, int y, int z, Block block, UUID actor) {
		UUID party = party(world, actor);
		if(Integrations.canContaminateBlockWGC(party, world, x, z) && world.setBlock(x, y, z, block))
			record(world, x, y, z, party);
	}

	static void load(Chunk chunk, NBTTagCompound data) {
		NBTTagList list = data.getTagList(KEY, 10);
		if(list.tagCount() == 0) return;
		Map<Integer, UUID> map = new HashMap<>();
		for(int i = 0; i < list.tagCount(); i++) {
			NBTTagCompound tag = list.getCompoundTagAt(i);
			map.put(tag.getInteger("pos"), new UUID(tag.getLong("most"), tag.getLong("least")));
		}
		sources.put(chunk, map);
	}

	static void save(Chunk chunk, NBTTagCompound data) {
		Map<Integer, UUID> map = sources.get(chunk);
		if(map == null) return;
		NBTTagList list = new NBTTagList();
		map.forEach((pos, id) -> {
			NBTTagCompound tag = new NBTTagCompound();
			tag.setInteger("pos", pos);
			tag.setLong("most", id.getMostSignificantBits());
			tag.setLong("least", id.getLeastSignificantBits());
			list.appendTag(tag);
		});
		data.setTag(KEY, list);
	}
}
