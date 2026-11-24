package sk.sochan.control705.ui.panels;

import android.content.Context;

import sk.sochan.control705.radio.Function;
import sk.sochan.control705.radio.Level;
import sk.sochan.control705.rig.Rig;
import sk.sochan.control705.rig.RigState;
import sk.sochan.control705.ui.Controls;

/** Gains, preamp and attenuator, AGC, noise blanker and reduction, notch, phone volume and recording. */
public final class ReceivePanel extends Panel {

    /** The phone's own volume and the recording live in the service, not the radio. */
    public interface PhoneAudioHost extends Host {
        void setPhoneVolume(float volume);

        boolean isRecording();

        void setRecording(boolean on);
    }

    private final Controls.Slider afGain;
    private final Controls.Slider rfGain;
    private final Controls.Slider squelch;
    private final Controls.ChipGroup preamp;
    private final Controls.ChipGroup agc;
    private final Controls.ChipGroup noise;
    private final Controls.Slider nbLevel;
    private final Controls.Slider nrLevel;
    private final Controls.Slider phoneVolume;
    private final Controls.ChipGroup record;

    public ReceivePanel(Context context, final PhoneAudioHost host) {
        super(context, host);
        Controls.title(view, "Gain");
        afGain = Controls.slider(view, "AF (radio)", 255, Controls.PERCENT, levelSetter(Level.AF_GAIN));
        rfGain = Controls.slider(view, "RF", 255, Controls.PERCENT, levelSetter(Level.RF_GAIN));
        squelch = Controls.slider(view, "Squelch", 255, Controls.PERCENT, levelSetter(Level.SQUELCH));

        Controls.title(view, "Preamp / attenuator");
        preamp = Controls.chips(view, 4, new String[]{"PRE OFF", "PRE 1", "PRE 2", "ATT 20"}, new Controls.OnChip() {
            @Override
            public void onChip(int i) {
                Rig r = host.rig();
                if (r == null) {
                    return;
                }
                if (i < 3) {
                    r.setFunction(Function.PREAMP, i);
                } else {
                    r.setAttenuator(r.snapshot().attenuator == 0);
                }
            }
        });

        Controls.title(view, "AGC");
        agc = Controls.chips(view, 3, new String[]{"FAST", "MID", "SLOW"}, new Controls.OnChip() {
            @Override
            public void onChip(int i) {
                Rig r = host.rig();
                if (r != null) {
                    r.setFunction(Function.AGC, i + 1);
                }
            }
        });

        Controls.title(view, "Noise and notch");
        final Function[] noiseFunctions = {Function.NB, Function.NR, Function.AUTO_NOTCH, Function.MANUAL_NOTCH};
        noise = Controls.chips(view, 4, new String[]{"NB", "NR", "AUTO N", "MAN N"}, new Controls.OnChip() {
            @Override
            public void onChip(int i) {
                toggle(noiseFunctions[i]);
            }
        });
        nbLevel = Controls.slider(view, "NB level", 255, Controls.PERCENT, levelSetter(Level.NB));
        nrLevel = Controls.slider(view, "NR level", 255, Controls.PERCENT, levelSetter(Level.NR));

        Controls.title(view, "Phone");
        phoneVolume = Controls.slider(view, "Volume", 100, new Controls.Format() {
            @Override
            public String format(int v) {
                return v + " %";
            }
        }, new Controls.OnValue() {
            @Override
            public void onValue(int v) {
                host.setPhoneVolume(v / 100f);
            }
        });
        record = Controls.chips(view, 4, new String[]{"REC"}, new Controls.OnChip() {
            @Override
            public void onChip(int i) {
                host.setRecording(!host.isRecording());
            }
        });
    }

    public void showRecording(boolean on) {
        record.setChecked(0, on);
    }

    public void showPhoneVolume(float volume) {
        phoneVolume.setValue(Math.round(volume * 100));
    }

    @Override
    public void update(RigState s) {
        afGain.setValue(s.level(Level.AF_GAIN));
        rfGain.setValue(s.level(Level.RF_GAIN));
        squelch.setValue(s.level(Level.SQUELCH));
        preamp.select(s.function(Function.PREAMP));
        preamp.setChecked(3, s.attenuator > 0);
        agc.select(s.function(Function.AGC) - 1);
        noise.setChecked(0, s.isOn(Function.NB));
        noise.setChecked(1, s.isOn(Function.NR));
        noise.setChecked(2, s.isOn(Function.AUTO_NOTCH));
        noise.setChecked(3, s.isOn(Function.MANUAL_NOTCH));
        nbLevel.setValue(s.level(Level.NB));
        nrLevel.setValue(s.level(Level.NR));
    }
}
