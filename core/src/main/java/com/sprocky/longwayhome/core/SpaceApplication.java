package com.sprocky.longwayhome.core;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Application.ApplicationType;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Mesh;
import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.VertexAttribute;
import com.badlogic.gdx.graphics.Texture.TextureFilter;
import com.badlogic.gdx.graphics.Texture.TextureWrap;
import com.badlogic.gdx.graphics.g3d.Attribute;
import com.badlogic.gdx.graphics.g3d.Environment;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.Model;
import com.badlogic.gdx.graphics.g3d.ModelBatch;
import com.badlogic.gdx.graphics.g3d.ModelInstance;
import com.badlogic.gdx.graphics.g3d.attributes.BlendingAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.DepthTestAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.FloatAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.IntAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.TextureAttribute;
import com.badlogic.gdx.graphics.g3d.environment.DirectionalLight;
import com.badlogic.gdx.graphics.g3d.environment.PointLight;
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder;
import com.badlogic.gdx.graphics.glutils.ImmediateModeRenderer20;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.Array.ArrayIterator;
import java.util.HashMap;
import java.util.Map;

public final class SpaceApplication extends ApplicationAdapter {
   private final JourneyPlatform platform;
   private final SpaceTour tour = new SpaceTour();
   private JourneyPlatform.Snapshot snapshot;
   private PerspectiveCamera camera;
   private ModelBatch batch;
   private ImmediateModeRenderer20 lines;
   private final Environment environment = new Environment();
   private final DirectionalLight sunLight = new DirectionalLight();
   private final PointLight lamp = new PointLight();
   private final ColorAttribute ambient = new ColorAttribute(ColorAttribute.AmbientLight, 0.05F, 0.05F, 0.07F, 1.0F);
   private final ColorAttribute fog = new ColorAttribute(ColorAttribute.Fog, 0.0F, 0.0F, 0.0F, 1.0F);
   private final Map<String, Texture> textures = new HashMap<>();
   private final Array<Model> models = new Array();
   private final Array<ModelInstance> frame = new Array();
   private Model sphere;
   private Model flatSphere;
   private Model quad;
   private Model ringModel;
   private Model thinRingModel;
   private Model starModel;
   private Model galaxyModel;
   private Model galaxyCore;
   private Model groundModel;
   private Model rocketModel;
   private Model boosterModel;
   private Model padModel;
   private Model shipModel;
   private Model stationModel;
   private Model rockModel;
   private final Map<String, ModelInstance> bodies = new HashMap<>();
   private final Array<ModelInstance> glowPool = new Array();
   private final Array<ModelInstance> smokePool = new Array();
   private final Array<ModelInstance> rimPool = new Array();
   private final Array<ModelInstance> rocks = new Array();
   private int glowUsed;
   private int smokeUsed;
   private int rimUsed;
   private ModelInstance stars;
   private ModelInstance deepField;
   private ModelInstance galaxy;
   private ModelInstance andromeda;
   private ModelInstance triangulum;
   private ModelInstance core;
   private ModelInstance andromedaCore;
   private ModelInstance triangulumCore;
   private ModelInstance cloudLarge;
   private ModelInstance cloudSmall;
   private ModelInstance saturnRing;
   private ModelInstance uranusRing;
   private ModelInstance rocket;
   private ModelInstance boosterLeft;
   private ModelInstance boosterRight;
   private ModelInstance pad;
   private ModelInstance ship;
   private ModelInstance station;
   private ModelInstance ground;
   private ModelInstance sea;
   private ModelInstance earthBelow;
   private ModelInstance cloudsBelow;
   private boolean created;
   private boolean disposed;
   private boolean lampOn;
   private long lastAndroidFrameNanos;
   private boolean resumeZeroDelta;
   private float saveClock;
   private float statusClock;
   private float fade;
   private int paintColor = Integer.MIN_VALUE;
   private int drawn;
   private final float[] clear = new float[3];
   private final double[] eye = new double[3];
   private final double[] target = new double[3];
   private final double[] position = new double[3];
   private final double[] forward = new double[3];
   private final double[] outward = new double[3];
   private final double[] sun = new double[3];
   private final double[] scratch = new double[3];
   private final Vector3 v1 = new Vector3();
   private final Vector3 v2 = new Vector3();
   private final Vector3 v3 = new Vector3();
   private final Vector3 right = new Vector3();
   private final Vector3 up = new Vector3();
   private final Vector3 back = new Vector3();
   private final Vector3 shipAt = new Vector3();
   private final Vector3 sunDir = new Vector3();
   private final Matrix4 basis = new Matrix4();
   private static final Vector3 GALAXY_FACING = new Vector3(-0.4F, 0.62F, 0.62F).nor();
   private ModelInstance[] pending = new ModelInstance[512];
   private final float[] pendingData = new float[2560];
   private int pendingCount;
   private float starAlpha;
   private final Map<String, ModelInstance> moonSkins = new HashMap<>();

   public SpaceApplication(JourneyPlatform platform) {
      this.platform = platform;
   }

   public SpaceTour tour() {
      return this.tour;
   }

   public void checkpoint() {
      this.platform.save(this.tour.toJson());
      this.saveClock = 0.0F;
   }

