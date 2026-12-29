package it.rex.youlauncher;

import android.annotation.SuppressLint;
import android.app.Notification;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.ViewConfiguration;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;

import java.util.ArrayList;
import java.util.List;

/**
 * L'isola: una sola superficie attorno alla fotocamera che cambia forma con le molle, più una bolla che se ne stacca.
 *
 * È tutta disegnata, così icona e copertina non spariscono e ricompaiono ma viaggiano da un aspetto all'altro.
 * Da ferma non disegna niente: si muove solo quando cambia qualcosa.
 */
@SuppressLint("ViewConstructor")
final class IsolaView extends FrameLayout {
    static final int HIDDEN = 0, COMPACT = 1, PEEK = 2, OPEN = 3;

    interface Host {
        /** La zona che deve ricevere il dito è cambiata. */
        void bounds();

        /** Non c'è più niente da mostrare e l'uscita è finita. */
        void gone();

        void typing(boolean on);

        void dismiss(IsolaItem i);

        void open(IsolaItem i);

        void buzz(boolean strong);
    }

    private final Host host;
    private final Theme th;
    private final float dp;
    private final int style;
    private final boolean still;
    /** Fotocamera: centro e raggio. */
    private final float cx, cy, cr;
    private final float base;

    private int stage = HIDDEN;
    private IsolaItem a, b;
    private final Spring w = new Spring(v -> invalidate()), h = new Spring(v -> invalidate()), open = new Spring(v -> invalidate()),
            peek = new Spring(v -> invalidate()), split = new Spring(v -> invalidate()), press = new Spring(v -> invalidate()),
            slide = new Spring(v -> invalidate()), pulse = new Spring(v -> invalidate()), wave = new Spring(v -> invalidate()), show = new Spring(v -> invalidate());
    private final Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF s = new RectF(), t = new RectF();
    private final Path path = new Path();

    IsolaView(Context c, Theme th, Host host, float cx, float cy, float cr, int style, boolean still) {
        super(c);
        this.host = host;
        this.th = th;
        this.style = style;
        this.still = still;
        this.cx = cx;
        this.cy = cy;
        this.cr = cr;
        card = Theme.blend(0xFF000000 | th.sheetBg, 0xFF000000 | th.tileAlt, th.light ? 0.45f : 0.38f);
        Symbols.init(c);
        dp = getResources().getDisplayMetrics().density;
        base = Math.max(cr * 2 + 12 * dp, 34 * dp);
        w.value = h.value = cr * 2;
        setWillNotDraw(false);
        setDefaultFocusHighlightEnabled(false);
    }

    // ---------- misure ----------

    private int W() {
        return getResources().getDisplayMetrics().widthPixels;
    }

    private float openW() {
        return Math.min(W() - 16 * dp, 420 * dp);
    }

    /** Lato della parte a sinistra e a destra della fotocamera, uguali: così resta centrata. */
    private float compactW() {
        if (a == null) return cr * 2;
        float side = Math.max(base - 12 * dp, trailW(a)) + 10 * dp;
        return 2 * (cr + 7 * dp + side);
    }

    private float trailW(IsolaItem i) {
        if (i.kind == IsolaItem.MEDIA) return 20 * dp;
        String x = i.trail(System.currentTimeMillis());
        if (x.isEmpty()) return 0;
        font(th.labelFace, 13);
        return tp.measureText(x.replaceAll("[0-9]", "0"));
    }

    private float targetW() {
        return stage == HIDDEN ? cr * 2 : stage == COMPACT ? compactW() : stage == PEEK ? Math.min(openW(), 360 * dp) : openW();
    }

    private float targetH() {
        return stage == HIDDEN ? cr * 2 : stage == COMPACT ? base : stage == PEEK ? base + 58 * dp : openH();
    }

    private float left(float width) {
        return Math.max(8 * dp, Math.min(W() - 8 * dp - width, cx - width / 2f));
    }

    private float top(float height) {
        return cy - Math.min(height, base) / 2f;
    }

    /** Superficie di arrivo più la bolla: dove il dito conta. */
    RectF touch() {
        float tw = targetW(), t0 = top(targetH());
        RectF r = new RectF(left(tw), t0, left(tw) + tw, t0 + targetH());
        if (stage == COMPACT && b != null) r.right = Math.min(W(), r.right + 8 * dp + base);
        return r;
    }

    // ---------- stato ----------

    int stage() {
        return stage;
    }

    IsolaItem main() {
        return a;
    }

    private String was = "";

    /** Cosa mostrare adesso; news = è appena arrivato qualcosa e va annunciato. */
    void set(IsolaItem na, IsolaItem nb, boolean news) {
        boolean same = a != null && na != null && a.key.equals(na.key);
        String oldTrail = a == null ? "" : a.trail(System.currentTimeMillis());
        if (na != null) a = na; // se non c'è più niente quello vecchio resta disegnato mentre esce
        boolean hadB = b != null;
        if (nb != null) b = nb;
        if (typing != null && !same) endTyping();
        if (na == null) {
            go(HIDDEN);
            return;
        }
        if (same && !oldTrail.equals(a.trail(System.currentTimeMillis()))) roll(oldTrail);
        if (!same) {
            was = "";
            show.stop();
            show.value = stage == HIDDEN ? 0f : 0.35f;
            show.tune(320f, 0.72f, 0.004f).to(1f, null);
        }
        if (news) {
            pulse.velocity = 9f;
            pulse.tune(120f, 0.38f, 0.004f).to(0f, null);
        }
        if (nb != null && !hadB) split.value = 0;
        else if (nb == null && hadB && stage != COMPACT) b = null;
        wave.tune(120f, 1f, 0.01f).to(DotNotifications.mPlaying ? 1f : 0f, null);
        second = nb != null;
        if (stage == OPEN && !same) go(COMPACT);
        else if (stage == HIDDEN) go(COMPACT);
        else {
            buttons();
            go(stage);
        }
        touched = SystemClock.uptimeMillis();
    }

