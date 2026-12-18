package com.sprocky.longwayhome.core;

import com.badlogic.gdx.ApplicationListener;

public final class CityHost implements ApplicationListener, PresentationEvents.Receiver {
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
   private volatile PresentationEvents.State presentation = PresentationEvents.State.DEFAULT;

   public CityHost(JourneyPlatform platform, String fallback) {
      this(platform, fallback, FlagSet.releaseV1());
   }

   public CityHost(JourneyPlatform platform, String fallback, FlagSet flags) {
      this(platform, fallback, (id, scopedPlatform) -> standard(id, scopedPlatform, flags));
   }

   public CityHost(JourneyPlatform platform, String fallback, CityHost.Factory factory) {
      this.platform = platform;
      this.factory = factory;
      this.fallback = known(fallback) ? fallback : "riverside";
   }

   public static ApplicationListener standard(String city, JourneyPlatform platform) {
      return standard(city, platform, FlagSet.releaseV1());
   }

   public static ApplicationListener standard(String city, JourneyPlatform platform, FlagSet flags) {
      return (ApplicationListener)("space".equals(city)
            ? new SpaceApplication(platform)
            : new JourneyApplication(platform, WorldProfile.byId(city), flags == null ? FlagSet.defaults() : flags));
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

         @Override
         public OwnerState ownerState() {
            return CityHost.this.platform.ownerState();
         }

         @Override
         public Grants grants() {
            return CityHost.this.platform.grants();
         }
      };
   }

   public boolean isPaused() {
      return this.paused;
   }

   public String refused() {
      return this.refused;
   }

   public PresentationEvents.State presentationState() {
      return this.presentation;
   }

   @Override
   public void onPresentationEvent(PresentationEvents.State state) {
      if (state == null) {
         return;
      }
      this.presentation = state;
      ApplicationListener active = this.current;
      if (active instanceof PresentationEvents.Receiver) {
         ((PresentationEvents.Receiver) active).onPresentationEvent(state);
      }
   }

   private static void pauseSafely(ApplicationListener listener) {
      if (listener != null) {
         try {
            listener.pause();
         } catch (Throwable ignored) {
         }
      }
   }

   private static void disposeSafely(ApplicationListener listener) {
      if (listener != null) {
         try {
            listener.dispose();
         } catch (Throwable ignored) {
         }
      }
   }

   private void open(String id) {
      ApplicationListener made = this.factory.create(id, this.scoped(id));
      if (made == null) {
         throw new IllegalStateException("Factory returned null listener for " + id);
      }
      boolean installed = false;
      try {
         made.create();
         if (this.width > 0 && this.height > 0) {
            made.resize(this.width, this.height);
         }
         if (this.paused) {
            made.pause();
         }
         if (made instanceof PresentationEvents.Receiver) {
            ((PresentationEvents.Receiver) made).onPresentationEvent(this.presentation);
         }
         this.current = made;
         this.city = id;
         installed = true;
      } finally {
         if (!installed) {
            disposeSafely(made);
         }
      }
   }

   public void create() {
      String want = this.wanted();
      try {
         this.open(want);
      } catch (LinkageError | RuntimeException e) {
         this.refused = want;
         this.platform.report("Could not open " + want + ": " + e.getClass().getSimpleName());
         if (!this.fallback.equals(want)) {
            this.open(this.fallback);
         } else {
            throw e;
         }
      }
   }

   public void resize(int width, int height) {
      this.width = width;
      this.height = height;
      if (this.current != null) {
         this.current.resize(width, height);
      }
   }

   public void render() {
      if (this.paused) {
         return;
      }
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
      this.city = null;
      if (old != null) {
         pauseSafely(old);
         disposeSafely(old);
      }

      try {
         this.open(want);
      } catch (LinkageError | RuntimeException e) {
         this.refused = want;
         this.platform.report("Could not open " + want + ": " + e.getClass().getSimpleName());
         if (before != null && !before.equals(want)) {
            try {
               this.open(before);
            } catch (LinkageError | RuntimeException ignored) {
            }
         }
         if (this.current == null && !this.fallback.equals(want) && !this.fallback.equals(before)) {
            try {
               this.open(this.fallback);
            } catch (LinkageError | RuntimeException ignored) {
            }
         }
         if (this.current == null) {
            this.platform.report("Fallback recovery failed for " + want);
         }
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
      ApplicationListener old = this.current;
      this.current = null;
      if (old != null) {
         disposeSafely(old);
      }
   }

   public interface Factory {
      ApplicationListener create(String var1, JourneyPlatform var2);
   }
}
