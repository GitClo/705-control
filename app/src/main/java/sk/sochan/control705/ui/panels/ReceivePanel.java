package sk.sochan.control705.ui.panels;

import android.content.Context;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;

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
    private final Controls.Keys preamp;
    private final Controls.Keys attenuator;
    private final Controls.Keys agc;
    private final Controls.Keys noise;
    private final Controls.Slider nbLevel;
    private final Controls.Slider nrLevel;
    private final Controls.Slider phoneVolume;
    private final Button record;

    public ReceivePanel(Context context, final PhoneAudioHost host) {
        super(context, host);
        LinearLayout gain = Controls.card(view, "Gain");
        afGain = Controls.slider(gain, "AF (radio)", 255, Controls.PERCENT, levelSetter(Level.AF_GAIN));
        rfGain = Controls.slider(gain, "RF", 255, Controls.PERCENT, levelSetter(Level.RF_GAIN));
        squelch = Controls.slider(gain, "Squelch", 255, Controls.PERCENT, levelSetter(Level.SQUELCH));

        LinearLayout frontEnd = Controls.card(view, "Front end");
        LinearLayout row = Controls.row(frontEnd);
        preamp = Controls.keys(row, 3, new String[]{"OFF", "P.AMP 1", "P.AMP 2"}, new Controls.OnChip() {
            @Override
            public void onChip(int i) {
                Rig r = host.rig();
                if (r != null) {
                    r.setFunction(Function.PREAMP, i);
                }
            }
        });
        attenuator = Controls.switches(row, 1, new String[]{"ATT"}, new Controls.OnChip() {
            @Override
            public void onChip(int i) {
                Rig r = host.rig();
                if (r != null) {
                    r.setAttenuator(r.snapshot().attenuator == 0);
                }
            }
        });
        Controls.label(frontEnd, "AGC");
        agc = Controls.keys(frontEnd, 3, new String[]{"FAST", "MID", "SLOW"}, new Controls.OnChip() {
            @Override
            public void onChip(int i) {
                Rig r = host.rig();
                if (r != null) {
                    r.setFunction(Function.AGC, i + 1);
                }
            }
        });

        LinearLayout noiseCard = Controls.card(view, "Noise");
        final Function[] noiseFunctions = {Function.NB, Function.NR, Function.AUTO_NOTCH, Function.MANUAL_NOTCH};
        noise = Controls.switches(noiseCard, 2, new String[]{"NB", "NR", "Auto notch", "Manual notch"},
                new Controls.OnChip() {
                    @Override
                    public void onChip(int i) {
                        toggle(noiseFunctions[i]);
                    }
                });
        nbLevel = Controls.slider(noiseCard, "NB level", 255, Controls.PERCENT, levelSetter(Level.NB));
        nrLevel = Controls.slider(noiseCard, "NR level", 255, Controls.PERCENT, levelSetter(Level.NR));

        LinearLayout phone = Controls.card(view, "Phone");
        phoneVolume = Controls.slider(phone, "Volume", 100, new Controls.Format() {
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
        record = Controls.button(phone, "", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                host.setRecording(!host.isRecording());
            }
        });
        showRecording(false);
        Controls.hint(phone, "Recordings go to Downloads / 705 Control.");
    }

    public void showRecording(boolean on) {
        Controls.showRunning(record, on, "Record", "Stop recording");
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
        attenuator.setChecked(0, s.attenuator > 0);
        agc.select(s.function(Function.AGC) - 1);
        noise.setChecked(0, s.isOn(Function.NB));
        noise.setChecked(1, s.isOn(Function.NR));
        noise.setChecked(2, s.isOn(Function.AUTO_NOTCH));
        noise.setChecked(3, s.isOn(Function.MANUAL_NOTCH));
        nbLevel.setValue(s.level(Level.NB));
        nrLevel.setValue(s.level(Level.NR));
    }
}
