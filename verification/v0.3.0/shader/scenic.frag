#ifdef GL_ES
#define LOWP lowp
#define MED mediump
#define HIGH highp
precision mediump float;
#else
#define MED
#define LOWP
#define HIGH
#endif

#if defined(specularTextureFlag) || defined(specularColorFlag)
#define specularFlag
#endif

#ifdef normalFlag
varying vec3 v_normal;
#endif //normalFlag

#if defined(colorFlag)
varying vec4 v_color;
#endif

#ifdef blendedFlag
varying float v_opacity;
#ifdef alphaTestFlag
varying float v_alphaTest;
#endif //alphaTestFlag
#endif //blendedFlag

#if defined(diffuseTextureFlag) || defined(specularTextureFlag) || defined(emissiveTextureFlag)
#define textureFlag
#endif

#ifdef diffuseTextureFlag
varying MED vec2 v_diffuseUV;
#endif

#ifdef specularTextureFlag
varying MED vec2 v_specularUV;
#endif

#ifdef emissiveTextureFlag
varying MED vec2 v_emissiveUV;
#endif

#ifdef diffuseColorFlag
uniform vec4 u_diffuseColor;
#endif

#ifdef diffuseTextureFlag
uniform sampler2D u_diffuseTexture;
#endif

#ifdef specularColorFlag
uniform vec4 u_specularColor;
#endif

#ifdef specularTextureFlag
uniform sampler2D u_specularTexture;
#endif

#ifdef normalTextureFlag
uniform sampler2D u_normalTexture;
#endif

#ifdef emissiveColorFlag
uniform vec4 u_emissiveColor;
#endif

#ifdef emissiveTextureFlag
uniform sampler2D u_emissiveTexture;
#endif

#ifdef lightingFlag
varying vec3 v_lightDiffuse;

#if	defined(ambientLightFlag) || defined(ambientCubemapFlag) || defined(sphericalHarmonicsFlag)
#define ambientFlag
#endif //ambientFlag

#ifdef specularFlag
varying vec3 v_lightSpecular;
#endif //specularFlag

#ifdef shadowMapFlag
uniform sampler2D u_shadowTexture;
uniform float u_shadowPCFOffset;
varying vec3 v_shadowMapUv;
#define separateAmbientFlag

float getShadowness(vec2 offset)
{
    const vec4 bitShifts = vec4(1.0, 1.0 / 255.0, 1.0 / 65025.0, 1.0 / 16581375.0);
    return step(v_shadowMapUv.z - 0.0009, dot(texture2D(u_shadowTexture, v_shadowMapUv.xy + offset), bitShifts));//+(1.0/255.0));
}

float getShadow()
{
    if (v_shadowMapUv.x < 0.0 || v_shadowMapUv.x > 1.0 || v_shadowMapUv.y < 0.0 || v_shadowMapUv.y > 1.0 || v_shadowMapUv.z > 1.0) return 1.0;
	return (//getShadowness(vec2(0,0)) +
			getShadowness(vec2(u_shadowPCFOffset, u_shadowPCFOffset)) +
			getShadowness(vec2(-u_shadowPCFOffset, u_shadowPCFOffset)) +
			getShadowness(vec2(u_shadowPCFOffset, -u_shadowPCFOffset)) +
			getShadowness(vec2(-u_shadowPCFOffset, -u_shadowPCFOffset))) * 0.25;
}
#endif //shadowMapFlag

#if defined(ambientFlag) && defined(separateAmbientFlag)
varying vec3 v_ambientLight;
#endif //separateAmbientFlag

#endif //lightingFlag

#ifdef fogFlag
uniform vec4 u_fogColor;
varying float v_fog;
#endif // fogFlag

#ifdef journeySurfaceFlag
// Modern GLES devices keep grain stable with fragment high precision;
// older GLES2 implementations retain their supported mediump fallback.
#ifdef GL_ES
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#endif
#endif
varying vec3 v_journeyPosition;
uniform vec3 u_journeyScene; // bounded seconds, world-origin phase, wetness
uniform float u_journeySurface;

float journeyHash(vec2 cell) {
    vec3 p = fract(vec3(mod(cell, 128.0).xyx) * vec3(0.1031, 0.11369, 0.13787));
    p += dot(p, p.yzx + 19.19);
    return fract((p.x + p.y) * p.z);
}

