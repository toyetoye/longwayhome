package com.sprocky.longwayhome.core;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.g3d.Attribute;
import com.badlogic.gdx.graphics.g3d.Attributes;
import com.badlogic.gdx.graphics.g3d.Renderable;
import com.badlogic.gdx.graphics.g3d.Shader;
import com.badlogic.gdx.graphics.g3d.attributes.FloatAttribute;
import com.badlogic.gdx.graphics.g3d.shaders.BaseShader;
import com.badlogic.gdx.graphics.g3d.shaders.DefaultShader;
import com.badlogic.gdx.graphics.g3d.shaders.DepthShader;
import com.badlogic.gdx.graphics.g3d.shaders.BaseShader.GlobalSetter;
import com.badlogic.gdx.graphics.g3d.shaders.BaseShader.LocalSetter;
import com.badlogic.gdx.graphics.g3d.shaders.DefaultShader.Config;
import com.badlogic.gdx.graphics.g3d.utils.DefaultShaderProvider;
import com.badlogic.gdx.graphics.g3d.utils.DepthShaderProvider;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import java.util.function.Supplier;

public final class ScenicShaderProvider extends DefaultShaderProvider {
   public static final float ASPHALT = 1.0F;
   public static final float GRASS = 2.0F;
   public static final float PAVEMENT = 3.0F;
   public static final float WATER = 4.0F;
   public static final float ROOF = 5.0F;
   public static final float BARK = 6.0F;
   private static final double PATTERN_PERIOD = 1024.0;
   private float sceneTime;
   private float originPhase;
   private float wetness;
   private float fogStart = 90.0F;
   private float fogEnd = 225.0F;
   private final float[] skyFill = new float[]{0.4F, 0.58F, 0.9F};
   private final float[] groundFill = new float[]{0.26F, 0.25F, 0.17F};
   private final float[] horizon = new float[]{2.2F, 2.6F, 2.9F};
   private final float[] zenith = new float[]{0.8F, 1.4F, 2.8F};
   private float exposure = 0.25F;
   private float emissiveGain = 1.0F;
   private final Config fallback;
   private boolean useFallback;
   private RoadBend bend;
   private final float[] straightKnots = straight();
   private static final String LIT_VERTEX = "attribute vec3 a_position;\nattribute vec3 a_normal;\nuniform mat4 u_projViewTrans;\nuniform mat4 u_worldTrans;\nuniform mat3 u_normalMatrix;\nvarying vec3 v_normal;\nvarying vec3 v_worldPos;\n#ifdef shadowMapFlag\nuniform mat4 u_shadowMapProjViewTrans;\nvarying vec3 v_shadowMapUv;\n#endif\n#ifdef diffuseTextureFlag\nattribute vec2 a_texCoord0;\nuniform vec4 u_diffuseUVTransform;\nvarying vec2 v_diffuseUV;\n#endif\n\n"
      + RoadBend.GLSL
      + "void main() {\n    #ifdef diffuseTextureFlag\n    v_diffuseUV = u_diffuseUVTransform.xy + a_texCoord0 * u_diffuseUVTransform.zw;\n    #endif\n    vec4 pos = u_worldTrans * vec4(a_position, 1.0);\n    // Grain, fog and the headlamp are worked out from where a point is along the\n    // road; it is then laid out along the road's bends, and its normal turned with it.\n    v_worldPos = pos.xyz;\n    vec2 journeyTurn; pos.xyz = journeyBend(pos.xyz, journeyTurn);\n    vec3 journeyNormal = normalize(u_normalMatrix * a_normal);\n    v_normal = vec3(journeyNormal.x * journeyTurn.y + journeyNormal.z * journeyTurn.x, journeyNormal.y, journeyNormal.z * journeyTurn.y - journeyNormal.x * journeyTurn.x);\n    #ifdef shadowMapFlag\n    // Look the shadow up a little way out along the normal (about two texels\n    // of the shadow map). Walls and panels that the sun only grazes then stop shadowing\n    // themselves in stripes, without a depth bias large enough to detach shadows.\n    vec4 spos = u_shadowMapProjViewTrans * vec4(pos.xyz + v_normal * 0.18, 1.0);\n    // Depth is passed through unclamped and clamped per pixel instead. libGDX's\n    // default clamps it per vertex, which bends the interpolated depth across any\n    // triangle that reaches past the shadow range. The road is one such triangle\n    // pair hundreds of units long, so with the sun along the road its surface\n    // lost the shadows of everything standing on it, the hero car included.\n    v_shadowMapUv = (spos.xyz / spos.w) * 0.5 + 0.5;\n    #endif\n    gl_Position = u_projViewTrans * pos;\n}\n";
   private static final String LIT_FRAGMENT_HEAD = "// Modern GLES devices keep world-space grain stable with fragment high\n// precision; older GLES2 implementations use their mediump fallback.\n#ifdef GL_ES\n#ifdef GL_FRAGMENT_PRECISION_HIGH\nprecision highp float;\n#else\nprecision mediump float;\n#endif\n#endif\n\n#define journeyLitFlag\nvarying vec3 v_normal;\nvarying vec3 v_worldPos;\nuniform vec4 u_cameraPosition;\nuniform vec3 u_journeyScene; // bounded seconds, world-origin phase, wetness\nuniform vec3 u_journeySky;\nuniform vec3 u_journeyGround;\nuniform vec3 u_journeyHorizon;\nuniform vec3 u_journeyZenith;\nuniform vec2 u_journeyTone;  // exposure, emissive gain\nuniform float u_journeySurface;\n\n#ifdef diffuseColorFlag\nuniform vec4 u_diffuseColor;\n#endif\n#ifdef diffuseTextureFlag\nuniform sampler2D u_diffuseTexture;\nvarying vec2 v_diffuseUV;\n#endif\n#ifdef specularColorFlag\nuniform vec4 u_specularColor;\n#endif\n#ifdef shininessFlag\nuniform float u_shininess;\n#endif\n#ifdef emissiveColorFlag\nuniform vec4 u_emissiveColor;\n#endif\n#ifdef fogFlag\nuniform vec4 u_fogColor;\nuniform vec2 u_journeyFog; // view distance where haze starts and where it is complete\n#endif\n\n#ifdef lightingFlag\n#if numDirectionalLights > 0\nstruct DirectionalLight { vec3 color; vec3 direction; };\nuniform DirectionalLight u_dirLights[numDirectionalLights];\n#endif\n#if numPointLights > 0\nstruct PointLight { vec3 color; vec3 position; };\nuniform PointLight u_pointLights[numPointLights];\n#endif\n#ifdef shadowMapFlag\nuniform sampler2D u_shadowTexture;\nuniform float u_shadowPCFOffset;\nvarying vec3 v_shadowMapUv;\n\nfloat journeyShadowTap(vec2 uv, float depth) {\n    const vec4 bitShifts = vec4(1.0, 1.0 / 255.0, 1.0 / 65025.0, 1.0 / 16581375.0);\n    return step(depth, dot(texture2D(u_shadowTexture, uv), bitShifts));\n}\n\n// 3x3 tent filter, one shadow texel apart: a soft edge instead of a stair-step.\nfloat journeyShadow(float facing) {\n    vec2 uv = v_shadowMapUv.xy;\n    vec2 border = min(uv, 1.0 - uv);\n    float inside = smoothstep(0.0, 0.035, min(border.x, border.y));\n    if (inside <= 0.0) return 1.0;\n    // Packed colour depth ignores polygon offset; bias more on grazing faces.\n    float depth = min(v_shadowMapUv.z, 0.998) - (0.0006 + 0.0024 * (1.0 - facing));\n    float t = u_shadowPCFOffset * 2.0;\n    float lit = journeyShadowTap(uv, depth) * 4.0;\n    lit += (journeyShadowTap(uv + vec2(t, 0.0), depth) + journeyShadowTap(uv - vec2(t, 0.0), depth)\n          + journeyShadowTap(uv + vec2(0.0, t), depth) + journeyShadowTap(uv - vec2(0.0, t), depth)) * 2.0;\n    lit += journeyShadowTap(uv + vec2(t, t), depth) + journeyShadowTap(uv - vec2(t, t), depth)\n         + journeyShadowTap(uv + vec2(t, -t), depth) + journeyShadowTap(uv + vec2(-t, t), depth);\n    return mix(1.0, lit * 0.0625, inside);\n}\n#endif\n#endif\n\n// Set by journeySurface for the lighting stage.\nfloat journeyGloss = 0.0;\nvec2 journeyTilt = vec2(0.0);\n\n";
   private static final String SURFACE_FUNCTIONS = "float journeyHash(vec2 cell) {\n    vec3 p = fract(vec3(mod(cell, 128.0).xyx) * vec3(0.1031, 0.11369, 0.13787));\n    p += dot(p, p.yzx + 19.19);\n    return fract((p.x + p.y) * p.z);\n}\n\nfloat journeyNoise(vec2 p) {\n    vec2 cell = floor(p);\n    vec2 f = fract(p);\n    f = f * f * (3.0 - 2.0 * f);\n    return mix(mix(journeyHash(cell), journeyHash(cell + vec2(1.0, 0.0)), f.x),\n               mix(journeyHash(cell + vec2(0.0, 1.0)), journeyHash(cell + vec2(1.0, 1.0)), f.x), f.y);\n}\n\nfloat journeyJoint(vec2 p) {\n    vec2 edges = min(fract(p), 1.0 - fract(p));\n    return 1.0 - smoothstep(0.018, 0.045, min(edges.x, edges.y));\n}\n\nvec3 journeySurface(vec3 base, float depth) {\n    // Every spatial frequency below divides this period. Hash cells\n    // are themselves periodic, so both rebasing and period edges join.\n    vec3 p = v_worldPos;\n    p.z += u_journeyScene.y;\n    p.xz = mod(p.xz, 1024.0);\n    float fine = 1.0 - smoothstep(24.0, 74.0, depth);\n    float medium = 1.0 - smoothstep(55.0, 135.0, depth);\n    float wet = u_journeyScene.z;\n    float result = 1.0;\n    if (u_journeySurface < 1.5) {\n        float patch = journeyNoise(p.xz * 0.125);\n        float wear = journeyNoise(p.xz * vec2(2.0, 0.125));\n        float grain = journeyNoise(p.xz * 8.0);\n        result += (patch - 0.5) * 0.10 + (wear - 0.5) * 0.045 * medium;\n        result += (grain - 0.5) * 0.08 * fine;\n        result *= 1.0 - wet * (0.12 + 0.13 * patch);\n#ifdef journeyLitFlag\n        // The palette's blue-grey road was tuned under yellow light; in neutral\n        // daylight worn asphalt reads close to grey.\n        base = mix(vec3(dot(base, vec3(0.3333))), base, 0.4);\n        journeyGloss = 0.10 + wet * (0.45 + 0.35 * patch);\n#endif\n    } else if (u_journeySurface < 2.5) {\n        float growth = journeyNoise(p.xz * 0.125);\n        float tufts = journeyNoise(p.xz * 0.5);\n        result += (growth - 0.5) * 0.19 + (tufts - 0.5) * 0.10 * medium;\n        result += (journeyNoise(p.xz * 4.0) - 0.5) * 0.055 * fine;\n        base = mix(base, base * vec3(1.035, 1.0, 0.94), growth * 0.5);\n        result *= 1.0 - wet * 0.045;\n    } else if (u_journeySurface < 3.5) {\n        vec2 tiles = p.xz * 0.5;\n        tiles.x += mod(floor(tiles.y), 2.0) * 0.5;\n        result += (journeyNoise(p.xz * 2.0) - 0.5) * 0.06 * fine;\n        result -= journeyJoint(tiles) * 0.12 * medium;\n        result *= 1.0 - wet * 0.09;\n#ifdef journeyLitFlag\n        journeyGloss = wet * 0.38;\n#endif\n    } else if (u_journeySurface < 4.5) {\n        float t = u_journeyScene.x;\n        float current = journeyNoise(p.xz * 0.5 + vec2(t * 0.125, 0.0));\n        float ripple = sin(p.z * 1.5707963268 + p.x * 0.3926990817\n                         - t * 0.3926990817 + (current - 0.5) * 4.0);\n        float breaks = journeyNoise(p.xz * vec2(0.5, 2.0) + vec2(t * 0.125, 0.0));\n        result += (current - 0.5) * 0.10 + ripple * 0.022 * medium;\n        float glint = smoothstep(0.82, 0.98, ripple) * smoothstep(0.32, 0.72, breaks);\n        base += vec3(0.035, 0.047, 0.055) * glint * medium;\n#ifdef journeyLitFlag\n        journeyGloss = 1.0;\n        journeyTilt = vec2(ripple * 0.10 + (breaks - 0.5) * 0.14, (current - 0.5) * 0.22) * medium;\n#endif\n    } else if (u_journeySurface < 5.5) {\n        vec2 courses = p.xz * 2.0;\n        courses.y += mod(floor(courses.x), 2.0) * 0.5;\n        result += (journeyNoise(p.xz * 2.0) - 0.5) * 0.10 * medium;\n        result -= journeyJoint(courses) * 0.13 * fine;\n        result *= 1.0 - wet * 0.06;\n#ifdef journeyLitFlag\n        journeyGloss = 0.08 + wet * 0.30;\n#endif\n    } else {\n        float ridges = journeyNoise(vec2((p.x + p.z) * 8.0, p.y * 0.5));\n        result += (ridges - 0.5) * 0.24 * medium;\n        result += (journeyNoise(vec2((p.x + p.z) * 16.0, p.y * 2.0)) - 0.5) * 0.05 * fine;\n    }\n    return max(vec3(0.0), base * result);\n}\n";
   private static final String LIT_FRAGMENT_MAIN = "\nvec3 journeyToLinear(vec3 c) {\n    return c * (c * (c * 0.305306011 + 0.682171111) + 0.012522878);\n}\n\n// Straight through the mid-tones, then a soft shoulder above 0.6, applied to the\n// brightest channel and scaled back onto the colour. Authored colours stay as\n// authored in daylight; sunlit white walls, glints and lamps roll off rather\n// than clip, without shifting hue.\nvec3 journeyToneMap(vec3 x) {\n    float peak = max(max(x.r, x.g), max(x.b, 0.0001));\n    float mapped = peak < 0.6 ? peak : 1.0 - 0.4 * exp((0.6 - peak) * 2.5);\n    return clamp(x * (mapped / peak), 0.0, 1.0);\n}\n\nvoid main() {\n    #ifdef diffuseColorFlag\n    vec3 base = u_diffuseColor.rgb;\n    #else\n    vec3 base = vec3(1.0);\n    #endif\n    vec3 toCamera = u_cameraPosition.xyz - v_worldPos;\n    float range = length(toCamera);\n    vec3 view = toCamera / max(range, 0.001);\n    // View depth, as in 0.3.0: fog and grain fade keep the distances they were tuned at.\n    float depth = 1.0 / gl_FragCoord.w;\n    #ifdef journeySurfaceFlag\n    base = journeySurface(base, depth);\n    #endif\n    float lamp = 1.0;\n    #ifdef diffuseTextureFlag\n    // City kit atlas. Alpha marks glass rather than transparency: 0 is a window\n    // that lights at night, 0.5 one that stays dark, 1 is wall.\n    vec4 texel = texture2D(u_diffuseTexture, v_diffuseUV);\n    base *= texel.rgb;\n    journeyGloss = max(journeyGloss, (1.0 - smoothstep(0.55, 0.9, texel.a)) * 0.8);\n    lamp = 1.0 - smoothstep(0.1, 0.4, texel.a);\n    #endif\n    vec3 albedo = journeyToLinear(base);\n    #ifdef emissiveColorFlag\n    vec3 emissive = journeyToLinear(u_emissiveColor.rgb) * (u_journeyTone.y * lamp);\n    #else\n    vec3 emissive = vec3(0.0);\n    #endif\n\n    #ifdef lightingFlag\n    vec3 normal = normalize(v_normal);\n    normal = normalize(normal + vec3(journeyTilt.x, 0.0, journeyTilt.y));\n    #ifdef specularColorFlag\n    // Authored specular is an art value; cubing it lands paint on a clear coat\n    // (about 0.05) and keeps chrome and car glass mirror-like (about 0.37).\n    vec3 f0 = u_specularColor.rgb * u_specularColor.rgb * u_specularColor.rgb;\n    #else\n    vec3 f0 = vec3(0.04);\n    #endif\n    #ifdef shininessFlag\n    float shininess = u_shininess;\n    #else\n    float shininess = 20.0;\n    #endif\n    // Glossy authored materials (paint, glass, chrome) plus tagged wet/water surfaces.\n    float gloss = max(journeyGloss, clamp((shininess - 30.0) / 40.0, 0.0, 1.0));\n    if (journeyGloss > 0.0) { f0 = vec3(0.04); shininess = mix(24.0, 180.0, journeyGloss); }\n\n    // Sky above, bounced ground light below; upright faces darken toward the ground.\n    vec3 fill = mix(u_journeyGround, u_journeySky, normal.y * 0.5 + 0.5);\n    float upright = 1.0 - abs(normal.y);\n    fill *= mix(1.0, 0.50 + 0.50 * smoothstep(0.0, 2.2, v_worldPos.y), upright);\n    vec3 light = fill;\n    vec3 glint = vec3(0.0);\n\n    #if numDirectionalLights > 0\n    vec3 sunDirection = -u_dirLights[0].direction;\n    float facing = max(dot(normal, sunDirection), 0.0);\n    float lit = facing;\n    #ifdef shadowMapFlag\n    if (facing > 0.0) lit *= journeyShadow(facing);\n    #endif\n    light += u_dirLights[0].color * lit;\n    // A tight lobe: the sun shows as a spark on bevels and curved panels, and only\n    // briefly floods a flat pane when the angle is exactly right.\n    float lobe = shininess * 3.0;\n    float highlight = pow(max(dot(normal, normalize(sunDirection + view)), 0.0), lobe);\n    glint += u_dirLights[0].color * f0 * (lit * highlight * (lobe + 8.0) * 0.0133 * gloss);\n    // The car, camera and sun hold their angles for a long time, so cap the flash:\n    // a pane that lines up brightens, it does not sit burnt out for an hour.\n    glint = min(glint, vec3(0.9));\n    #endif\n\n    #if numPointLights > 0\n    vec3 toLamp = u_pointLights[0].position - v_worldPos;\n    float lampDistance = dot(toLamp, toLamp);\n    toLamp *= inversesqrt(max(lampDistance, 0.0001));\n    light += u_pointLights[0].color * (max(dot(normal, toLamp), 0.0) / (1.0 + lampDistance));\n    #endif\n\n    // What a glossy surface mirrors: sky gradient above, shaded ground below.\n    float facingView = max(dot(normal, view), 0.0);\n    vec3 mirrored = reflect(-view, normal);\n    vec3 surroundings = mix(u_journeyHorizon, u_journeyZenith, clamp(mirrored.y * 1.4, 0.0, 1.0));\n    surroundings = mix(u_journeyGround * 0.8, surroundings, smoothstep(-0.25, 0.06, mirrored.y));\n    // Open water is seen at a shallow angle over a long reach; a broader Fresnel\n    // term lets the ripples pick up sky instead of reading as flat paint.\n    float fresnel = pow(1.0 - facingView, journeyGloss > 0.9 ? 3.0 : 5.0);\n    vec3 reflectance = (f0 + (1.0 - f0) * fresnel) * gloss;\n\n    vec3 color = albedo * light * (1.0 - reflectance) + surroundings * reflectance + glint + emissive;\n    #else\n    vec3 color = albedo + emissive;\n    #endif\n\n    color = journeyToneMap(color * u_journeyTone.x);\n    color = pow(color, vec3(0.4545));\n    // A touch of vibrance: neutral daylight is less flattering to the pastel\n    // palette than the yellow light it was painted under.\n    color = mix(vec3(dot(color, vec3(0.299, 0.587, 0.114))), color, 1.14);\n    #ifdef fogFlag\n    // Mixed in display space so the far ground meets the clear colour exactly.\n    color = mix(color, u_fogColor.rgb, smoothstep(u_journeyFog.x, u_journeyFog.y, depth));\n    #endif\n    // Half an 8-bit step of noise hides banding in night and fog gradients.\n    color += (fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453) - 0.5) / 255.0;\n    gl_FragColor = vec4(color, 1.0);\n}\n";

