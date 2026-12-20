package com.hbm.render.model;

import org.lwjgl.opengl.GL11;

import com.hbm.main.ResourceManager;
import com.hbm.render.loader.ModelRendererObj;

import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.model.IModelCustom;

public class ModelArmorEnvsuit extends ModelArmorBase {

	public enum Suit {
		M1TTY(ResourceManager.armor_envsuit, ResourceManager.envsuit_helmet, ResourceManager.envsuit_chest,
				ResourceManager.envsuit_arm, ResourceManager.envsuit_leg, ResourceManager.envsuit_leg),
		NASA(ResourceManager.armor_nasa, ResourceManager.nasa_helmet, ResourceManager.nasa_plate,
				ResourceManager.nasa_plate, ResourceManager.nasa_legs, ResourceManager.nasa_boots);

		public final IModelCustom model;
		public final ResourceLocation helmet, chest, arm, legs, boots;

		Suit(IModelCustom model, ResourceLocation helmet, ResourceLocation chest, ResourceLocation arm, ResourceLocation legs, ResourceLocation boots) {
			this.model = model;
			this.helmet = helmet;
			this.chest = chest;
			this.arm = arm;
			this.legs = legs;
			this.boots = boots;
		}
	}

	private final Suit suit;

	public ModelArmorEnvsuit(int type, Suit suit) {
		super(type);
		this.suit = suit;

		this.head = new ModelRendererObj(suit.model, "Helmet");
		this.body = new ModelRendererObj(suit.model, "Chest");
		this.leftArm = new ModelRendererObj(suit.model, "LeftArm").setRotationPoint(5.0F, 2.0F, 0.0F);
		this.rightArm = new ModelRendererObj(suit.model, "RightArm").setRotationPoint(-5.0F, 2.0F, 0.0F);
		this.leftLeg = new ModelRendererObj(suit.model, "LeftLeg").setRotationPoint(1.9F, 12.0F, 0.0F);
		this.rightLeg = new ModelRendererObj(suit.model, "RightLeg").setRotationPoint(-1.9F, 12.0F, 0.0F);
		this.leftFoot = new ModelRendererObj(suit.model, "LeftFoot").setRotationPoint(1.9F, 12.0F, 0.0F);
		this.rightFoot = new ModelRendererObj(suit.model, "RightFoot").setRotationPoint(-1.9F, 12.0F, 0.0F);
	}

	public void renderFirstPersonArm(boolean right, float scale) {
		bindTexture(suit.arm);
		GL11.glScalef(scale, scale, scale);
		suit.model.renderPart(right ? "RightArm" : "LeftArm");
	}

	@Override
	public void render(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch, float scaleFactor) {

		super.setRotationAngles(limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch, scaleFactor, entity);

		GL11.glPushMatrix();

		if(this.type == 0) {
			bindTexture(suit.helmet);
			GL11.glEnable(GL11.GL_BLEND);
			OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
			this.head.render(scaleFactor);
			GL11.glDisable(GL11.GL_BLEND);
		}
		if(this.type == 1) {
			bindTexture(suit.chest);
			this.body.render(scaleFactor);
			bindTexture(suit.arm);
			this.leftArm.render(scaleFactor);
			this.rightArm.render(scaleFactor);
		}
		if(this.type == 2) {
			bindTexture(suit.legs);
			this.leftLeg.render(scaleFactor);
			this.rightLeg.render(scaleFactor);
		}
		if(this.type == 3) {
			bindTexture(suit.boots);
			this.leftFoot.render(scaleFactor);
			this.rightFoot.render(scaleFactor);
		}

		GL11.glPopMatrix();
	}
}
