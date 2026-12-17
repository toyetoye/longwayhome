package com.sprocky.longwayhome;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.os.Build;
import android.os.Process;
import android.os.SystemClock;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.net.HttpStatus;
import java.lang.Thread;
import java.time.Instant;
import java.util.List;

/* loaded from: classes4.dex */
final class WallpaperDiagnostics {
    private static final String EVENTS = "recent_events";
    private static final String FAILURE = "last_failure";
    private static final Object LOCK = new Object();
    static final int MAX_EVENTS = 64;
    static final int MAX_EVENT_CHARS = 360;
    static final int MAX_FAILURE_CHARS = 12000;
    static final int MAX_HISTORY_CHARS = 23104;
    private static final String PREFERENCES = "wallpaper_diagnostics";
    private static boolean installed;

    private static final class Api30 {
        private Api30() {
        }

        static void appendProcessExits(Context context, StringBuilder sb) {
            try {
                ActivityManager activityManager = (ActivityManager) context.getSystemService("activity");
                if (activityManager == null) {
                    sb.append("Unavailable.\n");
                    return;
                }
                List<ApplicationExitInfo> historicalProcessExitReasons = activityManager.getHistoricalProcessExitReasons(context.getPackageName(), 0, 3);
                if (historicalProcessExitReasons != null && !historicalProcessExitReasons.isEmpty()) {
                    for (int i = 0; i < Math.min(historicalProcessExitReasons.size(), 3); i++) {
                        ApplicationExitInfo applicationExitInfo = historicalProcessExitReasons.get(i);
                        sb.append(Instant.ofEpochMilli(applicationExitInfo.getTimestamp())).append(" reason=").append(reasonName(applicationExitInfo.getReason())).append(" (").append(applicationExitInfo.getReason()).append(')').append(" status=").append(applicationExitInfo.getStatus()).append(" importance=").append(applicationExitInfo.getImportance()).append('\n');
                    }
                    return;
                }
                sb.append("None reported by Android.\n");
            } catch (Throwable th) {
                sb.append("Unavailable on this device.\n");
            }
        }

        private static String reasonName(int i) {
            switch (i) {
                case 1:
                    return "EXIT_SELF";
                case 2:
                    return "SIGNAL";
                case 3:
                    return "LOW_MEMORY";
                case 4:
                    return "JAVA_CRASH";
                case 5:
                    return "NATIVE_CRASH";
                case 6:
                    return "ANR";
                case 7:
                    return "INITIALIZATION_FAILURE";
                case 8:
                    return "PERMISSION_CHANGE";
                case 9:
                    return "EXCESSIVE_RESOURCE_USAGE";
                case 10:
                    return "USER_REQUESTED";
                case 11:
                    return "USER_STOPPED";
                case 12:
                    return "DEPENDENCY_DIED";
                default:
                    return "OTHER_OR_UNKNOWN";
            }
        }
    }

    private WallpaperDiagnostics() {
    }

    static String appendEvent(String str, String str2) {
        String tail = tail(str, MAX_HISTORY_CHARS);
        if (!tail.isEmpty() && !tail.endsWith("\n")) {
            tail = tail + "\n";
        }
        int length = tail.length();
        for (int i = 0; length > 0 && i < 63; i++) {
            int lastIndexOf = tail.lastIndexOf(10, length - 2);
            length = lastIndexOf < 0 ? 0 : lastIndexOf + 1;
        }
        String str3 = tail.substring(length) + singleLine(str2, MAX_EVENT_CHARS) + "\n";
        while (str3.length() > MAX_HISTORY_CHARS) {
            int indexOf = str3.indexOf(10);
            if (indexOf < 0) {
                return singleLine(str2, MAX_EVENT_CHARS) + "\n";
            }
            str3 = str3.substring(indexOf + 1);
        }
        return str3;
    }

    static void capture(Context context, String str, Throwable th) {
        if (context == null) {
            return;
        }
        try {
            String str2 = stamp() + " " + singleLine(str, HttpStatus.SC_OK);
            String failureDetails = failureDetails(str2, th);
            synchronized (LOCK) {
                SharedPreferences preferences = preferences(context);
                preferences.edit().putString(FAILURE, failureDetails).putString(EVENTS, appendEvent(preferences.getString(EVENTS, ""), str2)).commit();
            }
        } catch (Throwable th2) {
        }
    }

    static Thread.UncaughtExceptionHandler crashHandler(final Context context, final Thread.UncaughtExceptionHandler uncaughtExceptionHandler) {
        if (uncaughtExceptionHandler != null) {
            return new Thread.UncaughtExceptionHandler() { // from class: com.sprocky.longwayhome.WallpaperDiagnostics$$ExternalSyntheticLambda0
                @Override // java.lang.Thread.UncaughtExceptionHandler
                public final void uncaughtException(Thread thread, Throwable th) {
                    WallpaperDiagnostics.lambda$crashHandler$1(context, uncaughtExceptionHandler, thread, th);
                }
            };
        }
        throw new IllegalArgumentException("Previous crash handler required");
    }

