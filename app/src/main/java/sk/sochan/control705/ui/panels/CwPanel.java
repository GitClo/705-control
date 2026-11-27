package sk.sochan.control705.ui.panels;

import android.content.Context;
import android.graphics.Typeface;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;

import sk.sochan.control705.R;
import sk.sochan.control705.radio.Function;
import sk.sochan.control705.radio.Level;
import sk.sochan.control705.rig.Rig;
import sk.sochan.control705.rig.RigState;
import sk.sochan.control705.ui.Controls;

/** Keyer speed, break-in, and text for the radio's keyer. */
public final class CwPanel extends Panel {

    private final Controls.Slider keySpeed;
    private final Controls.Keys breakIn;

    public CwPanel(Context context, final Host host) {
        super(context, host);
        LinearLayout keyer = Controls.card(view, "Keyer");
        keySpeed = Controls.slider(keyer, "Speed", 255, new Controls.Format() {
            @Override
            public String format(int v) {
                return Math.round(6 + v * 42 / 255f) + " WPM";
            }
        }, levelSetter(Level.KEY_SPEED));
        Controls.label(keyer, "Break-in");
        breakIn = Controls.keys(keyer, 3, new String[]{"OFF", "SEMI", "FULL"}, new Controls.OnChip() {
            @Override
            public void onChip(int i) {
                Rig r = host.rig();
                if (r != null) {
                    r.setFunction(Function.BREAK_IN, i);
                }
            }
        });

        LinearLayout send = Controls.card(view, "Send text");
        final EditText text = new EditText(context, null, 0, R.style.Field);
        text.setHint("CQ CQ DE …");
        text.setTypeface(Typeface.MONOSPACE);
        text.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        send.addView(text);
        LinearLayout buttons = Controls.row(send);
        Button sendButton = Controls.button(buttons, "Send", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Rig r = host.rig();
                if (r != null && text.length() > 0) {
                    r.sendCw(text.getText().toString());
                }
            }
        });
        sendButton.setBackgroundResource(R.drawable.btn_filled);
        sendButton.setTextColor(context.getColor(R.color.on_amber));
        Controls.button(buttons, "Stop", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Rig r = host.rig();
                if (r != null) {
                    r.stopCw();
                }
            }
        });
        Controls.hint(send, "Sent by the radio's keyer; the radio must be in CW.");
    }

    @Override
    public void update(RigState s) {
        keySpeed.setValue(s.level(Level.KEY_SPEED));
        breakIn.select(s.function(Function.BREAK_IN));
    }
}
