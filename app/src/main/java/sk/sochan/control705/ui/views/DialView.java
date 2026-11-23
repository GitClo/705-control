package sk.sochan.control705.ui.views;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.widget.OverScroller;

import sk.sochan.control705.R;
import sk.sochan.control705.ui.Ui;

/**
 * Horizontal tuning strip. Every tick dragged past is one tuning step;
 * flinging keeps it turning like a VFO knob.
 */
public class DialView extends View {

    public interface Listener {
        void onSteps(int steps);
    }

    private final Paint tick = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint center = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float spacing;
    private final OverScroller scroller;
    private VelocityTracker velocity;
    private Listener listener;

    private float offset;        // total scrolled pixels
    private float lastX;
    private int lastScrollerX;
    private long reportedSteps;

    public DialView(Context context, AttributeSet attrs) {
        super(context, attrs);
        spacing = Ui.dp(context, 14);
        tick.setColor(context.getColor(R.color.md_outline));
        tick.setStrokeWidth(Ui.dp(context, 1.5f));
        tick.setStrokeCap(Paint.Cap.ROUND);
        center.setColor(context.getColor(R.color.md_primary));
        center.setStrokeWidth(Ui.dp(context, 3));
        center.setStrokeCap(Paint.Cap.ROUND);
        scroller = new OverScroller(context);
    }

    public void setListener(Listener l) {
        listener = l;
    }

    private void moveBy(float dx) {
        offset += dx;
        long steps = (long) Math.floor(offset / spacing);
        if (steps != reportedSteps && listener != null) {
            // Dragging right tunes up
            listener.onSteps((int) (steps - reportedSteps));
        }
        reportedSteps = steps;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float h = getHeight();
        float mid = getWidth() / 2f;
        float shift = offset % spacing;
        int n = (int) (getWidth() / spacing) + 2;
        long base = (long) Math.floor(offset / spacing);
        for (int i = -n / 2 - 1; i <= n / 2 + 1; i++) {
            float x = mid + i * spacing + shift;
            boolean major = ((base - i) % 5 + 5) % 5 == 0;
            float len = major ? h * 0.5f : h * 0.28f;
            // Fade towards the edges like a round knob
            float d = Math.abs(x - mid) / mid;
            tick.setAlpha((int) (255 * Math.max(0, 1 - d * d)));
            c.drawLine(x, (h - len) / 2, x, (h + len) / 2, tick);
        }
        c.drawLine(mid, h * 0.12f, mid, h * 0.88f, center);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (velocity == null) {
            velocity = VelocityTracker.obtain();
        }
        velocity.addMovement(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                scroller.forceFinished(true);
                lastX = e.getX();
                getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            case MotionEvent.ACTION_MOVE:
                moveBy(e.getX() - lastX);
                lastX = e.getX();
                return true;
            case MotionEvent.ACTION_UP:
                velocity.computeCurrentVelocity(1000);
                float vx = velocity.getXVelocity();
                if (Math.abs(vx) > Ui.dp(getContext(), 300)) {
                    lastScrollerX = 0;
                    scroller.fling(0, 0, (int) vx, 0, Integer.MIN_VALUE, Integer.MAX_VALUE, 0, 0);
                    postInvalidateOnAnimation();
                }
                velocity.recycle();
                velocity = null;
                return true;
            case MotionEvent.ACTION_CANCEL:
                velocity.recycle();
                velocity = null;
                return true;
            default:
                return true;
        }
    }

    @Override
    public void computeScroll() {
        if (scroller.computeScrollOffset()) {
            int x = scroller.getCurrX();
            moveBy(x - lastScrollerX);
            lastScrollerX = x;
            postInvalidateOnAnimation();
        }
    }
}
