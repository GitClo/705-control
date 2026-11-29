package sk.sochan.control705.ui.panels;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

import sk.sochan.control705.radio.FilterWidth;
import sk.sochan.control705.radio.Level;
import sk.sochan.control705.radio.Mode;
import sk.sochan.control705.rig.Rig;
import sk.sochan.control705.rig.RigState;
import sk.sochan.control705.ui.Controls;

/** Operating mode, filter, passband width and PBT. */
public final class ModePanel extends Panel {

    private static final int PBT_CENTER = 128;

    private final Controls.Keys modes;
    private final Controls.Keys filters;
    private final Controls.Keys data;
    private final Controls.Slider width;
    private final Controls.Slider pbtInner;
    private final Controls.Slider pbtOuter;
    private final View pbtReset;
    private final TextView fixedFilter;
    private final TextView noPbt;
    private int mode = Mode.USB;

    public ModePanel(Context context, final Host host) {
        super(context, host);
        String[] modeNames = new String[Mode.ALL.length];
        for (int i = 0; i < modeNames.length; i++) {
            modeNames[i] = Mode.name(Mode.ALL[i]);
        }
        LinearLayout modeCard = Controls.card(view, "Operating mode");
        modes = Controls.keys(modeCard, 4, modeNames, new Controls.OnChip() {
            @Override
            public void onChip(int i) {
                Rig r = host.rig();
                if (r != null) {
                    r.setMode(Mode.ALL[i]);
                }
            }
        });

        LinearLayout filterCard = Controls.card(view, "Filter");
        LinearLayout row = Controls.row(filterCard);
        filters = Controls.keys(row, 3, new String[]{"FIL1", "FIL2", "FIL3"}, new Controls.OnChip() {
            @Override
            public void onChip(int i) {
                Rig r = host.rig();
                if (r != null) {
                    r.setFilter(i + 1);
                }
            }
        });
        data = Controls.switches(row, 1, new String[]{"DATA"}, new Controls.OnChip() {
            @Override
            public void onChip(int i) {
                Rig r = host.rig();
                if (r != null) {
                    r.setDataMode(!r.snapshot().dataMode);
                }
            }
        });
        width = Controls.slider(filterCard, "Width", FilterWidth.MAX_INDEX, new Controls.Format() {
            @Override
            public String format(int index) {
                int hz = FilterWidth.hz(mode, index);
                return hz >= 1000 ? String.format(Locale.US, "%.1fk", hz / 1000f) : String.valueOf(hz);
            }
        }, new Controls.OnValue() {
            @Override
            public void onValue(int index) {
                Rig r = host.rig();
                if (r != null) {
                    r.setFilterWidth(FilterWidth.hz(mode, index));
                }
            }
        });
        fixedFilter = Controls.hint(filterCard, "FM, WFM and DV have fixed filters: FIL1-3 choose the width.");

        LinearLayout pbtCard = Controls.card(view, "Passband tuning");
        Controls.Format offset = new Controls.Format() {
            @Override
            public String format(int v) {
                return String.valueOf(v - PBT_CENTER);
            }
        };
        pbtInner = Controls.slider(pbtCard, "Inner", 255, offset, levelSetter(Level.PBT_INNER));
        pbtOuter = Controls.slider(pbtCard, "Outer", 255, offset, levelSetter(Level.PBT_OUTER));
        pbtReset = Controls.button(pbtCard, "Reset PBT", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Rig r = host.rig();
                if (r != null) {
                    r.setLevel(Level.PBT_INNER, PBT_CENTER);
                    r.setLevel(Level.PBT_OUTER, PBT_CENTER);
                }
            }
        });
        noPbt = Controls.hint(pbtCard, "Not in FM, WFM and DV.");
    }

    @Override
    public void update(RigState s) {
        mode = s.mode;
        modes.select(indexOf(Mode.ALL, s.mode));
        filters.select(s.filter - 1);
        data.setChecked(0, s.dataMode);
        if (s.filterWidth > 0) {
            width.setValue(FilterWidth.index(s.mode, s.filterWidth));
        }
        pbtInner.setValue(s.level(Level.PBT_INNER));
        pbtOuter.setValue(s.level(Level.PBT_OUTER));
        // Measured: in FM the radio refuses width (1A 03) and PBT (14 07/08)
        boolean passband = Mode.hasPassband(s.mode);
        width.setEnabled(passband);
        pbtInner.setEnabled(passband);
        pbtOuter.setEnabled(passband);
        pbtReset.setEnabled(passband);
        pbtReset.setAlpha(passband ? 1f : 0.4f);
        fixedFilter.setVisibility(passband ? View.GONE : View.VISIBLE);
        noPbt.setVisibility(passband ? View.GONE : View.VISIBLE);
    }
}
