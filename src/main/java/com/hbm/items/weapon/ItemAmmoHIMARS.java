package com.hbm.items.weapon;

import java.util.List;

import com.hbm.blocks.ModBlocks;
import com.hbm.entity.missile.EntityMissileTier1.EntityMissileGeneric;
import com.hbm.entity.projectile.EntityArtilleryRocket;
import com.hbm.explosion.ExplosionChaos;
import com.hbm.explosion.ExplosionNukeSmall;
import com.hbm.explosion.vanillant.ExplosionVNT;
import com.hbm.explosion.vanillant.standard.BlockAllocatorStandard;
import com.hbm.explosion.vanillant.standard.BlockMutatorDebris;
import com.hbm.explosion.vanillant.standard.BlockProcessorStandard;
import com.hbm.explosion.vanillant.standard.ArtilleryEntityProcessor;
import com.hbm.explosion.vanillant.standard.PlayerProcessorStandard;
import com.hbm.handler.threading.PacketThreading;
import com.hbm.lib.RefStrings;
import com.hbm.main.MainRegistry;
import com.hbm.packet.toclient.AuxParticlePacketNT;
import com.hbm.particle.helper.ExplosionCreator;

import cpw.mods.fml.common.network.NetworkRegistry.TargetPoint;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.MathHelper;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Vec3;

public class ItemAmmoHIMARS extends Item {

	public static HIMARSRocket[] itemTypes = new HIMARSRocket[ /* >>> */ 8 /* <<< */ ];

	public static final int SMALL = 0;
	public static final int LARGE = 1;
	public static final int SMALL_HE = 2;
	public static final int SMALL_WP = 3;
	public static final int SMALL_TB = 4;
	public static final int LARGE_TB = 5;
	public static final int SMALL_MINI_NUKE = 6;
	public static final int SMALL_LAVA = 7;

	public ItemAmmoHIMARS() {
		this.setHasSubtypes(true);
		this.setCreativeTab(MainRegistry.weaponTab);
		this.setTextureName(RefStrings.MODID + ":ammo_standard.rocket_he");
		this.setMaxStackSize(1);
		init();
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void getSubItems(Item item, CreativeTabs tab, List list) {
		com.hbm.config.BanItems.addCreative(list, new ItemStack(item, 1, SMALL));
		com.hbm.config.BanItems.addCreative(list, new ItemStack(item, 1, SMALL_HE));
		com.hbm.config.BanItems.addCreative(list, new ItemStack(item, 1, SMALL_WP));
		com.hbm.config.BanItems.addCreative(list, new ItemStack(item, 1, SMALL_TB));
		com.hbm.config.BanItems.addCreative(list, new ItemStack(item, 1, SMALL_LAVA));
		com.hbm.config.BanItems.addCreative(list, new ItemStack(item, 1, SMALL_MINI_NUKE));
		com.hbm.config.BanItems.addCreative(list, new ItemStack(item, 1, LARGE));
		com.hbm.config.BanItems.addCreative(list, new ItemStack(item, 1, LARGE_TB));
	}

	@Override
	public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean bool) {

		String r = EnumChatFormatting.RED + "";
		String y = EnumChatFormatting.YELLOW + "";
		String b = EnumChatFormatting.BLUE + "";

		int type = stack.getItemDamage();
		if(type == SMALL_MINI_NUKE) {
			list.add(y + "Strength: 20");
			list.add(r + "Deals nuclear damage");
			list.add(r + "Destroys blocks");
			return;
		}
		if(type < 0 || type >= itemTypes.length) return;

		int scale = entityScale(type);
		list.add(y + "Entity radius: " + ArtilleryEntityProcessor.SHELL_RADIUS * scale + " blocks");
		list.add(y + "Entity damage: " + scale + "x standard 16-inch shell");
		if(type == SMALL_WP) list.add(r + "Phosphorus splash");
		if(type == SMALL_LAVA) list.add(r + "Creates volcanic lava");
		if(breaksBlocks(type)) list.add(r + "Block damage: " + (scale == 2 ? "100%" : "50%") + " of an HE missile");
		else list.add(b + "Does not destroy blocks");
	}

	@Override
	public String getUnlocalizedName(ItemStack stack) {
		return "item.ammo_himars_" + itemTypes[Math.abs(stack.getItemDamage()) % itemTypes.length].name;
	}

	public abstract class HIMARSRocket {

		public final String name;
		public final ResourceLocation texture;
		public final int amount;
		public final int modelType; /* 0 = sixfold/standard ; 1 = single */

