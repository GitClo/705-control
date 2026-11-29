package sk.sochan.control705.ui;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.View;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

import java.util.Locale;

import sk.sochan.control705.R;
import sk.sochan.control705.app.AppSettings;
import sk.sochan.control705.BuildConfig;
import sk.sochan.control705.civ.Hex;
import sk.sochan.control705.log.DiagLog;
import sk.sochan.control705.radio.Mode;
import sk.sochan.control705.radiotest.RadioTestActivity;
import sk.sochan.control705.rig.Rig;
import sk.sochan.control705.rig.RigState;
import sk.sochan.control705.vad.VoiceDetector;
import sk.sochan.control705.service.RadioService;

/** Link counters, the protocol log and a raw CI-V console. */
public class DiagnosticsActivity extends Activity {

    /** Reads whose answers tell how this radio behaves (tuner, supply, power state…). */
    private static final String[] PROBE = {
            "19 00", "1c 00", "1c 01", "15 02", "15 15", "15 16", "25 00", "25 01", "26 00", "04", "1a 06",
            "0f", "11", "14 0a", "1a 03", "16 02", "16 12", "21 00", "21 01", "27 10", "27 11", "27 14 00",
            "27 15 00", "1e 00",
    };

    private final Handler main = new Handler(Looper.getMainLooper());
    private RadioService service;
    private TextView stats;
    private TextView log;
    private ScrollView logScroll;
    private long shownCount = -1;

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

    private final Runnable refresh = new Runnable() {
        @Override
        public void run() {
            update();
            main.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_diagnostics);
        Ui.edgeToEdge(this, findViewById(R.id.root));
        Ui.topBar(this, R.string.diag_title);
        stats = findViewById(R.id.stats);
        log = findViewById(R.id.log);
        logScroll = findViewById(R.id.log_scroll);
        final EditText raw = findViewById(R.id.raw);

        findViewById(R.id.radio_test).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(DiagnosticsActivity.this, RadioTestActivity.class));
            }
        });
        findViewById(R.id.send).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    probe("raw", new String[]{raw.getText().toString()});
                } catch (IllegalArgumentException e) {
                    Toast.makeText(DiagnosticsActivity.this, e.getMessage(), Toast.LENGTH_SHORT).show();
                }
            }
        });
        findViewById(R.id.probe).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                probe("probe", PROBE);
            }
        });
        findViewById(R.id.copy).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                ClipboardManager cm = getSystemService(ClipboardManager.class);
                cm.setPrimaryClip(ClipData.newPlainText("diagnostics", report()));
                Toast.makeText(DiagnosticsActivity.this, R.string.diag_copied, Toast.LENGTH_SHORT).show();
            }
        });
        findViewById(R.id.clear).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                DiagLog.clear();
                shownCount = -1;
                update();
            }
        });

        bindService(new Intent(this, RadioService.class), connection, Context.BIND_AUTO_CREATE);
    }

    @Override
    protected void onResume() {
        super.onResume();
        main.post(refresh);
    }

    @Override
    protected void onPause() {
        main.removeCallbacks(refresh);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        unbindService(connection);
        super.onDestroy();
    }

    /** Sends the commands one by one and logs each answer. */
    private void probe(final String tag, String[] hexCommands) {
        Rig r = service != null ? service.rig() : null;
        if (r == null) {
            Toast.makeText(this, R.string.disconnected, Toast.LENGTH_SHORT).show();
            return;
        }
        List<byte[]> commands = new ArrayList<>();
        for (String hex : hexCommands) {
            commands.add(Hex.parse(hex));
        }
        RigState s = r.snapshot();
        DiagLog.i(tag, "start, power " + s.poweredOn + ", tuner " + s.tunerAvailable + ", transmitting "
                + s.transmitting);
        r.probe(commands, new Rig.ProbeCallback() {
            @Override
            public void onResult(String command, String result) {
                DiagLog.i(tag, command + " -> " + result);
            }
        });
    }

    private String statsText() {
        StringBuilder sb = new StringBuilder();
        sb.append("App ").append(BuildConfig.VERSION_NAME).append(", Android ").append(Build.VERSION.RELEASE)
                .append(", ").append(Build.MODEL).append('\n');
        sb.append("Radio ").append(new AppSettings(this).radioHost()).append('\n');
        RadioService svc = service;
        if (svc == null) {
            return sb.toString();
        }
        sb.append(svc.linkStats());
        Rig r = svc.rig();
        if (r != null) {
            RigState s = r.snapshot();
            sb.append("CI-V frames in ").append(s.framesIn).append(", out ").append(s.framesOut)
                    .append(", NG ").append(s.refusals).append(", scope sweeps ").append(s.sweeps).append('\n');
            sb.append("power ").append(s.poweredOn).append(", tuner ").append(s.tunerAvailable)
                    .append(", tx ").append(s.transmitting).append('\n');
            sb.append("freq ").append(s.frequency).append(", mode ").append(Mode.name(s.mode))
                    .append(", S ").append(s.sMeter).append(", Vd ").append(s.vd);
        }
        VoiceDetector.Result v = svc.voice();
        if (v != null) {
            String voice = !v.audio ? "no audio" : v.voice ? "YES" : "no";
            sb.append(String.format(Locale.US, "\nvoice %s, model %.2f, classic %.2f (pitch %.0f Hz, voicing %.2f, "
                            + "varies %.1f dB, level %.0f dB)", voice, v.probability, v.classic,
                    v.pitchHz, v.voicing, v.variationDb, v.levelDb));
        }
        return sb.toString();
    }

    private void update() {
        stats.setText(statsText());
        if (DiagLog.count() == shownCount) {
            return;
        }
        shownCount = DiagLog.count();
        StringBuilder sb = new StringBuilder();
        for (String line : DiagLog.lines()) {
            sb.append(line).append('\n');
        }
        log.setText(sb);
        logScroll.post(new Runnable() {
            @Override
            public void run() {
                // Not fullScroll(): it moves the focus and steals it from the console
                logScroll.scrollTo(0, log.getBottom());
            }
        });
    }

    private String report() {
        StringBuilder sb = new StringBuilder(statsText()).append("\n\n");
        for (String line : DiagLog.lines()) {
            sb.append(line).append('\n');
        }
        return sb.toString();
    }
}
