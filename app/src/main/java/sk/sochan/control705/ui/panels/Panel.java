package sk.sochan.control705.ui.panels;

import android.content.Context;
import android.widget.LinearLayout;

import sk.sochan.control705.radio.Function;
import sk.sochan.control705.radio.Level;
import sk.sochan.control705.rig.Rig;
import sk.sochan.control705.rig.RigState;
import sk.sochan.control705.ui.Controls;

/** One tab of controls below the scope. */
public abstract class Panel {

    /** What a panel needs from the main screen. */
    public interface Host {
        /** Null while not connected. */
        Rig rig();
    }

    protected final Context context;
    protected final Host host;
    protected final LinearLayout view;

    protected Panel(Context context, Host host) {
        this.context = context;
        this.host = host;
        this.view = Controls.panel(context);
    }

    public LinearLayout view() {
        return view;
    }

    /** Shows the radio's current settings. */
    public abstract void update(RigState s);

    protected Controls.OnValue levelSetter(final Level level) {
        return new Controls.OnValue() {
            @Override
            public void onValue(int value) {
                Rig r = host.rig();
                if (r != null) {
                    r.setLevel(level, value);
                }
            }
        };
    }

    protected void toggle(Function function) {
        Rig r = host.rig();
        if (r != null) {
            r.toggle(function);
        }
    }

    protected static int indexOf(int[] values, int value) {
        for (int i = 0; i < values.length; i++) {
            if (values[i] == value) {
                return i;
            }
        }
        return -1;
    }
}
