package sk.sochan.control705.ui.panels;

import android.content.Context;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

import sk.sochan.control705.radio.Band;
import sk.sochan.control705.radio.Region;
import sk.sochan.control705.rig.Rig;
import sk.sochan.control705.rig.RigState;
import sk.sochan.control705.ui.Controls;
import sk.sochan.control705.ui.Ui;

/** Software scan, bands, VFO A/B, split and duplex, tuning step. */
public final class BandPanel extends Panel {

    /** The main screen keeps the tuning step. */
    public interface StepHost extends Host {
        int step();

        void setStep(int hz);
    }

    public static final int[] STEPS = {1, 10, 50, 100, 500, 1000, 2500, 5000, 9000, 10000, 12500, 25000};
    /** Smaller tuning steps make no sense for scanning channels; 12.5 kHz then. */
    private static final int MIN_SCAN_STEP = 5000;
    private static final int DEFAULT_SCAN_STEP = 12500;
    private static final String START_SCAN = "Start scan";
    private static final String STOP_SCAN = "Stop scan";

    private final StepHost stepHost;

    private final Button scanButton;
    private final TextView scanStatus;
    private final Controls.Keys bands;
    private final Controls.Keys split;
    private final Controls.Keys duplex;
    private final Controls.Keys steps;
    private boolean voiceOnly;
    private Band[] bandList = Band.forRegion(Region.ONE);

    public BandPanel(Context context, final StepHost host) {
        super(context, host);
        stepHost = host;

        // Scan first: it is the one thing here that keeps running
        LinearLayout scanCard = Controls.card(view, "Scan");
        scanButton = Controls.button(scanCard, "", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Rig r = host.rig();
                if (r == null) {
                    return;
                }
                if (r.snapshot().scanning) {
                    r.stopScan();
                } else {
                    startScan(r);
                }
            }
        });
        Controls.showRunning(scanButton, false, START_SCAN, STOP_SCAN);
        scanStatus = Controls.hint(scanCard, "");
        Controls.switchRow(scanCard, "Voice only", "Skip carriers, data and noise", new Controls.OnToggle() {
            @Override
            public void onToggle(boolean on) {
                voiceOnly = on;
                Rig r = host.rig();
                if (r != null && r.snapshot().scanning) {
                    startScan(r); // the new rule from here on
                }
            }
        });
        Controls.hint(scanCard, "Stops where the squelch opens: set the squelch so it stays closed on "
                + "empty channels.");

        String[] bandNames = new String[bandList.length];
        for (int i = 0; i < bandNames.length; i++) {
            bandNames[i] = bandList[i].name;
        }
        LinearLayout bandCard = Controls.card(view, "Band");
        bands = Controls.keys(bandCard, 4, bandNames, new Controls.OnChip() {
            @Override
            public void onChip(int i) {
                Rig r = host.rig();
                if (r != null) {
                    r.gotoBand(bandList[i]);
                }
            }
        });

        LinearLayout vfoCard = Controls.card(view, "VFO");
        LinearLayout vfoRow = Controls.row(vfoCard);
        // Buttons, not keys: the radio doesn't tell which VFO is in use
        Controls.button(vfoRow, "VFO A", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Rig r = host.rig();
                if (r != null) {
                    r.selectVfo(false);
                }
            }
        });
        Controls.button(vfoRow, "VFO B", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Rig r = host.rig();
                if (r != null) {
                    r.selectVfo(true);
                }
            }
        });
        Controls.button(vfoRow, "A = B", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Rig r = host.rig();
                if (r != null) {
                    r.equalizeVfo();
                }
            }
        });
        Controls.button(vfoRow, "A ⇄ B", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Rig r = host.rig();
                if (r != null) {
                    r.swapVfo();
                }
            }
        });
        LinearLayout duplexRow = Controls.row(vfoCard);
        split = Controls.switches(duplexRow, 1, new String[]{"SPLIT"}, new Controls.OnChip() {
            @Override
            public void onChip(int i) {
                Rig r = host.rig();
                if (r != null) {
                    r.setSplit(!r.snapshot().split);
                }
            }
        });
        duplex = Controls.keys(duplexRow, 3, new String[]{"SIMPLEX", "DUP−", "DUP+"}, new Controls.OnChip() {
            @Override
            public void onChip(int i) {
                Rig r = host.rig();
                if (r != null) {
                    r.setDuplex(i);
                }
            }
        });

        LinearLayout stepCard = Controls.card(view, "Tuning step");
        String[] stepNames = new String[STEPS.length];
        for (int i = 0; i < STEPS.length; i++) {
            stepNames[i] = Ui.formatStep(STEPS[i]);
        }
        steps = Controls.keys(stepCard, 4, stepNames, new Controls.OnChip() {
            @Override
            public void onChip(int i) {
                host.setStep(STEPS[i]);
            }
        });
        showStep(host.step());
    }

    /** Channel step of a scan: the tuning step, or 12.5 kHz if that is too fine for channels. */
    private int scanStep() {
        return stepHost.step() >= MIN_SCAN_STEP ? stepHost.step() : DEFAULT_SCAN_STEP;
    }

    private void startScan(Rig r) {
        long hz = r.snapshot().frequency;
        int band = Band.indexOf(bandList, hz);
        if (band < 0) {
            Toast.makeText(context, "Tune into a band to scan it", Toast.LENGTH_SHORT).show();
            return;
        }
        r.startScan(bandList[band].startHz, bandList[band].endHz, scanStep(), voiceOnly);
    }

    /** Band edges and defaults of the user's region; the band names stay the same. */
    public void setRegion(Region region) {
        bandList = Band.forRegion(region);
    }

    public void showStep(int hz) {
        steps.select(indexOf(STEPS, hz));
    }

    @Override
    public void update(RigState s) {
        int band = Band.indexOf(bandList, s.frequency);
        bands.select(band);
        split.setChecked(0, s.split);
        duplex.select(s.split ? -1 : s.duplex);
        Controls.showRunning(scanButton, s.scanning, START_SCAN, STOP_SCAN);
        scanStatus.setText(scanStatus(s, band));
    }

    private String scanStatus(RigState s, int band) {
        if (s.scanning) {
            return s.scanHolding ? "Holding on " + Ui.formatFreq(s.frequency) : "Scanning…";
        }
        if (band < 0) {
            return "Tune into a band to scan it.";
        }
        return String.format(Locale.US, "%s – %s MHz in %s steps", mhz(bandList[band].startHz),
                mhz(bandList[band].endHz), Ui.formatStep(scanStep()));
    }

    private static String mhz(long hz) {
        return String.format(Locale.US, "%.3f", hz / 1e6);
    }
}
