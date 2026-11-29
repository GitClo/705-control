package sk.sochan.control705.ui.panels;

import android.content.Context;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.LinkedList;
import java.util.Locale;
import java.util.TimeZone;

import sk.sochan.control705.R;
import sk.sochan.control705.logbook.Qso;
import sk.sochan.control705.radio.Level;
import sk.sochan.control705.radio.MeterScale;
import sk.sochan.control705.radio.Mode;
import sk.sochan.control705.rig.Rig;
import sk.sochan.control705.rig.RigState;
import sk.sochan.control705.ui.Controls;
import sk.sochan.control705.ui.Ui;

/**
 * Logs a QSO to Wavelog: the operator types the callsign and reports,
 * frequency, mode and power come from the radio. The QSO starts when the
 * callsign is first typed, as in most loggers.
 */
public final class LogPanel extends Panel {

    /** Logging goes through the service, which owns the Wavelog link. */
    public interface LogHost extends Host {
        void logQso(Qso qso);
    }

    private static final int RECENT = 8;

    private final TextView radio;
    private final TextView place;
    private final EditText call;
    private final EditText rstSent;
    private final EditText rstReceived;
    private final EditText name;
    private final EditText comment;
    private final Button logButton;
    private final TextView result;
    private final TextView recent;
    /** Newest first. */
    private final LinkedList<String> logged = new LinkedList<>();
    private long startedAt;
    private boolean ready;
    private String stationGrid = "";
    private int mode = -1;

    public LogPanel(Context context, final LogHost host) {
        super(context, host);
        LinearLayout card = Controls.card(view, "Log QSO");
        radio = new TextView(context);
        radio.setTextAppearance(R.style.Readout);
        radio.setTextColor(context.getColor(R.color.text_label));
        radio.setPadding(0, 0, 0, Ui.dpi(context, 4));
        card.addView(radio);
        place = Controls.hint(card, "");
        place.setTextColor(context.getColor(R.color.amber));
        place.setVisibility(View.GONE);

        call = Controls.field(card, "Callsign", InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        call.setTypeface(Typeface.MONOSPACE);
        call.setTextSize(20);
        call.addTextChangedListener(new AfterEdit() {
            @Override
            public void afterTextChanged(Editable s) {
                if (s.length() == 0) {
                    startedAt = 0;
                } else if (startedAt == 0) {
                    startedAt = System.currentTimeMillis();
                }
            }
        });
        LinearLayout reports = Controls.row(card);
        rstSent = Controls.field(reports, "", InputType.TYPE_CLASS_NUMBER);
        rstReceived = Controls.field(reports, "", InputType.TYPE_CLASS_NUMBER);
        InputFilter[] rstLength = {new InputFilter.LengthFilter(3)};
        rstSent.setFilters(rstLength);
        rstReceived.setFilters(rstLength);
        AfterEdit reportEdited = new AfterEdit() {
            @Override
            public void afterTextChanged(Editable s) {
                checkReports();
            }
        };
        rstSent.addTextChangedListener(reportEdited);
        rstReceived.addTextChangedListener(reportEdited);
        name = Controls.field(card, "Name (optional)", InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        comment = Controls.field(card, "Comment (optional)", InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);

        logButton = Controls.button(card, "Log to Wavelog", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                log(host);
            }
        });
        logButton.setBackgroundResource(R.drawable.btn_filled);
        logButton.setTextColor(context.getColor(R.color.on_amber));
        result = Controls.hint(card, "");

        LinearLayout session = Controls.card(view, "This session");
        recent = new TextView(context);
        recent.setTextAppearance(R.style.Readout);
        recent.setTextColor(context.getColor(R.color.text_label));
        recent.setLineSpacing(0, 1.3f);
        recent.setText("Nothing logged yet.");
        session.addView(recent);
        showReports();
    }

    /** Whether Wavelog is set up for logging (address, key, station location). */
    public void setReady(boolean ready) {
        this.ready = ready;
        logButton.setEnabled(ready);
        logButton.setAlpha(ready ? 1f : 0.4f);
        if (!ready) {
            result.setText("Set up Wavelog in Settings (address, key, station location) to log QSOs.");
        } else if (result.getText().toString().startsWith("Set up")) {
            result.setText("");
        }
    }

    /** The locator of the Wavelog station location QSOs go to. */
    public void setStationGrid(String grid) {
        stationGrid = grid.trim();
    }

