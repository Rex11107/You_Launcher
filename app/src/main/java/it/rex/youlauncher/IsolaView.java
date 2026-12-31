package it.rex.youlauncher;

import android.annotation.SuppressLint;
import android.app.Notification;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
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

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * L'isola: una sola superficie attorno alla fotocamera che cambia forma con le molle, più due bolle che se ne staccano.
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

        /** La bolla toccata diventa l'isola. */
        void swap(IsolaItem i);

        void buzz(boolean strong);
    }

    /** Scelte dell'utente, lette una volta. I nomi delle preferenze sono in KEYS: valgono anche per gli stili salvati. */
    static final class Look {
        /** 0 nera, 1 nera che prende il colore del tema aprendosi, 2 sempre del tema, 3 nera con una luce del colore di ciò che mostra. */
        int style = 3;
        /** Tasti della musica: 0 collegati, 1 a biscotto. */
        int keys;
        boolean still = true, glow = true;
        /** Misure in dp: aperta, altezza e lati in più da piccola, angoli da aperta, distanza delle bolle. */
        int wide = 420, tall, side, round = 38, gap = 8;
        /** Percentuali: angoli da piccola, testi, opacità, luce, alone, velocità, rimbalzo. */
        int roundC = 100, text = 100, alpha = 100, light = 100, halo = 100, speed = 100, bounce = 100;
        /** Colore di icone e testi: 0 dell'app o della copertina, 1 del tema, 2 scelto. */
        int ink, inkColor;
        /** Colore del fondo al posto del nero; 0 = nero. */
        int back;
        /** Bordo: spessore 0–3 e colore (0 d'accento, 1 chiaro). */
        int edge, edgeInk;
        /** Accanto alla musica: 0 barre, 1 onda, 2 tempo che manca, 3 titolo, 4 niente. Copertina: 0 tonda, 1 quadrata, 2 a biscotto. */
        int music, cover;
        /** 0 icone vere delle app, 1 simboli colorati. */
        int icons;
        /** Testata: 0 ai lati della fotocamera, 1 sotto. Avvisi: 0 una riga, 1 con il messaggio sotto. */
        int head, rows;
        /** Grandezza delle icone accanto alla fotocamera, in percentuale. */
        int icon = ICON;
        static final int ICON = 84;

        static final String[] KEYS = {"isolaIcon", "isolaHead", "isolaRows", "isolaStyle", "isolaKeys", "isolaGlow", "isolaOpenW", "isolaTall", "isolaSideW", "isolaRound", "isolaGap", "isolaRoundC", "isolaText",
                "isolaAlpha", "isolaLight", "isolaHalo", "isolaSpeed", "isolaBounce", "isolaInk", "isolaInkColor", "isolaBack", "isolaEdge", "isolaEdgeInk", "isolaMusic", "isolaCover", "isolaIcons"};

        static Look of(SharedPreferences p) {
            Look l = new Look();
            l.style = p.getInt("isolaStyle", 3);
            l.keys = p.getInt("isolaKeys", 0);
            l.still = p.getBoolean("isolaStill", true);
            l.glow = p.getBoolean("isolaGlow", true);
            int w = p.getInt("isolaWide", 2); // la scelta a tre della 1.0.58
            l.wide = in(p, "isolaOpenW", w == 0 ? 312 : w == 1 ? 352 : 420, 280, 480);
            l.tall = in(p, "isolaTall", 0, -4, 16);
            l.side = in(p, "isolaSideW", 0, 0, 60);
            l.round = in(p, "isolaRound", 38, 8, 48);
            l.gap = in(p, "isolaGap", 8, 3, 28);
            l.roundC = in(p, "isolaRoundC", 100, 20, 100);
            l.text = in(p, "isolaText", 100, 85, 125);
            l.alpha = in(p, "isolaAlpha", 100, 50, 100);
            l.light = in(p, "isolaLight", 100, 0, 100);
            l.halo = in(p, "isolaHalo", 100, 30, 200);
            l.speed = in(p, "isolaSpeed", 100, 50, 200);
            l.bounce = in(p, "isolaBounce", 100, 0, 200);
            l.ink = in(p, "isolaInk", 0, 0, 2);
            l.inkColor = p.getInt("isolaInkColor", 0xFF7C5CFF);
            l.back = p.getInt("isolaBack", 0);
            l.edge = in(p, "isolaEdge", 0, 0, 3);
            l.edgeInk = in(p, "isolaEdgeInk", 0, 0, 1);
            l.music = in(p, "isolaMusic", 0, 0, 4);
            l.cover = in(p, "isolaCover", 0, 0, 2);
            l.icons = in(p, "isolaIcons", 0, 0, 1);
            l.head = in(p, "isolaHead", 0, 0, 1);
            l.icon = in(p, "isolaIcon", ICON, 55, 110);
            l.rows = in(p, "isolaRows", 0, 0, 1);
            return l;
        }

        private static int in(SharedPreferences p, String key, int def, int lo, int hi) {
            return Math.max(lo, Math.min(hi, p.getInt(key, def)));
        }
    }

    /** Anteprima nelle impostazioni: contenuti finti, niente musica vera e niente tocchi. */
    boolean sample;

    private final Host host;
    private final Theme th;
    private final SharedPreferences prefs;
    private final Look look;
    private final float dp;
    /** Fotocamera: centro e raggio. */
    private final float cx, cy, cr;
    private final float base;

    private int stage = HIDDEN;
    /** Al centro, bolla a destra, bolla a sinistra. */
    private IsolaItem a, b, d;
    private final Spring w = new Spring(v -> invalidate()), h = new Spring(v -> invalidate()), open = new Spring(v -> invalidate()),
            peek = new Spring(v -> invalidate()), dock = new Spring(v -> invalidate()), split = new Spring(v -> invalidate()), split2 = new Spring(v -> invalidate()), press = new Spring(v -> invalidate()),
            slide = new Spring(v -> invalidate()), pulse = new Spring(v -> invalidate()), wave = new Spring(v -> invalidate()), show = new Spring(v -> invalidate()),
            halo = new Spring(v -> invalidate()), turn = new Spring(v -> invalidate());
    private final Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF s = new RectF(), t = new RectF();
    private final Path path = new Path();

    IsolaView(Context c, Theme th, SharedPreferences prefs, Look look, Host host, float cx, float cy, float cr) {
        super(c);
        this.host = host;
        this.th = th;
        this.prefs = prefs;
        this.look = look;
        this.cx = cx;
        this.cy = cy;
        this.cr = cr;
        card = Theme.blend(0xFF000000 | th.sheetBg, 0xFF000000 | th.tileAlt, th.light ? 0.45f : 0.38f);
        boolean same = prefs.getInt("isolaBarOwn", 0) == 0;
        // la home segna com'è il suo widget più rappresentativo: colore già mescolato allo sfondo, accento e carattere
        int seen = same ? prefs.getInt("isolaBarSeen", 0) : 0, acc = prefs.getInt("isolaBarSeenAcc", 0);
        wear = !same ? th.palette : seen == 0 || acc == 0 ? WidgetTile.palette(c, th, prefs.getString("widgetColor", ""))
                : Palette.hueGap(acc, th.palette.tone(Palette.A1, 40)) < 25f ? th.palette : Palette.from(acc);
        face = prefs.getInt("isolaBarFont", same ? 0 : 1) == 0 ? Fonts.face(c, prefs.getString("isolaBarSeenFont", prefs.getString("widgetFont", ""))) : null;
        cloth = cloth(seen != 0 ? seen : wear.tone(Palette.A2, th.light ? 90 : 24), prefs.getInt("isolaBarShade", 0));
        float l = Palette.lstar(cloth);
        pastel = l > 54;
        deep = 0xFF000000 | Palette.relight(cloth, pastel ? Math.min(97, l + 9) : Math.max(6, l - 13));
        Symbols.init(c);
        dp = getResources().getDisplayMetrics().density;
        base = Math.max(cr * 2 + 6 * dp, Math.max(cr * 2 + 12 * dp, 34 * dp) + look.tall * dp);
        w.value = h.value = cr * 2;
        setWillNotDraw(false);
        setDefaultFocusHighlightEnabled(false);
    }

    // ---------- misure ----------

    private int W() {
        return getResources().getDisplayMetrics().widthPixels;
    }

    private float openW() {
        return rolls() ? W() : Math.min(W() - 16 * dp, look.wide * dp);
    }

    /** Lato delle icone sulla riga della fotocamera; il centro non cambia mai, così restano concentriche agli angoli. */
    private float ic() {
        return (base - 12 * dp) * look.icon / 100f;
    }

    /** Distanza dal bordo del centro di un'icona: o = quanto è aperta. */
    private float inset(float o) {
        return base / 2f + mix(1, 9, o) * dp;
    }

    /** Lato della parte a sinistra e a destra della fotocamera, uguali: così resta centrata. */
    private float compactW() {
        if (a == null || a.kind == IsolaItem.PANEL) return cr * 2;
        if (bar != null) return barW();
        float side = Math.max(base - 12 * dp, trailW(a)) + (10 + look.side) * dp;
        return 2 * (cr + 7 * dp + side);
    }

    private float trailW(IsolaItem i) {
        if (i.kind == IsolaItem.MEDIA && look.music < 2) return (look.music == 0 ? 20 : 26) * dp;
        String x = trail(i);
        if (x.isEmpty()) return 0;
        font(th.labelFace, 13);
        return tp.measureText(x.replaceAll("[0-9]", "0"));
    }

    /** Testo accanto da piccola; per la musica è una scelta. */
    private String trail(IsolaItem i) {
        if (i.kind != IsolaItem.MEDIA) return i.trail(System.currentTimeMillis());
        if (look.music == 2) return duration() > 0 ? "-" + IsolaItem.clock(Math.max(0, duration() - position())) : "";
        return look.music == 3 ? i.title.length() > 14 ? i.title.substring(0, 13).trim() + "…" : i.title : "";
    }

    private boolean playing() {
        return sample || DotNotifications.mPlaying;
    }

    private long duration() {
        return sample ? 214000 : DotNotifications.duration();
    }

    private long position() {
        return sample ? 81000 : DotNotifications.position();
    }

    /** Tutto ai lati della fotocamera: icona e nome a sinistra, stato, persona o numeri a destra. */
    private boolean rail() {
        return look.head == 0;
    }

    /** L'avviso occupa solo la riga della fotocamera. */
    private boolean flat() {
        return a.line() || rail() && (look.rows == 0 || words().isEmpty());
    }

    /** Il messaggio, su una riga. */
    private String words() {
        return a.kind == IsolaItem.NOTE && a.code.isEmpty() ? a.text.replace('\n', ' ').trim() : "";
    }

    private String app() {
        return a.note == null || a.note.app.isEmpty() ? a.title : a.note.app;
    }

    /** Chi scrive; vuoto se il titolo ripete solo il nome dell'app. */
    private String who() {
        return a.title.equals(app()) ? "" : a.title;
    }

    /** Cosa va a sinistra della fotocamera, accanto all'icona. */
    private String leftText() {
        return a.kind == IsolaItem.NOTE || a.kind == IsolaItem.PROGRESS || a.kind == IsolaItem.NAV && !a.trail.isEmpty() ? app() : a.title;
    }

    /** E cosa a destra: chi scrive, il codice, la distanza, il tempo, l'artista. */
    private String rightText() {
        if (a.line()) return a.state;
        switch (a.kind) {
            case IsolaItem.NOTE: return !a.code.isEmpty() ? a.code : !who().isEmpty() ? who() : look.rows == 0 ? words() : "";
            case IsolaItem.MEDIA: return a.text;
            case IsolaItem.CALL: return a.ringing ? T.t("Sta chiamando") : a.trail(System.currentTimeMillis());
            default: return a.trail(System.currentTimeMillis());
        }
    }

    private boolean number() {
        return a.kind == IsolaItem.TIMER || a.kind == IsolaItem.NAV || a.kind == IsolaItem.PROGRESS || a.kind == IsolaItem.CALL && !a.ringing || a.kind == IsolaItem.NOTE && !a.code.isEmpty();
    }

    private boolean faced() {
        return a.kind == IsolaItem.NOTE && a.face != null && (a.code.isEmpty() || stage == OPEN);
    }

    /** Avviso su una riga, con lo stesso spazio ai due lati: la fotocamera resta al centro. */
    private float lineW() {
        font(th.labelFace, 14);
        float l = inset(0) + ic() / 2 + 8 * dp + tp.measureText(leftText()), r = 16 * dp + tp.measureText(rightText()) + (a.kind == IsolaItem.CHARGE ? 32 * dp : faced() ? inset(0) + ic() / 2 - 9 * dp : 0);
        return Math.min(openW(), 2 * (cr + 10 * dp + Math.max(l, r)));
    }

    private float targetW() {
        return stage == HIDDEN ? cr * 2 : docked(stage) ? docks() : stage == COMPACT ? compactW() : stage == PEEK ? (flat() ? lineW() : rail() ? Math.min(openW(), Math.max(lineW(), 300 * dp)) : Math.min(openW(), 360 * dp)) : openW();
    }

    private float targetH() {
        return stage == HIDDEN ? cr * 2 : stage == COMPACT || stage == PEEK && flat() ? base : stage == PEEK ? base + (rail() ? 28 : 58) * dp : openH();
    }

    private float left(float width) {
        float m = 8 * dp * (1 - clamp(dock.value));
        return Math.max(m, Math.min(W() - m - width, cx - width / 2f));
    }

    private float top(float height) {
        return cy - Math.min(height, base) / 2f;
    }

    // ---------- fascia: attaccata al bordo in alto, larga quanto lo schermo ----------

    /** Misure scelte per la fascia: restano anche mentre si stacca, quando bar non c'è già più. */
    private float edgeDp = 12, tallDp = 5, curve = 100, size = 100, gapDp = 9;
    private int fill;

    /** Aperta non si stacca: è la fascia stessa che si allunga verso il basso. */
    private boolean rolls() {
        return band() && bar.stay && rail();
    }

    /** Da dove parte il contenuto: il bordo della forma staccata, anche quando la fascia arriva più su. */
    private float oy;

    private boolean docked(int st) {
        return st == COMPACT ? band() : st != HIDDEN && rolls();
    }

    private float docks() {
        if (a.kind != IsolaItem.PANEL) barW(); // decide anche quali elementi ci stanno
        return W();
    }

    private float u() {
        return dp * size / 100f;
    }

    private float gap() {
        return gapDp * dp;
    }

    /** Caratteri degli elementi della barra: la loro grandezza non dipende dai testi dell'isola, e con i testi grandi di Android crescono finché ci stanno. */
    private void small(Typeface f, float sp) {
        tp.setTypeface(fill == 1 && face != null ? face : f);
        tp.setTextSize(sp * u() * Math.max(0.85f, Math.min(1.12f, getResources().getConfiguration().fontScale)));
    }

    /** Riga di base che mette a metà altezza numeri e maiuscole del carattere scelto. */
    private float mid() {
        return cy + tp.getTextSize() * 0.355f;
    }

    private boolean band() {
        return bar != null && bar.band;
    }

    /** Quanto il contenuto sta lontano dagli angoli dello schermo. */
    private float edge() {
        return mix(edgeDp, 3, clamp(open.value)) * dp * clamp(dock.value); // aperta si allinea a ciò che c'è sotto
    }

    private float lx() {
        return s.left + edge();
    }

    /** Dove finisce lo stato di ciò che è in corso: nella fascia dopo c'è l'icona della seconda attività. */
    private float rx() {
        return s.right - edge() - (band() && second ? (ic() + 8 * dp) * clamp(dock.value) : 0);
    }

    /** Nella fascia non c'è posto per le bolle fuori: le altre attività sono icone dentro. */
    private float inner(int side) {
        return side > 0 ? s.right - edge() - inset(0) : lx() + inset(0) + ic() + 6 * dp;
    }

    /** La sagoma: da staccata un rettangolo tondo; da fascia esce dal bordo in alto e sotto ha due curve larghe. */
    private void shape(Path p, float r, float grow) {
        float k = clamp(dock.value);
        t.set(s.left - grow, s.top - grow, s.right + grow, s.bottom + grow);
        r += grow;
        if (k <= 0.001f) {
            p.addRoundRect(t, r, r, Path.Direction.CW);
            return;
        }
        float o = clamp(open.value), up = r * (1 - k), low = Math.min(s.height(), cy + base / 2f + tallDp * dp);
        float sx = mix(r, mix(52 * curve / 100f * dp, look.round * dp, o) + grow, k), sy = mix(r, mix(Math.min(52 * curve / 100f * dp, low * 0.8f * Math.min(1.2f, Math.max(1f, curve / 100f))), look.round * dp, o) + grow, k);
        p.addRoundRect(t, new float[]{up, up, up, up, sx, sy, sx, sy}, Path.Direction.CW);
    }

    /** Superficie di arrivo più le bolle: dove il dito conta. */
    RectF touch() {
        if (docked(stage)) return new RectF(0, 0, W(), top(targetH()) + targetH() + (stage == OPEN ? 5 : tallDp) * dp);
        float tw = targetW(), t0 = top(targetH());
        RectF r = new RectF(left(tw), t0, left(tw) + tw, t0 + targetH());
        if (stage == COMPACT && b != null && second) r.right = Math.min(W(), r.right + look.gap * dp + base);
        if (stage == COMPACT && d != null && third) r.left = Math.max(0, r.left - look.gap * dp - base);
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
    void set(IsolaItem na, IsolaItem nb, IsolaItem nd, boolean news) {
        boolean same = a != null && na != null && a.key.equals(na.key);
        String oldTrail = a == null ? "" : a.trail(System.currentTimeMillis());
        if (na != null) a = na; // se non c'è più niente quello vecchio resta disegnato mentre esce
        boolean hadB = b != null, hadD = d != null;
        if (nb != null) b = nb;
        if (nd != null) d = nd;
        second = nb != null;
        third = nd != null;
        if (typing != null && !same) endTyping();
        over = na == null;
        if (na == null) {
            finger = false;
            mode = 4;
            removeCallbacks(hold);
            removeCallbacks(single);
            press.tune(380f, 1f, 0.01f).to(0f, null);
            go(HIDDEN);
            return;
        }
        if (same && !oldTrail.equals(a.trail(System.currentTimeMillis()))) roll(oldTrail);
        if (!same) {
            was = "";
            more = false;
            sig = "";
            show.stop();
            show.value = stage == HIDDEN ? 0f : 0.35f;
            show.tune(320f, 0.72f, 0.004f).to(1f, null);
        }
        if (news) {
            pulse.velocity = 9f;
            pulse.tune(120f, 0.38f, 0.004f).to(0f, null);
        }
        if (second && !hadB) split.value = 0;
        if (third && !hadD) split2.value = 0;
        wave.tune(120f, 1f, 0.01f).to(playing() ? 1f : 0f, null);
        if (stage == HIDDEN || stage == OPEN && !same) go(a.kind == IsolaItem.PANEL ? OPEN : COMPACT);
        else if (a.kind == IsolaItem.PANEL && stage != OPEN) go(OPEN);
        else {
            boolean changed = buttons();
            // niente di nuovo: rilanciare le molle ogni volta consumerebbe batteria per restare fermi
            if (changed || !same || news || Math.abs(targetW() - w.target) > dp || Math.abs(targetH() - h.target) > dp || (second && !band()) != (split.target > 0.5f) || (third && !band()) != (split2.target > 0.5f) || docked(stage) != (dock.target > 0.5f)) go(stage);
        }
    }

    private boolean second, third, more;
    /** Non c'è più niente da mostrare: finché non arriva altro nessun tocco la può riaprire. */
    private boolean over;
    private long touched;

    void go(int st) {
        go(st, 0);
    }

    /** Cambia aspetto continuando con la velocità che la superficie ha già (vy: quella del dito, px al secondo). */
    private void go(int st, float vy) {
        if (over) st = HIDDEN;
        if (st == COMPACT && a != null && a.kind == IsolaItem.PANEL) { // il pannello rapido non ha una forma piccola: chiuso è chiuso
            if (vy != 0) h.velocity = vy;
            host.dismiss(a);
            return;
        }
        boolean grow = st > stage;
        if (st != stage) touched = SystemClock.uptimeMillis();
        stage = st;
        if (st != OPEN) {
            more = false;
            if (typing != null) endTyping();
        } else buttons();
        if (vy != 0) h.velocity = vy;
        // la larghezza arriva un attimo prima dell'altezza e tutte e due superano di poco l'arrivo: sembra una goccia, non un riquadro
        if (grow || st == OPEN) {
            w.tune(430f * fast(), soft(0.74f), 0.4f).to(targetW(), null);
            h.tune(300f * fast(), soft(0.72f), 0.4f).to(targetH(), null);
        } else {
            w.tune(330f * fast(), soft(0.86f), 0.4f).to(targetW(), st == HIDDEN ? this::out : null);
            h.tune(420f * fast(), soft(0.92f), 0.4f).to(targetH(), null);
        }
        open.tune((grow ? 260f : 420f) * fast(), 1f, 0.004f).to(st == OPEN ? 1f : 0f, null);
        peek.tune(300f, 1f, 0.004f).to(st == PEEK ? 1f : 0f, null);
        dock.tune(docked(st) ? 260f : 420f, docked(st) ? 0.9f : 1f, 0.002f).to(docked(st) ? 1f : 0f, null);
        boolean two = st == COMPACT && second && !band(), tre = st == COMPACT && third && !band();
        split.tune(210f, two ? 0.62f : 1f, 0.004f).to(two ? 1f : 0f, () -> {
            if (!second) b = null;
        });
        split2.tune(190f, tre ? 0.62f : 1f, 0.004f).to(tre ? 1f : 0f, () -> {
            if (!third) d = null;
        });
        // la luce attorno accompagna solo ciò che è appena arrivato
        halo.tune(st == PEEK ? 60f : 14f, 1f, 0.01f).to(look.glow && (st == PEEK || st == COMPACT && a != null && a.kind == IsolaItem.NOTE) ? 1f : 0f, null);
        host.bounds();
        invalidate();
    }

    /** La rigidità cresce col quadrato: al doppio della velocità corrisponde metà del tempo. */
    private float fast() {
        return look.speed * look.speed / 10000f;
    }

    /** 1 = nessun rimbalzo; la scelta allontana o avvicina a quel punto. */
    private float soft(float z) {
        return Math.max(0.32f, Math.min(1f, 1 - (1 - z) * look.bounce / 100f));
    }

    /** Subito com'è, senza animazione: per l'anteprima. */
    void still(IsolaItem na, IsolaItem nb, IsolaItem nd, int st) {
        set(na, nb, nd, false);
        go(st);
        for (Spring k : springs()) k.finish();
        touched = SystemClock.uptimeMillis();
    }

    private Spring[] springs() {
        return new Spring[]{w, h, open, peek, dock, split, split2, press, slide, pulse, wave, show, digits, squeeze, halo, turn};
    }

    private void out() {
        if (stage == HIDDEN) {
            a = b = d = null;
            host.gone();
        }
    }

    /** Torna piccola, se era aperta. */
    void close() {
        if (stage == OPEN) go(COMPACT);
    }

    /** C'è un tempo che cambia ogni secondo. */
    boolean ticking() {
        return a != null && (a.when > 0 || a.kind == IsolaItem.MEDIA && look.music == 2 && playing());
    }

    /** Il secondo scatta: cambia solo il testo del tempo. */
    void tick() {
        if (a == null || !ticking()) return;
        String now = trail(a);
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
        float own = look.style == 0 || look.style == 3 ? 0f : look.style == 2 ? 1f : clamp(open.value * 1.4f);
        return own * (1 - dress());
    }

    /** Quanto è vestita come i widget della home: anche aperta, finché resta attaccata al bordo. */
    private float dress() {
        return fill != 1 || bar == null && dock.value < 0.01f ? 0 : band() || bar == null ? clamp(dock.value) : closed();
    }

    private boolean like() {
        return dress() > 0.5f;
    }

    /** Quanto è barra e basta: niente avvisi, niente di aperto. È lì che vale il fondo scelto per la barra. */
    private float closed() {
        return (band() ? clamp(dock.value) : bar != null ? 1f : 0f) * (1 - clamp(Math.max(open.value, peek.value) * 1.6f));
    }

    /** Falso sui telefoni senza fotocamera dentro lo schermo: niente disco nero finto. */
    boolean hole = true;

    /** Senza fondo: i testi sono quelli dello sfondo della home. */
    private boolean bare;

    /** Colori e carattere scelti per i widget: valgono dove l'isola è "Come i widget"; carattere null = quello del launcher. */
    private final Palette wear;
    /** Fondo della barra "Come i widget", e se è chiaro (testi scuri). */
    private final int cloth;
    /** Lo stesso, più profondo: aperta copre i widget, e con il loro identico colore non si vedrebbe dove finisce. */
    private final int deep;
    private final boolean pastel;

    /** Colore dei widget portato dove i testi piccoli si leggono: i toni di mezzo non vanno né col bianco né col nero. shade = più chiara o più scura. */
    static int cloth(int seen, int shade) {
        float l = Palette.lstar(seen);
        return 0xFF000000 | Palette.relight(seen, l > 56 ? Math.max(66, Math.min(97, l + shade)) : Math.max(5, Math.min(45, Math.min(43, l) + shade)));
    }
    private final Typeface face;

    /** Superficie tinta con il colore principale: da sola, sopra a qualsiasi app, un grigio neutro sembrerebbe spento. */
    private final int card;

    private int surface(float q) {
        int own = Theme.blend(look.back == 0 ? 0xFF000000 : 0xFF000000 | look.back, card, q);
        float k = dress();
        return k < 0.01f ? own : Theme.blend(own, Theme.blend(cloth, deep, clamp(open.value)), k);
    }

    private int fg(float q) {
        if (bare) return 0xFF000000 | th.onWall;
        if (like()) return wear.tone(Palette.N1, pastel ? 10 : 99);
        return q < 0.5f ? (pale() ? 0xFF1B1B1F : 0xFFFFFFFF) : 0xFF000000 | th.onTile;
    }

    private int dimFg(float q) {
        if (bare) return Theme.alpha(th.onWall, 0.75f);
        if (like()) return Theme.blend(cloth, wear.tone(Palette.N2, pastel ? 10 : 99), 0.84f);
        return q < 0.5f ? (pale() ? 0xFF46464F : 0xFFC4C7C5) : 0xFF000000 | th.sub;
    }

    /** Il fondo scelto è chiaro: testi e icone diventano scuri. */
    private boolean pale() {
        int c = look.back;
        return c != 0 && (0.299f * (c >> 16 & 255) + 0.587f * (c >> 8 & 255) + 0.114f * (c & 255)) > 140;
    }

    private final java.util.Map<Integer, Palette> palettes = new java.util.HashMap<>();

    /** Sul nero ogni attività porta i colori suoi (copertina, app); sul colore del tema comandano quelli del tema. */
    private Palette pal(IsolaItem i) {
        int col = look.ink == 2 ? 0xFF000000 | look.inkColor : look.ink == 1 || i == null ? 0 : i.color;
        if (col == 0) return like() ? wear : th.palette;
        Palette p = palettes.get(col);
        if (p == null) {
            if (palettes.size() > 12) palettes.clear();
            palettes.put(col, p = Palette.from(col));
        }
        return p;
    }

    private int accent(IsolaItem i, float q) {
        if (bare) return 0xFF000000 | th.onWall;
        if (like()) return pal(i).tone(Palette.A1, pastel ? 25 : 93);
        return q < 0.5f ? pal(i).tone(Palette.A1, pale() ? 40 : 80) : 0xFF000000 | th.accent;
    }

    /** Quello che c'è sotto i testi è scuro: dipende da dove l'isola prende il fondo in questo momento. */
    private boolean dark(float q) {
        return bare ? (th.onWall & 255) > 128 : like() ? !pastel : q >= 0.5f ? !th.light : !pale();
    }

    /** Verde e rosso degli avvisi, chiari sul nero e sui temi scuri, scuri su quelli chiari. */
    private int small(IsolaItem i, float q) {
        boolean dark = dark(q);
        return i.tint == GREEN ? (dark ? like() ? 0xFFC3F5C5 : 0xFF7DDB83 : like() ? 0xFF14521A : GREEN) : i.tint == Theme.RED ? low(q) : accent(i, q);
    }

    private int onAccent(IsolaItem i, float q) {
        if (like()) return pal(i).tone(Palette.A1, pastel ? 100 : 15);
        return q < 0.5f ? pal(i).tone(Palette.A1, pale() ? 100 : 20) : 0xFF000000 | th.onAccent;
    }

    private int tonal(IsolaItem i, float q) {
        if (like()) return Theme.blend(cloth, pal(i).tone(Palette.A1, pastel ? 30 : 90), 0.17f);
        return q < 0.5f ? pale() ? pal(i).tone(Palette.A1, 90) : Theme.blend(pal(i).tone(Palette.A1, 30), 0xFFFFFFFF, 0.09f) : 0xFF000000 | th.secondaryContainer;
    }

    private int onTonal(IsolaItem i, float q) {
        if (like()) return pal(i).tone(Palette.A1, pastel ? 10 : 97);
        return q < 0.5f ? pal(i).tone(Palette.A1, pale() ? 10 : 90) : 0xFF000000 | th.onSecondaryContainer;
    }

    private static final int GREEN = 0xFF2E7D32, RED = 0xFFC62828;

    // ---------- disegno ----------

    /** Un errore mentre si disegna (una copertina già buttata dal lettore, per esempio) chiuderebbe anche la home. */
    @Override
    protected void onDraw(Canvas c) {
        int save = c.save();
        try {
            paint(c);
        } catch (RuntimeException e) {
            Isola.broken(e);
        }
        c.restoreToCount(save);
    }

    private void paint(Canvas c) {
        slides.clear();
        if (a == null) return;
        float none = fill >= 2 ? closed() : 0; // quanto manca del fondo pieno
        bare = fill == 3 && none > 0.5f;
        float q = hue(), o = clamp(open.value), p = clamp(peek.value) * (1 - o);
        float in0 = clamp(dock.value), grow = press.value * 0.035f * (1 - in0), W = w.value * (1 + grow), H = h.value * (1 + (h.value < base * 1.3f ? grow : 0));
        float l = left(W) + slide.value * 0.35f * (1 - in0), tp0 = top(h.value) - (h.value < base * 1.3f ? h.value * grow / 2 : 0);
        oy = tp0;
        s.set(l, mix(tp0, -4 * dp, in0), l + W, tp0 + H + mix(tallDp, 5, o) * dp * in0); // un filo oltre il bordo, così lassù non si vede nessuna linea
        // la parte verso cui si tira si allunga di più: la fotocamera resta sempre coperta
        if (slide.value > 0) s.left = Math.min(s.left, cx - cr - 6 * dp);
        else s.right = Math.max(s.right, cx + cr + 6 * dp);
        float r = Math.min(s.height() / 2f, mix(base / 2f * look.roundC / 100f, look.round * dp, clamp(Math.max(o, flat() ? 0 : p))));
        path.rewind();
        if (split.value > 0.01f && b != null) bubble(1, split.value);
        if (split2.value > 0.01f && d != null) bubble(-1, split2.value);
        shape(path, r, 0);
        if (halo.value > 0.01f) halo(c, q, r);
        float worn = dress();
        if ((look.style == 2 || q > 0.01f) && none < 0.01f && worn < 0.01f) shadow(c, q, r);
        pt.setStyle(Paint.Style.FILL);
        pt.setShader(null);
        // aperta c'è da leggere: sotto al 94% ciò che sta dietro si mescolerebbe ai testi
        pt.setColor(Theme.alpha(surface(q), mix(mix(look.alpha / 100f, Math.max(0.94f, look.alpha / 100f), o), mix(0.9f, 1f, o), worn) * (1 - none)));
        c.drawPath(path, pt);
        if (fill == 2 && none > 0.01f) fade(c, q, none);
        if (look.edge > 0 && none < 0.5f) {
            pt.setStyle(Paint.Style.STROKE);
            pt.setStrokeWidth(look.edge * 0.8f * dp);
            pt.setColor(look.edgeInk == 1 ? Theme.alpha(fg(q), 0.38f) : accent(a, q));
            c.save();
            c.clipPath(path); // il bordo resta dentro, e dove le bolle si staccano non raddoppia
            pt.setStrokeWidth(look.edge * 1.6f * dp);
            c.drawPath(path, pt);
            c.restore();
            pt.setStyle(Paint.Style.FILL);
        }
        if (look.style == 3 && o > 0.02f && worn < 0.5f) light(c, o, r);
        if (hole && !bare && (worn > 0.01f || q > 0.01f || look.back != 0 || look.alpha < 100)) { // la fotocamera è nera: un disco un po' più grande la fa sembrare voluta
            pt.setColor(0xFF000000);
            c.drawCircle(cx, cy, cr + 1.5f * dp, pt);
        }
        if (split.value > 0.25f && b != null) bubbleIcon(c, b, 1, split.value, q);
        if (split2.value > 0.25f && d != null) bubbleIcon(c, d, -1, split2.value, q);
        int save = c.save();
        if (Math.abs(h.value - h.target) > dp) { // finché cambia misura il contenuto non deve uscire dagli angoli
            pill.rewind();
            shape(pill, r, 0);
            c.clipPath(pill);
        } else c.clipRect(s);
        float in = clamp(show.value) * clamp((w.value - cr * 2) / (12 * dp));
        if (band() && stage == COMPACT) {
            float k = in * clamp(dock.value * 2 - 1);
            if (second && b != null) innerIcon(c, b, 1, q, k);
            if (third && d != null) innerIcon(c, d, -1, q, k);
        }
        lead(c, q, o, in);
        compact(c, q, in * clamp(1 - Math.max(o, clamp(peek.value)) * 3f));
        if (p > 0.05f) peek(c, q, p);
        if (o > 0.25f) opened(c, q, clamp((o - 0.3f) / 0.6f));
        c.restoreToCount(save);
        animate(o);
    }

    /** Luce tenue attorno all'isola, del colore di chi ha scritto: si accende con l'avviso e poi svanisce. */
    private void halo(Canvas c, float q, float r) {
        int col = a.tint != 0 ? a.tint : accent(a, q);
        pt.setStyle(Paint.Style.FILL);
        for (int i = 9; i > 0; i--) {
            float k = i * 1.5f * dp * Math.max(0.6f, look.halo / 100f);
            pt.setColor(Theme.alpha(col, Math.min(0.12f, 0.055f * look.halo / 100f) * clamp(halo.value)));
            pill.rewind();
            shape(pill, r, k);
            c.drawPath(pill, pt);
        }
    }

    private LinearGradient lit;
    private int litKey;

    /** In alto resta nera e si fonde con la fotocamera, verso il fondo prende il colore di ciò che mostra. */
    private void light(Canvas c, float o, float r) {
        int col = pal(a).tone(Palette.A1, pale() ? 80 : a.color == 0 ? 25 : 32), bottom = Math.round(s.bottom);
        int key = (col * 31 + bottom) * 31 + look.light;
        if (lit == null || key != litKey) {
            litKey = key;
            lit = new LinearGradient(0, oy + base, 0, bottom, new int[]{Theme.alpha(col, 0f), Theme.alpha(col, 0.35f * look.light / 100f), Theme.alpha(col, 0.95f * look.light / 100f)}, new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP);
        }
        pt.setColor(0xFF000000);
        pt.setAlpha(Math.round(255 * o));
        pt.setShader(lit);
        pill.rewind();
        shape(pill, r, 0);
        c.drawPath(pill, pt);
        pt.setShader(null);
        pt.setAlpha(255);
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

    /** Centro di una bolla; side = 1 a destra, -1 a sinistra. */
    private float bx(int side, float k) {
        float edge = side > 0 ? s.right : s.left;
        return edge + side * (-base / 2f + (base + look.gap * dp) * k);
    }

    /** Finché è vicina un collo la tiene attaccata, sempre più sottile: poi si strappa. */
    private void bubble(int side, float k0) {
        float x = bx(side, k0), R = base / 2f * (0.72f + 0.28f * clamp(k0)), edge = side > 0 ? s.right : s.left;
        path.addCircle(x, cy, R, Path.Direction.CW);
        float gap = side * (x - edge) - R, max = 6.5f * dp;
        if (gap > -R * 1.6f && gap < max) {
            float k = clamp(1 - Math.max(0, gap) / max), y1 = base / 2f * 0.80f, y2 = R * 0.80f, x1 = edge - side * base * 0.22f, x2 = x - side * R * 0.55f, mid = Math.min(y1, y2) * k * 0.92f;
            // lo stesso verso del resto, altrimenti dove si sovrappongono si aprirebbe un buco
            float up = side > 0 ? -1 : 1;
            path.moveTo(x1, cy + up * y1);
            path.quadTo((x1 + x2) / 2, cy + up * mid, x2, cy + up * y2);
            path.lineTo(x2, cy - up * y2);
            path.quadTo((x1 + x2) / 2, cy - up * mid, x1, cy - up * y1);
            path.close();
        }
    }

    private LinearGradient fade;
    private int fadeKey;

    /** Fondo sfumato: pieno dove ci sono i testi, poi si perde nello sfondo. */
    private void fade(Canvas c, float q, float k) {
        int col = surface(q), key = (col * 31 + Math.round(s.bottom)) * 31 + look.alpha;
        float end = s.bottom + 18 * dp;
        if (fade == null || key != fadeKey) {
            fadeKey = key;
            float m = Math.min(0.85f, (cy + 10 * dp) / end), al = look.alpha / 100f;
            fade = new LinearGradient(0, 0, 0, end, new int[]{Theme.alpha(col, al), Theme.alpha(col, 0.86f * al), Theme.alpha(col, 0.4f * al), Theme.alpha(col, 0f)}, new float[]{0f, m, (1 + m) / 2, 1f}, Shader.TileMode.CLAMP);
        }
        pt.setColor(0xFF000000);
        pt.setAlpha(Math.round(255 * k));
        pt.setShader(fade);
        c.drawRect(0, 0, W(), end, pt);
        pt.setShader(null);
        pt.setAlpha(255);
    }

    private void innerIcon(Canvas c, IsolaItem i, int side, float q, float k) {
        if (k <= 0.01f) return;
        float x = inner(side), z = ic();
        if (i.part >= 0) {
            ring(c, x, cy, z / 2f, 2.2f * dp, i.part, Theme.alpha(fg(q), 0.2f * k), Theme.alpha(accent(i, q), k));
            z *= 0.7f;
        }
        mark(c, i, x, cy, z, 0f, q, k);
    }

    private void bubbleIcon(Canvas c, IsolaItem i, int side, float k0, float q) {
        float k = clamp((k0 - 0.25f) / 0.6f), x = bx(side, k0), z = ic() * (0.6f + 0.4f * k);
        if (i.part >= 0) {
            ring(c, x, cy, base / 2f - 4 * dp, 2.4f * dp, i.part, Theme.alpha(fg(q), 0.2f * k), Theme.alpha(accent(i, q), k));
            z *= 0.7f;
        }
        mark(c, i, x, cy, z, 0f, q, k);
    }

    private void ring(Canvas c, float x, float y, float r, float thick, float part, int back, int front) {
        pt.setStyle(Paint.Style.STROKE);
        pt.setStrokeWidth(thick);
        pt.setStrokeCap(Paint.Cap.ROUND);
        t.set(x - r, y - r, x + r, y + r);
        pt.setColor(back);
        c.drawArc(t, 0, 360, false, pt);
        pt.setColor(front);
        if (part > 0.004f) c.drawArc(t, -90, 360 * Math.min(1f, part), false, pt);
        pt.setStyle(Paint.Style.FILL);
    }

    // ---------- icona o copertina, che viaggia tra i tre aspetti ----------

    private float leadOpen() {
        return a.kind == IsolaItem.MEDIA ? 64 * dp : a.kind == IsolaItem.CALL || a.kind == IsolaItem.NAV || a.kind == IsolaItem.CHARGE ? 56 * dp : 48 * dp;
    }

    private void lead(Canvas c, float q, float o, float in) {
        if (a.kind == IsolaItem.PANEL || a.kind == IsolaItem.HOME) return;
        if (rail()) { // resta dov'è in ogni forma: è il resto che le cresce attorno
            float z = ic(), x = lx() + inset(o);
            if (a.kind == IsolaItem.CHARGE) Symbols.draw(c, a.icon, x, cy, z * 0.92f, pt, Theme.alpha(small(a, q), in), true);
            else mark(c, a, x, cy, z * (0.55f + 0.45f * show.value) * (1 + 0.05f * pulse.value), a.app != null && a.kind != IsolaItem.CALL && look.icons == 0 ? 0 : o, q, in);
            return;
        }
        float P = a.line() ? 0 : clamp(peek.value);
        float z0 = ic(), x0 = lx() + inset(0), y0 = cy, big = look.icon / (float) Look.ICON;
        float z1 = 42 * dp, x1 = s.left + 16 * dp + z1 / 2, y1 = oy + base + 24 * dp;
        float z2 = leadOpen(), x2 = s.left + 18 * dp + z2 / 2, y2 = oy + base + 8 * dp + z2 / 2;
        float z = mix(mix(z0, z1 * big, P), z2 * big, open.value), x = mix(mix(x0, x1, P), x2, open.value), y = mix(mix(y0, y1, P), y2, open.value);
        if (a.kind == IsolaItem.CHARGE && o > 0.02f) { // aperta: il livello è l'anello attorno al fulmine
            int col = a.tint == Theme.RED ? small(a, q) : accent(a, q);
            ring(c, x, y, z / 2 - 2 * dp, 4 * dp, IsolaPhone.level(getContext()) / 100f * o, Theme.alpha(fg(q), 0.16f * o), Theme.alpha(col, o));
            Symbols.draw(c, a.icon, x, y, z * mix(0.92f, 0.5f, o), pt, Theme.alpha(Theme.blend(small(a, q), col, o), in), true);
            return;
        }
        mark(c, a, x, y, z * (0.55f + 0.45f * show.value) * (1 + 0.05f * pulse.value), Math.max(P, o), q, in);
    }

    private void picture(Canvas c, Bitmap pic, float x, float y, float z, float r, float alpha) {
        if (alpha <= 0.01f || pic == null || pic.isRecycled()) return;
        BitmapShader sh = new BitmapShader(pic, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        float k = Math.max(z / pic.getWidth(), z / pic.getHeight());
        Matrix m = new Matrix();
        m.setScale(k, k);
        m.postTranslate(x - pic.getWidth() * k / 2, y - pic.getHeight() * k / 2);
        sh.setLocalMatrix(m);
        pt.setColor(0xFF000000);
        pt.setAlpha(Math.round(255 * clamp(alpha)));
        pt.setFilterBitmap(true);
        pt.setShader(sh);
        t.set(x - z / 2, y - z / 2, x + z / 2, y + z / 2);
        c.drawRoundRect(t, r, r, pt);
        pt.setShader(null);
        pt.setAlpha(255);
    }

    /** Copertina a biscotto: gira piano mentre suona, come un disco. */
    private void cookiePicture(Canvas c, Bitmap pic, float x, float y, float z, float alpha) {
        c.save();
        if (wave.value > 0.01f && !resting()) spin = SystemClock.uptimeMillis() % 24000 * 0.015f;
        Path k = cookie(x, y, z / 2);
        Matrix m = new Matrix();
        m.setRotate(spin, x, y);
        k.transform(m);
        c.clipPath(k);
        picture(c, pic, x, y, z, 0, alpha);
        c.restore();
    }

    private float spin;

    /** big = 0 da piccola (solo il simbolo), 1 da grande (simbolo su una forma piena che gira quando arriva qualcosa). */
    private void mark(Canvas c, IsolaItem i, float x, float y, float z, float big, float q, float alpha) {
        if (alpha <= 0.01f) return;
        if (i.cover != null) {
            if (look.cover == 2) cookiePicture(c, i.cover, x, y, z, alpha);
            else picture(c, i.cover, x, y, z, z * (look.cover == 1 ? 0.26f : mix(0.5f, rail() ? 0.36f : 0.28f, big)), alpha);
            return;
        }
        if (i.app != null && look.icons == 0) { // da piccola l'icona vera dell'app, che si riconosce subito
            picture(c, i.app, x, y, z, z * 0.5f, alpha * clamp(1 - big * 1.6f));
            alpha *= clamp(big * 1.6f);
            if (alpha <= 0.01f) return;
        }
        if (i.face != null) {
            // negli avvisi la foto sta già a destra della fotocamera: qui resta il simbolo dell'app, e la foto compare solo dove a destra non c'è
            float k = i != a || i.kind != IsolaItem.NOTE || i.app != null && look.icons == 0 ? 1f : rail() ? 0f : clamp(big * 1.6f), whole = alpha;
            alpha *= k;
            if (k > 0.01f) picture(c, i.face, x, y, z, z / 2, alpha);
            if (k > 0.01f && big > 0.1f && i.app != null) {
                float e = z * 0.42f, ex = x + z * 0.34f, ey = y + z * 0.34f;
                pt.setColor(Theme.alpha(surface(q), alpha));
                c.drawCircle(ex, ey, e / 2 + 2 * dp, pt);
                picture(c, i.app, ex, ey, e, e / 2, alpha);
            }
            alpha = whole * (1 - k);
            if (alpha <= 0.01f) return;
        }
        int acc = i.tint != 0 ? i.tint : accent(i, q), on = i.tint != 0 ? 0xFFFFFFFF : onAccent(i, q);
        if (big > 0.02f) {
            pt.setColor(Theme.alpha(acc, alpha * clamp(big * 2)));
            c.save();
            c.rotate(pulse.value * 40f + big * 30f, x, y);
            c.drawPath(cookie(x, y, z / 2), pt);
            c.restore();
        }
        int col = Theme.blend(small(i, q), on, clamp(big * 2 - 0.4f));
        float iz = z * mix(0.92f, 0.56f, big);
        Drawable d = i.note == null || i.kind == IsolaItem.TIMER || i.kind == IsolaItem.CALL ? null : i.kind == IsolaItem.NAV && i.note.large != null ? i.note.large : i.note.small;
        if (d == null) {
            Symbols.draw(c, i.icon, x, y, iz, pt, Theme.alpha(col, alpha), true);
            return;
        }
        drawable(c, d, x, y, iz, col, alpha);
    }

    private static void drawable(Canvas c, Drawable d, float x, float y, float z, int col, float alpha) {
        int e = Math.round(z / 2);
        d.setBounds(Math.round(x) - e, Math.round(y) - e, Math.round(x) + e, Math.round(y) + e);
        d.setTint(col);
        d.setAlpha(Math.round(255 * clamp(alpha)));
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
        if (al <= 0.01f || a.kind == IsolaItem.PANEL) return;
        if (bar != null) barDraw(c, q, al * clamp(w.value / Math.max(1, w.target) * 3 - 2));
        if (a.kind == IsolaItem.HOME) return;
        if (a.kind == IsolaItem.MEDIA && look.music == 0) {
            bars(c, rx() - 20 * dp, cy, 18 * dp, accent(a, q), al);
            return;
        }
        if (a.kind == IsolaItem.MEDIA && look.music == 1) {
            float ph = SystemClock.uptimeMillis() / 1000f * 4f * (resting() ? 0 : wave.value), l = rx() - 38 * dp;
            pt.setStyle(Paint.Style.STROKE);
            pt.setStrokeCap(Paint.Cap.ROUND);
            pt.setStrokeWidth(2.6f * dp);
            pt.setColor(Theme.alpha(accent(a, q), al));
            sine.rewind();
            for (int i = 0; i <= 26; i++) {
                float edge = (float) Math.sin(i / 26.0 * Math.PI), yy = cy + (float) Math.sin(i * 0.72 - ph) * (1.5f + 4.5f * wave.value) * dp * edge;
                if (i == 0) sine.moveTo(l, yy);
                else sine.lineTo(l + i * dp, yy);
            }
            c.drawPath(sine, pt);
            pt.setStyle(Paint.Style.FILL);
            return;
        }
        String x = trail(a);
        if (x.isEmpty()) {
            float z = ic();
            if (a.kind == IsolaItem.NOTE && a.face != null) picture(c, a.face, rx() - inset(0), cy, z, z / 2, al);
            else if (a.kind == IsolaItem.NOTE && !a.code.isEmpty()) Symbols.draw(c, 0xf042, rx() - inset(0), cy, z * 0.8f, pt, Theme.alpha(accent(a, q), al), true);
            return;
        }
        font(th.labelFace, 13);
        if (a.kind == IsolaItem.MEDIA && look.music == 3) {
            line(c, x, rx() - 11 * dp - trailW(a), cy + 4.6f * dp, trailW(a) + dp, fg(q), al);
            return;
        }
        rolling(c, x, rx() - 11 * dp - trailW(a), cy + 4.6f * dp, a.tint == Theme.RED ? small(a, q) : fg(q), al);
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
        return look.still && stage != OPEN && SystemClock.uptimeMillis() - touched > 8000;
    }

    // ---------- al posto della barra di stato ----------

    private IsolaBar bar;
    private List<Integer> barL = new ArrayList<>(), barR = new ArrayList<>();

    /** Sulla home: ora, meteo, notifiche, rete e batteria stanno qui, insieme a ciò che è in corso. null = isola normale. */
    void bar(IsolaBar k) {
        bar = k;
        if (k != null) {
            edgeDp = k.edge;
            tallDp = k.tall;
            curve = k.curve;
            size = k.size;
            gapDp = k.gap;
            fill = k.fill == 2 && !k.band ? 0 : k.fill; // sfumare una pillola non avrebbe senso
        } else if (dock.value < 0.01f) fill = 0;
        invalidate();
    }


    private float part(String id) {
        small(th.labelFace, 14);
        switch (id) {
            case "time":
                clock();
                return tp.measureText(bar.time);
            case "date": return tp.measureText(bar.date);
            case "weather": return bar.temp.isEmpty() ? 0 : bar.weather == 2 ? 17 * u() : (bar.weather == 1 ? 0 : 20 * u()) + tp.measureText(bar.temp);
            case "event": return bar.event.isEmpty() ? 0 : Math.min(96 * u(), tp.measureText(bar.event));
            case "alarm": return bar.alarm.isEmpty() ? 0 : 18 * u() + tp.measureText(bar.alarm);
            case "notes": return bar.count == 0 ? 0 : bar.notes == 2 ? 7 * u() : bar.notes == 1 ? Math.max(18 * u(), tp.measureText(String.valueOf(bar.count)) + 11 * u()) : bar.icons.isEmpty() ? 16 * u() : (bar.icons.size() * 20 - 4) * u() + (bar.count > bar.icons.size() ? 2 * u() + tp.measureText("+" + (bar.count - bar.icons.size())) : 0);
            case "ring": return bar.ring == 0 ? 0 : 15 * u();
            case "net": return bar.net == IsolaBar.NONE ? 0 : 16 * u();
            case "batt": return bar.batt == 1 ? tp.measureText(bar.battery + "%") + (bar.charging ? 13 * u() : 0) : bar.batt == 2 ? 25 * u() : bar.batt == 3 ? 18 * u() : tp.measureText(String.valueOf(bar.battery)) + (bar.charging ? 24 : 14) * u();
            default: return 0;
        }
    }

    /** Margini: dentro ci sono l'icona di ciò che è in corso a sinistra e il suo stato a destra. */
    private float barPad(boolean right) {
        if (a.kind == IsolaItem.HOME) return band() ? 14 * dp : Math.max(14 * dp, base * 0.36f * look.roundC / 100f);
        if (!right) return inset(0) + ic() / 2 + 8 * dp + (band() && third ? ic() + 6 * dp : 0);
        float tr = trailW(a);
        return (band() && second ? ic() + 8 * dp : 0) + (tr > 0 ? 11 * dp + tr + 10 * dp : a.kind == IsolaItem.NOTE && (a.face != null || !a.code.isEmpty()) ? inset(0) + ic() / 2 + 8 * dp : 14 * dp);
    }

    private float barW() {
        float room = Math.min(cx, W() - cx) - cr - 8 * dp - (band() ? edgeDp * dp : 8 * dp + (second || third ? base + look.gap * dp : 0)), side = 0;
        for (int k = 0; k < 2; k++) {
            String[] ids = k == 0 ? bar.left : bar.right;
            float[] ws = new float[ids.length];
            for (int i = 0; i < ids.length; i++) ws[i] = part(ids[i]);
            float pad = barPad(k == 1), sum = pad;
            List<Integer> in = IsolaBar.fit(ws, gap(), room - pad, k == 1);
            for (int i : in) sum += ws[i];
            sum += Math.max(0, in.size() - 1) * gap();
            if (k == 0) barL = in;
            else barR = in;
            side = Math.max(side, sum);
        }
        if (band()) return W();
        return 2 * (cr + 8 * dp + (bar.wide ? room : Math.min(room, side + look.side * dp)));
    }

    private void barDraw(Canvas c, float q, float al) {
        if (al <= 0.01f) return;
        float x = lx() + barPad(false);
        for (int i : barL) {
            if (i >= bar.left.length) continue;
            draw(c, bar.left[i], x, q, al);
            x += part(bar.left[i]) + gap();
        }
        x = s.right - edge() - barPad(true);
        for (int k = barR.size() - 1; k >= 0; k--) {
            int i = barR.get(k);
            if (i >= bar.right.length) continue;
            x -= part(bar.right[i]);
            draw(c, bar.right[i], x, q, al);
            x -= gap();
        }
    }

    private void draw(Canvas c, String id, float x, float q, float al) {
        boolean ink = bar.tint || like();
        int f = ink ? accent(null, q) : fg(q);
        small(th.labelFace, 14);
        float y = mid();
        switch (id) {
            case "time":
                clock();
                line(c, bar.time, x, mid(), 120 * u(), f, al);
                break;
            case "date": line(c, bar.date, x, y, 120 * u(), f, al); break;
            case "event": line(c, bar.event, x, y, 97 * u(), accent(null, q), al); break;
            case "weather":
                if (bar.weather != 1) Symbols.draw(c, bar.sky, x + 8 * u(), cy, 17 * u(), pt, Theme.alpha(accent(null, q), al), true);
                if (bar.weather != 2) line(c, bar.temp, x + (bar.weather == 1 ? 0 : 20 * u()), y, 60 * u(), f, al);
                break;
            case "alarm":
                Symbols.draw(c, 0xe855, x + 7 * u(), cy, 15 * u(), pt, Theme.alpha(dimFg(q), al), true);
                line(c, bar.alarm, x + 18 * u(), y, 70 * u(), f, al);
                break;
            case "ring": Symbols.draw(c, bar.ring, x + 7.5f * u(), cy, 15 * u(), pt, Theme.alpha(dimFg(q), al), true); break;
            case "notes":
                if (bar.notes == 2) {
                    pt.setStyle(Paint.Style.FILL);
                    pt.setColor(Theme.alpha(accent(null, q), al));
                    c.drawCircle(x + 3.5f * u(), cy, 3.5f * u(), pt);
                    break;
                }
                if (bar.notes == 1) {
                    float ww = part("notes"), hh = 9 * u();
                    t.set(x, cy - hh, x + ww, cy + hh);
                    pt.setStyle(Paint.Style.FILL);
                    pt.setColor(Theme.alpha(accent(null, q), (bare ? 0.25f : 1f) * al));
                    c.drawRoundRect(t, hh, hh, pt);
                    small(th.labelFace, 13);
                    String n = String.valueOf(bar.count);
                    line(c, n, x + (ww - tp.measureText(n)) / 2, mid(), 60 * u(), bare ? f : surface(q), al);
                    break;
                }
                if (bar.icons.isEmpty()) {
                    Symbols.draw(c, 0xe7f5, x + 8 * u(), cy, 16 * u(), pt, Theme.alpha(f, al), true);
                    break;
                }
                for (int i = 0; i < bar.icons.size(); i++) {
                    Drawable d = bar.icons.get(i);
                    if (d == null) Symbols.draw(c, IsolaBar.STAND[bar.fake ? i % 3 : 3], x + 8 * u(), cy, 16 * u(), pt, Theme.alpha(f, al), true); // l'app non ha dato un'icona leggibile
                    else drawable(c, d, x + 8 * u(), cy, 16 * u(), f, al);
                    x += 20 * u();
                }
                if (bar.count > bar.icons.size()) line(c, "+" + (bar.count - bar.icons.size()), x - u(), y, 40 * u(), ink ? f : dimFg(q), al * (ink ? 0.85f : 1f));
                break;
            case "net":
                if (bar.net == IsolaBar.PLANE) Symbols.draw(c, 0xe539, x + 8 * u(), cy, 16 * u(), pt, Theme.alpha(f, al), true);
                else if (bar.net == IsolaBar.WIFI) waves(c, x + 8 * u(), bar.level, f, al);
                else bars4(c, x, bar.level, f, al);
                break;
            case "batt":
                if (bar.batt == 0) {
                    level(c, x, part("batt"), q, al);
                    break;
                }
                int col = bar.charging ? accent(null, q) : bar.battery <= 15 ? low(q) : f;
                if (bar.batt == 1) {
                    if (bar.charging) {
                        Symbols.draw(c, 0xea0b, x + 5 * u(), cy, 13 * u(), pt, Theme.alpha(col, al), true);
                        x += 13 * u();
                    }
                    line(c, bar.battery + "%", x, y, 70 * u(), col, al);
                } else if (bar.batt == 2) {
                    int save = c.save();
                    c.scale(size / 100f, size / 100f, x, cy);
                    battery(c, x, cy, bar.battery / 100f, col, al);
                    c.restoreToCount(save);
                } else {
                    ring(c, x + 9 * u(), cy, 7.5f * u(), 2.8f * u(), bar.battery / 100f, Theme.alpha(f, 0.25f * al), Theme.alpha(col, al));
                    if (bar.charging) Symbols.draw(c, 0xea0b, x + 9 * u(), cy, 9 * u(), pt, Theme.alpha(col, al), true);
                }
                break;
            default: break;
        }
    }

    private void clock() {
        small(bar.clock == 1 ? th.numFace : th.labelFace, bar.clock == 1 ? 20 : 14);
    }

    /** Rosso che si legge su qualunque fondo. */
    private int low(float q) {
        return dark(q) ? like() ? 0xFFFFDAD6 : 0xFFFFB4AB : like() ? 0xFF93000A : RED;
    }

    /** Wi-Fi: un punto e tre archi, pieni quanto il segnale. */
    private void waves(Canvas c, float x, int level, int col, float al) {
        float y = cy + 5.5f * u();
        pt.setStyle(Paint.Style.FILL);
        pt.setColor(Theme.alpha(col, (level > 0 ? 1f : 0.3f) * al));
        c.drawCircle(x, y - u(), 1.7f * u(), pt);
        pt.setStyle(Paint.Style.STROKE);
        pt.setStrokeWidth(1.9f * u());
        pt.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 1; i <= 3; i++) {
            float r = (0.8f + i * 3.4f) * u();
            pt.setColor(Theme.alpha(col, (level > i ? 1f : 0.3f) * al));
            t.set(x - r, y - u() - r, x + r, y - u() + r);
            c.drawArc(t, 228, 84, false, pt);
        }
        pt.setStyle(Paint.Style.FILL);
    }

    /** Rete mobile: quattro tacche arrotondate. */
    private void bars4(Canvas c, float x, int level, int col, float al) {
        pt.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 4; i++) {
            float hh = (4 + i * 2.7f) * u();
            pt.setColor(Theme.alpha(col, (level > i ? 1f : 0.3f) * al));
            t.set(x + i * 4.2f * u(), cy + 6 * u() - hh, x + (i * 4.2f + 3) * u(), cy + 6 * u());
            c.drawRoundRect(t, 1.5f * u(), 1.5f * u(), pt);
        }
    }

    /** Batteria: una pastiglia che si riempie, con il numero dentro, del colore del fondo sulla parte carica e chiaro sul resto. */
    private void level(Canvas c, float x, float ww, float q, float al) {
        boolean low = !bar.charging && bar.battery <= 15;
        int col = low ? low(q) : bar.charging || bar.tint || like() ? accent(null, q) : fg(q), in = bare ? (th.onWall & 255) > 128 ? 0xFF1B1B1F : 0xFFFFFFFF : surface(q);
        float hh = 9 * u(), cut = x + ww * clamp(bar.battery / 100f);
        t.set(x, cy - hh, x + ww, cy + hh);
        pt.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 2; i++) {
            int save = c.save();
            c.clipRect(i == 0 ? x : cut, cy - hh, i == 0 ? cut : x + ww, cy + hh);
            pt.setColor(Theme.alpha(col, (i == 0 ? 1f : 0.3f) * al));
            c.drawRoundRect(t, 7 * u(), 7 * u(), pt);
            int n = i == 0 ? in : low ? fg(q) : col; // rosso sul rosso chiaro non si leggerebbe
            float at = x + 7 * u();
            if (bar.charging) {
                Symbols.draw(c, 0xea0b, x + 9 * u(), cy, 13 * u(), pt, Theme.alpha(n, al), true);
                at += 10 * u();
            }
            small(th.labelFace, 13);
            line(c, String.valueOf(bar.battery), at, mid(), 60 * u(), n, al);
            c.restoreToCount(save);
        }
    }

    /** Azione dell'elemento toccato; "" = la barra dove non c'è niente. */
    private void barTap(String part) {
        String key = IsolaBar.key(part), rest = prefs.getString("isoETap", "tools");
        Isola.act(prefs.getString(key, key.equals("isoBRest") && !rest.equals("tools") ? rest : IsolaBar.def(key)), null);
    }

    /** Quale elemento sta sotto al dito, "" se nessuno. */
    private String spot() {
        String hit = "";
        if (bar == null) return hit;
        float g = gap() / 2, x = lx() + barPad(false);
        for (int i : barL) {
            float ww = part(bar.left[i]);
            if (x0 > x - g && x0 < x + ww + g) hit = bar.left[i];
            x += ww + gap();
        }
        x = s.right - edge() - barPad(true);
        for (int k = barR.size() - 1; k >= 0; k--) {
            float ww = part(bar.right[barR.get(k)]);
            if (x0 < x + g && x0 > x - ww - g) hit = bar.right[barR.get(k)];
            x -= ww + gap();
        }
        return hit;
    }

    // ---------- avviso ----------

    private void peek(Canvas c, float q, float al) {
        if (a.line() || rail()) {
            line(c, q, al);
            if (flat()) return;
            font(th.bodyFace, 13);
            line(c, words(), s.left + 18 * dp, oy + base + 13 * dp + (1 - al) * 8 * dp, s.width() - 36 * dp, dimFg(q), al);
            return;
        }
        float x = s.left + 70 * dp, max = s.right - 18 * dp - x, y = oy + base + 24 * dp, dy = (1 - al) * 10 * dp;
        boolean two = !a.text.isEmpty();
        font(th.labelFace, 15);
        line(c, a.title, x, y - (two ? 4 * dp : -5 * dp) + dy, max, a.color != 0 ? accent(a, q) : fg(q), al);
        if (!two) return;
        font(th.bodyFace, 13);
        line(c, a.code.isEmpty() ? a.text.replace('\n', ' ') : T.t("Codice ") + a.code, x, y + 14 * dp + dy, max, dimFg(q), al);
    }

    /** Una riga ai due lati della fotocamera: il testo esce da dietro a lei. */
    private void line(Canvas c, float q, float al) {
        int col = small(a, q);
        float x = lx() + inset(0) + ic() / 2 + 6 * dp, dx = (1 - al) * 14 * dp, end = s.right - edge() - 16 * dp;
        font(th.labelFace, 14);
        line(c, leftText(), x + dx, cy + 5 * dp, cx - cr - 6 * dp - x, a.kind == IsolaItem.NOTE ? dimFg(q) : fg(q), al);
        if (a.kind == IsolaItem.CHARGE) {
            battery(c, end - 24 * dp, cy, IsolaPhone.level(getContext()) / 100f, col, al);
            end -= 32 * dp;
        } else if (faced()) {
            float z = ic();
            picture(c, a.face, s.right - edge() - inset(0), cy, z, z / 2, al);
            end = s.right - edge() - inset(0) - z / 2 - 7 * dp;
        }
        String t = rightText();
        float tw = Math.min(tp.measureText(t), end - cx - cr - 6 * dp);
        line(c, t, end - tw - dx, cy + 5 * dp, tw + dp, a.kind == IsolaItem.NOTE && a.color == 0 ? fg(q) : col, al);
    }

    // ---------- fascia della fotocamera, da aperta ----------

    private float railX() {
        return lx() + inset(1) + ic() / 2 + 9 * dp;
    }

    /** Spazio per il testo da una parte e dall'altra. */
    private float room(boolean right) {
        float side = openW() / 2 - cr - 8 * dp - (rolls() ? 3 * dp : 0);
        float pic = inset(1) + ic() / 2 + 9 * dp;
        return right ? side - (faced() ? pic : 18 * dp) - (a.kind == IsolaItem.CHARGE ? 34 * dp : 0) : side - pic;
    }

    private boolean fits(String x, boolean right, float sp) {
        font(th.labelFace, sp);
        return tp.measureText(x) <= room(right);
    }

    /** Riga intera sotto alla fascia: la via, il nome di ciò che si scarica, o un titolo che ai lati non ci sta tutto. */
    private String under() {
        if (a.kind == IsolaItem.NAV && !a.trail.isEmpty()) return a.title.startsWith(a.trail) && a.title.length() > a.trail.length() + 3 ? a.title.substring(a.trail.length()).replaceFirst("^[ ·•–-]+", "") : a.title;
        if (a.kind == IsolaItem.PROGRESS) return a.title.equals(app()) ? "" : a.title;
        if (a.kind == IsolaItem.NOTE) return fits(a.title, true, 15) || a.title.equals(app()) ? "" : a.title;
        if (a.kind == IsolaItem.MEDIA) return fits(a.title, false, 15) && fits(a.text, true, 15) ? "" : a.title;
        return fits(a.title, false, 15) ? "" : a.title;
    }

    private void rail(Canvas c, float q, float al) {
        float x = railX(), end = s.right - edge() - 18 * dp, y = cy + 5.5f * dp;
        boolean note = a.kind == IsolaItem.NOTE;
        font(th.labelFace, 15);
        boolean music = a.kind == IsolaItem.MEDIA, below = (note || music) && !under().isEmpty(); // il titolo intero è sotto: qui non si ripete a metà
        String ago = note ? ShadeNote.ago(a.note.when, System.currentTimeMillis()) : "";
        String l = below && music ? a.pkg.isEmpty() ? T.t("Musica") : IsolaPhone.label(getContext(), a.pkg) : leftText();
        String t = below ? ago : note ? who() : rightText(); // il codice si legge già grande qui sotto
        font(th.labelFace, fits(l, false, 15) ? 15 : 13); // con l'isola stretta il nome si rimpicciolisce prima di tagliarsi
        line(c, l, x, y, room(false), note ? dimFg(q) : music && below ? dimFg(q) : a.color != 0 && music ? accent(a, q) : fg(q), al);
        if (music && below) bars(c, end - 18 * dp, cy, 20 * dp, accent(a, q), al);
        if (note && !below) { // da quanto è arrivato, se accanto al nome dell'app c'è posto
            float used = tp.measureText(l) + 8 * dp;
            font(th.bodyFace, 12);
            if (used + tp.measureText(ago) <= room(false)) line(c, ago, x + used, y, room(false) - used + dp, dimFg(q), al * 0.8f);
        }
        if (a.kind == IsolaItem.CHARGE) {
            battery(c, end - 24 * dp, cy, IsolaPhone.level(getContext()) / 100f, small(a, q), al);
            end -= 34 * dp;
        } else if (faced()) {
            float z = ic();
            picture(c, a.face, s.right - edge() - inset(1), cy, z, z / 2, al);
            end = s.right - edge() - inset(1) - z / 2 - 8 * dp;
        }
        if (t.isEmpty()) return;
        boolean num = number() && !note;
        font(num ? th.numFace : th.labelFace, num ? 20 : 15);
        int col = a.kind == IsolaItem.CHARGE ? small(a, q) : music || below || a.ringing ? dimFg(q) : note && a.color == 0 ? fg(q) : accent(a, q);
        if (a.when > 0 && num) rolling(c, t, end - tp.measureText(t.replaceAll("[0-9]", "0")), cy + 7 * dp, col, al);
        else {
            float tw = Math.min(tp.measureText(t), room(true));
            line(c, t, end - tw, num ? cy + 7 * dp : y, tw + dp, col, al);
        }
    }

    /** Altezza di ciò che sta tra la fascia e il testo o i tasti. */
    private float middle() {
        float m = under().isEmpty() ? 0 : a.kind == IsolaItem.MEDIA && !a.text.isEmpty() ? 44 * dp : 26 * dp;
        if (a.kind == IsolaItem.CHARGE) m += 54 * dp;
        if (a.kind == IsolaItem.CALL && round()) m += 60 * dp;
        return m;
    }

    private float bodyGap() {
        return (rail() && !under().isEmpty() ? 2 : rail() ? 6 : 10) * dp;
    }

    private boolean round() {
        for (Btn k : btns) if (k.group == -1) return true;
        return false;
    }

    private void middle(Canvas c, float y, float q, float al) {
        String u = under();
        if (!u.isEmpty()) {
            font(th.labelFace, 16);
            line(c, u, s.left + 18 * dp, y + 18 * dp, s.width() - 36 * dp, a.color != 0 && (a.kind == IsolaItem.MEDIA || a.kind == IsolaItem.NOTE) ? accent(a, q) : fg(q), al);
            if (a.kind == IsolaItem.MEDIA) {
                font(th.bodyFace, 14);
                line(c, a.text, s.left + 18 * dp, y + 38 * dp, s.width() - 36 * dp, dimFg(q), al);
            }
            y += 26 * dp;
        }
        if (a.kind == IsolaItem.CHARGE) charge(c, s.left + 12 * dp, y - 2 * dp, s.right - 20 * dp, q, al);
        if (a.kind != IsolaItem.CALL) return;
        int n = 0, i = 0;
        for (Btn k : btns) if (k.group == -1) n++;
        for (Btn k : btns) if (k.group == -1) alone(c, k, s.centerX() + (i++ - (n - 1) / 2f) * 92 * dp, y + 33 * dp, 54 * dp, false, q, al);
    }

    private void battery(Canvas c, float x, float y, float v, int col, float al) {
        pt.setStyle(Paint.Style.STROKE);
        pt.setStrokeWidth(1.6f * dp);
        pt.setColor(Theme.alpha(col, al));
        t.set(x, y - 6 * dp, x + 22 * dp, y + 6 * dp);
        c.drawRoundRect(t, 4 * dp, 4 * dp, pt);
        pt.setStyle(Paint.Style.FILL);
        t.set(x + 2.6f * dp, y - 3.4f * dp, x + 2.6f * dp + 16.8f * dp * clamp(v), y + 3.4f * dp);
        c.drawRoundRect(t, 2 * dp, 2 * dp, pt);
        t.set(x + 23.4f * dp, y - 2.2f * dp, x + 25 * dp, y + 2.2f * dp);
        c.drawRoundRect(t, dp, dp, pt);
    }

    // ---------- aperta ----------

    private static final class Btn {
        String label = "";
        int icon;
        Drawable own;
        /** 0 tonale, 1 principale, 2 verde, 3 rosso, 4 senza fondo. */
        int look;
        /** Riga di tasti collegati a cui appartiene; -1 = tasto da solo. */
        int group;
        float weight = 1;
        final RectF r = new RectF();
        Runnable run;
    }

    private final List<Btn> btns = new ArrayList<>();
    private StaticLayout body;
    private Btn down;
    private final Spring squeeze = new Spring(v -> invalidate());
    private String sig = "";
    private boolean finger;
    /** Altezza dell'ultima riga di tasti disegnata: lì compare la riga per scrivere. */
    private float rowY;

    /** Cursori della superficie aperta, rifatti a ogni disegno. */
    private static final int SEEK = 1, VOLUME = 2, TORCH = 3, RULER = 4, LEVELS = 5, LIGHT = 3;

    private static final class Slot {
        int id, page;
        float l, r, y, half;
    }

    private final List<Slot> slides = new ArrayList<>();
    private int grab;
    private float grabAt, minutes = 10, minutes0;

    private void slot(int id, float l, float r, float y, float half) {
        Slot k = new Slot();
        k.id = id;
        k.page = drawing;
        k.l = l;
        k.r = r;
        k.y = y;
        k.half = half;
        slides.add(k);
    }

    private Btn add(int group, String label, int icon, int look, float weight, Runnable run) {
        Btn k = new Btn();
        k.group = group;
        k.label = label;
        k.icon = icon;
        k.look = look;
        k.weight = weight;
        k.run = run;
        btns.add(k);
        return k;
    }

    private int page;
    private final List<android.media.session.MediaSession.QueueItem> queue = new ArrayList<>();
    private JSONArray tasks = new JSONArray();
    private int torchSteps = 1;

    /** Tutto ciò da cui dipendono tasti e testi: se non cambia non si rifà niente, e un tasto premuto resta quello. */
    private String signature() {
        StringBuilder x = new StringBuilder(a.key).append(a.kind).append('|').append(a.text).append('|').append(more).append(a.ringing).append(a.code);
        if (a.kind == IsolaItem.MEDIA) x.append(a.title).append(DotNotifications.mPlaying).append(DotNotifications.extras().size());
        if (a.kind == IsolaItem.PANEL) x.append(IsolaPhone.sounds(getContext())).append(Isola.torchOn()).append(prefs.getString("tasks", "")).append(from).append(Tasks.canUndo()).append(a.text).append(DotNotifications.stamp).append(DotNotifications.mPlaying).append(DotNotifications.mTitle).append(State.wOk);
        if (a.note != null) {
            x.append(a.note.big);
            for (Notification.Action k : a.note.actions) if (k != null) x.append(k.title);
        }
        return x.toString();
    }

    /** Prepara tasti e testo di ciò che è aperto; vero se è cambiato qualcosa. */
    private boolean buttons() {
        if (a == null || stage != OPEN || finger) return false;
        String now = signature() + rolls(); // cambia la larghezza, quindi anche dove vanno a capo i testi
        if (now.equals(sig)) return false;
        sig = now;
        btns.clear();
        down = null;
        body = null;
        final IsolaItem i = a;
        final Context c = getContext();
        switch (i.kind) {
            case IsolaItem.MEDIA:
                List<android.media.session.PlaybackState.CustomAction> ex = sample ? new ArrayList<>() : DotNotifications.extras();
                for (int k = 0; k < ex.size(); k++) {
                    final android.media.session.PlaybackState.CustomAction x = ex.get(k);
                    Btn e = add(-1, String.valueOf(x.getName()), 0xe87e, 4, 1, () -> DotNotifications.extra(x));
                    try {
                        e.own = c.getPackageManager().getDrawable(i.pkg, x.getIcon(), null);
                    } catch (Exception ignored) {
                    }
                }
                add(0, T.t("Precedente"), 0xe045, 0, 1f, () -> DotNotifications.control(1));
                add(0, playing() ? T.t("Pausa") : T.t("Riproduci"), playing() ? 0xe034 : 0xe037, 1, 1.5f, () -> DotNotifications.control(2));
                add(0, T.t("Successivo"), 0xe044, 0, 1f, () -> DotNotifications.control(3));
                queue.clear();
                if (more) queue.addAll(DotNotifications.queue(4));
                for (final android.media.session.MediaSession.QueueItem x : queue) add(2, String.valueOf(x.getDescription().getTitle()), 0, 4, 1, () -> DotNotifications.play(x.getQueueId()));
                break;
            case IsolaItem.TORCH:
                torchSteps = IsolaPhone.torchSteps(c);
                add(0, T.t("Spegni"), 0xf00a, 1, 1f, () -> Isola.torchOff(c));
                break;
            case IsolaItem.CHARGE:
                if (i.tint == Theme.RED) add(0, T.t("Risparmio batteria"), 0, 1, 1f, () -> {
                    go(COMPACT);
                    ShadeTiles.start(c, new android.content.Intent(android.provider.Settings.ACTION_BATTERY_SAVER_SETTINGS));
                });
                break;
            case IsolaItem.PANEL:
                panelButtons();
                break;
            default:
                if (i.note != null) noteButtons(i);
                break;
        }
        String long_ = i.kind == IsolaItem.MEDIA || i.kind == IsolaItem.CALL || i.kind == IsolaItem.CHARGE ? "" : i.note == null ? i.text : i.note.big.isEmpty() ? i.text : i.note.big;
        if (!long_.isEmpty()) {
            font(th.bodyFace, 14);
            int width = Math.round(openW() - 36 * dp);
            body = StaticLayout.Builder.obtain(long_, 0, long_.length(), new TextPaint(tp), width).setMaxLines(5)
                    .setEllipsize(TextUtils.TruncateAt.END).setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(2 * dp, 1f).build();
        }
        return true;
    }

    private void noteButtons(IsolaItem i) {
        final Context c = getContext();
        if (i.kind == IsolaItem.CALL && (i.note.answer != null || i.note.decline != null || i.note.hangup != null)) {
            if (i.note.decline != null) add(-1, T.t("Rifiuta"), 0xf0bc, 3, 1, () -> ShadeNote.fire(c, i.note.decline));
            if (i.note.hangup != null) add(-1, T.t("Chiudi"), 0xf0bc, 3, 1, () -> ShadeNote.fire(c, i.note.hangup));
            if (i.note.answer != null) add(-1, T.t("Rispondi"), 0xf0d4, 2, 1, () -> ShadeNote.fire(c, i.note.answer));
            for (final Notification.Action x : i.note.actions) { // vivavoce, muto: quelle che ci mette l'app
                if (x == null || x.title == null || x.title.length() == 0 || x.actionIntent == null || x.actionIntent.equals(i.note.answer)
                        || x.actionIntent.equals(i.note.decline) || x.actionIntent.equals(i.note.hangup)) continue;
                add(0, x.title.toString(), 0, 0, 1f, () -> ShadeNote.fire(c, x.actionIntent));
            }
            return;
        }
        int n = 0;
        if (!i.code.isEmpty()) {
            add(0, T.t("Copia codice"), 0, 1, 1.4f, () -> {
                android.content.ClipboardManager m = (android.content.ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
                if (m == null) return;
                android.content.ClipData d = android.content.ClipData.newPlainText("codice", i.code);
                android.os.PersistableBundle secret = new android.os.PersistableBundle();
                secret.putBoolean("android.content.extra.IS_SENSITIVE", true); // l'anteprima degli appunti lo copre
                d.getDescription().setExtras(secret);
                m.setPrimaryClip(d);
                host.buzz(true);
                host.dismiss(i);
            });
            n = 1;
        }
        for (final Notification.Action x : i.note.actions) {
            if (x == null || x.title == null || x.title.length() == 0 || n == 3) continue;
            final boolean reply = ShadeNote.replies(x);
            n++;
            add(0, x.title.toString(), 0, reply ? 1 : 0, 1f, () -> {
                if (reply) answer(x);
                else {
                    ShadeNote.fire(c, x.actionIntent);
                    if (i.kind == IsolaItem.NOTE) host.dismiss(i);
                }
            });
        }
        share();
    }

    /** Larghezze secondo il testo: chi è corto prende ciò che gli serve, chi è lungo tutto il resto. */
    private void share() {
        font(th.labelFace, 14);
        int n = btns.size();
        if (n == 0) return;
        float room = openW() - 32 * dp - 4 * dp * (n - 1), left = room;
        float[] need = new float[n];
        for (int k = 0; k < n; k++) need[k] = Math.max(70 * dp, tp.measureText(btns.get(k).label) + 26 * dp);
        int[] by = order(need);
        for (int k = 0; k < n; k++) {
            btns.get(by[k]).weight = Math.min(need[by[k]], left / (n - k));
            left -= btns.get(by[k]).weight;
        }
        if (left > 0) for (Btn k : btns) k.weight += left / n;
    }

    /** Posizioni dal più piccolo al più grande. */
    static int[] order(float[] v) {
        int[] o = new int[v.length];
        for (int i = 0; i < v.length; i++) {
            int k = i;
            while (k > 0 && v[o[k - 1]] > v[i]) o[k] = o[--k];
            o[k] = i;
        }
        return o;
    }

    private boolean row() {
        for (Btn k : btns) if (k.group == 0) return true;
        return false;
    }

    private float openH() {
        float y = base + 8 * dp;
        if (a.kind == IsolaItem.PANEL) return panelH(page);
        y = rail() ? base - 2 * dp + middle() : y + leadOpen();
        if (a.kind == IsolaItem.MEDIA) {
            y += 10 * dp + 28 * dp + 8 * dp + 54 * dp + 18 * dp;
            if (more) y += 48 * dp + (queue.isEmpty() ? 0 : 28 * dp + 44 * dp * queue.size());
            return y;
        }
        if (!a.code.isEmpty()) y += 12 * dp + 44 * dp;
        else if (body != null) y += bodyGap() + body.getHeight();
        if (a.part >= 0 || a.kind == IsolaItem.TORCH && torchSteps > 1) y += a.part >= 0 ? 22 * dp : 48 * dp;
        if (row() || typing != null) y += 14 * dp + 46 * dp;
        return y + 18 * dp;
    }

    private void opened(Canvas c, float q, float al) {
        if (a.kind == IsolaItem.PANEL) {
            panel(c, q, al);
            return;
        }
        float x = s.left + 18 * dp + leadOpen() + 14 * dp, y = oy + base + 8 * dp, L = leadOpen(), dy = (1 - al) * -10 * dp, end = s.right - 20 * dp;
        if (rail()) {
            rail(c, q, al);
            y = oy + base - 2 * dp + dy;
            middle(c, y, q, al);
            y += middle();
            if (a.kind == IsolaItem.MEDIA) {
                track(c, y, q, al);
                return;
            }
        } else switch (a.kind) {
            case IsolaItem.MEDIA:
                music(c, x, y + dy, end, q, al);
                return;
            case IsolaItem.CHARGE:
                charge(c, x, y + dy, end, q, al);
                y += L + dy;
                break;
            case IsolaItem.CALL:
                call(c, x, y + dy, end, q, al);
                y += L + dy;
                break;
            default:
                head(c, x, y + dy, end, q, al);
                y += L + dy;
                break;
        }
        if (!a.code.isEmpty()) {
            code(c, y + 12 * dp, q, al);
            y += 56 * dp;
        } else if (body != null) {
            c.save();
            c.translate(s.left + 18 * dp, y + bodyGap());
            body.getPaint().setColor(Theme.alpha(dimFg(q), al));
            body.draw(c);
            c.restore();
            y += bodyGap() + body.getHeight();
        }
        if (a.part >= 0) {
            if (a.steps == null) wavy(c, s.left + 20 * dp, s.right - 20 * dp, y + 16 * dp, a.part, q, al);
            else steps(c, s.left + 20 * dp, s.right - 20 * dp, y + 16 * dp, q, al);
            y += 22 * dp;
        } else if (a.kind == IsolaItem.TORCH && torchSteps > 1) {
            thick(c, TORCH, s.left + 16 * dp, s.right - 16 * dp, y + 30 * dp, grab == TORCH ? grabAt : IsolaPhone.torch(getContext()), 0xf00b, q, al);
            y += 48 * dp;
        }
        if (row()) connected(c, 0, s.left + 16 * dp, s.right - 16 * dp, y + 14 * dp, 46 * dp, q, al);
    }

    /** Titolo, app e tempo: la testata comune. */
    private void head(Canvas c, float x, float y, float end, float q, float al) {
        float L = leadOpen(), mid = y + L / 2;
        if (a.kind == IsolaItem.NAV && !a.trail.isEmpty()) { // la distanza è ciò che si cerca con un'occhiata
            font(th.numFace, 30);
            line(c, a.trail, x, mid + 2 * dp, end - x, accent(a, q), al);
            font(th.labelFace, 15);
            line(c, a.title.startsWith(a.trail) && a.title.length() > a.trail.length() + 3 ? a.title.substring(a.trail.length()).replaceFirst("^[ ·•–-]+", "") : a.title, x, mid + 24 * dp, end - x, fg(q), al);
            return;
        }
        if (a.when > 0) {
            font(th.numFace, 34);
            String now = a.trail(System.currentTimeMillis());
            float tw = tp.measureText(now.replaceAll("[0-9]", "0"));
            rolling(c, now, end - tw, mid + 12 * dp, accent(a, q), al);
            end -= tw + 12 * dp;
        } else if (!a.trail.isEmpty()) {
            font(th.numFace, 28);
            float tw = tp.measureText(a.trail);
            line(c, a.trail, end - tw, mid + 10 * dp, tw + dp, accent(a, q), al);
            end -= tw + 12 * dp;
        } else if (a.kind == IsolaItem.NOTE) {
            font(th.bodyFace, 12);
            String ago = ShadeNote.ago(a.note.when, System.currentTimeMillis());
            float tw = tp.measureText(ago);
            line(c, ago, end - tw, mid - 4 * dp, tw + dp, dimFg(q), al);
            end -= tw + 10 * dp;
        }
        String under = a.note == null ? "" : a.note.app;
        font(th.labelFace, 16);
        line(c, a.title, x, mid + (under.isEmpty() || under.equals(a.title) ? 6 * dp : -2 * dp), end - x, a.color != 0 ? accent(a, q) : fg(q), al);
        if (under.isEmpty() || under.equals(a.title)) return;
        font(th.bodyFace, 13);
        line(c, under, x, mid + 16 * dp, end - x, dimFg(q), al);
    }

    private void call(Canvas c, float x, float y, float end, float q, float al) {
        float mid = y + leadOpen() / 2, d = 50 * dp;
        for (int i = btns.size() - 1; i >= 0; i--) {
            Btn k = btns.get(i);
            if (k.group != -1) continue;
            alone(c, k, end - d / 2, mid, d, false, q, al);
            end -= d + 10 * dp;
        }
        font(th.labelFace, 17);
        line(c, a.title, x, mid - 1 * dp, end - x, fg(q), al);
        String now = a.trail(System.currentTimeMillis());
        font(th.bodyFace, 13);
        if (a.when > 0) rolling(c, now, x, mid + 18 * dp, accent(a, q), al);
        else line(c, a.ringing ? T.t("Sta chiamando") : a.note == null ? a.text : a.note.app, x, mid + 18 * dp, end - x, dimFg(q), al);
    }

    private String[] stats;
    private long statsAt;

    /** Carica in diretta: tempo e livello, tensione e temperatura, corrente e potenza. */
    private void charge(Canvas c, float x, float y, float end, float q, float al) {
        long now = SystemClock.uptimeMillis();
        if (stats == null || now - statsAt > 1500) {
            stats = IsolaPhone.charge(getContext());
            statsAt = now;
        }
        float col = (end - x + 10 * dp) / 3f, mid = y + leadOpen() / 2;
        for (int i = 0; i < 6; i++) {
            font(i % 2 == 0 ? th.labelFace : th.bodyFace, i % 2 == 0 ? 15 : 14);
            line(c, stats[i], x + 6 * dp + col * (i / 2), mid + (i % 2 == 0 ? -5 * dp : 16 * dp), col - 6 * dp, i % 2 == 0 ? fg(q) : dimFg(q), al);
        }
    }

    /** Il codice, una cifra per casella. */
    private void code(Canvas c, float y, float q, float al) {
        int n = a.code.length();
        float gap = 6 * dp, ww = Math.min(40 * dp, (s.width() - 36 * dp - gap * (n - 1)) / n), x = s.centerX() - (ww * n + gap * (n - 1)) / 2;
        font(th.numFace, 24);
        for (int i = 0; i < n; i++) {
            pt.setColor(Theme.alpha(tonal(a, q), al));
            t.set(x, y, x + ww, y + 44 * dp);
            c.drawRoundRect(t, 12 * dp, 12 * dp, pt);
            glyph(c, a.code.charAt(i), x + ww / 2, y + 31 * dp, onTonal(a, q), al);
            x += ww + gap;
        }
    }

    // ---------- musica ----------

    private float vol;
    private long volAt;

    private void music(Canvas c, float x, float y, float end, float q, float al) {
        float L = leadOpen(), mid = y + L / 2;
        bars(c, s.right - 32 * dp, mid, 22 * dp, accent(a, q), al);
        end -= 28 * dp;
        font(th.labelFace, 17);
        line(c, a.title, x, mid - 2 * dp, end - x, accent(a, q), al);
        font(th.bodyFace, 14);
        line(c, a.text, x, mid + 18 * dp, end - x, dimFg(q), al);
        track(c, y + L, q, al);
    }

    /** Barra del brano, tasti e, tirando ancora, volume e prossimi brani. */
    private void track(Canvas c, float y, float q, float al) {
        y += 10 * dp + 14 * dp;
        long d = duration(), at = position();
        float f = grab == SEEK ? grabAt : d > 0 ? clamp(at / (float) d) : 0f, l = s.left + 20 * dp, r = s.right - 20 * dp;
        if (d > 0) {
            font(th.labelFace, 12);
            String z = "-" + IsolaItem.clock(d - (long) (f * d)), n = IsolaItem.clock((long) (f * d));
            float tw = tp.measureText(z.replaceAll("[0-9]", "0"));
            line(c, n, l, y + 4 * dp, 60 * dp, dimFg(q), al);
            line(c, z, r - tw, y + 4 * dp, tw + dp, dimFg(q), al);
            l += tw + 8 * dp;
            r -= tw + 10 * dp;
            slot(SEEK, l, r, y, 18 * dp);
        }
        wavy(c, l, r, y, f, q, al);
        y += 14 * dp + 8 * dp;
        keys(c, y, q, al);
        y += 54 * dp;
        if (more) {
            long now = SystemClock.uptimeMillis();
            if (grab != VOLUME && now - volAt > 400) {
                vol = IsolaPhone.volume(getContext());
                volAt = now;
            }
            thick(c, VOLUME, s.left + 16 * dp, s.right - 16 * dp, y + 31 * dp, grab == VOLUME ? grabAt : vol, 0xe050, q, al);
            y += 48 * dp;
            if (!queue.isEmpty()) upNext(c, y, q, al);
        }
        // la maniglia dice che c'è altro sotto
        pt.setColor(Theme.alpha(fg(q), 0.35f * al));
        t.set(s.centerX() - 12 * dp, s.bottom - 9 * dp, s.centerX() + 12 * dp, s.bottom - 6 * dp);
        c.drawRoundRect(t, 1.5f * dp, 1.5f * dp, pt);
    }

    private void keys(Canvas c, float y, float q, float al) {
        float l = s.left + 16 * dp, r = s.right - 16 * dp, mid = y + 27 * dp;
        int side = 0;
        for (Btn k : btns) {
            if (k.group != -1) continue;
            float z = 44 * dp;
            alone(c, k, side == 0 ? l + z / 2 : r - z / 2, mid, z, false, q, al);
            if (side++ == 0) l += z + 8 * dp;
            else r -= z + 8 * dp;
        }
        if (look.keys == 0) {
            connected(c, 0, l, r, y, 54 * dp, q, al);
            return;
        }
        int n = 0;
        for (Btn k : btns) {
            if (k.group != 0) continue;
            alone(c, k, s.centerX() + (n - 1) * 68 * dp, mid, n == 1 ? 60 * dp : 48 * dp, true, q, al);
            n++;
        }
    }

    private void upNext(Canvas c, float y, float q, float al) {
        font(th.labelFace, 13);
        line(c, T.t("Prossimi brani"), s.left + 20 * dp, y + 18 * dp, s.width() - 40 * dp, dimFg(q), al);
        y += 26 * dp;
        int n = 0;
        for (Btn k : btns) {
            if (k.group != 2) continue;
            k.r.set(s.left + 12 * dp, y, s.right - 12 * dp, y + 44 * dp);
            if (k == down) {
                pt.setColor(Theme.alpha(fg(q), 0.1f * clamp(squeeze.value) * al));
                c.drawRoundRect(k.r, 16 * dp, 16 * dp, pt);
            }
            android.media.MediaDescription m = queue.get(n).getDescription();
            float z = 32 * dp, x = s.left + 20 * dp;
            if (m.getIconBitmap() != null) picture(c, m.getIconBitmap(), x + z / 2, y + 22 * dp, z, 9 * dp, al);
            else {
                pt.setColor(Theme.alpha(tonal(a, q), al));
                t.set(x, y + 6 * dp, x + z, y + 38 * dp);
                c.drawRoundRect(t, 9 * dp, 9 * dp, pt);
                Symbols.draw(c, 0xe405, x + z / 2, y + 22 * dp, 18 * dp, pt, Theme.alpha(onTonal(a, q), al), true);
            }
            x += z + 12 * dp;
            CharSequence by = m.getSubtitle();
            font(th.labelFace, 14);
            line(c, k.label, x, y + (by == null ? 27 : 19) * dp, s.right - 20 * dp - x, fg(q), al);
            font(th.bodyFace, 12);
            if (by != null) line(c, by.toString(), x, y + 35 * dp, s.right - 20 * dp - x, dimFg(q), al);
            y += 44 * dp;
            n++;
        }
    }

    // ---------- pannello rapido ----------

    private static final int SHOWN = 5, GONE = 30, REST = 31;
    /** Altezza di una riga delle attività. */
    private static final float ROW = 42;
    /** Da quale attività comincia l'elenco: se sono tante si vedono a gruppi. */
    private int from;
    /** Pagine scelte: tools, tasks, apps, volumes. */
    private String[] pages = {"tools"};
    private String[] apps = {};
    /** Pagina che si sta disegnando: i suoi cursori si toccano solo quando è quella davanti. */
    private int drawing = -1;

    /** A quale pagina appartiene una riga di tasti. */
    private static String home(int group) {
        return group == 3 || group == 4 || group == GONE || group == REST ? "tasks" : group == 5 ? "apps" : group == 6 ? "today" : group == 7 || group == 9 ? "inbox" : "tools";
    }

    private void panelButtons() {
        final Context c = getContext();
        add(-1, T.t("Avvia"), 0, 1, 1, () -> {
            host.buzz(true);
            if (!Isola.timer(Math.round(minutes))) android.widget.Toast.makeText(c, T.t("Nessuna app Orologio può avviare il timer"), android.widget.Toast.LENGTH_SHORT).show();
        });
        pages = IsolaActs.list(prefs, "isolaPages", IsolaActs.PAGES);
        if (java.util.Arrays.asList(IsolaActs.ALL_PAGES).contains(a.text) && !java.util.Arrays.asList(pages).contains(a.text)) { // chiesta con un tocco: si apre anche se non è tra quelle scelte
            String[] more = new String[pages.length + 1];
            more[0] = a.text;
            System.arraycopy(pages, 0, more, 1, pages.length);
            pages = more;
        }
        page = Math.min(page, pages.length - 1);
        if (want != a) { // appena aperto: si va alla pagina chiesta
            want = a;
            from = 0;
            Tasks.forget();
            page = Math.max(0, java.util.Arrays.asList(pages).indexOf(a.text));
            turn.stop();
            turn.value = page;
        }
        if (pages.length > 1) for (int i = 0; i < pages.length; i++) {
            final int k = i;
            add(TABS, pages[i], IsolaActs.icon(pages[i]), 4, 1, () -> turnTo(k));
        }
        homeButtons(c);
        for (final String id : IsolaActs.list(prefs, "isolaBtns", IsolaActs.BTNS)) {
            boolean on = "torch".equals(id) ? Isola.torchOn() : "ring".equals(id) && IsolaPhone.sounds(c);
            int icon = "torch".equals(id) && !on ? 0xf00a : "ring".equals(id) && !on ? 0xe62d : IsolaActs.icon(id);
            add(0, IsolaActs.name(id), icon, on ? 1 : 0, 1, () -> Isola.act(id, null));
        }
        apps = IsolaActs.list(prefs, "isolaApps", "");
        for (final String pkg : apps) add(5, pkg, 0, 4, 1, () -> Isola.act("app:" + pkg, null));
        tasks = Tasks.all(prefs);
        final int[] order = Tasks.order(tasks); // nelle righe al posto del simbolo c'è la posizione nell'elenco
        if (from >= order.length) from = 0;
        for (int i = from; i < Math.min(from + SHOWN, order.length); i++) {
            final int k = order[i];
            final String x = Tasks.text(tasks, k);
            add(3, x, k, 4, 1, () -> Tasks.check(prefs, k, x));
            add(GONE, T.t("Elimina") + ": " + x, 0xe5cd, 4, 1, () -> Tasks.remove(prefs, k, x));
        }
        final int next = from + SHOWN < order.length ? from + SHOWN : 0;
        if (order.length > SHOWN) add(REST, next == 0 ? T.t("Torna alle prime") : T.t("Mostra le altre") + " (" + (order.length - next) + ")", 0xe5cf, 4, 1, () -> from = next);
        add(4, T.t("Aggiungi"), 0xe145, 1, 1, () -> type(T.t("Es. pane domani alle 18"), EditorInfo.IME_ACTION_DONE, x -> {
            Tasks.add(prefs, x);
            return true;
        }));
        final int past = Tasks.count(tasks, true);
        if (Tasks.canUndo()) add(4, T.undo(), 0, 0, 1, () -> Tasks.undo(prefs));
        else if (past > 0) add(4, T.t("Togli fatte") + " (" + past + ")", 0, 0, 1, () -> Tasks.clearDone(prefs));
    }

    private float panelH(int n) {
        String p = pages[Math.max(0, Math.min(pages.length - 1, n))];
        float top = panelY();
        if (pages.length > 1) top += 22 * dp; // le schede sono più alte dei puntini di prima
        if (p.equals("today")) return top + 208 * dp;
        if (p.equals("inbox")) return top + (mail.isEmpty() ? 44 * dp : mail.size() * 52 * dp + 60 * dp) + 26 * dp;
        if (p.equals("weather")) return top + (State.wOk ? 112 * dp + days() * 30 * dp : 44 * dp) + 26 * dp;
        if (p.equals("tools")) return top + 208 * dp;
        if (p.equals("volumes")) return top + 4 * 48 * dp + 30 * dp;
        if (p.equals("apps")) return top + Math.max(1, (apps.length + 3) / 4) * 78 * dp + 26 * dp;
        return top + rows() * ROW * dp + 10 * dp + 46 * dp + 26 * dp;
    }

    /** Righe della pagina delle attività, con quella che mostra le altre. */
    private int rows() {
        int n = Tasks.order(tasks).length;
        return n == 0 ? 1 : Math.min(SHOWN, n - from) + (n > SHOWN ? 1 : 0);
    }

    /** Dove comincia il contenuto delle pagine: subito sotto alla fascia, o sotto al titolo. */
    private float panelY() {
        return base + (rail() ? 4 : 50) * dp;
    }

    /** Titolo di una pagina a sinistra e un dato a destra: ai lati della fotocamera, o sotto. */
    private void title(Canvas c, float off, int icon, String name, String more, String value, float batt, float q, float al) {
        float y = rail() ? cy : oy + base + 25 * dp, z = rail() ? ic() : 42 * dp, x = s.left + edge() + (rail() ? inset(1) - z / 2 : 16 * dp) + off, end = s.right - edge() - 18 * dp + off;
        float max = rail() ? cx - cr - 8 * dp + off - x - z - 9 * dp : s.width() / 2;
        pt.setColor(Theme.alpha(tonal(a, q), al));
        c.drawPath(cookie(x + z / 2, y, z / 2), pt);
        Symbols.draw(c, icon, x + z / 2, y, z * 0.54f, pt, Theme.alpha(onTonal(a, q), al), true);
        x += z + 9 * dp;
        font(th.labelFace, more.isEmpty() ? 15 : 14);
        line(c, name, x, y + (more.isEmpty() ? 5.5f : -1) * dp, max, fg(q), al);
        if (!more.isEmpty()) {
            font(th.bodyFace, 11);
            line(c, more, x, y + 13 * dp, max, dimFg(q), al);
        }
        if (value.isEmpty()) return;
        font(th.labelFace, 15);
        float tw = tp.measureText(value);
        line(c, value, end - tw, y + 5.5f * dp, tw + dp, accent(a, q), al);
        if (batt >= 0) battery(c, end - tw - 34 * dp, y, batt, accent(a, q), al);
    }

    private void panel(Canvas c, float q, float al) {
        float wide = s.width();
        for (int p = 0; p < pages.length; p++) {
            float off = (p - turn.value) * wide;
            if (Math.abs(off) >= wide) continue;
            drawing = p;
            switch (pages[p]) {
                case "tasks": list(c, off, q, al); break;
                case "apps": apps(c, off, q, al); break;
                case "volumes": volumes(c, off, q, al); break;
                case "today": today(c, off, q, al); break;
                case "inbox": inbox(c, off, q, al); break;
                case "weather": weather(c, off, q, al); break;
                default: tools(c, off, q, al); break;
            }
        }
        drawing = -1;
        if (pages.length < 2) return;
        float step = Math.min(50 * dp, (wide - 36 * dp) / pages.length), y = s.bottom - 26 * dp;
        int n = 0;
        for (Btn b : btns) {
            if (b.group != TABS) continue;
            float k = clamp(1 - Math.abs(turn.value - n)), x = s.centerX() + (n - (pages.length - 1) / 2f) * step, hw = Math.min(22 * dp, step / 2 - dp) * (0.6f + 0.4f * k);
            b.r.set(x - step / 2, y - 20 * dp, x + step / 2, y + 20 * dp);
            if (k > 0.01f || b == down) {
                pt.setStyle(Paint.Style.FILL);
                pt.setColor(Theme.alpha(tonal(a, q), Math.max(k, b == down ? squeeze.value * 0.6f : 0) * al));
                t.set(x - hw, y - 14 * dp, x + hw, y + 14 * dp);
                c.drawRoundRect(t, 14 * dp, 14 * dp, pt);
            }
            Symbols.draw(c, b.icon, x, y, 19 * dp, pt, Theme.alpha(Theme.blend(dimFg(q), onTonal(a, q), k), al), k > 0.5f);
            n++;
        }
    }

    private static final int TABS = 8;
    private IsolaItem want;
    private final List<ShadeNote> mail = new ArrayList<>();
    private NextEvent.Ev ev;

    private void turnTo(int to) {
        if (to == page) return;
        page = to;
        turn.tune(330f, 0.86f, 0.002f).to(to, null);
        go(OPEN);
    }

    private int days() {
        return Math.min(5, State.dName.length);
    }

    /** Tasti di Oggi e Notifiche; meteo, evento e musica sono righe intere. */
    private void homeButtons(Context c) {
        List<String> on = java.util.Arrays.asList(pages);
        if (on.contains("today")) {
            long now = System.currentTimeMillis();
            ev = NextEvent.pick(NextEvent.upcoming, now);
            add(6, "weather", 0, 4, 1, () -> {
                int k = on.indexOf("weather");
                if (k >= 0) turnTo(k);
            });
            add(6, "event", 0, 4, 1, () -> {
                IsolaItem i = a;
                android.content.Intent x = ev == null ? new android.content.Intent(android.content.Intent.ACTION_VIEW, android.provider.CalendarContract.CONTENT_URI.buildUpon().appendPath("time").appendPath(String.valueOf(now)).build())
                        : new android.content.Intent(android.content.Intent.ACTION_VIEW, android.content.ContentUris.withAppendedId(android.provider.CalendarContract.Events.CONTENT_URI, ev.id));
                host.dismiss(i);
                ShadeTiles.start(c, x);
            });
            boolean music = DotNotifications.mActive && !DotNotifications.mTitle.isEmpty();
            add(6, music ? "music" : "alarm", 0, 4, 1, () -> {
                if (music) DotNotifications.control(2);
                else Isola.act("clock", null);
            });
        }
        mail.clear();
        if (!on.contains("inbox")) return;
        for (android.service.notification.StatusBarNotification n : IsolaBar.recent()) {
            if (mail.size() == 4) break;
            ShadeNote x;
            try {
                x = ShadeNote.of(c, n, false);
            } catch (RuntimeException e) {
                continue;
            }
            if (x.title.isEmpty() && x.text.isEmpty()) continue;
            mail.add(x);
            add(7, "", 0, 4, 1, () -> {
                IsolaItem i = a;
                if (!ShadeNote.fire(c, x.open)) return;
                if (x.autoCancel && x.clearable) DotNotifications.cancel(java.util.Collections.singletonList(x));
                host.dismiss(i);
            });
        }
        if (mail.isEmpty()) return;
        add(9, T.t("Cancella tutto"), 0, 0, 1, () -> Isola.act("clear", null));
        add(9, T.t("Apri la tendina"), 0, 0, 1, () -> Isola.act("shade", null));
    }

    /** Riga con simbolo o immagine, due testi e, se serve, qualcosa a destra. */
    private void entry(Canvas c, Btn k, float l, float r, float y, float hh, int icon, Bitmap pic, String title, String sub, float room, float q, float al) {
        k.r.set(l - 6 * dp, y, r + 6 * dp, y + hh);
        if (k == down) {
            pt.setColor(Theme.alpha(fg(q), 0.1f * clamp(squeeze.value) * al));
            c.drawRoundRect(k.r, 16 * dp, 16 * dp, pt);
        }
        float z = 34 * dp, mid = y + hh / 2, x = l + z / 2;
        if (pic != null) picture(c, pic, x, mid, z, icon < 0 ? z / 2 : 10 * dp, al);
        else {
            pt.setStyle(Paint.Style.FILL);
            pt.setColor(Theme.alpha(tonal(a, q), al));
            c.drawCircle(x, mid, z / 2, pt);
            Symbols.draw(c, icon, x, mid, 18 * dp, pt, Theme.alpha(onTonal(a, q), al), true);
        }
        x = l + z + 12 * dp;
        float max = r - x - room;
        font(th.labelFace, 14);
        line(c, title, x, mid + (sub.isEmpty() ? 5 : -2) * dp, max, fg(q), al);
        if (sub.isEmpty()) return;
        font(th.bodyFace, 12);
        line(c, sub, x, mid + 14 * dp, max, dimFg(q), al);
    }

    private void today(Canvas c, float off, float q, float al) {
        float l = s.left + 18 * dp + off, r = s.right - 18 * dp + off, y = oy + panelY();
        long now = System.currentTimeMillis();
        int level = IsolaPhone.level(getContext());
        title(c, off, 0xe8df, T.t("Oggi"), "", level + "%", level / 100f, q, al);
        String time = IsolaPhone.hour(getContext(), now);
        font(th.numFace, 46);
        line(c, time, l, y + 48 * dp, r - l, fg(q), al);
        font(th.bodyFace, 14);
        String day = new java.text.SimpleDateFormat("EEEE d MMMM", T.loc()).format(new java.util.Date(now));
        float max = State.wOk ? s.width() / 2 - 18 * dp : r - l;
        line(c, tp.measureText(day) > max ? IsolaBar.date(now) : day, l, y + 70 * dp, max, dimFg(q), al);
        for (Btn k : btns) {
            if (k.group != 6) continue;
            switch (k.label) {
                case "weather":
                    if (!State.wOk) {
                        k.r.setEmpty();
                        break;
                    }
                    k.r.set(s.centerX() + off + 6 * dp, y + 8 * dp, r, y + 76 * dp);
                    pt.setStyle(Paint.Style.FILL);
                    pt.setColor(Theme.alpha(tonal(a, q), al));
                    float e = 24 * dp - (k == down ? 8 * dp * squeeze.value : 0);
                    c.drawRoundRect(k.r, e, e, pt);
                    float wx = k.r.left + 14 * dp;
                    Symbols.draw(c, Symbols.of(Draw.weatherIcon(State.wCode)), wx + 14 * dp, k.r.centerY(), 30 * dp, pt, Theme.alpha(accent(a, q), al), true);
                    font(th.numFace, 24);
                    line(c, State.wTemp + "°", wx + 38 * dp, k.r.centerY() + 2 * dp, k.r.right - wx - 46 * dp, onTonal(a, q), al);
                    font(th.bodyFace, 12);
                    line(c, State.wMin + "° / " + State.wMax + "°", wx + 38 * dp, k.r.centerY() + 19 * dp, k.r.right - wx - 46 * dp, onTonal(a, q), al * 0.8f);
                    break;
                case "event":
                    entry(c, k, l, r, y + 90 * dp, 48 * dp, 0xebcc, null, ev == null ? T.t("Nessun evento in vista") : ev.title.isEmpty() ? T.t("Evento") : ev.title,
                            ev == null ? "" : NextEvent.when(ev, now, IsolaPhone.h24(getContext())), 0, q, al);
                    break;
                case "music":
                    entry(c, k, l, r, y + 138 * dp, 48 * dp, 0xe405, DotNotifications.mArt, DotNotifications.mTitle, DotNotifications.mArtist, 44 * dp, q, al);
                    Symbols.draw(c, DotNotifications.mPlaying ? 0xe034 : 0xe037, r - 16 * dp, y + 162 * dp, 28 * dp, pt, Theme.alpha(accent(a, q), al), true);
                    break;
                default:
                    String[] wake = IsolaPhone.alarm(getContext());
                    entry(c, k, l, r, y + 138 * dp, 48 * dp, 0xe855, null, wake == null ? T.t("Nessuna sveglia") : wake[0], wake == null ? "" : T.t("tra ") + wake[1], 0, q, al);
                    break;
            }
        }
    }

    private void inbox(Canvas c, float off, float q, float al) {
        float l = s.left + 18 * dp + off, r = s.right - 18 * dp + off, y = oy + panelY();
        int all = DotNotifications.all().size();
        title(c, off, 0xe7f5, T.t("Notifiche"), "", all == 0 ? "" : String.valueOf(all), -1, q, al);
        if (mail.isEmpty()) {
            font(th.bodyFace, 14);
            line(c, DotNotifications.active() ? T.t("Nessuna notifica") : T.t("Manca l'accesso alle notifiche"), l, y + 28 * dp, r - l, dimFg(q), al);
            return;
        }
        int n = 0;
        long now = System.currentTimeMillis();
        for (Btn k : btns) {
            if (k.group != 7 || n >= mail.size()) continue;
            ShadeNote m = mail.get(n++);
            font(th.bodyFace, 12);
            String ago = ShadeNote.ago(m.when, now);
            float tw = tp.measureText(ago);
            Bitmap pic = IsolaPhone.icon(getContext(), m.pkg);
            entry(c, k, l, r, y, 52 * dp, pic == null ? 0xe7f5 : -1, pic, m.title.isEmpty() ? m.app : m.title, m.text.replace('\n', ' '), tw + 10 * dp, q, al);
            font(th.bodyFace, 12);
            line(c, ago, r - tw, y + 24 * dp, tw + dp, dimFg(q), al);
            y += 52 * dp;
        }
        connected(c, 9, s.left + 16 * dp + off, s.right - 16 * dp + off, y + 10 * dp, 44 * dp, q, al);
    }

    private void weather(Canvas c, float off, float q, float al) {
        float l = s.left + 18 * dp + off, r = s.right - 18 * dp + off, y = oy + panelY();
        if (!State.wOk) {
            title(c, off, 0xf172, T.t("Meteo"), "", "", -1, q, al);
            font(th.bodyFace, 14);
            line(c, T.t("Previsioni non ancora disponibili"), l, y + 28 * dp, r - l, dimFg(q), al);
            return;
        }
        String what = State.describe(State.wCode);
        title(c, off, Symbols.of(Draw.weatherIcon(State.wCode)), State.wCity.isEmpty() ? T.t("Meteo") : State.wCity, "", State.wTemp + "°", -1, q, al);
        font(th.bodyFace, 14);
        line(c, what + " · " + State.wMin + "° / " + State.wMax + "°", l, y + 18 * dp, r - l, dimFg(q), al);
        // dodici ore, una ogni due
        int first = State.hourIndex();
        float col = (r - l) / 6;
        for (int i = 0; i < 6; i++) {
            int k = first + i * 2;
            if (k >= State.hTemp.length) break;
            float x = l + col * (i + 0.5f);
            font(th.bodyFace, 12);
            mid(c, i == 0 ? T.t("Ora") : State.hLabel[k], x, y + 42 * dp, dimFg(q), al);
            Symbols.draw(c, Symbols.of(Draw.weatherIcon(State.hCode[k])), x, y + 60 * dp, 22 * dp, pt, Theme.alpha(accent(a, q), al), true);
            font(th.labelFace, 14);
            mid(c, State.hTemp[k] + "°", x, y + 87 * dp, fg(q), al);
        }
        y += 104 * dp;
        int lo = 99, hi = -99, n = days();
        for (int i = 0; i < n; i++) {
            lo = Math.min(lo, State.dMin[i]);
            hi = Math.max(hi, State.dMax[i]);
        }
        for (int i = 0; i < n; i++) {
            float m = y + (i * 30 + 15) * dp, bl = l + 112 * dp, br = r - 38 * dp, per = (br - bl) / Math.max(1, hi - lo);
            font(th.labelFace, 14);
            line(c, i == 0 ? T.t("Oggi") : State.dName[i], l, m + 5 * dp, 46 * dp, fg(q), al);
            Symbols.draw(c, Symbols.of(Draw.weatherIcon(State.dCode[i])), l + 60 * dp, m, 19 * dp, pt, Theme.alpha(accent(a, q), al), true);
            font(th.bodyFace, 13);
            String x = State.dMin[i] + "°";
            line(c, x, bl - 8 * dp - tp.measureText(x), m + 5 * dp, 40 * dp, dimFg(q), al);
            x = State.dMax[i] + "°";
            line(c, x, r - tp.measureText(x), m + 5 * dp, 40 * dp, fg(q), al);
            pt.setStyle(Paint.Style.FILL);
            pt.setColor(Theme.alpha(fg(q), 0.14f * al));
            t.set(bl, m - 2.5f * dp, br, m + 2.5f * dp);
            c.drawRoundRect(t, 2.5f * dp, 2.5f * dp, pt);
            pt.setColor(Theme.alpha(accent(a, q), al));
            t.set(bl + (State.dMin[i] - lo) * per, m - 2.5f * dp, Math.max(bl + (State.dMin[i] - lo) * per + 5 * dp, bl + (State.dMax[i] - lo) * per), m + 2.5f * dp);
            c.drawRoundRect(t, 2.5f * dp, 2.5f * dp, pt);
        }
    }

    private void mid(Canvas c, String x, float at, float y, int color, float al) {
        line(c, x, at - tp.measureText(x) / 2, y, 200 * dp, color, al);
    }

    private void tools(Canvas c, float off, float q, float al) {
        float l = s.left + 18 * dp + off, r = s.right - 18 * dp + off, y = oy + panelY();
        String[] wake = IsolaPhone.alarm(getContext());
        int level = IsolaPhone.level(getContext());
        title(c, off, 0xe855, wake == null ? T.t("Nessuna sveglia") : wake[0], wake == null ? "" : T.t("tra ") + wake[1], level + "%", level / 100f, q, al);
        font(th.bodyFace, 13);
        line(c, "Timer", l, y + 14 * dp, 100 * dp, dimFg(q), al);
        font(th.numFace, 28);
        line(c, Math.round(minutes) + " min", l, y + 44 * dp, 160 * dp, fg(q), al);
        for (Btn k : btns) {
            if (k.group != -1) continue;
            k.r.set(r - 104 * dp, y + 6 * dp, r, y + 50 * dp);
            pill(c, k, 22 * dp, 22 * dp, q, al);
        }
        ruler(c, l, r, y + 62 * dp, q, al);
        connected(c, 0, s.left + 16 * dp + off, s.right - 16 * dp + off, y + 124 * dp, 50 * dp, q, al);
    }

    /** Righello dei minuti: si trascina sotto alla tacca centrale, una vibrazione leggera a ogni minuto. */
    private void ruler(Canvas c, float l, float r, float y, float q, float al) {
        float mid = (l + r) / 2, step = 11 * dp;
        slot(RULER, l, r, y + 22 * dp, 26 * dp);
        font(th.bodyFace, 11);
        for (int m = 1; m <= 60; m++) {
            float x = mid + (m - minutes) * step;
            if (x < l || x > r) continue;
            float near = clamp(1 - Math.abs(x - mid) / (step * 1.6f)), edge = clamp(Math.min(x - l, r - x) / (34 * dp)) * al;
            boolean five = m % 5 == 0;
            float hh = (five ? 11 : 7) * dp + near * 7 * dp;
            pt.setColor(Theme.alpha(Theme.blend(fg(q), accent(a, q), near), (five ? 0.8f : 0.35f + 0.65f * near) * edge));
            t.set(x - 1.4f * dp, y + 34 * dp - hh * 1.4f, x + 1.4f * dp, y + 34 * dp);
            c.drawRoundRect(t, 1.4f * dp, 1.4f * dp, pt);
            if (five) {
                String n = String.valueOf(m);
                line(c, n, x - tp.measureText(n) / 2, y + 48 * dp, 40 * dp, dimFg(q), edge);
            }
        }
    }

    private void list(Canvas c, float off, float q, float al) {
        float l = s.left + 18 * dp + off, r = s.right - 18 * dp + off, y = oy + panelY();
        int left = Tasks.count(tasks, false);
        title(c, off, 0xe9de, T.t("Attività"), "", tasks.length() == 0 ? "" : left == 0 ? T.t("Tutte fatte") : left + T.t(" da fare"), -1, q, al);
        if (tasks.length() == 0) {
            font(th.bodyFace, 14);
            line(c, T.t("Niente da fare per ora"), l, y + 24 * dp, r - l, dimFg(q), al);
            y += ROW * dp;
        }
        float mid = ROW / 2 * dp, x = r - 32 * dp; // in fondo alla riga, la croce che elimina
        for (Btn k : btns) {
            if (k.group != 3 && k.group != GONE && k.group != REST) continue;
            boolean gone = k.group == GONE;
            if (gone) y -= ROW * dp;
            k.r.set(gone ? x : l - 6 * dp, y, k.group == 3 ? x : r + 10 * dp, y + ROW * dp);
            if (k == down) {
                pt.setColor(Theme.alpha(fg(q), 0.1f * clamp(squeeze.value) * al));
                c.drawRoundRect(k.r, 14 * dp, 14 * dp, pt);
            }
            if (gone) Symbols.draw(c, k.icon, k.r.centerX(), y + mid, 18 * dp, pt, Theme.alpha(dimFg(q), al), false);
            else if (k.group == REST) {
                Symbols.draw(c, k.icon, l + 11 * dp, y + mid, 22 * dp, pt, Theme.alpha(accent(a, q), al), false);
                font(th.labelFace, 14);
                line(c, k.label, l + 34 * dp, y + mid + 5 * dp, r - l - 34 * dp, accent(a, q), al);
            } else {
                boolean done = Tasks.done(tasks, k.icon);
                Symbols.draw(c, done ? 0xe9de : 0xe835, l + 11 * dp, y + mid, 22 * dp, pt, Theme.alpha(done ? accent(a, q) : dimFg(q), al), done);
                font(th.bodyFace, 15);
                tp.setStrikeThruText(done);
                long when = done ? 0 : Tasks.when(tasks, k.icon);
                line(c, k.label, l + 34 * dp, y + mid + (when > 0 ? -2 : 5) * dp, x - l - 38 * dp, done ? dimFg(q) : fg(q), al);
                tp.setStrikeThruText(false);
                if (when > 0) {
                    font(th.bodyFace, 12);
                    line(c, Reminders.label(getContext(), when), l + 34 * dp, y + mid + 14 * dp, x - l - 38 * dp, accent(a, q), al);
                }
            }
            y += ROW * dp;
        }
        y += 10 * dp;
        if (pages[page].equals("tasks")) rowAt(y);
        if (typing == null) connected(c, 4, s.left + 16 * dp + off, s.right - 16 * dp + off, y, 46 * dp, q, al);
    }

    private void apps(Canvas c, float off, float q, float al) {
        float l = s.left + 14 * dp + off, y = oy + panelY(), col = (s.width() - 28 * dp) / 4;
        title(c, off, 0xf09a, T.t("Le tue app"), "", "", -1, q, al);
        if (apps.length == 0) {
            font(th.bodyFace, 14);
            line(c, T.t("Sceglile nelle impostazioni dell'isola"), l + 4 * dp, y + 30 * dp, s.width() - 40 * dp, dimFg(q), al);
        }
        int n = 0;
        for (Btn k : btns) {
            if (k.group != 5) continue;
            float x = l + col * (n % 4), yy = y + n / 4 * 78 * dp, z = 46 * dp * (k == down ? 1 - 0.1f * squeeze.value : 1f);
            k.r.set(x, yy, x + col, yy + 76 * dp);
            picture(c, IsolaPhone.icon(getContext(), k.label), x + col / 2, yy + 27 * dp, z, z / 2, al);
            font(th.bodyFace, 11);
            String name = IsolaPhone.label(getContext(), k.label);
            float tw = Math.min(col - 6 * dp, tp.measureText(name));
            line(c, name, x + (col - tw) / 2, yy + 66 * dp, tw + dp, fg(q), al);
            n++;
        }
    }

    private final float[] vols = new float[4];
    private long volsAt;

    private void volumes(Canvas c, float off, float q, float al) {
        long now = SystemClock.uptimeMillis();
        if (grab == 0 && now - volsAt > 400) {
            for (int i = 0; i < 3; i++) vols[i] = IsolaPhone.volume(getContext(), IsolaPhone.STREAMS[i]);
            vols[LIGHT] = IsolaPhone.light(getContext());
            volsAt = now;
        }
        float l = s.left + 16 * dp + off, r = s.right - 16 * dp + off, y = oy + panelY();
        title(c, off, 0xe050, "Volume", "", Math.round((grab == LEVELS ? grabAt : vols[0]) * 100) + "%", -1, q, al);
        int[] icons = {0xe405, 0xe7f5, 0xe855, 0xe518};
        for (int i = 0; i < 4; i++) thick(c, LEVELS + i, l, r, y + 22 * dp + i * 48 * dp, grab == LEVELS + i ? grabAt : vols[i], icons[i], q, al);
    }

    // ---------- tasti e cursori ----------

    private int bg(Btn k, float q) {
        return k.look == 1 ? accent(a, q) : k.look == 2 ? GREEN : k.look == 3 ? RED : tonal(a, q);
    }

    private int on(Btn k, float q) {
        return k.look == 1 ? onAccent(a, q) : k.look == 2 || k.look == 3 ? 0xFFFFFFFF : k.look == 4 ? accent(a, q) : onTonal(a, q);
    }

    /**
     * Tasti collegati di Material 3 Expressive: gli angoli interni sono stretti, quello premuto si allarga
     * e diventa più tondo mentre i vicini gli fanno posto.
     */
    private void connected(Canvas c, int group, float l, float r, float y, float hh, float q, float al) {
        int n = 0;
        float gap = 4 * dp, sum = 0;
        for (Btn k : btns) {
            if (k.group != group) continue;
            n++;
            sum += k.weight * (k == down ? 1 + 0.16f * squeeze.value : 1f);
        }
        if (n == 0) return;
        if (a.kind != IsolaItem.PANEL) rowAt(y);
        if (typing != null && a.kind != IsolaItem.PANEL) return;
        float x = l, wide = r - l - gap * (n - 1);
        int i = 0;
        for (Btn k : btns) {
            if (k.group != group) continue;
            float ww = wide * k.weight * (k == down ? 1 + 0.16f * squeeze.value : 1f) / sum;
            k.r.set(x, y, x + ww, y + hh);
            boolean playing = a.kind == IsolaItem.MEDIA && k.look == 1 && playing();
            float outer = hh / 2, inner = mix(playing ? 14 * dp : 8 * dp, outer, k == down ? squeeze.value : k.look == 1 && !playing ? 1f : 0f);
            pill(c, k, i == 0 && !playing ? outer : inner, i == n - 1 && !playing ? outer : inner, q, al);
            x += ww + gap;
            i++;
        }
    }

    private void pill(Canvas c, Btn k, float ra, float rb, float q, float al) {
        pt.setStyle(Paint.Style.FILL);
        pt.setColor(Theme.alpha(bg(k, q), al));
        pill.rewind();
        pill.addRoundRect(k.r, new float[]{ra, ra, rb, rb, rb, rb, ra, ra}, Path.Direction.CW);
        c.drawPath(pill, pt);
        int f = Theme.alpha(on(k, q), al);
        if (k.icon != 0 && (k.r.width() < 110 * dp || a.kind == IsolaItem.MEDIA)) {
            Symbols.draw(c, k.icon, k.r.centerX(), k.r.centerY(), Math.min(28 * dp, k.r.height() * 0.5f), pt, f, true);
            return;
        }
        font(th.labelFace, 14);
        float ic = k.icon == 0 ? 0 : 26 * dp, tw = Math.min(tp.measureText(k.label), k.r.width() - 20 * dp - ic);
        int cut = ic == 0 && tp.measureText(k.label) > tw + 1 ? half(k.label) : -1;
        if (cut > 0) { // non ci sta: due righe più piccole si leggono, un testo tagliato no
            font(th.labelFace, 12);
            float max = k.r.width() - 14 * dp;
            for (int i = 0; i < 2; i++) {
                String x = i == 0 ? k.label.substring(0, cut) : k.label.substring(cut + 1);
                float xw = Math.min(max, tp.measureText(x));
                line(c, x, k.r.centerX() - xw / 2, k.r.centerY() + (i == 0 ? -3 : 12) * dp, xw + dp, f, 1f);
            }
            return;
        }
        if (ic > 0) Symbols.draw(c, k.icon, k.r.centerX() - tw / 2 - 2 * dp, k.r.centerY(), 20 * dp, pt, f, true);
        line(c, k.label, k.r.centerX() - tw / 2 + ic / 2, k.r.centerY() + 5 * dp, tw + dp, f, 1f);
    }

    /** Lo spazio più vicino a metà, o -1. */
    static int half(String x) {
        int best = -1;
        for (int i = x.indexOf(' '); i >= 0; i = x.indexOf(' ', i + 1)) if (best < 0 || Math.abs(2 * i - x.length()) < Math.abs(2 * best - x.length())) best = i;
        return best;
    }

    /** Un tasto tondo, o a biscotto (che gira piano mentre suona), con la sua icona. */
    private void alone(Canvas c, Btn k, float x, float y, float z, boolean cookie, float q, float al) {
        k.r.set(x - z / 2, y - z / 2, x + z / 2, y + z / 2);
        float e = z * (k == down ? 1 - 0.1f * squeeze.value : 1f);
        if (k.look != 4) {
            pt.setStyle(Paint.Style.FILL);
            pt.setColor(Theme.alpha(bg(k, q), al));
            if (cookie) {
                c.save();
                c.rotate(k.look == 1 && wave.value > 0.01f ? SystemClock.uptimeMillis() % 30000 * 0.012f : 0, x, y);
                c.drawPath(cookie(x, y, e / 2), pt);
                c.restore();
            } else c.drawCircle(x, y, e / 2, pt);
        }
        if (k.own != null) drawable(c, k.own, x, y, 24 * dp, on(k, q), al);
        else Symbols.draw(c, k.icon, x, y, e * (k.look == 4 ? 0.56f : 0.5f), pt, Theme.alpha(on(k, q), al), true);
    }

    /** Cursore spesso, come quelli del telefono: icona dentro alla parte piena e stanghetta. */
    private void thick(Canvas c, int id, float l, float r, float y, float v, int icon, float q, float al) {
        v = clamp(v);
        float hh = 18 * dp, x = l + 36 * dp + (r - l - 42 * dp) * v, gap = 4 * dp;
        slot(id, l + 36 * dp, r - 6 * dp, y, 22 * dp);
        pt.setStyle(Paint.Style.FILL);
        pt.setColor(Theme.alpha(tonal(a, q), al));
        if (r - x - gap > 4 * dp) {
            pill.rewind();
            t.set(x + gap, y - hh, r, y + hh);
            float o = Math.min(14 * dp, t.width() / 2);
            pill.addRoundRect(t, new float[]{4 * dp, 4 * dp, o, o, o, o, 4 * dp, 4 * dp}, Path.Direction.CW);
            c.drawPath(pill, pt);
        }
        pt.setColor(Theme.alpha(accent(a, q), al));
        pill.rewind();
        t.set(l, y - hh, x - gap, y + hh);
        pill.addRoundRect(t, new float[]{14 * dp, 14 * dp, 4 * dp, 4 * dp, 4 * dp, 4 * dp, 14 * dp, 14 * dp}, Path.Direction.CW);
        c.drawPath(pill, pt);
        float bar = grab == id ? 1.2f * dp : 2 * dp;
        t.set(x - bar, y - hh - 3 * dp, x + bar, y + hh + 3 * dp);
        c.drawRoundRect(t, bar, bar, pt);
        Symbols.draw(c, icon, l + 17 * dp, y, 20 * dp, pt, Theme.alpha(onAccent(a, q), al), true);
    }

    private final Path pill = new Path(), sine = new Path();

    /** Avanzamento a tratti (corse, consegne): ogni tratto col suo colore, le tappe sono punti e un cursore dice dove si è. */
    private void steps(Canvas c, float l, float r, float y, float q, float al) {
        pt.setStyle(Paint.Style.FILL);
        float from = 0, wide = r - l, at = l + wide * clamp(a.part);
        for (int i = 0; i < a.steps.length; i++) {
            float x0 = l + wide * from + (i == 0 ? 0 : 1.5f * dp), x1 = l + wide * a.steps[i] - (i == a.steps.length - 1 ? 0 : 1.5f * dp);
            from = a.steps[i];
            if (x1 - x0 < dp) continue;
            int col = a.inks[i] == 0 ? accent(a, q) : 0xFF000000 | a.inks[i];
            t.set(x0, y - 3 * dp, x1, y + 3 * dp);
            pt.setColor(Theme.alpha(col, 0.32f * al));
            c.drawRoundRect(t, 3 * dp, 3 * dp, pt);
            if (at <= x0) continue;
            t.right = Math.min(x1, at);
            pt.setColor(Theme.alpha(col, al));
            c.drawRoundRect(t, 3 * dp, 3 * dp, pt);
        }
        for (float k : a.stops) {
            pt.setColor(Theme.alpha(surface(q), al));
            c.drawCircle(l + wide * k, y, 5.5f * dp, pt);
            pt.setColor(Theme.alpha(fg(q), (k <= a.part ? 1f : 0.45f) * al));
            c.drawCircle(l + wide * k, y, 3.5f * dp, pt);
        }
        pt.setColor(Theme.alpha(surface(q), al));
        c.drawCircle(at, y, 9.5f * dp, pt);
        pt.setColor(Theme.alpha(accent(a, q), al));
        c.drawCircle(at, y, 7.5f * dp, pt);
    }

    /** Avanzamento ondulato: la parte fatta ondeggia finché qualcosa va avanti e si distende quando è fermo. */
    private void wavy(Canvas c, float l, float r, float y, float f, float q, float al) {
        float x = l + (r - l) * f, amp = 3f * dp * (a.kind == IsolaItem.MEDIA ? wave.value : 1f) * (grab == SEEK ? 0f : 1f), len = 30 * dp;
        double ph = SystemClock.uptimeMillis() / 1000.0 * 3.2;
        pt.setStyle(Paint.Style.STROKE);
        pt.setStrokeCap(Paint.Cap.ROUND);
        pt.setStrokeWidth(4 * dp);
        pt.setColor(Theme.alpha(fg(q), 0.2f * al));
        if (x + 8 * dp < r) c.drawLine(x + 8 * dp, y, r, y, pt);
        sine.rewind();
        for (float k = l; ; k += 3 * dp) {
            float e = Math.min(k, x), edge = clamp(Math.min(e - l, x - e) / (14 * dp));
            float yy = y + (float) Math.sin((e - l) / len * Math.PI * 2 - ph) * amp * edge;
            if (k == l) sine.moveTo(e, yy);
            else sine.lineTo(e, yy);
            if (k >= x) break;
        }
        pt.setColor(Theme.alpha(accent(a, q), al));
        c.drawPath(sine, pt);
        pt.setStyle(Paint.Style.FILL);
        if (a.kind == IsolaItem.MEDIA) {
            float hh = grab == SEEK ? 11 * dp : 9 * dp;
            t.set(x - 2 * dp, y - hh, x + 2 * dp, y + hh);
            c.drawRoundRect(t, 2 * dp, 2 * dp, pt);
        }
    }

    /** Chi si muove da solo (musica, onde) chiede il prossimo fotogramma; tutto il resto lo fanno le molle. */
    private void animate(float o) {
        boolean music = a.kind == IsolaItem.MEDIA && wave.value > 0.01f && !resting();
        if (o > 0.3f && (music || a.part >= 0 && a.steps == null)) postInvalidateOnAnimation();
        else if (music && stage == COMPACT && (look.music < 2 || look.cover == 2 && a.cover != null)) postInvalidateDelayed(33);
        else if (o > 0.9f && a.kind == IsolaItem.CHARGE) postInvalidateDelayed(1600);
    }

    // ---------- risposta ----------

    private EditText typing;
    /** Ciò che si stava scrivendo quando una chiamata, un tocco fuori o altro ha chiuso l'isola: si ritrova riaprendo. */
    private static final java.util.Map<String, String> DRAFTS = new java.util.HashMap<>();
    private String draftKey = "";

    /** Indietro mentre si scrive: la finestra ha il fuoco, quindi tocca a lei rispondere. */
    @Override
    public boolean dispatchKeyEvent(android.view.KeyEvent e) {
        if (typing == null || e.getKeyCode() != android.view.KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(e);
        if (e.getAction() == android.view.KeyEvent.ACTION_UP) endTyping();
        return true;
    }

    boolean typing() {
        return typing != null;
    }

    private interface Answer {
        /** Vero se il testo è stato preso e la riga si può chiudere. */
        boolean take(String s);
    }

    /** Riga per scrivere al posto dei tasti: risposte e nuove attività. */
    private void type(String hint, int action, Answer to) {
        if (typing != null) return;
        float q = hue();
        typing = new EditText(getContext());
        typing.setHint(hint);
        typing.setHintTextColor(dimFg(q));
        typing.setTextColor(fg(q));
        typing.setTypeface(face != null && like() ? face : th.bodyFace);
        typing.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        typing.setSingleLine(true);
        typing.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        typing.setImeOptions(action);
        typing.setPadding(Math.round(18 * dp), 0, Math.round(18 * dp), 0);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(tonal(a, q));
        g.setCornerRadius(23 * dp);
        typing.setBackground(g);
        typing.setOnEditorActionListener((v, id, e) -> {
            String x = typing == null ? "" : typing.getText().toString().trim();
            if (x.isEmpty()) return true;
            boolean ok = to.take(x);
            host.buzz(ok);
            if (ok && typing != null) typing.setText(""); // inviato: non è più una bozza
            endTyping();
            return true;
        });
        draftKey = a.key + hint;
        String had = DRAFTS.remove(draftKey);
        if (had != null) {
            typing.setText(had);
            typing.setSelection(had.length());
        }
        LayoutParams lp = new LayoutParams(Math.round(openW() - 32 * dp), Math.round(46 * dp));
        lp.leftMargin = Math.round(left(openW()) + 16 * dp);
        lp.topMargin = Math.round(rowY);
        addView(typing, lp);
        host.typing(true);
        invalidate();
        typing.requestFocus();
        typing.postDelayed(this::keyboard, 120);
    }

    private void keyboard() {
        InputMethodManager im = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (im != null && typing != null) im.showSoftInput(typing, 0);
    }

    /** La tastiera si apre solo per la finestra attiva: se lo diventa tardi, la prima richiesta è andata persa. */
    @Override
    public void onWindowFocusChanged(boolean has) {
        super.onWindowFocusChanged(has);
        if (has && typing != null) {
            typing.requestFocus();
            typing.post(this::keyboard);
        }
    }

    /** Se mentre si scrive il testo sopra cambia altezza, la riga lo segue. */
    private void rowAt(float y) {
        rowY = y;
        if (typing == null) return;
        float k = y - ((LayoutParams) typing.getLayoutParams()).topMargin;
        if (Math.abs(k - typing.getTranslationY()) > 0.5f) typing.setTranslationY(k);
    }

    private void answer(Notification.Action x) {
        final IsolaItem i = a;
        type(x.title.toString(), EditorInfo.IME_ACTION_SEND, text -> {
            boolean ok = DotNotifications.reply(getContext(), x, text);
            if (ok && i.kind == IsolaItem.NOTE) host.dismiss(i);
            else if (!ok) android.widget.Toast.makeText(getContext(), T.t("Risposta non inviata: apri l'app"), android.widget.Toast.LENGTH_SHORT).show();
            return ok;
        });
    }

    /** Vero se c'era del testo, tenuto da parte. */
    boolean endTyping() {
        if (typing == null) return false;
        InputMethodManager im = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (im != null) im.hideSoftInputFromWindow(getWindowToken(), 0);
        String x = typing.getText().toString();
        if (!x.trim().isEmpty()) {
            if (DRAFTS.size() > 8) DRAFTS.clear();
            DRAFTS.put(draftKey, x);
        }
        removeView(typing);
        typing = null;
        touched = android.os.SystemClock.uptimeMillis(); // scrivere non è stare fermi: il tempo per richiudersi riparte da qui
        host.typing(false);
        if (stage == OPEN && buttons()) go(OPEN);
        invalidate();
        return !x.trim().isEmpty();
    }

    // ---------- comandi vocali e interruttori ----------

    /** Come si chiama l'isola per chi la comanda senza dito (Voice Access, Switch Access): ciò che mostra adesso. */
    String said() {
        if (a == null) return "";
        String x = a.kind == IsolaItem.PANEL ? T.t("Isola") : (a.title + " " + a.text).trim();
        return x.isEmpty() ? T.t("Isola") : x;
    }

    /** Tasti che si possono premere adesso. */
    List<RectF> spots() {
        List<RectF> l = new ArrayList<>();
        for (Btn b : pressable()) l.add(b.r);
        return l;
    }

    String said(int n) {
        List<Btn> l = pressable();
        return n < l.size() ? name(l.get(n)) : "";
    }

    boolean press(int n) {
        List<Btn> l = pressable();
        if (n >= l.size() || l.get(n).run == null) return false;
        touched = SystemClock.uptimeMillis();
        l.get(n).run.run();
        return true;
    }

    private List<Btn> pressable() {
        List<Btn> l = new ArrayList<>();
        if (stage == OPEN && typing == null) for (Btn b : btns) if (!b.r.isEmpty() && b.r.left >= s.left - dp && b.r.right <= s.right + dp && !name(b).isEmpty()) l.add(b);
        return l;
    }

    private String name(Btn b) {
        int i = 0; // quanti della stessa riga vengono prima
        for (Btn k : btns) {
            if (k == b) break;
            if (k.group == b.group) i++;
        }
        if (a.kind == IsolaItem.PANEL) {
            if (b.group == TABS || b.group == 6) return IsolaActs.name(b.label);
            if (b.group == 5) return ShadeNote.label(getContext(), b.label);
            if (b.group == 7) return i < mail.size() ? mail.get(i).title : "";
        }
        return b.label;
    }

    // ---------- dito ----------

    private float x0, y0;
    private int mode; // 0 niente ancora, 1 su o giù, 2 di lato, 3 cursore, 4 già usato
    private VelocityTracker vt;
    private final Runnable hold = this::held;

    private void held() {
        if (mode != 0 || a == null || a.kind == IsolaItem.PANEL) return;
        mode = 4;
        IsolaItem side = onBubble();
        if (side != null || stage == OPEN) {
            host.buzz(true);
            host.open(side != null ? side : a);
        }
        else act("isoHold", "app");
    }

    /** Il gesto scelto per questo movimento, da chiusa. */
    private void act(String key, String def) {
        if (a.kind == IsolaItem.HOME) { // qui valgono i gesti della fotocamera vuota
            if (key.equals("isoDown")) Isola.act(prefs.getString("isoBDown", "shade"), null);
            else if (key.equals("isoTap")) barTap(spot());
            else if (!key.equals("isoUp")) {
                Isola.act(prefs.getString("isoE" + key.substring(3), "none"), null);
            }
            return;
        }
        String id = prefs.getString(key, def);
        if ("open".equals(id)) {
            if (a.line() && a.kind != IsolaItem.CHARGE) { // niente da aprire: scuote la testa
                slide.velocity = 900 * dp;
                slide.tune(700f, 0.35f, 0.4f).to(0f, null);
            } else go(OPEN);
        } else Isola.act(id, a);
    }

    private final Runnable single = () -> {
        if (a != null && !over && stage != OPEN && stage != HIDDEN) act("isoTap", "open");
    };

    /** La bolla sotto al dito, o null. */
    private IsolaItem onBubble() {
        if (stage != COMPACT) return null;
        if (band()) {
            float z = ic() / 2 + 6 * dp;
            return second && b != null && x0 > inner(1) - z ? b : third && d != null && Math.abs(x0 - inner(-1)) < ic() / 2 + 3 * dp ? d : null;
        }
        if (b != null && split.value > 0.5f && x0 > s.right + 2 * dp) return b;
        return d != null && split2.value > 0.5f && x0 < s.left - 2 * dp ? d : null;
    }

    /** I tasti dell'altra pagina del pannello rapido sono disegnati, ma non si toccano. */
    private boolean reachable(Btn k) {
        return a.kind != IsolaItem.PANEL || k.group == TABS || home(k.group).equals(pages[page]);
    }

    /** Coordinate dello schermo: la finestra che riceve il dito è un'altra e cambia misura. */
    boolean touch(MotionEvent e, float x, float y) {
        if (a == null || over) return true; // sta uscendo: il dito non la può più trattenere
        touched = SystemClock.uptimeMillis();
        int slop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                x0 = x;
                y0 = y;
                mode = 0;
                finger = true;
                if (vt != null) vt.recycle();
                vt = VelocityTracker.obtain();
                track(e, x, y);
                down = null;
                grab = 0;
                if (stage == OPEN) for (Btn k : btns) if (reachable(k) && k.r.contains(x, y)) down = k;
                if (down != null) squeeze.tune(700f, 0.7f, 0.01f).to(1f, null);
                else {
                    press.tune(600f, 0.8f, 0.01f).to(1f, null);
                    hot = null;
                    if (stage == OPEN) for (Slot k : slides) if (Math.abs(y - k.y) < k.half && x > k.l - 40 * dp && x < k.r + 14 * dp && (k.page < 0 || k.page == page)) hot = k;
                    if (hot != null) mode = 3;
                    else postDelayed(hold, 420);
                }
                host.buzz(false);
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                track(e, x, y);
                float dx = x - x0, dy = y - y0;
                if (mode == 3) {
                    if (grab == 0) {
                        if (Math.hypot(dx, dy) < slop) return true;
                        if (Math.abs(dy) > Math.abs(dx)) { // sopra a un cursore ma verso l'alto o il basso: è l'isola che si muove
                            mode = 1;
                            hot = null;
                            return true;
                        }
                        grab = hot.id;
                        minutes0 = minutes;
                    }
                    drag(x, false);
                    return true;
                }
                if (mode == 0 && Math.hypot(dx, dy) > slop) {
                    removeCallbacks(hold);
                    if (down != null) squeeze.to(0f, null);
                    mode = Math.abs(dy) > Math.abs(dx) ? 1 : down != null && a.kind != IsolaItem.PANEL ? 4 : 2;
                }
                if (mode == 2 && stage == OPEN && a.kind == IsolaItem.PANEL) {
                    turn.stop();
                    float v = page - dx / Math.max(1, s.width());
                    turn.value = v < 0 ? v * 0.25f : v > pages.length - 1 ? pages.length - 1 + (v - pages.length + 1) * 0.25f : v;
                    invalidate();
                } else if (mode == 2) {
                    slide.stop();
                    slide.value = Spring.rubber(dx, 90 * dp);
                    invalidate();
                } else if (mode == 1) scrub(dy);
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                up(e, x, y, slop);
                return true;
            default:
                return true;
        }
    }

    private Slot hot;

    /** Un cursore sotto al dito: volume, torcia e minuti cambiano subito, il punto del brano solo al rilascio. */
    private void drag(float x, boolean end) {
        if (grab == RULER) {
            int was = Math.round(minutes);
            minutes = Math.max(1, Math.min(60, minutes0 - (x - x0) / (11 * dp)));
            if (Math.round(minutes) != was) host.buzz(false);
        } else {
            float f = clamp((x - hot.l) / Math.max(1, hot.r - hot.l)), old = grabAt;
            grabAt = f;
            if (grab == VOLUME && (end || Math.abs(f - old) > 0.01f)) {
                IsolaPhone.volume(getContext(), f);
                vol = f;
                volAt = SystemClock.uptimeMillis();
            } else if (grab >= LEVELS && (end || Math.abs(f - old) > 0.01f)) {
                if (grab - LEVELS != LIGHT) IsolaPhone.volume(getContext(), IsolaPhone.STREAMS[grab - LEVELS], f);
                else if (!IsolaPhone.light(getContext(), f)) { // si apre la pagina del permesso: l'isola lascia il posto
                    mode = 4;
                    grab = 0;
                    go(COMPACT);
                    return;
                }
                vols[grab - LEVELS] = f;
                volsAt = SystemClock.uptimeMillis();
            } else if (grab == TORCH && (end || Math.abs(f - old) > 0.01f)) IsolaPhone.torch(getContext(), f);
            else if (grab == SEEK && end) DotNotifications.seek((long) (f * DotNotifications.duration()));
        }
        invalidate();
    }

    private void up(MotionEvent e, float x, float y, int slop) {
        removeCallbacks(hold);
        track(e, x, y);
        finger = false;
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
        if (mode == 0 && Math.hypot(x - x0, y - y0) > slop) mode = Math.abs(y - y0) > Math.abs(x - x0) ? 1 : down != null && a.kind != IsolaItem.PANEL ? 4 : 2;
        if (mode == 3 && hot != null) {
            if (ok) {
                if (grab == 0 && hot.id == RULER) minutes0 = minutes = Math.max(1, Math.min(60, Math.round(minutes + (x - (hot.l + hot.r) / 2) / (11 * dp))));
                else {
                    grab = hot.id;
                    drag(x, true);
                }
                minutes = Math.round(minutes);
            }
        } else if (mode == 0 && ok) click();
        else if (mode == 1) release(y - y0, vy, ok);
        else if (mode == 2) sideways(x - x0, vx, ok);
        grab = 0;
        hot = null;
        mode = 4;
        invalidate();
    }

    private void sideways(float dx, float vx, boolean ok) {
        boolean far = ok && (Math.abs(dx) > 56 * dp || Math.abs(vx) > 700 * dp);
        if (stage == OPEN && a.kind == IsolaItem.PANEL) {
            int to = far ? Math.max(0, Math.min(pages.length - 1, page + (dx < 0 ? 1 : -1))) : page;
            turn.velocity = -vx / Math.max(1, s.width());
            turn.tune(330f, 0.86f, 0.002f).to(to, null);
            if (to != page) {
                page = to;
                host.buzz(false);
                go(OPEN);
            }
            return;
        }
        slide.velocity = vx * 0.3f;
        slide.tune(420f, 0.6f, 0.4f).to(0f, null);
        if (!far) return;
        boolean music = a.kind == IsolaItem.MEDIA;
        if (stage == OPEN) {
            if (!music) return;
            host.buzz(true);
            DotNotifications.control(dx < 0 ? 3 : 1);
            return;
        }
        String def = music && prefs.getInt("isolaSide", 0) == 1 ? dx < 0 ? "next" : "prev" : "away"; // la scelta della 1.0.58
        act((music ? "isoM" : "iso") + (dx < 0 ? "Left" : "Right"), def);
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
            if (stage == OPEN && buttons()) go(OPEN);
            return;
        }
        IsolaItem side = onBubble();
        if (side != null) {
            host.swap(side);
            return;
        }
        if (stage == COMPACT && a.kind != IsolaItem.HOME) { // anche con la musica o un timer, ora e batteria restano quelle di sempre
            String part = spot();
            if (!part.isEmpty()) {
                barTap(part);
                return;
            }
        }
        if (stage == OPEN) {
            if (a.kind == IsolaItem.PANEL) return;
            if (a.kind == IsolaItem.MEDIA || a.note != null || !a.pkg.isEmpty()) host.open(a);
            else go(COMPACT);
        } else if ("none".equals(prefs.getString(a.kind == IsolaItem.HOME ? "isoEDouble" : "isoDouble", "none"))) act("isoTap", "open");
        else if (SystemClock.uptimeMillis() - tapAt < 300) {
            tapAt = 0;
            removeCallbacks(single);
            act("isoDouble", "none");
        } else { // c'è un doppio tocco: il primo aspetta di sapere se ne arriva un altro
            tapAt = SystemClock.uptimeMillis();
            postDelayed(single, 300);
        }
    }

    private long tapAt;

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
            else if (ok && a.kind == IsolaItem.MEDIA && !more && dy > 34 * dp) { // tirata ancora in giù: volume e prossimi brani
                more = true;
                host.buzz(true);
                go(OPEN, Math.max(0, vy) * 0.3f);
            }
            else {
                h.velocity = vy * 0.5f;
                w.tune(430f * fast(), soft(0.74f), 0.4f).to(targetW(), null);
                h.tune(300f * fast(), soft(0.66f), 0.4f).to(targetH(), null);
                open.tune(420f, 1f, 0.004f).to(1f, null);
            }
        } else if (ok && dy > 20 * dp && a.kind == IsolaItem.HOME) {
            h.tune(420f, 0.55f, 0.4f).to(targetH(), null);
            act("isoDown", "open");
        } else if (ok && dy > 20 * dp && !"open".equals(prefs.getString("isoDown", "open"))) {
            h.tune(420f, 0.55f, 0.4f).to(targetH(), null);
            act("isoDown", "open");
        } else if (ok && dy > 20 * dp && (!a.line() || a.kind == IsolaItem.CHARGE)) go(OPEN, Math.max(0, vy) * 0.4f);
        else if (ok && dy < -8 * dp && stage == COMPACT && !"none".equals(prefs.getString("isoUp", "none"))) {
            h.tune(420f, 0.55f, 0.4f).to(targetH(), null);
            act("isoUp", "none");
        }
        else if (ok && dy < -8 * dp && stage == PEEK) go(COMPACT, vy * 0.3f);
        else h.tune(420f, 0.55f, 0.4f).to(targetH(), null);
    }

    @Override
    @SuppressLint("ClickableViewAccessibility") // riceve il dito solo mentre si scrive una risposta
    public boolean onTouchEvent(MotionEvent e) {
        if (typing != null && !touch().contains(e.getX(), e.getY())) { // il resto dello schermo: si smette di scrivere, e un secondo tocco chiude
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) endTyping();
            return true;
        }
        return touch(e, e.getX(), e.getY());
    }

    void stop() {
        removeCallbacks(hold);
        removeCallbacks(single);
        for (Spring k : springs()) k.stop();
    }

    long touched() {
        return touched;
    }

    // ---------- aiuti ----------

    private void font(Typeface f, float sp) {
        tp.setTypeface(face != null && like() ? face : f);
        tp.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp * look.text / 100f, getResources().getDisplayMetrics()));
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
