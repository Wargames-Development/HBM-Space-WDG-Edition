#version 120

uniform sampler2D sprite;
uniform sampler2D terrainDepth;
uniform bool useTerrain;
uniform float depthA;
uniform float depthB;
varying vec4 clip;
varying vec4 tint;
varying vec2 uv;

void main() {
	if (clip.w <= 0.0) discard;
	if (useTerrain) {
		float z = depthB / clip.w - depthA;
		bool reverseZ = depthB > 0.0;
		if (!reverseZ) z = z * 0.5 + 0.5;
		float terrain = texture2D(terrainDepth, clip.xy / clip.w * 0.5 + 0.5).r;
		if (reverseZ ? z < terrain - 0.000001 : z > terrain + 0.000001) discard;
	}
	gl_FragColor = texture2D(sprite, uv) * tint;
}
