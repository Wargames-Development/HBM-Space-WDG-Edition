package com.hbm.handler.radiation;

import java.util.WeakHashMap;
import java.util.UUID;
import java.util.Map;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;

import com.hbm.lib.Library;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.util.MathHelper;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.event.world.ChunkDataEvent;
import net.minecraftforge.event.world.ChunkEvent;
import net.minecraftforge.event.world.WorldEvent;
/**
 * I'm gonna ignore this for now. It's cool as hell, buuuuuuuuut. I feel as though applying my current approach to radiation blocking
 * would be akin to throwinga large cow through a stained glass window.
 *
 * @author jomples
 */

/**
 * The PRISM system aims to make a semi-realistic containment system with simplified and variable resistance values.
 * The general basis for this system is the simplified 3D system with its 16x16x16 regions, but in addition to those
 * sub-chunks, each sub-chunk has several arrays of resistance values (three arrays, one for each axis) where each
 * value represents the resistance of one "slice" of the sub-chunk. This allows resistances to be handled differently
 * depending on the direction the radiation is coming from, and depending on the sub-chunk's localized block resistance
 * density. While not as accurate as the pocket-based system from 1.12, it does a better job at simulating resistances
 * of various block types instead of a binary sealing/not sealing system. For example it is therefore possible to
 * safely store radioactive waste in a cave, shielded by many layers of rock and dirt, without needing extra concrete.
 * The system's name stems from the "gradient"-like handling of the resistance values per axis, multiple color
 * gradients make a rainbow, and rainbows come from prisms. Just like a prism, sub-chunks too handle the radiation
 * going through them differently depending on the angle of approach.
 *      ___
 *     /\  \
 *    /  \  \
 *   /    \  \
 *  /      \  \
 * /________\__\
 *
 * @author hbm
 *
 */
public class ChunkRadiationHandlerPRISM extends ChunkRadiationHandler {

	// Forge can fire Unload before the final ChunkDataEvent.Save.
	private final Map<Chunk, SubChunk[]> unloading = new WeakHashMap<>();

	public Map<World, RadPerWorld> perWorld = new ConcurrentHashMap<>();
	public static int cycles = 0;

	public static final float MAX_RADIATION = 1_000_000;
	private static final String NBT_KEY_CHUNK_RADIATION = "hfr_prism_radiation_";
	private static final String NBT_KEY_CHUNK_RESISTANCE = "hfr_prism_resistance_";
	private static final String NBT_KEY_CHUNK_EXISTS = "hfr_prism_exists_";

	@Override
	public float getRadiation(World world, int x, int y, int z) {

		RadPerWorld system = perWorld.get(world);

		if(system != null) {
			ChunkCoordIntPair coords = new ChunkCoordIntPair(x >> 4, z >> 4);
			int yReg = MathHelper.clamp_int(y >> 4, 0, 15);
			SubChunk[] subChunks = system.radiation.get(coords);
			if(subChunks != null) {
				SubChunk rad = subChunks[yReg];
				if(rad != null) return rad.dose.visible(world, coords);
			}
		}

		return 0;
	}

	@Override
	public void setRadiation(World world, int x, int y, int z, float rad) {

		if(Float.isNaN(rad)) rad = 0;

		RadPerWorld system = perWorld.get(world);

		if(system != null) {
			ChunkCoordIntPair coords = new ChunkCoordIntPair(x >> 4, z >> 4);
			int yReg = MathHelper.clamp_int(y >> 4, 0, 15);
			SubChunk[] subChunks = system.radiation.get(coords);
			if(subChunks == null) {
				subChunks = new SubChunk[16];
				system.radiation.put(coords, subChunks);
			}
			if(subChunks[yReg] == null) subChunks[yReg] = new SubChunk().rebuild(world, x, y, z);
			subChunks[yReg].dose = new RadiationDose();
			subChunks[yReg].dose.add(null, Math.min(rad, MAX_RADIATION));
			world.getChunkFromBlockCoords(x, z).isModified = true;
		}
	}

