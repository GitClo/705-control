package sk.sochan.control705.ui.panels;

import android.content.Context;
import android.text.InputType;
import android.widget.EditText;
import android.widget.TextView;

import sk.sochan.control705.R;
import sk.sochan.control705.radio.Function;
import sk.sochan.control705.radio.Level;
import sk.sochan.control705.rig.Rig;
import sk.sochan.control705.rig.RigState;
import sk.sochan.control705.ui.Controls;
import sk.sochan.control705.ui.Ui;

/** Keyer speed, break-in, and text for the radio's keyer. */
public final class CwPanel extends Panel {

    private final Controls.Slider keySpeed;
    private final Controls.ChipGroup breakIn;

    public CwPanel(Context context, final Host host) {
        super(context, host);
        Controls.title(view, "Keying");
        keySpeed = Controls.slider(view, "Speed", 255, new Controls.Format() {
            @Override
            public String format(int v) {
                return Math.round(6 + v * 42 / 255f) + " WPM";
            }
        }, levelSetter(Level.KEY_SPEED));
        breakIn = Controls.chips(view, 3, new String[]{"BK-IN OFF", "SEMI", "FULL"}, new Controls.OnChip() {
            @Override
            public void onChip(int i) {
                Rig r = host.rig();
                if (r != null) {
                    r.setFunction(Function.BREAK_IN, i);
                }
            }
        });

        Controls.title(view, "Send text");
        final EditText text = new EditText(context);
        text.setSingleLine(true);
        text.setHint("CQ CQ DE …");
        text.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        text.setTextColor(context.getColor(R.color.md_on_surface));
        text.setHintTextColor(context.getColor(R.color.md_outline));
        text.setBackgroundResource(R.drawable.bg_field);
        view.addView(text);
        Controls.chips(view, 2, new String[]{"Send", "Stop"}, new Controls.OnChip() {
            @Override
            public void onChip(int i) {
                Rig r = host.rig();
                if (r == null) {
                    return;
                }
                if (i == 0 && text.length() > 0) {
                    r.sendCw(text.getText().toString());
                } else if (i == 1) {
                    r.stopCw();
                }
            }
        });
        TextView hint = new TextView(context);
        hint.setTextAppearance(R.style.BodyMedium);
        hint.setTextSize(12);
        hint.setText("The radio must be in CW mode. The text is sent by its built-in keyer.");
        hint.setPadding(0, Ui.dpi(context, 8), 0, 0);
        view.addView(hint);
    }

    @Override
    public void update(RigState s) {
        keySpeed.setValue(s.level(Level.KEY_SPEED));
        breakIn.select(s.function(Function.BREAK_IN));
    }
}
