package com.hbm.render.entity.effect;

import java.awt.Color;

/** Stateless samples of the Torex silhouette. No world, height map or particle simulation required. */
final class TorexLod {
	interface Sprites {
		void puff(double x, double y, double z, double size, float r, float g, float b, float alpha);
	}

	final double x, y, z;
	final int lifetime, range, variant;
	final float scale;
	final boolean vacuum;
	int age;
	boolean drawn;

	TorexLod(double x, double y, double z, float scale, int variant, boolean vacuum, int range, int age) {
		this.x = x;
		this.y = y;
		this.z = z;
		this.scale = scale;
		this.variant = variant;
		this.vacuum = vacuum;
		this.range = range;
		this.lifetime = (int) (900 * scale);
		this.age = age;
	}

	float opacity(double distance, float partial) {
		double fade = (lifetime - age - partial) / (lifetime * 0.25);
		return (float) Math.max(0, Math.min(1, Math.min(fade, (range - distance) / 64)));
	}

	double height(double t) {
		// Convection slows at a quarter of the lifetime and stops halfway through.
		double slow = lifetime * 0.25;
		double elapsed = Math.min(t, 2 * slow);
		double decel = Math.max(0, elapsed - slow);
		return scale * (3 + 0.1 * (elapsed - decel * decel / (2 * slow)));
	}

	// A golden-angle sequence keeps the lower-detail samples in place across LOD changes.
	private static final double ANGLE = 2.399963229728653;
	void emit(double distance, float partial, Sprites out) {
		double t = age + partial;
		float alpha = opacity(distance, partial);
		if(alpha <= 0) return;
		int detail = distance < 768 ? 4 : distance < 2048 ? 2 : 1;
		double h = height(t);
		double radius = scale * 2 + h * 0.44;
		double width = radius * (0.36 + 0.26 / detail);
		float heat = (float) Math.exp(-t / 180);
		if(vacuum) {
			double size = scale * (3 + Math.min(t, 40) * 0.65 + t * 0.04);
			for(int i = 0; i < 20 * detail; i++) {
				double a = i * ANGLE;
				double r = size * Math.sqrt((i * 0.754877666) % 1);
				out.puff(Math.cos(a) * r, Math.sin(a * 3) * r, Math.sin(a) * r,
						size * 0.65, 1, 0.16F + heat * 0.6F, 0.1F, alpha * (float) Math.max(0, 1 - t / 800));
			}
			return;
		}

		if(t < 200) {
			double shock = Math.min(t, 150) * 2.25;
			for(int i = 0; i < 32 * detail; i++) {
				double a = i * ANGLE;
				out.puff(Math.cos(a) * shock, 2, Math.sin(a) * shock, 8 + shock * 0.13 / detail,
						0.59F, 0.55F, 0.49F, alpha * 0.55F * (float) Math.min(1, (200 - t) / 50));
			}
		}

		for(int i = 0; i < 10 * detail; i++) {
			double u = (i * 0.618033989) % 1;
			double a = i * ANGLE + t * 0.003;
			double r = radius * (0.13 + 0.38 * Math.pow(1 - u, 8));
			smoke(out, a, r, h * u, width * (0.75 + Math.pow(1 - u, 6)), heat * (float) (u * u), alpha);
		}
		for(int i = 0; i < 24 * detail; i++) {
			double a = i * ANGLE;
			double roll = a * 2.37 + Math.min(t, lifetime * 0.5) * 0.018;
			double r = radius * (0.64 + 0.30 * Math.cos(roll));
			smoke(out, a, r, h + radius * 0.22 * Math.sin(roll), width, heat, alpha);
		}
		if(t > 195 && t < 1000) {
			float mist = (float) Math.min(1, Math.min((t - 195) / 50, (1000 - t) / 100));
			for(int i = 0; i < 24 * detail; i++) {
				double a = i * ANGLE;
				out.puff(Math.cos(a) * radius * 2, h - scale * 3, Math.sin(a) * radius * 2,
						width * 0.6, 1, 1, 1, 0.18F * mist * alpha);
			}
		}
	}

	private void smoke(Sprites out, double a, double radius, double y, double size, float heat, float alpha) {
		float shade = (float) (0.25 + Math.sin(a * 7) * 0.075);
		float r = shade + heat * 0.75F, g = shade + heat * 0.42F, b = shade * (1 - heat);
		if(variant == 1) {
			r = shade + heat * 0.22F;
			g = shade + heat * 0.75F;
		} else if(variant == 2) {
			int rgb = Color.HSBtoRGB((float) (a / (2 * Math.PI)), 1, 1);
			r = ((rgb >> 16) & 255) / 255F;
			g = ((rgb >> 8) & 255) / 255F;
			b = (rgb & 255) / 255F;
		}
		out.puff(Math.cos(a) * radius, y, Math.sin(a) * radius, size, r, g, b, alpha * 0.85F);
	}
}