float journeyNoise(vec2 p) {
    vec2 cell = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(journeyHash(cell), journeyHash(cell + vec2(1.0, 0.0)), f.x),
               mix(journeyHash(cell + vec2(0.0, 1.0)), journeyHash(cell + vec2(1.0, 1.0)), f.x), f.y);
}

float journeyJoint(vec2 p) {
    vec2 edges = min(fract(p), 1.0 - fract(p));
    return 1.0 - smoothstep(0.018, 0.045, min(edges.x, edges.y));
}

vec3 journeySurface(vec3 base) {
    // Every spatial frequency below divides this period. Hash cells
    // are themselves periodic, so both rebasing and period edges join.
    vec3 p = v_journeyPosition;
    p.z += u_journeyScene.y;
    p.xz = mod(p.xz, 1024.0);
    float depth = 1.0 / gl_FragCoord.w;
    float fine = 1.0 - smoothstep(24.0, 74.0, depth);
    float medium = 1.0 - smoothstep(55.0, 135.0, depth);
    float wet = u_journeyScene.z;
    float result = 1.0;
    if (u_journeySurface < 1.5) {
        float patch = journeyNoise(p.xz * 0.125);
        float wear = journeyNoise(p.xz * vec2(2.0, 0.125));
        float grain = journeyNoise(p.xz * 8.0);
        result += (patch - 0.5) * 0.10 + (wear - 0.5) * 0.045 * medium;
        result += (grain - 0.5) * 0.08 * fine;
        result *= 1.0 - wet * (0.12 + 0.13 * patch);
    } else if (u_journeySurface < 2.5) {
        float growth = journeyNoise(p.xz * 0.125);
        float tufts = journeyNoise(p.xz * 0.5);
        result += (growth - 0.5) * 0.19 + (tufts - 0.5) * 0.10 * medium;
        result += (journeyNoise(p.xz * 4.0) - 0.5) * 0.055 * fine;
        base = mix(base, base * vec3(1.035, 1.0, 0.94), growth * 0.5);
        result *= 1.0 - wet * 0.045;
    } else if (u_journeySurface < 3.5) {
        vec2 tiles = p.xz * 0.5;
        tiles.x += mod(floor(tiles.y), 2.0) * 0.5;
        result += (journeyNoise(p.xz * 2.0) - 0.5) * 0.06 * fine;
        result -= journeyJoint(tiles) * 0.12 * medium;
        result *= 1.0 - wet * 0.09;
    } else if (u_journeySurface < 4.5) {
        float t = u_journeyScene.x;
        float current = journeyNoise(p.xz * 0.5 + vec2(t * 0.125, 0.0));
        float ripple = sin(p.z * 1.5707963268 + p.x * 0.3926990817
                         - t * 0.3926990817 + (current - 0.5) * 4.0);
        float breaks = journeyNoise(p.xz * vec2(0.5, 2.0) + vec2(t * 0.125, 0.0));
        result += (current - 0.5) * 0.10 + ripple * 0.022 * medium;
        float glint = smoothstep(0.82, 0.98, ripple) * smoothstep(0.32, 0.72, breaks);
        base += vec3(0.035, 0.047, 0.055) * glint * medium;
    } else if (u_journeySurface < 5.5) {
        vec2 courses = p.xz * 2.0;
        courses.y += mod(floor(courses.x), 2.0) * 0.5;
        result += (journeyNoise(p.xz * 2.0) - 0.5) * 0.10 * medium;
        result -= journeyJoint(courses) * 0.13 * fine;
        result *= 1.0 - wet * 0.06;
    } else {
        float ridges = journeyNoise(vec2((p.x + p.z) * 8.0, p.y * 0.5));
        result += (ridges - 0.5) * 0.24 * medium;
        result += (journeyNoise(vec2((p.x + p.z) * 16.0, p.y * 2.0)) - 0.5) * 0.05 * fine;
    }
    return max(vec3(0.0), base * result);
}
#endif

