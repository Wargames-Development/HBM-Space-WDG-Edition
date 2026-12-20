package com.hbm.render.model;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;

import org.lwjgl.opengl.GL11;

import com.hbm.items.ModItems;
import com.hbm.items.armor.ArmorEnvsuit;
import com.hbm.items.armor.ArmorHazmat;
import com.hbm.items.armor.ArmorLiquidator;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderBiped;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.entity.RenderPlayer;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.IItemRenderer;

/** Attach to the actual arm for the hand pass so swings, aiming and reloads drive the sleeve. */
@SideOnly(Side.CLIENT)
public final class FirstPersonArmor {
	private final ModelBiped jacket = new ModelBiped(0.5F);
	private final Sleeve right = new Sleeve(true);
	private final Sleeve left = new Sleeve(false);

	private ModelArmorEnvsuit spaceSuit;
	private ResourceLocation texture;
	private float wristInset;
	private IItemRenderer lastGun;
	private ModelBiped gunArms;
	private Render lastPlayer;
	private ModelBiped steve, alex;

	public void begin(EntityPlayer player, IItemRenderer heldRenderer) {
		clear();
		if(player == null || player.isInvisible()) return;
		ItemStack chest = player.getCurrentArmor(2);
		if(chest == null) return;

		Item item = chest.getItem();
		if(item instanceof ArmorEnvsuit) {
			spaceSuit = (ModelArmorEnvsuit) item.getArmorModel(player, chest, 1);
		} else if(item instanceof ArmorHazmat || item instanceof ArmorLiquidator || item == ModItems.asbestos_plate || item == ModItems.paa_plate) {
			texture = RenderBiped.getArmorResource(player, chest, 1, null);
		} else {
			return;
		}

		// FMUR grips items at the skin's wrist. M1TTY already ends there, the other
		// sleeves extend half a pixel beyond it. Keep a small margin over the skin.
		wristInset = item == ModItems.envsuit_plate ? 0F : 0.4F;

		if(heldRenderer != null && heldRenderer.getClass().getName().equals("com.flansmod.client.model.RenderGun")) {
			// FMUR poses its own biped for both arms, including its separate ammo pass.
			if(lastGun != heldRenderer) {
				lastGun = heldRenderer;
				gunArms = optionalModel(heldRenderer.getClass(), heldRenderer, "firstPersonArmModel");
			}
			attachBoth(gunArms);
			return;
		}
		// FMUR finishes the last injector's drop in RenderHandEvent with an empty hand.
		attachBoth(UtilityHands.MODEL);

		Render renderer = RenderManager.instance.getEntityRenderObject(player);
		if(!(renderer instanceof RenderPlayer)) return;
		right.attach(((RenderPlayer) renderer).modelBipedMain.bipedRightArm);
		if(renderer != lastPlayer) {
			lastPlayer = renderer;
			// Et Futurum selects the local skin model inside renderFirstPersonArm.
			if(renderer.getClass().getName().equals("ganymedes01.etfuturum.client.skins.NewRenderPlayer")) {
				steve = optionalModel(renderer.getClass(), null, "STEVE");
				alex = optionalModel(renderer.getClass(), null, "ALEX");
			} else {
				steve = alex = null;
			}
		}
		if(steve != null) right.attach(steve.bipedRightArm);
		if(alex != null) right.attach(alex.bipedRightArm);
	}

	private void attachBoth(ModelBiped model) {
		if(model == null) return;
		right.attach(model.bipedRightArm);
		left.attach(model.bipedLeftArm);
	}

	// FMUR's grenades and utility items pose a separate, shared pair of hands.
	private static final class UtilityHands {
		static final ModelBiped MODEL = findModel();

		private static ModelBiped findModel() {
			try {
				return optionalModel(Class.forName("com.flansmod.client.model.FirstPersonHands"), null, "MODEL");
			} catch(ClassNotFoundException | LinkageError unavailable) {
				return null;
			}
		}
	}

	private static ModelBiped optionalModel(Class<?> type, Object renderer, String name) {
		try {
			Field field = type.getDeclaredField(name);
			if(renderer == null && !Modifier.isStatic(field.getModifiers())) return null;
			field.setAccessible(true);
			Object value = field.get(renderer);
			return value instanceof ModelBiped ? (ModelBiped) value : null;
		} catch(ReflectiveOperationException | SecurityException | LinkageError unavailable) {
			return null;
		}
	}

	public void clear() {
		right.detach();
		left.detach();
		spaceSuit = null;
		texture = null;
	}

	private final class Sleeve extends ModelRenderer {
		private final boolean isRight;
		private final List<ModelRenderer> parents = new ArrayList<>(2);

		Sleeve(boolean isRight) {
			super(jacket, 0, 0);
			this.isRight = isRight;
		}

		void attach(ModelRenderer arm) {
			if(parents.contains(arm)) return;
			arm.addChild(this);
			parents.add(arm);
		}

		void detach() {
			for(int i = 0; i < parents.size(); i++) parents.get(i).childModels.remove(this);
			parents.clear();
		}

		@Override
		public void render(float scale) {
			GL11.glPushMatrix();
			GL11.glPushAttrib(GL11.GL_TEXTURE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_ENABLE_BIT);
			try {
				// Parent already applied the shoulder pivot and the full first-person pose.
				GL11.glTranslatef((isRight ? 5F : -5F) * scale, -(2F + wristInset) * scale, 0F);
				GL11.glColor4f(1F, 1F, 1F, 1F);
				if(spaceSuit != null) {
					GL11.glPushClientAttrib(GL11.GL_CLIENT_VERTEX_ARRAY_BIT);
					try {
						spaceSuit.renderFirstPersonArm(isRight, scale);
					} finally {
						GL11.glPopClientAttrib();
					}
				} else if(texture != null) {
					Minecraft.getMinecraft().getTextureManager().bindTexture(texture);
					(isRight ? jacket.bipedRightArm : jacket.bipedLeftArm).render(scale);
				}
			} finally {
				GL11.glPopAttrib();
				GL11.glPopMatrix();
			}
		}
	}
}