		public HIMARSRocket(String name, String texture, int type) {
			this.name = name;
			this.texture = new ResourceLocation(RefStrings.MODID + ":textures/models/projectiles/" + texture + ".png");
			this.amount = type == 0 ? 6 : 1;
			this.modelType = type;
		}

		public abstract void onImpact(EntityArtilleryRocket rocket, MovingObjectPosition mop);
		public void onUpdate(EntityArtilleryRocket rocket) { }
	}

	private static int entityScale(int type) {
		return type == LARGE || type == LARGE_TB ? 2 : 1;
	}

	private static boolean breaksBlocks(int type) {
		return type != SMALL && type != SMALL_WP;
	}

	private static float terrainStrength(int type) {
		// WGCore partial block damage is proportional to strength squared at a given distance.
		return entityScale(type) == 2 ? EntityMissileGeneric.HE_STRENGTH : (float) (EntityMissileGeneric.HE_STRENGTH / Math.sqrt(2D));
	}

	private static ExplosionVNT standardExplosion(EntityArtilleryRocket rocket, MovingObjectPosition mop, int type) {
		Vec3 vec = Vec3.createVectorHelper(rocket.motionX, rocket.motionY, rocket.motionZ).normalize();
		float strength = breaksBlocks(type) ? terrainStrength(type) : ArtilleryEntityProcessor.SHELL_STRENGTH;
		ExplosionVNT xnt = new ExplosionVNT(rocket.worldObj, mop.hitVec.xCoord - vec.xCoord, mop.hitVec.yCoord - vec.yCoord,
				mop.hitVec.zCoord - vec.zCoord, strength, rocket.getOwnerParty());
		if(breaksBlocks(type)) {
			xnt.setBlockAllocator(new BlockAllocatorStandard(EntityMissileGeneric.HE_RESOLUTION));
			BlockProcessorStandard processor = new BlockProcessorStandard().setNoDrop();
			if(type == SMALL_LAVA) processor.withBlockEffect(new BlockMutatorDebris(ModBlocks.volcanic_lava_block, 0));
			xnt.setBlockProcessor(processor);
		}
		xnt.setEntityProcessor(new ArtilleryEntityProcessor(ArtilleryEntityProcessor.SHELL_STRENGTH,
				ArtilleryEntityProcessor.SHELL_RANGE_MOD, entityScale(type)));
		xnt.setPlayerProcessor(new PlayerProcessorStandard());
		xnt.explode();
		rocket.killAndClear();
		return xnt;
	}

	public static void standardMush(EntityArtilleryRocket rocket, MovingObjectPosition mop, float size) {
		NBTTagCompound data = new NBTTagCompound();
		data.setString("type", "rbmkmush");
		data.setFloat("scale", size);
		PacketThreading.createAllAroundThreadedPacket(new AuxParticlePacketNT(data, mop.hitVec.xCoord, mop.hitVec.yCoord, mop.hitVec.zCoord), new TargetPoint(rocket.dimension, rocket.posX, rocket.posY, rocket.posZ, 250));
	}

