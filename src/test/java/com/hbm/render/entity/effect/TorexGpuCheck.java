package com.hbm.render.entity.effect;

import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Paths;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.Pbuffer;
import org.lwjgl.opengl.PixelFormat;
import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL20.*;

/** Run explicitly with LWJGL 2 natives. Ordinary JUnit runs don't require a graphics context. */
public final class TorexGpuCheck {
	public static void main(String[] args) throws Exception {
		Pbuffer buffer = new Pbuffer(16, 16, new PixelFormat().withDepthBits(24), null, null);
		try {
			buffer.makeCurrent();
			System.out.println(glGetString(GL_RENDERER));
			int program = glCreateProgram();
			attach(program, GL_VERTEX_SHADER, "vert");
			attach(program, GL_FRAGMENT_SHADER, "frag");
			glLinkProgram(program);
			if(glGetProgrami(program, GL_LINK_STATUS) == 0) throw new AssertionError(glGetProgramInfoLog(program, 4096));
			glUseProgram(program);
			glUniform1i(glGetUniformLocation(program, "sprite"), 0);
			glUniform1i(glGetUniformLocation(program, "terrainDepth"), 1);
			glViewport(0, 0, 16, 16);
			glMatrixMode(GL_PROJECTION);
			glLoadIdentity();
			glFrustum(-1, 1, -1, 1, 1, 64);
			glMatrixMode(GL_MODELVIEW);
			glLoadIdentity();
			glEnable(GL_DEPTH_TEST);
			glDepthFunc(GL_LEQUAL);
			texture(GL13.GL_TEXTURE0, 255);
			texture(GL13.GL_TEXTURE1, 128);
			GL13.glActiveTexture(GL13.GL_TEXTURE0);
			check(2048, 1, true, "beyond native far plane");
			check(2048, 0.8, false, "native obstruction");
			check(-2048, 1, false, "behind camera");
			glUniform1i(glGetUniformLocation(program, "useTerrain"), 1);
			// Forward depth = 1 - 128 / distance. A half-depth texel represents terrain at ~256.
			glUniform1f(glGetUniformLocation(program, "depthA"), -1);
			glUniform1f(glGetUniformLocation(program, "depthB"), -256);
			check(2048, 1, false, "DH obstruction");
			check(180, 1, true, "in front of DH");
			glUniform1f(glGetUniformLocation(program, "depthA"), 0);
			glUniform1f(glGetUniformLocation(program, "depthB"), 128);
			check(2048, 1, false, "reversed depth obstruction");
			check(180, 1, true, "reversed depth foreground");
			if(glGetError() != GL_NO_ERROR) throw new AssertionError("GL error");
			System.out.println("Torex GPU checks passed");
		} finally {
			buffer.destroy();
		}
	}

	private static void attach(int program, int type, String extension) throws Exception {
		int shader = glCreateShader(type);
		glShaderSource(shader, new String(Files.readAllBytes(Paths.get("src/main/resources/assets/hbm/shaders/torex." + extension)), "UTF-8"));
		glCompileShader(shader);
		if(glGetShaderi(shader, GL_COMPILE_STATUS) == 0) throw new AssertionError(glGetShaderInfoLog(shader, 4096));
		glAttachShader(program, shader);
	}

	private static void texture(int unit, int shade) {
		GL13.glActiveTexture(unit);
		glBindTexture(GL_TEXTURE_2D, glGenTextures());
		glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
		ByteBuffer pixel = BufferUtils.createByteBuffer(4);
		pixel.put(0, (byte) shade).put(3, (byte) 255);
		glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, 1, 1, 0, GL_RGBA, GL_UNSIGNED_BYTE, pixel);
	}

	private static void check(double distance, double depth, boolean expected, String label) {
		glClearDepth(depth);
		glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
		glColor4f(1, 1, 1, 1);
		glBegin(GL_QUADS);
		glVertex3d(-distance, -distance, -distance);
		glVertex3d(distance, -distance, -distance);
		glVertex3d(distance, distance, -distance);
		glVertex3d(-distance, distance, -distance);
		glEnd();
		ByteBuffer pixel = BufferUtils.createByteBuffer(4);
		glReadPixels(8, 8, 1, 1, GL_RGBA, GL_UNSIGNED_BYTE, pixel);
		if((pixel.get(0) != 0) != expected) throw new AssertionError(label);
	}
}
