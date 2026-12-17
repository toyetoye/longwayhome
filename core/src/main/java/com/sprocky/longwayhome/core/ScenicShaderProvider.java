package com.sprocky.longwayhome.core;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g3d.Attribute;
import com.badlogic.gdx.graphics.g3d.Attributes;
import com.badlogic.gdx.graphics.g3d.Renderable;
import com.badlogic.gdx.graphics.g3d.Shader;
import com.badlogic.gdx.graphics.g3d.attributes.FloatAttribute;
import com.badlogic.gdx.graphics.g3d.shaders.BaseShader;
import com.badlogic.gdx.graphics.g3d.shaders.DefaultShader;
import com.badlogic.gdx.graphics.g3d.utils.DefaultShaderProvider;
import com.badlogic.gdx.math.Vector3;

/**
 * GLES2-safe stylized miniature lighting and procedural surface variations on
 * libGDX's managed default shader. Adds hemisphere bounce, grounded wall AO,
 * analytic Fresnel reflections, wet-asphalt sheen, and soft filmic highlight
 * rolloff while keeping unlit decals untouched.
 */
public final class ScenicShaderProvider extends DefaultShaderProvider {
    public static final float ASPHALT = 1f, GRASS = 2f, PAVEMENT = 3f,
            WATER = 4f, ROOF = 5f, BARK = 6f, WALL = 7f, GLASS = 8f, CAR_PAINT = 9f;
    private static final double PATTERN_PERIOD = 1024.0;
    private float sceneTime, originPhase, wetness, night, golden;
    private final Vector3 camPos = new Vector3(),
            skyColor = new Vector3(0.73f, 0.81f, 0.82f),
            groundColor = new Vector3(0.28f, 0.27f, 0.24f),
            sunDir = new Vector3(0.5f, 0.8f, 0.3f);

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

