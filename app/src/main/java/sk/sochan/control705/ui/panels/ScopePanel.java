package sk.sochan.control705.ui.panels;

import android.content.Context;
import android.widget.LinearLayout;

import java.util.Locale;

import sk.sochan.control705.rig.Rig;
import sk.sochan.control705.rig.RigState;
import sk.sochan.control705.ui.Controls;

/** Scope on/off and hold, mode, span, speed and reference level. */
public final class ScopePanel extends Panel {

    /** Turning the scope off clears the waterfall. */
    public interface ScopeHost extends Host {
        void clearSpectrum();
    }

    /** ± half span, Hz */
    private static final int[] SPANS = {2500, 5000, 10000, 25000, 50000, 100000, 250000, 500000};
    /** REF slider: 0.5 dB steps from -20 to +20 dB, 40 = 0 dB */
    private static final int REF_STEPS = 80;

    private final Controls.Keys toggles;
    private final Controls.Keys modes;
    private final Controls.Keys spans;
    private final Controls.Keys speeds;
    private final Controls.Slider ref;

    public ScopePanel(Context context, final ScopeHost host) {
        super(context, host);
        LinearLayout scope = Controls.card(view, "Scope");
        toggles = Controls.switches(scope, 2, new String[]{"Scope on", "Hold"}, new Controls.OnChip() {
            @Override
            public void onChip(int i) {
                Rig r = host.rig();
                if (r == null) {
                    return;
                }
                RigState s = r.snapshot();
                if (i == 1) {
                    r.setScopeHold(!s.scopeHold);
                    return;
                }
                r.setScopeOn(!s.scopeOn);
                if (s.scopeOn) {
                    host.clearSpectrum();
                }
            }
        });
        Controls.label(scope, "Mode");
        modes = Controls.keys(scope, 4, new String[]{"CENTER", "FIXED", "SCR-C", "SCR-F"}, new Controls.OnChip() {
            @Override
            public void onChip(int i) {
                Rig r = host.rig();
                if (r != null) {
                    r.setScopeMode(i);
                }
            }
        });

        LinearLayout spanCard = Controls.card(view, "Span (center mode)");
        String[] spanNames = new String[SPANS.length];
        for (int i = 0; i < SPANS.length; i++) {
            spanNames[i] = "±" + (SPANS[i] % 1000 == 0 ? String.valueOf(SPANS[i] / 1000) : String.valueOf(SPANS[i] / 1000.0)) + "k";
        }
        spans = Controls.keys(spanCard, 4, spanNames, new Controls.OnChip() {
            @Override
            public void onChip(int i) {
                Rig r = host.rig();
                if (r != null) {
                    r.setScopeSpan(SPANS[i]);
                }
            }
        });

        LinearLayout speedCard = Controls.card(view, "Speed and reference");
        speeds = Controls.keys(speedCard, 3, new String[]{"FAST", "MID", "SLOW"}, new Controls.OnChip() {
            @Override
            public void onChip(int i) {
                Rig r = host.rig();
                if (r != null) {
                    r.setScopeSpeed(i);
                }
            }
        });
        ref = Controls.slider(speedCard, "Reference", REF_STEPS, new Controls.Format() {
            @Override
            public String format(int v) {
                return String.format(Locale.US, "%+.1f dB", (v - REF_STEPS / 2) / 2f);
            }
        }, new Controls.OnValue() {
            @Override
            public void onValue(int v) {
                Rig r = host.rig();
                if (r != null) {
                    r.setScopeRef((v - REF_STEPS / 2) * 5);
                }
            }
        });
    }

    @Override
    public void update(RigState s) {
        toggles.setChecked(0, s.scopeOn);
        toggles.setChecked(1, s.scopeHold);
        modes.select(s.scopeMode);
        spans.select(indexOf(SPANS, s.scopeSpan));
        speeds.select(s.scopeSpeed);
        ref.setValue(s.scopeRef / 5 + REF_STEPS / 2);
    }
}
