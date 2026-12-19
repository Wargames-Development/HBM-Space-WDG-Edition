package com.hbm.render.entity.effect;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class TorexLodTest {
	private static TorexLod cloud(int age) {
		return new TorexLod(0, 80, 0, 1.5F, 0, false, 4096, age);
	}

	private static List<double[]> sample(TorexLod cloud, double distance) {
		List<double[]> points = new ArrayList<>();
		cloud.emit(distance, 0, (x, y, z, size, r, g, b, a) -> {
			assertTrue(Double.isFinite(x + y + z + size));
			assertTrue(size > 0 && a >= 0 && a <= 1);
			points.add(new double[] {x, y, z, size, r, g, b, a});
		});
		return points;
	}

	@Test
	public void reducesWorkWithDistanceWithoutReseeding() {
		TorexLod cloud = cloud(500);
		List<double[]> medium = sample(cloud, 500);
		List<double[]> far = sample(cloud, 1200);
		List<double[]> horizon = sample(cloud, 3000);
		assertTrue(medium.size() > far.size() && far.size() > horizon.size());
		assertTrue(horizon.size() <= 64);
		for(double[] puff : horizon) {
			assertTrue(medium.stream().anyMatch(p -> p[0] == puff[0] && p[1] == puff[1] && p[2] == puff[2]));
		}
	}

	@Test
	public void fadeAndConvectionFollowEntityLifetime() {
		TorexLod cloud = cloud(0);
		assertEquals(1350, cloud.lifetime);
		assertEquals(1, cloud.opacity(1000, 0), 0);
		assertEquals(0.5, cloud.opacity(4064, 0), 0);
		assertTrue(sample(cloud, 4096).isEmpty());
		assertTrue(cloud.height(50) < cloud.height(400));
		assertEquals(cloud.height(675), cloud.height(1300), 0);
		cloud.age = 1200;
		assertEquals(150 / 337.5, cloud.opacity(1000, 0), 0.0001);
		cloud.age = cloud.lifetime;
		assertTrue(sample(cloud, 1000).isEmpty());
	}

	@Test
	public void shockAndVacuumHaveDifferentSilhouettes() {
		double[] shock = sample(cloud(80), 2500).get(0);
		assertEquals(180, Math.hypot(shock[0], shock[2]), 0.0001);
		TorexLod vacuum = new TorexLod(0, 0, 0, 1.5F, 0, true, 4096, 80);
		assertTrue(sample(vacuum, 2500).stream().allMatch(p -> Math.hypot(p[0], p[2]) < 60));
	}

	@Test
	public void preservesVariantColorsAndScale() {
		double[] normal = sample(cloud(210), 500).get(1);
		double[] bale = sample(new TorexLod(0, 0, 0, 1.5F, 1, false, 4096, 210), 500).get(1);
		assertTrue(normal[4] > normal[5]);
		assertTrue(bale[5] > bale[4]);
		TorexLod anti = new TorexLod(0, 0, 0, 5F, 2, false, 4096, 210);
		assertTrue(sample(anti, 500).get(1)[3] > normal[3]);
		assertEquals(4500, anti.lifetime);
	}
}
