package sk.sochan.control705.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import java.util.Locale;

import sk.sochan.control705.R;
import sk.sochan.control705.app.AppSettings;

/**
 * Typing a frequency on a keypad of our own instead of the Android
 * keyboard: where to tune, or a repeater's duplex offset. Returns it in
 * Hz; the caller sets it on the radio.
 */
public class FrequencyActivity extends Activity {

    private static final String EXTRA_NOW = "now";
    private static final String EXTRA_HZ = "hz";
    private static final String EXTRA_OFFSET = "offset";

    private final FrequencyInput input = new FrequencyInput();
    private AppSettings settings;
    private TextView entry;
    private TextView unit;
    private TextView preview;
    private View mhz;
    private View khz;
    private View done;
    private boolean offset;

    /** For startActivityForResult; nowHz is shown for reference. */
    public static Intent intent(Context c, long nowHz) {
        return new Intent(c, FrequencyActivity.class).putExtra(EXTRA_NOW, nowHz);
    }

    /** The same keypad for a duplex offset. */
    public static Intent offsetIntent(Context c, long nowHz) {
        return intent(c, nowHz).putExtra(EXTRA_OFFSET, true);
    }

    /** The typed frequency from the result, 0 if none. */
    public static long result(Intent data) {
        return data != null ? data.getLongExtra(EXTRA_HZ, 0) : 0;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_frequency);
        Ui.edgeToEdge(this, findViewById(R.id.root));
        offset = getIntent().getBooleanExtra(EXTRA_OFFSET, false);
        Ui.topBar(this, offset ? R.string.offset_title : R.string.frequency_title);
        settings = new AppSettings(this);
        input.setKhz(settings.frequencyInKhz());

        entry = findViewById(R.id.entry);
        unit = findViewById(R.id.unit);
        preview = findViewById(R.id.preview);
        mhz = findViewById(R.id.mhz);
        khz = findViewById(R.id.khz);
        done = findViewById(R.id.done);
        long now = getIntent().getLongExtra(EXTRA_NOW, 0);
        ((TextView) findViewById(R.id.now)).setText(now > 0 ? format(now) : "–");

        ViewGroup pad = findViewById(R.id.pad);
        for (int i = 0; i < pad.getChildCount(); i++) {
            final View key = pad.getChildAt(i);
            if (key.getTag() != null) {
                onKey(key, new Runnable() {
                    @Override
                    public void run() {
                        input.digit(Integer.parseInt((String) key.getTag()));
                    }
                });
            }
        }
        onKey(findViewById(R.id.point), new Runnable() {
            @Override
            public void run() {
                input.point();
            }
        });
        onKey(findViewById(R.id.backspace), new Runnable() {
            @Override
            public void run() {
                input.backspace();
            }
        });
        onKey(findViewById(R.id.clear), new Runnable() {
            @Override
            public void run() {
                input.clear();
            }
        });
        onKey(mhz, new Runnable() {
            @Override
            public void run() {
                input.setKhz(false);
            }
        });
        onKey(khz, new Runnable() {
            @Override
            public void run() {
                input.setKhz(true);
            }
        });
        done.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                settings.setFrequencyInKhz(input.khz());
                setResult(RESULT_OK, new Intent().putExtra(EXTRA_HZ, input.hz()));
                finish();
            }
        });
        show();
    }

    /** Every key: a tick under the finger, the change, the display again. */
    private void onKey(View key, final Runnable change) {
        key.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                change.run();
                show();
            }
        });
    }

    /** A frequency as on the radio's display; an offset in MHz, as repeater lists give it. */
    private String format(long hz) {
        return offset ? String.format(Locale.US, "%.3f MHz", hz / 1e6) : Ui.formatFreq(hz);
    }

    private void show() {
        String text = input.text();
        entry.setText(text.isEmpty() ? "0" : text);
        entry.setTextColor(getColor(text.isEmpty() ? R.color.text_silk : R.color.text));
        unit.setText(input.khz() ? R.string.khz : R.string.mhz);
        mhz.setActivated(!input.khz());
        khz.setActivated(input.khz());
        long hz = input.hz();
        preview.setText(hz > 0 ? getString(offset ? R.string.offset_is : R.string.frequency_tunes_to,
                format(hz)) : "");
        done.setEnabled(hz > 0);
        done.setAlpha(hz > 0 ? 1f : 0.4f);
    }
}
