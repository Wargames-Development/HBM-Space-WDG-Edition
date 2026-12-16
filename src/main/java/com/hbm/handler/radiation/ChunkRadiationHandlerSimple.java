package com.hbm.handler.radiation;

import java.util.WeakHashMap;
import java.util.HashMap;
import net.minecraft.world.chunk.Chunk;
import java.util.Map;
import java.util.Map.Entry;

import java.util.UUID;
import com.hbm.blocks.ModBlocks;
import com.hbm.config.RadiationConfig;
import com.hbm.main.MainRegistry;

import net.minecraft.block.material.Material;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.MathHelper;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.gen.ChunkProviderServer;
import net.minecraftforge.event.world.ChunkDataEvent;
import net.minecraftforge.event.world.ChunkEvent;
import net.minecraftforge.event.world.WorldEvent;

/**
 * Most basic implementation of a chunk radiation system: Each chunk has a radiation value which spreads out to its neighbors.
 * @author hbm
 */
public class ChunkRadiationHandlerSimple extends ChunkRadiationHandler {

	// Forge can fire Unload before the final ChunkDataEvent.Save.
	private final Map<Chunk, RadiationDose> unloading = new WeakHashMap<>();

	private Map<World, SimpleRadiationPerWorld> perWorld = new HashMap<>();
	private static final float maxRad = 100_000F;

	@Override
	public float getRadiation(World world, int x, int y, int z) {
		SimpleRadiationPerWorld radWorld = perWorld.get(world);

		if(radWorld != null) {
			ChunkCoordIntPair coords = new ChunkCoordIntPair(x >> 4, z >> 4);
			RadiationDose rad = radWorld.radiation.get(coords);
			return rad == null ? 0F : MathHelper.clamp_float(rad.visible(world, coords), 0, maxRad);
		}

		return 0;
	}

	@Override
	public void setRadiation(World world, int x, int y, int z, float rad) {
		SimpleRadiationPerWorld system = perWorld.get(world);
		if(system == null || !world.blockExists(x, 0, z)) return;
		ChunkCoordIntPair pos = new ChunkCoordIntPair(x >> 4, z >> 4);
		RadiationDose dose = new RadiationDose();
		dose.add(null, Math.min(maxRad, rad));
		system.radiation.put(pos, dose);
		RadiationPolicy.dirty(world, pos);
	}

	@Override
	protected void addDose(World world, int x, int y, int z, float rad, UUID party) {
		SimpleRadiationPerWorld system = perWorld.get(world);
		if(system == null) return;
		ChunkCoordIntPair pos = new ChunkCoordIntPair(x >> 4, z >> 4);
		RadiationDose dose = system.radiation.computeIfAbsent(pos, k -> new RadiationDose());
		dose.add(party, Math.min(rad, maxRad - dose.total()));
		RadiationPolicy.dirty(world, pos);
	}

	@Override
	public void decrementRad(World world, int x, int y, int z, float rad) {
		SimpleRadiationPerWorld system = perWorld.get(world);
		if(system == null) return;
		ChunkCoordIntPair pos = new ChunkCoordIntPair(x >> 4, z >> 4);
		RadiationDose dose = system.radiation.get(pos);
		if(dose == null) return;
		dose.resize(dose.total() - rad);
		RadiationPolicy.dirty(world, pos);
	}

	@Override
	public void updateSystem() {
		for(Entry<World, SimpleRadiationPerWorld> entry : perWorld.entrySet()) {
			World world = entry.getKey();
			RadiationPolicy policy = new RadiationPolicy(world);
			Map<ChunkCoordIntPair, RadiationDose> next = diffuse(entry.getValue().radiation, policy,
					pos -> world.getChunkProvider().chunkExists(pos.chunkXPos, pos.chunkZPos),
					pos -> RadiationPolicy.dirty(world, pos));
			// Apply decay once per cell, independent of map order and number of factions.
			next.entrySet().removeIf(cell -> {
				RadiationDose dose = cell.getValue();
				float rad = Math.min(maxRad, dose.total() * 0.99F - 0.05F);
				if(rad <= 0) return true;
				dose.resize(rad);
				ChunkCoordIntPair coord = cell.getKey();
				RadiationPolicy.dirty(world, coord);
				if(rad > RadiationConfig.fogRad && world.rand.nextInt(RadiationConfig.fogCh) == 0) {
					int x = coord.chunkXPos * 16 + world.rand.nextInt(16);
					int z = coord.chunkZPos * 16 + world.rand.nextInt(16);
					int y = world.getHeightValue(x, z) + world.rand.nextInt(5);
					NBTTagCompound data = new NBTTagCompound();
					data.setString("type", "radFog");
					data.setDouble("posX", x);
					data.setDouble("posY", y);
					data.setDouble("posZ", z);
					MainRegistry.proxy.effectNT(data);
				}
				return false;
			});
			entry.getValue().radiation = next;
		}
	}