   private static final String DECAL_VERTEX = "attribute vec3 a_position;\nattribute vec2 a_texCoord0;\nuniform mat4 u_projViewTrans;\nuniform mat4 u_worldTrans;\nvarying vec2 v_uv;\n\n"
      + RoadBend.GLSL
      + "void main() {\n    v_uv = a_texCoord0;\n    vec4 pos = u_worldTrans * vec4(a_position, 1.0);\n    vec2 journeyTurn;\n    pos.xyz = journeyBend(pos.xyz, journeyTurn);\n    gl_Position = u_projViewTrans * pos;\n}\n";
   private static final String DECAL_FRAGMENT = "#ifdef GL_ES\n#ifdef GL_FRAGMENT_PRECISION_HIGH\nprecision highp float;\n#else\nprecision mediump float;\n#endif\n#endif\n\nvarying vec2 v_uv;\n#ifdef diffuseTextureFlag\nuniform sampler2D u_diffuseTexture;\n#endif\n#ifdef diffuseColorFlag\nuniform vec4 u_diffuseColor;\n#endif\n#ifdef blendedFlag\nuniform float u_opacity;\n#endif\nuniform vec2 u_journeyFog;\n\nvoid main() {\n    vec4 tex = vec4(1.0);\n    #ifdef diffuseTextureFlag\n    tex = texture2D(u_diffuseTexture, v_uv);\n    #endif\n    vec4 tint = vec4(1.0);\n    #ifdef diffuseColorFlag\n    tint = u_diffuseColor;\n    #endif\n    float opacity = 1.0;\n    #ifdef blendedFlag\n    opacity = u_opacity;\n    #endif\n    float depth = 1.0 / gl_FragCoord.w;\n    float fade = 1.0 - smoothstep(u_journeyFog.x * 0.75, u_journeyFog.y * 0.9, depth);\n    float alpha = tex.a * tint.a * opacity * fade;\n    if (alpha <= 0.004) discard;\n    gl_FragColor = vec4(tex.rgb * tint.rgb, alpha);\n}\n";

