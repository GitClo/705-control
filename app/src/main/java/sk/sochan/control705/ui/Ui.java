package sk.sochan.control705.ui;

import android.app.Activity;
import android.content.Context;
import android.graphics.Insets;
import android.os.Build;
import android.util.TypedValue;
import android.view.View;
import android.view.WindowInsets;
import android.widget.TextView;

import java.util.Locale;

import sk.sochan.control705.R;

/** Small helpers shared by the custom views. */
public final class Ui {

    private Ui() {
    }

    /**
     * Draw behind the system bars (enforced from Android 15 on) and pad the
     * root view by the bars, the display cutout and the keyboard instead.
     */
    @SuppressWarnings("deprecation")
    public static void edgeToEdge(Activity activity, View root) {
        if (Build.VERSION.SDK_INT >= 30) {
            activity.getWindow().setDecorFitsSystemWindows(false);
        } else {
            root.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
        final int left = root.getPaddingLeft();
        final int top = root.getPaddingTop();
        final int right = root.getPaddingRight();
        final int bottom = root.getPaddingBottom();
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets in) {
                if (Build.VERSION.SDK_INT >= 30) {
                    Insets i = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout()
                            | WindowInsets.Type.ime());
                    v.setPadding(left + i.left, top + i.top, right + i.right, bottom + i.bottom);
                    return WindowInsets.CONSUMED;
                }
                v.setPadding(left + in.getSystemWindowInsetLeft(), top + in.getSystemWindowInsetTop(),
                        right + in.getSystemWindowInsetRight(), bottom + in.getSystemWindowInsetBottom());
                return in.consumeSystemWindowInsets();
            }
        });
        root.requestApplyInsets();
    }

    /** Title and back button of the top bar on the secondary screens. */
    public static void topBar(final Activity activity, int title) {
        ((TextView) activity.findViewById(R.id.bar_title)).setText(title);
        activity.findViewById(R.id.btn_back).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                activity.finish();
            }
        });
    }

    public static float dp(Context c, float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics());
    }

    public static int dpi(Context c, float v) {
        return Math.round(dp(c, v));
    }

    public static float sp(Context c, float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, c.getResources().getDisplayMetrics());
    }

    /** 14074000 -> "14.074.000" */
    public static String formatFreq(long hz) {
        long mhz = hz / 1000000;
        long khz = hz / 1000 % 1000;
        long h = hz % 1000;
        return String.format(Locale.US, "%d.%03d.%03d", mhz, khz, h);
    }

    /** Short label for scales: 14.07, 145.5 */
    public static String formatMHz(long hz) {
        double mhz = hz / 1e6;
        if (mhz >= 100) {
            return String.format(Locale.US, "%.2f", mhz);
        }
        return String.format(Locale.US, "%.3f", mhz);
    }

    public static String formatStep(int hz) {
        if (hz >= 1000) {
            return (hz % 1000 == 0 ? String.valueOf(hz / 1000) : String.valueOf(hz / 1000.0)) + " kHz";
        }
        return hz + " Hz";
    }
}