    private boolean second;
    private long touched;

    void go(int st) {
        go(st, 0);
    }

    /** Cambia aspetto continuando con la velocità che la superficie ha già (vy: quella del dito, px al secondo). */
    private void go(int st, float vy) {
        boolean grow = st > stage;
        if (st == OPEN && stage != OPEN) wave.value = 0;
        stage = st;
        if (st != OPEN && typing != null) endTyping();
        if (st == OPEN) buttons();
        touched = SystemClock.uptimeMillis();
        if (vy != 0) h.velocity = vy;
        // la larghezza arriva un attimo prima dell'altezza e tutte e due superano di poco l'arrivo: sembra una goccia, non un riquadro
        if (grow) {
            w.tune(430f, 0.74f, 0.4f).to(targetW(), null);
            h.tune(300f, 0.72f, 0.4f).to(targetH(), null);
        } else {
            w.tune(330f, 0.86f, 0.4f).to(targetW(), st == HIDDEN ? this::out : null);
            h.tune(420f, 0.92f, 0.4f).to(targetH(), null);
        }
        open.tune(grow ? 260f : 420f, 1f, 0.004f).to(st == OPEN ? 1f : 0f, null);
        peek.tune(300f, 1f, 0.004f).to(st == PEEK ? 1f : 0f, null);
        split.tune(210f, st == COMPACT && second ? 0.62f : 1f, 0.004f).to(st == COMPACT && second ? 1f : 0f, () -> {
            if (!second) b = null;
        });
        host.bounds();
        invalidate();
    }

    private void out() {
        if (stage == HIDDEN) {
            a = b = null;
            host.gone();
        }
    }

    /** Il secondo scatta: cambia solo il testo del tempo. */
    void tick() {
        if (a == null || a.when == 0 && (b == null || b.when == 0)) return;
        String now = a.trail(System.currentTimeMillis());
        if (!now.equals(shown)) roll(shown);
        if (stage == COMPACT && Math.abs(compactW() - w.target) > dp) go(COMPACT);
        invalidate();
    }

    // ---------- cifre che scorrono ----------

    private String shown = "";
    private final Spring digits = new Spring(v -> invalidate());

    private void roll(String from) {
        was = from;
        digits.stop();
        digits.value = 0;
        digits.velocity = 0;
        digits.tune(380f, 0.8f, 0.01f).to(1f, null);
    }

    /** Testo in cui ogni carattere cambiato esce verso l'alto mentre il nuovo sale dal basso. x = inizio. */
    private void rolling(Canvas c, String now, float x, float y, int color, float alpha) {
        shown = now;
        float d = was.length() == now.length() ? digits.value : 1f, size = tp.getTextSize(), zero = tp.measureText("0");
        for (int i = 0; i < now.length(); i++) {
            char k = now.charAt(i), o = d < 1f && i < was.length() ? was.charAt(i) : k;
            float cw = Character.isDigit(k) ? zero : tp.measureText(String.valueOf(k));
            if (o != k && d < 0.99f) {
                glyph(c, o, x + cw / 2, y - size * 0.7f * d, color, alpha * (1 - d));
                glyph(c, k, x + cw / 2, y + size * 0.7f * (1 - d), color, alpha * Math.min(1f, d));
            } else glyph(c, k, x + cw / 2, y, color, alpha);
            x += cw;
        }
    }

    private void glyph(Canvas c, char k, float x, float y, int color, float alpha) {
        tp.setColor(Theme.alpha(color, clamp(alpha)));
        tp.setTextAlign(Paint.Align.CENTER);
        c.drawText(String.valueOf(k), x, y, tp);
        tp.setTextAlign(Paint.Align.LEFT);
    }

    // ---------- colori ----------

    /** Quanto la superficie è colorata: 0 nera come la fotocamera, 1 del tema. */
    private float hue() {
        return style == 0 ? 0f : style == 2 ? 1f : clamp(open.value * 1.4f);
    }

    /** Superficie tinta con il colore principale: da sola, sopra a qualsiasi app, un grigio neutro sembrerebbe spento. */
    private final int card;

    private int surface(float q) {
        return Theme.blend(0xFF000000, card, q);
    }

    private int fg(float q) {
        return q < 0.5f ? 0xFFFFFFFF : 0xFF000000 | th.onTile;
    }

    private int dimFg(float q) {
        return q < 0.5f ? 0xFFC4C7C5 : 0xFF000000 | th.sub;
    }

    private int accent(float q) {
        return q < 0.5f ? th.palette.tone(Palette.A1, 80) : 0xFF000000 | th.accent;
    }

    private int onAccent(float q) {
        return q < 0.5f ? th.palette.tone(Palette.A1, 20) : 0xFF000000 | th.onAccent;
    }

