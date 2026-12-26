package it.rex.youlauncher;

import android.content.Context;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;

/**
 * Contenitore a pagine orizzontali. Al rilascio la pagina continua con la velocità del dito (vedi Spring), si può
 * riafferrare a metà e oltre l'ultima pagina oppone sempre più resistenza invece di fermarsi di colpo.
 */
class Pager extends ViewGroup {
    interface Listener {
        void onPageChanged(int page);
    }

    private final Spring glide = new Spring(x -> scrollTo(Math.round(x), 0));
    private final int slop, minFling;
    private VelocityTracker vt;
    private float downX, downY, lastX;
    private boolean dragging;
    private int current;
    private Listener listener;
    private int edgeL, edgeR;
    private boolean edgeTouch;

    /** Passaggio tra le pagine: 0 scorrimento, 1 profondità, 2 cubo, 3 dissolvenza. */
    static int transition;

    Pager(Context c) {
        super(c);
        setChildrenDrawingOrderEnabled(true);
        ViewConfiguration vc = ViewConfiguration.get(c);
        slop = vc.getScaledTouchSlop();
        minFling = vc.getScaledMinimumFlingVelocity() * 4;
    }

    /** Larghezza delle zone laterali riservate alla gesture "indietro" del sistema. */
    void setEdgeGuard(int left, int right) {
        edgeL = left;
        edgeR = right;
    }

    /** Trascinando oltre la prima pagina verso destra (pagina a sinistra della home). */
    interface EdgeListener {
        /** Il dito è oltre il bordo di px pixel; falso se qui non c'è niente che possa seguirlo. */
        boolean onPull(float px);

        /** Dito alzato con questa velocità (px al secondo, positiva verso destra). */
        void onRelease(float v);

        /** Apertura senza trascinamento, quando onPull ha risposto falso. */
        void onPullBeforeFirst();
    }

    private EdgeListener edge;

    void setEdgeListener(EdgeListener l) {
        edge = l;
    }

    void setListener(Listener l) {
        listener = l;
    }

    int getCurrent() {
        return current;
    }