	@Override
	protected void addDose(World world, int x, int y, int z, float rad, UUID party) {
		RadPerWorld system = perWorld.get(world);
		if(system == null) return;
		ChunkCoordIntPair pos = new ChunkCoordIntPair(x >> 4, z >> 4);
		SubChunk[] chunk = system.radiation.computeIfAbsent(pos, k -> new SubChunk[16]);
		int i = MathHelper.clamp_int(y >> 4, 0, 15);
		if(chunk[i] == null) chunk[i] = new SubChunk().rebuild(world, x, y, z);
		RadiationDose dose = chunk[i].dose;
		dose.add(party, Math.min(rad, MAX_RADIATION - dose.total()));
		RadiationPolicy.dirty(world, pos);
	}

	@Override
	public void decrementRad(World world, int x, int y, int z, float rad) {
		RadPerWorld system = perWorld.get(world);
		if(system == null) return;
		ChunkCoordIntPair pos = new ChunkCoordIntPair(x >> 4, z >> 4);
		SubChunk[] chunk = system.radiation.get(pos);
		int i = MathHelper.clamp_int(y >> 4, 0, 15);
		if(chunk == null || chunk[i] == null) return;
		RadiationDose dose = chunk[i].dose;
		dose.resize(dose.total() - rad);
		RadiationPolicy.dirty(world, pos);
	}

	@Override
	public void receiveWorldLoad(WorldEvent.Load event) {
		if(!event.world.isRemote) perWorld.put(event.world, new RadPerWorld());
	}

	@Override
	public void receiveWorldUnload(WorldEvent.Unload event) {
		if(!event.world.isRemote) perWorld.remove(event.world);
	}

	@Override
	public void receiveChunkLoad(ChunkDataEvent.Load event) {

		if(!event.world.isRemote) {
			RadPerWorld radWorld = perWorld.get(event.world);

			if(radWorld != null) {
				SubChunk[] chunk = new SubChunk[16];

				for(int i = 0; i < 16; i++) {
					if(!event.getData().getBoolean(NBT_KEY_CHUNK_EXISTS + i)) {
						chunk[i] = new SubChunk().rebuild(event.world, event.getChunk().xPosition << 4, i << 4, event.getChunk().zPosition << 4);
						continue;
					}
					SubChunk sub = new SubChunk();
					chunk[i] = sub;
					sub.dose = RadiationDose.load(event.getData(), NBT_KEY_CHUNK_RADIATION + i);
					for(int j = 0; j < 16; j++) sub.xResist[j] = event.getData().getFloat(NBT_KEY_CHUNK_RESISTANCE + "x_" + j + "_" + i);
					for(int j = 0; j < 16; j++) sub.yResist[j] = event.getData().getFloat(NBT_KEY_CHUNK_RESISTANCE + "y_" + j + "_" + i);
					for(int j = 0; j < 16; j++) sub.zResist[j] = event.getData().getFloat(NBT_KEY_CHUNK_RESISTANCE + "z_" + j + "_" + i);
				}

				radWorld.radiation.put(event.getChunk().getChunkCoordIntPair(), chunk);
			}
		}
	}

	@Override
	public void receiveChunkSave(ChunkDataEvent.Save event) {
		if(!event.world.isRemote) {
			RadPerWorld radWorld = perWorld.get(event.world);
			if(radWorld != null) {
				SubChunk[] chunk = radWorld.radiation.get(event.getChunk().getChunkCoordIntPair());
				if(chunk == null) chunk = unloading.get(event.getChunk());
				if(chunk != null) {
					for(int i = 0; i < 16; i++) {
						SubChunk sub = chunk[i];
						if(sub != null) {
							sub.dose.save(event.getData(), NBT_KEY_CHUNK_RADIATION + i);
							for(int j = 0; j < 16; j++) event.getData().setFloat(NBT_KEY_CHUNK_RESISTANCE + "x_" + j + "_" + i, sub.xResist[j]);
							for(int j = 0; j < 16; j++) event.getData().setFloat(NBT_KEY_CHUNK_RESISTANCE + "y_" + j + "_" + i, sub.yResist[j]);
							for(int j = 0; j < 16; j++) event.getData().setFloat(NBT_KEY_CHUNK_RESISTANCE + "z_" + j + "_" + i, sub.zResist[j]);
							event.getData().setBoolean(NBT_KEY_CHUNK_EXISTS + i, true);
						}
					}
				}
			}
		}
	}

