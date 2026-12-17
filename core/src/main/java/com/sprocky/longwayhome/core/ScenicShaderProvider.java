package com.sprocky.longwayhome.core;

import com.badlogic.gdx.graphics.g3d.Attribute;
import com.badlogic.gdx.graphics.g3d.Attributes;
import com.badlogic.gdx.graphics.g3d.Renderable;
import com.badlogic.gdx.graphics.g3d.Shader;
import com.badlogic.gdx.graphics.g3d.attributes.FloatAttribute;
import com.badlogic.gdx.graphics.g3d.shaders.BaseShader;
import com.badlogic.gdx.graphics.g3d.shaders.DefaultShader;
import com.badlogic.gdx.graphics.g3d.utils.DefaultShaderProvider;

/**
 * Small, texture-free surface variations on libGDX's managed default shader.
 * Only explicitly tagged scenery participates; vehicle and character materials
 * retain their normal lighting. Detail fades before it becomes subpixel noise.
 */
public final class ScenicShaderProvider extends DefaultShaderProvider {
    public static final float ASPHALT = 1f, GRASS = 2f, PAVEMENT = 3f,
            WATER = 4f, ROOF = 5f, BARK = 6f;
    private static final double PATTERN_PERIOD = 1024.0;
    private float sceneTime, originPhase, wetness;

    /** Stable material tag; ModelCache may copy/compare it like any FloatAttribute. */
    public static final class SurfaceAttribute extends FloatAttribute {
        public static final String Alias = "journeySurface";
        public static final long Type = register(Alias);

        public SurfaceAttribute(float kind) { super(Type, kind); }
        @Override public Attribute copy() { return new SurfaceAttribute(value); }
    }

    public ScenicShaderProvider() { super(configuration()); }

    /** Call on the render thread before ModelBatch.begin; no per-frame allocation. */
    public void setScene(double time, double origin, float wetness) {
        this.sceneTime = phase(time);
        this.originPhase = phase(origin);
        this.wetness = Float.isFinite(wetness) ? Math.max(0f, Math.min(1f, wetness)) : 0f;
    }

    private static float phase(double value) {
        if (!Double.isFinite(value)) return 0f;
        double result = value % PATTERN_PERIOD;
        return (float)(result < 0 ? result + PATTERN_PERIOD : result);
    }

    @Override protected Shader createShader(Renderable renderable) {
        String prefix = DefaultShader.createPrefix(renderable, config);
        if (renderable.material.has(SurfaceAttribute.Type)) prefix += "#define journeySurfaceFlag\n";
        return new ScenicShader(renderable, prefix);
    }

    private final class ScenicShader extends DefaultShader {
        ScenicShader(Renderable renderable, String prefix) {
            super(renderable, ScenicShaderProvider.this.config, prefix);
            register("u_journeyScene", new BaseShader.GlobalSetter() {
                @Override public void set(BaseShader shader, int inputID, Renderable item, Attributes attributes) {
                    shader.set(inputID, sceneTime, originPhase, wetness);
                }
            });
            register("u_journeySurface", new BaseShader.LocalSetter() {
                @Override public void set(BaseShader shader, int inputID, Renderable item, Attributes attributes) {
                    FloatAttribute tag = (FloatAttribute)attributes.get(SurfaceAttribute.Type);
                    shader.set(inputID, tag == null ? 0f : tag.value);
                }
            });
        }
    }

    private static DefaultShader.Config configuration() {
        DefaultShader.Config config = new DefaultShader.Config();
        config.numDirectionalLights = 1;
        config.numPointLights = 1;
        config.numSpotLights = 0;
        config.numBones = 0;
        config.vertexShader = replace(DefaultShader.getDefaultVertexShader(), "void main() {", """
                #ifdef journeySurfaceFlag
                varying vec3 v_journeyPosition;
                #endif
                void main() {
                """);
        config.vertexShader = replace(config.vertexShader, "gl_Position = u_projViewTrans * pos;", """
                #ifdef journeySurfaceFlag
                v_journeyPosition = pos.xyz;
                #endif
                gl_Position = u_projViewTrans * pos;
                """);
        String fragment = DefaultShader.getDefaultFragmentShader();
        // Fragment fog avoids fogging an entire terrain face from distant vertices.
        fragment = replace(fragment, "u_fogColor.rgb, v_fog",
                "u_fogColor.rgb, smoothstep(90.0, 225.0, 1.0 / gl_FragCoord.w)");
        // The depth attachment's polygon offset cannot bias packed colour depth.
        fragment = replace(fragment, "return step(v_shadowMapUv.z,", "return step(v_shadowMapUv.z - 0.0009,");
        fragment = replace(fragment, "float getShadow()\n{", "float getShadow()\n{\n"
                + "    if (v_shadowMapUv.x < 0.0 || v_shadowMapUv.x > 1.0 || v_shadowMapUv.y < 0.0 || v_shadowMapUv.y > 1.0 || v_shadowMapUv.z > 1.0) return 1.0;");
        fragment = replace(fragment, "void main() {", SURFACE_FUNCTIONS + "\nvoid main() {");
        fragment = replace(fragment, "\t#if defined(emissiveTextureFlag) && defined(emissiveColorFlag)", """
                #ifdef journeySurfaceFlag
                diffuse.rgb = journeySurface(diffuse.rgb);
                #endif
                	#if defined(emissiveTextureFlag) && defined(emissiveColorFlag)
                """);
        config.fragmentShader = fragment;
        return config;
    }

    private static String replace(String source, String token, String replacement) {
        if (!source.contains(token)) throw new IllegalStateException("libGDX scenery shader anchor changed: " + token);
        return source.replace(token, replacement);
    }

    private static final String SURFACE_FUNCTIONS = """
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
            """;
}