    /** Updates camera, sky/ground bounce, sun vector, and mood weights; zero allocations. */
    public void setAtmosphere(Vector3 cameraPosition, Color sky, Color ground,
                              Vector3 sunLightDirection, float night, float golden) {
        if (cameraPosition != null) camPos.set(cameraPosition);
        if (sky != null) skyColor.set(sky.r, sky.g, sky.b);
        if (ground != null) groundColor.set(ground.r, ground.g, ground.b);
        if (sunLightDirection != null && sunLightDirection.len2() > 1e-6f) {
            sunDir.set(sunLightDirection).scl(-1f).nor();
        }
        this.night = Float.isFinite(night) ? Math.max(0f, Math.min(1f, night)) : 0f;
        this.golden = Float.isFinite(golden) ? Math.max(0f, Math.min(1f, golden)) : 0f;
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
            register("u_journeyCamPos", new BaseShader.GlobalSetter() {
                @Override public void set(BaseShader shader, int inputID, Renderable item, Attributes attributes) {
                    shader.set(inputID, camPos.x, camPos.y, camPos.z);
                }
            });
            register("u_journeySky", new BaseShader.GlobalSetter() {
                @Override public void set(BaseShader shader, int inputID, Renderable item, Attributes attributes) {
                    shader.set(inputID, skyColor.x, skyColor.y, skyColor.z);
                }
            });
            register("u_journeyGround", new BaseShader.GlobalSetter() {
                @Override public void set(BaseShader shader, int inputID, Renderable item, Attributes attributes) {
                    shader.set(inputID, groundColor.x, groundColor.y, groundColor.z);
                }
            });
            register("u_journeySun", new BaseShader.GlobalSetter() {
                @Override public void set(BaseShader shader, int inputID, Renderable item, Attributes attributes) {
                    shader.set(inputID, sunDir.x, sunDir.y, sunDir.z);
                }
            });
            register("u_journeyMood", new BaseShader.GlobalSetter() {
                @Override public void set(BaseShader shader, int inputID, Renderable item, Attributes attributes) {
                    shader.set(inputID, night, golden, wetness);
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
                #if defined(lightingFlag) || defined(journeySurfaceFlag)
                varying vec3 v_journeyPosition;
                #endif
                void main() {
                """);
        config.vertexShader = replace(config.vertexShader, "gl_Position = u_projViewTrans * pos;", """
                #if defined(lightingFlag) || defined(journeySurfaceFlag)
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
        fragment = replace(fragment, "\t#ifdef fogFlag", """
                #ifdef lightingFlag
                gl_FragColor.rgb = journeyFinish(gl_FragColor.rgb, diffuse.rgb);
                #endif
                	#ifdef fogFlag
                """);
        config.fragmentShader = fragment;
        return config;
    }

    private static String replace(String source, String token, String replacement) {
        if (!source.contains(token)) throw new IllegalStateException("libGDX scenery shader anchor changed: " + token);
        return source.replace(token, replacement);
    }

    private static final String SURFACE_FUNCTIONS = """
            #if defined(lightingFlag) || defined(journeySurfaceFlag)
            #ifdef GL_ES
            #ifdef GL_FRAGMENT_PRECISION_HIGH
            precision highp float;
            #endif
            #endif
            varying vec3 v_journeyPosition;
            #endif

            #ifdef journeySurfaceFlag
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
                } else if (u_journeySurface < 6.5) {
                    float ridges = journeyNoise(vec2((p.x + p.z) * 8.0, p.y * 0.5));
                    result += (ridges - 0.5) * 0.24 * medium;
                    result += (journeyNoise(vec2((p.x + p.z) * 16.0, p.y * 2.0)) - 0.5) * 0.05 * fine;
                } else if (u_journeySurface < 7.5) {
                    float plaster = journeyNoise(vec2(p.x + p.z, p.y) * 0.75);
                    float fineGrain = journeyNoise(vec2(p.x - p.z, p.y * 2.0) * 2.0);
                    result += (plaster - 0.5) * 0.075 * medium + (fineGrain - 0.5) * 0.03 * fine;
                    result *= mix(0.90, 1.0, smoothstep(0.0, 1.3, max(0.0, p.y)));
                }
                return max(vec3(0.0), base * result);
            }
            #endif

            #ifdef lightingFlag
            uniform vec3 u_journeyCamPos;
            uniform vec3 u_journeySky;
            uniform vec3 u_journeyGround;
            uniform vec3 u_journeySun;
            uniform vec3 u_journeyMood; // night, golden, wetness

            vec3 journeyFinish(vec3 lit, vec3 baseDiffuse) {
                #ifdef normalFlag
                vec3 n = normalize(v_normal);
                vec3 hemi = mix(u_journeyGround, u_journeySky, n.y * 0.5 + 0.5);
                lit += baseDiffuse * hemi * mix(0.10, 0.045, u_journeyMood.x);

                float wallMask = 1.0 - smoothstep(0.35, 0.75, abs(n.y));
                float baseAo = mix(0.76, 1.0, smoothstep(0.0, 1.35, max(0.0, v_journeyPosition.y)));
                lit *= mix(1.0, baseAo, wallMask);

                vec3 viewDir = normalize(u_journeyCamPos - v_journeyPosition);
                float ndotv = clamp(dot(n, viewDir), 0.0, 1.0);
                float fresnel = pow(1.0 - ndotv, 3.0);
                vec3 reflDir = reflect(-viewDir, n);
                vec3 envRefl = mix(u_journeyGround * 0.75, u_journeySky * 1.1, clamp(reflDir.y * 0.65 + 0.35, 0.0, 1.0));
                vec3 halfVec = normalize(normalize(u_journeySun) + viewDir);
                float dayMask = 1.0 - u_journeyMood.x * 0.82;

                #ifdef journeySurfaceFlag
                if (u_journeySurface > 7.5 && u_journeySurface < 8.5) {
                    lit += envRefl * (0.16 + 0.48 * fresnel);
                    lit += vec3(1.0, 0.96, 0.88) * pow(max(dot(n, halfVec), 0.0), 64.0) * 0.55 * dayMask;
                } else if (u_journeySurface > 8.5) {
                    lit += envRefl * (0.04 + 0.28 * fresnel);
                    lit += vec3(1.0, 0.97, 0.92) * pow(max(dot(n, halfVec), 0.0), 48.0) * 0.45 * dayMask;
                } else if (u_journeySurface < 1.5 && u_journeyMood.z > 0.01) {
                    vec3 p = v_journeyPosition;
                    p.z += u_journeyScene.y;
                    p.xz = mod(p.xz, 1024.0);
                    float puddle = smoothstep(0.45, 0.78, journeyNoise(p.xz * 0.125));
                    float wetMask = puddle * u_journeyMood.z;
                    lit += envRefl * wetMask * (0.10 + 0.22 * fresnel) * mix(0.42, 0.85, dayMask);
                    lit += vec3(0.95, 0.97, 1.0) * pow(max(dot(n, halfVec), 0.0), 32.0) * wetMask * 0.30 * dayMask;
                } else if (u_journeySurface > 3.5 && u_journeySurface < 4.5) {
                    lit += envRefl * (0.14 + 0.34 * fresnel);
                }
                #endif
                #endif

                vec3 c = max(vec3(0.0), lit);
                return c / (1.0 + max(c - vec3(0.82), vec3(0.0)) * 0.42);
            }
            #endif
            """;
}