    private int tonal(float q) {
        return q < 0.5f ? th.palette.tone(Palette.A2, 30) : 0xFF000000 | th.secondaryContainer;
    }

    private int onTonal(float q) {
        return q < 0.5f ? th.palette.tone(Palette.A2, 90) : 0xFF000000 | th.onSecondaryContainer;
    }

    // ---------- disegno ----------

    @Override
    protected void onDraw(Canvas c) {
        if (a == null) return;
        float q = hue(), o = clamp(open.value), p = clamp(peek.value) * (1 - o);
        float grow = press.value * 0.035f, W = w.value * (1 + grow), H = h.value * (1 + (h.value < base * 1.3f ? grow : 0));
        float l = left(W) + slide.value * 0.35f, tp0 = top(h.value) - (h.value < base * 1.3f ? h.value * grow / 2 : 0);
        s.set(l, tp0, l + W, tp0 + H);
        // la parte verso cui si tira si allunga di più: la fotocamera resta sempre coperta
        if (slide.value > 0) s.left = Math.min(s.left, cx - cr - 6 * dp);
        else s.right = Math.max(s.right, cx + cr + 6 * dp);
        float r = Math.min(s.height() / 2f, 38 * dp);
        path.rewind();
        if (split.value > 0.01f && b != null) bubble(c, q, r);
        path.addRoundRect(s, r, r, Path.Direction.CW);
        if (style == 2 || q > 0.01f) shadow(c, q, r);
        pt.setStyle(Paint.Style.FILL);
        pt.setShader(null);
        pt.setColor(surface(q));
        c.drawPath(path, pt);
        if (q > 0.01f) { // la fotocamera è nera: un disco un po' più grande la fa sembrare voluta
            pt.setColor(0xFF000000);
            c.drawCircle(cx, cy, cr + 3 * dp, pt);
        }
        if (split.value > 0.25f && b != null) bubbleIcon(c, q);
        int save = c.save();
        if (Math.abs(h.value - h.target) > dp) { // finché cambia misura il contenuto non deve uscire dagli angoli
            pill.rewind();
            pill.addRoundRect(s, r, r, Path.Direction.CW);
            c.clipPath(pill);
        } else c.clipRect(s);
        float in = clamp(show.value) * clamp((w.value - cr * 2) / (12 * dp));
        lead(c, q, o, p, in);
        compact(c, q, in * clamp(1 - Math.max(o, clamp(peek.value)) * 3f));
        if (p > 0.05f) peek(c, q, p);
        if (o > 0.25f) opened(c, q, clamp((o - 0.3f) / 0.6f));
        c.restoreToCount(save);
        animate(o);
    }

    private void shadow(Canvas c, float q, float r) {
        pt.setStyle(Paint.Style.FILL);
        for (int i = 3; i > 0; i--) {
            pt.setColor(Theme.alpha(0xFF000000, 0.05f * q));
            t.set(s.left - i * dp, s.top + i * dp, s.right + i * dp, s.bottom + i * 2.2f * dp);
            c.drawRoundRect(t, r + i * dp, r + i * dp, pt);
        }
    }

    // ---------- bolla che si stacca ----------

    private float bx() {
        float from = s.right - base / 2f, to = s.right + 8 * dp + base / 2f;
        return from + (to - from) * split.value;
    }

    /** Finché è vicina un collo la tiene attaccata, sempre più sottile: poi si strappa. */
    private void bubble(Canvas c, float q, float r) {
        float x = bx(), R = base / 2f * (0.72f + 0.28f * clamp(split.value));
        path.addCircle(x, cy, R, Path.Direction.CW);
        float gap = x - R - s.right, max = 6.5f * dp;
        if (gap > -R * 1.6f && gap < max) {
            float k = clamp(1 - Math.max(0, gap) / max), y1 = base / 2f * 0.80f, y2 = R * 0.80f, x1 = s.right - base * 0.22f, x2 = x - R * 0.55f, mid = Math.min(y1, y2) * k * 0.92f;
            path.moveTo(x1, cy - y1);
            path.quadTo((x1 + x2) / 2, cy - mid, x2, cy - y2);
            path.lineTo(x2, cy + y2);
            path.quadTo((x1 + x2) / 2, cy + mid, x1, cy + y1);
            path.close();
        }
    }

    private void bubbleIcon(Canvas c, float q) {
        float k = clamp((split.value - 0.25f) / 0.6f), x = bx(), z = (base - 12 * dp) * (0.6f + 0.4f * k);
        if (b.part >= 0) {
            pt.setStyle(Paint.Style.STROKE);
            pt.setStrokeWidth(2.4f * dp);
            pt.setStrokeCap(Paint.Cap.ROUND);
            t.set(x - base / 2f + 4 * dp, cy - base / 2f + 4 * dp, x + base / 2f - 4 * dp, cy + base / 2f - 4 * dp);
            pt.setColor(Theme.alpha(fg(q), 0.2f * k));
            c.drawArc(t, 0, 360, false, pt);
            pt.setColor(Theme.alpha(accent(q), k));
            c.drawArc(t, -90, 360 * b.part, false, pt);
            pt.setStyle(Paint.Style.FILL);
            z *= 0.7f;
        }
        mark(c, b, x, cy, z, 0f, q, k);
    }

