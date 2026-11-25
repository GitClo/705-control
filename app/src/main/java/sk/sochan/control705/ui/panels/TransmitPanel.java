package sk.sochan.control705.ui.panels;

import android.content.Context;
import android.widget.TextView;

import java.util.Locale;

import sk.sochan.control705.radio.Function;
import sk.sochan.control705.radio.Level;
import sk.sochan.control705.radio.MeterScale;
import sk.sochan.control705.rig.Rig;
import sk.sochan.control705.rig.RigState;
import sk.sochan.control705.ui.Controls;

/** RF power, microphone, compressor, VOX, monitor, antenna tuner. */
public final class TransmitPanel extends Panel {

    private final TextView powerTitle;
    private final Controls.Slider rfPower;
    private final Controls.Slider micGain;
    private final Controls.ChipGroup functions;
    private final Controls.Slider compLevel;
    private final Controls.Slider voxGain;
    private final Controls.Slider monitorGain;
    /** What the supply allows; the setting itself always spans 10 W. */
    private double maxWatts = 10;

    public TransmitPanel(Context context, final Host host) {
        super(context, host);
        powerTitle = Controls.title(view, "Power");
        rfPower = Controls.slider(view, "Power", 255, new Controls.Format() {
            @Override
            public String format(int v) {
                return String.format(Locale.US, "%d%% %.1fW", Math.round(v * 100 / 255f),
                        MeterScale.rfPowerWatts(v, maxWatts));
            }
        }, levelSetter(Level.RF_POWER));
        micGain = Controls.slider(view, "Microphone", 255, Controls.PERCENT, levelSetter(Level.MIC_GAIN));

        Controls.title(view, "Functions");
        functions = Controls.chips(view, 4, new String[]{"COMP", "VOX", "MONI", "ATU"}, new Controls.OnChip() {
            @Override
            public void onChip(int i) {
                Rig r = host.rig();
                if (r == null) {
                    return;
                }
                switch (i) {
                    case 0: r.toggle(Function.COMPRESSOR); break;
                    case 1: r.toggle(Function.VOX); break;
                    case 2: r.toggle(Function.MONITOR); break;
                    default: r.setTuner(r.snapshot().tuner != 0 ? 0 : 1); break;
                }
            }
        });
        compLevel = Controls.slider(view, "COMP", 255, Controls.PERCENT, levelSetter(Level.COMP));
        voxGain = Controls.slider(view, "VOX gain", 255, Controls.PERCENT, levelSetter(Level.VOX));
        monitorGain = Controls.slider(view, "Monitor", 255, Controls.PERCENT, levelSetter(Level.MONITOR));
    }

    @Override
    public void update(RigState s) {
        maxWatts = MeterScale.maxWatts(s.vd);
        if (s.vd > 0) {
            powerTitle.setText(maxWatts < 10 ? "Power (battery, max 5 W)" : "Power (external supply, max 10 W)");
        }
        rfPower.setValue(s.level(Level.RF_POWER));
        micGain.setValue(s.level(Level.MIC_GAIN));
        functions.setChecked(0, s.isOn(Function.COMPRESSOR));
        functions.setChecked(1, s.isOn(Function.VOX));
        functions.setChecked(2, s.isOn(Function.MONITOR));
        functions.setChecked(3, s.tuner != 0);
        functions.chips[3].setEnabled(s.tunerAvailable != RigState.NO);
        compLevel.setValue(s.level(Level.COMP));
        voxGain.setValue(s.level(Level.VOX));
        monitorGain.setValue(s.level(Level.MONITOR));
    }
}
