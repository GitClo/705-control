package sk.sochan.control705.app;

import android.content.Context;
import android.os.Build;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;

import sk.sochan.control705.BuildConfig;
import sk.sochan.control705.log.DiagLog;

/**
 * Saves the stack trace of a crash, with the recent diagnostics log, so the
 * app can show it on the next start.
 */
public final class CrashReports {

    private static final String FILE = "last-crash.txt";

    private CrashReports() {
    }

    static void install(final Context context) {
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread t, Throwable e) {
                save(context, t, e);
                if (previous != null) {
                    previous.uncaughtException(t, e);
                }
            }
        });
    }

    /** The report of the last crash, once; null if there was none. */
    public static String takeLast(Context context) {
        File f = new File(context.getFilesDir(), FILE);
        if (!f.exists()) {
            return null;
        }
        try {
            byte[] b = new byte[(int) f.length()];
            FileInputStream in = new FileInputStream(f);
            int n = in.read(b);
            in.close();
            return new String(b, 0, Math.max(0, n), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return null;
        } finally {
            f.delete();
        }
    }

    private static void save(Context context, Thread t, Throwable e) {
        StringWriter text = new StringWriter();
        PrintWriter out = new PrintWriter(text);
        out.println("Android " + Build.VERSION.RELEASE + ", " + Build.MANUFACTURER + " " + Build.MODEL
                + ", app " + BuildConfig.VERSION_NAME);
        out.println("Thread: " + t.getName());
        e.printStackTrace(out);
        out.println();
        out.println("Log:");
        for (String line : DiagLog.lines()) {
            out.println(line);
        }
        out.flush();
        try {
            FileOutputStream file = new FileOutputStream(new File(context.getFilesDir(), FILE));
            file.write(text.toString().getBytes(StandardCharsets.UTF_8));
            file.close();
        } catch (IOException ignored) {
            // Nothing more we can do while crashing
        }
    }
}