	static Map<ChunkCoordIntPair, RadiationDose> diffuse(Map<ChunkCoordIntPair, RadiationDose> current,
			RadiationPolicy policy, java.util.function.Predicate<ChunkCoordIntPair> loaded,
			java.util.function.Consumer<ChunkCoordIntPair> dirty) {
		Map<ChunkCoordIntPair, RadiationDose> next = new HashMap<>();
		for(Entry<ChunkCoordIntPair, RadiationDose> chunk : current.entrySet()) {
			ChunkCoordIntPair from = chunk.getKey();
			RadiationDose dose = chunk.getValue();
			if(dose.parts.isEmpty()) continue;
			dirty.accept(from);
			// Remove revoked contributions before they can escape into adjacent chunks.
			dose.retain(id -> policy.allows(id, from));
			if(dose.parts.isEmpty()) continue;
			for(int i = -1; i <= 1; i++) for(int j = -1; j <= 1; j++) {
				int type = Math.abs(i) + Math.abs(j);
				float percent = type == 0 ? 0.6F : type == 1 ? 0.075F : 0.025F;
				ChunkCoordIntPair to = new ChunkCoordIntPair(from.chunkXPos + i, from.chunkZPos + j);
				if(!loaded.test(to)) continue;
				dose.parts.forEach((id, value) -> {
					if(type == 0 || policy.crosses(id, from, to))
						next.computeIfAbsent(to, k -> new RadiationDose()).add(id, value * percent);
				});
			}
		}
		return next;
	}

	@Override
	public void clearSystem(World world) {
		SimpleRadiationPerWorld radWorld = perWorld.get(world);

		if(radWorld != null) {
			radWorld.radiation.keySet().forEach(pos -> RadiationPolicy.dirty(world, pos));
			radWorld.radiation.clear();
		}
	}

	@Override
	public void receiveWorldLoad(WorldEvent.Load event) {
		if(!event.world.isRemote)
			perWorld.put(event.world, new SimpleRadiationPerWorld());
	}

	@Override
	public void receiveWorldUnload(WorldEvent.Unload event) {
		if(!event.world.isRemote)
			perWorld.remove(event.world);
	}

	private static final String NBT_KEY_CHUNK_RADIATION = "hfr_simple_radiation";

	@Override
	public void receiveChunkLoad(ChunkDataEvent.Load event) {

		if(!event.world.isRemote) {
			SimpleRadiationPerWorld radWorld = perWorld.get(event.world);

			if(radWorld != null && event.getData().getFloat(NBT_KEY_CHUNK_RADIATION) > 0) {
				radWorld.radiation.put(event.getChunk().getChunkCoordIntPair(), RadiationDose.load(event.getData(), NBT_KEY_CHUNK_RADIATION));
			}
		}
	}

	@Override
	public void receiveChunkSave(ChunkDataEvent.Save event) {

		if(!event.world.isRemote) {
			SimpleRadiationPerWorld radWorld = perWorld.get(event.world);

			if(radWorld != null) {
				RadiationDose dose = radWorld.radiation.get(event.getChunk().getChunkCoordIntPair());
				if(dose == null) dose = unloading.get(event.getChunk());
				(dose == null ? new RadiationDose() : dose).save(event.getData(), NBT_KEY_CHUNK_RADIATION);
			}
		}
	}

	@Override
	public void receiveChunkUnload(ChunkEvent.Unload event) {

		if(!event.world.isRemote) {
			SimpleRadiationPerWorld radWorld = perWorld.get(event.world);

			if(radWorld != null) {
				RadiationDose detached = radWorld.radiation.remove(event.getChunk().getChunkCoordIntPair());
				if(detached != null) unloading.put(event.getChunk(), detached);
			}
		}
	}

	public static class SimpleRadiationPerWorld {

		public Map<ChunkCoordIntPair, RadiationDose> radiation = new HashMap<>();
	}

	@Override
	public void handleWorldDestruction() {

		int count = 10;
		int threshold = 10;
		int chunks = 5;

		//for all worlds
		for(Entry<World, SimpleRadiationPerWorld> per : perWorld.entrySet()) {

			World world = per.getKey();
			SimpleRadiationPerWorld list = per.getValue();

			Object[] entries = list.radiation.entrySet().toArray();

			if(entries.length == 0)
				continue;

			//chose this many random chunks
			for(int c = 0; c < chunks; c++) {

				Entry<ChunkCoordIntPair, RadiationDose> randEnt = (Entry<ChunkCoordIntPair, RadiationDose>) entries[world.rand.nextInt(entries.length)];

				ChunkCoordIntPair coords = randEnt.getKey();
				WorldServer serv = (WorldServer) world;
				ChunkProviderServer provider = (ChunkProviderServer) serv.getChunkProvider();

				//choose this many random locations within the chunk
				for(int i = 0; i < count; i++) {

					if(randEnt == null || randEnt.getValue().visible(world, coords) < threshold)
						continue;

					if(provider.chunkExists(coords.chunkXPos, coords.chunkZPos)) {

						for(int a = 0; a < 16; a++) {
							for(int b = 0; b < 16; b++) {

								if(world.rand.nextInt(3) != 0)
									continue;

								int x = coords.getCenterXPos() - 8 + a;
								int z = coords.getCenterZPosition() - 8 + b;
								int y = world.getHeightValue(x, z) - world.rand.nextInt(2);

								if(world.getBlock(x, y, z) == Blocks.grass) {
									world.setBlock(x, y, z, ModBlocks.waste_earth);

								} else if(world.getBlock(x, y, z) == Blocks.tallgrass) {
									world.setBlock(x, y, z, Blocks.air);

								} else if(world.getBlock(x, y, z).getMaterial() == Material.leaves && !(world.getBlock(x, y, z) == ModBlocks.waste_leaves)) {

									if(world.rand.nextInt(7) <= 5) {
										world.setBlock(x, y, z, ModBlocks.waste_leaves);
									} else {
										world.setBlock(x, y, z, Blocks.air);
									}
								}
							}
						}
					}
				}
			}
		}
	}
}