   public ScenicShaderProvider() {
      super(litConfiguration());
      this.fallback = legacyConfiguration();
      this.useFallback = Boolean.getBoolean("journey.legacyShading");
   }

   public void setBend(RoadBend bend) {
      this.bend = bend;
   }

   private static float[] straight() {
      float[] knots = new float[176];

      for (int k = 0; k < 44; k++) {
         knots[k * 4 + 1] = -320.0F + k * 20.0F;
      }

      return knots;
   }

   static void registerBend(BaseShader target, final Supplier<RoadBend> source, final float[] straightKnots) {
      target.register("u_journeyBend", new GlobalSetter() {
         public void set(BaseShader shader, int inputID, Renderable item, Attributes attributes) {
            RoadBend bend = source.get();
            shader.program.setUniform4fv(shader.loc(inputID), bend == null ? straightKnots : bend.knots, 0, 176);
         }
      });
      target.register("u_journeyRamp", new GlobalSetter() {
         public void set(BaseShader shader, int inputID, Renderable item, Attributes attributes) {
            RoadBend bend = source.get();
            if (bend == null) {
               shader.set(inputID, 0.0F, 1.0F, 0.0F, 0.0F);
            } else {
               shader.set(inputID, bend.ramp[0], bend.ramp[1], bend.ramp[2], 0.0F);
            }
         }
      });
      target.register("u_journeyBendFrame", new GlobalSetter() {
         public void set(BaseShader shader, int inputID, Renderable item, Attributes attributes) {
            RoadBend bend = source.get();
            shader.set(inputID, bend == null ? 0.0F : bend.carZ, bend == null ? -320.0F : bend.first, 0.05F);
         }
      });
   }

