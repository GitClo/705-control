package sk.sochan.control705.ui.panels;

import android.content.Context;

import sk.sochan.control705.radio.Band;
import sk.sochan.control705.radio.Region;
import sk.sochan.control705.rig.Rig;
import sk.sochan.control705.rig.RigState;
import sk.sochan.control705.ui.Controls;
import sk.sochan.control705.ui.Ui;

/** Bands, VFO A/B, split and duplex, tuning step. */
public final class BandPanel extends Panel {

    /** The main screen keeps the tuning step. */
    public interface StepHost extends Host {
        int step();

        void setStep(int hz);
    }

    public static final int[] STEPS = {1, 10, 50, 100, 500, 1000, 2500, 5000, 9000, 10000, 12500, 25000};

    private final Controls.ChipGroup bands;
    private final Controls.ChipGroup duplex;
    private final Controls.ChipGroup steps;
    private Band[] bandList = Band.forRegion(Region.ONE);

    public BandPanel(Context context, final StepHost host) {
        super(context, host);
        String[] bandNames = new String[bandList.length];
        for (int i = 0; i < bandNames.length; i++) {
            bandNames[i] = bandList[i].name;
        }
        Controls.title(view, "Band");
        bands = Controls.chips(view, 4, bandNames, new Controls.OnChip() {
            @Override
            public void onChip(int i) {
                Rig r = host.rig();
                if (r != null) {
                    r.gotoBand(bandList[i]);
                }
            }
        });

        Controls.title(view, "VFO");
        Controls.chips(view, 4, new String[]{"VFO A", "VFO B", "A = B", "A ⇄ B"}, new Controls.OnChip() {
            @Override
            public void onChip(int i) {
                Rig r = host.rig();
                if (r == null) {
                    return;
                }
                switch (i) {
                    case 0: r.selectVfo(false); break;
                    case 1: r.selectVfo(true); break;
                    case 2: r.equalizeVfo(); break;
                    default: r.swapVfo(); break;
                }
            }
        });
        duplex = Controls.chips(view, 4, new String[]{"SPLIT", "SIMPLEX", "DUP−", "DUP+"}, new Controls.OnChip() {
            @Override
            public void onChip(int i) {
                Rig r = host.rig();
                if (r == null) {
                    return;
                }
                if (i == 0) {
                    r.setSplit(!r.snapshot().split);
                } else {
                    r.setDuplex(i - 1);
                }
            }
        });

        Controls.title(view, "Tuning step");
        String[] stepNames = new String[STEPS.length];
        for (int i = 0; i < STEPS.length; i++) {
            stepNames[i] = Ui.formatStep(STEPS[i]);
        }
        steps = Controls.chips(view, 4, stepNames, new Controls.OnChip() {
            @Override
            public void onChip(int i) {
                host.setStep(STEPS[i]);
            }
        });
        showStep(host.step());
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
        bands.select(Band.indexOf(bandList, s.frequency));
        duplex.setChecked(0, s.split);
        duplex.setChecked(1, !s.split && s.duplex == 0);
        duplex.setChecked(2, s.duplex == 1);
        duplex.setChecked(3, s.duplex == 2);
    }
}
