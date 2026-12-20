package com.hbm.items.armor;

import java.util.List;
import java.util.UUID;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.trait.CBT_Atmosphere;
import com.hbm.extprop.HbmLivingProps;
import com.hbm.items.armor.JetpackBreak.Flight;
import com.hbm.lib.RefStrings;
import com.hbm.util.ArmorUtil;
import com.hbm.util.AstronomyUtil;
import com.hbm.util.i18n.I18nUtil;
import com.hbm.render.model.ModelArmorEnvsuit.Suit;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.world.World;

public class ArmorNasa extends ArmorEnvsuit {

	private static final AttributeModifier WEIGHT = new AttributeModifier(
			UUID.fromString("fd1ad567-b4b9-451f-9bc4-cbbdede46e5a"), "NASA suit weight", -0.10D, 2).setSaved(false);

	public ArmorNasa(ArmorMaterial material, int slot, String name) {
		// Use the same battery capacity, charge rate, damage cost and idle drain as T51.
		super(material, slot, RefStrings.MODID + ":textures/armor/" + name + ".png", 1_000_000, 10_000, 1_000, 5);
		setUnlocalizedName(name);
		setTextureName(RefStrings.MODID + ":" + name);
	}

	static float jetpackPower(int dimension, float gravity) {
		if(dimension == 0 || gravity >= AstronomyUtil.STANDARD_GRAVITY) return 0;
		return 1F - Math.max(0, gravity) / AstronomyUtil.STANDARD_GRAVITY;
	}

	// Same normal-gravity range as the player physics in ModEventHandler.
	static boolean hasWeight(float gravity, CBT_Atmosphere atmosphere) {
		return gravity >= 1.5F && gravity <= 1.7F && atmosphere != null && atmosphere.getPressure() > 0;
	}

	/** Run even after removing the chestplate, so the modifier cannot stick. */
	public static void updateWeight(EntityPlayer player) {
		IAttributeInstance speed = player.getEntityAttribute(SharedMonsterAttributes.movementSpeed);
		AttributeModifier current = speed.getModifier(WEIGHT.getID());
		ItemStack chest = player.getCurrentArmor(2);
		boolean heavy = chest != null && chest.getItem() instanceof ArmorNasa && hasFSBArmorIgnoreCharge(player)
				&& hasWeight(CelestialBody.getGravity(player), HbmLivingProps.getAtmosphere(player));
		if(heavy && current == null) speed.applyModifier(WEIGHT);
		if(!heavy && current != null) speed.removeModifier(current);
	}

	@Override
	public void onArmorTick(World world, EntityPlayer player, ItemStack stack) {
		super.onArmorTick(world, player, stack);
		if(armorType != 1) return;

		float gravity = CelestialBody.getGravity(player);
		float power = jetpackPower(world.provider.dimensionId, gravity);
		if(power <= 0 || !hasFSBArmor(player)) return;

		ItemStack plss = ArmorUtil.getOxygenTank(player);
		if(plss == null || ItemModOxy.getFuel(plss) <= 0) return;

		Flight mode = JetpackBreak.fly(player, gravity, power, true);
		if(!world.isRemote && mode != Flight.OFF && !player.capabilities.isCreativeMode) {
			// hasFSBArmor checked all four batteries before applying flight.
			for(int slot = 0; slot < 4; slot++) {
				dischargeBattery(player.getCurrentArmor(slot), mode == Flight.THRUST ? 10 : 5);
			}
		}
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean ext) {
		super.addInformation(stack, player, list, ext);
		if(armorType == 1) {
			list.add(EnumChatFormatting.AQUA + I18nUtil.format("armor.nasa.jetpack"));
			list.add(EnumChatFormatting.GRAY + I18nUtil.format("armor.nasa.requirements"));
			list.add(EnumChatFormatting.GRAY + I18nUtil.format("armor.nasa.gravity"));
			list.add(EnumChatFormatting.GRAY + I18nUtil.format("armor.nasa.weight"));
		}
	}

	@Override
	@SideOnly(Side.CLIENT)
	protected Suit getSuit() {
		return Suit.NASA;
	}
}