    @Override
    protected void onMeasure(int ws, int hs) {
        int W = MeasureSpec.getSize(ws), H = MeasureSpec.getSize(hs);
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).measure(MeasureSpec.makeMeasureSpec(W, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(H, MeasureSpec.EXACTLY));
        }
        setMeasuredDimension(W, H);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int W = r - l;
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).layout(i * W, 0, (i + 1) * W, b - t);
        }
        if (changed && !glide.running()) scrollTo(current * W, 0);
        applyTransition();
    }

    /** Avvisato a ogni scorrimento con la posizione da 0 (prima pagina) a 1 (ultima): serve allo sfondo animato. */
    interface ScrollHook {
        void onScroll(float position);
    }

    ScrollHook scrollHook;

    @Override
    protected void onScrollChanged(int l, int t, int oldl, int oldt) {
        super.onScrollChanged(l, t, oldl, oldt);
        applyTransition();
        if (scrollHook != null && getWidth() > 0 && getChildCount() > 1) {
            scrollHook.onScroll(Math.max(0f, Math.min(1f, l / (float) (getWidth() * (getChildCount() - 1)))));
        }
    }

    /** Effetto sulle pagine in base a quanto sono lontane dal centro (0 = al centro, ±1 = fuori). */
    void applyTransition() {
        int W = getWidth(), H = getHeight();
        if (W == 0) return;
        float cam = 9000 * getResources().getDisplayMetrics().density;
        for (int i = 0; i < getChildCount(); i++) {
            View c = getChildAt(i);
            float off = (i * W - getScrollX()) / (float) W;
            float a = Math.abs(off);
            // valori di riposo
            float tx = 0, sc = 1f, al = 1f, rot = 0;
            c.setPivotX(W / 2f);
            c.setPivotY(H / 2f);
            // oltre la prima o l'ultima pagina (rimbalzo) non c'è una pagina con cui fare l'effetto
            boolean edge = (i == 0 && off > 0) || (i == getChildCount() - 1 && off < 0);
            if (a < 1f && !edge) {
                switch (transition) {
                    case 1: // profondità: la pagina che arriva da destra cresce da dietro
                        if (off > 0) {
                            tx = -off * W;
                            sc = 0.82f + 0.18f * (1 - off);
                            al = 1 - off;
                        }
                        break;
                    case 2: // cubo: le pagine ruotano sullo spigolo
                        rot = 90f * off * 0.75f;
                        c.setPivotX(off < 0 ? W : 0);
                        c.setPivotY(H / 2f);
                        c.setCameraDistance(cam);
                        break;
                    case 3: // dissolvenza: le pagine restano ferme e si sostituiscono
                        tx = -off * W;
                        al = 1 - a;
                        break;
                    default:
                        break;
                }
            }
            c.setTranslationX(tx);
            c.setScaleX(sc);
            c.setScaleY(sc);
            c.setAlpha(al);
            c.setRotationY(rot);
        }
    }

    @Override
    protected int getChildDrawingOrder(int count, int i) {
        // nella profondità la pagina che arriva sta sotto quella che se ne va
        return transition == 1 ? count - 1 - i : i;
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        if (TileGrid.anyDragging) return false;
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                activeId = ev.getPointerId(0);
                downX = lastX = ev.getX();
                downY = ev.getY();
                edgeTouch = downX < edgeL || downX > getWidth() - edgeR;
                dragging = grab();
                break;
            case MotionEvent.ACTION_MOVE: {
                if (edgeTouch) break;
                int idx = index(ev);
                float dx = ev.getX(idx) - downX, dy = ev.getY(idx) - downY;
                if (Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy) * 1.2f) {
                    dragging = true;
                    lastX = ev.getX(idx);
                }
                break;
            }
            case MotionEvent.ACTION_POINTER_UP:
                pointerUp(ev);
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                break;
        }
        return dragging;
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (vt == null) vt = VelocityTracker.obtain();
        vt.addMovement(ev);
        int W = getWidth();
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                activeId = ev.getPointerId(0);
                downX = lastX = ev.getX();
                downY = ev.getY();
                if (glide.running()) grab();
                return true;
            case MotionEvent.ACTION_MOVE: {
                int idx = index(ev);
                float x = ev.getX(idx);
                if (!dragging && Math.abs(x - downX) > slop) {
                    dragging = true;
                    held = false;
                }
                if (dragging) {
                    if (!held) {
                        held = true;
                        pull = unbound(getScrollX());
                    }
                    pull += lastX - x;
                    edging = edge != null && (pull < 0 || edging) && edge.onPull(Math.max(0, -pull));
                    if (edging && pull >= 0) {
                        edge.onRelease(-1e5f); // tornato indietro col dito: riprende la pagina
                        edging = false;
                    }
                    scrollTo(edging ? 0 : Math.round(bound(pull)), 0);
                }
                lastX = x;
                return true;
            }
            case MotionEvent.ACTION_POINTER_UP:
                pointerUp(ev);
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                vt.computeCurrentVelocity(1000);
                boolean up = ev.getActionMasked() == MotionEvent.ACTION_UP;
                float v = up ? vt.getXVelocity(activeId) : 0;
                vt.recycle();
                vt = null;
                boolean was = dragging;
                if (!held) pull = 0;
                dragging = false;
                held = false;
                if (edging) {
                    edging = false;
                    scrollTo(0, 0);
                    edge.onRelease(v);
                    return true;
                }
                if (up && edge != null && current == 0 && was && (pull < -W * 0.06f || (getScrollX() <= 0 && v > minFling))) {
                    glide(0, 0);
                    edge.onPullBeforeFirst();
                    return true;
                }
                glide(landing(getScrollX() / (float) Math.max(1, W), v, minFling, heading), -v);
                heading = -1;
                return true;
        }
        return true;
    }

    // ---------- più dita: si segue un solo dito, e se si alza si passa all'altro senza salti ----------

    private int activeId;

    private int index(MotionEvent ev) {
        int i = ev.findPointerIndex(activeId);
        return i < 0 ? 0 : i;
    }

    private void pointerUp(MotionEvent ev) {
        int i = ev.getActionIndex();
        if (ev.getPointerId(i) != activeId) return;
        int other = i == 0 ? 1 : 0;
        activeId = ev.getPointerId(other);
        lastX = ev.getX(other);
        downX = lastX;
        downY = ev.getY(other);
    }

    /** Dito messo sulla pagina in movimento: si ferma lì. Falso se era praticamente arrivata, così il tocco vale per l'icona. */
    private boolean grab() {
        heading = -1;
        held = false;
        if (!glide.running()) return false;
        boolean near = Math.abs(glide.target - glide.value) < getWidth() * 0.06f;
        if (near) {
            glide.finish();
            return false;
        }
        heading = Math.round(glide.target / Math.max(1, getWidth()));
        glide.stop();
        return true;
    }

    /** Spostamento chiesto dal dito, anche oltre i bordi; pagina verso cui si andava quando è stata riafferrata, o -1. */
    private float pull;
    private int heading = -1;
    private boolean held, edging;

    private float over() {
        return getWidth() * 0.35f;
    }

    private float bound(float x) {
        int max = Math.max(0, (getChildCount() - 1) * getWidth());
        return x < 0 ? Spring.rubber(x, over()) : x > max ? max + Spring.rubber(x - max, over()) : x;
    }

    private float unbound(float x) {
        int max = Math.max(0, (getChildCount() - 1) * getWidth());
        return x < 0 ? Spring.unrubber(x, over()) : x > max ? max + Spring.unrubber(x - max, over()) : x;
    }

    /**
     * Pagina d'arrivo: quella verso cui il dito stava andando. pos = posizione in pagine, v = velocità del dito
     * (positiva verso destra), heading = pagina a cui si stava già andando (-1 nessuna): scorrendo più volte in fretta si sommano.
     */
    static int landing(float pos, float v, float min, int heading) {
        if (Math.abs(v) <= min) return Math.round(pos);
        if (v < 0) {
            int p = (int) Math.floor(pos + 0.001f) + 1;
            return heading >= p ? heading + 1 : p;
        }
        int p = (int) Math.ceil(pos - 0.001f) - 1;
        return heading >= 0 && heading <= p ? heading - 1 : p;
    }

    void snapTo(int page) {
        glide(page, glide.running() ? glide.velocity : 0);
    }

    /** Va alla pagina continuando con la velocità data (px al secondo). */
    private void glide(int page, float speed) {
        page = Math.max(0, Math.min(getChildCount() - 1, page));
        boolean changed = page != current;
        current = page;
        glide.stop();
        glide.value = getScrollX();
        glide.velocity = Math.max(-14000f, Math.min(14000f, speed));
        glide.tune(320f, 0.92f, 0.5f).to(page * getWidth(), null);
        if (changed && listener != null) listener.onPageChanged(page);
    }

    void setPageNow(int page) {
        glide.stop();
        current = Math.max(0, page);
        scrollTo(current * getWidth(), 0);
    }
}
