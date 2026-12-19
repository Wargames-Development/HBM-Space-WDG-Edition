#version 120

varying vec4 clip;
varying vec4 tint;
varying vec2 uv;

void main() {
	clip = gl_ModelViewProjectionMatrix * gl_Vertex;
	// Preserve angular size and true view distance for the DH comparison.
	// Beyond Minecraft's far plane only sky-depth fragments can pass LEQUAL.
	gl_Position = vec4(clip.xy, min(clip.z, clip.w), clip.w);
	uv = gl_MultiTexCoord0.xy;
	tint = gl_Color;
}