    // ---------- icona o copertina, che viaggia tra i tre aspetti ----------

    private float leadOpen() {
        return a.kind == IsolaItem.MEDIA ? 68 * dp : 48 * dp;
    }

    private void lead(Canvas c, float q, float o, float p, float in) {
        float z0 = base - 12 * dp, x0 = s.left + 7 * dp + z0 / 2, y0 = cy;
        float z1 = 42 * dp, x1 = s.left + 16 * dp + z1 / 2, y1 = s.top + base + 24 * dp;
        float z2 = leadOpen(), x2 = s.left + 18 * dp + z2 / 2, y2 = s.top + base + 8 * dp + z2 / 2;
        float P = clamp(peek.value);
        float z = mix(mix(z0, z1, P), z2, open.value), x = mix(mix(x0, x1, P), x2, open.value), y = mix(mix(y0, y1, P), y2, open.value);
        mark(c, a, x, y, z * (0.55f + 0.45f * show.value) * (1 + 0.05f * pulse.value), Math.max(P, o), q, in);
    }

    /** big = 0 da piccola (solo il simbolo), 1 da grande (simbolo su una forma piena che gira quando arriva qualcosa). */
    private void mark(Canvas c, IsolaItem i, float x, float y, float z, float big, float q, float alpha) {
        if (alpha <= 0.01f) return;
        Bitmap pic = i.cover;
        if (pic != null) {
            float r = z * mix(0.5f, 0.28f, big);
            BitmapShader sh = new BitmapShader(pic, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            float k = Math.max(z / pic.getWidth(), z / pic.getHeight());
            Matrix m = new Matrix();
            m.setScale(k, k);
            m.postTranslate(x - pic.getWidth() * k / 2, y - pic.getHeight() * k / 2);
            sh.setLocalMatrix(m);
            pt.setColor(0xFF000000);
            pt.setAlpha(Math.round(255 * alpha));
            pt.setFilterBitmap(true);
            pt.setShader(sh);
            t.set(x - z / 2, y - z / 2, x + z / 2, y + z / 2);
            c.drawRoundRect(t, r, r, pt);
            pt.setShader(null);
            pt.setAlpha(255);
            return;
        }
        int acc = i.tint != 0 ? i.tint : accent(q), on = i.tint != 0 ? 0xFFFFFFFF : onAccent(q);
        if (big > 0.02f) {
            pt.setColor(Theme.alpha(acc, alpha * clamp(big * 2)));
            c.save();
            c.rotate(pulse.value * 40f + big * 30f, x, y);
            c.drawPath(cookie(x, y, z / 2), pt);
            c.restore();
        }
        int col = Theme.blend(acc, on, clamp(big * 2 - 0.4f));
        float iz = z * mix(0.92f, 0.56f, big);
        Drawable d = i.note == null || i.kind == IsolaItem.TIMER || i.kind == IsolaItem.CALL ? null : i.kind == IsolaItem.NAV && i.note.large != null ? i.note.large : i.note.small;
        if (d == null) {
            Symbols.draw(c, i.icon, x, y, iz, pt, Theme.alpha(col, alpha), true);
            return;
        }
        int e = Math.round(iz / 2);
        d.setBounds(Math.round(x) - e, Math.round(y) - e, Math.round(x) + e, Math.round(y) + e);
        d.setTint(col);
        d.setAlpha(Math.round(255 * alpha));
        d.draw(c);
    }

    private final Path cookie = new Path();

    /** Forma "biscotto" di Material 3 Expressive, a dodici onde. */
    private Path cookie(float x, float y, float r) {
        cookie.rewind();
        for (int i = 0; i <= 96; i++) {
            double g = i / 96.0 * Math.PI * 2, k = r * (0.93 + 0.07 * Math.cos(12 * g));
            float px = x + (float) (Math.cos(g) * k), py = y + (float) (Math.sin(g) * k);
            if (i == 0) cookie.moveTo(px, py);
            else cookie.lineTo(px, py);
        }
        cookie.close();
        return cookie;
    }

    // ---------- piccola ----------

    private void compact(Canvas c, float q, float al) {
        if (al <= 0.01f) return;
        if (a.kind == IsolaItem.MEDIA) {
            bars(c, s.right - 10 * dp - 10 * dp, cy, 18 * dp, accent(q), al);
            return;
        }
        String x = a.trail(System.currentTimeMillis());
        if (x.isEmpty()) return;
        font(th.labelFace, 13);
        rolling(c, x, s.right - 11 * dp - trailW(a), cy + 4.6f * dp, a.tint != 0 ? a.tint : fg(q), al);
    }

    /** Barre della musica: si muovono solo mentre suona e, se si vuole, si fermano dopo qualche secondo. */
    private void bars(Canvas c, float x, float y, float z, int color, float al) {
        float ph = SystemClock.uptimeMillis() / 1000f, k = wave.value;
        pt.setColor(Theme.alpha(color, al));
        for (int i = 0; i < 4; i++) {
            float v = resting() ? 0.35f + 0.2f * (i % 2) : 0.3f + 0.7f * Math.abs((float) (Math.sin(ph * (3.1 + i * 1.3) + i * 1.7) * Math.cos(ph * 1.7 + i)));
            float hh = z * mix(0.18f, v, k) / 2, bx = x + (i - 1.5f) * z * 0.29f;
            t.set(bx - 1.6f * dp, y - hh, bx + 1.6f * dp, y + hh);
            c.drawRoundRect(t, 1.6f * dp, 1.6f * dp, pt);
        }
    }

    private boolean resting() {
        return still && stage != OPEN && SystemClock.uptimeMillis() - touched > 8000;
    }

    // ---------- avviso ----------

    private void peek(Canvas c, float q, float al) {
        float x = s.left + 70 * dp, max = s.right - 18 * dp - x, y = s.top + base + 24 * dp, dy = (1 - al) * 10 * dp;
        boolean two = !a.text.isEmpty();
        font(th.labelFace, 15);
        line(c, a.title, x, y - (two ? 4 * dp : -5 * dp) + dy, max, fg(q), al);
        if (!two) return;
        font(th.bodyFace, 13);
        line(c, a.text.replace('\n', ' '), x, y + 14 * dp + dy, max, dimFg(q), al);
    }

    // ---------- aperta ----------

    private static final class Btn {
        String label;
        int icon;
        /** 0 tonale, 1 principale. */
        int look;
        float weight = 1;
        final RectF r = new RectF();
        Runnable run;
    }

    private final List<Btn> btns = new ArrayList<>();
    private StaticLayout body;
    private Btn down;
    private final Spring squeeze = new Spring(v -> invalidate());
    private boolean seeking;
    private float seekAt;

    private void add(String label, int icon, int look, float weight, Runnable run) {
        Btn k = new Btn();
        k.label = label;
        k.icon = icon;
        k.look = look;
        k.weight = weight;
        k.run = run;
        btns.add(k);
    }

    /** Prepara tasti e testo di ciò che è aperto. */
    private void buttons() {
        btns.clear();
        down = null;
        body = null;
        if (a == null) return;
        final IsolaItem i = a;
        if (i.kind == IsolaItem.MEDIA) {
            add(T.t("Precedente"), 0xe045, 0, 1f, () -> DotNotifications.control(1));
            add(DotNotifications.mPlaying ? T.t("Pausa") : T.t("Riproduci"), DotNotifications.mPlaying ? 0xe034 : 0xe037, 1, 1.5f, () -> DotNotifications.control(2));
            add(T.t("Successivo"), 0xe044, 0, 1f, () -> DotNotifications.control(3));
        } else if (i.kind == IsolaItem.TORCH) {
            add(T.t("Spegni"), 0, 1, 1f, () -> Isola.torchOff(getContext()));
        } else if (i.note != null) {
            int n = 0;
            for (final Notification.Action x : i.note.actions) {
                if (x == null || x.title == null || x.title.length() == 0 || n == 3) continue;
                final boolean reply = ShadeNote.replies(x);
                n++;
                add(x.title.toString(), 0, reply ? 1 : 0, 1f, () -> {
                    if (reply) type(x);
                    else {
                        ShadeNote.fire(getContext(), x.actionIntent);
                        if (i.kind == IsolaItem.NOTE) host.dismiss(i);
                    }
                });
            }
        }
        String long_ = i.kind == IsolaItem.MEDIA ? "" : i.note == null ? i.text : i.note.big.isEmpty() ? i.text : i.note.big;
        if (!long_.isEmpty()) {
            font(th.bodyFace, 14);
            int width = Math.round(openW() - 36 * dp);
            body = StaticLayout.Builder.obtain(long_, 0, long_.length(), new TextPaint(tp), width).setMaxLines(5)
                    .setEllipsize(TextUtils.TruncateAt.END).setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(2 * dp, 1f).build();
        }
    }

    private float openH() {
        float y = base + 8 * dp + leadOpen();
        if (a.kind == IsolaItem.MEDIA) return y + 14 * dp + 30 * dp + 10 * dp + 54 * dp + 16 * dp;
        if (body != null) y += 10 * dp + body.getHeight();
        if (a.part >= 0) y += 22 * dp;
        if (!btns.isEmpty() || typing != null) y += 14 * dp + 46 * dp;
        return y + 18 * dp;
    }

    private void opened(Canvas c, float q, float al) {
        float x = s.left + 18 * dp + leadOpen() + 14 * dp, y = s.top + base + 8 * dp, L = leadOpen(), dy = (1 - al) * -10 * dp, end = s.right - 20 * dp;
        boolean music = a.kind == IsolaItem.MEDIA;
        if (a.when > 0) {
            font(th.numFace, 34);
            String now = a.trail(System.currentTimeMillis());
            float tw = tp.measureText(now.replaceAll("[0-9]", "0"));
            rolling(c, now, end - tw, y + L / 2 + 12 * dp + dy, accent(q), al);
            end -= tw + 12 * dp;
        } else if (!music && !a.trail.isEmpty()) {
            font(th.numFace, 28);
            float tw = tp.measureText(a.trail);
            line(c, a.trail, end - tw, y + L / 2 + 10 * dp + dy, tw + dp, accent(q), al);
            end -= tw + 12 * dp;
        }
        if (music) end -= 26 * dp;
        String top = a.note == null ? "" : a.note.app + (a.kind == IsolaItem.NOTE ? "  ·  " + ShadeNote.ago(a.note.when, System.currentTimeMillis()) : "");
        float mid = y + L / 2 + dy;
        String under = music ? a.text : top;
        font(th.labelFace, music ? 17 : 16);
        line(c, a.title, x, mid + (under.isEmpty() ? 6 * dp : music ? -2 * dp : 16 * dp), end - x, fg(q), al);
        font(th.bodyFace, music ? 14 : 12);
        if (!under.isEmpty()) line(c, under, x, mid + (music ? 18 * dp : -6 * dp), end - x, dimFg(q), al);
        if (music) bars(c, s.right - 32 * dp, mid, 22 * dp, accent(q), al);
        y += L + dy;
        if (body != null) {
            c.save();
            c.translate(s.left + 18 * dp, y + 10 * dp);
            body.getPaint().setColor(Theme.alpha(dimFg(q), al));
            body.draw(c);
            c.restore();
            y += 10 * dp + body.getHeight();
        }
        if (music) {
            y += 14 * dp;
            long d = DotNotifications.duration(), at = DotNotifications.position();
            float f = seeking ? seekAt : d > 0 ? clamp(at / (float) d) : 0f;
            wavy(c, s.left + 20 * dp, s.right - 20 * dp, y + 6 * dp, f, q, al);
            font(th.bodyFace, 11);
            if (d > 0) {
                String z = IsolaItem.clock(d), n = IsolaItem.clock(seeking ? (long) (seekAt * d) : at);
                line(c, n, s.left + 20 * dp, y + 26 * dp, 90 * dp, dimFg(q), al);
                line(c, z, s.right - 20 * dp - tp.measureText(z), y + 26 * dp, 90 * dp, dimFg(q), al);
            }
            y += 30 * dp + 10 * dp;
            row(c, y, 54 * dp, q, al);
        } else {
            if (a.part >= 0) {
                wavy(c, s.left + 20 * dp, s.right - 20 * dp, y + 16 * dp, a.part, q, al);
                y += 22 * dp;
            }
            if (typing == null) row(c, y + 14 * dp, 46 * dp, q, al);
        }
    }

    /**
     * Tasti collegati di Material 3 Expressive: gli angoli interni sono stretti, quello premuto si allarga
     * e diventa più tondo mentre i vicini gli fanno posto.
     */
    private void row(Canvas c, float y, float hh, float q, float al) {
        if (btns.isEmpty()) return;
        float gap = 4 * dp, x = s.left + 16 * dp, wide = s.width() - 32 * dp - gap * (btns.size() - 1), sum = 0;
        for (Btn k : btns) sum += k.weight * (k == down ? 1 + 0.16f * squeeze.value : 1f);
        for (int i = 0; i < btns.size(); i++) {
            Btn k = btns.get(i);
            float ww = wide * k.weight * (k == down ? 1 + 0.16f * squeeze.value : 1f) / sum;
            k.r.set(x, y, x + ww, y + hh);
            boolean playing = a.kind == IsolaItem.MEDIA && k.look == 1 && DotNotifications.mPlaying;
            float outer = hh / 2, inner = mix(playing ? 14 * dp : 8 * dp, outer, k == down ? squeeze.value : k.look == 1 && !playing ? 1f : 0f);
            float ra = i == 0 && !playing ? outer : inner, rb = i == btns.size() - 1 && !playing ? outer : inner;
            pt.setStyle(Paint.Style.FILL);
            pt.setColor(Theme.alpha(k.look == 1 ? accent(q) : tonal(q), al));
            pill.rewind();
            pill.addRoundRect(k.r, new float[]{ra, ra, rb, rb, rb, rb, ra, ra}, Path.Direction.CW);
            c.drawPath(pill, pt);
            int f = Theme.alpha(k.look == 1 ? onAccent(q) : onTonal(q), al);
            if (k.icon != 0) Symbols.draw(c, k.icon, k.r.centerX(), k.r.centerY(), 28 * dp, pt, f, true);
            else {
                font(th.labelFace, 14);
                float tw = Math.min(tp.measureText(k.label), ww - 20 * dp);
                line(c, k.label, k.r.centerX() - tw / 2, k.r.centerY() + 5 * dp, tw + dp, f, 1f);
            }
            x += ww + gap;
        }
    }

    private final Path pill = new Path(), sine = new Path();
    private float barY, barL, barR;

    /** Avanzamento ondulato: la parte fatta ondeggia finché qualcosa va avanti e si distende quando è fermo. */
    private void wavy(Canvas c, float l, float r, float y, float f, float q, float al) {
        barY = y;
        barL = l;
        barR = r;
        float x = l + (r - l) * f, amp = 3f * dp * (a.kind == IsolaItem.MEDIA ? wave.value : 1f) * (seeking ? 0f : 1f), len = 30 * dp;
        double ph = SystemClock.uptimeMillis() / 1000.0 * 3.2;
        pt.setStyle(Paint.Style.STROKE);
        pt.setStrokeCap(Paint.Cap.ROUND);
        pt.setStrokeWidth(4 * dp);
        pt.setColor(Theme.alpha(fg(q), 0.16f * al));
        if (x + 8 * dp < r) c.drawLine(x + 8 * dp, y, r, y, pt);
        sine.rewind();
        for (float k = l; ; k += 3 * dp) {
            float e = Math.min(k, x), edge = clamp(Math.min(e - l, x - e) / (14 * dp));
            float yy = y + (float) Math.sin((e - l) / len * Math.PI * 2 - ph) * amp * edge;
            if (k == l) sine.moveTo(e, yy);
            else sine.lineTo(e, yy);
            if (k >= x) break;
        }
        pt.setColor(Theme.alpha(accent(q), al));
        c.drawPath(sine, pt);
        pt.setStyle(Paint.Style.FILL);
        if (a.kind == IsolaItem.MEDIA) {
            t.set(x - 2 * dp, y - 9 * dp, x + 2 * dp, y + 9 * dp);
            c.drawRoundRect(t, 2 * dp, 2 * dp, pt);
        }
    }

    /** Chi si muove da solo (musica, onde) chiede il prossimo fotogramma; tutto il resto lo fanno le molle. */
    private void animate(float o) {
        boolean music = a.kind == IsolaItem.MEDIA && wave.value > 0.01f && !resting();
        if (o > 0.3f && (music || a.part >= 0)) postInvalidateOnAnimation();
        else if (music && stage == COMPACT) postInvalidateDelayed(33);
    }

    // ---------- risposta ----------

    private EditText typing;

    boolean typing() {
        return typing != null;
    }

    private void type(Notification.Action x) {
        if (typing != null) return;
        final IsolaItem i = a;
        float q = hue();
        typing = new EditText(getContext());
        typing.setHint(x.title);
        typing.setHintTextColor(dimFg(q));
        typing.setTextColor(fg(q));
        typing.setTypeface(th.bodyFace);
        typing.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        typing.setSingleLine(true);
        typing.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        typing.setImeOptions(EditorInfo.IME_ACTION_SEND);
        typing.setPadding(Math.round(18 * dp), 0, Math.round(18 * dp), 0);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(tonal(q));
        g.setCornerRadius(23 * dp);
        typing.setBackground(g);
        typing.setOnEditorActionListener((v, id, e) -> {
            String s = typing == null ? "" : typing.getText().toString();
            if (s.trim().isEmpty()) return true;
            boolean ok = DotNotifications.reply(getContext(), x, s);
            host.buzz(ok);
            if (ok && i.kind == IsolaItem.NOTE) host.dismiss(i);
            else if (!ok) android.widget.Toast.makeText(getContext(), T.t("Risposta non inviata: apri l'app"), android.widget.Toast.LENGTH_SHORT).show();
            endTyping();
            return true;
        });
        LayoutParams lp = new LayoutParams(Math.round(openW() - 32 * dp), Math.round(46 * dp));
        lp.leftMargin = Math.round(left(openW()) + 16 * dp);
        lp.topMargin = Math.round(top(base) + openH() - 18 * dp - 46 * dp);
        addView(typing, lp);
        host.typing(true);
        invalidate();
        typing.requestFocus();
        typing.postDelayed(() -> {
            InputMethodManager im = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
            if (im != null && typing != null) im.showSoftInput(typing, 0);
        }, 120);
    }

    void endTyping() {
        if (typing == null) return;
        InputMethodManager im = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (im != null) im.hideSoftInputFromWindow(getWindowToken(), 0);
        removeView(typing);
        typing = null;
        host.typing(false);
        invalidate();
    }

    // ---------- dito ----------

    private float x0, y0;
    private int mode; // 0 niente ancora, 1 su o giù, 2 di lato, 3 cursore, 4 già usato
    private VelocityTracker vt;
    private final Runnable hold = this::held;

    private void held() {
        if (mode != 0 || a == null) return;
        mode = 4;
        host.buzz(true);
        host.open(onBubble() ? b : a);
    }

    private boolean onBubble() {
        return stage == COMPACT && b != null && split.value > 0.5f && x0 > s.right + 2 * dp;
    }

    /** Coordinate dello schermo: la finestra che riceve il dito è un'altra e cambia misura. */
    boolean touch(MotionEvent e, float x, float y) {
        touched = SystemClock.uptimeMillis();
        int slop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                x0 = x;
                y0 = y;
                mode = 0;
                if (vt != null) vt.recycle();
                vt = VelocityTracker.obtain();
                track(e, x, y);
                down = null;
                if (stage == OPEN) for (Btn k : btns) if (k.r.contains(x, y)) down = k;
                if (down != null) squeeze.tune(700f, 0.7f, 0.01f).to(1f, null);
                else {
                    press.tune(600f, 0.8f, 0.01f).to(1f, null);
                    if (stage == OPEN && a.kind == IsolaItem.MEDIA && Math.abs(y - barY) < 18 * dp && DotNotifications.duration() > 0) mode = 3;
                    else postDelayed(hold, 420);
                }
                host.buzz(false);
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                track(e, x, y);
                float dx = x - x0, dy = y - y0;
                if (mode == 3) {
                    if (!seeking && Math.abs(dx) < slop) return true;
                    seeking = true;
                    seekAt = clamp((x - barL) / Math.max(1, barR - barL));
                    invalidate();
                    return true;
                }
                if (mode == 0 && Math.hypot(dx, dy) > slop) {
                    removeCallbacks(hold);
                    if (down != null) {
                        squeeze.to(0f, null);
                        mode = Math.abs(dy) > Math.abs(dx) ? 1 : 4;
                    } else mode = Math.abs(dy) > Math.abs(dx) ? 1 : 2;
                }
                if (mode == 2) {
                    slide.stop();
                    slide.value = Spring.rubber(dx, 90 * dp);
                    invalidate();
                } else if (mode == 1) scrub(dy);
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                removeCallbacks(hold);
                track(e, x, y);
                float vx = 0, vy = 0;
                if (vt != null) {
                    vt.computeCurrentVelocity(1000);
                    vx = vt.getXVelocity();
                    vy = vt.getYVelocity();
                    vt.recycle();
                    vt = null;
                }
                press.tune(380f, 0.5f, 0.01f).to(0f, null);
                squeeze.tune(420f, 0.55f, 0.01f).to(0f, null);
                boolean ok = e.getActionMasked() == MotionEvent.ACTION_UP;
                // un gesto veloce può arrivare tutto insieme al rilascio: conta la strada fatta
                if (mode == 0 && Math.hypot(x - x0, y - y0) > slop) mode = down != null ? 4 : Math.abs(y - y0) > Math.abs(x - x0) ? 1 : 2;
                if (mode == 3) {
                    float f = seeking ? seekAt : clamp((x - barL) / Math.max(1, barR - barL));
                    seeking = false;
                    if (ok) DotNotifications.seek((long) (f * DotNotifications.duration()));
                } else if (mode == 0 && ok) click();
                else if (mode == 1) release(y - y0, vy, ok);
                else if (mode == 2) {
                    boolean away = ok && (Math.abs(x - x0) > 56 * dp || Math.abs(vx) > 700 * dp);
                    slide.velocity = vx * 0.3f;
                    slide.tune(420f, 0.6f, 0.4f).to(0f, null);
                    if (away && stage != OPEN) {
                        host.buzz(true);
                        host.dismiss(a);
                    }
                }
                mode = 4;
                invalidate();
                return true;
            default:
                return true;
        }
    }

