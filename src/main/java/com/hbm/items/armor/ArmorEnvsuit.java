package com.hbm.items.armor;

import org.lwjgl.opengl.GL11;

import com.hbm.render.item.ItemRenderBase;
import com.hbm.render.model.ModelArmorEnvsuit;
import com.hbm.render.model.ModelArmorEnvsuit.Suit;
import com.hbm.render.tileentity.IItemRendererProvider;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.IItemRenderer;

public class ArmorEnvsuit extends ArmorFSBPowered implements IItemRendererProvider {

	public ArmorEnvsuit(ArmorMaterial material, int slot, String texture, long maxPower, long chargeRate, long consumption, long drain) {
		super(material, slot, texture, maxPower, chargeRate, consumption, drain);
	}

	@SideOnly(Side.CLIENT)
	private ModelArmorEnvsuit model;

	@SideOnly(Side.CLIENT)
	protected Suit getSuit() {
		return Suit.M1TTY;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public ModelBiped getArmorModel(EntityLivingBase entityLiving, ItemStack itemStack, int armorSlot) {
		if(model == null) model = new ModelArmorEnvsuit(armorType, getSuit());
		return model;
	}

	@Override public Item getItemForRenderer() { return this; }

	@Override
	@SideOnly(Side.CLIENT)
	public IItemRenderer getRenderer() {
		return new ItemRenderBase() {
			public void renderInventory() {
				setupRenderInv();
				if(armorType < 2) {
					renderPiece();
					return;
				}

				// Separate the pair and tilt the short boots so they read clearly at inventory size.
				Suit suit = getSuit();
				boolean boots = armorType == 3;
				Minecraft.getMinecraft().getTextureManager().bindTexture(boots ? suit.boots : suit.legs);
				GL11.glTranslatef(0, -1F, 0);
				GL11.glRotatef(boots ? 26F : 2F, 1, 0, 0);
				GL11.glRotatef(boots ? 27F : 12F, 0, 1, 0);
				GL11.glScalef(0.34F, boots ? 0.48F : 0.34F, 0.34F);
				// The NASA soles otherwise match the gray inventory slot.
				if(boots && suit == Suit.NASA) GL11.glColor3f(0.75F, 0.75F, 0.75F);
				GL11.glTranslatef(-0.9F, boots ? -23F : -17F, 0);
				suit.model.renderPart(boots ? "RightFoot" : "RightLeg");
				GL11.glTranslatef(1.8F, 0, 0);
				suit.model.renderPart(boots ? "LeftFoot" : "LeftLeg");
				if(boots && suit == Suit.NASA) GL11.glColor3f(1F, 1F, 1F);
			}

			public void renderNonInv() {
				setupRenderNonInv();
				renderPiece();
			}

			private void renderPiece() {
				Suit suit = getSuit();
				renderStandard(suit.model, armorType, suit.helmet, suit.chest, suit.arm, armorType == 3 ? suit.boots : suit.legs,
						"Helmet", "Chest", "LeftArm", "RightArm", "LeftLeg", "RightLeg", "LeftFoot", "RightFoot");
			}
		};
	}
}