   public DepthShaderProvider depthProvider() {
      com.badlogic.gdx.graphics.g3d.shaders.DepthShader.Config depth = new com.badlogic.gdx.graphics.g3d.shaders.DepthShader.Config();
      String vertex = DepthShader.getDefaultVertexShader();
      vertex = replace(vertex, "void main() {", "uniform mat4 u_worldTrans;\nuniform mat4 u_projViewTrans;\n" + RoadBend.GLSL + "void main() {");
      vertex = replace(
         vertex,
         "vec4 pos = u_projViewWorldTrans * vec4(a_position, 1.0);",
         "vec4 journeyPlace = u_worldTrans * vec4(a_position, 1.0); vec2 journeyTurn; journeyPlace.xyz = journeyBend(journeyPlace.xyz, journeyTurn); vec4 pos = u_projViewTrans * journeyPlace;"
      );
      depth.vertexShader = vertex;
      return new DepthShaderProvider(depth) {
         protected Shader createShader(Renderable renderable) {
            DepthShader made = new DepthShader(renderable, this.config);
            ScenicShaderProvider.registerBend(made, () -> ScenicShaderProvider.this.bend, ScenicShaderProvider.this.straightKnots);
            return made;
         }
      };
   }

   public DefaultShaderProvider decalProvider() {
      Config cfg = new Config();
      cfg.numDirectionalLights = 0;
      cfg.numPointLights = 0;
      cfg.numSpotLights = 0;
      cfg.numBones = 0;
      cfg.defaultCullFace = 0;
      cfg.vertexShader = DECAL_VERTEX;
      cfg.fragmentShader = DECAL_FRAGMENT;
      return new DefaultShaderProvider(cfg) {
         protected Shader createShader(Renderable renderable) {
            String prefix = DefaultShader.createPrefix(renderable, this.config);
            ShaderProgram program = new ShaderProgram(prefix + this.config.vertexShader, prefix + this.config.fragmentShader);
            if (!program.isCompiled() && Gdx.app != null) {
               Gdx.app.error("LongWayHome", "Decal shader compilation failed: " + program.getLog());
            }

            return new ScenicShaderProvider.DecalShader(renderable, this.config, program);
         }
      };
   }

   public boolean usingFallback() {
      return this.useFallback;
   }

   public void setScene(double time, double origin, float wetness) {
      this.sceneTime = phase(time);
      this.originPhase = phase(origin);
      this.wetness = Float.isFinite(wetness) ? Math.max(0.0F, Math.min(1.0F, wetness)) : 0.0F;
   }

   public void setFog(float start, float end) {
      this.fogStart = Float.isFinite(start) ? Math.max(1.0F, start) : 90.0F;
      this.fogEnd = Float.isFinite(end) ? Math.max(this.fogStart + 1.0F, end) : 225.0F;
   }

   public void setLighting(float[] skyFill, float[] groundFill, float[] horizon, float[] zenith, float exposure, float emissiveGain) {
      System.arraycopy(skyFill, 0, this.skyFill, 0, 3);
      System.arraycopy(groundFill, 0, this.groundFill, 0, 3);
      System.arraycopy(horizon, 0, this.horizon, 0, 3);
      System.arraycopy(zenith, 0, this.zenith, 0, 3);
      this.exposure = Float.isFinite(exposure) ? Math.max(0.01F, exposure) : 0.25F;
      this.emissiveGain = Float.isFinite(emissiveGain) ? Math.max(0.0F, emissiveGain) : 1.0F;
   }

   private static float phase(double value) {
      if (!Double.isFinite(value)) {
         return 0.0F;
      } else {
         double result = value % 1024.0;
         return (float)(result < 0.0 ? result + 1024.0 : result);
      }
   }

   protected Shader createShader(Renderable renderable) {
      if (!this.useFallback) {
         String prefix = prefix(renderable, this.config);
         ShaderProgram program = new ShaderProgram(prefix + this.config.vertexShader, prefix + this.config.fragmentShader);
         if (program.isCompiled()) {
            return new ScenicShaderProvider.ScenicShader(renderable, this.config, program);
         }

         String log = program.getLog();
         program.dispose();
         this.useFallback = true;
         if (Gdx.app != null) {
            Gdx.app.error("LongWayHome", "Lit scene shader rejected; using 0.3.0 shading. " + log);
         }
      }

      String prefixx = prefix(renderable, this.fallback);
      return new ScenicShaderProvider.ScenicShader(
         renderable, this.fallback, new ShaderProgram(prefixx + this.fallback.vertexShader, prefixx + this.fallback.fragmentShader)
      );
   }

