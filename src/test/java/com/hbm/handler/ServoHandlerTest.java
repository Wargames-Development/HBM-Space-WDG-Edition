package com.hbm.handler;

import com.hbm.extprop.HbmPlayerProps;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.ai.attributes.RangedAttribute;
import net.minecraft.entity.ai.attributes.ServersideAttributeMap;
import org.junit.Test;
import static org.junit.Assert.*;

public class ServoHandlerTest {

	@Test
	public void jetpackRestrictionSyncsWithoutChangingTheBackpackToggle() {
		HbmPlayerProps server = new HbmPlayerProps(null);
		HbmPlayerProps client = new HbmPlayerProps(null);
		ByteBuf buf = Unpooled.buffer();
		try {
			server.fueledJetpackBlocked = true;
			server.serialize(buf);
			client.deserialize(buf);
			assertTrue(client.fueledJetpackBlocked);
			assertTrue(client.enableBackpack);
			assertFalse(buf.isReadable());

			server.fueledJetpackBlocked = false;
			server.enableBackpack = false;
			server.serialize(buf.clear());
			client.deserialize(buf);
			assertFalse(client.fueledJetpackBlocked);
			assertFalse(client.enableBackpack);

			// Older servers end the packet after the magnet toggle.
			client.fueledJetpackBlocked = true;
			server.serialize(buf.clear());
			buf.writerIndex(buf.writerIndex() - 1);
			client.deserialize(buf);
			assertFalse(client.fueledJetpackBlocked);
			assertTrue(client.enableMagnet);
		} finally {
			buf.release();
		}
	}

	@Test
	public void fullDelayStartsOnHolsterAndRestartsAfterRedraw() {
		long until = ServoHandler.deadline(0, 1000, true, false);
		assertEquals(16000, until);
		until = ServoHandler.deadline(until, 3000, false, true);
		assertEquals(18000, until);
		assertEquals(until, ServoHandler.deadline(until, 17999, false, false));
		assertEquals(0, ServoHandler.deadline(until, 18000, false, false));
		until = ServoHandler.deadline(until, 17000, true, false);
		assertEquals(33000, ServoHandler.deadline(until, 18000, false, true));
	}

	@Test
	public void onlyLegsGrantSpeedAndBothTimersMustClear() {
		assertEquals(0, speed(2, 0, false, false), 0);
		assertEquals(0.25, speed(2, 1, false, false), 0);
		assertEquals(0.50, speed(0, 2, false, false), 0);
		assertEquals(0, speed(2, 2, false, true), 0);
		assertEquals(-0.15, speed(2, 2, true, true), 0);
		assertEquals(-0.15, speed(2, 2, true, false), 0);
	}

	@Test
	public void combatUsesStrongestInstalledTierOnce() {
		assertEquals(0, speed(0, 0, true, true), 0);
		assertEquals(-0.10, speed(1, 0, true, false), 0);
		assertEquals(-0.10, speed(1, 1, true, false), 0);
		assertEquals(-0.15, speed(2, 1, true, false), 0);
		assertEquals(-0.15, speed(1, 2, true, false), 0);
		assertEquals(-0.05, ServoHandler.speed(1, 2, true, true, 20, 5), 0);
		assertEquals(0, ServoHandler.speed(1, 0, true, false, -1, 15), 0);
		assertEquals(-1, ServoHandler.speed(0, 2, true, false, 10, 101), 0);
	}

	@Test
	public void miningUsesHigherHasteWithoutStacking() {
		assertEquals(1.2F, ServoHandler.hasteMultiplier(1, 0), 0.00001F);
		assertEquals(1.6F, 1.2F * ServoHandler.hasteMultiplier(3, 1), 0.00001F);
		assertEquals(1F, ServoHandler.hasteMultiplier(3, 3), 0);
		assertEquals(1F, ServoHandler.hasteMultiplier(1, 4), 0);
	}

	private IAttributeInstance attribute() {
		return new ServersideAttributeMap().registerAttribute(new RangedAttribute("servo.test", 1, 0, 10));
	}

	@Test
	public void modifierChangesWithoutReequippingOrStacking() {
		IAttributeInstance movement = attribute();
		ServoHandler.applyMovement(movement, 1, 2, false, false);
		assertEquals(1.50, movement.getAttributeValue(), 0.00001);
		AttributeModifier boost = (AttributeModifier)movement.func_111122_c().iterator().next();
		assertFalse(boost.isSaved());
		assertEquals(3, ServoHandler.extraJumpLevels(boost, 0));
		assertEquals(1, ServoHandler.extraJumpLevels(boost, 2));
		assertEquals(0, ServoHandler.extraJumpLevels(boost, 4));
		ServoHandler.applyMovement(movement, 1, 2, false, false);
		assertSame(boost, movement.getModifier(boost.getID()));
		ServoHandler.applyMovement(movement, 1, 2, true, true);
		assertEquals(0.85, movement.getAttributeValue(), 0.00001);
		assertEquals(0, ServoHandler.extraJumpLevels(movement.getModifier(boost.getID()), 0));
		ServoHandler.applyMovement(movement, 1, 2, false, true);
		assertTrue(movement.func_111122_c().isEmpty());
		ServoHandler.applyMovement(movement, 1, 0, false, false);
		assertEquals(0, movement.getModifier(boost.getID()).getAmount(), 0);
		ServoHandler.applyMovement(movement, 0, 0, false, false);
		assertTrue(movement.func_111122_c().isEmpty());
	}

	@Test
	public void legacyCleanupPreservesOtherUpgradesUsingSameSlot() {
		IAttributeInstance attribute = attribute();
		attribute.applyModifier(new AttributeModifier(ArmorModHandler.UUIDs[1], "NTM Armor Mod Servos", 1.5, 2));
		ServoHandler.removeLegacy(attribute, 1);
		assertEquals(1, attribute.getAttributeValue(), 0);
		attribute.applyModifier(new AttributeModifier(ArmorModHandler.UUIDs[2], "NTM Armor Mod Speed", -0.1, 2));
		ServoHandler.removeLegacy(attribute, 2);
		assertEquals(0.9, attribute.getAttributeValue(), 0.00001);
	}

	private double speed(int chest, int legs, boolean tagged, boolean suppressed) {
		return ServoHandler.speed(chest, legs, tagged, suppressed, 10, 15);
	}
}