	@Override
	public void receiveChunkUnload(ChunkEvent.Unload event) {
		if(!event.world.isRemote) {
			RadPerWorld radWorld = perWorld.get(event.world);
			if(radWorld != null) {
				SubChunk[] detached = radWorld.radiation.remove(event.getChunk().getChunkCoordIntPair());
				if(detached != null) unloading.put(event.getChunk(), detached);
			}
		}
	}


	@Override
	public void updateSystem() {

		cycles++;

		for(WorldServer world : DimensionManager.getWorlds()) { //only updates loaded worlds

			RadPerWorld system = perWorld.get(world);
			if(system == null) continue;

			int rebuildAllowance = 25;
			RadiationPolicy policy = new RadiationPolicy(world);

			//it would be way to expensive to replace the sub-chunks entirely like with the old system
			//(that only used floats anyway...) so instead we shift the radiation into the prev value
			for(Entry<ChunkCoordIntPair, SubChunk[]> chunk : system.radiation.entrySet()) {
				ChunkCoordIntPair coord = chunk.getKey();

				for(int i = 0; i < 16; i++) {

					SubChunk sub = chunk.getValue()[i];

					boolean hasTriedRebuild = false;

					if(sub != null) {
						sub.previous = null;
						if(!sub.dose.parts.isEmpty()) {
							RadiationPolicy.dirty(world, coord);
							sub.dose.retain(id -> policy.allows(id, coord));
							sub.previous = sub.dose;
							sub.dose = new RadiationDose();
						}

						//process some chunks that need extra rebuilding
						if(rebuildAllowance > 0 && sub.needsRebuild) {
							sub.rebuild(world, coord.chunkXPos << 4, i << 4, coord.chunkZPos << 4);
							if(!sub.needsRebuild) {
								rebuildAllowance--;
								hasTriedRebuild = true;
							}
						}

						if(!hasTriedRebuild && Math.floorMod(coord.chunkXPos * 31 + coord.chunkZPos, 5) == cycles % 5 && world.getChunkProvider().chunkExists(coord.chunkXPos, coord.chunkZPos)) {

							Chunk c = world.getChunkFromChunkCoords(coord.chunkXPos, coord.chunkZPos);
							ExtendedBlockStorage[] xbs = c.getBlockStorageArray();
							ExtendedBlockStorage subChunk = xbs[i];
							int checksum = 0;

							if(subChunk != null) {
								for(byte id : subChunk.getBlockLSBArray()) checksum += id;
							}

							if(checksum != sub.checksum) {
								sub.rebuild(world, coord.chunkXPos << 4, i << 4, coord.chunkZPos << 4);
							}
						}
					}
				}
			}

			// Only process snapshots. New cells can receive radiation but cannot emit this pass.
			for(Entry<ChunkCoordIntPair, SubChunk[]> entry : system.radiation.entrySet()) {
				for(int i = 0; i < 16; i++) {
					SubChunk sub = entry.getValue()[i];
					if(sub == null || sub.previous == null) continue;
					ChunkCoordIntPair from = entry.getKey();
					float total = sub.previous.total();
					for(Entry<UUID, Float> part : sub.previous.parts.entrySet()) {
						float remaining = part.getValue();
						if(total > 10F) for(ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
							remaining -= spread(world, system, policy, from, i, sub, dir, part.getKey(), part.getValue() * 0.1F);
						}
						sub.dose.add(part.getKey(), remaining * 0.95F);
					}
				}
			}
			for(SubChunk[] chunk : system.radiation.values()) for(SubChunk sub : chunk) {
				if(sub == null || sub.previous == null) continue;
				sub.dose.resize(Math.min(MAX_RADIATION, sub.dose.total() - 1F));
				sub.previous = null;
			}
		}
	}

	static boolean canTransfer(RadiationPolicy policy, ChunkCoordIntPair from, ChunkCoordIntPair to, UUID party) {
		// Vertical transfers have the same claim, but still require permission after a war ends.
		if(party != null && !policy.allows(party, from)) return false;
		return from.equals(to) || policy.crosses(party, from, to);
	}

