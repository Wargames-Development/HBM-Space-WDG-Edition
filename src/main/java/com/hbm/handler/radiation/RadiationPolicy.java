package com.hbm.handler.radiation;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiPredicate;

import api.hbm.wgc.Integrations;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;

/** Permission cache lives for one diffusion pass in one dimension only. */
final class RadiationPolicy {
	private final BiPredicate<UUID, ChunkCoordIntPair> permission;
	private final BiPredicate<ChunkCoordIntPair, ChunkCoordIntPair> environmental;
	private final Map<ChunkCoordIntPair, Map<UUID, Boolean>> allowed = new HashMap<>();

	RadiationPolicy(World world) {
		this((id, pos) -> Integrations.canIrradiateWGC(id, world, pos.chunkXPos, pos.chunkZPos),
				(from, to) -> Integrations.canCrossContaminateWGC(world, from, to));
	}

	RadiationPolicy(BiPredicate<UUID, ChunkCoordIntPair> permission,
			BiPredicate<ChunkCoordIntPair, ChunkCoordIntPair> environmental) {
		this.permission = permission;
		this.environmental = environmental;
	}

	boolean allows(UUID party, ChunkCoordIntPair destination) {
		return allowed.computeIfAbsent(destination, k -> new HashMap<>()).computeIfAbsent(party,
				id -> permission.test(id, destination));
	}

	boolean crosses(UUID party, ChunkCoordIntPair from, ChunkCoordIntPair to) {
		return party == null ? environmental.test(from, to) : allows(party, to);
	}

	static void dirty(World world, ChunkCoordIntPair pos) {
		if(world.getChunkProvider().chunkExists(pos.chunkXPos, pos.chunkZPos))
			world.getChunkFromChunkCoords(pos.chunkXPos, pos.chunkZPos).isModified = true;
	}
}
