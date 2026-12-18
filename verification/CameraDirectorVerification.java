package verification;

import com.sprocky.longwayhome.core.CameraDirector;
import com.sprocky.longwayhome.core.CameraInputs;
import com.sprocky.longwayhome.core.CameraPose;
import com.sprocky.longwayhome.core.PresentationEvents;

/**
 * M3 / PR #28 verification suite for {@link CameraDirector},
 * {@link CameraInputs}, {@link CameraPose}, and {@link PresentationEvents.State#keyguardLocked()}.
 */
public final class CameraDirectorVerification {
    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    public static void main(String[] args) {
        verifyPresentationKeyguardPreservation();
        verifyLockVsHomeAndZeroParallaxOnLock();
        verifyAspectRatiosAndHiddenZeroInterpolation();
        verifyTenThousandStepBoundedStability();
        System.out.println("CameraDirectorVerification: ALL PASSED");
    }

    private static void verifyPresentationKeyguardPreservation() {
        PresentationEvents.State locked = PresentationEvents.State.DEFAULT
                .withKeyguardLocked(true)
                .withSurfaceMode(PresentationEvents.SurfaceMode.LOCK)
                .withOffsets(0.9F, 0.5F, 0.25F, 0.0F)
                .withViewport(1080, 2400)
                .withVisibility(false);
        require(locked.keyguardLocked()
                        && locked.surfaceMode() == PresentationEvents.SurfaceMode.LOCK
                        && !locked.visible()
                        && locked.width() == 1080
                        && locked.height() == 2400
                        && Math.abs(locked.xOffset() - 0.9F) < 1.0E-6F,
                "PresentationEvents.State chainers must preserve keyguardLocked and geometry");
        System.out.println("PASS PresentationEvents.State keyguardLocked preservation");
    }

    private static void verifyLockVsHomeAndZeroParallaxOnLock() {
        CameraDirector lockDir = new CameraDirector();
        CameraPose lockPose = lockDir.update(CameraInputs.builder()
                .surfaceMode(PresentationEvents.SurfaceMode.LOCK)
                .keyguardLocked(true)
                .visible(true)
                .viewportWidth(1080)
                .viewportHeight(2400)
                .xOffset(0.9F)
                .xOffsetStep(0.25F)
                .dtSeconds(0.016F)
                .build());
        require(lockPose.lockPowerScale() <= 1.0F && lockPose.lockPowerScale() < 0.95F,
                "Lock screen must scale lockPowerScale <= 1.0");
        require(Math.abs(lockPose.panOffsetX()) < 1.0E-6F,
                "Lock screen must suppress launcher horizontal parallax");

        CameraDirector homeDir = new CameraDirector();
        CameraPose homePose = homeDir.update(CameraInputs.builder()
                .surfaceMode(PresentationEvents.SurfaceMode.HOME)
                .keyguardLocked(false)
                .visible(true)
                .viewportWidth(1080)
                .viewportHeight(2400)
                .xOffset(0.9F)
                .xOffsetStep(0.25F)
                .dtSeconds(0.016F)
                .build());
        require(homePose.panOffsetX() > 0.5F && Math.abs(homePose.lockPowerScale() - 1.0F) < 1.0E-6F,
                "Unlocked multi-page HOME must apply bounded horizontal parallax");
        System.out.println("PASS CameraDirector lock/home calibration & lock parallax suppression");
    }

    private static void verifyAspectRatiosAndHiddenZeroInterpolation() {
        CameraDirector director = new CameraDirector();
        CameraPose portrait = director.update(CameraInputs.builder()
                .visible(true)
                .viewportWidth(1080)
                .viewportHeight(2400)
                .xOffset(0.2F)
                .xOffsetStep(0.2F)
                .dtSeconds(0.016F)
                .build());
        CameraPose foldableSquare = director.update(CameraInputs.builder()
                .visible(true)
                .viewportWidth(1856)
                .viewportHeight(2160)
                .xOffset(0.8F)
                .xOffsetStep(0.2F)
                .dtSeconds(0.05F)
                .build());
        require(portrait.isFinite() && foldableSquare.isFinite()
                        && foldableSquare.heightOffsetY() > 0.0F,
                "Foldable/portrait aspect compensation must remain finite and lift calm framing");

        // Offscreen (!visible) must execute ZERO interpolation steps regardless of new inputs or dt.
        CameraPose beforeHidden = director.current();
        for (int i = 0; i < 60; i++) {
            CameraPose duringHidden = director.update(CameraInputs.builder()
                    .visible(false)
                    .surfaceMode(PresentationEvents.SurfaceMode.LOCK)
                    .keyguardLocked(true)
                    .viewportWidth(3440)
                    .viewportHeight(1440)
                    .xOffset(1.0F)
                    .xOffsetStep(0.5F)
                    .dtSeconds(0.033F)
                    .build());
            require(duringHidden.panOffsetX() == beforeHidden.panOffsetX()
                            && duringHidden.heightOffsetY() == beforeHidden.heightOffsetY()
                            && duringHidden.distanceScale() == beforeHidden.distanceScale()
                            && duringHidden.fovScale() == beforeHidden.fovScale(),
                    "!visible frame must perform zero interpolation steps");
        }
        require(director.hiddenFramesSkipped() == 60,
                "Expected hiddenFramesSkipped == 60, got " + director.hiddenFramesSkipped());
        System.out.println("PASS Aspect ratio adaptation & !visible 0-interpolation invariant");
    }

    private static void verifyTenThousandStepBoundedStability() {
        CameraDirector director = new CameraDirector();
        PresentationEvents.SurfaceMode[] modes = PresentationEvents.SurfaceMode.values();
        for (int step = 0; step < 10_000; step++) {
            float x = (float) (0.5 + 0.5 * Math.sin(step * 0.07));
            int w = (step % 3 == 0) ? 1080 : ((step % 3 == 1) ? 2000 : 3440);
            int h = (step % 3 == 0) ? 2400 : ((step % 3 == 1) ? 2000 : 1440);
            CameraPose pose = director.update(CameraInputs.builder()
                    .surfaceMode(modes[step % modes.length])
                    .keyguardLocked((step % 5) == 0)
                    .visible((step % 11) != 0)
                    .viewportWidth(w)
                    .viewportHeight(h)
                    .xOffset(x)
                    .xOffsetStep(0.25F)
                    .dtSeconds(0.25F) // deliberately oversized dt to verify clamping
                    .build());
            require(pose.isFinite()
                            && pose.lockPowerScale() > 0.0F && pose.lockPowerScale() <= 1.0F
                            && Math.abs(pose.panOffsetX()) <= 5.0F
                            && pose.distanceScale() >= 0.75F && pose.distanceScale() <= 1.30F
                            && pose.fovScale() >= 0.85F && pose.fovScale() <= 1.20F,
                    "CameraDirector pose out of bounds at step " + step);
        }
        System.out.println("PASS 10,000-step CameraDirector bounded stability soak");
    }
}
