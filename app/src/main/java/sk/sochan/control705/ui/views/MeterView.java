package sk.sochan.control705.ui.views;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import java.util.Locale;

import sk.sochan.control705.R;
import sk.sochan.control705.ui.Ui;
import sk.sochan.control705.radio.MeterScale;

/** S-meter in receive, power / SWR / ALC in transmit. */
public class MeterView extends View {

    // Raw positions of the scale labels (from the IC-705 calibration)
    private static final int[] S_TICKS = {10, 30, 60, 90, 120, 158, 196, 233};
    private static final String[] S_LABELS = {"1", "3", "5", "7", "9", "+20", "+40", "+60"};
    private static final int[] PO_TICKS = {21, 43, 95, 143, 213};
    private static final String[] PO_LABELS = {"0.5", "1", "2.5", "5", "10 W"};

    private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint valueText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private boolean tx;
    private int sMeter;
    private int power;
    private int swr;
    private int alc;
    private boolean overflow;
    private float peak;

    public MeterView(Context context, AttributeSet attrs) {
        super(context, attrs);
        track.setColor(context.getColor(R.color.md_surface_container_high));
        text.setColor(context.getColor(R.color.md_on_surface_variant));
        text.setTextSize(Ui.sp(context, 11));
        valueText.setColor(context.getColor(R.color.md_on_surface));
        valueText.setTextSize(Ui.sp(context, 14));
        valueText.setTextAlign(Paint.Align.RIGHT);
        valueText.setFontFeatureSettings("tnum");
    }

    public void setReceive(int sMeterRaw, boolean ovf) {
        tx = false;
        sMeter = sMeterRaw;
        overflow = ovf;
        invalidate();
    }

    public void setTransmit(int powerRaw, int swrRaw, int alcRaw) {
        tx = true;
        power = powerRaw;
        swr = swrRaw;
        alc = alcRaw;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float pad = Ui.dp(getContext(), 16);
        float valueW = Ui.dp(getContext(), 96);
        float left = pad;
        float right = getWidth() - pad - valueW;
        float barH = Ui.dp(getContext(), 8);
        float barTop = getHeight() * 0.62f - barH / 2;
        float max = tx ? 255 : 241;
        int raw = tx ? power : sMeter;

        // Bar with a slowly falling peak marker
        float frac = Math.min(1f, raw / max);
        peak = Math.max(frac, peak - 0.01f);
        rect.set(left, barTop, right, barTop + barH);
        c.drawRoundRect(rect, barH / 2, barH / 2, track);
        int color;
        if (tx) {
            color = getContext().getColor(R.color.tx_red);
        } else if (raw > 120) {
            color = getContext().getColor(R.color.md_tertiary);
        } else {
            color = getContext().getColor(R.color.md_primary);
        }
        bar.setColor(color);
        rect.set(left, barTop, left + (right - left) * frac, barTop + barH);
        c.drawRoundRect(rect, barH / 2, barH / 2, bar);
        float px = left + (right - left) * peak;
        c.drawRect(px - 2, barTop - 2, px + 1, barTop + barH + 2, bar);
        if (peak > frac) {
            postInvalidateDelayed(50);
        }

        // Scale
        int[] ticks = tx ? PO_TICKS : S_TICKS;
        String[] labels = tx ? PO_LABELS : S_LABELS;
        float labelY = barTop - Ui.dp(getContext(), 6);
        for (int i = 0; i < ticks.length; i++) {
            float x = left + (right - left) * ticks[i] / max;
            float w = text.measureText(labels[i]);
            c.drawText(labels[i], x - w / 2, labelY, text);
        }

        // Value on the right
        String v = tx ? String.format(Locale.US, "%.1f W", MeterScale.watts(power)) : MeterScale.sText(sMeter);
        float vy = getHeight() * 0.62f - (valueText.descent() + valueText.ascent()) / 2;
        c.drawText(v, getWidth() - pad, vy, valueText);
        String small = tx ? String.format(Locale.US, "SWR %.1f  ALC %.1f", MeterScale.swr(swr), MeterScale.alc(alc))
                : overflow ? "OVF" : "";
        c.drawText(small, getWidth() - pad - text.measureText(small), labelY, text);
    }
}
