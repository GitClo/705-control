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

    /** The Hz digits are drawn smaller: one reads the MHz and kHz. */
    private static final int HZ_DIGITS = 3;
    private static final float HZ_SCALE = 0.7f;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hzPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dragPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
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
        paint.setColor(context.getColor(R.color.text));
        hzPaint.set(paint);
        dragPaint.set(paint);
        dragPaint.setColor(context.getColor(R.color.amber));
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
        setTextSize(size);
        float wanted = width("000.000.000");
        if (wanted > w * 0.98f) {
            setTextSize(size * w * 0.98f / wanted);
        }
    }

    private void setTextSize(float size) {
        paint.setTextSize(size);
        hzPaint.setTextSize(size * HZ_SCALE);
    }

    private Paint paintOf(String s, int i) {
        return i >= s.length() - HZ_DIGITS ? hzPaint : paint;
    }

    private float width(String s) {
        return left(s, s.length());
    }

    /** Offset of character i from the start of the text. */
    private float left(String s, int i) {
        int split = Math.min(i, s.length() - HZ_DIGITS);
        float x = paint.measureText(s, 0, split);
        if (i > split) {
            x += hzPaint.measureText(s, split, i);
        }
        return x;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        String s = text();
        float x = getWidth() - width(s);
        float y = getHeight() / 2f - (paint.descent() + paint.ascent()) / 2f;
        paint.setColor(getContext().getColor(transmitting ? R.color.tx_red : R.color.text));
        hzPaint.setColor(getContext().getColor(transmitting ? R.color.tx_red : R.color.text_label));
        int split = s.length() - HZ_DIGITS;
        canvas.drawText(s, 0, split, x, y, paint);
        canvas.drawText(s, split, s.length(), x + left(s, split), y, hzPaint);
        // Underline the digit being dragged
        if (activeChar >= 0 && activeChar < s.length()) {
            float cx = x + left(s, activeChar);
            float cw = paintOf(s, activeChar).measureText(s, activeChar, activeChar + 1);
            canvas.drawRect(cx, getHeight() - Ui.dp(getContext(), 3), cx + cw, getHeight(), dragPaint);
        }
    }

    /** Index of the character under x, or -1. */
    private int charAt(float x) {
        String s = text();
        float start = getWidth() - width(s);
        for (int i = 0; i < s.length(); i++) {
            if (x < start + left(s, i + 1)) {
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
