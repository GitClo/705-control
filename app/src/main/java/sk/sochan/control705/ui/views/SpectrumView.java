package sk.sochan.control705.ui.views;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import sk.sochan.control705.R;
import sk.sochan.control705.ui.Ui;
import sk.sochan.control705.radio.Mode;

/**
 * Spectrum (top) and waterfall (bottom) from the radio's scope.
 * Tap to tune there, drag sideways to tune by the dragged amount.
 */
public class SpectrumView extends View {

    public interface Listener {
        void onTuneTo(long hz);

        void onTuneBy(long deltaHz);
    }

    private static final int ROWS = 300;
    private static final int AMP_MAX = 160;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint grid = new Paint();
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelBackground = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint marker = new Paint();
    private final Paint passband = new Paint();
    private final Paint bitmapPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Path path = new Path();
    private final int[] palette = new int[AMP_MAX + 1];
    private final Rect src = new Rect();
    private final Rect dst = new Rect();

    private Bitmap waterfall;
    private int[] row;
    private int topRow;           // ring buffer: row index of the newest sweep
    private int rowsFilled;
    private byte[] pixels;
    private float[] smooth;
    private long startHz;
    private long endHz;
    private int scopeMode;
    private boolean outOfRange;

    private long vfoHz;
    private int mode = -1;
    private int filterWidth;
    private boolean transmitting;
    private Listener listener;

    // Touch
    private float downX;
    private float lastX;
    private boolean dragging;
    private float hzRemainder;

    public SpectrumView(Context context, AttributeSet attrs) {
        super(context, attrs);
        int primary = context.getColor(R.color.md_primary);
        line.setColor(primary);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(Ui.dp(context, 1.2f));
        fill.setColor(primary);
        fill.setAlpha(60);
        grid.setColor(context.getColor(R.color.md_outline_variant));
        grid.setStrokeWidth(1);
        label.setColor(context.getColor(R.color.md_on_surface));
        label.setTextSize(Ui.sp(context, 10));
        // Keeps the labels readable over signal peaks
        labelBackground.setColor(context.getColor(R.color.md_surface));
        labelBackground.setAlpha(190);
        marker.setColor(context.getColor(R.color.tx_red));
        marker.setStrokeWidth(Ui.dp(context, 1.5f));
        passband.setColor(Color.WHITE);
        passband.setAlpha(28);
        buildPalette();
    }

    public void setListener(Listener l) {
        listener = l;
    }

    /** Black - blue - cyan - yellow - red, like most rigs. */
    private void buildPalette() {
        int[][] stops = {{0, 0, 0, 0}, {30, 0, 0, 120}, {70, 0, 160, 220}, {105, 240, 230, 0}, {135, 255, 40, 0},
                {160, 255, 255, 255}};
        for (int v = 0; v <= AMP_MAX; v++) {
            int i = 1;
            while (i < stops.length - 1 && v > stops[i][0]) {
                i++;
            }
            int[] a = stops[i - 1];
            int[] b = stops[i];
            float f = Math.max(0, Math.min(1, (v - a[0]) / (float) (b[0] - a[0])));
            palette[v] = Color.rgb((int) (a[1] + f * (b[1] - a[1])), (int) (a[2] + f * (b[2] - a[2])),
                    (int) (a[3] + f * (b[3] - a[3])));
        }
    }

    public void setVfo(long hz, int mode, int filterWidth, boolean tx) {
        this.vfoHz = hz;
        this.mode = mode;
        this.filterWidth = filterWidth;
        this.transmitting = tx;
        invalidate();
    }

    public void clear() {
        pixels = null;
        rowsFilled = 0;
        invalidate();
    }

    public void addSweep(byte[] px, long start, long end, int scopeMode, boolean oor) {
        this.startHz = start;
        this.endHz = end;
        this.scopeMode = scopeMode;
        this.outOfRange = oor;
        if (oor || px.length == 0) {
            invalidate();
            return;
        }
        if (waterfall == null || waterfall.getWidth() != px.length) {
            waterfall = Bitmap.createBitmap(px.length, ROWS, Bitmap.Config.ARGB_8888);
            waterfall.eraseColor(Color.BLACK);
            row = new int[px.length];
            smooth = new float[px.length];
            rowsFilled = 0;
        }
        for (int i = 0; i < px.length; i++) {
            int v = Math.min(AMP_MAX, px[i] & 0xff);
            row[i] = palette[v];
            smooth[i] = smooth[i] * 0.5f + v * 0.5f;
        }
        topRow = (topRow + ROWS - 1) % ROWS;
        waterfall.setPixels(row, 0, px.length, 0, topRow, px.length, 1);
        rowsFilled = Math.min(ROWS, rowsFilled + 1);
        pixels = px;
        invalidate();
    }

    private float specHeight() {
        return getHeight() * 0.38f;
    }

    private float xOf(long hz) {
        if (endHz <= startHz) {
            return -1;
        }
        return (hz - startHz) / (float) (endHz - startHz) * getWidth();
    }

