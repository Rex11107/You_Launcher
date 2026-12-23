package it.rex.youlauncher;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.LinearLayout;

/**
 * Dock a carosello: una fascia ad arco nell'angolo in basso a destra o a sinistra. Le app scorrono lungo la curva,
 * quella al centro è più grande e, mentre si scorre, il suo nome compare all'interno dell'arco.
 * Fuori dalla fascia i tocchi passano alla pagina sotto.
 */
class ArcDock extends ViewGroup {
    /** La home: una colonna normale, con il carosello steso sopra a tutta misura. */
    static class Box extends LinearLayout {
        ArcDock arc;
        /** Barra di ricerca in basso: se c'è, l'angolo del carosello sta sopra di lei. */
        View below;

        Box(Context c) {
            super(c);
            setClipToPadding(false);
        }

        void setArc(ArcDock a) {
            arc = a;
            addView(a, new LayoutParams(0, 0));
        }

        @Override
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            super.onLayout(changed, l, t, r, b);
            if (arc == null || arc.getVisibility() == GONE) return;
            int w = r - l, h = b - t;
            int bottom = below != null && below.getVisibility() == VISIBLE ? below.getTop() : h;
            arc.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(bottom, MeasureSpec.EXACTLY));
            arc.layout(0, 0, w, bottom);
        }
    }

    private final ArcMath m = new ArcMath();
    private final Theme th;
    private final float dp;
    private final int slop;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();
    private final Path textPath = new Path();

    /** Velocità 1–4: quanto la fascia segue il dito, quanto corre da sola dopo, e quanto dura la corsa. */
    private static final float[] DRAG = {0.55f, 0.78f, 1f, 1.3f}, RUN = {0.07f, 0.13f, 0.22f, 0.34f}, TIME = {1.5f, 1.25f, 1f, 0.9f};
    private int speed = 1;
    /** Segno sulle icone attenuate (app in pausa): la dissolvenza ai bordi si somma. */
    static final int DIM = 0x7f0d0002;
    private int icon;
    private float wantRadius;
    private int band, hot;
    private float focus;
    private static float lastFocus = -1;
    private float label;               // opacità del nome (0..1)
    private ValueAnimator spin, fade;
    private String[] names = {};
    private String empty = "";

    ArcDock(Context c, Theme th) {
        super(c);
        this.th = th;
        dp = getResources().getDisplayMetrics().density;
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        setWillNotDraw(false);
        setClipChildren(false);
    }

    /** right: angolo destro; radius: distanza della fascia dall'angolo; band: colore della fascia (0 = nessuna). */
    void setup(boolean right, float radius, int iconSize, int band, int level, String emptyText) {
        speed = Math.max(1, Math.min(4, level)) - 1;
        m.right = right;
        wantRadius = radius;
        icon = iconSize;
        this.band = band;
        empty = emptyText;
        requestLayout();
    }

    void setApps(java.util.List<View> icons, java.util.List<String> labels) {
        // arriva anche mentre si scorre (una notifica nuova, per esempio): il movimento in corso continua
        boolean same = labels.equals(java.util.Arrays.asList(names));
        if (!same && spin != null) spin.cancel();
        removeAllViews();
        for (View v : icons) addView(v, new LayoutParams(icon, icon));
        m.count = icons.size();
        // la posizione di prima resta; la prima volta si parte dall'inizio dell'elenco, ben visibile
        if (!same || names.length == 0) {
            focus = lastFocus >= 0 ? Math.min(Math.round(lastFocus), m.count - 1) : Math.min((m.count - 1) / 2f, 2f);
            if (m.count > 0) focus = Math.max(0, focus);
        }
        names = labels.toArray(new String[0]);
        requestLayout();
    }

    /** Colore di evidenza mentre si trascina un'app sopra la fascia (0 = nessuno). */
    void setHot(int color) {
        if (hot == color) return;
        hot = color;
        invalidate();
    }

    /** Quanto la fascia sporge dall'angolo lungo il bordo in basso. */
    float reach() {
        return m.radius + m.thick / 2f;
    }

    boolean onRight() {
        return m.right;
    }

    /** Il rettangolo (coordinate dello schermo) finisce sotto la fascia? */
    boolean covers(float l, float t, float r, float b) {
        for (int i = 0; i <= 4; i++) for (int j = 0; j <= 4; j++) if (hit(l + (r - l) * i / 4f, t + (b - t) * j / 4f, 0)) return true;
        return false;
    }

    boolean hit(float rawX, float rawY, float margin) {
        if (!isShown()) return false;
        int[] l = new int[2];
        getLocationOnScreen(l);
        return m.inBand(rawX - l[0], rawY - l[1], margin);
    }

    int dropIndex(float rawX, float rawY, View skip) {
        int[] l = new int[2];
        getLocationOnScreen(l);
        return m.insertAt(m.phi(rawX - l[0], rawY - l[1]), focus, indexOfChild(skip));
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int s = MeasureSpec.makeMeasureSpec(icon, MeasureSpec.EXACTLY);
        for (int i = 0; i < getChildCount(); i++) getChildAt(i).measure(s, s);
        setMeasuredDimension(MeasureSpec.getSize(wSpec), MeasureSpec.getSize(hSpec));
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int w = r - l, h = b - t;
        if (w == 0 || h == 0) return;
        m.thick = icon + 22 * dp;
        m.radius = Math.min(wantRadius, w - m.thick / 2f - 6 * dp);
        m.cx = m.right ? w : 0;
        m.cy = h;
        m.step = (float) Math.toDegrees((icon + 16 * dp) / m.radius);
        for (int i = 0; i < getChildCount(); i++) getChildAt(i).layout(0, 0, icon, icon);
        focus = m.count == 0 ? 0 : m.loop() ? m.limit(focus) : Math.max(0, Math.min(m.count - 1, focus));
        place();
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            // dove la fascia tocca il bordo laterale lo scorrimento è del carosello, non del gesto "indietro"
            int e = Math.round(28 * dp), y0 = Math.round(m.cy - m.radius - m.thick / 2f), y1 = Math.round(y0 + m.thick);
            setSystemGestureExclusionRects(java.util.Collections.singletonList(m.right
                    ? new android.graphics.Rect(w - e, y0, w, y1) : new android.graphics.Rect(0, y0, e, y1)));
        }
    }

    /** Mette ogni icona al suo posto sulla curva, con quella al centro più grande. */
    private void place() {
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            float rel = m.rel(i, focus), phi = 45f + rel * m.step;
            boolean seen = phi > -m.step && phi < 90f + m.step;
            v.setVisibility(seen ? VISIBLE : INVISIBLE);
            if (!seen) continue;
            v.setTranslationX(m.x(rel, m.radius) - icon / 2f);
            v.setTranslationY(m.y(rel, m.radius) - icon / 2f);
            float near = Math.max(0f, 1f - Math.abs(rel));
            float s = 0.92f + 0.22f * near * near * (3 - 2 * near);
            // verso i bordi le icone sfumano: si capisce che la fascia continua
            float out = Math.max(0f, Math.max(phi - 82f, 8f - phi));
            v.setAlpha(Math.max(0f, 1f - out / 16f) * (v.getTag(DIM) != null ? 0.35f : 1f));
            v.setScaleX(s);
            v.setScaleY(s);
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float in = m.radius - m.thick / 2f, out = m.radius + m.thick / 2f;
        int start = m.right ? 180 : 270;
        c.save();
        c.clipRect(0, 0, getWidth(), getHeight());
        int col = hot != 0 ? hot : band;
        if (col != 0) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.BUTT);
            p.setStrokeWidth(m.thick);
            p.setColor(col);
            arc(c, m.radius, start);
            // filo di luce sui due bordi, come le altre superfici
            p.setStrokeWidth(Math.max(1f, dp));
            p.setColor(Theme.alpha(0xFFFFFFFF, th.light ? 0.4f : 0.16f));
            arc(c, in, start);
            arc(c, out, start);
        }
        String s = m.count == 0 ? empty : label > 0.01f ? names[Math.floorMod(Math.round(focus), m.count)] : "";
        if (!s.isEmpty()) {
            // il nome segue la curva, appena dentro la fascia (se è vuota, al suo centro)
            float r = m.count == 0 ? m.radius - 5 * dp : in - 20 * dp;
            if (r > 24 * dp) {
                textPath.reset();
                rf.set(m.cx - r, m.cy - r, m.cx + r, m.cy + r);
                textPath.addArc(rf, start, 90);
                p.setStyle(Paint.Style.FILL);
                p.setTypeface(th.labelFace);
                p.setTextSize(15 * dp);
                p.setTextAlign(Paint.Align.CENTER);
                float max = (float) (Math.PI * r / 2f) * 0.94f;
                String t = android.text.TextUtils.ellipsize(s, new android.text.TextPaint(p), max, android.text.TextUtils.TruncateAt.END).toString();
                p.setColor(Theme.alpha(th.onWall, m.count == 0 ? 0.9f : label));
                if (th.wall) p.setShadowLayer(4 * dp, 0, dp, Theme.alpha(th.darkOnWall ? 0xFFFFFFFF : 0xFF000000, 0.6f * (m.count == 0 ? 1f : label)));
                c.drawTextOnPath(t, textPath, 0, 0, p);
                p.clearShadowLayer();
                p.setTextAlign(Paint.Align.LEFT);
            }
        }
        c.restore();
    }

    private void arc(Canvas c, float r, int start) {
        if (r <= 0) return;
        rf.set(m.cx - r, m.cy - r, m.cx + r, m.cy + r);
        c.drawArc(rf, start, 90, false, p);
    }

    // ---------- scorrimento ----------

    private float downX, downY, lastPhi;
    private boolean moving;
    private VelocityTracker vt;

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (ev.getActionMasked() == MotionEvent.ACTION_DOWN && !m.inBand(ev.getX(), ev.getY(), 4 * dp)) return false;
        return super.dispatchTouchEvent(ev);
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                begin(ev);
                if (spin != null && spin.isRunning()) { // un tocco ferma la corsa, senza aprire l'app sotto il dito
                    spin.cancel();
                    moving = true;
                    return true;
                }
                return false;
            case MotionEvent.ACTION_MOVE:
                if (vt != null) vt.addMovement(ev);
                if (!moving && m.count > 1 && Math.hypot(ev.getX() - downX, ev.getY() - downY) > slop) {
                    moving = true;
                    lastPhi = m.phi(ev.getX(), ev.getY());
                }
                return moving;
            default:
                return false;
        }
    }

    private void begin(MotionEvent ev) {
        downX = ev.getX();
        downY = ev.getY();
        lastPhi = m.phi(downX, downY);
        moving = false;
        if (vt != null) vt.recycle();
        vt = VelocityTracker.obtain();
        vt.addMovement(ev);
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (vt != null) vt.addMovement(ev);
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                return true;
            case MotionEvent.ACTION_MOVE: {
                if (!moving) {
                    if (m.count < 2 || Math.hypot(ev.getX() - downX, ev.getY() - downY) <= slop) return true;
                    moving = true;
                    lastPhi = m.phi(ev.getX(), ev.getY());
                }
                float phi = m.phi(ev.getX(), ev.getY());
                move(focus - (phi - lastPhi) / m.step * DRAG[speed]);
                lastPhi = phi;
                showLabel(true);
                return true;
            }
            case MotionEvent.ACTION_UP: {
                if (moving && vt != null) {
                    vt.computeCurrentVelocity(1000, ViewConfiguration.get(getContext()).getScaledMaximumFlingVelocity());
                    // velocità lungo la curva → posti al secondo
                    float dx = ev.getX() - m.cx, dy = ev.getY() - m.cy, d = Math.max(1f, (float) Math.hypot(dx, dy));
                    float tan = (-dy * vt.getXVelocity() + dx * vt.getYVelocity()) / d;
                    settle(-(float) Math.toDegrees(tan / m.radius) / m.step);
                }
                end();
                return true;
            }
            case MotionEvent.ACTION_CANCEL:
                if (moving) settle(0);
                end();
                return true;
        }
        return true;
    }

    private void end() {
        moving = false;
        if (vt != null) {
            vt.recycle();
            vt = null;
        }
    }

    private void move(float f) {
        int before = Math.round(focus);
        focus = m.loop() ? f : Math.max(-0.35f, Math.min(m.count - 0.65f, f));
        if (Math.round(focus) != before) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        lastFocus = m.limit(focus);
        place();
    }

    /** Continua per inerzia e si ferma con un'app esattamente al centro. */
    private void settle(float v) {
        float to = Math.round(focus + v * RUN[speed]);
        if (!m.loop()) to = Math.max(0, Math.min(m.count - 1, to));
        if (spin != null) spin.cancel();
        final float from = focus;
        if (Math.abs(to - from) < 0.001f) {
            showLabel(false);
            return;
        }
        spin = ValueAnimator.ofFloat(from, to);
        spin.setDuration(Math.round((220 + Math.min(900, 140 * Math.abs(to - from))) * TIME[speed]));
        spin.setInterpolator(new android.view.animation.DecelerateInterpolator(1.8f));
        spin.addUpdateListener(a -> move((Float) a.getAnimatedValue()));
        spin.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator a) {
                focus = m.limit(focus); // il numero non cresce all'infinito nel giro senza fine
                showLabel(false);
            }
        });
        spin.start();
    }

    private void showLabel(boolean on) {
        if (fade != null) fade.cancel();
        if (on) {
            label = 1f;
            invalidate();
            return;
        }
        fade = ValueAnimator.ofFloat(label, 0f);
        fade.setStartDelay(900);
        fade.setDuration(350);
        fade.addUpdateListener(a -> {
            label = (Float) a.getAnimatedValue();
            invalidate();
        });
        fade.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (spin != null) spin.cancel();
        if (fade != null) fade.cancel();
    }

    // ---------- TalkBack: il carosello si scorre anche senza trascinare ----------

    @Override
    public void onInitializeAccessibilityNodeInfo(android.view.accessibility.AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        if (m.count < 2) return;
        info.setScrollable(true);
        info.addAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
        info.addAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
    }

    @Override
    public boolean performAccessibilityAction(int action, android.os.Bundle args) {
        boolean fwd = action == android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_FORWARD;
        if (fwd || action == android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) {
            float to = Math.round(focus) + (fwd ? 3 : -3);
            focus = m.loop() ? m.limit(to) : Math.max(0, Math.min(m.count - 1, to));
            lastFocus = focus;
            place();
            announceForAccessibility(names[Math.floorMod(Math.round(focus), m.count)]);
            return true;
        }
        return super.performAccessibilityAction(action, args);
    }
}
