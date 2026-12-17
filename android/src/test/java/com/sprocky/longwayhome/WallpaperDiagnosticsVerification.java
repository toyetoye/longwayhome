package com.sprocky.longwayhome;

import java.util.concurrent.atomic.AtomicInteger;

/** Plain-JVM contracts for bounded reports and preserving original crash handling. */
public final class WallpaperDiagnosticsVerification {
    public static void main(String[] args) {
        String history = "";
        for (int i = 0; i < 100; i++) history = WallpaperDiagnostics.appendEvent(history, "event-" + i);
        String[] events = history.split("\n");
        check(events.length == WallpaperDiagnostics.MAX_EVENTS, "event retention has a hard count bound");
        check(events[0].equals("event-36") && events[63].equals("event-99"), "retained events preserve oldest-to-newest order");
        check(history.length() <= WallpaperDiagnostics.MAX_HISTORY_CHARS, "history has a hard character bound");

        history = WallpaperDiagnostics.appendEvent("old record without terminator", "new\nrecord\rwith\u0000controls");
        check(history.startsWith("old record without terminator\n"), "unterminated historical record cannot merge with new event");
        check(history.split("\n").length == 2 && !history.contains("\r") && !history.contains("\u0000"), "one event cannot inject extra records or controls");
        String huge = "x".repeat(WallpaperDiagnostics.MAX_HISTORY_CHARS * 4);
        history = WallpaperDiagnostics.appendEvent(huge, huge);
        check(history.length() <= WallpaperDiagnostics.MAX_HISTORY_CHARS, "oversized persisted history and event are bounded");

        RuntimeException failure = new RuntimeException("private journey or media input must not be copied");
        failure.setStackTrace(new StackTraceElement[]{new StackTraceElement("ExampleRenderer", "draw", "ExampleRenderer.java", 42)});
        String details = WallpaperDiagnostics.failureDetails("stage\nwith controls", failure);
        check(!details.contains(failure.getMessage()) && details.contains("RuntimeException")
                && details.contains("ExampleRenderer.draw"), "failure reports keep useful code locations and omit exception messages");
        StackTraceElement[] manyFrames = new StackTraceElement[1000];
        for (int i = 0; i < manyFrames.length; i++) manyFrames[i] = new StackTraceElement("LongClass".repeat(50), "method", "Source.java", i);
        failure.setStackTrace(manyFrames);
        RuntimeException outer = new RuntimeException("outer private input", failure);
        outer.setStackTrace(manyFrames);
        check(WallpaperDiagnostics.failureDetails("test", outer).length() <= WallpaperDiagnostics.MAX_FAILURE_CHARS,
                "deep or lengthy failure reports have a hard bound");

        AtomicInteger delegates = new AtomicInteger();
        Thread current = Thread.currentThread();
        Thread.UncaughtExceptionHandler recorder = WallpaperDiagnostics.crashHandler(null, (thread, original) -> {
            check(thread == current && original == failure, "delegate receives original thread and throwable");
            delegates.incrementAndGet();
        });
        recorder.uncaughtException(current, failure);
        check(delegates.get() == 1, "recording with no context cannot swallow or duplicate original crash handling");
        WallpaperDiagnostics.install(null);
        WallpaperDiagnostics.event(null, "safe no-context event");
        WallpaperDiagnostics.capture(null, "safe no-context failure", failure);
        System.out.println("Wallpaper diagnostics verification passed");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        System.out.println("PASS " + message);
    }
}
