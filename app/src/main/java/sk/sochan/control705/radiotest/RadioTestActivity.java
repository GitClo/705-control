package sk.sochan.control705.radiotest;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.ServiceConnection;
import android.net.Network;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.MediaStore;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import sk.sochan.control705.R;
import sk.sochan.control705.app.AppSettings;
import sk.sochan.control705.BuildConfig;
import sk.sochan.control705.civ.CivFrame;
import sk.sochan.control705.civ.Hex;
import sk.sochan.control705.lan.SocketBinder;
import sk.sochan.control705.service.RadioService;
import sk.sochan.control705.service.WifiNetwork;
import sk.sochan.control705.ui.Ui;

/**
 * Guided radio test. Walks the user through a list of steps (readout,
 * modes, PTT, power off/on by app and by hand), logs every CI-V frame and
 * saves the log to Downloads so it can be sent to the developer.
 */
public class RadioTestActivity extends Activity {

    /** Everything the app reads, plus a few extras. "name: payload" */
    private static final String[] READS = {
            "frequency (03): 03",
            "frequency: 25 00",
            "frequency other VFO: 25 01",
            "mode (04): 04",
            "mode: 26 00",
            "data mode: 1a 06",
            "split: 0f",
            "attenuator: 11",
            "preamp: 16 02",
            "AGC: 16 12",
            "noise blanker: 16 22",
            "noise reduction: 16 40",
            "auto notch: 16 41",
            "compressor: 16 44",
            "monitor: 16 45",
            "VOX: 16 46",
            "break-in: 16 47",
            "manual notch: 16 48",
            "filter width: 1a 03",
            "PBT inner: 14 07",
            "PBT outer: 14 08",
            "AF gain: 14 01",
            "RF gain: 14 02",
            "squelch: 14 03",
            "NR level: 14 06",
            "RF power: 14 0a",
            "mic gain: 14 0b",
            "key speed: 14 0c",
            "notch position: 14 0d",
            "compressor level: 14 0e",
            "PTT: 1c 00",
            "tuner: 1c 01",
            "squelch status: 15 01",
            "S-meter: 15 02",
            "overflow: 15 07",
            "Po meter: 15 11",
            "SWR meter: 15 12",
            "ALC meter: 15 13",
            "Vd: 15 15",
            "Id: 15 16",
            "RIT frequency: 21 00",
            "RIT on: 21 01",
            "scope on: 27 10",
            "scope output: 27 11",
            "scope mode: 27 14 00",
            "scope span: 27 15 00",
            "scope ref: 27 19 00",
            "scope speed: 27 1a 00",
            "scope hold: 27 17 00",
            "transceiver ID: 19 00",
    };

    private static final int STEP_START = 0;
    private static final int STEP_READOUT = 1;
    private static final int STEP_KNOB = 2;
    private static final int STEP_FM = 3;
    private static final int STEP_PTT_BLOCKED = 4;
    private static final int STEP_PTT_REAL = 5;
    private static final int STEP_SUPPLY = 6;
    private static final int STEP_POWER_SCALE = 7;
    private static final int STEP_APP_OFF = 8;
    private static final int STEP_APP_ON = 9;
    private static final int STEP_KEY_OFF = 10;
    private static final int STEP_KEY_ON = 11;
    private static final int STEP_DONE = 12;

    private static final int[] TITLES = {
            R.string.test_start_title, R.string.test_readout_title, R.string.test_knob_title,
            R.string.test_fm_title, R.string.test_ptt_blocked_title, R.string.test_ptt_real_title,
            R.string.test_supply_title, R.string.test_power_scale_title, R.string.test_app_off_title,
            R.string.test_app_on_title, R.string.test_key_off_title, R.string.test_key_on_title,
            R.string.test_done_title,
    };
    private static final int[] TEXTS = {
            R.string.test_start_text, R.string.test_readout_text, R.string.test_knob_text,
            R.string.test_fm_text, R.string.test_ptt_blocked_text, R.string.test_ptt_real_text,
            R.string.test_supply_text, R.string.test_power_scale_text, R.string.test_app_off_text,
            R.string.test_app_on_text, R.string.test_key_off_text, R.string.test_key_on_text,
            R.string.test_done_text,
    };

