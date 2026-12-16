package com.hbm.config;

import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;

public class WeaponConfig {
	
	public static int ciwsHitrate = 50;
	public static int artyRange = 3000;
	public static int himarsRange = 5000;
	public static int himarsReloadTime = 10;
	public static int himarsCraneReloadTime = 20 * 30;
	public static int artyReloadTime = 40;

	public static boolean dropCell = true;
	public static boolean dropSing = true;
	public static boolean dropStar = true;
	public static boolean dropCrys = true;
	public static boolean dropDead = true;

	public static boolean linearAnimations = false;
	
	public static void loadFromConfig(Configuration config) {

		final String CATEGORY_MISSILE = CommonConfig.CATEGORY_MISSILE;
		Property propCiwsHitrate = config.get(CATEGORY_MISSILE, "7.03_ciwsAccuracy", 50);
		propCiwsHitrate.comment = "Additional modifier for CIWS accuracy";
		ciwsHitrate = propCiwsHitrate.getInt();

		final String CATEGORY_WEAPONS = CommonConfig.CATEGORY_WEAPONS;
		artyRange = CommonConfig.createConfigInt(config, CATEGORY_WEAPONS, "18.01_artyRange", "Maximum targeting range of the artillery turret in blocks.", 3000, 1, Integer.MAX_VALUE);
		himarsRange = CommonConfig.createConfigInt(config, CATEGORY_WEAPONS, "18.02_himarsRange", "Maximum targeting range of the HIMARS turret in blocks.", 5000, 1, Integer.MAX_VALUE);
		himarsReloadTime = CommonConfig.createConfigInt(config, CATEGORY_WEAPONS, "18.03_himarsReloadTime", "Reload time of the HIMARS turret in ticks.", 10, 1, Integer.MAX_VALUE);
		artyReloadTime = CommonConfig.createConfigInt(config, CATEGORY_WEAPONS, "18.04_artyReloadTime", "Reload time of the artillery turret in ticks.", 40, 1, Integer.MAX_VALUE);
		himarsCraneReloadTime = CommonConfig.createConfigInt(config, CATEGORY_WEAPONS, "18.05_himarsCraneReloadTime", "Time in ticks for the HIMARS crane to complete a load or unload cycle.", 20 * 30, 1, Integer.MAX_VALUE);

		final String CATEGORY_DROPS = CommonConfig.CATEGORY_DROPS;
		dropCell = CommonConfig.createConfigBool(config, CATEGORY_DROPS, "10.00_dropCell", "Whether antimatter cells should explode when dropped", true);
		dropSing = CommonConfig.createConfigBool(config, CATEGORY_DROPS, "10.01_dropBHole", "Whether singularities and black holes should spawn when dropped", true);
		dropStar = CommonConfig.createConfigBool(config, CATEGORY_DROPS, "10.02_dropStar", "Whether rigged star blaster cells should explode when dropped", true);
		dropCrys = CommonConfig.createConfigBool(config, CATEGORY_DROPS, "10.04_dropCrys", "Whether xen crystals should move blocks when dropped", true);
		dropDead = CommonConfig.createConfigBool(config, CATEGORY_DROPS, "10.05_dropDead", "Whether dead man's explosives should explode when dropped", true);

		linearAnimations = CommonConfig.createConfigBool(config, CATEGORY_WEAPONS, "18.00_linearAnimations", "Should heavily stylised weapon animations be replaced with more conventional ones?", false);

	}
}