    /**
     * Where the radio's GPS says we are. Wavelog files a QSO under the
     * station location's locator (it refuses another MY_GRIDSQUARE), so a
     * different place is pointed out, e.g. when portable.
     */
    private void showPlace(RigState s) {
        String here = s.position != null ? s.position.locator() : "";
        int compare = Math.min(stationGrid.length(), here.length());
        boolean elsewhere = compare >= 4
                && !here.substring(0, compare).equalsIgnoreCase(stationGrid.substring(0, compare));
        place.setVisibility(elsewhere ? View.VISIBLE : View.GONE);
        if (elsewhere) {
            place.setText("The radio's GPS says " + here + ", the station location is " + stationGrid
                    + ". QSOs are logged under the station location: choose another in Settings if you moved.");
        }
    }

    private void log(LogHost host) {
        Rig r = host.rig();
        String callsign = call.getText().toString().trim();
        if (!ready) {
            return;
        }
        if (callsign.isEmpty()) {
            result.setText("Type the callsign first.");
            return;
        }
        if (r == null || r.snapshot().frequency <= 0) {
            result.setText("Connect to the radio first: the QSO takes its frequency and mode.");
            return;
        }
        RigState s = r.snapshot();
        String sent = rstSent.getText().toString();
        String received = rstReceived.getText().toString();
        if (!checkReports()) {
            result.setText(Qso.reportHasTone(s.mode)
                    ? "A report is RST: readability 1-5, strength 1-9, tone 1-9, e.g. 579."
                    : "A report is RS: readability 1-5, strength 1-9, e.g. 57.");
            return;
        }
        long time = startedAt > 0 ? startedAt : System.currentTimeMillis();
        Qso qso = new Qso(callsign, time, s.frequency, s.mode, sent, received, name.getText().toString(),
                comment.getText().toString(),
                MeterScale.logWatts(s.level(Level.RF_POWER), s.vd));
        logButton.setEnabled(false);
        result.setText("Logging " + qso.call + "…");
        host.logQso(qso);
    }

    /** Wavelog's answer; error is null when it took the QSO. */
    public void showLogged(Qso qso, String error) {
        logButton.setEnabled(ready);
        if (error != null) {
            result.setText("Not logged: " + error);
            return;
        }
        result.setText("Logged " + qso.call + ".");
        logged.addFirst(utcTime(qso.utcMillis) + "  " + qso.call + "  " + Ui.formatFreq(qso.hz) + "  "
                + Mode.name(qso.mode));
        if (logged.size() > RECENT) {
            logged.removeLast();
        }
        recent.setText(TextUtils.join("\n", logged));
        // Ready for the next one
        call.setText("");
        rstSent.setText("");
        rstReceived.setText("");
        name.setText("");
        comment.setText("");
    }

    /** Empty report fields mean the usual report of the mode, shown as the hint. */
    private void showReports() {
        String usual = Qso.usualReport(mode);
        rstSent.setHint("Sent " + usual);
        rstReceived.setHint("Received " + usual);
        checkReports();
    }

    /** A wrong report turns its field red while typing (activated = wrong, see bg_field). */
    private boolean checkReports() {
        boolean sentOk = Qso.validReport(rstSent.getText().toString(), mode);
        boolean receivedOk = Qso.validReport(rstReceived.getText().toString(), mode);
        rstSent.setActivated(!sentOk);
        rstReceived.setActivated(!receivedOk);
        return sentOk && receivedOk;
    }

    private static String utcTime(long millis) {
        SimpleDateFormat f = new SimpleDateFormat("HH:mm", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        return f.format(new Date(millis)) + "z";
    }

    @Override
    public void update(RigState s) {
        if (s.frequency > 0 && s.mode >= 0) {
            radio.setText(Ui.formatFreq(s.frequency) + " · " + Mode.name(s.mode)
                    + (s.position != null ? " · " + s.position.locator() : ""));
        }
        showPlace(s);
        if (s.mode != mode) {
            mode = s.mode;
            showReports();
        }
    }

    /** A TextWatcher for when only the result of an edit matters. */
    private abstract static class AfterEdit implements TextWatcher {
        @Override
        public void beforeTextChanged(CharSequence s, int start, int count, int after) {
        }

        @Override
        public void onTextChanged(CharSequence s, int start, int before, int count) {
        }
    }
}