   private static String prefix(Renderable renderable, Config config) {
      String prefix = DefaultShader.createPrefix(renderable, config);
      if (renderable.material.has(ScenicShaderProvider.SurfaceAttribute.Type)) {
         prefix = prefix + "#define journeySurfaceFlag\n";
      }

      return prefix;
   }

   private static Config baseConfiguration() {
      Config config = new Config();
      config.numDirectionalLights = 1;
      config.numPointLights = 1;
      config.numSpotLights = 0;
      config.numBones = 0;
      return config;
   }

   private static Config litConfiguration() {
      Config config = baseConfiguration();
      config.vertexShader = LIT_VERTEX;
      config.fragmentShader = "// Modern GLES devices keep world-space grain stable with fragment high\n// precision; older GLES2 implementations use their mediump fallback.\n#ifdef GL_ES\n#ifdef GL_FRAGMENT_PRECISION_HIGH\nprecision highp float;\n#else\nprecision mediump float;\n#endif\n#endif\n\n#define journeyLitFlag\nvarying vec3 v_normal;\nvarying vec3 v_worldPos;\nuniform vec4 u_cameraPosition;\nuniform vec3 u_journeyScene; // bounded seconds, world-origin phase, wetness\nuniform vec3 u_journeySky;\nuniform vec3 u_journeyGround;\nuniform vec3 u_journeyHorizon;\nuniform vec3 u_journeyZenith;\nuniform vec2 u_journeyTone;  // exposure, emissive gain\nuniform float u_journeySurface;\n\n#ifdef diffuseColorFlag\nuniform vec4 u_diffuseColor;\n#endif\n#ifdef diffuseTextureFlag\nuniform sampler2D u_diffuseTexture;\nvarying vec2 v_diffuseUV;\n#endif\n#ifdef specularColorFlag\nuniform vec4 u_specularColor;\n#endif\n#ifdef shininessFlag\nuniform float u_shininess;\n#endif\n#ifdef emissiveColorFlag\nuniform vec4 u_emissiveColor;\n#endif\n#ifdef fogFlag\nuniform vec4 u_fogColor;\nuniform vec2 u_journeyFog; // view distance where haze starts and where it is complete\n#endif\n\n#ifdef lightingFlag\n#if numDirectionalLights > 0\nstruct DirectionalLight { vec3 color; vec3 direction; };\nuniform DirectionalLight u_dirLights[numDirectionalLights];\n#endif\n#if numPointLights > 0\nstruct PointLight { vec3 color; vec3 position; };\nuniform PointLight u_pointLights[numPointLights];\n#endif\n#ifdef shadowMapFlag\nuniform sampler2D u_shadowTexture;\nuniform float u_shadowPCFOffset;\nvarying vec3 v_shadowMapUv;\n\nfloat journeyShadowTap(vec2 uv, float depth) {\n    const vec4 bitShifts = vec4(1.0, 1.0 / 255.0, 1.0 / 65025.0, 1.0 / 16581375.0);\n    return step(depth, dot(texture2D(u_shadowTexture, uv), bitShifts));\n}\n\n// 3x3 tent filter, one shadow texel apart: a soft edge instead of a stair-step.\nfloat journeyShadow(float facing) {\n    vec2 uv = v_shadowMapUv.xy;\n    vec2 border = min(uv, 1.0 - uv);\n    float inside = smoothstep(0.0, 0.035, min(border.x, border.y));\n    if (inside <= 0.0) return 1.0;\n    // Packed colour depth ignores polygon offset; bias more on grazing faces.\n    float depth = min(v_shadowMapUv.z, 0.998) - (0.0006 + 0.0024 * (1.0 - facing));\n    float t = u_shadowPCFOffset * 2.0;\n    float lit = journeyShadowTap(uv, depth) * 4.0;\n    lit += (journeyShadowTap(uv + vec2(t, 0.0), depth) + journeyShadowTap(uv - vec2(t, 0.0), depth)\n          + journeyShadowTap(uv + vec2(0.0, t), depth) + journeyShadowTap(uv - vec2(0.0, t), depth)) * 2.0;\n    lit += journeyShadowTap(uv + vec2(t, t), depth) + journeyShadowTap(uv - vec2(t, t), depth)\n         + journeyShadowTap(uv + vec2(t, -t), depth) + journeyShadowTap(uv + vec2(-t, t), depth);\n    return mix(1.0, lit * 0.0625, inside);\n}\n#endif\n#endif\n\n// Set by journeySurface for the lighting stage.\nfloat journeyGloss = 0.0;\nvec2 journeyTilt = vec2(0.0);\n\nfloat journeyHash(vec2 cell) {\n    vec3 p = fract(vec3(mod(cell, 128.0).xyx) * vec3(0.1031, 0.11369, 0.13787));\n    p += dot(p, p.yzx + 19.19);\n    return fract((p.x + p.y) * p.z);\n}\n\nfloat journeyNoise(vec2 p) {\n    vec2 cell = floor(p);\n    vec2 f = fract(p);\n    f = f * f * (3.0 - 2.0 * f);\n    return mix(mix(journeyHash(cell), journeyHash(cell + vec2(1.0, 0.0)), f.x),\n               mix(journeyHash(cell + vec2(0.0, 1.0)), journeyHash(cell + vec2(1.0, 1.0)), f.x), f.y);\n}\n\nfloat journeyJoint(vec2 p) {\n    vec2 edges = min(fract(p), 1.0 - fract(p));\n    return 1.0 - smoothstep(0.018, 0.045, min(edges.x, edges.y));\n}\n\nvec3 journeySurface(vec3 base, float depth) {\n    // Every spatial frequency below divides this period. Hash cells\n    // are themselves periodic, so both rebasing and period edges join.\n    vec3 p = v_worldPos;\n    p.z += u_journeyScene.y;\n    p.xz = mod(p.xz, 1024.0);\n    float fine = 1.0 - smoothstep(24.0, 74.0, depth);\n    float medium = 1.0 - smoothstep(55.0, 135.0, depth);\n    float wet = u_journeyScene.z;\n    float result = 1.0;\n    if (u_journeySurface < 1.5) {\n        float patch = journeyNoise(p.xz * 0.125);\n        float wear = journeyNoise(p.xz * vec2(2.0, 0.125));\n        float grain = journeyNoise(p.xz * 8.0);\n        result += (patch - 0.5) * 0.10 + (wear - 0.5) * 0.045 * medium;\n        result += (grain - 0.5) * 0.08 * fine;\n        result *= 1.0 - wet * (0.12 + 0.13 * patch);\n#ifdef journeyLitFlag\n        // The palette's blue-grey road was tuned under yellow light; in neutral\n        // daylight worn asphalt reads close to grey.\n        base = mix(vec3(dot(base, vec3(0.3333))), base, 0.4);\n        journeyGloss = 0.10 + wet * (0.45 + 0.35 * patch);\n#endif\n    } else if (u_journeySurface < 2.5) {\n        float growth = journeyNoise(p.xz * 0.125);\n        float tufts = journeyNoise(p.xz * 0.5);\n        result += (growth - 0.5) * 0.19 + (tufts - 0.5) * 0.10 * medium;\n        result += (journeyNoise(p.xz * 4.0) - 0.5) * 0.055 * fine;\n        base = mix(base, base * vec3(1.035, 1.0, 0.94), growth * 0.5);\n        result *= 1.0 - wet * 0.045;\n    } else if (u_journeySurface < 3.5) {\n        vec2 tiles = p.xz * 0.5;\n        tiles.x += mod(floor(tiles.y), 2.0) * 0.5;\n        result += (journeyNoise(p.xz * 2.0) - 0.5) * 0.06 * fine;\n        result -= journeyJoint(tiles) * 0.12 * medium;\n        result *= 1.0 - wet * 0.09;\n#ifdef journeyLitFlag\n        journeyGloss = wet * 0.38;\n#endif\n    } else if (u_journeySurface < 4.5) {\n        float t = u_journeyScene.x;\n        float current = journeyNoise(p.xz * 0.5 + vec2(t * 0.125, 0.0));\n        float ripple = sin(p.z * 1.5707963268 + p.x * 0.3926990817\n                         - t * 0.3926990817 + (current - 0.5) * 4.0);\n        float breaks = journeyNoise(p.xz * vec2(0.5, 2.0) + vec2(t * 0.125, 0.0));\n        result += (current - 0.5) * 0.10 + ripple * 0.022 * medium;\n        float glint = smoothstep(0.82, 0.98, ripple) * smoothstep(0.32, 0.72, breaks);\n        base += vec3(0.035, 0.047, 0.055) * glint * medium;\n#ifdef journeyLitFlag\n        journeyGloss = 1.0;\n        journeyTilt = vec2(ripple * 0.10 + (breaks - 0.5) * 0.14, (current - 0.5) * 0.22) * medium;\n#endif\n    } else if (u_journeySurface < 5.5) {\n        vec2 courses = p.xz * 2.0;\n        courses.y += mod(floor(courses.x), 2.0) * 0.5;\n        result += (journeyNoise(p.xz * 2.0) - 0.5) * 0.10 * medium;\n        result -= journeyJoint(courses) * 0.13 * fine;\n        result *= 1.0 - wet * 0.06;\n#ifdef journeyLitFlag\n        journeyGloss = 0.08 + wet * 0.30;\n#endif\n    } else {\n        float ridges = journeyNoise(vec2((p.x + p.z) * 8.0, p.y * 0.5));\n        result += (ridges - 0.5) * 0.24 * medium;\n        result += (journeyNoise(vec2((p.x + p.z) * 16.0, p.y * 2.0)) - 0.5) * 0.05 * fine;\n    }\n    return max(vec3(0.0), base * result);\n}\n\nvec3 journeyToLinear(vec3 c) {\n    return c * (c * (c * 0.305306011 + 0.682171111) + 0.012522878);\n}\n\n// Straight through the mid-tones, then a soft shoulder above 0.6, applied to the\n// brightest channel and scaled back onto the colour. Authored colours stay as\n// authored in daylight; sunlit white walls, glints and lamps roll off rather\n// than clip, without shifting hue.\nvec3 journeyToneMap(vec3 x) {\n    float peak = max(max(x.r, x.g), max(x.b, 0.0001));\n    float mapped = peak < 0.6 ? peak : 1.0 - 0.4 * exp((0.6 - peak) * 2.5);\n    return clamp(x * (mapped / peak), 0.0, 1.0);\n}\n\nvoid main() {\n    #ifdef diffuseColorFlag\n    vec3 base = u_diffuseColor.rgb;\n    #else\n    vec3 base = vec3(1.0);\n    #endif\n    vec3 toCamera = u_cameraPosition.xyz - v_worldPos;\n    float range = length(toCamera);\n    vec3 view = toCamera / max(range, 0.001);\n    // View depth, as in 0.3.0: fog and grain fade keep the distances they were tuned at.\n    float depth = 1.0 / gl_FragCoord.w;\n    #ifdef journeySurfaceFlag\n    base = journeySurface(base, depth);\n    #endif\n    float lamp = 1.0;\n    #ifdef diffuseTextureFlag\n    // City kit atlas. Alpha marks glass rather than transparency: 0 is a window\n    // that lights at night, 0.5 one that stays dark, 1 is wall.\n    vec4 texel = texture2D(u_diffuseTexture, v_diffuseUV);\n    base *= texel.rgb;\n    journeyGloss = max(journeyGloss, (1.0 - smoothstep(0.55, 0.9, texel.a)) * 0.8);\n    lamp = 1.0 - smoothstep(0.1, 0.4, texel.a);\n    #endif\n    vec3 albedo = journeyToLinear(base);\n    #ifdef emissiveColorFlag\n    vec3 emissive = journeyToLinear(u_emissiveColor.rgb) * (u_journeyTone.y * lamp);\n    #else\n    vec3 emissive = vec3(0.0);\n    #endif\n\n    #ifdef lightingFlag\n    vec3 normal = normalize(v_normal);\n    normal = normalize(normal + vec3(journeyTilt.x, 0.0, journeyTilt.y));\n    #ifdef specularColorFlag\n    // Authored specular is an art value; cubing it lands paint on a clear coat\n    // (about 0.05) and keeps chrome and car glass mirror-like (about 0.37).\n    vec3 f0 = u_specularColor.rgb * u_specularColor.rgb * u_specularColor.rgb;\n    #else\n    vec3 f0 = vec3(0.04);\n    #endif\n    #ifdef shininessFlag\n    float shininess = u_shininess;\n    #else\n    float shininess = 20.0;\n    #endif\n    // Glossy authored materials (paint, glass, chrome) plus tagged wet/water surfaces.\n    float gloss = max(journeyGloss, clamp((shininess - 30.0) / 40.0, 0.0, 1.0));\n    if (journeyGloss > 0.0) { f0 = vec3(0.04); shininess = mix(24.0, 180.0, journeyGloss); }\n\n    // Sky above, bounced ground light below; upright faces darken toward the ground.\n    vec3 fill = mix(u_journeyGround, u_journeySky, normal.y * 0.5 + 0.5);\n    float upright = 1.0 - abs(normal.y);\n    fill *= mix(1.0, 0.50 + 0.50 * smoothstep(0.0, 2.2, v_worldPos.y), upright);\n    vec3 light = fill;\n    vec3 glint = vec3(0.0);\n\n    #if numDirectionalLights > 0\n    vec3 sunDirection = -u_dirLights[0].direction;\n    float facing = max(dot(normal, sunDirection), 0.0);\n    float lit = facing;\n    #ifdef shadowMapFlag\n    if (facing > 0.0) lit *= journeyShadow(facing);\n    #endif\n    light += u_dirLights[0].color * lit;\n    // A tight lobe: the sun shows as a spark on bevels and curved panels, and only\n    // briefly floods a flat pane when the angle is exactly right.\n    float lobe = shininess * 3.0;\n    float highlight = pow(max(dot(normal, normalize(sunDirection + view)), 0.0), lobe);\n    glint += u_dirLights[0].color * f0 * (lit * highlight * (lobe + 8.0) * 0.0133 * gloss);\n    // The car, camera and sun hold their angles for a long time, so cap the flash:\n    // a pane that lines up brightens, it does not sit burnt out for an hour.\n    glint = min(glint, vec3(0.9));\n    #endif\n\n    #if numPointLights > 0\n    vec3 toLamp = u_pointLights[0].position - v_worldPos;\n    float lampDistance = dot(toLamp, toLamp);\n    toLamp *= inversesqrt(max(lampDistance, 0.0001));\n    light += u_pointLights[0].color * (max(dot(normal, toLamp), 0.0) / (1.0 + lampDistance));\n    #endif\n\n    // What a glossy surface mirrors: sky gradient above, shaded ground below.\n    float facingView = max(dot(normal, view), 0.0);\n    vec3 mirrored = reflect(-view, normal);\n    vec3 surroundings = mix(u_journeyHorizon, u_journeyZenith, clamp(mirrored.y * 1.4, 0.0, 1.0));\n    surroundings = mix(u_journeyGround * 0.8, surroundings, smoothstep(-0.25, 0.06, mirrored.y));\n    // Open water is seen at a shallow angle over a long reach; a broader Fresnel\n    // term lets the ripples pick up sky instead of reading as flat paint.\n    float fresnel = pow(1.0 - facingView, journeyGloss > 0.9 ? 3.0 : 5.0);\n    vec3 reflectance = (f0 + (1.0 - f0) * fresnel) * gloss;\n\n    vec3 color = albedo * light * (1.0 - reflectance) + surroundings * reflectance + glint + emissive;\n    #else\n    vec3 color = albedo + emissive;\n    #endif\n\n    color = journeyToneMap(color * u_journeyTone.x);\n    color = pow(color, vec3(0.4545));\n    // A touch of vibrance: neutral daylight is less flattering to the pastel\n    // palette than the yellow light it was painted under.\n    color = mix(vec3(dot(color, vec3(0.299, 0.587, 0.114))), color, 1.14);\n    #ifdef fogFlag\n    // Mixed in display space so the far ground meets the clear colour exactly.\n    color = mix(color, u_fogColor.rgb, smoothstep(u_journeyFog.x, u_journeyFog.y, depth));\n    #endif\n    // Half an 8-bit step of noise hides banding in night and fog gradients.\n    color += (fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453) - 0.5) / 255.0;\n    gl_FragColor = vec4(color, 1.0);\n}\n";
      return config;
   }

