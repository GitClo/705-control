package sk.sochan.control705.ui.panels;

import android.content.Context;
import android.view.View;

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

    private final Controls.ChipGroup modes;
    private final Controls.ChipGroup filters;
    private final Controls.Slider width;
    private final Controls.Slider pbtInner;
    private final Controls.Slider pbtOuter;
    private int mode = Mode.USB;

    public ModePanel(Context context, Host host) {
        super(context, host);
        String[] modeNames = new String[Mode.ALL.length];
        for (int i = 0; i < modeNames.length; i++) {
            modeNames[i] = Mode.name(Mode.ALL[i]);
        }
        Controls.title(view, "Operating mode");
        modes = Controls.chips(view, 5, modeNames, new Controls.OnChip() {
            @Override
            public void onChip(int i) {
                Rig r = host.rig();
                if (r != null) {
                    r.setMode(Mode.ALL[i]);
                }
            }
        });

        Controls.title(view, "Filter");
        filters = Controls.chips(view, 4, new String[]{"FIL1", "FIL2", "FIL3", "DATA"}, new Controls.OnChip() {
            @Override
            public void onChip(int i) {
                Rig r = host.rig();
                if (r == null) {
                    return;
                }
                if (i < 3) {
                    r.setFilter(i + 1);
                } else {
                    r.setDataMode(!r.snapshot().dataMode);
                }
            }
        });
        width = Controls.slider(view, "Width", FilterWidth.MAX_INDEX, new Controls.Format() {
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

        Controls.Format offset = new Controls.Format() {
            @Override
            public String format(int v) {
                return String.valueOf(v - PBT_CENTER);
            }
        };
        pbtInner = Controls.slider(view, "PBT inner", 255, offset, levelSetter(Level.PBT_INNER));
        pbtOuter = Controls.slider(view, "PBT outer", 255, offset, levelSetter(Level.PBT_OUTER));
        Controls.chips(view, 2, new String[]{"Reset PBT", ""}, new Controls.OnChip() {
            @Override
            public void onChip(int i) {
                Rig r = host.rig();
                if (r != null && i == 0) {
                    r.setLevel(Level.PBT_INNER, PBT_CENTER);
                    r.setLevel(Level.PBT_OUTER, PBT_CENTER);
                }
            }
        }).chips[1].setVisibility(View.INVISIBLE);
    }

    @Override
    public void update(RigState s) {
        mode = s.mode;
        modes.select(indexOf(Mode.ALL, s.mode));
        filters.select(s.filter - 1);
        filters.setChecked(3, s.dataMode);
        if (s.filterWidth > 0) {
            width.setValue(FilterWidth.index(s.mode, s.filterWidth));
        }
        pbtInner.setValue(s.level(Level.PBT_INNER));
        pbtOuter.setValue(s.level(Level.PBT_OUTER));
    }
}
