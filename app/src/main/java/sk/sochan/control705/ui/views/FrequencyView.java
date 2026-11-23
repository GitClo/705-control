package sk.sochan.control705.ui.views;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import sk.sochan.control705.R;
import sk.sochan.control705.ui.Ui;

/**
 * Big VFO frequency. Drag a digit up or down to change it, tap to type a
 * frequency.
 */
public class FrequencyView extends View {

    public interface Listener {
        void onFrequencyDrag(long hz);

        void onFrequencyTap();
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float stepPx;
    private long freq;
    private boolean transmitting;
    private Listener listener;

    // Touch state
    private float downX;
    private float downY;
    private boolean dragging;
    private long placeValue;
    private long dragStartFreq;
    private int activeChar = -1;

    public FrequencyView(Context context, AttributeSet attrs) {
        super(context, attrs);
        Typeface tf = Typeface.create("sans-serif-light", Typeface.NORMAL);
        paint.setTypeface(tf);
        paint.setFontFeatureSettings("tnum");
        paint.setColor(context.getColor(R.color.md_on_surface));
        dimPaint.set(paint);
        dimPaint.setColor(context.getColor(R.color.md_outline_variant));
        stepPx = Ui.dp(context, 18);
    }

    public void setListener(Listener l) {
        listener = l;
    }

    public void setFrequency(long hz, boolean tx) {
        if (hz == freq && tx == transmitting) {
            return;
        }
        freq = hz;
        transmitting = tx;
        invalidate();
    }

    private String text() {
        return freq > 0 ? Ui.formatFreq(freq) : "---.---.---";
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        // Fit "470.000.000" into the width
        float size = h * 0.8f;
        paint.setTextSize(size);
        float wanted = paint.measureText("000.000.000");
        if (wanted > w * 0.98f) {
            size *= w * 0.98f / wanted;
        }
        paint.setTextSize(size);
        dimPaint.setTextSize(size);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        String s = text();
        float width = paint.measureText(s);
        float x = getWidth() - width;
        float y = getHeight() / 2f - (paint.descent() + paint.ascent()) / 2f;
        paint.setColor(getContext().getColor(transmitting ? R.color.tx_red : R.color.md_on_surface));
        // Leading zeros of the MHz part dimmed would need padding; just draw the text,
        // and underline the digit being dragged.
        canvas.drawText(s, x, y, paint);
        if (activeChar >= 0 && activeChar < s.length()) {
            float cx = x + paint.measureText(s, 0, activeChar);
            float cw = paint.measureText(s, activeChar, activeChar + 1);
            dimPaint.setColor(getContext().getColor(R.color.md_primary));
            canvas.drawRect(cx, getHeight() - Ui.dp(getContext(), 3), cx + cw, getHeight(), dimPaint);
        }
    }

    /** Index of the character under x, or -1. */
    private int charAt(float x) {
        String s = text();
        float start = getWidth() - paint.measureText(s);
        for (int i = 0; i < s.length(); i++) {
            float right = start + paint.measureText(s, 0, i + 1);
            if (x < right) {
                return i;
            }
        }
        return s.length() - 1;
    }

    /** Value of one unit of the digit at character index i, e.g. 1000 for the kHz ones digit. */
    private long placeOf(int i) {
        String s = text();
        if (i < 0 || !Character.isDigit(s.charAt(i))) {
            return 0;
        }
        long v = 1;
        for (int k = s.length() - 1; k > i; k--) {
            if (Character.isDigit(s.charAt(k))) {
                v *= 10;
            }
        }
        return v;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downY = e.getY();
                dragging = false;
                activeChar = charAt(downX);
                placeValue = placeOf(activeChar);
                dragStartFreq = freq;
                getParent().requestDisallowInterceptTouchEvent(true);
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                float dy = downY - e.getY();
                if (!dragging && Math.abs(dy) > stepPx / 2) {
                    dragging = true;
                }
                if (dragging && placeValue > 0 && freq > 0 && listener != null) {
                    long steps = (long) (dy / stepPx);
                    long f = dragStartFreq + steps * placeValue;
                    if (f != freq) {
                        listener.onFrequencyDrag(f);
                    }
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (!dragging && listener != null) {
                    listener.onFrequencyTap();
                }
                activeChar = -1;
                invalidate();
                return true;
            case MotionEvent.ACTION_CANCEL:
                activeChar = -1;
                invalidate();
                return true;
            default:
                return false;
        }
    }
}
