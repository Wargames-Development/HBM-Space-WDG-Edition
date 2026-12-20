package com.hbm.items.armor;

import static com.hbm.util.AstronomyUtil.STANDARD_GRAVITY;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import com.hbm.dim.trait.CBT_Atmosphere;

public class ArmorNasaTest {
	@Test
	public void onlyNormalGravityWithAtmosphereAddsWeight() {
		CBT_Atmosphere air = new CBT_Atmosphere(null, 1D);
		assertTrue(ArmorNasa.hasWeight(STANDARD_GRAVITY, air));
		assertFalse(ArmorNasa.hasWeight(STANDARD_GRAVITY, null));
		assertFalse(ArmorNasa.hasWeight(STANDARD_GRAVITY, new CBT_Atmosphere()));
		assertFalse(ArmorNasa.hasWeight(0F, air));
		assertFalse(ArmorNasa.hasWeight(STANDARD_GRAVITY / 2, air));
	}

	@Test
	public void overworldAlwaysDisablesThePack() {
		assertEquals(0F, ArmorNasa.jetpackPower(0, 0F), 0F);
		assertEquals(0F, ArmorNasa.jetpackPower(0, STANDARD_GRAVITY * 0.999F), 0F);
	}

	@Test
	public void planetAndStationGravityReducePower() {
		assertEquals(1F, ArmorNasa.jetpackPower(1, 0F), 0F);
		assertEquals(0.75F, ArmorNasa.jetpackPower(1, STANDARD_GRAVITY / 4), 0.0001F);
		assertEquals(0.5F, ArmorNasa.jetpackPower(1, STANDARD_GRAVITY / 2), 0.0001F);
		assertEquals(0F, ArmorNasa.jetpackPower(1, STANDARD_GRAVITY), 0F);
		assertEquals(0F, ArmorNasa.jetpackPower(1, STANDARD_GRAVITY * 2), 0F);
	}
}
