package com.sprocky.longwayhome.core;

import com.badlogic.gdx.ApplicationListener;

public final class CityHost implements ApplicationListener {
   public static final String[] CITIES = new String[]{"lagos", "nyc", "soccer", "tennis", "riverside"};
   public static final String[] TITLES = new String[]{"Lagos", "New York", "Football match", "Tennis match", "Riverside"};
   static final int LOOK_EVERY = 20;
   private final JourneyPlatform platform;
   private final CityHost.Factory factory;
   private final String fallback;
   private ApplicationListener current;
   private String city;
   private String refused;
   private int width;
   private int height;
   private int frames;
   private boolean paused;

   public CityHost(JourneyPlatform platform, String fallback) {
      this(platform, fallback, CityHost::standard);
   }

   public CityHost(JourneyPlatform platform, String fallback, CityHost.Factory factory) {
      this.platform = platform;
      this.factory = factory;
      this.fallback = known(fallback) ? fallback : "riverside";
   }

   public static ApplicationListener standard(String city, JourneyPlatform platform) {
      return (ApplicationListener)("space".equals(city) ? new SpaceApplication(platform) : new JourneyApplication(platform, WorldProfile.byId(city)));
   }

   public static boolean known(String id) {
      if ("space".equals(id)) {
         return true;
      } else {
         for (String each : CITIES) {
            if (each.equals(id)) {
               return true;
            }
         }

         return false;
      }
   }

   String wanted() {
      String chosen = this.platform.city();
      return known(chosen) ? chosen : this.fallback;
   }

   public String city() {
      return this.city;
   }

   public ApplicationListener current() {
      return this.current;
   }

   private JourneyPlatform scoped(final String id) {
      return new JourneyPlatform() {
         @Override
         public JourneyPlatform.Snapshot snapshot() {
            return CityHost.this.platform.snapshot();
         }

         @Override
         public String load() {
            return CityHost.this.platform.load(id);
         }

         @Override
         public void save(String serialized) {
            CityHost.this.platform.save(id, serialized);
         }

         @Override
         public void report(String message) {
            CityHost.this.platform.report(message);
         }

         @Override
         public String city() {
            return id;
         }

         @Override
         public String load(String other) {
            return CityHost.this.platform.load(other);
         }

         @Override
         public void save(String other, String serialized) {
            CityHost.this.platform.save(other, serialized);
         }
      };
   }

   private void open(String id) {
      ApplicationListener made = this.factory.create(id, this.scoped(id));
      made.create();
      this.current = made;
      this.city = id;
      if (this.width > 0 && this.height > 0) {
         made.resize(this.width, this.height);
      }

      if (this.paused) {
         made.pause();
      }
   }

   public void create() {
      this.open(this.wanted());
   }

   public void resize(int width, int height) {
      this.width = width;
      this.height = height;
      if (this.current != null) {
         this.current.resize(width, height);
      }
   }

   public void render() {
      if (++this.frames >= 20) {
         this.frames = 0;
         String want = this.wanted();
         if (!want.equals(this.refused)) {
            this.refused = null;
            if (!want.equals(this.city)) {
               this.change(want);
            }
         }
      }

      if (this.current != null) {
         this.current.render();
      }
   }

   private void change(String want) {
      String before = this.city;
      ApplicationListener old = this.current;
      this.current = null;
      if (old != null) {
         old.pause();
         old.dispose();
      }

      try {
         this.open(want);
      } catch (LinkageError | RuntimeException var5) {
         this.refused = want;
         this.platform.report("Could not open " + want + ": " + var5.getClass().getSimpleName());
         this.open(before);
      }
   }

   public void pause() {
      this.paused = true;
      if (this.current != null) {
         this.current.pause();
      }
   }

   public void resume() {
      this.paused = false;
      this.frames = 20;
      if (this.current != null) {
         this.current.resume();
      }
   }

   public void dispose() {
      if (this.current != null) {
         this.current.dispose();
      }

      this.current = null;
   }

   public interface Factory {
      ApplicationListener create(String var1, JourneyPlatform var2);
   }
}
