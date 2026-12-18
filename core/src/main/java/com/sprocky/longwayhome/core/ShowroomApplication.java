package com.sprocky.longwayhome.core;

import com.badlogic.gdx.ApplicationListener;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.badlogic.gdx.graphics.g3d.Attribute;
import com.badlogic.gdx.graphics.g3d.Environment;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.Model;
import com.badlogic.gdx.graphics.g3d.ModelBatch;
import com.badlogic.gdx.graphics.g3d.ModelInstance;
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute;
import com.badlogic.gdx.graphics.g3d.environment.DirectionalLight;
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.Array.ArrayIterator;

public final class ShowroomApplication implements ApplicationListener {
   private final ShowroomApplication.Selection selection;
   private ScenicShaderProvider scenicShaders;
   private ModelBatch batch;
   private Environment environment;
   private PerspectiveCamera camera;
   private VehicleModels vehicles;
   private final Array<Model> stage = new Array();
   private final Array<ModelInstance> scenery = new Array();
   private float yaw = 215.0F;
   private float idle = 10.0F;
   private int paintColor = -2;
   private String paint;
   private static final int FLEET = Integer.getInteger("journey.fleet", -1);
   private static final float REACH = Float.parseFloat(System.getProperty("journey.reach", "1"));

   public ShowroomApplication(ShowroomApplication.Selection selection) {
      this.selection = selection;
   }

   public void create() {
      this.scenicShaders = new ScenicShaderProvider();
      this.scenicShaders.applyShowroomCalibration();
      this.batch = new ModelBatch(this.scenicShaders);
      this.environment = new Environment();
      this.environment.set(new ColorAttribute(ColorAttribute.AmbientLight, 0.46F, 0.48F, 0.52F, 1.0F));
      this.environment.add(new DirectionalLight().set(1.0F, 0.96F, 0.88F, -0.45F, -0.8F, -0.4F));
      this.environment.add(new DirectionalLight().set(0.3F, 0.36F, 0.48F, 0.6F, -0.25F, 0.55F));
      this.environment.add(new DirectionalLight().set(0.22F, 0.22F, 0.2F, 0.1F, -0.3F, 0.9F));
      this.camera = new PerspectiveCamera(38.0F, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
      this.camera.near = 0.5F;
      this.camera.far = 90.0F;
      this.vehicles = new VehicleModels(FLEET >= 0, true);
      this.disc(60.0F, 0.1F, -0.12F, 0.085F, 0.095F, 0.11F);
      this.disc(8.3F, 0.1F, 0.02F, 0.78F, 0.62F, 0.25F);
      this.disc(7.7F, 0.16F, 0.05F, 0.17F, 0.19F, 0.215F);
      this.resize(Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
   }

   public boolean usesCalibratedScenicShader() {
      return this.scenicShaders != null && this.vehicles != null && this.vehicles.isRigidV2();
   }

   private void disc(float diameter, float height, float y, float r, float g, float b) {
      Material material = new Material(new Attribute[]{
         ColorAttribute.createDiffuse(r, g, b, 1.0F),
         ColorAttribute.createSpecular(0.1F, 0.1F, 0.1F, 1.0F),
         ScenicShaderProvider.RigidAttribute.INSTANCE
      });
      Model model = new ModelBuilder().createCylinder(diameter, height, diameter, 56, material, 9L);
      this.stage.add(model);
      ModelInstance instance = new ModelInstance(model);
      instance.transform.setToTranslation(0.0F, y, 0.0F);
      this.scenery.add(instance);
   }

   public void resize(int width, int height) {
      if (this.camera != null && width > 0 && height > 0) {
         this.camera.viewportWidth = width;
         this.camera.viewportHeight = height;
         float aspect = (float)width / height;
         float distance = Math.max(7.0F, 3.0F / ((float)Math.tan(Math.toRadians(19.0)) * aspect)) * REACH;
         this.camera.position.set(0.0F, 0.9F + distance * 0.27F, distance);
         this.camera.up.set(0.0F, 1.0F, 0.0F);
         this.camera.lookAt(0.0F, 0.68F, 0.0F);
         this.camera.update();
      }
   }

   public void render() {
      float dt = Math.min(0.1F, Gdx.graphics.getDeltaTime());
      boolean touched = Gdx.input != null && Gdx.input.isTouched();
      if (touched) {
         this.yaw = this.yaw + Gdx.input.getDeltaX() * 0.35F;
         this.idle = 0.0F;
      } else {
         this.idle += dt;
         if (this.idle > 2.0F) {
            this.yaw += dt * 14.0F;
         }
      }

      this.yaw = (this.yaw % 360.0F + 360.0F) % 360.0F;
      Gdx.gl.glViewport(0, 0, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
      Gdx.gl.glClearColor(0.085F, 0.095F, 0.11F, 1.0F);
      Gdx.gl.glClear(16640);
      int color = this.selection.color();
      if (color != this.paintColor) {
         this.paintColor = color;
         this.paint = color < 0 ? null : String.format("%06x", color & 16777215);
      }

      int model = JourneyPlatform.Snapshot.normalizeCarModel(this.selection.model());
      if (FLEET >= 0) {
         model = FLEET;
         if (FLEET >= 3 && FLEET <= 5 || FLEET == 7) {
            this.paint = null;
         }
      }

      FlagSet flags = FlagSet.releaseV1();
      this.vehicles.beginFrame();
      ModelInstance car = this.vehicles.pose(-1L, model, this.paint, 0.0F, 0.0F, this.yaw, 0.0, 0.0F, 14.0F, false, 0.3F, true);
      if (this.scenicShaders != null && flags.isEnabled(FlagSet.ATELIER_OPTICS)) {
         this.vehicles.applyOpticsAndFinish(car, this.selection.paintFinish(), this.selection.headlightOptics(), 0.3F, flags);
         this.scenicShaders.applyFinishCalibration(VehicleOptics.resolveFinish(this.selection.paintFinish(), flags));
      }
      ModelInstance plate = this.vehicles.plate(car, model, this.selection.plate(), this.selection.plateStyle(), false);
      this.batch.begin(this.camera);
      this.batch.render(this.scenery, this.environment);
      this.batch.render(car, this.environment);
      if (plate != null) {
         this.batch.render(plate, this.environment);
      }

      this.batch.end();
      this.vehicles.endFrame();
   }

   public void turn(float degrees) {
      this.yaw = degrees;
      this.idle = -1000000.0F;
   }

   public void pause() {
   }

   public void resume() {
   }

   public void dispose() {
      if (this.batch != null) {
         this.batch.dispose();
      }

      if (this.vehicles != null) {
         this.vehicles.dispose();
      }

      ArrayIterator var1 = this.stage.iterator();

      while (var1.hasNext()) {
         Model model = (Model)var1.next();
         model.dispose();
      }

      this.stage.clear();
      this.scenery.clear();
      this.batch = null;
      this.scenicShaders = null;
      this.vehicles = null;
   }

   public interface Selection {
      int model();

      int color();

      String plate();

      default String plateStyle() {
         return Compat.PLATE_PLAIN;
      }

      default String roofCargo() {
         return Compat.CARGO_NONE;
      }

      default String paintFinish() {
         return Compat.FINISH_STANDARD;
      }

      default String headlightOptics() {
         return Compat.OPTICS_HALOGEN;
      }
   }
}
