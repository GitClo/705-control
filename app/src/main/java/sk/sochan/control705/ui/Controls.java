package sk.sochan.control705.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import sk.sochan.control705.R;

/**
 * Builds the controls of the tabs in code (see docs/DESIGN.md). Three kinds
 * that must never look alike:
 * - keys: pick one of several (mode, band, AGC); the selected one is amber;
 * - switches: on/off functions (NB, VOX, split) with an indicator lamp;
 * - buttons: actions (A = B, start scan, send).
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

    public interface OnToggle {
        void onToggle(boolean on);
    }

    public interface Format {
        String format(int value);
    }

    private static final int KEY_HEIGHT = 44;
    private static final int GAP = 6;

    /** The scrolling content of a tab; cards go in here. */
    public static LinearLayout panel(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dpi(c, 12);
        l.setPadding(p, Ui.dpi(c, 4), p, p);
        return l;
    }

    /** A group of controls under a front-panel style label. */
    public static LinearLayout card(ViewGroup parent, String label) {
        Context c = parent.getContext();
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_card);
        int p = Ui.dpi(c, 16);
        card.setPadding(p, Ui.dpi(c, 12), p, p);
        TextView t = new TextView(c);
        t.setText(label);
        t.setTextAppearance(R.style.SectionLabel);
        t.setPadding(0, 0, 0, Ui.dpi(c, 6));
        card.addView(t);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dpi(c, 8);
        parent.addView(card, lp);
        return card;
    }

    /** Controls side by side; keys and switches added to it share the width by their count. */
    public static LinearLayout row(ViewGroup parent) {
        Context c = parent.getContext();
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        // The controls keep half a gap on each side; line the outer ones up with the card's padding
        int gap = Ui.dpi(c, GAP) / 2;
        lp.setMargins(-gap, 0, -gap, 0);
        parent.addView(row, lp);
        return row;
    }

    /** A small label inside a card, above a group of keys. */
    public static TextView label(ViewGroup parent, String text) {
        Context c = parent.getContext();
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextAppearance(R.style.SectionLabel);
        t.setPadding(0, Ui.dpi(c, 12), 0, Ui.dpi(c, 2));
        parent.addView(t);
        return t;
    }

    /** Small explaining text under a group of controls. */
    public static TextView hint(ViewGroup parent, String text) {
        Context c = parent.getContext();
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextSize(12);
        t.setTextColor(c.getColor(R.color.text_silk));
        t.setPadding(0, Ui.dpi(c, 8), 0, 0);
        parent.addView(t);
        return t;
    }

    /** A row of keys or switches; activation is set by the panel from the radio's state. */
    public static class Keys {
        public final TextView[] keys;

        Keys(TextView[] keys) {
            this.keys = keys;
        }

        /** Highlight one key, -1 for none. */
        public void select(int index) {
            for (int i = 0; i < keys.length; i++) {
                keys[i].setActivated(i == index);
            }
        }

        public void setChecked(int index, boolean on) {
            keys[index].setActivated(on);
        }
    }

    /** Keys to pick one of. */
    public static Keys keys(ViewGroup parent, int columns, String[] labels, OnChip listener) {
        Context c = parent.getContext();
        TextView[] views = new TextView[labels.length];
        for (int i = 0; i < labels.length; i++) {
            TextView t = baseKey(c, labels[i], R.drawable.key);
            t.setGravity(Gravity.CENTER);
            t.setTextColor(c.getColorStateList(R.color.key_text));
            views[i] = t;
        }
        grid(parent, columns, views, listener);
        return new Keys(views);
    }

    /** On/off keys with an indicator lamp. */
    public static Keys switches(ViewGroup parent, int columns, String[] labels, OnChip listener) {
        Context c = parent.getContext();
        TextView[] views = new TextView[labels.length];
        for (int i = 0; i < labels.length; i++) {
            TextView t = baseKey(c, labels[i], R.drawable.key_function);
            // Lamp and label together on the left, like a lit key on a front panel
            t.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            t.setPaddingRelative(Ui.dpi(c, 14), 0, Ui.dpi(c, 4), 0);
            t.setTextColor(c.getColorStateList(R.color.function_text));
            Drawable lamp = c.getDrawable(R.drawable.lamp);
            t.setCompoundDrawablesRelativeWithIntrinsicBounds(lamp, null, null, null);
            t.setCompoundDrawablePadding(Ui.dpi(c, 8));
            views[i] = t;
        }
        grid(parent, columns, views, listener);
        return new Keys(views);
    }

    private static TextView baseKey(Context c, String text, int background) {
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextAppearance(R.style.LabelLarge);
        t.setBackgroundResource(background);
        // Single line first: it sets the height in lines and would undo the minimum
        t.setSingleLine(true);
        t.setMinHeight(Ui.dpi(c, KEY_HEIGHT));
        t.setPadding(Ui.dpi(c, 4), 0, Ui.dpi(c, 4), 0);
        t.setClickable(true);
        return t;
    }

    private static void grid(ViewGroup parent, int columns, TextView[] views, final OnChip listener) {
        Context c = parent.getContext();
        GridLayout grid = new GridLayout(c);
        grid.setColumnCount(columns);
        int gap = Ui.dpi(c, GAP) / 2;
        for (int i = 0; i < views.length; i++) {
            final int index = i;
            views[i].setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    listener.onChip(index);
                }
            });
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams(
                    GridLayout.spec(i / columns), GridLayout.spec(i % columns, 1f));
            lp.width = 0;
            lp.setMargins(gap, gap, gap, gap);
            grid.addView(views[i], lp);
        }
        boolean inRow = isRow(parent);
        // In a row, weigh by columns so every key of the row gets the same width
        LinearLayout.LayoutParams lp = inRow
                ? new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, columns)
                : new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        if (!inRow) {
            // Line the outer keys up with the card's padding
            lp.setMargins(-gap, 0, -gap, 0);
        }
        parent.addView(grid, lp);
    }

    /** A text field with its hint inside; in a row it takes an equal share of the width. */
    public static EditText field(ViewGroup parent, String hint, int inputType) {
        Context c = parent.getContext();
        EditText t = new EditText(c, null, 0, R.style.Field);
        t.setHint(hint);
        t.setInputType(inputType);
        t.setSingleLine(true);
        int gap = Ui.dpi(c, GAP) / 2;
        boolean inRow = isRow(parent);
        LinearLayout.LayoutParams lp = inRow
                ? new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                : new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(inRow ? gap : 0, gap, inRow ? gap : 0, gap);
        parent.addView(t, lp);
        return t;
    }

    /** An action button; in a row it takes an equal share of the width. */
    public static Button button(ViewGroup parent, String text, View.OnClickListener listener) {
        Context c = parent.getContext();
        Button b = new Button(c, null, 0, R.style.TonalButton);
        b.setText(text);
        b.setGravity(Gravity.CENTER);
        b.setPadding(Ui.dpi(c, 4), 0, Ui.dpi(c, 4), 0);
        b.setTextColor(c.getColor(R.color.text));
        b.setSingleLine(true);
        b.setOnClickListener(listener);
        int gap = Ui.dpi(c, GAP) / 2;
        boolean inRow = isRow(parent);
        LinearLayout.LayoutParams lp = inRow
                ? new LinearLayout.LayoutParams(0, Ui.dpi(c, KEY_HEIGHT), 1f)
                : new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dpi(c, KEY_HEIGHT));
        lp.setMargins(inRow ? gap : 0, gap, inRow ? gap : 0, gap);
        parent.addView(b, lp);
        return b;
    }

    /**
     * An action that runs until stopped (scan, recording): an amber start
     * button while idle, a red-edged stop button while running.
     */
    public static void showRunning(Button b, boolean running, String start, String stop) {
        Context c = b.getContext();
        b.setText(running ? stop : start);
        b.setBackgroundResource(running ? R.drawable.btn_stop : R.drawable.btn_filled);
        b.setTextColor(c.getColor(running ? R.color.tx_red : R.color.on_amber));
    }

    /** An on/off setting that needs a sentence: title and hint on the left, a switch on the right. */
    public static Switch switchRow(ViewGroup parent, String title, String hint, final OnToggle listener) {
        Context c = parent.getContext();
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Ui.dpi(c, 56));

        LinearLayout text = new LinearLayout(c);
        text.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(c);
        t.setText(title);
        t.setTextSize(15);
        t.setTextColor(c.getColor(R.color.text));
        text.addView(t);
        TextView h = new TextView(c);
        h.setText(hint);
        h.setTextSize(12);
        h.setTextColor(c.getColor(R.color.text_label));
        text.addView(h);
        row.addView(text, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final Switch s = new Switch(c);
        s.setThumbResource(R.drawable.switch_thumb);
        s.setTrackResource(R.drawable.switch_track);
        int[][] states = {{android.R.attr.state_checked}, {}};
        s.setThumbTintList(new ColorStateList(states,
                new int[]{c.getColor(R.color.on_amber), c.getColor(R.color.text_label)}));
        s.setTrackTintList(new ColorStateList(states,
                new int[]{c.getColor(R.color.amber), c.getColor(R.color.text_silk)}));
        s.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton b, boolean on) {
                if (b.isPressed()) {
                    listener.onToggle(on);
                }
            }
        });
        row.addView(s);
        // The whole row is the target, not just the small switch
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                s.setChecked(!s.isChecked());
                listener.onToggle(s.isChecked());
            }
        });
        parent.addView(row);
        return s;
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

        /** Greyed out where the radio has no such setting (e.g. PBT in FM). */
        public void setEnabled(boolean enabled) {
            bar.setEnabled(enabled);
            ((View) bar.getParent()).setAlpha(enabled ? 1f : 0.4f);
        }
    }

    public static Slider slider(ViewGroup parent, String label, int max, Format format, final OnValue listener) {
        Context c = parent.getContext();
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Ui.dpi(c, 48));

        TextView name = new TextView(c);
        name.setText(label);
        name.setTextAppearance(R.style.ControlLabel);
        name.setSingleLine(true);
        row.addView(name, new LinearLayout.LayoutParams(Ui.dpi(c, 92), ViewGroup.LayoutParams.WRAP_CONTENT));

        SeekBar bar = new SeekBar(c);
        bar.setMax(max);
        bar.setMinHeight(Ui.dpi(c, 4));
        bar.setMaxHeight(Ui.dpi(c, 4));
        ColorStateList amber = ColorStateList.valueOf(c.getColor(R.color.amber));
        bar.setProgressTintList(amber);
        bar.setThumbTintList(amber);
        bar.setProgressBackgroundTintList(ColorStateList.valueOf(c.getColor(R.color.text_silk)));
        row.addView(bar, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView value = new TextView(c);
        value.setTextAppearance(R.style.Readout);
        value.setTextSize(15);
        value.setGravity(Gravity.END);
        value.setSingleLine(true);
        value.setText("–");
        // Grows for long values ("100% · 10.0W") instead of cutting them off
        value.setMinWidth(Ui.dpi(c, 84));
        value.setPaddingRelative(Ui.dpi(c, 8), 0, 0, 0);
        row.addView(value, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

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

    /** Added to a row (Controls.row), controls share its width. */
    private static boolean isRow(ViewGroup parent) {
        return parent instanceof LinearLayout && ((LinearLayout) parent).getOrientation() == LinearLayout.HORIZONTAL;
    }

    /** 0..255 as percent */
    public static final Format PERCENT = new Format() {
        @Override
        public String format(int v) {
            return Math.round(v * 100 / 255f) + " %";
        }
    };
}
