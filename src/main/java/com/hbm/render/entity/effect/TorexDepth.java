package com.hbm.render.entity.effect;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;

import com.hbm.render.shader.Shader;

import net.minecraft.client.renderer.OpenGlHelper;

/** Optional integrations. Resolve symbols once, but never retain a pack, pipeline or texture across frames. */
final class TorexDepth {
	private static Object iris;
	private static Method shadow, pack;
	private static Field optifineShadow;
	private static Terrain terrain;

	static {
		try {
			Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
			iris = api.getMethod("getInstance").invoke(null);
			shadow = api.getMethod("isRenderingShadowPass");
			pack = api.getMethod("isShaderPackInUse");
		} catch(ReflectiveOperationException | LinkageError absent) {
			try {
				optifineShadow = Class.forName("shadersmod.client.Shaders").getField("isShadowPass");
			} catch(ReflectiveOperationException | LinkageError ignored) { }
		}
		try {
			terrain = new Terrain();
		} catch(ReflectiveOperationException | LinkageError ignored) { }
	}

	static boolean shadowPass() {
		try {
			return shadow != null ? (boolean) shadow.invoke(iris) :
					optifineShadow != null && optifineShadow.getBoolean(null);
		} catch(ReflectiveOperationException | LinkageError ignored) {
			return false;
		}
	}

	static void bind(Shader shader) {
		if(!shader.isLoaded()) return;
		shader.setUniform1i("sprite", 0);
		shader.setUniform1i("terrainDepth", 1);
		shader.setUniform1i("useTerrain", 0);
		if(terrain == null) return;
		try {
			int texture = terrain.read(pack != null && (boolean) pack.invoke(iris));
			if(texture <= 0 || !GL11.glIsTexture(texture) ||
					!Float.isFinite(terrain.a) || !Float.isFinite(terrain.b) || terrain.b == 0) return;
			OpenGlHelper.setActiveTexture(GL13.GL_TEXTURE1);
			GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
			shader.setUniform1f("depthA", terrain.a);
			shader.setUniform1f("depthB", terrain.b);
			shader.setUniform1i("useTerrain", 1);
		} catch(ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
			// DH and Iris can be between pipelines during a reload. Keep native depth and retry next frame.
		} finally {
			OpenGlHelper.setActiveTexture(GL13.GL_TEXTURE0);
		}
	}

	private static final class Terrain {
		private final Field configs, textureId, m22, m23;
		private final Method graphics, enabled, value, project;
		private final Object matrix;
		private Method manager, pipeline, compat, depth, projection, zScale, zOffset;
		private float a, b;

		Terrain() throws ReflectiveOperationException {
			String dh = "com.seibel.distanthorizons.";
			configs = Class.forName(dh + "api.DhApi$Delayed").getField("configs");
			graphics = configs.getType().getMethod("graphics");
			enabled = graphics.getReturnType().getMethod("renderingEnabled");
			value = enabled.getReturnType().getMethod("getValue");
			textureId = Class.forName(dh + "core.render.DhApiRenderProxy").getField("activeOpenGlDhDepthTextureId");
			Class<?> mat = Class.forName(dh + "api.objects.math.DhApiMat4f");
			matrix = mat.getConstructor().newInstance();
			m22 = mat.getField("m22");
			m23 = mat.getField("m23");
			project = Class.forName(dh + "core.util.RenderUtil").getMethod("setDhProjectionMatrix", mat, mat);
			if(pack != null) {
				try {
					manager = Class.forName("net.coderbot.iris.Iris").getMethod("getPipelineManager");
					pipeline = manager.getReturnType().getMethod("getPipelineNullable");
					compat = pipeline.getReturnType().getMethod("getDHCompat");
					depth = compat.getReturnType().getMethod("getDepthTexNoTranslucent");
					projection = compat.getReturnType().getMethod("getProjection");
					zScale = projection.getReturnType().getMethod("m22");
					zOffset = projection.getReturnType().getMethod("m32");
				} catch(ReflectiveOperationException | LinkageError unsupported) {
					manager = null;
				}
			}
		}

		int read(boolean shaders) throws ReflectiveOperationException {
			Object config = configs.get(null);
			if(config == null || !Boolean.TRUE.equals(value.invoke(enabled.invoke(graphics.invoke(config))))) return 0;
			if(shaders) {
				// The pack uses Angelica's dhProjection, whose near plane differs from DH's own.
				if(manager == null) return 0;
				Object active = pipeline.invoke(manager.invoke(null));
				if(active == null) return 0;
				Object bridge = compat.invoke(active);
				if(bridge == null) return 0;
				Object mat = projection.invoke(null);
				a = (float) zScale.invoke(mat);
				b = (float) zOffset.invoke(mat);
				return (int) depth.invoke(bridge);
			}
			int texture = textureId.getInt(null);
			if(texture <= 0) return 0;
			// DH overwrites the two clip terms independently of the input matrix.
			project.invoke(null, matrix, matrix);
			a = m22.getFloat(matrix);
			b = m23.getFloat(matrix);
			return texture;
		}
	}
}
