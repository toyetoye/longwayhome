package com.sprocky.longwayhome;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.os.Build;
import android.os.SystemClock;
import java.time.Instant;
import java.util.List;

/**
 * Small, local lifecycle report. No journey/settings contents, media titles,
 * identifiers or automatic upload are recorded. Failure messages are omitted:
 * an exception message can contain input data, while its class and frames still
 * identify the failing code. Recording must never replace the original failure.
 */
final class WallpaperDiagnostics {
    private static final String PREFERENCES = "wallpaper_diagnostics";
    private static final String EVENTS = "recent_events";
    private static final String FAILURE = "last_failure";
    private static final Object LOCK = new Object();
    static final int MAX_EVENTS = 64;
    static final int MAX_EVENT_CHARS = 360;
    static final int MAX_HISTORY_CHARS = MAX_EVENTS * (MAX_EVENT_CHARS + 1);
    static final int MAX_FAILURE_CHARS = 12000;
    private static boolean installed;

    private WallpaperDiagnostics() { }

    /** Installs once per process, retaining only the application context. */
    static void install(Context context) {
        try {
            if (context == null) return;
            Context application = context.getApplicationContext();
            if (application == null) return;
            synchronized (LOCK) {
                if (installed) return;
                Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
                // Android normally supplies RuntimeInit's handler. Preserve crash
                // semantics even in the exceptional case that no handler exists.
                if (previous == null) {
                    previous = (thread, failure) -> {
                        android.os.Process.killProcess(android.os.Process.myPid());
                        System.exit(10);
                    };
                }
                Thread.setDefaultUncaughtExceptionHandler(crashHandler(application, previous));
                installed = true;
            }
            event(application, "Diagnostics installed; process=" + android.os.Process.myPid());
        } catch (Throwable ignored) {
            // Diagnostics are optional; failure to install must not stop startup.
        }
    }

    /** Package-visible seam to verify that the original crash is always delegated. */
    static Thread.UncaughtExceptionHandler crashHandler(Context context,
            Thread.UncaughtExceptionHandler previous) {
        if (previous == null) throw new IllegalArgumentException("Previous crash handler required");
        return (thread, failure) -> {
            try {
                capture(context, "Uncaught failure on " + singleLine(thread.getName(), 80), failure);
            } finally {
                previous.uncaughtException(thread, failure);
            }
        };
    }

    /** Rare lifecycle events only: no per-frame persistence. Always safe to call. */
    static void event(Context context, String message) {
        try {
            if (context == null) return;
            String entry = stamp() + " " + singleLine(message, MAX_EVENT_CHARS);
            synchronized (LOCK) {
                SharedPreferences preferences = preferences(context);
                String history = preferences.getString(EVENTS, "");
                preferences.edit().putString(EVENTS, appendEvent(history, entry)).apply();
            }
        } catch (Throwable ignored) {
            // Surface and graphics callbacks must never fail because reporting did.
        }
    }

    /** Synchronously persists a bounded failure before the process crash handler runs. */
    static void capture(Context context, String stage, Throwable failure) {
        try {
            if (context == null) return;
            String heading = stamp() + " " + singleLine(stage, 200);
            String details = failureDetails(heading, failure);
            synchronized (LOCK) {
                SharedPreferences preferences = preferences(context);
                String history = preferences.getString(EVENTS, "");
                preferences.edit()
                        .putString(FAILURE, details)
                        .putString(EVENTS, appendEvent(history, heading))
                        .commit();
            }
        } catch (Throwable ignored) {
            // In particular, do not obscure an OOM with another reporting failure.
        }
    }

    /** Called only from the user-operated Copy diagnostics button. */
    static String describe(Context context) {
        StringBuilder report = new StringBuilder(4096);
        try {
            report.append("The Long Way Home — wallpaper diagnostics\n");
            report.append("Generated: ").append(Instant.now()).append("\n");
            report.append("Device: ").append(singleLine(Build.MANUFACTURER, 80)).append(' ')
                    .append(singleLine(Build.MODEL, 80)).append("\n");
            report.append("Android: ").append(singleLine(Build.VERSION.RELEASE, 40))
                    .append(" / API ").append(Build.VERSION.SDK_INT).append("\n");
            if (context == null) {
                report.append("Application context unavailable.\n");
                return report.toString();
            }
            try {
                PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
                long code = Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
                report.append("App: ").append(singleLine(info.versionName, 80))
                        .append(" / code ").append(code).append("\n");
            } catch (Throwable ignored) {
                report.append("App version unavailable.\n");
            }
            report.append("Only device/app versions, lifecycle events and failure locations are included.\n");
            report.append("Nothing is sent automatically.\n");

            String history;
            String failure;
            synchronized (LOCK) {
                SharedPreferences preferences = preferences(context);
                history = tail(preferences.getString(EVENTS, ""), MAX_HISTORY_CHARS);
                failure = prefix(preferences.getString(FAILURE, ""), MAX_FAILURE_CHARS);
            }
            report.append("\nLast captured failure (may be from an earlier run):\n")
                    .append(failure.isEmpty() ? "None recorded.\n" : failure + "\n");
            report.append("\nRecent events, oldest first (UTC / elapsed milliseconds):\n")
                    .append(history.isEmpty() ? "None recorded.\n" : history);
            report.append("\nPrevious process exits:\n");
            if (Build.VERSION.SDK_INT >= 30) {
                Api30.appendProcessExits(context, report);
            } else {
                report.append("Not exposed by this Android version.\n");
            }
        } catch (Throwable ignored) {
            report.append("\nSome diagnostics could not be read.\n");
        }
        return report.toString();
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
    }

