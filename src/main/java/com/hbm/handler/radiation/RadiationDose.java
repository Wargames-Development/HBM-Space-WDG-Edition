package com.hbm.handler.radiation;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

import api.hbm.wgc.Integrations;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

/** One cell's contributions. Null is local environmental or pre-attribution radiation. */
final class RadiationDose {
	final Map<UUID, Float> parts = new HashMap<>();

	private long checkedTick = Long.MIN_VALUE;

	// A reloaded chunk can be read before the next diffusion pass.
	float visible(World world, ChunkCoordIntPair pos) {
		if(!parts.isEmpty() && checkedTick != world.getTotalWorldTime()) {
			checkedTick = world.getTotalWorldTime();
			int before = parts.size();
			retain(id -> Integrations.canIrradiateWGC(id, world, pos.chunkXPos, pos.chunkZPos));
			if(parts.size() != before) RadiationPolicy.dirty(world, pos);
		}
		return total();
	}

	float total() {
		float sum = 0;
		for(float part : parts.values()) sum += part;
		return sum;
	}

	void add(UUID party, float amount) {
		if(amount > 0 && Float.isFinite(amount)) parts.merge(party, amount, Float::sum);
	}

	void retain(Predicate<UUID> permitted) {
		parts.keySet().removeIf(id -> id != null && !permitted.test(id));
	}

	// Scrubbers and natural decay remove the same fraction of each contribution.
	void resize(float amount) {
		float total = total();
		if(!(amount > 0) || !Float.isFinite(amount)) parts.clear();
		else if(total == 0) add(null, amount);
		else if(amount != total) parts.replaceAll((id, value) -> value * (amount / total));
	}

	void save(NBTTagCompound data, String key) {
		data.setFloat(key, total());
		NBTTagList list = new NBTTagList();
		parts.forEach((id, amount) -> {
			NBTTagCompound part = new NBTTagCompound();
			if(id != null) {
				part.setLong("most", id.getMostSignificantBits());
				part.setLong("least", id.getLeastSignificantBits());
			}
			part.setFloat("amount", amount);
			list.appendTag(part);
		});
		data.setTag(key + "_sources", list);
	}

	static RadiationDose load(NBTTagCompound data, String key) {
		RadiationDose dose = new RadiationDose();
		if(!data.hasKey(key + "_sources")) {
			dose.add(null, data.getFloat(key));
			return dose;
		}
		NBTTagList list = data.getTagList(key + "_sources", 10);
		for(int i = 0; i < list.tagCount(); i++) {
			NBTTagCompound part = list.getCompoundTagAt(i);
			UUID id = part.hasKey("most") ? new UUID(part.getLong("most"), part.getLong("least")) : null;
			dose.add(id, part.getFloat("amount"));
		}
		return dose;
	}
}