    private void track(MotionEvent e, float x, float y) {
        if (vt == null) return;
        MotionEvent m = MotionEvent.obtain(e);
        m.setLocation(x, y);
        vt.addMovement(m);
        m.recycle();
    }

    private void click() {
        if (down != null) {
            down.run.run();
            return;
        }
        if (onBubble()) {
            host.open(null); // scambia: la bolla diventa l'isola
            return;
        }
        if (stage == OPEN) {
            if (a.kind == IsolaItem.MEDIA || a.note != null) host.open(a);
            else go(COMPACT);
        } else if (a.kind == IsolaItem.CHARGE || a.kind == IsolaItem.RINGER) { // niente da aprire: scuote la testa
            slide.velocity = 900 * dp;
            slide.tune(700f, 0.35f, 0.4f).to(0f, null);
        } else go(OPEN);
    }

    /** Aperta e tirata in su si richiude sotto il dito; in giù si allunga con resistenza. */
    private void scrub(float dy) {
        if (stage == OPEN) {
            float full = targetH(), k = clamp(-dy / Math.max(1, full - base));
            w.stop();
            h.stop();
            open.stop();
            h.value = dy > 0 ? full + Spring.rubber(dy, 60 * dp) : mix(full, base, k);
            w.value = dy > 0 ? targetW() + Spring.rubber(dy, 14 * dp) : mix(targetW(), compactW(), k * k);
            open.value = 1 - k;
        } else {
            h.stop();
            h.value = targetH() + (dy > 0 ? Spring.rubber(dy, 26 * dp) : -Spring.rubber(-dy, 6 * dp));
        }
        invalidate();
    }