	private void init() {
		/* STANDARD ROCKETS */
		this.itemTypes[SMALL] = new HIMARSRocket("standard", "himars_standard",					0) { public void onImpact(EntityArtilleryRocket rocket, MovingObjectPosition mop) { standardExplosion(rocket, mop, SMALL); ExplosionCreator.composeEffect(rocket.worldObj, mop.blockX + 0.5, mop.blockY + 0.5, mop.blockZ + 0.5, 15, 5F, 1F, 45F, 10, 0, 50, 1F, 3F, -2F, 200); }};
		this.itemTypes[SMALL_HE] = new HIMARSRocket("standard_he", "himars_standard_he",		0) { public void onImpact(EntityArtilleryRocket rocket, MovingObjectPosition mop) { standardExplosion(rocket, mop, SMALL_HE); ExplosionCreator.composeEffect(rocket.worldObj, mop.blockX + 0.5, mop.blockY + 0.5, mop.blockZ + 0.5, 15, 5F, 1F, 45F, 10, 16, 50, 1F, 3F, -2F, 200); }};
		this.itemTypes[SMALL_LAVA] = new HIMARSRocket("standard_lava", "himars_standard_lava",	0) { public void onImpact(EntityArtilleryRocket rocket, MovingObjectPosition mop) { standardExplosion(rocket, mop, SMALL_LAVA); }};
		this.itemTypes[LARGE] = new HIMARSRocket("single", "himars_single",						1) { public void onImpact(EntityArtilleryRocket rocket, MovingObjectPosition mop) { standardExplosion(rocket, mop, LARGE); ExplosionCreator.composeEffect(rocket.worldObj, mop.blockX + 0.5, mop.blockY + 0.5, mop.blockZ + 0.5, 30, 6.5F, 2F, 65F, 25, 16, 50, 1.25F, 3F, -2F, 350); }};

		this.itemTypes[SMALL_MINI_NUKE] = new HIMARSRocket("standard_mini_nuke", "himars_standard_mini_nuke", 0) {
			public void onImpact(EntityArtilleryRocket rocket, MovingObjectPosition mop) {
				rocket.killAndClear();
				Vec3 vec = Vec3.createVectorHelper(rocket.motionX, rocket.motionY, rocket.motionZ).normalize();
				ExplosionNukeSmall.explode(rocket.worldObj, mop.hitVec.xCoord - vec.xCoord, mop.hitVec.yCoord - vec.yCoord, mop.hitVec.zCoord - vec.zCoord,rocket.getOwnerParty(), ExplosionNukeSmall.PARAMS_MEDIUM);
			}
		};

		this.itemTypes[SMALL_WP] = new HIMARSRocket("standard_wp", "himars_standard_wp", 0) {
			public void onImpact(EntityArtilleryRocket rocket, MovingObjectPosition mop) {
				rocket.worldObj.playSoundEffect(rocket.posX, rocket.posY, rocket.posZ, "hbm:weapon.explosionMedium", 20.0F, 0.9F + rocket.worldObj.rand.nextFloat() * 0.2F);
				ExplosionVNT blast = standardExplosion(rocket, mop, SMALL_WP);
				float radius = ArtilleryEntityProcessor.SHELL_RADIUS;
				double x = blast.posX, y = blast.posY, z = blast.posZ;
				if(!ItemAmmoArty.canDetonate(rocket.getOwnerParty(), rocket.worldObj, x, y, z)) return;
				ExplosionChaos.igniteAllBlocks(rocket.getOwnerParty(), rocket.worldObj, MathHelper.floor_double(x), MathHelper.floor_double(y), MathHelper.floor_double(z), (int) radius);
				AxisAlignedBB area = AxisAlignedBB.getBoundingBox(x - radius, y - radius, z - radius, x + radius, y + radius, z + radius);
				List<Entity> hit = rocket.worldObj.getEntitiesWithinAABBExcludingEntity(rocket, area);
				for(Entity e : hit) {
					if(e.getDistanceSq(x, y, z) > radius * radius) continue;
					ItemAmmoArty.applyPhosphorus(rocket.getOwnerParty(), e, 30 * 20);
				}
				for(int i = 0; i < 10; i++) {
					NBTTagCompound haze = new NBTTagCompound();
					haze.setString("type", "haze");
					PacketThreading.createAllAroundThreadedPacket(new AuxParticlePacketNT(haze, mop.hitVec.xCoord + rocket.worldObj.rand.nextGaussian() * 15, mop.hitVec.yCoord, mop.hitVec.zCoord + rocket.worldObj.rand.nextGaussian() * 15), new TargetPoint(rocket.dimension, rocket.posX, rocket.posY, rocket.posZ, 150));
				}
				standardMush(rocket, mop, 15);
			}};

		this.itemTypes[SMALL_TB] = new HIMARSRocket("standard_tb", "himars_standard_tb", 0) {
			public void onImpact(EntityArtilleryRocket rocket, MovingObjectPosition mop) {
				rocket.worldObj.playSoundEffect(rocket.posX, rocket.posY, rocket.posZ, "hbm:weapon.explosionMedium", 20.0F, 0.9F + rocket.worldObj.rand.nextFloat() * 0.2F);
				standardExplosion(rocket, mop, SMALL_TB);
				standardMush(rocket, mop, 20);
			}};

		this.itemTypes[LARGE_TB] = new HIMARSRocket("single_tb", "himars_single_tb", 1) {
			public void onImpact(EntityArtilleryRocket rocket, MovingObjectPosition mop) {
				rocket.worldObj.playSoundEffect(rocket.posX, rocket.posY, rocket.posZ, "hbm:weapon.explosionMedium", 20.0F, 0.9F + rocket.worldObj.rand.nextFloat() * 0.2F);
				standardExplosion(rocket, mop, LARGE_TB);
				standardMush(rocket, mop, 35);
			}};
		}
}