    static String describe(Context context) {
        String tail;
        String prefix;
        StringBuilder sb = new StringBuilder(4096);
        try {
            sb.append("The Long Way Home — wallpaper diagnostics\n");
            sb.append("Generated: ").append(Instant.now()).append("\n");
            sb.append("Device: ").append(singleLine(Build.MANUFACTURER, 80)).append(' ').append(singleLine(Build.MODEL, 80)).append("\n");
            sb.append("Android: ").append(singleLine(Build.VERSION.RELEASE, 40)).append(" / API ").append(Build.VERSION.SDK_INT).append("\n");
        } catch (Throwable th) {
            sb.append("\nSome diagnostics could not be read.\n");
        }
        if (context == null) {
            sb.append("Application context unavailable.\n");
            return sb.toString();
        }
        try {
            PackageInfo packageInfo = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            sb.append("App: ").append(singleLine(packageInfo.versionName, 80)).append(" / code ").append(Build.VERSION.SDK_INT >= 28 ? packageInfo.getLongVersionCode() : packageInfo.versionCode).append("\n");
        } catch (Throwable th2) {
            sb.append("App version unavailable.\n");
        }
        sb.append("Only device/app versions, lifecycle events and failure locations are included.\n");
        sb.append("Nothing is sent automatically.\n");
        synchronized (LOCK) {
            SharedPreferences preferences = preferences(context);
            tail = tail(preferences.getString(EVENTS, ""), MAX_HISTORY_CHARS);
            prefix = prefix(preferences.getString(FAILURE, ""), MAX_FAILURE_CHARS);
        }
        sb.append("\nLast captured failure (may be from an earlier run):\n").append(prefix.isEmpty() ? "None recorded.\n" : prefix + "\n");
        sb.append("\nRecent events, oldest first (UTC / elapsed milliseconds):\n").append(tail.isEmpty() ? "None recorded.\n" : tail);
        sb.append("\nPrevious process exits:\n");
        if (Build.VERSION.SDK_INT >= 30) {
            Api30.appendProcessExits(context, sb);
        } else {
            sb.append("Not exposed by this Android version.\n");
        }
        return sb.toString();
    }

    static void event(Context context, String str) {
        if (context == null) {
            return;
        }
        try {
            String str2 = stamp() + " " + singleLine(str, MAX_EVENT_CHARS);
            synchronized (LOCK) {
                SharedPreferences preferences = preferences(context);
                preferences.edit().putString(EVENTS, appendEvent(preferences.getString(EVENTS, ""), str2)).apply();
            }
        } catch (Throwable th) {
        }
    }

    static String failureDetails(String str, Throwable th) {
        StringBuilder sb = new StringBuilder(1024);
        sb.append(singleLine(str, HttpStatus.SC_MULTIPLE_CHOICES)).append('\n');
        Throwable th2 = th;
        for (int i = 0; th2 != null && i < 6; i++) {
            if (i != 0) {
                sb.append("Caused by: ");
            }
            sb.append(th2.getClass().getName()).append('\n');
            StackTraceElement[] stackTrace = th2.getStackTrace();
            int min = Math.min(stackTrace.length, 32);
            for (int i2 = 0; i2 < min; i2++) {
                sb.append("  at ").append(singleLine(stackTrace[i2].toString(), Input.Keys.WORLD_1)).append('\n');
                if (sb.length() >= MAX_FAILURE_CHARS) {
                    return prefix(sb.toString(), MAX_FAILURE_CHARS);
                }
            }
            if (stackTrace.length > min) {
                sb.append("  (additional frames omitted)\n");
            }
            Throwable cause = th2.getCause();
            if (cause == th2) {
                break;
            }
            th2 = cause;
        }
        return prefix(sb.toString(), MAX_FAILURE_CHARS);
    }

    static void install(Context context) {
        if (context == null) {
            return;
        }
        try {
            Context applicationContext = context.getApplicationContext();
            if (applicationContext == null) {
                return;
            }
            synchronized (LOCK) {
                if (installed) {
                    return;
                }
                Thread.UncaughtExceptionHandler defaultUncaughtExceptionHandler = Thread.getDefaultUncaughtExceptionHandler();
                if (defaultUncaughtExceptionHandler == null) {
                    defaultUncaughtExceptionHandler = new Thread.UncaughtExceptionHandler() { // from class: com.sprocky.longwayhome.WallpaperDiagnostics$$ExternalSyntheticLambda1
                        @Override // java.lang.Thread.UncaughtExceptionHandler
                        public final void uncaughtException(Thread thread, Throwable th) {
                            WallpaperDiagnostics.lambda$install$0(thread, th);
                        }
                    };
                }
                Thread.setDefaultUncaughtExceptionHandler(crashHandler(applicationContext, defaultUncaughtExceptionHandler));
                installed = true;
                event(applicationContext, "Diagnostics installed; process=" + Process.myPid());
            }
        } catch (Throwable th) {
        }
    }

    static /* synthetic */ void lambda$crashHandler$1(Context context, Thread.UncaughtExceptionHandler uncaughtExceptionHandler, Thread thread, Throwable th) {
        try {
            capture(context, "Uncaught failure on " + singleLine(thread.getName(), 80), th);
        } finally {
            uncaughtExceptionHandler.uncaughtException(thread, th);
        }
    }

    static /* synthetic */ void lambda$install$0(Thread thread, Throwable th) {
        Process.killProcess(Process.myPid());
        System.exit(10);
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences(PREFERENCES, 0);
    }

    private static String prefix(String str, int i) {
        return str == null ? "" : str.length() <= i ? str : str.substring(0, i);
    }

    private static String singleLine(String str, int i) {
        if (str == null) {
            return "";
        }
        int min = Math.min(str.length(), i);
        StringBuilder sb = new StringBuilder(min);
        for (int i2 = 0; i2 < min; i2++) {
            char charAt = str.charAt(i2);
            sb.append((Character.isISOControl(charAt) || charAt == 8232 || charAt == 8233) ? ' ' : charAt);
        }
        return sb.toString();
    }

    private static String stamp() {
        return Instant.now() + " elapsed=" + SystemClock.elapsedRealtime();
    }

    private static String tail(String str, int i) {
        return str == null ? "" : str.length() <= i ? str : str.substring(str.length() - i);
    }
}
