package sk.sochan.control705.ui.panels;

import android.content.Context;
import android.widget.LinearLayout;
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

    private final TextView supply;
    private final Controls.Slider rfPower;
    private final Controls.Slider micGain;
    private final Controls.Keys functions;
    private final Controls.Slider compLevel;
    private final Controls.Slider voxGain;
    private final Controls.Slider monitorGain;
    /** What the supply allows; the setting itself always spans 10 W. */
    private double maxWatts = 10;

    public TransmitPanel(Context context, final Host host) {
        super(context, host);
        LinearLayout power = Controls.card(view, "Power");
        rfPower = Controls.slider(power, "Power", 255, new Controls.Format() {
            @Override
            public String format(int v) {
                return String.format(Locale.US, "%d%% · %.1fW", Math.round(v * 100 / 255f),
                        MeterScale.rfPowerWatts(v, maxWatts));
            }
        }, levelSetter(Level.RF_POWER));
        micGain = Controls.slider(power, "Microphone", 255, Controls.PERCENT, levelSetter(Level.MIC_GAIN));
        supply = Controls.hint(power, "");

        LinearLayout functionCard = Controls.card(view, "Functions");
        functions = Controls.switches(functionCard, 2, new String[]{"COMP", "VOX", "Monitor", "Tuner"},
                new Controls.OnChip() {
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
        compLevel = Controls.slider(functionCard, "COMP", 255, Controls.PERCENT, levelSetter(Level.COMP));
        voxGain = Controls.slider(functionCard, "VOX gain", 255, Controls.PERCENT, levelSetter(Level.VOX));
        monitorGain = Controls.slider(functionCard, "Monitor", 255, Controls.PERCENT, levelSetter(Level.MONITOR));
    }

    @Override
    public void update(RigState s) {
        maxWatts = MeterScale.maxWatts(s.vd);
        if (s.vd > 0) {
            supply.setText(maxWatts < 10 ? "On battery the radio gives at most 5 W."
                    : "External supply: up to 10 W.");
        }
        rfPower.setValue(s.level(Level.RF_POWER));
        micGain.setValue(s.level(Level.MIC_GAIN));
        functions.setChecked(0, s.isOn(Function.COMPRESSOR));
        functions.setChecked(1, s.isOn(Function.VOX));
        functions.setChecked(2, s.isOn(Function.MONITOR));
        functions.setChecked(3, s.tuner != 0);
        functions.keys[3].setEnabled(s.tunerAvailable != RigState.NO);
        functions.keys[3].setAlpha(s.tunerAvailable != RigState.NO ? 1f : 0.4f);
        compLevel.setValue(s.level(Level.COMP));
        voxGain.setValue(s.level(Level.VOX));
        monitorGain.setValue(s.level(Level.MONITOR));
    }
}