	private static float spread(World world, RadPerWorld system, RadiationPolicy policy, ChunkCoordIntPair from,
			int y, SubChunk source, ForgeDirection dir, UUID party, float amount) {
		int layer = y + dir.offsetY;
		if(layer < 0 || layer >= 16) return amount;
		ChunkCoordIntPair to = new ChunkCoordIntPair(from.chunkXPos + dir.offsetX, from.chunkZPos + dir.offsetZ);
		if(!world.getChunkProvider().chunkExists(to.chunkXPos, to.chunkZPos)) return amount;
		if(!canTransfer(policy, from, to, party)) return 0;
		SubChunk[] chunk = system.radiation.computeIfAbsent(to, k -> new SubChunk[16]);
		if(chunk[layer] == null) chunk[layer] = new SubChunk().rebuild(world, to.chunkXPos << 4, layer << 4, to.chunkZPos << 4);
		SubChunk target = chunk[layer];
		float resistance = source.getResistanceValue(dir.getOpposite()) + target.getResistanceValue(dir);
		float moved = (float) Math.min(amount * Math.exp(-resistance / 10000D), amount);
		target.dose.add(party, moved);
		if(moved > 0) RadiationPolicy.dirty(world, to);
		return moved;
	}

	@Override
	public void clearSystem(World world) {
		RadPerWorld system = perWorld.get(world);
		if(system != null) {
			system.radiation.keySet().forEach(pos -> RadiationPolicy.dirty(world, pos));
			system.radiation.clear();
		}
	}

	public static class RadPerWorld {
		public Map<ChunkCoordIntPair, SubChunk[]> radiation = new ConcurrentHashMap<>();
	}

	public static class SubChunk {

		private RadiationDose previous;
		private RadiationDose dose = new RadiationDose();
		public float[] xResist = new float[16];
		public float[] yResist = new float[16];
		public float[] zResist = new float[16];
		public boolean needsRebuild = false;
		public int checksum = 0;
		
		public SubChunk rebuild(World world, int x, int y, int z) {
			needsRebuild = true;
			int cX = x >> 4;
			int cY = MathHelper.clamp_int(y >> 4, 0, 15);
			int cZ = z >> 4;

			if(!world.getChunkProvider().chunkExists(cX, cZ)) return this; //if the chunk isn't actually loaded, quit (but needsRebuild is still set!)

			int tX = cX << 4;
			int tY = cY << 4;
			int tZ = cZ << 4;
			
			for(int i = 0; i < 16; i++) xResist[i] = yResist[i] = zResist[i] = 0;

			Chunk chunk = world.getChunkFromChunkCoords(cX, cZ);
			ExtendedBlockStorage[] xbs = chunk.getBlockStorageArray();
			ExtendedBlockStorage subChunk = xbs[cY];
			checksum = 0;

			if(subChunk != null) {
				for(int iX = 0; iX < 16; iX++) {
					for(int iY = 0; iY < 16; iY ++) {
						for(int iZ = 0; iZ < 16; iZ ++) {

							Block b = subChunk.getBlockByExtId(iX, iY, iZ);
							if(b.getMaterial() == Material.air) continue;
							float resistance = Math.min(b.getExplosionResistance(null, world, tX + iX, tY + iY, tZ + iZ, x, y, z), 100);
							xResist[iX] += resistance;
							yResist[iY] += resistance;
							zResist[iZ] += resistance;
							checksum += subChunk.getBlockLSBArray()[MathHelper.clamp_int(iY << 8 | iZ << 4 | iX, 0, 4095)]; // the "good enough" approach
						}
					}
				}
			}

			needsRebuild = false;
			return this;
		}

		public float getResistanceValue(ForgeDirection movement) {
			if(movement == Library.POS_X) return getResistanceFromArray(xResist, true);
			if(movement == Library.NEG_X) return getResistanceFromArray(xResist, false);
			if(movement == Library.POS_Y) return getResistanceFromArray(yResist, true);
			if(movement == Library.NEG_Y) return getResistanceFromArray(yResist, false);
			if(movement == Library.POS_Z) return getResistanceFromArray(zResist, true);
			if(movement == Library.NEG_Z) return getResistanceFromArray(zResist, false);
			return 0;
		}

		private float getResistanceFromArray(float[] resist, boolean reverse) {
			float res = 0F;
			for(int i = 1; i < 16; i++) {
				int index = reverse ? 15 - i : i;
				res += resist[index] / 15F * i;
			}
			return res;
		}
	}
}
