package sk.sochan.control705.app;

import android.app.Application;
import android.util.Log;

import sk.sochan.control705.log.DiagLog;

/** Mirrors the diagnostics log to logcat and keeps crash reports for the next start. */
public class ControlApp extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        DiagLog.setSink(new DiagLog.Sink() {
            @Override
            public void log(String tag, String message) {
                Log.i("705/" + tag, message);
            }
        });
        CrashReports.install(this);
    }
}