   private static Config legacyConfiguration() {
      Config config = baseConfiguration();
      config.vertexShader = replace(
         DefaultShader.getDefaultVertexShader(),
         "void main() {",
         "#ifdef journeySurfaceFlag\nvarying vec3 v_worldPos;\n#endif\n" + RoadBend.GLSL + "void main() {\n"
      );
      config.vertexShader = replace(
         config.vertexShader,
         "vec4 pos = u_worldTrans * vec4(a_position, 1.0);",
         "vec4 pos = u_worldTrans * vec4(a_position, 1.0);\n#ifdef journeySurfaceFlag\nv_worldPos = pos.xyz;\n#endif\nvec2 journeyTurn; pos.xyz = journeyBend(pos.xyz, journeyTurn);\n"
      );
      String fragment = DefaultShader.getDefaultFragmentShader();
      fragment = replace(fragment, "u_fogColor.rgb, v_fog", "u_fogColor.rgb, smoothstep(90.0, 225.0, 1.0 / gl_FragCoord.w)");
      fragment = replace(fragment, "return step(v_shadowMapUv.z,", "return step(v_shadowMapUv.z - 0.0009,");
      fragment = replace(
         fragment,
         "float getShadow()\n{",
         "float getShadow()\n{\n    if (v_shadowMapUv.x < 0.0 || v_shadowMapUv.x > 1.0 || v_shadowMapUv.y < 0.0 || v_shadowMapUv.y > 1.0 || v_shadowMapUv.z > 1.0) return 1.0;"
      );
      fragment = replace(
         fragment,
         "void main() {",
         "#ifdef journeySurfaceFlag\n#ifdef GL_ES\n#ifdef GL_FRAGMENT_PRECISION_HIGH\nprecision highp float;\n#endif\n#endif\nvarying vec3 v_worldPos;\nuniform vec3 u_journeyScene;\nuniform float u_journeySurface;\nfloat journeyHash(vec2 cell) {\n    vec3 p = fract(vec3(mod(cell, 128.0).xyx) * vec3(0.1031, 0.11369, 0.13787));\n    p += dot(p, p.yzx + 19.19);\n    return fract((p.x + p.y) * p.z);\n}\n\nfloat journeyNoise(vec2 p) {\n    vec2 cell = floor(p);\n    vec2 f = fract(p);\n    f = f * f * (3.0 - 2.0 * f);\n    return mix(mix(journeyHash(cell), journeyHash(cell + vec2(1.0, 0.0)), f.x),\n               mix(journeyHash(cell + vec2(0.0, 1.0)), journeyHash(cell + vec2(1.0, 1.0)), f.x), f.y);\n}\n\nfloat journeyJoint(vec2 p) {\n    vec2 edges = min(fract(p), 1.0 - fract(p));\n    return 1.0 - smoothstep(0.018, 0.045, min(edges.x, edges.y));\n}\n\nvec3 journeySurface(vec3 base, float depth) {\n    // Every spatial frequency below divides this period. Hash cells\n    // are themselves periodic, so both rebasing and period edges join.\n    vec3 p = v_worldPos;\n    p.z += u_journeyScene.y;\n    p.xz = mod(p.xz, 1024.0);\n    float fine = 1.0 - smoothstep(24.0, 74.0, depth);\n    float medium = 1.0 - smoothstep(55.0, 135.0, depth);\n    float wet = u_journeyScene.z;\n    float result = 1.0;\n    if (u_journeySurface < 1.5) {\n        float patch = journeyNoise(p.xz * 0.125);\n        float wear = journeyNoise(p.xz * vec2(2.0, 0.125));\n        float grain = journeyNoise(p.xz * 8.0);\n        result += (patch - 0.5) * 0.10 + (wear - 0.5) * 0.045 * medium;\n        result += (grain - 0.5) * 0.08 * fine;\n        result *= 1.0 - wet * (0.12 + 0.13 * patch);\n#ifdef journeyLitFlag\n        // The palette's blue-grey road was tuned under yellow light; in neutral\n        // daylight worn asphalt reads close to grey.\n        base = mix(vec3(dot(base, vec3(0.3333))), base, 0.4);\n        journeyGloss = 0.10 + wet * (0.45 + 0.35 * patch);\n#endif\n    } else if (u_journeySurface < 2.5) {\n        float growth = journeyNoise(p.xz * 0.125);\n        float tufts = journeyNoise(p.xz * 0.5);\n        result += (growth - 0.5) * 0.19 + (tufts - 0.5) * 0.10 * medium;\n        result += (journeyNoise(p.xz * 4.0) - 0.5) * 0.055 * fine;\n        base = mix(base, base * vec3(1.035, 1.0, 0.94), growth * 0.5);\n        result *= 1.0 - wet * 0.045;\n    } else if (u_journeySurface < 3.5) {\n        vec2 tiles = p.xz * 0.5;\n        tiles.x += mod(floor(tiles.y), 2.0) * 0.5;\n        result += (journeyNoise(p.xz * 2.0) - 0.5) * 0.06 * fine;\n        result -= journeyJoint(tiles) * 0.12 * medium;\n        result *= 1.0 - wet * 0.09;\n#ifdef journeyLitFlag\n        journeyGloss = wet * 0.38;\n#endif\n    } else if (u_journeySurface < 4.5) {\n        float t = u_journeyScene.x;\n        float current = journeyNoise(p.xz * 0.5 + vec2(t * 0.125, 0.0));\n        float ripple = sin(p.z * 1.5707963268 + p.x * 0.3926990817\n                         - t * 0.3926990817 + (current - 0.5) * 4.0);\n        float breaks = journeyNoise(p.xz * vec2(0.5, 2.0) + vec2(t * 0.125, 0.0));\n        result += (current - 0.5) * 0.10 + ripple * 0.022 * medium;\n        float glint = smoothstep(0.82, 0.98, ripple) * smoothstep(0.32, 0.72, breaks);\n        base += vec3(0.035, 0.047, 0.055) * glint * medium;\n#ifdef journeyLitFlag\n        journeyGloss = 1.0;\n        journeyTilt = vec2(ripple * 0.10 + (breaks - 0.5) * 0.14, (current - 0.5) * 0.22) * medium;\n#endif\n    } else if (u_journeySurface < 5.5) {\n        vec2 courses = p.xz * 2.0;\n        courses.y += mod(floor(courses.x), 2.0) * 0.5;\n        result += (journeyNoise(p.xz * 2.0) - 0.5) * 0.10 * medium;\n        result -= journeyJoint(courses) * 0.13 * fine;\n        result *= 1.0 - wet * 0.06;\n#ifdef journeyLitFlag\n        journeyGloss = 0.08 + wet * 0.30;\n#endif\n    } else {\n        float ridges = journeyNoise(vec2((p.x + p.z) * 8.0, p.y * 0.5));\n        result += (ridges - 0.5) * 0.24 * medium;\n        result += (journeyNoise(vec2((p.x + p.z) * 16.0, p.y * 2.0)) - 0.5) * 0.05 * fine;\n    }\n    return max(vec3(0.0), base * result);\n}\n#endif\nvoid main() {\n"
      );
      fragment = replace(
         fragment,
         "\t#if defined(emissiveTextureFlag) && defined(emissiveColorFlag)",
         "#ifdef journeySurfaceFlag\ndiffuse.rgb = journeySurface(diffuse.rgb, 1.0 / gl_FragCoord.w);\n#endif\n\t#if defined(emissiveTextureFlag) && defined(emissiveColorFlag)\n"
      );
      config.fragmentShader = fragment;
      return config;
   }

