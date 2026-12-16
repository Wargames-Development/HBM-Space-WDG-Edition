package com.hbm.handler.radiation;

import java.util.UUID;
import java.util.Map;
import java.util.HashMap;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.nbt.NBTTagCompound;
import org.junit.Test;
import static org.junit.Assert.*;

public class RadiationDoseTest {
	private final UUID home = UUID.randomUUID();
	private final UUID enemy = UUID.randomUUID();

	@Test
	public void peaceOnlyRemovesEnemyAfterReload() {
		for(String key : new String[]{"hfr_simple_radiation", "hfr_prism_radiation_9"}) {
			RadiationDose cell = new RadiationDose();
			cell.add(home, 500);
			cell.add(enemy, 300);
			cell.add(null, 20);
			NBTTagCompound data = new NBTTagCompound();
			cell.save(data, key);
			assertEquals(820, data.getFloat(key), 0);
			RadiationDose loaded = RadiationDose.load(data, key);
			loaded.retain(id -> true);
			assertEquals(820, loaded.total(), 0);
			loaded.retain(home::equals);
			assertEquals(520, loaded.total(), 0);
			loaded.save(data, key);
			assertFalse(RadiationDose.load(data, key).parts.containsKey(enemy));
		}
	}

	@Test
	public void scrubberPreservesProportions() {
		RadiationDose cell = new RadiationDose();
		cell.add(home, 500);
		cell.add(enemy, 300);
		cell.resize(400);
		cell.retain(home::equals);
		assertEquals(250, cell.total(), 0);
		cell.resize(0);
		assertTrue(cell.parts.isEmpty());
	}

	@Test
	public void legacyRadiationSurvivesWithoutInventingAnOwner() {
		NBTTagCompound data = new NBTTagCompound();
		data.setFloat("old", 75);
		RadiationDose cell = RadiationDose.load(data, "old");
		cell.add(enemy, 40);
		cell.retain(id -> false);
		assertEquals(75, cell.total(), 0);
		assertTrue(cell.parts.containsKey(null));
	}

	private final ChunkCoordIntPair outside = new ChunkCoordIntPair(-1, 0);
	private final ChunkCoordIntPair claim = new ChunkCoordIntPair(0, 0);

	private RadiationPolicy rules(boolean war) {
		return new RadiationPolicy((id, pos) -> pos.chunkXPos < 0 || home.equals(id) || (war && enemy.equals(id)),
				(from, to) -> (from.chunkXPos < 0) == (to.chunkXPos < 0));
	}

	private Map<ChunkCoordIntPair, RadiationDose> spread(Map<ChunkCoordIntPair, RadiationDose> cells, boolean war) {
		return ChunkRadiationHandlerSimple.diffuse(cells, rules(war), pos -> true, pos -> {});
	}

	@Test
	public void barrelCrossesOnlyAtWarIncludingDiagonalAndNegativeCoordinates() {
		Map<ChunkCoordIntPair, RadiationDose> cells = new HashMap<>();
		RadiationDose barrel = new RadiationDose();
		barrel.add(enemy, 5);
		barrel.add(null, 50);
		cells.put(outside, barrel);
		assertFalse(spread(cells, false).containsKey(claim));
		Map<ChunkCoordIntPair, RadiationDose> wartime = spread(cells, true);
		assertEquals(0.375F, wartime.get(claim).total(), 0.0001F);
		assertEquals(0.125F, wartime.get(new ChunkCoordIntPair(0, -1)).total(), 0.0001F);
		assertFalse(spread(wartime, false).containsKey(claim));
	}

	@Test
	public void domesticReactorSurvivesAndRevokedDoseCannotEscapeBackToWilderness() {
		Map<ChunkCoordIntPair, RadiationDose> cells = new HashMap<>();
		RadiationDose reactor = new RadiationDose();
		reactor.add(home, 500);
		reactor.add(enemy, 300);
		cells.put(claim, reactor);
		Map<ChunkCoordIntPair, RadiationDose> peace = spread(cells, false);
		assertEquals(300, peace.get(claim).total(), 0.001F);
		assertEquals(37.5F, peace.get(outside).total(), 0.001F);
		for(RadiationDose cell : peace.values()) assertFalse(cell.parts.containsKey(enemy));
	}

	@Test
	public void multipleNeighboursAccumulateAndUnloadedChunksAreSkipped() {
		Map<ChunkCoordIntPair, RadiationDose> cells = new HashMap<>();
		for(int x : new int[]{-1, 1}) {
			RadiationDose reactor = new RadiationDose();
			reactor.add(home, 100);
			cells.put(new ChunkCoordIntPair(x, 0), reactor);
		}
		Map<ChunkCoordIntPair, RadiationDose> next = ChunkRadiationHandlerSimple.diffuse(cells, rules(false),
				claim::equals, pos -> {});
		assertEquals(1, next.size());
		assertEquals(15, next.get(claim).total(), 0.001F);
	}

	@Test
	public void prismBlocksARevokedSourceEvenOnVerticalTransfers() {
		assertTrue(ChunkRadiationHandlerPRISM.canTransfer(rules(true), outside, claim, enemy));
		assertFalse(ChunkRadiationHandlerPRISM.canTransfer(rules(false), outside, claim, enemy));
		assertFalse(ChunkRadiationHandlerPRISM.canTransfer(rules(false), claim, claim, enemy));
		assertTrue(ChunkRadiationHandlerPRISM.canTransfer(rules(false), claim, claim, home));
		assertFalse(ChunkRadiationHandlerPRISM.canTransfer(rules(true), outside, claim, null));
	}
}
