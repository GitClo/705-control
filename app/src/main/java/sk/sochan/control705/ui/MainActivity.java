package sk.sochan.control705.ui;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.view.Gravity;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import sk.sochan.control705.R;
import sk.sochan.control705.app.AppSettings;
import sk.sochan.control705.app.CrashReports;
import sk.sochan.control705.logbook.Qso;
import sk.sochan.control705.radio.Ctcss;
import sk.sochan.control705.radio.Function;
import sk.sochan.control705.radio.Mode;
import sk.sochan.control705.rig.Rig;
import sk.sochan.control705.rig.RigState;
import sk.sochan.control705.service.RadioService;
import sk.sochan.control705.ui.panels.BandPanel;
import sk.sochan.control705.ui.panels.CwPanel;
import sk.sochan.control705.ui.panels.LogPanel;
import sk.sochan.control705.ui.panels.MemoryPanel;
import sk.sochan.control705.ui.panels.ModePanel;
import sk.sochan.control705.ui.panels.Panel;
import sk.sochan.control705.ui.panels.ReceivePanel;
import sk.sochan.control705.ui.panels.ScopePanel;
import sk.sochan.control705.ui.panels.TransmitPanel;
import sk.sochan.control705.ui.views.DialView;
import sk.sochan.control705.ui.views.FrequencyView;
import sk.sochan.control705.ui.views.MeterView;
import sk.sochan.control705.ui.views.SpectrumView;
import sk.sochan.control705.vad.VoiceDetector;

