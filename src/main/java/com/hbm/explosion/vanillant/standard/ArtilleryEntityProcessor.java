package com.hbm.explosion.vanillant.standard;

import com.hbm.explosion.vanillant.ExplosionVNT;
import net.minecraft.entity.Entity;

/** Keep artillery damage independent of the terrain strength passed to ExplosionVNT. */
public class ArtilleryEntityProcessor extends EntityProcessorCross {
	public static final float SHELL_STRENGTH = 4F;
	public static final float SHELL_RANGE_MOD = 1.6F;
	public static final float SHELL_RADIUS = 2F * SHELL_STRENGTH * SHELL_RANGE_MOD;

	private final float strength;
	private final float scale;

	public ArtilleryEntityProcessor(float strength, float rangeMod, float scale) {
		super(7.5D);
		this.strength = strength;
		this.scale = scale;
		float radius = 2F * strength * rangeMod * scale;
		this.range = (explosion, ignored) -> radius;
		this.damage = this::applyShellDamage;
	}

	@Override
	public float calculateDamage(double distanceScaled, double density, double knockback, float radius) {
		// Scale after integer rounding so both hits double at the same relative distance.
		return super.calculateDamage(distanceScaled, density, knockback, radius / scale) * scale;
	}

	private void applyShellDamage(ExplosionVNT explosion, Entity entity, double distanceScaled) {
		if(entity == null || !entity.isEntityAlive() || distanceScaled > 1.0D) return;
		float base = super.calculateDamage(distanceScaled, 1D, 1D - distanceScaled, strength);
		attackEntity(entity, explosion, base * 4F * scale);
	}
}
