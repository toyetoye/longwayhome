package com.sprocky.longwayhome;

import com.badlogic.gdx.ApplicationAdapter;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Plain-JVM regression of the surface/resume scheduling dependency.
 *
 * The legacy case models the exact main-thread-waits-for-frame dependency in
 * libGDX 1.14.2. The replacement case invokes JourneyLiveWallpaper.onResume()
 * itself, substituting only Android/GL operations at its backend boundaries.
 * It verifies callback order and cancellation, not Samsung display hardware,
 * the actual GLSurfaceView implementation, or GPU/context restoration.
 */
public final class WallpaperResumeVerification {
    public static void main(String[] args) throws Exception {
        verifyLegacyDependency();
        verifyDeferredFrame();
        verifyCancellation();
        System.out.println("Wallpaper resume scheduling verification passed");
    }

    private static void verifyLegacyDependency() throws Exception {
        ExecutorService main = Executors.newSingleThreadExecutor();
        CountDownLatch waitingForFrame = new CountDownLatch(1);
        CountDownLatch frameAvailable = new CountDownLatch(1);
        CountDownLatch surfaceCallback = new CountDownLatch(1);
        Future<?> resume = null;
        try {
            resume = main.submit(() -> {
                waitingForFrame.countDown();
                await(frameAvailable);
            });
            check(waitingForFrame.await(1, TimeUnit.SECONDS), "legacy resume reached its frame wait");
            main.submit(() -> {
                surfaceCallback.countDown();
                frameAvailable.countDown();
            });
            check(!surfaceCallback.await(100, TimeUnit.MILLISECONDS) && !resume.isDone(),
                    "legacy frame wait blocks the queued callback that supplies the new surface");
        } finally {
            // Break the modelled cycle from the test thread so no stuck worker
            // or timing dependency survives this regression case.
            frameAvailable.countDown();
            if (resume != null) resume.get(1, TimeUnit.SECONDS);
            main.shutdownNow();
            check(main.awaitTermination(1, TimeUnit.SECONDS), "legacy simulation leaves no waiting thread");
        }
    }

    private static void verifyDeferredFrame() throws Exception {
        TestWallpaper wallpaper = new TestWallpaper();
        ExecutorService main = Executors.newSingleThreadExecutor();
        ExecutorService render = Executors.newSingleThreadExecutor();
        try {
            // A fresh wallpaper is initialized through create(), without a
            // synthetic resume notification before its first frame.
            main.submit(wallpaper::onResume).get(1, TimeUnit.SECONDS);
            check(wallpaper.resumes.get() == 0 && wallpaper.pending.isEmpty(),
                    "first activation preserves the create-before-resume contract");
            main.submit(wallpaper::onPause).get(1, TimeUnit.SECONDS);

            Future<?> resume = main.submit(wallpaper::onResume);
            Future<?> newSurface = main.submit(() -> wallpaper.surfaceReady = true);
            resume.get(1, TimeUnit.SECONDS);
            newSurface.get(1, TimeUnit.SECONDS);
            check(wallpaper.surfaceReady,
                    "replacement resume returns so the queued surface callback can run");
            check(wallpaper.resumes.get() == 0 && wallpaper.pending.size() == 1,
                    "listener resume waits for a rendered frame instead of running on the main thread");
            AtomicReference<Thread> renderThread = new AtomicReference<>();
            render.submit(() -> {
                renderThread.set(Thread.currentThread());
                wallpaper.drawFrame();
            }).get(1, TimeUnit.SECONDS);
            check(wallpaper.resumes.get() == 1
                            && wallpaper.listenerThread.get() == renderThread.get(),
                    "listener resumes exactly once on the render thread after the surface is ready");
            check(wallpaper.framesRequested.get() == 2 && wallpaper.audioResumes.get() == 1,
                    "initial and later activations request frames; audio resumes on later activation");
        } finally {
            main.shutdownNow();
            render.shutdownNow();
            check(main.awaitTermination(1, TimeUnit.SECONDS)
                            && render.awaitTermination(1, TimeUnit.SECONDS),
                    "replacement simulation leaves no waiting threads");
        }
    }

    private static void verifyCancellation() {
        TestWallpaper wallpaper = new TestWallpaper();
        wallpaper.surfaceReady = true;
        wallpaper.onResume();
        wallpaper.onPause();
        wallpaper.onResume();
        wallpaper.onPause();
        wallpaper.drawFrame();
        check(wallpaper.resumes.get() == 0,
                "locking or hiding the wallpaper cancels a queued resume");

        wallpaper.onResume();
        wallpaper.onResume();
        wallpaper.drawFrame();
        check(wallpaper.resumes.get() == 1,
                "a superseded resume cannot duplicate the latest resume notification");

        wallpaper.onResume();
        wallpaper.onSurfaceUnavailable();
        wallpaper.drawFrame();
        check(wallpaper.resumes.get() == 1,
                "loss of the linked surface cancels queued resume without a blocking pause");

        wallpaper.onPause();
        wallpaper.onResume();
        wallpaper.onDestroy();
        int requestsBeforeLateResume = wallpaper.framesRequested.get();
        wallpaper.onResume();
        wallpaper.drawFrame();
        check(wallpaper.resumes.get() == 1
                        && wallpaper.framesRequested.get() == requestsBeforeLateResume,
                "teardown cancels queued resumes and ignores late activation");
        wallpaper.onDestroy();
        check(wallpaper.destroys.get() == 1, "backend teardown remains idempotent");
    }

    private static final class TestWallpaper extends JourneyLiveWallpaper {
        final Queue<Runnable> pending = new ConcurrentLinkedQueue<>();
        final AtomicInteger resumes = new AtomicInteger();
        final AtomicInteger audioResumes = new AtomicInteger();
        final AtomicInteger framesRequested = new AtomicInteger();
        final AtomicInteger destroys = new AtomicInteger();
        final AtomicReference<Thread> listenerThread = new AtomicReference<>();
        volatile boolean surfaceReady;

        TestWallpaper() {
            super(null);
            listener = new ApplicationAdapter() {
                @Override public void resume() {
                    check(surfaceReady, "listener resume has an available surface in the harness");
                    listenerThread.set(Thread.currentThread());
                    resumes.incrementAndGet();
                }
            };
        }

        @Override protected boolean backendReady() { return true; }
        @Override protected void resumeInputAndSurface() { }
        @Override protected void resumeAudio() { audioResumes.incrementAndGet(); }
        @Override protected void enqueueResume(Runnable runnable) { pending.add(runnable); }
        @Override protected void requestFrame() { framesRequested.incrementAndGet(); }
        @Override protected void pauseBackend() { }
        @Override protected void destroyBackend() { destroys.incrementAndGet(); }

        void drawFrame() {
            if (!surfaceReady) throw new AssertionError("The harness cannot draw before its surface callback");
            Runnable runnable;
            while ((runnable = pending.poll()) != null) runnable.run();
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(2, TimeUnit.SECONDS))
                throw new AssertionError("Unexpected regression harness timeout");
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new AssertionError(error);
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        System.out.println("PASS " + message);
    }
}