   private static String replace(String source, String token, String replacement) {
      if (!source.contains(token)) {
         throw new IllegalStateException("libGDX scenery shader anchor changed: " + token);
      } else {
         return source.replace(token, replacement);
      }
   }

   private final class ScenicShader extends DefaultShader {
      ScenicShader(Renderable renderable, Config config, ShaderProgram program) {
         super(renderable, config, program);
         ScenicShaderProvider.registerBend(this, () -> ScenicShaderProvider.this.bend, ScenicShaderProvider.this.straightKnots);
         this.register("u_journeyScene", new GlobalSetter() {
            public void set(BaseShader shader, int inputID, Renderable item, Attributes attributes) {
               shader.set(inputID, ScenicShaderProvider.this.sceneTime, ScenicShaderProvider.this.originPhase, ScenicShaderProvider.this.wetness);
            }
         });
         this.register("u_journeyFog", new GlobalSetter() {
            public void set(BaseShader shader, int inputID, Renderable item, Attributes attributes) {
               shader.set(inputID, ScenicShaderProvider.this.fogStart, ScenicShaderProvider.this.fogEnd);
            }
         });
         this.register("u_journeySurface", new LocalSetter() {
            public void set(BaseShader shader, int inputID, Renderable item, Attributes attributes) {
               FloatAttribute tag = (FloatAttribute)attributes.get(ScenicShaderProvider.SurfaceAttribute.Type);
               shader.set(inputID, tag == null ? 0.0F : tag.value);
            }
         });
         this.register("u_journeySky", new GlobalSetter() {
            public void set(BaseShader shader, int inputID, Renderable item, Attributes attributes) {
               shader.set(inputID, ScenicShaderProvider.this.skyFill[0], ScenicShaderProvider.this.skyFill[1], ScenicShaderProvider.this.skyFill[2]);
            }
         });
         this.register("u_journeyGround", new GlobalSetter() {
            public void set(BaseShader shader, int inputID, Renderable item, Attributes attributes) {
               shader.set(inputID, ScenicShaderProvider.this.groundFill[0], ScenicShaderProvider.this.groundFill[1], ScenicShaderProvider.this.groundFill[2]);
            }
         });
         this.register("u_journeyHorizon", new GlobalSetter() {
            public void set(BaseShader shader, int inputID, Renderable item, Attributes attributes) {
               shader.set(inputID, ScenicShaderProvider.this.horizon[0], ScenicShaderProvider.this.horizon[1], ScenicShaderProvider.this.horizon[2]);
            }
         });
         this.register("u_journeyZenith", new GlobalSetter() {
            public void set(BaseShader shader, int inputID, Renderable item, Attributes attributes) {
               shader.set(inputID, ScenicShaderProvider.this.zenith[0], ScenicShaderProvider.this.zenith[1], ScenicShaderProvider.this.zenith[2]);
            }
         });
         this.register("u_journeyTone", new GlobalSetter() {
            public void set(BaseShader shader, int inputID, Renderable item, Attributes attributes) {
               shader.set(inputID, ScenicShaderProvider.this.exposure, ScenicShaderProvider.this.emissiveGain);
            }
         });
      }
   }

   private final class DecalShader extends DefaultShader {
      DecalShader(Renderable renderable, Config config, ShaderProgram program) {
         super(renderable, config, program);
         ScenicShaderProvider.registerBend(this, () -> ScenicShaderProvider.this.bend, ScenicShaderProvider.this.straightKnots);
         this.register("u_journeyFog", new GlobalSetter() {
            public void set(BaseShader shader, int inputID, Renderable item, Attributes attributes) {
               shader.set(inputID, ScenicShaderProvider.this.fogStart, ScenicShaderProvider.this.fogEnd);
            }
         });
      }
   }

   public static final class SurfaceAttribute extends FloatAttribute {
      public static final String Alias = "journeySurface";
      public static final long Type = register("journeySurface");

      public SurfaceAttribute(float kind) {
         super(Type, kind);
      }

      public Attribute copy() {
         return new ScenicShaderProvider.SurfaceAttribute(this.value);
      }
   }
}