    private void release(float dy, float vy, boolean ok) {
        if (stage == OPEN) {
            boolean shut = ok && (vy < -500 * dp || dy < -60 * dp && vy < 300 * dp);
            if (shut) go(COMPACT, vy * 0.5f);
            else {
                h.velocity = vy * 0.5f;
                w.tune(430f, 0.74f, 0.4f).to(targetW(), null);
                h.tune(300f, 0.66f, 0.4f).to(targetH(), null);
                open.tune(420f, 1f, 0.004f).to(1f, null);
            }
        } else if (ok && dy > 20 * dp && a.kind != IsolaItem.CHARGE && a.kind != IsolaItem.RINGER) go(OPEN, Math.max(0, vy) * 0.4f);
        else if (ok && dy < -8 * dp && stage == PEEK) go(COMPACT, vy * 0.3f);
        else h.tune(420f, 0.55f, 0.4f).to(targetH(), null);
    }

    @Override
    @SuppressLint("ClickableViewAccessibility") // riceve il dito solo mentre si scrive una risposta
    public boolean onTouchEvent(MotionEvent e) {
        return touch(e, e.getX(), e.getY());
    }

    void stop() {
        removeCallbacks(hold);
        for (Spring k : new Spring[]{w, h, open, peek, split, press, slide, pulse, wave, show, digits, squeeze}) k.stop();
    }

    long touched() {
        return touched;
    }

    // ---------- aiuti ----------

    private void font(Typeface f, float sp) {
        tp.setTypeface(f);
        tp.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, getResources().getDisplayMetrics()));
    }

    private void line(Canvas c, String x, float l, float y, float max, int color, float al) {
        if (max <= 0) return;
        tp.setColor(al >= 1f ? color : Theme.alpha(color, clamp(al)));
        c.drawText(TextUtils.ellipsize(x, tp, max, TextUtils.TruncateAt.END).toString(), l, y, tp);
    }

    private static float clamp(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    private static float mix(float a, float b, float k) {
        return a + (b - a) * k;
    }
}