    private static String stamp() {
        return Instant.now() + " elapsed=" + SystemClock.elapsedRealtime();
    }

    /** Keep complete recent records, in order, even if an old value is malformed. */
    static String appendEvent(String history, String event) {
        String previous = tail(history, MAX_HISTORY_CHARS);
        if (!previous.isEmpty() && !previous.endsWith("\n")) previous += "\n";
        int start = previous.length();
        for (int kept = 0; start > 0 && kept < MAX_EVENTS - 1; kept++) {
            int boundary = previous.lastIndexOf('\n', start - 2);
            start = boundary < 0 ? 0 : boundary + 1;
        }
        String result = previous.substring(start) + singleLine(event, MAX_EVENT_CHARS) + "\n";
        while (result.length() > MAX_HISTORY_CHARS) {
            int boundary = result.indexOf('\n');
            if (boundary < 0) return singleLine(event, MAX_EVENT_CHARS) + "\n";
            result = result.substring(boundary + 1);
        }
        return result;
    }

    static String failureDetails(String heading, Throwable failure) {
        StringBuilder result = new StringBuilder(1024);
        result.append(singleLine(heading, 300)).append('\n');
        Throwable current = failure;
        for (int cause = 0; current != null && cause < 6; cause++) {
            if (cause != 0) result.append("Caused by: ");
            result.append(current.getClass().getName()).append('\n');
            StackTraceElement[] frames = current.getStackTrace();
            int count = Math.min(frames.length, 32);
            for (int i = 0; i < count; i++) {
                result.append("  at ").append(singleLine(frames[i].toString(), 240)).append('\n');
                if (result.length() >= MAX_FAILURE_CHARS) return prefix(result.toString(), MAX_FAILURE_CHARS);
            }
            if (frames.length > count) result.append("  (additional frames omitted)\n");
            Throwable next = current.getCause();
            if (next == current) break;
            current = next;
        }
        return prefix(result.toString(), MAX_FAILURE_CHARS);
    }

    private static String singleLine(String value, int maximum) {
        if (value == null) return "";
        int count = Math.min(value.length(), maximum);
        StringBuilder result = new StringBuilder(count);
        for (int i = 0; i < count; i++) {
            char c = value.charAt(i);
            result.append(Character.isISOControl(c) || c == '\u2028' || c == '\u2029' ? ' ' : c);
        }
        return result.toString();
    }

    private static String prefix(String value, int maximum) {
        if (value == null) return "";
        return value.length() <= maximum ? value : value.substring(0, maximum);
    }

    private static String tail(String value, int maximum) {
        if (value == null) return "";
        return value.length() <= maximum ? value : value.substring(value.length() - maximum);
    }

    /** Kept separate so older Android versions never need to load exit-info APIs. */
    @android.annotation.TargetApi(30)
    private static final class Api30 {
        static void appendProcessExits(Context context, StringBuilder report) {
            try {
                ActivityManager manager = (ActivityManager)context.getSystemService(Context.ACTIVITY_SERVICE);
                if (manager == null) {
                    report.append("Unavailable.\n");
                    return;
                }
                List<ApplicationExitInfo> exits = manager.getHistoricalProcessExitReasons(context.getPackageName(), 0, 3);
                if (exits == null || exits.isEmpty()) report.append("None reported by Android.\n");
                else for (int i = 0; i < Math.min(exits.size(), 3); i++) {
                    ApplicationExitInfo exit = exits.get(i);
                    report.append(Instant.ofEpochMilli(exit.getTimestamp()))
                            .append(" reason=").append(reasonName(exit.getReason()))
                            .append(" (").append(exit.getReason()).append(')')
                            .append(" status=").append(exit.getStatus())
                            .append(" importance=").append(exit.getImportance()).append('\n');
                }
            } catch (Throwable ignored) {
                report.append("Unavailable on this device.\n");
            }
        }

        private static String reasonName(int reason) {
            switch (reason) {
                case ApplicationExitInfo.REASON_ANR: return "ANR";
                case ApplicationExitInfo.REASON_CRASH: return "JAVA_CRASH";
                case ApplicationExitInfo.REASON_CRASH_NATIVE: return "NATIVE_CRASH";
                case ApplicationExitInfo.REASON_LOW_MEMORY: return "LOW_MEMORY";
                case ApplicationExitInfo.REASON_SIGNALED: return "SIGNAL";
                case ApplicationExitInfo.REASON_USER_REQUESTED: return "USER_REQUESTED";
                case ApplicationExitInfo.REASON_USER_STOPPED: return "USER_STOPPED";
                case ApplicationExitInfo.REASON_EXIT_SELF: return "EXIT_SELF";
                case ApplicationExitInfo.REASON_DEPENDENCY_DIED: return "DEPENDENCY_DIED";
                case ApplicationExitInfo.REASON_INITIALIZATION_FAILURE: return "INITIALIZATION_FAILURE";
                case ApplicationExitInfo.REASON_PERMISSION_CHANGE: return "PERMISSION_CHANGE";
                case ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE: return "EXCESSIVE_RESOURCE_USAGE";
                default: return "OTHER_OR_UNKNOWN";
            }
        }
    }
}
