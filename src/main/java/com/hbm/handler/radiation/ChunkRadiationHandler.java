package com.hbm.handler.radiation;

import api.hbm.wgc.Integrations;
import java.util.UUID;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.world.World;
import net.minecraftforge.event.world.ChunkDataEvent;
import net.minecraftforge.event.world.ChunkEvent;
import net.minecraftforge.event.world.WorldEvent;

public abstract class ChunkRadiationHandler {

	/**
	 * Updates the radiation system, i.e. all worlds.
	 * Doesn't need parameters because it governs the ENTIRE system.
	 */
	public abstract void updateSystem();
	public abstract float getRadiation(World world, int x, int y, int z);
	public abstract void setRadiation(World world, int x, int y, int z, float rad);
	public void incrementRad(World world, int x, int y, int z, float rad) {
		emit(world, x, y, z, rad, RadiationSources.at(world, x, y, z));
	}

	/** For remote effects, never infer the attacker from the destination claim. */
	public final void incrementRad(World world, int x, int y, int z, float rad, UUID actor) {
		if(world.isRemote) return;
		UUID party = RadiationSources.party(world, actor);
		if(party == null && Integrations.isWGCoreActive()) return;
		emit(world, x, y, z, rad, party);
	}

	public final void emitFrom(net.minecraft.tileentity.TileEntity source, int x, int y, int z, float rad) {
		World world = source.getWorldObj();
		UUID party = RadiationSources.machine(world, source.xCoord, source.yCoord, source.zCoord);
		if(party == null && !RadiationSources.canMove(world, null, source.xCoord, source.zCoord, x, z)) return;
		emit(world, x, y, z, rad, party);
	}

	public final void emit(World world, int x, int y, int z, float rad, UUID party) {
		if(world.isRemote || !world.blockExists(x, 0, z)) return;
		if(party != null && !Integrations.canIrradiateWGC(party, world, x >> 4, z >> 4)) return;
		addDose(world, x, y, z, rad, party);
	}

	protected void addDose(World world, int x, int y, int z, float rad, UUID party) {
		setRadiation(world, x, y, z, getRadiation(world, x, y, z) + rad);
	}
	public abstract void decrementRad(World world, int x, int y, int z, float rad);
	public abstract void clearSystem(World world);

	/*
	 * Proxy'd event handlers
	 */
	public void receiveWorldLoad(WorldEvent.Load event) { }
	public void receiveWorldUnload(WorldEvent.Unload event) { }
	public void receiveWorldTick(TickEvent.ServerTickEvent event) { }
	
	public void receiveChunkLoad(ChunkDataEvent.Load event) { }
	public void receiveChunkSave(ChunkDataEvent.Save event) { }
	public void receiveChunkUnload(ChunkEvent.Unload event) { }
	
	public void handleWorldDestruction() { }
}