   public void create() {
      this.tour.restore(this.platform.load());
      this.snapshot = this.platform.snapshot();
      this.camera = new PerspectiveCamera(50.0F, Math.max(1, Gdx.graphics.getWidth()), Math.max(1, Gdx.graphics.getHeight()));
      this.batch = new ModelBatch();
      this.lines = new ImmediateModeRenderer20(4096, false, true, 0);
      this.environment.set(this.ambient);
      this.environment.add(this.sunLight);
      ModelBuilder builder = new ModelBuilder();
      long lit = 25L;
      this.sphere = this.keep(builder.createSphere(1.0F, 1.0F, 1.0F, 56, 28, new Material(), lit));
      this.flatSphere = this.keep(builder.createSphere(1.0F, 1.0F, 1.0F, 40, 20, new Material(), 17L));
      this.quad = this.keep(quadModel(builder));
      this.ringModel = this.keep(annulus(builder, 72, 0.55F));
      this.thinRingModel = this.keep(annulus(builder, 72, 0.93F));
      this.starModel = this.keep(starField(builder, 2600, 91L));
      this.galaxyModel = this.keep(galaxyMesh(builder, true));
      this.galaxyCore = this.keep(galaxyMesh(builder, false));
      this.groundModel = this.keep(builder.createBox(1.0F, 1.0F, 1.0F, new Material(new Attribute[]{ColorAttribute.createDiffuse(Color.WHITE)}), 9L));
      this.rocketModel = this.keep(load(builder, "rocket"));
      this.boosterModel = this.keep(load(builder, "booster"));
      this.padModel = this.keep(load(builder, "pad"));
      this.shipModel = this.keep(load(builder, "ship"));
      this.stationModel = this.keep(load(builder, "station"));
      this.rockModel = this.keep(load(builder, "rock"));

      for (String name : new String[]{"earth", "moon", "mercury", "venus", "mars", "jupiter", "saturn", "uranus", "neptune"}) {
         this.bodies.put(name, this.body(name));
      }

      this.bodies.put("sun", this.unlit(this.flatSphere, "sun", false));
      this.earthBelow = this.body("earth");
      this.cloudLarge = this.clouds();
      this.cloudSmall = this.clouds();
      this.cloudsBelow = this.clouds();
      this.saturnRing = this.unlit(this.ringModel, "saturn_ring", true);
      this.uranusRing = this.unlit(this.thinRingModel, "glow", true);
      this.stars = this.points(this.starModel);
      this.deepField = this.points(this.starModel);
      this.galaxy = this.points(this.galaxyModel);
      this.andromeda = this.points(this.galaxyModel);
      this.triangulum = this.points(this.galaxyModel);
      this.core = this.points(this.galaxyCore);
      this.andromedaCore = this.points(this.galaxyCore);
      this.triangulumCore = this.points(this.galaxyCore);
      this.rocket = new ModelInstance(this.rocketModel);
      this.boosterLeft = new ModelInstance(this.boosterModel);
      this.boosterRight = new ModelInstance(this.boosterModel);
      this.pad = new ModelInstance(this.padModel);
      this.ship = new ModelInstance(this.shipModel);
      this.station = new ModelInstance(this.stationModel);
      this.ground = new ModelInstance(this.groundModel);
      this.sea = new ModelInstance(this.groundModel);

      for (int i = 0; i < 150; i++) {
         this.rocks.add(new ModelInstance(this.rockModel));
      }

      this.created = true;
      this.resize(Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
      this.platform.report("Space tour ready");
   }

   private Model keep(Model model) {
      this.models.add(model);
      return model;
   }

   private Texture texture(String name) {
      Texture t = this.textures.get(name);
      if (t == null) {
         boolean picture = Gdx.files.internal("space/" + name + ".jpg").exists();
         t = new Texture(Gdx.files.internal("space/" + name + (picture ? ".jpg" : ".png")), true);
         t.setFilter(TextureFilter.MipMapLinearLinear, TextureFilter.Linear);
         t.setWrap(TextureWrap.Repeat, TextureWrap.ClampToEdge);
         this.textures.put(name, t);
      }

      return t;
   }

   private ModelInstance body(String name) {
      ModelInstance instance = new ModelInstance(this.sphere);
      ((Material)instance.materials.get(0)).set(TextureAttribute.createDiffuse(this.texture(name)), ColorAttribute.createDiffuse(Color.WHITE));
      return instance;
   }

   private ModelInstance clouds() {
      ModelInstance instance = this.body("earth_clouds");
      ((Material)instance.materials.get(0)).set(new BlendingAttribute(770, 771), new DepthTestAttribute(515, false));
      return instance;
   }

   private ModelInstance unlit(Model model, String name, boolean blended) {
      ModelInstance instance = new ModelInstance(model);
      Material m = (Material)instance.materials.get(0);
      m.set(TextureAttribute.createDiffuse(this.texture(name)), ColorAttribute.createDiffuse(Color.WHITE), IntAttribute.createCullFace(0));
      if (blended) {
         m.set(new BlendingAttribute(770, 771), new DepthTestAttribute(515, false));
      }

      return instance;
   }

   private ModelInstance points(Model model) {
      ModelInstance instance = new ModelInstance(model);
      ((Material)instance.materials.get(0))
         .set(
            new Attribute[]{
               TextureAttribute.createDiffuse(this.texture("dot")),
               ColorAttribute.createDiffuse(Color.WHITE),
               IntAttribute.createCullFace(0),
               new BlendingAttribute(770, 1),
               new DepthTestAttribute(515, false)
            }
         );
      return instance;
   }

   private ModelInstance sprite(String name, boolean additive) {
      ModelInstance instance = new ModelInstance(this.quad);
      ((Material)instance.materials.get(0))
         .set(
            new Attribute[]{
               TextureAttribute.createDiffuse(this.texture(name)),
               ColorAttribute.createDiffuse(Color.WHITE),
               IntAttribute.createCullFace(0),
               new BlendingAttribute(770, additive ? 1 : 771),
               new DepthTestAttribute(515, false)
            }
         );
      return instance;
   }

   private static Model quadModel(ModelBuilder builder) {
      Mesh mesh = new Mesh(true, 4, 6, new VertexAttribute[]{VertexAttribute.Position(), VertexAttribute.TexCoords(0)});
      mesh.setVertices(new float[]{-0.5F, -0.5F, 0.0F, 0.0F, 1.0F, 0.5F, -0.5F, 0.0F, 1.0F, 1.0F, 0.5F, 0.5F, 0.0F, 1.0F, 0.0F, -0.5F, 0.5F, 0.0F, 0.0F, 0.0F});
      mesh.setIndices(new short[]{0, 1, 2, 2, 3, 0});
      builder.begin();
      builder.part("quad", mesh, 4, new Material());
      return builder.end();
   }

   private static Model annulus(ModelBuilder builder, int steps, float inner) {
      float[] vertices = new float[(steps + 1) * 2 * 5];
      short[] indices = new short[steps * 6];

      for (int k = 0; k <= steps; k++) {
         float a = (float) (Math.PI * 2) * k / steps;
         float c = MathUtils.cos(a);
         float s = MathUtils.sin(a);
         int at = k * 10;
         vertices[at] = c * inner;
         vertices[at + 2] = s * inner;
         vertices[at + 3] = 0.0F;
         vertices[at + 4] = 0.5F;
         vertices[at + 5] = c;
         vertices[at + 7] = s;
         vertices[at + 8] = 1.0F;
         vertices[at + 9] = 0.5F;
      }

      for (int k = 0; k < steps; k++) {
         int i = k * 6;
         int v = k * 2;
         indices[i] = (short)v;
         indices[i + 1] = (short)(v + 1);
         indices[i + 2] = (short)(v + 3);
         indices[i + 3] = (short)(v + 3);
         indices[i + 4] = (short)(v + 2);
         indices[i + 5] = (short)v;
      }

      Mesh mesh = new Mesh(true, vertices.length / 5, indices.length, new VertexAttribute[]{VertexAttribute.Position(), VertexAttribute.TexCoords(0)});
      mesh.setVertices(vertices);
      mesh.setIndices(indices);
      builder.begin();
      builder.part("ring", mesh, 4, new Material());
      return builder.end();
   }

   private static Model starField(ModelBuilder builder, int count, long seed) {
      SpaceApplication.Dots dots = new SpaceApplication.Dots(count);

      for (int i = 0; i < count; i++) {
         double u = JourneySimulation.noise(seed + i * 3L) * 2.0 - 1.0;
         double a = JourneySimulation.noise(seed + i * 3L + 1L) * Math.PI * 2.0;
         if (i % 3 == 0) {
            u = (JourneySimulation.noise(seed + i * 3L + 2L) - 0.5) * 0.5;
         }

         float s = (float)Math.sqrt(1.0 - u * u);
         float x = s * (float)Math.cos(a);
         float y = (float)u;
         float z = s * (float)Math.sin(a);
         float ty = y * 0.5F - z * 0.866F;
         float tz = y * 0.866F + z * 0.5F;
         double brightness = Math.pow(JourneySimulation.noise(seed + i * 7L + 5L), 5.0);
         double tint = JourneySimulation.noise(seed + i * 11L + 9L);
         float size = (float)(0.0032 + brightness * 0.0095);
         dots.add(x, ty, tz, size, tint < 0.2 ? 1.0F : 0.86F + (float)tint * 0.14F, 0.9F, tint < 0.2 ? 0.78F : 1.0F, (float)(0.5 + brightness * 0.5), null);
      }

      return dots.build(builder);
   }

   private static Model galaxyMesh(ModelBuilder builder, boolean arms) {
      SpaceApplication.Dots dots = new SpaceApplication.Dots(15800);
      Vector3 facing = GALAXY_FACING;
      long seed = arms ? 4242L : 9191L;

      for (int n = 0; n < 15800; n++) {
         int i = arms ? 2600 + n % 9200 : (n < 5200 ? n % 2600 : 11800 + n);
         if (arms) {
            seed = 4242L + n / 9200 * 7717L;
         }

         double a = JourneySimulation.noise(seed + i * 5L);
         double b = JourneySimulation.noise(seed + i * 5L + 1L);
         double c = JourneySimulation.noise(seed + i * 5L + 2L);
         double d = JourneySimulation.noise(seed + i * 5L + 3L);
         double e = JourneySimulation.noise(seed + i * 5L + 4L);
         double gauss = (a + b + c - 1.5) * 1.4;
         double gauss2 = (c + d + e - 1.5) * 1.4;
         float y;
         float size;
         float red;
         float green;
         float blue;
         float alpha;
         float x;
         float z;
         if (i < 2600) {
            double r = Math.abs(gauss) * 9.0;
            double angle = d * Math.PI * 2.0;
            x = (float)(Math.cos(angle) * r * 1.7);
            z = (float)(Math.sin(angle) * r * 0.8);
            y = (float)(gauss2 * 3.2 * Math.exp(-r / 10.0));
            float turnX = x * 0.87F - z * 0.5F;
            float turnZ = x * 0.5F + z * 0.87F;
            x = turnX;
            z = turnZ;
            size = 1.1F + (float)e * 1.5F;
            red = 1.0F;
            green = 0.86F;
            blue = 0.62F;
            alpha = 0.2F + (float)b * 0.12F;
         } else if (i < 11800) {
            int arm = i % 4;
            double r = 11.0 + Math.pow(a, 0.75) * 92.0;
            double angle = arm * Math.PI / 2.0 + Math.log(r / 11.0) / Math.tan(Math.toRadians(13.5)) + gauss2 * (0.16 + 2.2 / r);
            r += gauss * (2.0 + r * 0.035);
            x = (float)(Math.cos(angle) * r);
            z = (float)(Math.sin(angle) * r);
            y = (float)((d - 0.5) * 1.8);
            boolean knot = e > 0.93;
            size = knot ? 1.25F : 0.55F + (float)e * 0.7F;
            red = knot ? 1.0F : 0.68F + (float)b * 0.2F;
            green = knot ? 0.62F : 0.8F;
            blue = knot ? 0.74F : 1.0F;
            alpha = (float)((arm % 2 == 0 ? 0.5 : 0.34) * Math.exp(-r / 70.0)) + (knot ? 0.14F : 0.0F);
         } else {
            double r = -Math.log(1.0 - a * 0.93) * 30.0;
            double angle = b * Math.PI * 2.0;
            x = (float)(Math.cos(angle) * r);
            z = (float)(Math.sin(angle) * r);
            y = (float)((d - 0.5) * 2.4);
            size = 1.6F + (float)e * 2.0F;
            red = 0.95F;
            green = 0.86F;
            blue = 0.74F;
            alpha = 0.06F + (float)c * 0.05F;
         }

         dots.add(x, y, z, size, red, green, blue, alpha, facing);
      }

      return dots.build(builder);
   }

   private static Model load(ModelBuilder builder, String name) {
      JsonValue data = new JsonReader().parse(Gdx.files.internal("space/" + name + ".json"));
      Map<String, Material> materials = new HashMap<>();

      for (JsonValue m = data.get("materials").child; m != null; m = m.next) {
         float[] d = m.get("diffuse").asFloatArray();
         float[] s = m.get("specular").asFloatArray();
         float[] e = m.get("emissive").asFloatArray();
         Material material = new Material(
            m.getString("id"),
            new Attribute[]{
               ColorAttribute.createDiffuse(d[0], d[1], d[2], 1.0F),
               ColorAttribute.createSpecular(s[0], s[1], s[2], 1.0F),
               FloatAttribute.createShininess(m.getFloat("shininess"))
            }
         );
         if (e[0] + e[1] + e[2] > 0.0F) {
            material.set(ColorAttribute.createEmissive(e[0], e[1], e[2], 1.0F));
         }

         materials.put(m.getString("id"), material);
      }

      builder.begin();

      for (JsonValue part = data.get("parts").child; part != null; part = part.next) {
         float[] vertices = part.get("vertices").asFloatArray();
         short[] indices = part.get("indices").asShortArray();
         Mesh mesh = new Mesh(true, vertices.length / 6, indices.length, new VertexAttribute[]{VertexAttribute.Position(), VertexAttribute.Normal()});
         mesh.setVertices(vertices);
         mesh.setIndices(indices);
         builder.part(part.getString("id"), mesh, 4, materials.get(part.getString("material")));
      }

      return builder.end();
   }

   public void resize(int width, int height) {
      if (this.camera != null && width > 0 && height > 0) {
         this.camera.viewportWidth = width;
         this.camera.viewportHeight = height;
      }
   }

   public boolean isResumeZeroDeltaPending() {
      return this.resumeZeroDelta;
   }

   public float consumeFrameDelta(float rawSeconds) {
      if (this.resumeZeroDelta) {
         this.resumeZeroDelta = false;
         return 0.0F;
      } else if (!Float.isFinite(rawSeconds) || rawSeconds <= 0.0F) {
         return 0.0F;
      } else {
         return Math.min(rawSeconds, 0.1F);
      }
   }

   private float frameDelta(boolean android) {
      if (this.resumeZeroDelta) {
         this.resumeZeroDelta = false;
         if (android) {
            this.lastAndroidFrameNanos = System.nanoTime();
         }
         return 0.0F;
      } else if (!android) {
         return Math.min(Gdx.graphics.getDeltaTime(), 0.1F);
      } else {
         long now = System.nanoTime();
         if (this.lastAndroidFrameNanos != 0L) {
            long remaining = 33333333L - (now - this.lastAndroidFrameNanos);
            if (remaining > 0L) {
               try {
                  Thread.sleep(remaining / 1000000L, (int)(remaining % 1000000L));
               } catch (InterruptedException var7) {
                  Thread.currentThread().interrupt();
               }

               now = System.nanoTime();
            }
         }

         float dt = this.lastAndroidFrameNanos == 0L ? 0.033333335F : Math.min((float)(now - this.lastAndroidFrameNanos) * 1.0E-9F, 0.1F);
         this.lastAndroidFrameNanos = now;
         return dt;
      }
   }

   public void render() {
      if (this.created && !this.disposed) {
         boolean android = Gdx.app.getType() == ApplicationType.Android;
         this.snapshot = this.platform.snapshot();
         if (android && !this.snapshot.paused) {
            Gdx.graphics.setContinuousRendering(true);
         }

         float dt = this.frameDelta(android);
         if (!this.snapshot.paused) {
            this.tour.advance(dt, this.snapshot.charging, this.snapshot.batteryPercent);
         }

         this.livery();
         this.frame.clear();
         this.glowUsed = this.smokeUsed = this.rimUsed = 0;
         this.fade = 0.0F;
         this.starAlpha = 0.0F;
         this.clear[0] = this.clear[1] = this.clear[2] = 0.0F;
         this.lamp(false, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
         this.environment.remove(ColorAttribute.Fog);
         this.ambient.color.set(0.05F, 0.05F, 0.07F, 1.0F);
         SpaceTour.Stage stage = this.tour.stage();
         float fov = (float)this.tour.camera(this.eye, this.target);
         float aspect = this.camera.viewportWidth / this.camera.viewportHeight;
         if (aspect < 1.0F) {
            fov = Math.max(fov, 114.59155F * (float)Math.atan(Math.tan(Math.toRadians(fov * 0.66) / 2.0) / aspect));
         }

         this.camera.fieldOfView = fov;
         this.camera.position.set((float)this.eye[0], (float)this.eye[1], (float)this.eye[2]);
         this.camera.up.set(0.0F, 1.0F, 0.0F);
         if (SpaceTour.isPass(stage)) {
            this.tour.craft(this.position, this.forward, this.outward);
            this.camera.up.set((float)this.outward[0], (float)this.outward[1], (float)this.outward[2]);
         }

         this.camera.lookAt((float)this.target[0], (float)this.target[1], (float)this.target[2]);
         this.camera.near = 0.3F;
         this.camera.far = 4000.0F;
         switch (stage) {
            case PAD:
            case ASCENT:
               this.launch(stage);
               break;
            case BELT:
               this.belt();
               break;
            case SYSTEM:
            case DRIFT:
               this.system(stage);
               break;
            case GALAXY:
            case BEYOND:
               this.galaxies(stage);
               break;
            case RETURN:
               this.homecoming();
               break;
            default:
               this.pass(stage);
         }

         this.camera.update();

         for (int i = 0; i < this.pendingCount; i++) {
            this.place(i);
         }

         this.pendingCount = 0;
         if (this.starAlpha > 0.01F) {
            float reach = this.camera.far * 0.85F;
            this.stars.transform.setToTranslation(this.camera.position).scale(reach, reach, reach);
            ((ColorAttribute)((Material)this.stars.materials.get(0)).get(ColorAttribute.Diffuse)).color.set(1.0F, 1.0F, 1.0F, Math.min(1.0F, this.starAlpha));
            this.frame.add(this.stars);
         }

         this.cuts(stage);
         Gdx.gl.glViewport(0, 0, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
         Gdx.gl.glClearColor(this.clear[0], this.clear[1], this.clear[2], 1.0F);
         Gdx.gl.glClear(16640);
         this.batch.begin(this.camera);
         this.batch.render(this.frame, this.environment);
         this.batch.end();
         this.drawn = this.frame.size;
         if (stage == SpaceTour.Stage.SYSTEM || stage == SpaceTour.Stage.DRIFT) {
            this.orbitsAndTrails(stage);
         }

         if (this.fade > 0.003F) {
            this.veil(this.fade);
         }

         this.saveClock += dt;
         this.statusClock += dt;
         if (this.saveClock >= 5.0F) {
            this.checkpoint();
         }

         if (this.statusClock >= 1.0F) {
            this.platform.report(this.tour.status());
            this.statusClock = 0.0F;
         }

         if (android && this.snapshot.paused) {
            this.checkpoint();
            Gdx.graphics.setContinuousRendering(false);
            this.lastAndroidFrameNanos = 0L;
         }
      }
   }

   private void livery() {
      if (this.snapshot.carColor != this.paintColor) {
         this.paintColor = this.snapshot.carColor;
         float r = 0.86F;
         float g = 0.3F;
         float b = 0.16F;
         if (this.paintColor >= 0) {
            r = (this.paintColor >> 16 & 0xFF) / 255.0F;
            g = (this.paintColor >> 8 & 0xFF) / 255.0F;
            b = (this.paintColor & 0xFF) / 255.0F;
         }

         for (ModelInstance instance : new ModelInstance[]{this.rocket, this.boosterLeft, this.boosterRight, this.ship, this.station}) {
            Material m = instance.getMaterial("paint");
            if (m != null) {
               ((ColorAttribute)m.get(ColorAttribute.Diffuse)).color.set(r, g, b, 1.0F);
            }
         }
      }
   }

   private void cuts(SpaceTour.Stage stage) {
      double t = this.tour.stageSeconds();
      double length = SpaceTour.length(stage);
      boolean softIn = stage == SpaceTour.Stage.ASCENT || stage == SpaceTour.Stage.DRIFT || stage == SpaceTour.Stage.BEYOND;
      boolean softOut = stage == SpaceTour.Stage.PAD || stage == SpaceTour.Stage.SYSTEM || stage == SpaceTour.Stage.GALAXY;
      if (!softIn) {
         this.fade = Math.max(this.fade, 1.0F - (float)(t / 0.9));
      }

      if (!softOut) {
         this.fade = Math.max(this.fade, (float)((t - (length - 0.9)) / 0.9));
      }

      if (stage == SpaceTour.Stage.ASCENT) {
         this.fade = Math.max(this.fade, 1.0F - (float)(Math.abs(t - 0.4 * length) / 0.45));
      }

      this.fade = MathUtils.clamp(this.fade, 0.0F, 1.0F);
   }

   private void veil(float alpha) {
      Gdx.gl.glEnable(3042);
      Gdx.gl.glBlendFunc(770, 771);
      Gdx.gl.glDisable(2929);
      this.lines.begin(this.basis.idt(), 4);
      float[][] corners = new float[][]{{-1.0F, -1.0F}, {1.0F, -1.0F}, {1.0F, 1.0F}, {1.0F, 1.0F}, {-1.0F, 1.0F}, {-1.0F, -1.0F}};

      for (float[] c : corners) {
         this.lines.color(0.0F, 0.0F, 0.0F, alpha);
         this.lines.vertex(c[0], c[1], 0.0F);
      }

      this.lines.end();
      Gdx.gl.glDisable(3042);
   }

   private static Matrix4 axes(Matrix4 m, Vector3 x, Vector3 y, Vector3 z, Vector3 at) {
      float[] v = m.val;
      v[0] = x.x;
      v[1] = x.y;
      v[2] = x.z;
      v[3] = 0.0F;
      v[4] = y.x;
      v[5] = y.y;
      v[6] = y.z;
      v[7] = 0.0F;
      v[8] = z.x;
      v[9] = z.y;
      v[10] = z.z;
      v[11] = 0.0F;
      v[12] = at.x;
      v[13] = at.y;
      v[14] = at.z;
      v[15] = 1.0F;
      return m;
   }

   private void sunlight(float x, float y, float z, float r, float g, float b) {
      this.sunDir.set(x, y, z).nor();
      this.sunLight.set(r, g, b, -this.sunDir.x, -this.sunDir.y, -this.sunDir.z);
   }

   private void lamp(boolean on, float x, float y, float z, float r, float g, float b, float intensity) {
      if (on && !this.lampOn) {
         this.environment.add(this.lamp);
      }

      if (!on && this.lampOn) {
         this.environment.remove(this.lamp);
      }

      this.lampOn = on;
      if (on) {
         this.lamp.set(r, g, b, x, y, z, intensity);
      }
   }

   private ModelInstance ball(ModelInstance instance, float x, float y, float z, float r, float spin, float tilt) {
      instance.transform.setToTranslation(x, y, z).rotate(Vector3.Z, tilt).rotate(Vector3.Y, spin).scale(r * 2.0F, r * 2.0F, r * 2.0F);
      this.frame.add(instance);
      return instance;
   }

   private void sprite(
      Array<ModelInstance> pool, int used, String name, boolean additive, float x, float y, float z, float size, float r, float g, float b, float alpha
   ) {
      if (!(alpha <= 0.003F) && this.pendingCount < this.pending.length) {
         while (used >= pool.size) {
            pool.add(this.sprite(name, additive));
         }

         ModelInstance instance = (ModelInstance)pool.get(used);
         ((ColorAttribute)((Material)instance.materials.get(0)).get(ColorAttribute.Diffuse)).color.set(r, g, b, Math.min(1.0F, alpha));
         int at = this.pendingCount * 5;
         this.pendingData[at] = x;
         this.pendingData[at + 1] = y;
         this.pendingData[at + 2] = z;
         this.pendingData[at + 3] = size;
         this.pendingData[at + 4] = pool == this.rimPool ? 1.0F : 0.0F;
         this.pending[this.pendingCount++] = instance;
      }
   }

   private void place(int index) {
      ModelInstance instance = this.pending[index];
      int at = index * 5;
      float size = this.pendingData[at + 3];
      this.v1.set(this.pendingData[at], this.pendingData[at + 1], this.pendingData[at + 2]);
      if (this.pendingData[at + 4] > 0.0F) {
         this.back.set(this.camera.position).sub(this.v1).nor();
      } else {
         this.back.set(this.camera.direction).scl(-1.0F);
      }

      this.right.set(this.camera.up).crs(this.back).nor();
      this.up.set(this.back).crs(this.right).nor();
      axes(instance.transform, this.right, this.up, this.back, this.v1).scale(size, size, size);
      this.frame.add(instance);
   }

   private void glow(float x, float y, float z, float size, float r, float g, float b, float alpha) {
      this.sprite(this.glowPool, this.glowUsed++, "glow", true, x, y, z, size, r, g, b, alpha);
   }

   private void smoke(float x, float y, float z, float size, float r, float g, float b, float alpha) {
      this.sprite(this.smokePool, this.smokeUsed++, "glow", false, x, y, z, size, r, g, b, alpha);
   }

   private void rim(float x, float y, float z, float size, float r, float g, float b, float alpha) {
      this.sprite(this.rimPool, this.rimUsed++, "rim", true, x, y, z, size, r, g, b, alpha);
   }

   private void starry(float alpha) {
      this.starAlpha = alpha;
   }

   private void halo(float cx, float cy, float cz, float r, float red, float green, float blue, float alpha) {
      float d = this.v1.set((float)this.eye[0], (float)this.eye[1], (float)this.eye[2]).dst(cx, cy, cz);
      if (!(d <= r * 1.02F)) {
         float k = d / (float)Math.sqrt(d * d - r * r);
         this.rim(cx, cy, cz, r * k * 2.0F / 0.8F, red, green, blue, alpha);
      }
   }

   private void glare(float size, float alpha) {
      float reach = this.camera.far * 0.7F;
      this.v2.set(this.camera.position).mulAdd(this.sunDir, reach);
      this.glow(this.v2.x, this.v2.y, this.v2.z, reach * size, 1.0F, 0.96F, 0.86F, alpha);
      this.glow(this.v2.x, this.v2.y, this.v2.z, reach * size * 3.2F, 1.0F, 0.86F, 0.66F, alpha * 0.32F);
   }

   private void pose(ModelInstance instance, double[] at, double[] nose, double[] top, float scale) {
      this.v3.set((float)nose[0], (float)nose[1], (float)nose[2]).nor();
      this.up.set((float)top[0], (float)top[1], (float)top[2]);
      this.right.set(this.up).crs(this.v3).nor();
      this.up.set(this.v3).crs(this.right).nor();
      this.shipAt.set((float)at[0], (float)at[1], (float)at[2]);
      axes(instance.transform, this.right, this.up, this.v3, this.shipAt).scale(scale, scale, scale);
      this.frame.add(instance);
   }

   private void craft(float burn) {
      this.tour.craft(this.position, this.forward, this.outward);
      this.pose(this.ship, this.position, this.forward, this.outward, 1.0F);
      float flicker = 0.85F + 0.15F * MathUtils.sin((float)this.tour.elapsed() * 31.0F);

      for (int side = -1; side <= 1; side += 2) {
         this.v1.set(this.shipAt).mulAdd(this.v3, -1.26F).mulAdd(this.right, side * 0.19F).mulAdd(this.up, 0.03F);
         this.glow(this.v1.x, this.v1.y, this.v1.z, 0.5F * burn * flicker, 0.7F, 0.85F, 1.0F, 0.95F);
         this.v1.mulAdd(this.v3, -0.3F * burn);
         this.glow(this.v1.x, this.v1.y, this.v1.z, 1.1F * burn, 0.35F, 0.6F, 1.0F, 0.5F * burn);
      }
   }

   private void launch(SpaceTour.Stage stage) {
      double p = this.tour.progress();
      double t = this.tour.stageSeconds();
      float hour = this.snapshot.timeHours;
      float day = MathUtils.clamp((float)Math.sin((hour - 6.0F) / 12.0F * Math.PI) * 3.0F + 0.35F, 0.0F, 1.0F);
      float dusk = MathUtils.clamp(1.0F - Math.abs((float)Math.sin((hour - 6.0F) / 12.0F * Math.PI)) * 3.2F, 0.0F, 1.0F)
         * (hour > 4.5F && hour < 19.5F ? 1 : 0);
      float km = (float)this.tour.climbKm();
      float thin = MathUtils.clamp((km - 9.0F) / 60.0F, 0.0F, 1.0F);
      float skyR = MathUtils.lerp(0.015F, 0.36F, day) + dusk * 0.35F;
      float skyG = MathUtils.lerp(0.02F, 0.58F, day) + dusk * 0.12F;
      float skyB = MathUtils.lerp(0.06F, 0.88F, day);
      this.clear[0] = skyR * (1.0F - thin);
      this.clear[1] = skyG * (1.0F - thin);
      this.clear[2] = skyB * (1.0F - thin * 0.97F);
      double angle = (hour - 6.0F) / 12.0F * Math.PI;
      float lift = day > 0.0F ? (float)Math.max(0.18, Math.sin(angle)) : 0.5F;
      this.sunlight(
         day > 0.0F ? (float)Math.cos(angle) * 0.9F : -0.4F,
         lift,
         -0.55F,
         MathUtils.lerp(0.16F, 1.0F, day),
         MathUtils.lerp(0.2F, 0.95F, day) - dusk * 0.15F,
         MathUtils.lerp(0.32F, 0.86F, day) - dusk * 0.3F
      );
      this.ambient.color.set(MathUtils.lerp(0.07F, 0.34F, day), MathUtils.lerp(0.08F, 0.37F, day), MathUtils.lerp(0.13F, 0.42F, day), 1.0F);
      this.starry((1.0F - day) * 0.9F + thin * day);
      if (stage == SpaceTour.Stage.PAD) {
         this.camera.far = 2600.0F;
      }

      boolean below = stage == SpaceTour.Stage.PAD || p < 0.4;
      float alt = (float)this.tour.altitude();
      float rocketY = stage == SpaceTour.Stage.PAD ? alt : 0.0F;
      boolean lit = stage == SpaceTour.Stage.ASCENT || p >= 0.38;
      float ramp = stage == SpaceTour.Stage.PAD ? MathUtils.clamp((float)((p - 0.38) / 0.05), 0.0F, 1.0F) : 1.0F;
      if (stage == SpaceTour.Stage.PAD) {
         this.fog.color.set(this.clear[0] * 0.9F + 0.08F * day, this.clear[1] * 0.9F + 0.08F * day, this.clear[2] * 0.92F + 0.06F * day, 1.0F);
         this.environment.set(this.fog);
         this.ground.transform.setToTranslation(0.0F, -2.4F, 0.0F).scale(5200.0F, 1.0F, 5200.0F);
         ((ColorAttribute)((Material)this.ground.materials.get(0)).get(ColorAttribute.Diffuse)).color.set(0.42F, 0.47F, 0.32F, 1.0F);
         this.sea.transform.setToTranslation(0.0F, -2.3F, -1640.0F).scale(5200.0F, 1.0F, 3000.0F);
         ((ColorAttribute)((Material)this.sea.materials.get(0)).get(ColorAttribute.Diffuse)).color.set(0.1F, 0.3F, 0.46F, 1.0F);
         this.frame.add(this.ground);
         this.frame.add(this.sea);
         this.pad.transform.idt();
         this.frame.add(this.pad);
         if (day < 0.5F) {
            this.lamp(true, 16.0F, 22.0F, 26.0F, 1.0F, 0.9F, 0.7F, 900.0F * (1.0F - day * 2.0F));
         }

         if (lit) {
            for (int i = 0; i < 26; i++) {
               double age = t - 0.41 * SpaceTour.length(stage) + 1.0 - i * 0.42;
               if (!(age <= 0.0)) {
                  double a = JourneySimulation.noise(i * 13L + 3L) * Math.PI * 2.0;
                  double reach = Math.min(60.0, 9.0 * Math.sqrt(age) + age * 2.2);
                  float size = (float)(9.0 + age * 3.4);
                  float fadeOut = (float)Math.max(0.0, 1.0 - age / 16.0);
                  float tone = 0.78F * (0.35F + 0.65F * day) + (age < 1.5 ? 0.25F : 0.0F);
                  this.smoke(
                     (float)(Math.cos(a) * reach),
                     (float)(1.5 + size * 0.22 + age * 0.5),
                     (float)(Math.sin(a) * reach * 0.9 - age * 1.4),
                     size,
                     tone,
                     tone * 0.97F,
                     tone * 0.93F,
                     0.55F * fadeOut
                  );
               }
            }
         }
      } else if (!below) {
         float k = (float)((p - 0.4) / 0.6);
         float depth = 60.0F + 200.0F * k;
         float radius = 620.0F;
         this.earthBelow
            .transform
            .setToTranslation(0.0F, -radius - depth, 0.0F)
            .rotate(Vector3.X, -84.0F)
            .rotate(Vector3.Y, 84.0F + (float)t * 0.25F)
            .scale(radius * 2.0F, radius * 2.0F, radius * 2.0F);
         this.frame.add(this.earthBelow);
         this.cloudsBelow
            .transform
            .setToTranslation(0.0F, -radius - depth, 0.0F)
            .rotate(Vector3.X, -84.0F)
            .rotate(Vector3.Y, 120.0F + (float)t * 0.45F)
            .scale(radius * 2.008F, radius * 2.008F, radius * 2.008F);
         this.frame.add(this.cloudsBelow);
         this.halo(0.0F, -radius - depth, 0.0F, radius, 0.35F, 0.62F, 1.0F, 0.9F);
         this.sunlight(0.62F, 0.5F, 0.6F, 1.0F, 0.97F, 0.9F);
         this.ambient.color.set(0.1F, 0.11F, 0.14F, 1.0F);
         this.clear[0] = this.clear[0] * 0.5F;
         this.clear[1] = this.clear[1] * 0.5F;
         this.clear[2] = this.clear[2] * 0.6F;
      }

      this.rocket.transform.setToTranslation(0.0F, rocketY, 0.0F);
      this.frame.add(this.rocket);
      double away = stage == SpaceTour.Stage.ASCENT ? (p - 0.52) * SpaceTour.length(stage) : -1.0;

      for (int side = -1; side <= 1; side += 2) {
         ModelInstance booster = side < 0 ? this.boosterLeft : this.boosterRight;
         if (away <= 0.0) {
            booster.transform.setToTranslation(side * 3.25F, rocketY - 0.4F, 0.0F);
         } else {
            float d = (float)away;
            if (d > 9.0F) {
               continue;
            }

            booster.transform
               .setToTranslation(side * (3.25F + d * 2.6F + d * d * 0.5F), rocketY - 0.4F - d * 3.2F - d * d * 1.7F, d * 1.1F)
               .rotate(Vector3.Z, -side * d * 16.0F)
               .rotate(Vector3.X, d * 9.0F);
         }

         this.frame.add(booster);
      }

      if (lit) {
         float flicker = 0.9F + 0.1F * MathUtils.sin((float)this.tour.elapsed() * 37.0F);
         float wide = 1.0F + thin * 1.1F;
         float reach = 1.0F + thin * 0.7F;

         for (int ix = 0; ix < 16; ix++) {
            float y = rocketY - 1.5F - ix * 2.5F * reach;
            float size = (6.0F + ix * 1.5F) * wide * flicker * ramp;
            this.glow(
               MathUtils.sin(ix * 2.1F + (float)t * 9.0F) * 0.25F * ix * 0.2F,
               y,
               0.0F,
               size,
               1.0F,
               0.74F - ix * 0.02F,
               0.36F - ix * 0.012F,
               (0.62F - ix * 0.034F) * ramp * (1.0F - thin * 0.45F)
            );
         }

         this.glow(0.0F, rocketY - 0.5F, 0.0F, 9.0F * ramp, 1.0F, 0.95F, 0.8F, ramp);
         if (away <= 0.0) {
            for (int side = -1; side <= 1; side += 2) {
               for (int ix = 0; ix < 6; ix++) {
                  this.glow(
                     side * 3.25F,
                     rocketY - 2.0F - ix * 3.6F * reach,
                     0.0F,
                     (4.5F + ix * 2) * wide * flicker * ramp,
                     1.0F,
                     0.8F - ix * 0.05F,
                     0.5F - ix * 0.05F,
                     (0.85F - ix * 0.12F) * ramp
                  );
               }
            }
         }

         if (below && thin < 0.9F) {
            for (int ix = 0; ix < 14; ix++) {
               float y = rocketY - 30.0F - ix * 16;
               float size = 13.0F + ix * 5.5F;
               float tone = (0.8F - ix * 0.012F) * (0.35F + 0.65F * day);
               if (stage != SpaceTour.Stage.PAD || !(y < 6.0F)) {
                  this.smoke(
                     (float)Math.sin(ix * 1.7 + t * 0.4) * (1.5F + ix * 0.5F),
                     y,
                     (float)Math.cos(ix * 2.3) * (1.0F + ix * 0.4F),
                     size,
                     tone,
                     tone,
                     tone,
                     (0.5F - ix * 0.028F) * ramp * (1.0F - thin)
                  );
               }
            }
         }

         if (day < 0.6F || !below) {
            this.lamp(true, 0.0F, rocketY - 6.0F, 0.0F, 1.0F, 0.7F, 0.4F, 700.0F * ramp);
         }
      }
   }

   private void pass(SpaceTour.Stage stage) {
      double e = this.tour.elapsed();
      SpaceTour.sunDirection(stage, this.sun);
      this.sunlight((float)this.sun[0], (float)this.sun[1], (float)this.sun[2], 1.0F, 0.97F, 0.92F);
      float r = (float)SpaceTour.radius(stage);
      this.starry(stage == SpaceTour.Stage.SUN ? 0.5F : 1.0F);
      switch (stage) {
         case EARTH:
            this.ball(this.bodies.get("earth"), 0.0F, 0.0F, 0.0F, r, (float)e * 1.1F + 150.0F, 18.0F);
            this.ball(this.cloudLarge, 0.0F, 0.0F, 0.0F, r * 1.006F, (float)e * 1.6F + 20.0F, 18.0F);
            this.halo(0.0F, 0.0F, 0.0F, r, 0.35F, 0.62F, 1.0F, 0.95F);
            this.ball(this.bodies.get("moon"), 150.0F, 30.0F, -190.0F, 3.4F, 40.0F, 0.0F);
            this.glare(0.035F, 1.0F);
            break;
         case MOON:
            this.ball(this.bodies.get("moon"), 0.0F, 0.0F, 0.0F, r, (float)e * 0.25F + 200.0F, 4.0F);
            this.ball(this.bodies.get("earth"), -190.0F, 46.0F, -230.0F, 13.0F, (float)e * 1.1F, 18.0F);
            this.ball(this.cloudSmall, -190.0F, 46.0F, -230.0F, 13.1F, (float)e * 1.5F, 18.0F);
            this.halo(-190.0F, 46.0F, -230.0F, 13.0F, 0.35F, 0.62F, 1.0F, 0.8F);
            this.glare(0.035F, 1.0F);
            break;
         case MARS:
            this.ball(this.bodies.get("mars"), 0.0F, 0.0F, 0.0F, r, (float)e * 1.0F, 25.0F);
            this.halo(0.0F, 0.0F, 0.0F, r, 1.0F, 0.62F, 0.42F, 0.35F);
            this.ball((ModelInstance)this.rocks.get(0), 24.0F, 3.0F, 9.0F, 0.5F, (float)e * 8.0F, 20.0F);
            this.ball((ModelInstance)this.rocks.get(1), -30.0F, -4.0F, -18.0F, 0.34F, (float)e * 5.0F, 60.0F);
            this.glare(0.027F, 0.95F);
            break;
         case JUPITER:
            this.ball(this.bodies.get("jupiter"), 0.0F, 0.0F, 0.0F, r, (float)e * 2.4F, 3.0F);
            this.moons(
               r, e, new float[]{1.9F, 2.5F, 3.3F, 4.6F}, new float[]{0.62F, 0.54F, 0.86F, 0.8F}, new String[]{"venus", "moon", "mercury", "moon"}, 3.0F
            );
            this.glare(0.016F, 0.9F);
            break;
         case SATURN:
            this.ball(this.bodies.get("saturn"), 0.0F, 0.0F, 0.0F, r, (float)e * 2.2F, 0.0F);
            this.saturnRing.transform.idt().scale(r * 2.27F, 1.0F, r * 2.27F);
            this.frame.add(this.saturnRing);
            this.moons(r, e, new float[]{2.9F, 3.6F, 4.8F}, new float[]{0.5F, 0.9F, 0.42F}, new String[]{"moon", "venus", "mercury"}, 0.0F);
            this.glare(0.012F, 0.85F);
            break;
         case URANUS:
            this.ball(this.bodies.get("uranus"), 0.0F, 0.0F, 0.0F, r, (float)e * 2.0F, 82.0F);
            this.uranusRing.transform.idt().rotate(Vector3.Z, 82.0F).scale(r * 2.05F, 1.0F, r * 2.05F);
            ((ColorAttribute)((Material)this.uranusRing.materials.get(0)).get(ColorAttribute.Diffuse)).color.set(0.7F, 0.8F, 0.86F, 0.5F);
            this.frame.add(this.uranusRing);
            this.halo(0.0F, 0.0F, 0.0F, r, 0.6F, 0.9F, 0.95F, 0.35F);
            this.glare(0.009F, 0.8F);
            break;
         case NEPTUNE:
            this.ball(this.bodies.get("neptune"), 0.0F, 0.0F, 0.0F, r, (float)e * 2.0F, 28.0F);
            this.halo(0.0F, 0.0F, 0.0F, r, 0.35F, 0.5F, 1.0F, 0.45F);
            this.ball(this.bodies.get("moon"), 44.0F, 8.0F, 30.0F, 1.6F, (float)e, 0.0F);
            this.glare(0.008F, 0.75F);
            break;
         case VENUS:
            this.ball(this.bodies.get("venus"), 0.0F, 0.0F, 0.0F, r, (float)(-e) * 0.5F, 3.0F);
            this.halo(0.0F, 0.0F, 0.0F, r, 1.0F, 0.9F, 0.62F, 0.8F);
            this.glare(0.05F, 1.0F);
            break;
         case MERCURY:
            this.ball(this.bodies.get("mercury"), 0.0F, 0.0F, 0.0F, r, (float)e * 0.4F, 0.0F);
            this.glare(0.085F, 1.0F);
            break;
         case SUN:
            ModelInstance star = this.ball(this.bodies.get("sun"), 0.0F, 0.0F, 0.0F, r, (float)e * 0.6F, 7.0F);
            TextureAttribute surface = (TextureAttribute)((Material)star.materials.get(0)).get(TextureAttribute.Diffuse);
            surface.offsetU = (float)(e * 0.0016 % 1.0);
            this.glow(0.0F, 0.0F, 0.0F, r * 2.9F, 1.0F, 0.78F, 0.36F, 0.85F);
            this.glow(0.0F, 0.0F, 0.0F, r * 4.6F, 1.0F, 0.62F, 0.22F, 0.5F);
            this.glow(0.0F, 0.0F, 0.0F, r * 8.5F, 1.0F, 0.5F, 0.18F, 0.28F);
            this.tour.craft(this.position, this.forward, this.outward);
            this.sunlight((float)(-this.position[0]), (float)(-this.position[1]), (float)(-this.position[2]), 1.0F, 0.9F, 0.72F);
            this.ambient.color.set(0.5F, 0.36F, 0.24F, 1.0F);
      }

      if (SpaceTour.hasStation(stage)) {
         SpaceTour.station(stage, this.scratch, this.outward);
         SpaceTour.passPath(stage, 0.5, this.position);
         SpaceTour.passPath(stage, 0.502, this.forward);
         this.v3.set((float)(-this.outward[0]), (float)(-this.outward[1]), (float)(-this.outward[2])).nor();
         this.up
            .set((float)(this.forward[0] - this.position[0]), (float)(this.forward[1] - this.position[1]), (float)(this.forward[2] - this.position[2]))
            .nor();
         this.right.set(this.up).crs(this.v3).nor();
         this.up.set(this.v3).crs(this.right).nor();
         this.v1.set((float)this.scratch[0], (float)this.scratch[1], (float)this.scratch[2]);
         axes(this.station.transform, this.v3, this.right, this.up, this.v1).scale(0.6F, 0.6F, 0.6F);
         this.frame.add(this.station);
         float blink = (float)(e * 0.8 % 1.0) < 0.12F ? 1.0F : 0.0F;
         this.glow(
            this.v1.x + this.right.x * 1.17F - this.up.x * 0.3F,
            this.v1.y + this.right.y * 1.17F - this.up.y * 0.3F,
            this.v1.z + this.right.z * 1.17F - this.up.z * 0.3F,
            0.4F,
            1.0F,
            0.2F,
            0.15F,
            blink
         );
         float held = (float)this.tour.berth();
         if (held > 0.9F) {
            this.glow(
               this.v1.x + this.v3.x * 0.95F + this.right.x * 0.42F,
               this.v1.y + this.v3.y * 0.95F + this.right.y * 0.42F,
               this.v1.z + this.v3.z * 0.95F + this.right.z * 0.42F,
               0.5F,
               0.3F,
               1.0F,
               0.5F,
               0.55F + 0.45F * MathUtils.sin((float)e * 1.6F)
            );
         }
      }

      this.craft(this.tour.mooring() == SpaceTour.Mooring.DOCKED ? 0.0F : (float)(1.0 - this.tour.berth() * 0.8));
   }

   private void moons(float r, double e, float[] orbit, float[] size, String[] skin, float tilt) {
      for (int i = 0; i < orbit.length; i++) {
         double a = e * 0.22 / Math.pow(orbit[i], 1.5) * 6.0 + i * 2.1;
         float x = (float)Math.cos(a) * r * orbit[i];
         float z = (float)Math.sin(a) * r * orbit[i];
         ModelInstance moon = i < this.rocks.size ? this.moonBall(i, skin[i]) : null;
         if (moon != null) {
            this.ball(moon, x, z * MathUtils.sinDeg(tilt), z * MathUtils.cosDeg(tilt), size[i], (float)e * 3.0F, 0.0F);
         }
      }
   }

   private ModelInstance moonBall(int i, String skin) {
      String key = skin + i;
      ModelInstance instance = this.moonSkins.get(key);
      if (instance == null) {
         instance = this.body(skin);
         this.moonSkins.put(key, instance);
      }

      return instance;
   }

   private void belt() {
      double e = this.tour.elapsed();
      this.sunlight(-0.45F, 0.5F, -0.74F, 1.0F, 0.96F, 0.9F);
      this.ambient.color.set(0.08F, 0.08F, 0.09F, 1.0F);
      this.starry(1.0F);
      this.glare(0.02F, 0.9F);

      for (int i = 0; i < 150; i++) {
         float size = (float)SpaceTour.rock(i, this.scratch);
         float var10001 = (float)this.scratch[0];
         float var10002 = (float)this.scratch[1];
         ((ModelInstance)this.rocks.get(i))
            .transform
            .setToTranslation(var10001, var10002, (float)this.scratch[2])
            .rotate(Vector3.Y, (float)(e * (8 + i % 7 * 3) + i * 40))
            .rotate(Vector3.X, (float)(e * (5 + i % 5 * 4) + i * 70))
            .scale(size, size, size);
         this.frame.add((ModelInstance)this.rocks.get(i));
      }

      this.craft(1.0F);
   }

   private void system(SpaceTour.Stage stage) {
      double e = this.tour.elapsed();
      double p = this.tour.progress();
      this.tour.sun(this.sun);
      float sx = (float)this.sun[0];
      float sy = (float)this.sun[1];
      float sz = (float)this.sun[2];
      this.sunlight(0.0F, 1.0F, 0.0F, 0.0F, 0.0F, 0.0F);
      this.lamp(true, sx, sy, sz, 1.0F, 0.96F, 0.88F, 120.0F);
      this.ambient.color.set(0.28F, 0.28F, 0.3F, 1.0F);
      this.camera.far = 3000.0F;
      this.starry(1.0F);
      ModelInstance star = this.ball(this.bodies.get("sun"), sx, sy, sz, 1.5F, (float)e * 6.0F, 7.0F);
      ((TextureAttribute)((Material)star.materials.get(0)).get(TextureAttribute.Diffuse)).offsetU = 0.0F;
      this.glow(sx, sy, sz, 7.0F, 1.0F, 0.8F, 0.4F, 0.9F);
      this.glow(sx, sy, sz, 16.0F, 1.0F, 0.6F, 0.25F, 0.4F);
      String[] names = new String[]{"mercury", "venus", "earth", "mars", "jupiter", "saturn", "uranus", "neptune"};

      for (int i = 0; i < names.length; i++) {
         this.tour.planet(i, 0.0, this.scratch);
         float r = (float)SpaceTour.ORBIT_SIZE[i];
         this.ball(
            this.bodies.get(names[i]), (float)this.scratch[0], (float)this.scratch[1], (float)this.scratch[2], r, (float)e * 40.0F, i == 6 ? 82.0F : 12.0F
         );
         if (i == 5) {
            this.saturnRing
               .transform
               .setToTranslation((float)this.scratch[0], (float)this.scratch[1], (float)this.scratch[2])
               .rotate(Vector3.Z, 20.0F)
               .scale(r * 2.3F, 1.0F, r * 2.3F);
            this.frame.add(this.saturnRing);
         }
      }
   }

   private void orbitsAndTrails(SpaceTour.Stage stage) {
      double p = this.tour.progress();
      float rings = stage == SpaceTour.Stage.SYSTEM ? MathUtils.clamp((float)p * 6.0F, 0.0F, 1.0F) : MathUtils.clamp(1.0F - (float)p * 5.0F, 0.0F, 1.0F);
      float trails = stage == SpaceTour.Stage.DRIFT ? MathUtils.clamp((float)p * 5.0F - 0.15F, 0.0F, 1.0F) : 0.0F;
      Gdx.gl.glEnable(3042);
      Gdx.gl.glBlendFunc(770, 1);
      Gdx.gl.glEnable(2929);
      Gdx.gl.glDepthMask(false);
      this.tour.sun(this.sun);
      float[][] tint = new float[][]{
         {0.75F, 0.72F, 0.68F},
         {0.95F, 0.85F, 0.6F},
         {0.45F, 0.7F, 1.0F},
         {1.0F, 0.55F, 0.4F},
         {0.95F, 0.8F, 0.65F},
         {0.95F, 0.88F, 0.6F},
         {0.6F, 0.92F, 0.95F},
         {0.45F, 0.6F, 1.0F}
      };
      if (rings > 0.0F) {
         for (int i = 0; i < 8; i++) {
            float r = (float)SpaceTour.orbitRadius(i);
            float width = 0.035F + r * 0.0035F;
            this.lines.begin(this.camera.combined, 4);
            int steps = 72;

            for (int k = 0; k < steps; k++) {
               float a0 = (float) (Math.PI * 2) * k / steps;
               float a1 = (float) (Math.PI * 2) * (k + 1) / steps;
               this.ribbon(this.sun, r - width, r + width, a0, a1, tint[i], 0.4F * rings);
            }

            this.lines.end();
         }
      }

      if (trails > 0.0F) {
         for (int body = -1; body < 8; body++) {
            this.lines.begin(this.camera.combined, 4);
            int steps = body < 0 ? 24 : (body < 4 ? 110 : 60);
            float width = body < 0 ? 0.3F : 0.07F + (float)SpaceTour.ORBIT_SIZE[body] * 0.1F;
            float[] colour = body < 0 ? new float[]{1.0F, 0.8F, 0.45F} : tint[body];
            double shown = Math.min(11.0, this.tour.stageSeconds());

            for (int k = 0; k < steps; k++) {
               double ago0 = shown * k / steps;
               double ago1 = shown * (k + 1) / steps;
               this.trailPoint(body, ago0, this.v1);
               this.trailPoint(body, ago1, this.v2);
               this.v3.set(this.v2).sub(this.v1);
               this.back.set(this.camera.position).sub(this.v1);
               this.right.set(this.v3).crs(this.back).nor().scl(width);
               float alpha0 = trails * (1.0F - (float)(ago0 / 11.0)) * 0.75F;
               float alpha1 = trails * (1.0F - (float)(ago1 / 11.0)) * 0.75F;
               this.lines.color(colour[0], colour[1], colour[2], alpha0);
               this.lines.vertex(this.v1.x - this.right.x, this.v1.y - this.right.y, this.v1.z - this.right.z);
               this.lines.color(colour[0], colour[1], colour[2], alpha0);
               this.lines.vertex(this.v1.x + this.right.x, this.v1.y + this.right.y, this.v1.z + this.right.z);
               this.lines.color(colour[0], colour[1], colour[2], alpha1);
               this.lines.vertex(this.v2.x + this.right.x, this.v2.y + this.right.y, this.v2.z + this.right.z);
               this.lines.color(colour[0], colour[1], colour[2], alpha1);
               this.lines.vertex(this.v2.x + this.right.x, this.v2.y + this.right.y, this.v2.z + this.right.z);
               this.lines.color(colour[0], colour[1], colour[2], alpha1);
               this.lines.vertex(this.v2.x - this.right.x, this.v2.y - this.right.y, this.v2.z - this.right.z);
               this.lines.color(colour[0], colour[1], colour[2], alpha0);
               this.lines.vertex(this.v1.x - this.right.x, this.v1.y - this.right.y, this.v1.z - this.right.z);
            }

            this.lines.end();
         }
      }

      Gdx.gl.glDepthMask(true);
      Gdx.gl.glDisable(3042);
      Gdx.gl.glDisable(2929);
   }

   private void trailPoint(int body, double ago, Vector3 out) {
      if (body < 0) {
         SpaceTour.sunAt(this.tour.stageSeconds() - ago, this.scratch);
      } else {
         this.tour.planet(body, ago, this.scratch);
      }

      out.set((float)this.scratch[0], (float)this.scratch[1], (float)this.scratch[2]);
   }

   private void ribbon(double[] centre, float inner, float outer, float a0, float a1, float[] colour, float alpha) {
      float cx = (float)centre[0];
      float cy = (float)centre[1];
      float cz = (float)centre[2];
      float c0 = MathUtils.cos(a0);
      float s0 = MathUtils.sin(a0);
      float c1 = MathUtils.cos(a1);
      float s1 = MathUtils.sin(a1);
      float[][] q = new float[][]{
         {c0 * inner, s0 * inner},
         {c0 * outer, s0 * outer},
         {c1 * outer, s1 * outer},
         {c1 * outer, s1 * outer},
         {c1 * inner, s1 * inner},
         {c0 * inner, s0 * inner}
      };

      for (float[] v : q) {
         this.lines.color(colour[0], colour[1], colour[2], alpha);
         this.lines.vertex(cx + v[0], cy, cz + v[1]);
      }
   }

   private void galaxies(SpaceTour.Stage stage) {
      double p = this.tour.progress();
      double e = this.tour.elapsed();
      boolean beyond = stage == SpaceTour.Stage.BEYOND;
      this.camera.near = 1.0F;
      this.camera.far = 9000.0F;
      this.starry(beyond ? 0.0F : MathUtils.clamp(1.0F - (float)p * 2.2F, 0.0F, 1.0F));
      float deep = beyond ? 1.0F : MathUtils.clamp((float)p * 2.0F - 0.6F, 0.0F, 1.0F);
      if (deep > 0.0F) {
         float reach = this.camera.far * 0.8F;
         this.deepField.transform.setToTranslation(this.camera.position).rotate(Vector3.X, 70.0F).rotate(Vector3.Z, 40.0F).scale(reach, reach * 1.0F, reach);
         ((ColorAttribute)((Material)this.deepField.materials.get(0)).get(ColorAttribute.Diffuse)).color.set(1.0F, 0.82F, 0.7F, deep * 0.55F);
         this.frame.add(this.deepField);
      }

      float rise = beyond ? 1.0F : MathUtils.clamp((float)p * 7.0F, 0.0F, 1.0F);
      this.galaxy.transform.idt();
      this.core.transform.idt();
      ((ColorAttribute)((Material)this.galaxy.materials.get(0)).get(ColorAttribute.Diffuse)).color.set(1.0F, 1.0F, 1.0F, rise);
      ((ColorAttribute)((Material)this.core.materials.get(0)).get(ColorAttribute.Diffuse)).color.set(1.0F, 1.0F, 1.0F, rise);
      this.frame.add(this.galaxy);
      this.frame.add(this.core);
      this.glow(0.0F, 0.0F, 0.0F, 34.0F, 1.0F, 0.9F, 0.7F, 0.55F * rise);
      float pulse = 0.75F + 0.25F * MathUtils.sin((float)e * 2.4F);
      float reachOut = this.camera.position.dst(52.0F, 0.0F, 0.0F);
      float marker = MathUtils.clamp(reachOut * 0.035F, 0.6F, 60.0F) * (beyond ? 1.0F - (float)p : 1.0F);
      this.rim(
         52.0F,
         0.0F,
         0.0F,
         marker * (1.2F + 0.15F * pulse),
         0.5F,
         1.0F,
         0.9F,
         beyond ? (float)(1.0 - p * 1.6) : MathUtils.clamp((float)p * 6.0F, 0.0F, 1.0F) * pulse
      );
      this.glow(52.0F, 0.0F, 0.0F, marker * 0.3F, 1.0F, 1.0F, 0.9F, beyond ? (float)(1.0 - p * 1.6) : 1.0F);
      if (beyond || p > 0.5) {
         float show = beyond ? 1.0F : (float)(p - 0.5) * 2.0F;
         this.neighbour(this.andromeda, this.andromedaCore, 540.0F, 120.0F, -400.0F, 1.3F, 70.0F, 0.42F, 1.0F, 0.95F, 0.9F, show);
         this.glow(540.0F, 120.0F, -400.0F, 44.0F, 1.0F, 0.9F, 0.72F, 0.5F * show);
         this.neighbour(this.triangulum, this.triangulumCore, 430.0F, -70.0F, -580.0F, 0.45F, 200.0F, 0.8F, 0.85F, 0.92F, 1.0F, show);
         this.glow(-46.0F, -52.0F, 34.0F, 20.0F, 0.8F, 0.88F, 1.0F, 0.5F * show);
         this.glow(-70.0F, -48.0F, 60.0F, 12.0F, 0.8F, 0.88F, 1.0F, 0.45F * show);
         this.glow(-44.0F, -50.0F, 30.0F, 9.0F, 1.0F, 0.95F, 0.9F, 0.5F * show);
      }
   }

   private void neighbour(
      ModelInstance arms, ModelInstance middle, float x, float y, float z, float scale, float turn, float squash, float r, float g, float b, float alpha
   ) {
      this.right.set(GALAXY_FACING).crs(Vector3.Y).nor();
      this.up.set(this.right).crs(GALAXY_FACING).nor();
      this.right.rotate(GALAXY_FACING, turn);
      this.up.rotate(GALAXY_FACING, turn);
      float[] v = this.basis.idt().val;

      for (int row = 0; row < 3; row++) {
         for (int col = 0; col < 3; col++) {
            float ri = row == 0 ? this.right.x : (row == 1 ? this.right.y : this.right.z);
            float rj = col == 0 ? this.right.x : (col == 1 ? this.right.y : this.right.z);
            float ui = row == 0 ? this.up.x : (row == 1 ? this.up.y : this.up.z);
            float uj = col == 0 ? this.up.x : (col == 1 ? this.up.y : this.up.z);
            float fi = row == 0 ? GALAXY_FACING.x : (row == 1 ? GALAXY_FACING.y : GALAXY_FACING.z);
            float fj = col == 0 ? GALAXY_FACING.x : (col == 1 ? GALAXY_FACING.y : GALAXY_FACING.z);
            v[col * 4 + row] = scale * (ri * rj + squash * ui * uj + fi * fj);
         }
      }

      v[12] = x;
      v[13] = y;
      v[14] = z;

      for (ModelInstance part : new ModelInstance[]{arms, middle}) {
         part.transform.set(this.basis);
         ((ColorAttribute)((Material)part.materials.get(0)).get(ColorAttribute.Diffuse)).color.set(r, g, b, alpha);
         this.frame.add(part);
      }
   }

   private void homecoming() {
      double e = this.tour.elapsed();
      this.sunlight(0.2F, 0.35F, 0.92F, 1.0F, 0.97F, 0.92F);
      this.camera.far = 6000.0F;
      this.starry(1.0F);
      this.ball(this.bodies.get("earth"), 0.0F, 0.0F, 0.0F, 12.6F, (float)e * 1.1F + 150.0F, 18.0F);
      this.ball(this.cloudLarge, 0.0F, 0.0F, 0.0F, 12.68F, (float)e * 1.6F + 20.0F, 18.0F);
      this.halo(0.0F, 0.0F, 0.0F, 12.6F, 0.35F, 0.62F, 1.0F, 0.95F);
      this.ball(this.bodies.get("moon"), 150.0F, 30.0F, -190.0F, 3.4F, 40.0F, 0.0F);
   }

   public String diagnostics() {
      return "{\"stage\":\"" + this.tour.stage() + "\",\"drawn\":" + this.drawn + ",\"sprites\":" + (this.glowUsed + this.smokeUsed + this.rimUsed) + "}";
   }

   public void pause() {
      this.lastAndroidFrameNanos = 0L;
      this.resumeZeroDelta = true;
      if (this.created && !this.disposed) {
         this.checkpoint();
      }
   }

   public void resume() {
      this.lastAndroidFrameNanos = 0L;
      this.resumeZeroDelta = true;
   }

   public void dispose() {
      if (!this.disposed) {
         this.disposed = true;
         if (this.created) {
            this.checkpoint();
         }

         ArrayIterator var1 = this.models.iterator();

         while (var1.hasNext()) {
            Model model = (Model)var1.next();
            model.dispose();
         }

         for (Texture texture : this.textures.values()) {
            texture.dispose();
         }

         if (this.batch != null) {
            this.batch.dispose();
         }

         if (this.lines != null) {
            this.lines.dispose();
         }
      }
   }

   private static final class Dots {
      final float[] vertices;
      final short[] indices;
      int count;
      final Vector3 a = new Vector3();
      final Vector3 b = new Vector3();
      final Vector3 n = new Vector3();

      Dots(int capacity) {
         this.vertices = new float[capacity * 4 * 6];
         this.indices = new short[capacity * 6];
      }

      void add(float x, float y, float z, float size, float r, float g, float bl, float alpha, Vector3 facing) {
         if (this.count * 4 + 4 <= 65535 && (this.count + 1) * 24 <= this.vertices.length) {
            if (facing == null) {
               this.n.set(x, y, z).nor();
            } else {
               this.n.set(facing);
            }

            this.a.set(this.n).crs(Math.abs(this.n.y) < 0.9F ? Vector3.Y : Vector3.X).nor().scl(size / 2.0F);
            this.b.set(this.n).crs(this.a).nor().scl(size / 2.0F);
            float colour = Color.toFloatBits(r, g, bl, alpha);
            int at = this.count * 24;

            for (int k = 0; k < 4; k++) {
               float sa = k != 0 && k != 3 ? 1.0F : -1.0F;
               float sb = k < 2 ? -1.0F : 1.0F;
               this.vertices[at + k * 6] = x + this.a.x * sa + this.b.x * sb;
               this.vertices[at + k * 6 + 1] = y + this.a.y * sa + this.b.y * sb;
               this.vertices[at + k * 6 + 2] = z + this.a.z * sa + this.b.z * sb;
               this.vertices[at + k * 6 + 3] = colour;
               this.vertices[at + k * 6 + 4] = (sa + 1.0F) / 2.0F;
               this.vertices[at + k * 6 + 5] = (sb + 1.0F) / 2.0F;
            }

            int i = this.count * 6;
            int v = this.count * 4;
            this.indices[i] = (short)v;
            this.indices[i + 1] = (short)(v + 1);
            this.indices[i + 2] = (short)(v + 2);
            this.indices[i + 3] = (short)(v + 2);
            this.indices[i + 4] = (short)(v + 3);
            this.indices[i + 5] = (short)v;
            this.count++;
         }
      }

      Model build(ModelBuilder builder) {
         Mesh mesh = new Mesh(
            true,
            this.count * 4,
            this.count * 6,
            new VertexAttribute[]{VertexAttribute.Position(), VertexAttribute.ColorPacked(), VertexAttribute.TexCoords(0)}
         );
         mesh.setVertices(this.vertices, 0, this.count * 24);
         mesh.setIndices(this.indices, 0, this.count * 6);
         builder.begin();
         builder.part("dots", mesh, 4, new Material());
         return builder.end();
      }
   }
}
