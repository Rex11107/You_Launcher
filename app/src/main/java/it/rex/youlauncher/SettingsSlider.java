package it.rex.youlauncher;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Bundle;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityNodeInfo;

/** Cursore di Material 3 Expressive: parte piena, stanghetta, parte vuota e un segno sul valore di partenza. */
@SuppressLint("ViewConstructor")
final class SettingsSlider extends View {
    interface OnValue {
        /** end = il dito si è alzato. */
        void set(int value, boolean end);
    }

    private final Theme th;
    private final int min, max, def;
    private int value;
    private final OnValue cb;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final float dp;
    private float x0, y0;
    private boolean drag;

    SettingsSlider(Context c, Theme th, String name, int min, int max, int def, int value, OnValue cb) {
        super(c);
        this.th = th;
        this.min = min;
        this.max = max;
        this.def = def;
        this.value = Math.max(min, Math.min(max, value));
        this.cb = cb;
        dp = getResources().getDisplayMetrics().density;
        setFocusable(true);
        setContentDescription(name);
    }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension(MeasureSpec.getSize(w), Math.round(44 * dp));
    }

    private float at(int v) {
        return 6 * dp + (getWidth() - 12 * dp) * (v - min) / Math.max(1f, max - min);
    }

    @Override
    protected void onDraw(Canvas c) {
        float x = at(value), y = getHeight() / 2f, h = 8 * dp, gap = 5 * dp;
        p.setColor(0xFF000000 | th.secondaryContainer);
        if (getWidth() - x - gap > 2 * dp) {
            r.set(x + gap, y - h, getWidth(), y + h);
            c.drawRoundRect(r, 5 * dp, 5 * dp, p);
        }
        p.setColor(0xFF000000 | th.accent);
        if (x - gap > 2 * dp) {
            r.set(0, y - h, x - gap, y + h);
            c.drawRoundRect(r, 5 * dp, 5 * dp, p);
        }
        float bar = drag ? 1.3f * dp : 2 * dp;
        r.set(x - bar, y - 19 * dp, x + bar, y + 19 * dp);
        c.drawRoundRect(r, bar, bar, p);
        float d = at(def);
        if (Math.abs(d - x) > 9 * dp) { // dov'era in partenza
            p.setColor(0xFF000000 | (d < x ? th.onAccent : th.onSecondaryContainer));
            c.drawCircle(d, y, 2 * dp, p);
        }
    }

    @Override
    @SuppressLint("ClickableViewAccessibility") // i comandi di TalkBack sono sotto
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                x0 = e.getX();
                y0 = e.getY();
                drag = false;
                hold(true); // altrimenti verso destra la pagina torna indietro
                return true;
            case MotionEvent.ACTION_MOVE:
                int slop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
                if (!drag && Math.abs(e.getY() - y0) > slop && Math.abs(e.getY() - y0) > Math.abs(e.getX() - x0)) hold(false); // si sta scorrendo la pagina
                else if (!drag && Math.abs(e.getX() - x0) > slop) drag = true;
                if (drag) put(e.getX(), false);
                return true;
            case MotionEvent.ACTION_UP:
                put(e.getX(), true);
                drag = false;
                invalidate();
                return true;
            case MotionEvent.ACTION_CANCEL:
                if (drag) cb.set(value, true);
                drag = false;
                invalidate();
                return true;
            default:
                return true;
        }
    }

    private void hold(boolean on) {
        getParent().requestDisallowInterceptTouchEvent(on);
        for (android.view.ViewParent p = getParent(); p != null; p = p.getParent()) if (p instanceof SwipeBackFrame) ((SwipeBackFrame) p).held = on;
    }

    private void put(float x, boolean end) {
        int v = Math.round(min + (x - 6 * dp) / Math.max(1, getWidth() - 12 * dp) * (max - min));
        if (Math.abs(at(v) - at(def)) < 7 * dp) v = def; // il valore di partenza si aggancia
        go(v, end);
    }

    private void go(int v, boolean end) {
        v = Math.max(min, Math.min(max, v));
        if (v == value && !end) return;
        if (v != value) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        value = v;
        invalidate();
        cb.set(v, end);
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo n) {
        super.onInitializeAccessibilityNodeInfo(n);
        n.setClassName(android.widget.SeekBar.class.getName());
        n.setRangeInfo(AccessibilityNodeInfo.RangeInfo.obtain(AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_INT, min, max, value));
        n.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
        n.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
    }

    @Override
    public boolean performAccessibilityAction(int action, Bundle args) {
        int step = Math.max(1, (max - min) / 20);
        if (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD || action == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) {
            go(value + (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD ? step : -step), true);
            return true;
        }
        return super.performAccessibilityAction(action, args);
    }
}
