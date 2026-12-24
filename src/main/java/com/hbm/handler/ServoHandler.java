package com.hbm.handler;

import java.util.UUID;

import api.hbm.wgc.Integrations;
import com.hbm.config.ServerConfig;
import com.hbm.extprop.HbmPlayerProps;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;

public final class ServoHandler {

	private static final UUID SPEED = UUID.fromString("71e7af19-8ea5-4ae0-b196-2ca454bd1ce3");
	private static final long HOLSTER_MILLIS = 15000L;

	private ServoHandler() { }

	// FMUR only activates the offhand when the main hand is an ItemGun.
	// Match the same optional type as WGCore without linking FMUR on the server.
	private static boolean holdingGun(EntityPlayer player) {
		ItemStack held = player.getHeldItem();
		if(held == null || held.getItem() == null) return false;
		for(Class<?> type = held.getItem().getClass(); type != null; type = type.getSuperclass()) {
			if("com.flansmod.common.guns.item.ItemGun".equals(type.getName())) return true;
		}
		return false;
	}

	static long deadline(long previous, long now, boolean held, boolean wasHeld) {
		// Keep a deadline even if the player disconnects with the gun still drawn.
		if(held || wasHeld) return now + HOLSTER_MILLIS;
		return previous > now && previous <= now + HOLSTER_MILLIS ? previous : 0L;
	}

	/** Installed packs can tick before update(), so include the gun held this tick. */
	public static boolean blocksFueledJetpack(EntityPlayer player) {
		HbmPlayerProps props = HbmPlayerProps.getData(player);
		if(player.worldObj.isRemote) return props.fueledJetpackBlocked || holdingGun(player);

		props.fueledJetpackBlocked = deadline(props.servoReadyAtMillis, System.currentTimeMillis(),
				holdingGun(player), props.holdingFmurGun) != 0L
				|| Integrations.isCombatTagged(player.worldObj, player.getUniqueID());
		return props.fueledJetpackBlocked;
	}

	static double speed(int chest, int legs, boolean tagged, boolean suppressed, int standard, int desh) {
		int tier = Math.max(chest, legs);
		if(tier == 0) return 0;
		if(tagged) {
			int percent = tier == 2 ? desh : standard;
			return -Math.min(100, Math.max(0, percent)) / 100D;
		}
		if(suppressed) return 0;
		return legs == 2 ? 0.50D : legs == 1 ? 0.25D : 0;
	}

	public static void update(EntityLivingBase entity, int chest, int legs) {
		EntityPlayer player = entity instanceof EntityPlayer ? (EntityPlayer)entity : null;
		HbmPlayerProps props = player == null ? null : HbmPlayerProps.getData(player);
		if(props != null) props.servoHasteLevel = chest == 2 ? 3 : chest;
		if(entity.worldObj.isRemote) return;

		boolean suppressed = false;
		boolean tagged = false;
		if(player != null) {
			boolean held = holdingGun(player);
			props.servoReadyAtMillis = deadline(props.servoReadyAtMillis, System.currentTimeMillis(), held, props.holdingFmurGun);
			props.holdingFmurGun = held;
			suppressed = props.servoReadyAtMillis != 0;
			if(chest != 0 || legs != 0)
				tagged = Integrations.isCombatTagged(player.worldObj, player.getUniqueID());
		}

		IAttributeInstance movement = entity.getEntityAttribute(SharedMonsterAttributes.movementSpeed);
		if(movement != null) applyMovement(movement, chest, legs, tagged, suppressed);
	}

	static void applyMovement(IAttributeInstance movement, int chest, int legs, boolean tagged, boolean suppressed) {
		AttributeModifier old = movement.getModifier(SPEED);
		if(old == null && chest == 0 && legs == 0) return;
		double amount = speed(chest, legs, tagged, suppressed,
				ServerConfig.SERVO_COMBAT_SLOW_PERCENT.get(), ServerConfig.DESH_SERVO_COMBAT_SLOW_PERCENT.get());
		// Vanilla synchronizes the movement modifier. A chest alone has zero speed
		// bonus but still needs an active modifier to enable mining on both sides.
		boolean active = amount != 0 || (chest != 0 && !tagged && !suppressed);
		if(old != null) {
			if(active && old.getAmount() == amount) return;
			movement.removeModifier(old);
		}
		if(active) movement.applyModifier(new AttributeModifier(SPEED, "NTM Servo Mobility", amount, 2).setSaved(false));
	}

	// Earlier builds saved these modifiers and shared slot UUIDs with other upgrades.
	public static void removeLegacyModifiers(EntityLivingBase entity) {
		removeLegacy(entity.getEntityAttribute(SharedMonsterAttributes.attackDamage), 1);
		removeLegacy(entity.getEntityAttribute(SharedMonsterAttributes.movementSpeed), 2);
	}

	static void removeLegacy(IAttributeInstance attribute, int slot) {
		if(attribute == null) return;
		AttributeModifier old = attribute.getModifier(ArmorModHandler.UUIDs[slot]);
		if(old != null && "NTM Armor Mod Servos".equals(old.getName())) attribute.removeModifier(old);
	}

	private static int level(EntityLivingBase entity, Potion potion) {
		PotionEffect effect = entity.getActivePotionEffect(potion);
		return effect == null ? 0 : effect.getAmplifier() + 1;
	}

	private static AttributeModifier activeServo(EntityPlayer player) {
		if(player.worldObj.isRemote && holdingGun(player)) return null;
		return player.getEntityAttribute(SharedMonsterAttributes.movementSpeed).getModifier(SPEED);
	}

	// Vanilla has already applied any real potion. Supply only the missing levels.
	public static int extraJumpLevels(EntityLivingBase entity) {
		if(!(entity instanceof EntityPlayer)) return 0;
		AttributeModifier modifier = activeServo((EntityPlayer)entity);
		return extraJumpLevels(modifier, level(entity, Potion.jump));
	}

	static int extraJumpLevels(AttributeModifier modifier, int potion) {
		if(modifier == null || modifier.getAmount() <= 0) return 0;
		int jump = modifier.getAmount() == 0.50D ? 3 : 2;
		return Math.max(0, jump - potion);
	}

	public static float miningMultiplier(EntityPlayer player) {
		AttributeModifier modifier = activeServo(player);
		if(modifier == null || modifier.getAmount() < 0) return 1;
		return hasteMultiplier(HbmPlayerProps.getData(player).servoHasteLevel, level(player, Potion.digSpeed));
	}

	static float hasteMultiplier(int servo, int potion) {
		return servo > potion ? (1F + servo * 0.2F) / (1F + potion * 0.2F) : 1F;
	}
}