/** Main screen: VFO, meter, scope, tuning dial, the control tabs and PTT. */
public class MainActivity extends Activity implements RadioService.Client, BandPanel.StepHost,
        ReceivePanel.PhoneAudioHost, ScopePanel.ScopeHost, LogPanel.LogHost {

    private static final int REQ_PERMISSIONS = 1;
    private static final int REQ_ONBOARDING = 2;
    private static final int REQ_FREQUENCY = 3;
    private static final int REQ_DUPLEX_OFFSET = 4;

    private RadioService service;
    private AppSettings settings;
    private ConnectionStatus status;

    private TextView title;
    private ImageButton muteButton;
    private TextView modeLabel;
    private TextView txBadge;
    private TextView recBadge;
    private TextView voiceBadge;
    private TextView scanBadge;
    private TextView vfoB;
    private FrequencyView frequency;
    private MeterView meter;
    // Two-column layout only: Po, SWR and ALC always in view
    private MeterView meterTx;
    private SpectrumView spectrum;
    private Button stepButton;
    private Button pttButton;
    private Button tuneButton;
    private FrameLayout panelHolder;
    private ScrollView panelScroll;
    // Phone layout: the panels slide up over the scope (null in the two-column layout)
    private View sheet;
    private View sheetScrim;
    private int shownTab = -1;
    private OnBackInvokedCallback closeSheetOnBack;
    private final List<TextView> tabs = new ArrayList<>();
    private final List<Panel> panels = new ArrayList<>();
    private BandPanel bandPanel;
    private ReceivePanel receivePanel;
    private LogPanel logPanel;

    private int step;
    private boolean pttLatched;
    /** The last link state the service reported, to tell a new connection from a repeat. */
    private int linkState = -1;
    private boolean connectWhenBound;

    private final ServiceConnection connection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder binder) {
            service = ((RadioService.LocalBinder) binder).service();
            service.setClient(MainActivity.this);
            receivePanel.showPhoneVolume(service.volume());
            showRecording();
            VoiceDetector.Result v = service.voice();
            onVoice(v != null && v.voice);
            updateMuteIcon();
            onRigChanged();
            if (connectWhenBound) {
                connectWhenBound = false;
                connect();
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            service = null;
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        settings = new AppSettings(this);
        step = settings.tuningStep();
        createPanels();
        showLayout();

        bindService(new Intent(this, RadioService.class), connection, Context.BIND_AUTO_CREATE);
        onLinkState(RadioService.DISCONNECTED, "", false);
        if (!settings.onboarded()) {
            startActivityForResult(new Intent(this, OnboardingActivity.class), REQ_ONBOARDING);
        } else {
            requestPermissionsIfNeeded();
            showLastCrash();
        }
    }

    /**
     * Inflates the phone or the two-column layout (layout-w600dp) and wires it.
     * Runs again when a fold opens or the phone turns, as the activity handles
     * those itself; the panels and the connection stay.
     */
    private void showLayout() {
        setContentView(R.layout.activity_main);
        Ui.edgeToEdge(this, findViewById(R.id.root));
        status = new ConnectionStatus(this);

        title = findViewById(R.id.title);
        muteButton = findViewById(R.id.btn_mute);
        modeLabel = findViewById(R.id.mode_label);
        txBadge = findViewById(R.id.tx_badge);
        recBadge = findViewById(R.id.rec_badge);
        voiceBadge = findViewById(R.id.voice_badge);
        scanBadge = findViewById(R.id.scan_badge);
        vfoB = findViewById(R.id.vfo_b);
        frequency = findViewById(R.id.freq);
        meter = findViewById(R.id.meter);
        meterTx = findViewById(R.id.meter_tx);
        spectrum = findViewById(R.id.spectrum);
        stepButton = findViewById(R.id.btn_step);
        pttButton = findViewById(R.id.btn_ptt);
        tuneButton = findViewById(R.id.btn_tune);
        panelHolder = findViewById(R.id.panel);
        panelScroll = findViewById(R.id.panel_scroll);
        sheet = findViewById(R.id.sheet);
        sheetScrim = findViewById(R.id.sheet_scrim);

        setupTopBar();
        setupTuning();
        setupPtt();
        setupTabs();
        status.setOnAction(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onStatusAction();
            }
        });
    }

    @Override
    public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        boolean wide = config.screenWidthDp >= 600;
        if (wide == (sheet == null)) {
            return;
        }
        // A held PTT button is about to disappear under the finger
        if (pttLatched && !settings.pttToggle()) {
            setPtt(false);
        }
        closeSheet();
        panelHolder.removeAllViews();
        int tab = shownTab;
        shownTab = -1;
        showLayout();
        if (sheet == null) {
            selectTab(Math.max(tab, 0));
        }
        if (service != null) {
            service.setClient(this);
            updateMuteIcon();
            showRecording();
            VoiceDetector.Result v = service.voice();
            onVoice(v != null && v.voice);
            onRigChanged();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_FREQUENCY && resultCode == RESULT_OK) {
            long hz = FrequencyActivity.result(data);
            Rig r = rig();
            if (hz > 0 && r != null) {
                r.setFrequency(hz);
            }
        }
        if (requestCode == REQ_DUPLEX_OFFSET && resultCode == RESULT_OK) {
            long hz = FrequencyActivity.result(data);
            Rig r = rig();
            if (hz > 0 && r != null) {
                r.setDuplexOffset(hz);
            }
        }
        if (requestCode == REQ_ONBOARDING && resultCode == RESULT_OK) {
            if (service != null) {
                connect();
            } else {
                connectWhenBound = true;
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (settings.keepScreenOn()) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
        bandPanel.setRegion(settings.region());
        logPanel.setReady(settings.canLogQso());
        logPanel.setStationGrid(settings.wavelogStationGrid());
        if (service != null) {
            service.setClient(this); // sends the link state again, settings may have changed
            service.applyWavelogSettings();
            onRigChanged();
        }
    }

    @Override
    protected void onDestroy() {
        if (service != null) {
            if (service.removeClient(this) && isFinishing()) {
                service.disconnect();
            }
            unbindService(connection);
        }
        super.onDestroy();
    }

    // ------------------------------------------------------------------
    // Panel hosts

    @Override
    public Rig rig() {
        return service != null ? service.rig() : null;
    }

    @Override
    public int step() {
        return step;
    }

    @Override
    public void setStep(int hz) {
        step = hz;
        settings.setTuningStep(hz);
        stepButton.setText(Ui.formatStep(hz));
        bandPanel.showStep(hz);
    }

    @Override
    public void enterDuplexOffset(long nowHz) {
        startActivityForResult(FrequencyActivity.offsetIntent(this, nowHz), REQ_DUPLEX_OFFSET);
    }

    @Override
    public void setPhoneVolume(float volume) {
        if (service != null) {
            service.setVolume(volume);
        }
    }

    private void showRecording() {
        boolean on = isRecording();
        receivePanel.showRecording(on);
        recBadge.setVisibility(on ? View.VISIBLE : View.GONE);
    }

    @Override
    public boolean isRecording() {
        return service != null && service.isRecording();
    }

    @Override
    public void setRecording(boolean on) {
        if (service == null) {
            return;
        }
        try {
            String file = on ? service.startRecording() : service.stopRecording();
            showRecording();
            if (file != null) {
                Toast.makeText(this, getString(on ? R.string.recording : R.string.recorded, file),
                        Toast.LENGTH_LONG).show();
            }
        } catch (IOException e) {
            Toast.makeText(this, getString(R.string.recording_failed, e.getMessage()), Toast.LENGTH_LONG).show();
        }
    }

    @Override
    public void logQso(Qso qso) {
        if (service == null) {
            logPanel.showLogged(qso, "the app's service isn't running");
            return;
        }
        service.logQso(qso, new RadioService.QsoLogged() {
            @Override
            public void onLogged(Qso q, String error) {
                logPanel.showLogged(q, error);
            }
        });
    }

    @Override
    public void clearSpectrum() {
        spectrum.clear();
    }

    // ------------------------------------------------------------------
    // Connection

    private void connect() {
        if (service == null) {
            return;
        }
        if (!settings.isConfigured()) {
            startActivity(new Intent(this, SettingsActivity.class));
            return;
        }
        startForegroundService(new Intent(this, RadioService.class));
        service.connect();
    }

    private void onStatusAction() {
        if (service == null) {
            return;
        }
        switch (status.action()) {
            case ConnectionStatus.ACTION_CONNECT:
                connect();
                break;
            case ConnectionStatus.ACTION_POWER_ON:
                status.setSwitchingOn();
                service.powerOn();
                onRigChanged();
                break;
            default:
                service.disconnect();
                break;
        }
    }

    // ------------------------------------------------------------------
    // Top bar, tuning, PTT

    private void setupTopBar() {
        muteButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (service != null) {
                    service.setMuted(!service.isMuted());
                    updateMuteIcon();
                }
            }
        });
        findViewById(R.id.btn_settings).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, SettingsActivity.class));
            }
        });
        findViewById(R.id.btn_power).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showPowerMenu(v);
            }
        });
    }

    private void updateMuteIcon() {
        boolean muted = service != null && service.isMuted();
        muteButton.setImageResource(muted ? R.drawable.ic_volume_off : R.drawable.ic_volume);
    }

    private void showPowerMenu(View anchor) {
        final int disconnect = 1;
        final int powerOff = 2;
        final int connect = 3;
        final int diagnostics = 4;
        final int powerOn = 5;
        PopupMenu menu = new PopupMenu(this, anchor);
        Rig r = rig();
        if (service != null && service.linkState() != RadioService.DISCONNECTED) {
            menu.getMenu().add(0, disconnect, 0, R.string.disconnect);
            if (r != null && r.snapshot().poweredOn == RigState.NO) {
                menu.getMenu().add(0, powerOn, 1, R.string.power_on);
            } else {
                menu.getMenu().add(0, powerOff, 1, R.string.power_off);
            }
        } else {
            menu.getMenu().add(0, connect, 0, R.string.connect);
        }
        menu.getMenu().add(0, diagnostics, 2, R.string.menu_diagnostics);
        menu.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() {
            @Override
            public boolean onMenuItemClick(MenuItem item) {
                switch (item.getItemId()) {
                    case disconnect:
                        service.disconnect();
                        return true;
                    case powerOff:
                        confirmPowerOff();
                        return true;
                    case connect:
                        connect();
                        return true;
                    case diagnostics:
                        startActivity(new Intent(MainActivity.this, DiagnosticsActivity.class));
                        return true;
                    case powerOn:
                        status.setSwitchingOn();
                        service.powerOn();
                        return true;
                    default:
                        return false;
                }
            }
        });
        menu.show();
    }

    private void confirmPowerOff() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.power_off)
                .setMessage(R.string.power_off_confirm)
                .setPositiveButton(R.string.power_off, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        if (service != null) {
                            service.powerOff();
                        }
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void setupTuning() {
        frequency.setListener(new FrequencyView.Listener() {
            @Override
            public void onFrequencyDrag(long hz) {
                Rig r = rig();
                if (r != null) {
                    r.setFrequency(hz);
                }
            }

            @Override
            public void onFrequencyTap() {
                askFrequency();
            }
        });
        spectrum.setListener(new SpectrumView.Listener() {
            @Override
            public void onTuneTo(long hz) {
                Rig r = rig();
                if (r != null) {
                    r.setFrequency(Math.round(hz / (double) step) * step);
                }
            }

            @Override
            public void onTuneBy(long deltaHz) {
                Rig r = rig();
                if (r != null) {
                    r.tuneBy(deltaHz);
                }
            }
        });
        ((DialView) findViewById(R.id.dial)).setListener(new DialView.Listener() {
            @Override
            public void onSteps(int n) {
                Rig r = rig();
                if (r != null && r.snapshot().frequency > 0) {
                    r.setFrequency(Tuning.stepFrom(r.snapshot().frequency, step, n));
                }
            }
        });
        stepButton.setText(Ui.formatStep(step));
        stepButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String[] labels = new String[BandPanel.STEPS.length];
                for (int i = 0; i < labels.length; i++) {
                    labels[i] = Ui.formatStep(BandPanel.STEPS[i]);
                }
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle(R.string.step)
                        .setItems(labels, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int which) {
                                setStep(BandPanel.STEPS[which]);
                            }
                        })
                        .show();
            }
        });
    }

    private void askFrequency() {
        Rig r = rig();
        if (r != null) {
            startActivityForResult(FrequencyActivity.intent(this, r.snapshot().frequency), REQ_FREQUENCY);
        }
    }

    private void setupPtt() {
        pttButton.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (rig() == null) {
                    return false;
                }
                int action = e.getActionMasked();
                if (settings.pttToggle()) {
                    if (action == MotionEvent.ACTION_UP) {
                        setPtt(!pttLatched);
                    }
                } else if (action == MotionEvent.ACTION_DOWN) {
                    setPtt(true);
                } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    setPtt(false);
                }
                return true;
            }
        });
        tuneButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Rig r = rig();
                if (r != null) {
                    r.setTuner(2);
                }
            }
        });
    }

    private void setPtt(boolean on) {
        if (on && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_PERMISSIONS);
            return;
        }
        pttLatched = on;
        // Selected: we asked for TX. Activated (red): the radio really transmits.
        pttButton.setSelected(on);
        service.ptt(on);
    }

    // ------------------------------------------------------------------
    // Tabs

    private void createPanels() {
        bandPanel = new BandPanel(this, this);
        receivePanel = new ReceivePanel(this, this);
        panels.add(new ModePanel(this, this));
        panels.add(bandPanel);
        panels.add(new MemoryPanel(this, this));
        panels.add(receivePanel);
        panels.add(new TransmitPanel(this, this));
        panels.add(new ScopePanel(this, this));
        panels.add(new CwPanel(this, this));
        logPanel = new LogPanel(this, this);
        panels.add(logPanel);
    }

    private void setupTabs() {
        tabs.clear();
        int[] names = {R.string.tab_mode, R.string.tab_band, R.string.tab_memory, R.string.tab_rx, R.string.tab_tx,
                R.string.tab_scope, R.string.tab_cw, R.string.tab_log};

        LinearLayout tabRow = findViewById(R.id.tabs);
        for (int i = 0; i < names.length; i++) {
            TextView t = new TextView(this);
            t.setText(names[i]);
            t.setGravity(Gravity.CENTER);
            t.setTextAppearance(R.style.LabelLarge);
            t.setTextSize(14);
            t.setLetterSpacing(0.04f);
            t.setTextColor(getColorStateList(R.color.tab_text));
            t.setBackgroundResource(R.drawable.tab);
            t.setSingleLine(true);
            final int index = i;
            t.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    selectTab(index);
                }
            });
            // As wide as the label plus an equal share of what is left: the gaps come out even
            tabRow.addView(t, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.MATCH_PARENT, 1f));
            tabs.add(t);
        }
        if (sheet == null) {
            selectTab(0);
        } else {
            sheetScrim.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    closeSheet();
                }
            });
            findViewById(R.id.sheet_grip).setOnTouchListener(new SheetDrag());
        }
    }

    /** Drags the sheet down by its top strip; let go far or fast enough and it closes. */
    private class SheetDrag implements View.OnTouchListener {
        private float startY;
        private VelocityTracker velocity;

        @Override
        public boolean onTouch(View v, MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    startY = e.getRawY();
                    velocity = VelocityTracker.obtain();
                    track(e);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    track(e);
                    sheet.setTranslationY(Math.max(0, e.getRawY() - startY));
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    track(e);
                    velocity.computeCurrentVelocity(1000);
                    float speed = velocity.getYVelocity(); // px/s, down is positive
                    velocity.recycle();
                    float dragged = sheet.getTranslationY();
                    if (dragged > sheet.getHeight() / 4f || speed > Ui.dp(MainActivity.this, 800)) {
                        closeSheet();
                    } else {
                        sheet.animate().translationY(0).setDuration(150).start();
                    }
                    return true;
                default:
                    return false;
            }
        }

        // In screen coordinates: the grip moves with the finger, so in its own it barely moves
        private void track(MotionEvent e) {
            MotionEvent screen = MotionEvent.obtain(e);
            screen.setLocation(e.getRawX(), e.getRawY());
            velocity.addMovement(screen);
            screen.recycle();
        }
    }

    private void selectTab(int index) {
        if (sheet != null && index == shownTab && sheet.getVisibility() == View.VISIBLE) {
            closeSheet();
            return;
        }
        for (int i = 0; i < tabs.size(); i++) {
            tabs.get(i).setActivated(i == index);
        }
        if (index != shownTab) {
            panelHolder.removeAllViews();
            panelHolder.addView(panels.get(index).view());
            panelScroll.scrollTo(0, 0);
            shownTab = index;
        }
        if (sheet != null) {
            openSheet();
        }
    }

    private void openSheet() {
        if (sheet.getVisibility() == View.VISIBLE) {
            return;
        }
        // Leave a strip of the waterfall visible above it: tapping there closes the panel
        View stage = findViewById(R.id.stage);
        sheet.getLayoutParams().height = stage.getHeight() * 85 / 100;
        sheet.setVisibility(View.VISIBLE);
        sheet.setTranslationY(stage.getHeight());
        sheet.animate().translationY(0).setDuration(180).start();
        sheetScrim.setVisibility(View.VISIBLE);
        if (Build.VERSION.SDK_INT >= 33) {
            closeSheetOnBack = new OnBackInvokedCallback() {
                @Override
                public void onBackInvoked() {
                    closeSheet();
                }
            };
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, closeSheetOnBack);
        }
    }

    private void closeSheet() {
        if (sheet == null || sheet.getVisibility() != View.VISIBLE) {
            return;
        }
        for (TextView t : tabs) {
            t.setActivated(false);
        }
        // The view, not the field: a layout swap can end the animation
        final View closing = sheet;
        closing.animate().translationY(closing.getHeight()).setDuration(150).withEndAction(new Runnable() {
            @Override
            public void run() {
                closing.setVisibility(View.GONE);
            }
        }).start();
        sheetScrim.setVisibility(View.GONE);
        if (closeSheetOnBack != null) {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(closeSheetOnBack);
            closeSheetOnBack = null;
        }
    }

    @Override
    public void onBackPressed() {
        // Android 10-12 only; newer versions use closeSheetOnBack
        if (sheet != null && sheet.getVisibility() == View.VISIBLE) {
            closeSheet();
        } else {
            super.onBackPressed();
        }
    }

    // ------------------------------------------------------------------
    // RadioService.Client, main thread

    @Override
    public void onLinkState(int state, String message, boolean error) {
        boolean newlyConnected = state == RadioService.CONNECTED && linkState != RadioService.CONNECTED;
        linkState = state;
        status.setLink(state, message, error);
        showRecording(); // logging out ends a recording
        if (state != RadioService.CONNECTED) {
            onVoice(false);
        }
        if (state == RadioService.DISCONNECTED) {
            pttLatched = false;
            pttButton.setSelected(false);
            pttButton.setActivated(false);
        } else if (newlyConnected) {
            // Not when onResume() reports the same connection again: the waterfall kept going meanwhile
            spectrum.clear();
        }
        Rig r = rig();
        status.show(r != null ? r.snapshot() : null, settings.isConfigured());
    }

    @Override
    public void onRigEvent(int event, String detail) {
        int text;
        switch (event) {
            case Rig.EVENT_TUNER_MISSING:
                text = R.string.event_tuner_missing;
                break;
            case Rig.EVENT_TX_REFUSED:
                pttLatched = false;
                pttButton.setSelected(false);
                text = R.string.event_tx_refused;
                break;
            case Rig.EVENT_POWERED_OFF:
                spectrum.clear();
                text = R.string.event_powered_off;
                break;
            case Rig.EVENT_POWERED_ON:
                text = R.string.event_powered_on;
                break;
            default:
                text = R.string.event_refused;
                break;
        }
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onVoice(boolean voice) {
        voiceBadge.setVisibility(voice ? View.VISIBLE : View.GONE);
    }

    @Override
    public void onSweep(byte[] pixels, long startHz, long endHz, int mode, boolean outOfRange) {
        spectrum.addSweep(pixels, startHz, endHz, mode, outOfRange);
    }

    @Override
    public void onRigChanged() {
        Rig r = rig();
        if (r == null) {
            return;
        }
        RigState s = r.snapshot();
        if (!s.radioName.isEmpty()) {
            title.setText(s.radioName);
        }
        status.show(s, settings.isConfigured());
        if (s.poweredOn == RigState.NO) {
            frequency.setFrequency(0, false);
            meter.setReceive(0, false);
            txBadge.setVisibility(View.GONE);
            scanBadge.setVisibility(View.GONE);
            return;
        }
        showVfo(s);
        if (s.transmitting) {
            meter.setTransmit(s.po, s.swr, s.alc);
        } else {
            meter.setReceive(s.sMeter, s.overflow);
        }
        if (meterTx != null) {
            meterTx.setTransmit(s.po, s.swr, s.alc);
        }
        spectrum.setVfo(s.frequency, s.mode, s.filterWidth, s.transmitting);
        txBadge.setVisibility(s.transmitting ? View.VISIBLE : View.GONE);
        scanBadge.setVisibility(s.scanning ? View.VISIBLE : View.GONE);
        scanBadge.setText(s.scanHolding ? R.string.scan_hold : R.string.scan);
        pttButton.setActivated(s.transmitting);
        pttButton.setSelected(s.pttRequested || pttLatched);
        tuneButton.setVisibility(s.tunerAvailable == RigState.YES ? View.VISIBLE : View.GONE);
        tuneButton.setActivated(s.tuner == 2);
        for (Panel p : panels) {
            p.update(s);
        }
    }

    private void showVfo(RigState s) {
        frequency.setFrequency(s.frequency, s.transmitting);
        SpannableStringBuilder mode = new SpannableStringBuilder();
        if (s.mode >= 0) {
            // The mode is what the operator looks for at a glance; filter details stay small
            mode.append(Mode.name(s.mode) + (s.dataMode ? "-D" : ""), new RelativeSizeSpan(1.6f),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            String filter = "  FIL" + s.filter;
            if (s.filterWidth > 0 && Mode.hasPassband(s.mode)) {
                filter += String.format(Locale.US, " · %.1f kHz", s.filterWidth / 1000f);
            }
            mode.append(filter, new ForegroundColorSpan(getColor(R.color.text_label)),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        modeLabel.setText(mode);
        String other = s.otherFrequency > 0 ? "B " + Ui.formatFreq(s.otherFrequency) : "";
        int toneMode = s.function(Function.TONE_SQUELCH);
        if (toneMode == 1 || toneMode == 2) {
            other = (toneMode == 1 ? "T " : "TSQL ") + Ctcss.name(toneMode == 1 ? s.repeaterTone : s.tsqlTone)
                    + "  " + other;
        }
        if (s.split) {
            other = "SPLIT  " + other;
        } else if (s.duplex == 1) {
            other = "DUP−  " + other;
        } else if (s.duplex == 2) {
            other = "DUP+  " + other;
        }
        vfoB.setText(other);
    }

    // ------------------------------------------------------------------
    // Start-up

    private void requestPermissionsIfNeeded() {
        List<String> missing = new ArrayList<>();
        for (String p : new String[]{Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS}) {
            if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) {
                missing.add(p);
            }
        }
        if (!missing.isEmpty()) {
            requestPermissions(missing.toArray(new String[0]), REQ_PERMISSIONS);
        }
    }

    /** If the app crashed last time, offers the report once. */
    private void showLastCrash() {
        final String report = CrashReports.takeLast(this);
        if (report == null) {
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.crash_title)
                .setMessage(getString(R.string.crash_message) + "\n\n"
                        + (report.length() > 4000 ? report.substring(0, 4000) + "…" : report))
                .setPositiveButton(R.string.diag_copy, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        ClipboardManager cm = getSystemService(ClipboardManager.class);
                        cm.setPrimaryClip(ClipData.newPlainText("crash", report));
                        Toast.makeText(MainActivity.this, R.string.diag_copied, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }
}
