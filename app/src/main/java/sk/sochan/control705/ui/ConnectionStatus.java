package sk.sochan.control705.ui;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import sk.sochan.control705.R;
import sk.sochan.control705.radio.MeterScale;
import sk.sochan.control705.rig.RigState;
import sk.sochan.control705.service.RadioService;

/**
 * The connection's state on the main screen: the dot and subtitle in the
 * top bar, and the card over the scope that says what's going on and
 * offers the next step (connect, cancel, switch the radio on).
 */
final class ConnectionStatus {

    /** What the card's button does now. */
    static final int ACTION_CONNECT = 0;
    static final int ACTION_CANCEL = 1;
    static final int ACTION_POWER_ON = 2;

    private final Activity activity;
    private final View dot;
    private final TextView subtitle;
    private final View card;
    private final TextView message;
    private final Button button;

    private int linkState = RadioService.DISCONNECTED;
    private String linkMessage = "";
    private boolean linkError;
    private boolean switchingOn;
    private int action = ACTION_CONNECT;

    ConnectionStatus(Activity activity) {
        this.activity = activity;
        dot = activity.findViewById(R.id.status_dot);
        subtitle = activity.findViewById(R.id.subtitle);
        card = activity.findViewById(R.id.connect_card);
        message = activity.findViewById(R.id.connect_message);
        button = activity.findViewById(R.id.btn_connect);
    }

    void setOnAction(final View.OnClickListener listener) {
        button.setOnClickListener(listener);
    }

    int action() {
        return action;
    }

    void setLink(int state, String message, boolean error) {
        linkState = state;
        linkMessage = message;
        linkError = error;
    }

    /** The user asked to switch the radio on; the button waits until it is. */
    void setSwitchingOn() {
        switchingOn = true;
    }

    void show(RigState s, boolean configured) {
        int powered = s != null ? s.poweredOn : RigState.UNKNOWN;
        if (powered == RigState.YES) {
            switchingOn = false;
        }
        showDot(powered);
        showSubtitle(s, powered);
        showCard(powered, configured);
    }

    private void showDot(int powered) {
        int color;
        if (linkState == RadioService.CONNECTED && powered == RigState.YES) {
            color = R.color.rx_green;
        } else if (linkState != RadioService.DISCONNECTED) {
            color = R.color.amber;
        } else {
            color = linkError ? R.color.tx_red : R.color.text_silk;
        }
        dot.setBackgroundTintList(ColorStateList.valueOf(activity.getColor(color)));
    }

    private void showSubtitle(RigState s, int powered) {
        String text = linkMessage;
        if (linkState == RadioService.CONNECTED && powered == RigState.YES && s.vd > 0) {
            double volts = MeterScale.volts(s.vd);
            text = activity.getString(volts < MeterScale.BATTERY_MAX_VOLTS
                    ? R.string.supply_battery : R.string.supply_external, volts);
            if (s.position != null) {
                text += " · " + s.position.locator(); // from the radio's GPS
            }
        }
        subtitle.setText(text);
        subtitle.setTextColor(activity.getColor(linkError ? R.color.fault : R.color.text_label));
    }

    private void showCard(int powered, boolean configured) {
        String text = null;
        int label = R.string.connect;
        boolean enabled = true;
        if (linkState == RadioService.DISCONNECTED) {
            String hint = activity.getString(configured ? R.string.disconnected_hint : R.string.not_configured);
            text = linkError ? linkMessage + "\n\n" + hint : hint;
            action = ACTION_CONNECT;
        } else if (linkState == RadioService.CONNECTING) {
            text = linkMessage;
            label = R.string.cancel;
            action = ACTION_CANCEL;
        } else if (powered == RigState.NO) {
            text = activity.getString(switchingOn ? R.string.switching_on : R.string.radio_is_off);
            label = R.string.power_on;
            enabled = !switchingOn;
            action = ACTION_POWER_ON;
        } else if (powered == RigState.UNKNOWN) {
            text = activity.getString(R.string.waiting_for_radio);
            label = R.string.cancel;
            action = ACTION_CANCEL;
        }
        card.setVisibility(text != null ? View.VISIBLE : View.GONE);
        if (text != null) {
            message.setText(text);
            button.setText(label);
            button.setEnabled(enabled);
        }
    }
}