    private static final int UI_LINES = 300;
    /** Time to read the radio's display at each RF power level. */
    private static final int POWER_STEP_MS = 8000;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ArrayDeque<String> uiLines = new ArrayDeque<>();
    private boolean uiPending;

    private WifiNetwork wifi;
    private volatile Network network;
    private RadioService service;
    private RadioTestSession session;

    private int step;
    private volatile boolean running;
    private Uri savedLog;

    private TextView counter;
    private TextView title;
    private TextView instructions;
    private TextView log;
    private ScrollView logScroll;
    private EditText notes;
    private Button next;
    private Button run;

    private final ServiceConnection connection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder binder) {
            service = ((RadioService.LocalBinder) binder).service();
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            service = null;
        }
    };

    private final Runnable showLog = new Runnable() {
        @Override
        public void run() {
            StringBuilder sb = new StringBuilder();
            synchronized (uiLines) {
                uiPending = false;
                for (String l : uiLines) {
                    sb.append(l).append('\n');
                }
            }
            log.setText(sb);
            logScroll.post(new Runnable() {
                @Override
                public void run() {
                    logScroll.fullScroll(View.FOCUS_DOWN);
                }
            });
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_radio_test);
        Ui.edgeToEdge(this, findViewById(R.id.root));
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        Ui.topBar(this, R.string.test_title);
        counter = findViewById(R.id.test_counter);
        title = findViewById(R.id.test_step_title);
        instructions = findViewById(R.id.test_step_text);
        log = findViewById(R.id.log);
        logScroll = findViewById(R.id.log_scroll);
        notes = findViewById(R.id.test_notes);
        next = findViewById(R.id.test_next);
        run = findViewById(R.id.test_run);

        next.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (step < STEP_DONE) {
                    step++;
                    showStep();
                }
            }
        });
        run.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onRun();
            }
        });

        bindService(new Intent(this, RadioService.class), connection, 0);
        wifi = new WifiNetwork(this, main, new WifiNetwork.Listener() {
            @Override
            public void onAvailable(Network n) {
                network = n;
            }

            @Override
            public void onLost(Network n) {
                if (n.equals(network)) {
                    network = null;
                }
            }

            @Override
            public void onUnavailable() {
                network = null;
            }
        });
        wifi.request();
        showStep();
    }

    @Override
    protected void onDestroy() {
        main.removeCallbacksAndMessages(null);
        final RadioTestSession s = session;
        session = null;
        worker.shutdownNow();
        if (s != null) {
            // close() blocks for a moment
            new Thread(new Runnable() {
                @Override
                public void run() {
                    s.stop();
                }
            }).start();
        }
        wifi.release();
        unbindService(connection);
        super.onDestroy();
    }

    private void showStep() {
        counter.setText(getString(R.string.test_counter, step + 1, TITLES.length));
        title.setText(TITLES[step]);
        instructions.setText(TEXTS[step]);
        notes.setVisibility(step == STEP_DONE ? View.VISIBLE : View.GONE);
        next.setVisibility(step == STEP_DONE ? View.GONE : View.VISIBLE);
        next.setText(step == STEP_START ? R.string.cancel : R.string.test_skip);
        if (step == STEP_START) {
            next.setVisibility(View.GONE);
        }
        run.setText(step == STEP_DONE ? R.string.test_save : R.string.test_run);
        updateButtons();
    }

    private void updateButtons() {
        run.setEnabled(!running);
        next.setEnabled(!running);
    }

    private void onRun() {
        if (step == STEP_DONE) {
            saveAndShare();
            return;
        }
        if (step == STEP_PTT_REAL) {
            new AlertDialog.Builder(this)
                    .setTitle(R.string.test_ptt_real_title)
                    .setMessage(R.string.test_ptt_real_confirm)
                    .setPositiveButton(R.string.test_transmit, new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface d, int which) {
                            runStep(step);
                        }
                    })
                    .setNegativeButton(R.string.cancel, null)
                    .show();
            return;
        }
        runStep(step);
    }

    private void runStep(final int which) {
        running = true;
        updateButtons();
        worker.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    if (which != STEP_START && session == null) {
                        show(getString(R.string.test_not_started));
                    } else {
                        if (session != null) {
                            session.log("step", (which + 1) + " " + getString(TITLES[which]));
                        }
                        doStep(which);
                    }
                } catch (Exception e) {
                    if (session != null) {
                        session.log("error", e.toString());
                    }
                }
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        running = false;
                        run.setText(R.string.test_run_again);
                        // After a step the user moves on with Next
                        next.setText(R.string.test_next);
                        next.setVisibility(which == STEP_DONE ? View.GONE : View.VISIBLE);
                        updateButtons();
                    }
                });
            }
        });
    }

    /** Runs on the worker thread. */
    private void doStep(int which) {
        RadioTestSession s = session;
        switch (which) {
            case STEP_START:
                start();
                break;
            case STEP_READOUT:
            case STEP_FM:
                ensureConnected(s);
                s.askAll(READS);
                for (int i = 0; i < 5; i++) {
                    s.ask("25 00", 1000); // latency
                }
                break;
            case STEP_KNOB:
                ensureConnected(s);
                s.note("turn the dial and press MODE now");
                for (int i = 0; i < 15 && !Thread.currentThread().isInterrupted(); i++) {
                    RadioTestSession.sleep(1000);
                }
                s.stats();
                break;
            case STEP_PTT_BLOCKED:
            case STEP_PTT_REAL:
                ensureConnected(s);
                pttTest(s);
                break;
            case STEP_SUPPLY:
                ensureConnected(s);
                for (int i = 0; i < 3; i++) {
                    s.ask("15 15", 600);
                    s.ask("15 16", 600);
                }
                break;
            case STEP_POWER_SCALE:
                ensureConnected(s);
                powerScaleTest(s);
                break;
            case STEP_APP_OFF:
                ensureConnected(s);
                s.ask("18 00", 2000);
                s.watch(90);
                break;
            case STEP_APP_ON:
                powerOnTest(s);
                break;
            case STEP_KEY_OFF:
            case STEP_KEY_ON:
                s.note("use the radio's POWER button now");
                s.watch(90);
                break;
            default:
                break;
        }
    }

    private void start() {
        RadioService svc = service;
        if (svc != null) {
            // The radio takes one remote user at a time
            final RadioService sv = svc;
            main.post(new Runnable() {
                @Override
                public void run() {
                    sv.disconnect();
                }
            });
            RadioTestSession.sleep(2000);
        }
        for (int i = 0; i < 50 && network == null; i++) {
            RadioTestSession.sleep(100);
        }
        if (session != null) {
            session.stop();
        }
        Network n = network;
        SocketBinder binder = n != null ? WifiNetwork.binderFor(n) : null;
        session = new RadioTestSession(new AppSettings(this).connection(), binder, new RadioTestSession.Output() {
            @Override
            public void line(String line) {
                show(line);
            }
        });
        RadioTestSession s = session;
        s.log("info", "705 Control " + BuildConfig.VERSION_NAME + ", radio test");
        s.log("info", "phone " + Build.MANUFACTURER + " " + Build.MODEL + ", Android " + Build.VERSION.RELEASE
                + " (API " + Build.VERSION.SDK_INT + ")");
        s.log("info", "time " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US).format(new Date()));
        s.log("info", "Wi-Fi network " + (network != null ? network : "none"));
        if (network == null) {
            s.log("error", "no Wi-Fi network");
            return;
        }
        s.connect();
        s.stats();
    }

    private void ensureConnected(RadioTestSession s) {
        if (!s.isReady()) {
            s.connect();
        }
    }

    /** Asks for TX for about 1.5 s and logs what the radio reports meanwhile. */
    private void pttTest(RadioTestSession s) {
        s.ask("1c 00", 600);
        s.ask("1c 00 01", 1000);
        // PTT state alone isn't enough: the radio reports 1 even where it
        // refuses to transmit. Po and the drain current (Id) show real TX.
        for (int i = 0; i < 6; i++) {
            s.ask("1c 00", 400);
            s.ask("15 11", 400);
            s.ask("15 16", 400);
        }
        s.ask("1c 00 00", 1000);
        s.ask("1c 00", 600);
        s.ask("1c 00", 600);
    }

    /**
     * Sets RF power through the range and reads it back, so the log shows
     * whether the radio clamps it on battery. The user notes what the
     * radio's display says. No transmission; the old value is restored.
     */
    private void powerScaleTest(RadioTestSession s) {
        String original = s.askData("14 0a", 600);
        s.ask("15 15", 600);
        String[][] levels = {{"0 %", "00 00"}, {"25 %", "00 64"}, {"50 %", "01 28"}, {"75 %", "01 91"},
                {"100 %", "02 55"}};
        for (String[] level : levels) {
            if (Thread.currentThread().isInterrupted()) {
                break;
            }
            s.note("RF power " + level[0] + " (" + level[1] + "): note what the radio shows");
            s.ask("14 0a " + level[1], 1000);
            s.ask("14 0a", 600);
            RadioTestSession.sleep(POWER_STEP_MS);
        }
        if (original != null) {
            s.note("restoring RF power " + original);
            s.ask("14 0a " + original, 1000);
        }
    }

    private void powerOnTest(RadioTestSession s) {
        if (!s.isReady()) {
            s.note("link is down, trying to connect first");
            s.connect();
        }
        s.ask("25 00", 1000);
        s.note("power on, plain frame");
        s.ask("18 01", 2000);
        s.watch(30);
        if ("answer".equals(s.ask("25 00", 1000))) {
            s.note("radio answers after the plain frame");
            s.watch(30);
            return;
        }
        // A sleeping radio may need a long preamble to wake its CI-V port
        s.note("power on, with a long preamble");
        byte[] frame = s.frame("18 01");
        byte[] wake = new byte[25];
        for (int i = 0; i < wake.length; i++) {
            wake[i] = (byte) CivFrame.PREAMBLE;
        }
        s.send(Hex.concat(wake, frame), 2000);
        s.watch(60);
    }

    // ------------------------------------------------------------------
    // Output

    private void show(String line) {
        synchronized (uiLines) {
            uiLines.addLast(line);
            while (uiLines.size() > UI_LINES) {
                uiLines.removeFirst();
            }
            if (uiPending) {
                return;
            }
            uiPending = true;
        }
        main.postDelayed(showLog, 200);
    }

    private void saveAndShare() {
        RadioTestSession s = session;
        if (s == null) {
            Toast.makeText(this, R.string.test_not_started, Toast.LENGTH_SHORT).show();
            return;
        }
        String n = notes.getText().toString().trim();
        if (!n.isEmpty()) {
            s.log("notes", n.replace("\n", " / "));
        }
        try {
            if (savedLog == null) {
                String name = "705-control-test-"
                        + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date()) + ".txt";
                ContentValues values = new ContentValues();
                values.put(MediaStore.Downloads.DISPLAY_NAME, name);
                values.put(MediaStore.Downloads.MIME_TYPE, "text/plain");
                savedLog = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
            }
            ContentResolver cr = getContentResolver();
            // "wt" overwrites, so saving again after more notes keeps one file
            OutputStream os = cr.openOutputStream(savedLog, "wt");
            os.write(s.text().getBytes(StandardCharsets.UTF_8));
            os.close();
        } catch (Exception e) {
            Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show();
            return;
        }
        Toast.makeText(this, R.string.test_saved, Toast.LENGTH_LONG).show();
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_STREAM, savedLog);
        send.putExtra(Intent.EXTRA_SUBJECT, "705 Control radio test");
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(send, getString(R.string.test_share)));
    }
}
