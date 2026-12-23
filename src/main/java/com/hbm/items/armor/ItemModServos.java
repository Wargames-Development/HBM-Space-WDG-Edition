package com.hbm.items.armor;

import java.util.List;

import com.hbm.handler.ArmorModHandler;
import com.hbm.items.ModItems;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.EnumChatFormatting;

public class ItemModServos extends ItemArmorMod {

	public ItemModServos() {
		super(ArmorModHandler.servos, false, true, true, false);
	}

	private String chestBonus() {
		return this == ModItems.servo_set_desh ? "Haste III" : "Haste I";
	}

	private String legBonus() {
		return this == ModItems.servo_set_desh ? "Speed +50% / Jump III" : "Speed +25% / Jump II";
	}

	private void addWarning(List list) {
		list.add(EnumChatFormatting.RED + "FMUR guns disable servos until 15s after holstering.");
		list.add(EnumChatFormatting.RED + "Combat tag disables servos and slows you (no stacking).");
	}

	@Override
	public void addInformation(ItemStack itemstack, EntityPlayer player, List list, boolean bool) {
		list.add(EnumChatFormatting.DARK_PURPLE + "Chestplate: " + chestBonus());
		list.add(EnumChatFormatting.DARK_PURPLE + "Leggings: " + legBonus());
		addWarning(list);
		list.add("");
		super.addInformation(itemstack, player, list, bool);
	}

	@Override
	public void addDesc(List list, ItemStack stack, ItemStack armor) {
		ItemArmor item = (ItemArmor)armor.getItem();
		String bonus = item.armorType == 1 ? chestBonus() : legBonus();
		list.add(EnumChatFormatting.DARK_PURPLE + "  " + stack.getDisplayName() + " (" + bonus + ")");
		addWarning(list);
	}

	@Override
	public void modUpdate(EntityLivingBase entity, ItemStack armor) {
		// Player bonuses are handled separately so they never merge with real potions.
		if(entity instanceof EntityPlayer) return;
		boolean desh = this == ModItems.servo_set_desh;
		int type = ((ItemArmor)armor.getItem()).armorType;
		if(type == 1) entity.addPotionEffect(new PotionEffect(Potion.digSpeed.id, 60, desh ? 2 : 0));
		if(type == 2) entity.addPotionEffect(new PotionEffect(Potion.jump.id, 60, desh ? 2 : 1));
	}
}