    private long hzAt(float x) {
        return startHz + (long) ((endHz - startHz) * (x / getWidth()));
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth();
        float sh = specHeight();
        c.drawColor(getContext().getColor(R.color.md_surface_container_low));

        // Waterfall: newest row at the top, drawn from the ring buffer in two parts
        if (waterfall != null && rowsFilled > 0) {
            int bw = waterfall.getWidth();
            float rowH = (getHeight() - sh) / ROWS;
            int first = Math.min(rowsFilled, ROWS - topRow);
            src.set(0, topRow, bw, topRow + first);
            dst.set(0, (int) sh, w, (int) (sh + first * rowH));
            c.drawBitmap(waterfall, src, dst, bitmapPaint);
            if (rowsFilled > first) {
                int rest = rowsFilled - first;
                src.set(0, 0, bw, rest);
                dst.set(0, (int) (sh + first * rowH), w, (int) (sh + (first + rest) * rowH));
                c.drawBitmap(waterfall, src, dst, bitmapPaint);
            }
        } else {
            c.drawColor(Color.BLACK);
        }

        // Spectrum background and grid
        c.save();
        c.clipRect(0, 0, w, sh);
        c.drawColor(getContext().getColor(R.color.md_surface_container_low));
        for (int i = 1; i < 4; i++) {
            c.drawLine(0, sh * i / 4, w, sh * i / 4, grid);
        }
        for (int i = 1; i < 10; i++) {
            c.drawLine(w * i / 10f, 0, w * i / 10f, sh, grid);
        }

        // Passband of the receiver
        if (vfoHz > 0 && endHz > startHz) {
            int bw = filterWidth > 0 ? filterWidth : defaultWidth();
            long lo;
            long hi;
            if (mode == Mode.USB || mode == Mode.RTTY) {
                lo = vfoHz;
                hi = vfoHz + bw;
            } else if (mode == Mode.LSB || mode == Mode.RTTY_R) {
                lo = vfoHz - bw;
                hi = vfoHz;
            } else {
                lo = vfoHz - bw / 2;
                hi = vfoHz + bw / 2;
            }
            c.drawRect(xOf(lo), 0, xOf(hi), getHeight(), passband);
        }

        // Spectrum trace
        if (smooth != null && pixels != null && !outOfRange) {
            int n = smooth.length;
            path.reset();
            path.moveTo(0, sh);
            for (int i = 0; i < n; i++) {
                float x = i * (w / (float) (n - 1));
                float y = sh - smooth[i] / AMP_MAX * sh * 0.95f;
                path.lineTo(x, y);
            }
            path.lineTo(w, sh);
            path.close();
            c.drawPath(path, fill);
            c.drawPath(path, line);
        }
        c.restore();

        // VFO marker
        if (vfoHz > 0) {
            float x = xOf(vfoHz);
            if (x >= 0 && x <= w) {
                marker.setAlpha(transmitting ? 255 : 200);
                c.drawLine(x, 0, x, getHeight(), marker);
            }
        }

        // Frequency labels
        if (endHz > startHz) {
            for (int i = 1; i < 5; i++) {
                long hz = startHz + (endHz - startHz) * i / 5;
                drawLabel(c, Ui.formatMHz(hz), w * i / 5f, sh - Ui.dp(getContext(), 4));
            }
        }
        if (outOfRange) {
            String s = "Out of scope range";
            c.drawText(s, (w - label.measureText(s)) / 2, sh / 2, label);
        } else if (pixels == null) {
            String s = "Waiting for scope data…";
            c.drawText(s, (w - label.measureText(s)) / 2, sh / 2, label);
        }
    }

    /** Text centred on x, on a rounded backdrop. */
    private void drawLabel(Canvas c, String text, float x, float baseline) {
        float half = label.measureText(text) / 2;
        float pad = Ui.dp(getContext(), 3);
        Paint.FontMetrics fm = label.getFontMetrics();
        c.drawRoundRect(x - half - pad, baseline + fm.ascent - pad / 2, x + half + pad, baseline + fm.descent + pad / 2,
                pad, pad, labelBackground);
        c.drawText(text, x - half, baseline, label);
    }

    private int defaultWidth() {
        switch (mode) {
            case Mode.CW:
            case Mode.CW_R:
                return 500;
            case Mode.AM:
                return 6000;
            case Mode.FM:
                return 12000;
            default:
                return 2400;
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (endHz <= startHz || listener == null) {
            return false;
        }
        float hzPerPx = (endHz - startHz) / (float) getWidth();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                lastX = downX;
                dragging = false;
                hzRemainder = 0;
                getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!dragging && Math.abs(e.getX() - downX) > Ui.dp(getContext(), 8)) {
                    dragging = true;
                    lastX = e.getX();
                }
                if (dragging) {
                    float dx = e.getX() - lastX;
                    lastX = e.getX();
                    // Center mode: the spectrum moves under the finger. Fixed: the marker follows it.
                    boolean fixed = scopeMode == 1 || scopeMode == 3;
                    float hz = (fixed ? dx : -dx) * hzPerPx + hzRemainder;
                    long whole = (long) hz;
                    hzRemainder = hz - whole;
                    if (whole != 0) {
                        listener.onTuneBy(whole);
                    }
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (!dragging) {
                    listener.onTuneTo(hzAt(e.getX()));
                }
                return true;
            default:
                return true;
        }
    }
}
