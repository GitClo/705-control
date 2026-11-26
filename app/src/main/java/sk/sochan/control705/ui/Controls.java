package sk.sochan.control705.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import sk.sochan.control705.R;

/**
 * Builds the M3-styled controls of the bottom panels in code: section
 * titles, chip grids and labelled sliders.
 */
public final class Controls {

    private Controls() {
    }

    public interface OnChip {
        void onChip(int index);
    }

    public interface OnValue {
        void onValue(int value);
    }

    public interface Format {
        String format(int value);
    }

    /** A vertical panel to add controls to. */
    public static LinearLayout panel(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dpi(c, 16);
        l.setPadding(p, 0, p, Ui.dpi(c, 12));
        return l;
    }

    public static TextView title(ViewGroup parent, String text) {
        Context c = parent.getContext();
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextAppearance(R.style.TitleSmall);
        t.setPadding(0, Ui.dpi(c, 14), 0, Ui.dpi(c, 6));
        parent.addView(t);
        return t;
    }

    /** Small explaining text under a group of controls. */
    public static TextView hint(ViewGroup parent, String text) {
        Context c = parent.getContext();
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextSize(12);
        t.setTextColor(c.getColor(R.color.md_outline));
        t.setPadding(0, Ui.dpi(c, 8), 0, 0);
        parent.addView(t);
        return t;
    }

    public static TextView chip(Context c, String text) {
        TextView t = new TextView(c);
        t.setText(text);
        t.setGravity(Gravity.CENTER);
        t.setTextAppearance(R.style.LabelLarge);
        t.setTextColor(c.getColorStateList(R.color.chip_text));
        t.setBackgroundResource(R.drawable.chip);
        t.setMinHeight(Ui.dpi(c, 36));
        t.setPadding(Ui.dpi(c, 8), 0, Ui.dpi(c, 8), 0);
        t.setSingleLine(true);
        t.setClickable(true);
        return t;
    }

    /** Chips in a grid. Single choice unless the caller manages activation itself. */
    public static class ChipGroup {
        public final TextView[] chips;

        ChipGroup(TextView[] chips) {
            this.chips = chips;
        }

        /** Highlight one chip, -1 for none. */
        public void select(int index) {
            for (int i = 0; i < chips.length; i++) {
                chips[i].setActivated(i == index);
            }
        }

        public void setChecked(int index, boolean on) {
            chips[index].setActivated(on);
        }
    }

    public static ChipGroup chips(ViewGroup parent, int columns, String[] labels, final OnChip listener) {
        Context c = parent.getContext();
        GridLayout grid = new GridLayout(c);
        grid.setColumnCount(columns);
        int gap = Ui.dpi(c, 4);
        TextView[] views = new TextView[labels.length];
        for (int i = 0; i < labels.length; i++) {
            TextView t = chip(c, labels[i]);
            final int index = i;
            t.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    listener.onChip(index);
                }
            });
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams(
                    GridLayout.spec(i / columns), GridLayout.spec(i % columns, 1f));
            lp.width = 0;
            lp.setMargins(gap, gap, gap, gap);
            grid.addView(t, lp);
            views[i] = t;
        }
        parent.addView(grid, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        return new ChipGroup(views);
    }

    /** Labelled slider that ignores updates from the radio while the user holds it. */
    public static class Slider {
        public final SeekBar bar;
        final TextView value;
        final Format format;
        boolean touching;

        Slider(SeekBar bar, TextView value, Format format) {
            this.bar = bar;
            this.value = value;
            this.format = format;
        }

        public void setValue(int v) {
            if (touching || v < 0) {
                return;
            }
            bar.setProgress(v);
            value.setText(format.format(v));
        }
    }

    public static Slider slider(ViewGroup parent, String label, int max, Format format, final OnValue listener) {
        Context c = parent.getContext();
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Ui.dpi(c, 44));

        TextView name = new TextView(c);
        name.setText(label);
        name.setTextAppearance(R.style.BodyMedium);
        row.addView(name, new LinearLayout.LayoutParams(Ui.dpi(c, 88), ViewGroup.LayoutParams.WRAP_CONTENT));

        SeekBar bar = new SeekBar(c);
        bar.setMax(max);
        ColorStateList primary = ColorStateList.valueOf(c.getColor(R.color.md_primary));
        bar.setProgressTintList(primary);
        bar.setThumbTintList(primary);
        bar.setProgressBackgroundTintList(ColorStateList.valueOf(c.getColor(R.color.md_secondary_container)));
        row.addView(bar, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView value = new TextView(c);
        value.setTextAppearance(R.style.BodyMedium);
        value.setGravity(Gravity.END);
        value.setText("–");
        row.addView(value, new LinearLayout.LayoutParams(Ui.dpi(c, 76), ViewGroup.LayoutParams.WRAP_CONTENT));

        final Slider s = new Slider(bar, value, format);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    s.value.setText(s.format.format(progress));
                    listener.onValue(progress);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                s.touching = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                s.touching = false;
            }
        });
        // Keep the panel's scroll view from stealing horizontal drags
        bar.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                v.getParent().requestDisallowInterceptTouchEvent(true);
                return false;
            }
        });
        parent.addView(row);
        return s;
    }

    /** 0..255 as percent */
    public static final Format PERCENT = new Format() {
        @Override
        public String format(int v) {
            return Math.round(v * 100 / 255f) + " %";
        }
    };
}