void main() {
	#if defined(normalFlag)
		vec3 normal = v_normal;
	#endif // normalFlag

	#if defined(diffuseTextureFlag) && defined(diffuseColorFlag) && defined(colorFlag)
		vec4 diffuse = texture2D(u_diffuseTexture, v_diffuseUV) * u_diffuseColor * v_color;
	#elif defined(diffuseTextureFlag) && defined(diffuseColorFlag)
		vec4 diffuse = texture2D(u_diffuseTexture, v_diffuseUV) * u_diffuseColor;
	#elif defined(diffuseTextureFlag) && defined(colorFlag)
		vec4 diffuse = texture2D(u_diffuseTexture, v_diffuseUV) * v_color;
	#elif defined(diffuseTextureFlag)
		vec4 diffuse = texture2D(u_diffuseTexture, v_diffuseUV);
	#elif defined(diffuseColorFlag) && defined(colorFlag)
		vec4 diffuse = u_diffuseColor * v_color;
	#elif defined(diffuseColorFlag)
		vec4 diffuse = u_diffuseColor;
	#elif defined(colorFlag)
		vec4 diffuse = v_color;
	#else
		vec4 diffuse = vec4(1.0);
	#endif

#ifdef journeySurfaceFlag
diffuse.rgb = journeySurface(diffuse.rgb);
#endif
	#if defined(emissiveTextureFlag) && defined(emissiveColorFlag)

		vec4 emissive = texture2D(u_emissiveTexture, v_emissiveUV) * u_emissiveColor;
	#elif defined(emissiveTextureFlag)
		vec4 emissive = texture2D(u_emissiveTexture, v_emissiveUV);
	#elif defined(emissiveColorFlag)
		vec4 emissive = u_emissiveColor;
	#else
		vec4 emissive = vec4(0.0);
	#endif

	#if (!defined(lightingFlag))
		gl_FragColor.rgb = diffuse.rgb + emissive.rgb;
	#elif (!defined(specularFlag))
		#if defined(ambientFlag) && defined(separateAmbientFlag)
			#ifdef shadowMapFlag
				gl_FragColor.rgb = (diffuse.rgb * (v_ambientLight + getShadow() * v_lightDiffuse)) + emissive.rgb;
				//gl_FragColor.rgb = texture2D(u_shadowTexture, v_shadowMapUv.xy);
			#else
				gl_FragColor.rgb = (diffuse.rgb * (v_ambientLight + v_lightDiffuse)) + emissive.rgb;
			#endif //shadowMapFlag
		#else
			#ifdef shadowMapFlag
				gl_FragColor.rgb = getShadow() * (diffuse.rgb * v_lightDiffuse) + emissive.rgb;
			#else
				gl_FragColor.rgb = (diffuse.rgb * v_lightDiffuse) + emissive.rgb;
			#endif //shadowMapFlag
		#endif
	#else
		#if defined(specularTextureFlag) && defined(specularColorFlag)
			vec3 specular = texture2D(u_specularTexture, v_specularUV).rgb * u_specularColor.rgb * v_lightSpecular;
		#elif defined(specularTextureFlag)
			vec3 specular = texture2D(u_specularTexture, v_specularUV).rgb * v_lightSpecular;
		#elif defined(specularColorFlag)
			vec3 specular = u_specularColor.rgb * v_lightSpecular;
		#else
			vec3 specular = v_lightSpecular;
		#endif

		#if defined(ambientFlag) && defined(separateAmbientFlag)
			#ifdef shadowMapFlag
			gl_FragColor.rgb = (diffuse.rgb * (getShadow() * v_lightDiffuse + v_ambientLight)) + specular + emissive.rgb;
				//gl_FragColor.rgb = texture2D(u_shadowTexture, v_shadowMapUv.xy);
			#else
				gl_FragColor.rgb = (diffuse.rgb * (v_lightDiffuse + v_ambientLight)) + specular + emissive.rgb;
			#endif //shadowMapFlag
		#else
			#ifdef shadowMapFlag
				gl_FragColor.rgb = getShadow() * ((diffuse.rgb * v_lightDiffuse) + specular) + emissive.rgb;
			#else
				gl_FragColor.rgb = (diffuse.rgb * v_lightDiffuse) + specular + emissive.rgb;
			#endif //shadowMapFlag
		#endif
	#endif //lightingFlag

	#ifdef fogFlag
		gl_FragColor.rgb = mix(gl_FragColor.rgb, u_fogColor.rgb, smoothstep(90.0, 225.0, 1.0 / gl_FragCoord.w));
	#endif // end fogFlag

	#ifdef blendedFlag
		gl_FragColor.a = diffuse.a * v_opacity;
		#ifdef alphaTestFlag
			if (gl_FragColor.a <= v_alphaTest)
				discard;
		#endif
	#else
		gl_FragColor.a = 1.0;
	#endif

}
