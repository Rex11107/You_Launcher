package it.rex.youlauncher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.TimeZone;

/** Widget integrato di You Launcher (scheda Material 3), disegnato interamente sul Canvas. */
class WidgetTile extends View {
    final Item item;
    private final Theme th;
    private final boolean h24;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();
    private final Paint bp = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Path clip = new Path();
    private final int[] loc = new int[2];
    private final Rect src = new Rect();
    private final Rect tb = new Rect();

    // ---------- animazioni ----------
    private static final long DIGIT_MS = 520, HAND_MS = 420;
    private final String[] aCur = new String[3], aPrev = new String[3];
    private final long[] aTime = new long[3];
    private boolean animating;
    private int lastMin = -1;
    private float fromMin;
    private long handTime;

    /** Progresso per carattere: le cifre appena cambiate si "accendono" punto per punto. */
    private float[] prog(int slot, String text) {
        String t = Text.normalize(text);
        long now = SystemClock.uptimeMillis();
        if (!t.equals(aCur[slot])) {
            if (aCur[slot] != null && Draw.anim) {
                aPrev[slot] = aCur[slot];
                aTime[slot] = now;
            }
            aCur[slot] = t;
        }
        if (aPrev[slot] == null) return null;
        float k = (now - aTime[slot]) / (float) DIGIT_MS;
        if (k >= 1f) {
            aPrev[slot] = null;
            return null;
        }
        animating = true;
        String pv = aPrev[slot];
        float[] out = new float[t.length()];
        for (int i = 0; i < t.length(); i++) {
            boolean changed = pv.length() != t.length() || pv.charAt(i) != t.charAt(i);
            out[i] = changed ? k : 1f;
        }
        return out;
    }

    private boolean chargeAnim;
    private final Rect visRect = new Rect();

    /** Fase 0..1 del ciclo di ricarica. */
    private float phase(long period) {
        return (SystemClock.uptimeMillis() % period) / (float) period;
    }

    @Override
    protected void onWindowVisibilityChanged(int v) {
        super.onWindowVisibilityChanged(v);
        long now = SystemClock.uptimeMillis();
        if (v == VISIBLE) {
            // tornando sulla home dopo un po', anelli e barre si riempiono da zero
            if (Draw.anim && now - hiddenAt > 8000) growAt = now;
            invalidate();
        } else hiddenAt = now;
    }

    private long growAt, hiddenAt = -10_000;

    /** Quanto è pieno un indicatore durante l'entrata (1 = al suo valore). */
    private float grow() {
        if (growAt == 0 || skin == PLAIN) return 1f;
        float k = (SystemClock.uptimeMillis() - growAt) / 1000f;
        if (k >= 1f) {
            growAt = 0;
            return 1f;
        }
        animating = true;
        return GROW.getInterpolation(Math.max(0f, k));
    }

    private static final android.view.animation.Interpolator GROW = Motion.spring(0.8f);

    /** Risposta al tocco: 0 morbida, 1 elastica, 2 spenta, 3 leggera. */
    static int press;
    /** Tempo minimo in cui il widget scende: anche un tocco velocissimo si vede. */
    private static final int SINK = 150;
    private long downAt;
    private boolean clicking;
    private final Runnable release = this::bounce;

    /** Il widget si abbassa sotto il dito e torna con una molla. */
    private void squeeze(android.view.MotionEvent e) {
        int a = e.getActionMasked();
        if (press == 2 || !Draw.anim || !isClickable()) return;
        if (a == android.view.MotionEvent.ACTION_DOWN) {
            removeCallbacks(release);
            downAt = SystemClock.uptimeMillis();
            float k = press == 1 ? 0.86f : press == 3 ? 0.965f : 0.91f;
            animate().scaleX(k).scaleY(k).setStartDelay(0).setDuration(SINK).setInterpolator(Motion.STANDARD).start();
        } else if (a == android.view.MotionEvent.ACTION_UP) postDelayed(release, Math.max(0, SINK - (SystemClock.uptimeMillis() - downAt)));
        else if (a == android.view.MotionEvent.ACTION_CANCEL) bounce();
    }

    /** Torna alla misura piena con una molla lenta, che supera di poco la misura e si ferma. */
    void bounce() {
        animate().scaleX(1f).scaleY(1f).setStartDelay(0).setDuration(Math.round((press == 1 ? 900 : press == 3 ? 420 : 680) * Motion.factor))
                .setInterpolator(Motion.spring(press == 1 ? 0.3f : press == 3 ? 0.7f : 0.45f)).start();
    }

    /** Con un tocco rapido l'azione aspetta che il widget sia sceso: così il movimento si vede prima che si apra altro. */
    @Override
    public boolean performClick() {
        long left = SINK + 50 - (SystemClock.uptimeMillis() - downAt);
        // contatore, dado e torcia agiscono sul posto: ogni tocco conta subito
        boolean here = "counter".equals(item.type) || "dice".equals(item.type) || "torch".equals(item.type);
        if (here || press == 2 || !Draw.anim || left <= 0 || left > SINK + 50 || !hasOnClickListeners()) return super.performClick();
        if (clicking) return true;
        clicking = true;
        postDelayed(() -> {
            clicking = false;
            super.performClick();
        }, left);
        return true;
    }

    WidgetTile(Context c, Item item, Theme th, boolean h24) {
        super(c);
        this.item = item;
        this.th = th;
        this.h24 = h24;
        role = roleOf(item.type);
    }

    // ---------- accessibilità: cosa legge TalkBack ----------

    /** Cosa legge TalkBack: calcolato al momento, così dice sempre lo stato attuale. */
    CharSequence a11yText() {
        String name = Widgets.name(item.type);
        String v = describe();
        return v == null || v.isEmpty() ? name : name + ": " + v;
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(android.view.accessibility.AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setContentDescription(a11yText());
        info.setClassName(android.widget.Button.class.getName());
    }

    /** Il contenuto del widget in parole. */
    private String describe() {
        java.text.DateFormat tf = android.text.format.DateFormat.getTimeFormat(getContext());
        switch (item.type) {
            case "clock_dots":
            case "clock_analog":
            case "clock_pill":
            case "clock_ring":
            case "clock_bare":
            case "clock_stack":
            case "clock_vertical":
                return tf.format(new Date());
            case "date_vertical":
            case "date_poster":
            case "date_big":
            case "date_dot":
            case "calendar":
            case "week":
            case "day":
                return new SimpleDateFormat("EEEE d MMMM", T.loc()).format(new Date());
            case "agenda": {
                java.util.List<NextEvent.Ev> evs = NextEvent.upcoming;
                if (evs == null || evs.isEmpty()) return T.t("Nessun evento nei prossimi 7 giorni");
                StringBuilder sb = new StringBuilder();
                long t = System.currentTimeMillis();
                for (int i = 0; i < Math.min(3, evs.size()); i++) {
                    if (i > 0) sb.append("; ");
                    sb.append(eventTitle(evs.get(i))).append(", ").append(NextEvent.when(evs.get(i), t, h24));
                }
                return sb.toString();
            }
            case "smartspace":
            case "event_vertical":
            case "glance": {
                String d = new SimpleDateFormat("EEEE d MMMM", T.loc()).format(new Date());
                if (State.wOk) d += ", " + State.wTemp + "°, " + T.t(State.describe(State.wCode));
                NextEvent.Ev e = NextEvent.current;
                if (e != null) d += ". " + NextEvent.when(e, System.currentTimeMillis(), h24) + ": " + eventTitle(e);
                else if (!NextEvent.permitted) d += ". " + T.t("Tocca per vedere i prossimi eventi");
                return d;
            }
            case "weather":
            case "weather_week":
            case "weather_hours":
            case "weather_vertical":
                return State.wOk ? State.wTemp + "°, " + T.t(State.describe(State.wCode))
                        + (State.wCity.isEmpty() ? "" : ", " + State.wCity) : T.t("Tocca per il meteo");
            case "battery_ring":
            case "battery_pill":
            case "battery_dots":
            case "battery_vertical":
                return State.battery < 0 ? "" : State.battery + "%" + (State.charging ? ", " + T.t("in carica") : "");
            case "alarm":
                return State.nextAlarm.isEmpty() ? T.t("Nessuna sveglia") : State.nextAlarm;
            case "steps":
                return State.steps + " " + T.t("passi");
            case "moon":
                return T.t(moonName(moonAge()));
            case "sun":
                return State.sunrise.isEmpty() ? "" : State.sunrise + " – " + State.sunset;
            case "counter":
                return String.valueOf(WData.getLong(item, "n", 0));
            case "note":
                return WData.get(item, "t", "");
            case "proverb":
                return proverb(item);
            case "media":
                return DotNotifications.mActive ? DotNotifications.mTitle + " " + DotNotifications.mArtist
                        : T.t("Niente in riproduzione");
            case "usage":
                return Usage.permitted ? T.t("Oggi: ") + Usage.fmt(Usage.total) : T.t("Tocca per attivare");
            case "focus":
                return Usage.focusActive ? T.t("Attivo") : T.t("Spento");
            case "torch":
                return State.torchOn ? T.t("Attivo") : T.t("Spento");
            default:
                return "";
        }
    }

    /** Tono 3: trasparente, il widget sta direttamente sullo sfondo (come i widget "Trasparenti" di iOS 26). */
    private boolean clear() {
        return item.tone == 3;
    }

    // ---------- aspetto scelto per questo widget ----------

    /** Carattere, colore e misura generali dei widget; ogni widget può averne di suoi. */
    static String globalFont = "", globalColor = "";
    /** Sfondo sfocato per i widget "Vetro" quando il materiale generale non è il vetro (null = non serve o non c'è). */
    static Bitmap ownGlass;

    /** Look generale: "you" (Material You), "dots" (puntini) o "plain" (essenziale). Ogni widget può averne uno suo ("skin"). */
    static String globalSkin = "you";
    private static final int YOU = 0, DOTS = 1, PLAIN = 2;
    private int skin = PLAIN;
    /** Ruolo di colore del tipo di widget nei look nuovi: 1 primario, 2 secondario, 3 terziario, 4 neutro. */
    private final int role;

    static String[][] skins() {
        return new String[][]{{"you", "Material You"}, {"dots", T.t("Puntini")}, {"plain", T.t("Essenziale")}};
    }

    private static int roleOf(String type) {
        switch (type) {
            case "weather": case "weather_week": case "weather_hours": case "sun": case "steps": case "clock_pill": return 1;
            case "clock_dots": case "clock_analog": case "clock_stack": case "clock_ring": case "year": case "day": case "compass": case "torch": case "focus": return 2;
            case "date_big": case "date_dot": case "countdown": case "counter": case "note": case "battery_ring": case "battery_pill": return 3;
            default: return 4;
        }
    }

    /** Ruolo in uso: solo sul fondo tonale e senza un colore scelto a mano. Con i puntini la scheda resta neutra. */
    private int role() {
        return skin == PLAIN || wallish() || pal != null ? 0 : skin == DOTS ? 4 : hue();
    }

    /** Colori dei widget: 0 diversi per tipo, 1 tutti primari, 2 secondari, 3 terziari, 4 neutri. */
    static int globalHue;

    private int hue() {
        return "a1".equals(colorKey) ? 1 : globalHue > 0 ? globalHue : role;
    }

    /** Famiglia dell'accento: con schede neutre resta il primario; nei puntini segue il tipo solo se i colori sono diversi. */
    private int accFam() {
        int h = hue();
        if (skin == DOTS && globalHue == 0 && h != 3) h = 1;
        return h == 2 ? Palette.A2 : h == 3 ? Palette.A3 : Palette.A1;
    }

    /** Tono della tinta del ruolo; per il neutro l'accento resta il primario. */
    private int rt(int t, boolean accent) {
        int r = role();
        return 0xFF000000 | th.palette.tone(accent ? accFam() : r == 1 ? Palette.A1 : r == 2 ? Palette.A2 : r == 3 ? Palette.A3 : Palette.N2, t);
    }

    private static Typeface bold, boldOf;

    /** Cifre decise, nel carattere del telefono o in quello scelto per tutto il launcher. */
    private static Typeface boldNum() {
        Typeface base = Fonts.custom != null ? Fonts.custom : Fonts.light;
        if (bold == null || boldOf != base) {
            boldOf = base;
            bold = android.os.Build.VERSION.SDK_INT >= 28 ? Typeface.create(base, 600, false) : Typeface.create(base, Typeface.BOLD);
        }
        return bold;
    }

    private String readData;
    private String look = "", colorKey = "";
    private int shapeOwn = Shapes.INHERIT;
    private float sizeOwn = 1f;
    private Typeface face;
    /** Toni del colore scelto (null = colori del tema). */
    private Palette pal;
    private int fam = Palette.A1, exact;

    /** Rilegge le scelte del widget solo se sono cambiate. */
    private void readLook() {
        String sig = item.data + "|" + globalFont + "|" + globalColor + "|" + globalSkin;
        if (sig.equals(readData)) return;
        readData = sig;
        shapeOwn = Shapes.parse(WData.get(item, "shape", ""), Shapes.INHERIT);
        look = WData.get(item, "style", "");
        String sk = WData.get(item, "skin", "");
        if (sk.isEmpty()) sk = globalSkin;
        skin = "plain".equals(sk) ? PLAIN : "dots".equals(sk) ? DOTS : YOU;
        String f = WData.get(item, "font", "");
        face = Fonts.face(getContext(), f.isEmpty() ? globalFont : f);
        try {
            sizeOwn = Math.max(0.6f, Math.min(1.5f, Float.parseFloat(WData.get(item, "size", "1"))));
        } catch (Exception e) {
            sizeOwn = 1f;
        }
        String c = WData.get(item, "color", "");
        colorKey = c.isEmpty() ? globalColor : c;
        pal = null;
        fam = Palette.A1;
        exact = 0;
        if (colorKey.equals("a1") || colorKey.equals("a2") || colorKey.equals("a3")) {
            pal = th.palette;
            fam = colorKey.equals("a1") ? Palette.A1 : colorKey.equals("a2") ? Palette.A2 : Palette.A3;
            if (colorKey.equals("a1")) pal = null; // il colore del tema, anche se quello generale è un altro
        } else if (colorKey.startsWith("#")) {
            try {
                exact = 0xFF000000 | Color.parseColor(colorKey);
                pal = Palette.of(getContext(), exact);
                float[] hsv = new float[3];
                Color.colorToHSV(exact, hsv);
                if (hsv[1] < 0.12f) fam = Palette.N1; // bianco, nero e grigi restano senza tinta
            } catch (Exception ignored) {
                exact = 0;
            }
        }
    }

    private int ct(int t) {
        return 0xFF000000 | pal.tone(fam, t);
    }

    /** Colore diretto sullo sfondo del telefono: quello scelto, tale e quale. */
    private int wallOwn() {
        return exact != 0 ? exact : ct(th.darkOnWall ? 35 : 80);
    }

    private Typeface num() { return face != null ? face : skin == PLAIN ? th.numFace : boldNum(); }
    private Typeface lab() { return face != null ? face : th.labelFace; }
    private Typeface body() { return face != null ? face : th.bodyFace; }
    /** Titoli corti: decisi in Material You, a puntini dove si può, normali in Essenziale. */
    private Typeface head() { return skin == PLAIN ? title() : num(); }
    private Typeface title() { return face != null ? face : th.titleFace; }
    /** Chi ingrandisce il testo in Android lo vuole più grande anche qui; oltre 1,3 i widget piccoli non ce la fanno. */
    static float bigText = 1f;
    private float zoom() { return Math.max(0.6f, Math.min(1.5f, th.widgetScale * sizeOwn)) * fitBig; }

    /** Quanto il testo grande di Android ingrandisce questo widget: solo finché il contenuto resta nella scheda. */
    private float fitBig = 1f;
    private boolean measuring;
    private long fitAt;
    private String fitKey = "";

    /**
     * Disegna il contenuto in piccolo e cerca l'ingrandimento più grande che non tocca il bordo della forma.
     * Si rifà ogni tanto, perché il contenuto cambia, ma può solo ridursi: così il widget non cambia misura da solo.
     */
    private void fitBig(float W, float H) {
        if (measuring) return;
        if (bigText <= 1f || "photo".equals(item.type) || "smartspace".equals(item.type)) { fitBig = 1f; return; }
        String key = W + "|" + H + "|" + bigText + "|" + th.widgetScale + "|" + sizeOwn + "|" + item.type + "|" + item.data + "|" + shapeId();
        long now = android.os.SystemClock.uptimeMillis();
        boolean same = key.equals(fitKey);
        if (same && now - fitAt < 5000) return;
        fitKey = key;
        fitAt = now;
        float max = same ? fitBig : bigText;
        fitBig = 1f;
        if (max <= 1f) return;
        measuring = true;
        try {
            float k = 96f / Math.max(W, H);
            int bw = Math.max(1, Math.round(W * k)), bh = Math.max(1, Math.round(H * k));
            Bitmap in = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888), out = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(in);
            c.scale(k, k);
            onDraw(c);
            c = new Canvas(out);
            c.scale(k, k);
            Paint q = new Paint();
            q.setColor(0xFF000000);
            if (clear()) c.drawRect(0, 0, W, H, q);
            else c.drawPath(shapePath(W, H), q);
            int[] a = new int[bw * bh], b = new int[bw * bh];
            in.getPixels(a, 0, bw, 0, 0, bw, bh);
            out.getPixels(b, 0, bw, 0, 0, bw, bh);
            fitBig = WidgetBox.fits(a, b, bw, bh, max);
        } catch (Throwable t) {
            fitBig = 1f;
        } finally {
            measuring = false;
        }
    }

    private int bgColor() {
        if (clear()) return 0;
        if (item.tone == 4) {
            // velo sottile: scuro sotto testi chiari, chiaro sotto testi scuri, appena tinto del colore scelto
            int c = pal != null ? ct(th.darkOnWall ? 92 : 14) : th.palette.tone(Palette.N2, th.darkOnWall ? 95 : 12);
            return Theme.alpha(0xFF000000 | c, 0.42f);
        }
        if (role() > 0) {
            if (item.tone == 2) return rt(th.light ? 40 : 80, true);
            if (role() == 4 && item.tone == 0) return th.tile;
            int t = role() == 4 ? (th.light ? 84 : 24) : item.tone == 1 ? (th.light ? 80 : 40) : th.light ? 90 : 30;
            return (th.tile & 0xFF000000) | (rt(t, false) & 0xFFFFFF);
        }
        if (pal != null) {
            int c = ct(item.tone == 1 ? (th.light ? 80 : 32) : item.tone == 2 ? (th.light ? 40 : 80) : th.light ? (skin == YOU ? 89 : 91) : skin == YOU ? 30 : 18);
            return item.tone == 2 ? c : (th.tile & 0xFF000000) | (c & 0xFFFFFF);
        }
        return item.tone == 1 ? th.tileAlt : item.tone == 2 ? th.accent : th.tile;
    }

    /** Il testo sta sullo sfondo del telefono, nudo (trasparente) o dietro un vetro: segue i colori dello sfondo. */
    private boolean wallish() {
        return item.tone >= 3;
    }

    private int fg() {
        if (role() > 0) return item.tone == 2 ? rt(th.light ? 100 : 20, true) : rt(th.light ? 10 : 93, false);
        if (pal != null) return wallish() ? wallOwn() : item.tone == 2 ? ct(th.light ? 100 : 20) : ct(th.light ? 10 : 93);
        return wallish() ? th.onWall : item.tone == 1 ? th.onTileAlt : item.tone == 2 ? th.onAccent : th.onTile;
    }

    private int sub() {
        if (role() > 0) return Theme.alpha(fg(), 0.78f);
        if (pal != null) return Theme.alpha(fg(), 0.78f);
        if (wallish()) return Theme.alpha(th.onWall, 0.78f);
        if (item.tone == 2) return Theme.alpha(th.onAccent, 0.8f);
        if (item.tone == 1) return Theme.alpha(th.onTileAlt, 0.6f);
        return th.sub;
    }

    private int acc() {
        if (role() > 0) return item.tone == 2 ? fg() : rt(th.light ? (item.tone == 1 ? 32 : 40) : item.tone == 1 ? 88 : 80, true);
        if (skin != PLAIN && wallish() && pal == null) return rt(th.darkOnWall ? 35 : 80, true);
        if (pal != null) return wallish() || item.tone == 2 ? fg() : ct(th.light ? 38 : 80);
        if (item.tone == 4) return th.palette.tone(Palette.A1, th.darkOnWall ? 35 : 80);
        return wallish() ? th.onWall : item.tone == 2 ? th.onAccent : th.accent;
    }

    /** Accento per le scritte: più chiaro del blu pieno, così si legge sulla tessera. */
    private int accT() {
        if (pal != null || item.tone == 4 || role() > 0 || skin != PLAIN) return acc();
        return wallish() ? th.onWall : item.tone == 2 ? th.onAccent : th.accentText;
    }

    /** Colore di testi e simboli sopra una parte riempita con fill. */
    private int on(int fill) {
        if (item.tone == 2) return 0xFF000000 | bgColor();
        if (role() > 0) return rt(th.light ? 100 : 20, true);
        if (skin != PLAIN && wallish() && pal == null) return rt(th.darkOnWall ? 100 : 20, true);
        if (pal == null && !wallish()) return th.onAccent;
        return Theme.contrast(fill, 0xFF101014) >= Theme.contrast(fill, 0xFFFFFFFF) ? 0xFF101014 : 0xFFFFFFFF;
    }

    /** Altezza della parte disegnata: senza la riga del nome sotto il widget, se i nomi sono accesi. */
    private float contentH() {
        float H = getHeight();
        if (!th.widgetLabels || "smartspace".equals(item.type)) return H;
        return Math.max(1f, H - labelH());
    }

    private float labelH() {
        return 20f * getResources().getDisplayMetrics().density;
    }

    /** Forma generale dei widget e forme per categoria (vedi Widgets.category). */
    static int globalShape = Shapes.AUTO;
    static java.util.Map<String, String> categoryShapes = new java.util.HashMap<>();

    /** Forma di questo widget: la sua, poi quella della categoria, poi quella generale. */
    private int shapeId() {
        readLook();
        int s = shapeOwn;
        if (s == Shapes.INHERIT) s = Shapes.parse(categoryShapes.get(Widgets.category(item.type)), Shapes.INHERIT);
        return s == Shapes.INHERIT ? globalShape : s;
    }

    /** Nel look Material You alcuni widget hanno la forma che li fa riconoscere; gli altri seguono la misura. */
    private int skinShape() {
        if (item.w != item.h) return Shapes.AUTO;
        boolean one = item.w == 1;
        switch (item.type) {
            case "clock_analog": return 8;
            case "clock_ring": case "compass": return 0;
            case "date_dot": return 5;
            case "alarm": return one ? 8 : Shapes.AUTO;
            case "weather": return one ? 6 : Shapes.AUTO;
            case "torch": return State.torchOn ? 8 : Shapes.AUTO;
            case "focus": return one && Usage.focusActive ? 8 : Shapes.AUTO;
            default: return Shapes.AUTO;
        }
    }

    private Path shapePath(float W, float H) {
        return shapePath(W, H, 0);
    }

    /** Forma della scheda; automatica = cerchio (1×1), pillola (una sola riga o colonna) o rettangolo arrotondato. */
    private Path shapePath(float W, float H, float in) {
        int id = shapeId();
        if (id == Shapes.AUTO && skin == YOU) id = skinShape();
        if (id >= 0) return Shapes.path(id, W, H, in);
        Path s = new Path();
        float m = Math.min(W, H);
        if (item.w == 1 && item.h == 1) {
            s.addCircle(W / 2f, H / 2f, m / 2f - in, Path.Direction.CW);
        } else if (item.w == 1 || item.h == 1) {
            s.addRoundRect(in, in, W - in, H - in, m / 2f, m / 2f, Path.Direction.CW);
        } else {
            float r = Theme.radius(m, getResources().getDisplayMetrics().density);
            if (th.smooth) return Theme.smoothRect(in, in, W - in, H - in, r);
            s.addRoundRect(in, in, W - in, H - in, r, r, Path.Direction.CW);
        }
        return s;
    }

    // riquadro del contenuto e misura (in celle) del disegno che si sta usando
    private final WidgetBox box = new WidgetBox();
    private int dw = 1, dh = 1;
    private boolean turned;
    private static final int[][] ANY = {};

    /** Sceglie il riquadro in cui disegnare il contenuto, per qualsiasi misura e forma. */
    private void layoutBox(float W, float H) {
        float dp = getResources().getDisplayMetrics().density, m = Math.min(W, H);
        int id = shapeId();
        boolean slim = item.w == 1 || item.h == 1;
        // i disegni a una riga, a una colonna e 1×1 stanno già dentro un cerchio o una pillola
        float in = clear() || id < 0 ? 0 : Math.max(0, Shapes.inset(id) - (slim ? 0.22f : 0)) * m;
        int[][] designs;
        boolean left = false;
        switch (item.type) {
            case "photo": in = 0; designs = ANY; break; // riempie tutta la forma
            case "date_vertical": case "weather_vertical": case "clock_pill": case "clock_bare": case "clock_stack":
            case "clock_vertical": case "battery_vertical": case "event_vertical": case "date_poster":
                designs = ANY; // si impaginano da soli su qualsiasi proporzione
                break;
            case "clock_dots": designs = H > W * 1.2f || !look.isEmpty() ? ANY : Widgets.baseSizes(item.type); break;
            case "agenda": designs = item.w >= 2 && item.h >= 2 ? ANY : Widgets.baseSizes(item.type); break;
            case "smartspace": in = 0; left = true; designs = Widgets.baseSizes(item.type); break;
            default: designs = Widgets.baseSizes(item.type);
        }
        // widget a striscia (settimana, giornata, batteria…) in verticale: si ruota, come la Data verticale
        turned = H > W * 1.6f && designs.length > 0 && !"smartspace".equals(item.type);
        for (int[] d : designs) if (d[0] <= d[1]) turned = false;
        if (turned) box.fit(H, W, item.h, item.w, designs, 12f * dp, in, false);
        else box.fit(W, H, item.w, item.h, designs, 12f * dp, in, left);
        dw = box.cols;
        dh = box.rows;
    }

    private boolean isCircle() {
        return dw == 1 && dh == 1;
    }

    @Override
    protected void onDraw(Canvas cv) {
        float W = getWidth(), H = contentH();
        if (W <= 0 || H <= 0) return;
        readLook();
        fitBig(W, H);
        animating = false;
        chargeAnim = false;
        Draw.face = face;
        Draw.numFace = num();
        Draw.dots = skin == DOTS;
        boolean space = "smartspace".equals(item.type);
        // At a Glance sta direttamente sullo sfondo, senza scheda, come sui Pixel
        if (!space && !measuring) drawShape(cv, W, H);
        if (th.widgetLabels && !space && !measuring) {
            // nome del widget sotto la scheda, come su One UI
            float lh = labelH();
            p.setTypeface(body());
            p.setTextSize(lh * 0.62f);
            p.setColor(th.onWall);
            p.setTextAlign(Paint.Align.CENTER);
            if (th.wall) p.setShadowLayer(lh * 0.15f, 0, lh * 0.03f, th.darkOnWall ? 0x33FFFFFF : 0x66000000);
            String n = Widgets.name(item.type);
            cv.drawText(fit(n, lh * 0.62f, W), W / 2f, getHeight() - lh * 0.28f, p);
            p.clearShadowLayer();
            p.setTextAlign(Paint.Align.LEFT);
        }
        // widget trasparente: un'ombra leggera tiene leggibili testi e simboli su qualsiasi sfondo
        if (wallish() && !measuring) {
            shade(true);
        }
        cv.save();
        float z = zoom();
        if (!space && z != 1f && !"photo".equals(item.type)) {
            if (z > 1f) cv.clipPath(shapePath(W, H));
            cv.scale(z, z, W / 2f, H / 2f);
        }
        layoutBox(W, H);
        if (turned) {
            cv.translate(0, H);
            cv.rotate(-90);
        }
        cv.translate(box.x, box.y);
        W = box.w;
        H = box.h;
        switch (item.type) {
            case "smartspace": smartspace(cv, W, H); break;
            case "clock_dots": if (!digital(cv, W, H)) clockDots(cv, W, H); break;
            case "clock_analog": clockAnalog(cv, W, H); break;
            case "clock_pill": if (!digital(cv, W, H)) clockPill(cv, W, H); break;
            case "clock_bare": if (!digital(cv, W, H)) clockBare(cv, W, H); break;
            case "clock_stack": if (!digital(cv, W, H)) clockStack(cv, W, H); break;
            case "date_vertical": dateVertical(cv, W, H); break;
            case "weather_vertical": weatherVertical(cv, W, H); break;
            case "clock_vertical": clockVertical(cv, W, H); break;
            case "battery_vertical": batteryVertical(cv, W, H); break;
            case "event_vertical": eventVertical(cv, W, H); break;
            case "date_poster": datePoster(cv, W, H); break;
            case "date_big": dateBig(cv, W, H); break;
            case "date_dot": dateDot(cv, W, H); break;
            case "calendar": calendar(cv, W, H); break;
            case "weather": weather(cv, W, H); break;
            case "weather_week": weatherWeek(cv, W, H); break;
            case "battery_ring": batteryRing(cv, W, H); break;
            case "battery_pill": batteryPill(cv, W, H); break;
            case "battery_dots": batteryDots(cv, W, H); break;
            case "alarm": alarm(cv, W, H); break;
            case "search": search(cv, W, H); break;
            case "compass": compass(cv, W, H); break;
            case "countdown": countdown(cv, W, H); break;
            case "world_clock": worldClock(cv, W, H); break;
            case "steps": steps(cv, W, H); break;
            case "photo": photo(cv, W, H); break;
            case "year": year(cv, W, H); break;
            case "day": dayProgress(cv, W, H); break;
            case "clock_ring": clockRing(cv, W, H); break;
            case "moon": moon(cv, W, H); break;
            case "sun": sun(cv, W, H); break;
            case "weather_hours": weatherHours(cv, W, H); break;
            case "counter": counter(cv, W, H); break;
            case "proverb": proverb(cv, W, H); break;
            case "dice": dice(cv, W, H); break;
            case "week": week(cv, W, H); break;
            case "storage": storage(cv, W, H); break;
            case "note": note(cv, W, H); break;
            case "torch": torch(cv, W, H); break;
            case "media": media(cv, W, H); break;
            case "usage": usage(cv, W, H); break;
            case "focus": focus(cv, W, H); break;
            case "glance": glance(cv, W, H); break;
            case "agenda": agenda(cv, W, H); break;
        }
        cv.restore();
        Draw.face = Draw.numFace = null;
        Draw.dots = false;
        p.clearShadowLayer();
        if (measuring) return;
        if (animating) postInvalidateOnAnimation();
        // l'animazione di ricarica continua solo se si vede davvero (pagina corrente, home non coperta)
        else if (chargeAnim && getWindowVisibility() == VISIBLE && isShown() && getGlobalVisibleRect(visRect))
            postInvalidateDelayed(50);
    }

    private void drawShape(Canvas cv, float W, float H) {
        p.setStyle(Paint.Style.FILL);
        float m = Math.min(W, H);
        if (clear()) return; // trasparente: nessuna scheda
        if (item.tone == 4) drawGlass(cv, W, H, th.glassBmp != null ? th.glassBmp : ownGlass);
        else if (th.glass && item.tone == 0) drawGlass(cv, W, H, th.glassBmp);
        p.setColor(bgColor());
        cv.drawPath(shapePath(W, H), p);
        if (item.tone == 4) {
            // riflesso sul bordo: più chiaro in alto, svanisce verso il basso
            float lw = Math.max(1f, 1.2f * getResources().getDisplayMetrics().density);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(lw);
            p.setColor(0xFFFFFFFF);
            p.setShader(new android.graphics.LinearGradient(0, 0, W * 0.3f, H, new int[]{0x8CFFFFFF, 0x1FFFFFFF, 0x40FFFFFF},
                    new float[]{0f, 0.55f, 1f}, android.graphics.Shader.TileMode.CLAMP));
            cv.drawPath(shapePath(W, H, lw / 2f), p);
            p.setShader(null);
            p.setStyle(Paint.Style.FILL);
        }
        if (th.stroke != 0 && item.tone == 0) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f, getResources().getDisplayMetrics().density));
            p.setColor(th.stroke);
            cv.drawPath(shapePath(W, H, 1), p);
            p.setStyle(Paint.Style.FILL);
        }
    }

    /** Vetro smerigliato: la parte di sfondo sfocato che sta dietro la tessera. */
    private void drawGlass(Canvas cv, float W, float H, Bitmap g) {
        View root = getRootView();
        // fuori dalla home (anteprime) non c'è uno sfondo dietro da sfocare
        if (g == null || root == null || root.getWidth() == 0 || !isAttachedToWindow()) return;
        getLocationOnScreen(loc);
        float sx = g.getWidth() / (float) root.getWidth();
        float sy = g.getHeight() / (float) root.getHeight();
        src.set(Math.round(loc[0] * sx), Math.round(loc[1] * sy),
                Math.round((loc[0] + W) * sx), Math.round((loc[1] + H) * sy));
        cv.save();
        cv.clipPath(shapePath(W, H));
        rf.set(0, 0, W, H);
        cv.drawBitmap(g, src, rf, bp);
        cv.restore();
    }

    private String time(String pattern24, String pattern12) {
        return new SimpleDateFormat(h24 ? pattern24 : pattern12, T.loc()).format(new Date());
    }

    // ---------- orologi ----------

    private void clockDots(Canvas cv, float W, float H) {
        if (H > W * 1.2f) {
            clockStack(cv, W, H);
            return;
        }
        float pad = Math.min(W, H) * 0.22f;
        String t = time("HH:mm", "h:mm");
        float h = Math.min(H - pad * 2, H * 0.62f);
        if (dh >= 2) h = H * 0.42f;
        Draw.big(cv, th, t, W / 2f, dh >= 2 ? H * 0.42f : H / 2f, h, W - pad * 2,
                fg(), ":", acc(), 0, p, true, prog(0, t));
        if (dh >= 2) {
            String d = new SimpleDateFormat("EEEE d MMMM", T.loc()).format(new Date());
            Draw.label(cv, th, d, W / 2f, H * 0.82f, H * 0.075f, sub(), 0, p, W - pad * 2);
        }
    }

    private void clockAnalog(Canvas cv, float W, float H) {
        float cx = W / 2f, cy = H / 2f;
        float R = Math.min(W, H) / 2f;
        p.setStyle(Paint.Style.FILL);
        dial(cv, cx, cy, R);
        p.setStyle(Paint.Style.FILL);
        // tacche a puntini
        p.setColor(Theme.alpha(fg(), 0.35f));
        for (int i = 0; i < 12 && look.isEmpty(); i++) {
            if (i == 6) continue; // al suo posto c'è il punto rosso
            double a = Math.PI * 2 * i / 12;
            float rr = R * (i % 3 == 0 ? 0.035f : 0.022f);
            cv.drawCircle(cx + (float) Math.sin(a) * R * 0.8f, cy - (float) Math.cos(a) * R * 0.8f, rr, p);
        }
        Calendar c = Calendar.getInstance();
        int curMin = c.get(Calendar.MINUTE);
        float min = curMin;
        if (lastMin >= 0 && curMin != lastMin && Draw.anim) {
            int delta = (curMin - lastMin + 60) % 60;
            if (delta <= 2) {
                fromMin = lastMin;
                handTime = SystemClock.uptimeMillis();
            }
        }
        lastMin = curMin;
        if (handTime > 0) {
            float k = (SystemClock.uptimeMillis() - handTime) / (float) HAND_MS;
            if (k < 1f) {
                float delta = (curMin - fromMin + 60) % 60;
                min = fromMin + delta * Draw.easeOutBack(k);
                animating = true;
            } else handTime = 0;
        }
        float hr = c.get(Calendar.HOUR) + min / 60f;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        // minuti: sottile e grigia
        boolean fine = "fine".equals(look), bold = "cookie".equals(look) || "minimal".equals(look);
        p.setStrokeWidth(R * (fine ? 0.025f : bold ? 0.13f : 0.07f));
        p.setColor(bold ? acc() : sub());
        double am = Math.PI * 2 * min / 60;
        float ml = R * ("four".equals(look) || "numbers".equals(look) ? 0.56f : 0.66f);
        cv.drawLine(cx, cy, cx + (float) Math.sin(am) * ml, cy - (float) Math.cos(am) * ml, p);
        // ore: spessa
        p.setStrokeWidth(R * (fine ? 0.05f : 0.16f));
        p.setColor(fg());
        double ah = Math.PI * 2 * hr / 12;
        cv.drawLine(cx, cy, cx + (float) Math.sin(ah) * R * 0.42f, cy - (float) Math.cos(ah) * R * 0.42f, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(acc());
        if (look.isEmpty()) cv.drawCircle(cx, cy + R * 0.8f, R * 0.055f, p);
        p.setColor(fg());
        cv.drawCircle(cx, cy, R * 0.06f, p);
    }

    /**
     * Orologio a pillola in due toni (Material 3 Expressive): le ore dentro una capsula piena nel colore
     * d'accento, i minuti accanto (o sotto, nella versione verticale) sul fondo del widget.
     */
    private void clockPill(Canvas cv, float W, float H) {
        String hh = time("HH", "hh"), mm = time("mm", "mm");
        int fillText = on(wallish() ? wallAccent() : acc());
        p.setStyle(Paint.Style.FILL);
        p.setColor(wallish() ? wallAccent() : acc());
        if (H > W) {
            float in = W * 0.1f, r = (W - in * 2) / 2f;
            rf.set(in, in, W - in, H / 2f - in * 0.3f);
            cv.drawRoundRect(rf, r, r, p);
            fitText(cv, hh, W / 2f, rf.centerY(), rf.width() * 0.72f, rf.height() * 0.5f, fillText, num(), 0);
            fitText(cv, mm, W / 2f, H * 0.75f - in * 0.3f, rf.width() * 0.72f, rf.height() * 0.5f, fg(), num(), 0);
        } else {
            float in = H * 0.1f, r = Math.min(H - in * 2, W / 2f - in * 1.3f) / 2f;
            rf.set(in, in, W / 2f - in * 0.3f, H - in);
            cv.drawRoundRect(rf, r, r, p);
            fitText(cv, hh, rf.centerX(), H / 2f, rf.width() * 0.62f, rf.height() * 0.52f, fillText, num(), 0);
            fitText(cv, mm, W * 0.75f - in * 0.3f, H / 2f, rf.width() * 0.62f, rf.height() * 0.52f, fg(), num(), 0);
        }
    }

    /** Stili degli orologi: {chiave, nome}; il primo è quello di serie. */
    static String[][] styles(String type) {
        switch (type) {
            case "clock_analog":
                return new String[][]{{"", T.t("Puntini")}, {"ticks", T.t("Tacche")}, {"four", T.t("Quattro numeri")},
                        {"numbers", T.t("Tutti i numeri")}, {"cookie", T.t("Biscotto")}, {"fine", T.t("Sottile")}, {"minimal", T.t("Solo lancette")}};
            case "clock_dots": case "clock_pill": case "clock_bare": case "clock_stack":
                return new String[][]{{"", T.t("Classico")}, {"duo", T.t("Due colori")}, {"outline", T.t("Contorno")},
                        {"cards", T.t("Schede")}, {"mix", T.t("Grosso e sottile")}, {"words", T.t("A parole")}};
            default:
                return new String[0][];
        }
    }

    /** Quadrante dell'orologio analogico negli stili diversi da quello di serie. */
    private void dial(Canvas cv, float cx, float cy, float R) {
        if (look.equals("cookie")) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(Theme.alpha(acc(), 0.2f));
            float s = R * 1.86f;
            cv.save();
            cv.translate(cx - s / 2f, cy - s / 2f);
            cv.drawPath(Shapes.path(8, s, s, 0), p);
            cv.restore();
        } else if (look.equals("ticks") || look.equals("fine")) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            int step = look.equals("fine") ? 5 : 1;
            for (int i = 0; i < 60; i += step) {
                boolean h = i % 5 == 0;
                double a = Math.PI * 2 * i / 60;
                float sx = (float) Math.sin(a), sy = -(float) Math.cos(a), len = R * (h ? 0.12f : 0.05f);
                p.setStrokeWidth(R * (step == 5 ? 0.012f : h ? 0.03f : 0.015f));
                p.setColor(i == 0 ? acc() : Theme.alpha(fg(), h ? 0.75f : 0.35f));
                cv.drawLine(cx + sx * R * 0.86f, cy + sy * R * 0.86f, cx + sx * (R * 0.86f - len), cy + sy * (R * 0.86f - len), p);
            }
        } else if (look.equals("four") || look.equals("numbers")) {
            boolean all = look.equals("numbers");
            for (int i = 1; i <= 12; i++) {
                double a = Math.PI * 2 * i / 12;
                float x = cx + (float) Math.sin(a) * R * 0.76f, y = cy - (float) Math.cos(a) * R * 0.76f;
                if (all || i % 3 == 0) {
                    fitText(cv, String.valueOf(i), x, y, R * 0.3f, R * (all ? 0.13f : 0.2f), i == 12 ? accT() : fg(), num(), 0);
                } else {
                    p.setColor(Theme.alpha(fg(), 0.35f));
                    cv.drawCircle(x, y, R * 0.022f, p);
                }
            }
        }
    }

    /** Orologio digitale in uno degli stili scelti; false = disegno di serie. */
    private boolean digital(Canvas cv, float W, float H) {
        if (look.isEmpty()) return false;
        float pad = Math.min(W, H) * 0.12f;
        if (look.equals("words")) {
            Calendar c = Calendar.getInstance();
            String[] l = ClockWords.lines(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), T.en);
            // su una riga bassa e larga le ore e i minuti stanno insieme
            if (W > H * 2.6f) l = new String[]{l[0] + " " + l[1], l[2]};
            p.setTypeface(num());
            p.setTextSize(100f);
            float widest = 1f;
            for (String t : l) widest = Math.max(widest, p.measureText(t));
            float lineH = (H - pad * 1.6f) / l.length;
            float size = Math.min(100f * (W - pad * 2) / widest, lineH * 0.8f);
            float y0 = (H - size * 1.2f * l.length) / 2f + size * 0.93f;
            for (int i = 0; i < l.length; i++) {
                p.setTypeface(num());
                p.setTextSize(size);
                p.setTextAlign(Paint.Align.LEFT);
                p.setColor(i == l.length - 1 ? wallAccent() : l.length == 3 && i == 0 ? sub() : fg());
                cv.drawText(l[i], (W - widest * size / 100f) / 2f, y0 + i * size * 1.2f, p);
            }
            return true;
        }
        String hh = time("HH", "hh"), mm = time("mm", "mm");
        boolean stacked = H > W * 0.85f;
        float g = Math.min(W, H) * 0.06f;
        float bw = stacked ? W - pad * 2 : (W - pad * 2 - g) / 2f, bh = stacked ? (H - pad * 2 - g) / 2f : H - pad * 2;
        float step = bw + g; // distanza tra i centri di ore e minuti
        if (!stacked && !"cards".equals(look) && step > bh * 1.55f) {
            step = bh * 1.55f;
            bw = step * 0.94f;
        }
        for (int i = 0; i < 2; i++) {
            float x = stacked ? W / 2f : W / 2f + (i - 0.5f) * step, y = stacked ? pad + bh / 2f + i * (bh + g) : H / 2f;
            String t = i == 0 ? hh : mm;
            int col = i == 0 ? fg() : wallAccent();
            switch (look) {
                case "cards": {
                    int fill = i == 0 ? wallAccent() : Theme.alpha(fg(), 0.14f);
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(fill);
                    rf.set(x - bw / 2f, y - bh / 2f, x + bw / 2f, y + bh / 2f);
                    // dentro una pillola le schede ne seguono la curva, altrimenti angoli normali
                    boolean pill = !clear() && shapeId() < 0 && (item.w == 1 || item.h == 1);
                    float r = Math.min(bw, bh) * (pill ? 0.5f : 0.24f);
                    cv.drawRoundRect(rf, r, r, p);
                    digits(cv, t, x, y, bw * 0.74f, bh * 0.6f, i == 0 ? on(fill) : fg(), num(), 0);
                    break;
                }
                case "outline": digits(cv, t, x, y, bw * 0.94f, bh * 0.92f, col, Fonts.heavier(num(), true), 0.022f); break;
                case "mix": digits(cv, t, x, y, bw * 0.98f, bh, col, Fonts.heavier(num(), i == 0), 0); break;
                default: digits(cv, t, x, y, bw * 0.98f, bh, col, num(), 0);
            }
        }
        return true;
    }

    /** Due cifre sempre della stessa grandezza (misurate su "00"), piene o solo a contorno. */
    private void digits(Canvas cv, String s, float cx, float cy, float maxW, float maxH, int color, Typeface tf, float stroke) {
        if (Draw.dots && stroke == 0 && DotFont.can(s)) {
            DotFont.draw(cv, s, cx, cy, maxH, maxW, color, "", 0, 0, p);
            return;
        }
        p.setTypeface(tf);
        p.setTextSize(100f);
        p.getTextBounds("00", 0, 2, tb);
        float size = Math.min(100f * maxW / Math.max(1f, p.measureText("00")), 100f * maxH / Math.max(1f, tb.height()));
        p.setTextSize(size);
        p.getTextBounds("00", 0, 2, tb);
        p.setTextAlign(Paint.Align.CENTER);
        p.setColor(color);
        p.setStyle(stroke > 0 ? Paint.Style.STROKE : Paint.Style.FILL);
        p.setStrokeJoin(Paint.Join.ROUND);
        if (stroke > 0) p.setStrokeWidth(Math.max(2f, size * stroke));
        float base = cy - (tb.top + tb.bottom) / 2f;
        if (stroke > 0) {
            // i caratteri variabili hanno tratti sovrapposti: si uniscono, altrimenti il contorno li mostra
            clip.reset();
            p.getTextPath(s, 0, s.length(), cx, base, clip);
            clip.op(new Path(), Path.Op.UNION);
            cv.drawPath(clip, p);
        } else cv.drawText(s, cx, base, p);
        p.setStyle(Paint.Style.FILL);
        p.setTextAlign(Paint.Align.LEFT);
    }

    // ---------- moderni e trasparenti ----------

    /** Colore d'accento leggibile sullo sfondo del telefono (per i widget trasparenti). */
    private int wallAccent() {
        if (!wallish()) return accT();
        if (pal != null) return wallOwn();
        return skin != PLAIN ? acc() : th.palette.tone(Palette.A1, th.darkOnWall ? 35 : 80);
    }

    /**
     * Scrive un testo grande quanto più possibile dentro maxW × maxH, centrato verticalmente su cy
     * sulla base della forma vera delle lettere. align: -1 da x a destra, 0 centrato su x, 1 fino a x.
     */
    private void fitText(Canvas cv, String s, float x, float cy, float maxW, float maxH, int color, Typeface tf, int align) {
        if (Draw.dots && tf != body() && DotFont.can(s)) {
            DotFont.draw(cv, s, x, cy, maxH, maxW, color, "", 0, align, p);
            return;
        }
        p.setStyle(Paint.Style.FILL);
        p.setTypeface(tf);
        p.setTextSize(100f);
        p.getTextBounds(s, 0, s.length(), tb);
        float w = Math.max(1f, p.measureText(s)), h = Math.max(1f, tb.height());
        float size = Math.min(100f * maxW / w, 100f * maxH / h);
        p.setTextSize(size);
        p.getTextBounds(s, 0, s.length(), tb);
        p.setTextAlign(align < 0 ? Paint.Align.LEFT : align > 0 ? Paint.Align.RIGHT : Paint.Align.CENTER);
        p.setColor(color);
        cv.drawText(s, x, cy - (tb.top + tb.bottom) / 2f, p);
        p.setTextAlign(Paint.Align.LEFT);
    }

    /** Testo ruotato di 90° (si legge dal basso verso l'alto), lungo al massimo maxLen e spesso maxThick. */
    private void verticalText(Canvas cv, String s, float cx, float cy, float maxLen, float maxThick, int color, Typeface tf) {
        cv.save();
        cv.rotate(-90, cx, cy);
        p.setLetterSpacing(0.02f);
        fitText(cv, s, cx, cy, maxLen, maxThick, color, tf, 0);
        p.setLetterSpacing(0f);
        cv.restore();
    }

    /** Ora essenziale: solo le cifre, grandi e sottili, senza fondo; sotto (se c'è spazio) data e meteo. */
    private void clockBare(Canvas cv, float W, float H) {
        if (H > W * 1.2f) {
            clockStack(cv, W, H);
            return;
        }
        String t = time("HH", "h") + " " + time("mm", "mm");
        boolean tall = dh >= 2;
        float pad = Math.min(W, H) * 0.08f;
        int col = wallAccent();
        Typeface light = skin == PLAIN ? Typeface.create(num(), Typeface.NORMAL) : num();
        if (tall) {
            fitText(cv, t, pad, H * 0.4f, W - pad * 2, H * 0.5f, col, light, -1);
            String d = new SimpleDateFormat("EEE d MMM", T.loc()).format(new Date()).replace(".", "").toUpperCase(T.loc());
            if (State.wOk) d += "  ·  " + State.wTemp + "°";
            fitText(cv, d, pad, H * 0.82f, W - pad * 2, H * 0.11f, col, body(), -1);
        } else {
            fitText(cv, t, pad, H / 2f, W - pad * 2, H * 0.62f, col, light, -1);
        }
    }

    /** Ora impilata: ore sopra e minuti sotto, enormi, in due colori. */
    private void clockStack(Canvas cv, float W, float H) {
        String hh = time("HH", "hh"), mm = time("mm", "mm");
        float pad = Math.min(W, H) * 0.12f;
        float lineH = (H - pad * 2) / 2f;
        if (W > H * 1.5f) {
            // larga e bassa: ore e minuti affiancati
            float half = (W - pad * 3) / 2f;
            fitText(cv, hh, pad + half / 2f, H / 2f, half, (H - pad * 2) * 0.85f, wallAccent(), num(), 0);
            fitText(cv, mm, W - pad - half / 2f, H / 2f, half, (H - pad * 2) * 0.85f, fg(), num(), 0);
            return;
        }
        fitText(cv, hh, W / 2f, pad + lineH * 0.5f, W - pad * 2, lineH * 0.8f, wallAccent(), num(), 0);
        fitText(cv, mm, W / 2f, pad + lineH * 1.5f, W - pad * 2, lineH * 0.8f, fg(), num(), 0);
    }

    /** Data verticale: "LUN 21 DIC" ruotata lungo tutta l'altezza, come sulle schermate di blocco moderne. */
    private void dateVertical(Canvas cv, float W, float H) {
        Date now = new Date();
        Typeface tf = head();
        String d = longest(H * 0.88f, W * 0.45f, tf, dateText("EEEE d MMMM", now), dateText("EEE d MMMM", now),
                dateText("EEE d MMM", now));
        if (W > H * 1.2f) {
            // più larga che alta: la data si legge in orizzontale
            d = longest(W * 0.88f, H * 0.45f, tf, dateText("EEEE d MMMM", now), dateText("EEE d MMMM", now),
                    dateText("EEE d MMM", now));
            fitText(cv, d, W / 2f, H / 2f, W * 0.86f, H * 0.62f, wallAccent(), tf, 0);
            return;
        }
        verticalText(cv, d, W / 2f, H / 2f, H * 0.88f, W * 0.62f, wallAccent(), tf);
    }

    /** Meteo verticale: simbolo in alto e temperatura ruotata sotto. */
    private void weatherVertical(Canvas cv, float W, float H) {
        int col = wallAccent();
        if (W > H * 0.75f) {
            // quadrato o largo: simbolo a sinistra e gradi a destra, in orizzontale
            float s = Math.min(H * 0.7f, W * 0.36f), left = W * 0.08f;
            Draw.icon(cv, State.wOk ? Draw.weatherIcon(State.wCode) : Draw.CLOUD, left + s / 2f, H / 2f, s * 0.85f, p, col, col);
            float x = left + s + W * 0.05f;
            fitText(cv, State.wOk ? State.wTemp + "°" : T.t("METEO"), (x + W * 0.93f) / 2f, H / 2f, W * 0.93f - x, H * 0.56f, col,
                    num(), 0);
            return;
        }
        float iconS = W * 0.56f;
        if (!State.wOk) {
            Draw.icon(cv, Draw.CLOUD, W / 2f, W * 0.5f, iconS, p, col, col);
            verticalText(cv, T.t("METEO"), W / 2f, (W + H) / 2f, (H - W) * 0.8f, W * 0.4f, Theme.alpha(col, 0.7f), title());
            return;
        }
        if (skin != PLAIN) emblem(cv, Draw.weatherIcon(State.wCode), W / 2f, W * 0.5f, W * 0.78f);
        else Draw.icon(cv, Draw.weatherIcon(State.wCode), W / 2f, W * 0.5f, iconS, p, col, col);
        // nelle misure lunghe accanto ai gradi c'è anche il tempo che fa
        String t = State.wTemp + "°", len = t + "  " + T.t(State.describe(State.wCode)).toUpperCase(T.loc());
        float room = (H - W) * 0.88f;
        verticalText(cv, longest(room, W * 0.34f, num(), len, t), W / 2f, (W * 0.95f + H) / 2f, room, W * 0.66f, col, num());
    }

    /** Ora verticale: "16:52" ruotata lungo tutta l'altezza. */
    private void clockVertical(Canvas cv, float W, float H) {
        String t = time("HH:mm", "h:mm");
        if (W > H * 1.1f) fitText(cv, t, W / 2f, H / 2f, W * 0.86f, H * 0.7f, wallAccent(), num(), 0);
        else verticalText(cv, t, W / 2f, H / 2f, H * 0.9f, W * 0.72f, wallAccent(), num());
    }

    /** Batteria verticale: una colonna che si riempie dal basso, con la percentuale ruotata accanto. */
    private void batteryVertical(Canvas cv, float W, float H) {
        int col = wallAccent(), pc = pct();
        String t = pc + "%", len = t + "  " + T.t("in carica").toUpperCase(T.loc());
        boolean wide = W > H * 1.1f;
        float L = wide ? W : H, S = wide ? H : W;       // lato lungo e lato corto
        cv.save();
        if (!wide) {
            cv.translate(0, H);
            cv.rotate(-90);
        }
        // da qui si disegna in orizzontale: barra sotto, testo sopra
        float pad = S * (skin == PLAIN || clear() ? 0.12f : 0.17f), bar = S * (skin == PLAIN ? 0.12f : 0.09f), y = S - pad - bar / 2f;
        float bx = L * (skin == PLAIN || clear() ? 0.06f : 0.13f);
        progressLine(cv, bx, y, L - bx * 2, bar, pc / 100f, pc <= 15 && !State.charging ? 0xFFFF6B5E : col);
        float maxH = S - pad * 2 - bar * 1.9f;
        String s = State.charging ? longest(L * 0.86f, S * 0.32f, num(), len, t) : t;
        float x0 = L * (skin == PLAIN || clear() ? 0.06f : 0.13f);
        fitText(cv, s, x0, pad + maxH / 2f, L * 0.92f - x0, maxH * (skin == PLAIN ? 1f : 0.86f), col, num(), -1);
        cv.restore();
    }

    private void progressLine(Canvas cv, float x, float y, float w, float h, float frac, int color) {
        if (skin != PLAIN) {
            progressBar(cv, x, y, w, h, frac, color);
            return;
        }
        p.setStyle(Paint.Style.FILL);
        p.setColor(Theme.alpha(color, 0.28f));
        rf.set(x, y - h / 2f, x + w, y + h / 2f);
        cv.drawRoundRect(rf, h / 2f, h / 2f, p);
        p.setColor(color);
        rf.set(x, y - h / 2f, x + Math.max(h, w * Math.max(0f, Math.min(1f, frac))), y + h / 2f);
        cv.drawRoundRect(rf, h / 2f, h / 2f, p);
    }

    /** Prossimo evento: titolo grande e, accanto, quando inizia; ruotato se il widget è più alto che largo. */
    private void eventVertical(Canvas cv, float W, float H) {
        NextEvent.Ev e = NextEvent.current;
        String title, when;
        if (!NextEvent.permitted) {
            title = T.t("Eventi").toUpperCase(T.loc());
            when = T.t("Tocca per attivare");
        } else if (e == null) {
            title = T.t("Libero").toUpperCase(T.loc());
            when = T.t("Nessun evento nei prossimi 7 giorni");
        } else {
            title = eventTitle(e).toUpperCase(T.loc());
            when = NextEvent.when(e, System.currentTimeMillis(), h24);
        }
        boolean wide = W > H * 1.1f;
        float L = wide ? W : H, S = wide ? H : W, maxW = L * 0.9f, big = S * 0.36f;
        cv.save();
        if (!wide) {
            cv.translate(0, H);
            cv.rotate(-90);
        }
        // titolo della stessa altezza in ogni caso: se è lungo si accorcia, non diventa minuscolo
        p.setTypeface(head());
        p.setTextSize(big * 1.35f);
        String s = title;
        if (p.measureText(s) > maxW) {
            int n = s.length();
            while (n > 1 && p.measureText(s.substring(0, n).trim() + "…") > maxW) n--;
            s = s.substring(0, n).trim() + "…";
        }
        p.setStyle(Paint.Style.FILL);
        p.setTextAlign(Paint.Align.LEFT);
        p.setColor(wallAccent());
        cv.drawText(s, L * 0.05f, S * 0.54f, p);
        fitText(cv, when, L * 0.05f, S * 0.76f, maxW, S * 0.17f, sub(), body(), -1);
        cv.restore();
    }

    /** Data manifesto: il numero del giorno enorme, il mese ruotato sul lato e il giorno della settimana sotto. */
    private void datePoster(Canvas cv, float W, float H) {
        Date now = new Date();
        float pad = Math.min(W, H) * 0.08f, side = W * 0.17f;
        float bottom = H * 0.17f;
        verticalText(cv, dateText("MMMM", now), pad + side / 2f, H / 2f, H - pad * 2, side * 0.72f, fg(), head());
        float x0 = pad + side + pad * 0.6f, w = W - x0 - pad;
        fitText(cv, dateText("d", now), x0 + w / 2f, pad + (H - pad * 2 - bottom) / 2f, w, (H - pad * 2 - bottom) * 0.92f, wallAccent(), num(), 0);
        fitText(cv, dateText("EEEE", now), x0 + w / 2f, H - pad - bottom * 0.34f, w, bottom * 0.56f, sub(), head(), 0);
    }

    private static String dateText(String pattern, Date d) {
        return new SimpleDateFormat(pattern, T.loc()).format(d).replace(".", "").toUpperCase(T.loc());
    }

    /** Il primo testo (dal più lungo) che in maxLen resta alto almeno minThick; se nessuno ci sta, l'ultimo. */
    private String longest(float maxLen, float minThick, Typeface tf, String... texts) {
        p.setTypeface(tf);
        p.setTextSize(100f);
        p.setLetterSpacing(0.02f);
        String pick = texts[texts.length - 1];
        for (String s : texts) {
            if (Draw.dots && tf != body() && DotFont.can(s)) {
                if (maxLen / DotFont.ratio(s) < minThick * 0.8f) continue;
                pick = s;
                break;
            }
            p.getTextBounds(s, 0, s.length(), tb);
            if (tb.height() * maxLen / Math.max(1f, p.measureText(s)) >= minThick) {
                pick = s;
                break;
            }
        }
        p.setLetterSpacing(0f);
        return pick;
    }

    // ---------- data e calendario ----------

    private void dateBig(Canvas cv, float W, float H) {
        Date d = new Date();
        String wd = new SimpleDateFormat("EEEE", T.loc()).format(d);
        String day = new SimpleDateFormat("d", T.loc()).format(d);
        String mo = new SimpleDateFormat("MMMM", T.loc()).format(d);
        if (skin != PLAIN) {
            // giorno della settimana in una pastiglia, numero enorme, mese in basso
            float pad = Math.min(W, H) * 0.13f, ps = H * 0.085f;
            tag(cv, cap(wd), pad, pad + ps, ps, W - pad * 2);
            Draw.big(cv, th, day, pad, H * 0.565f, H * 0.32f, W - pad * 2, fg(), "", acc(), -1, p, false);
            Draw.label(cv, th, cap(mo), pad, H - pad, H * 0.09f, sub(), -1, p, W - pad * 2);
            return;
        }
        Draw.label(cv, th, wd, W / 2f, H * 0.2f, H * 0.075f, fg(), 0, p, W * 0.8f);
        Draw.big(cv, th, day, W / 2f, H * 0.52f, H * 0.36f, W * 0.8f, accT(), "", acc(), 0, p, false);
        Draw.label(cv, th, mo, W / 2f, H * 0.88f, H * 0.075f, fg(), 0, p, W * 0.8f);
    }

    private void dateDot(Canvas cv, float W, float H) {
        Date d = new Date();
        String wd = new SimpleDateFormat("EEE", T.loc()).format(d).replace(".", "");
        String day = new SimpleDateFormat("d", T.loc()).format(d);
        Draw.label(cv, th, wd, W / 2f, H * 0.32f, H * 0.11f, accT(), 0, p, W * 0.6f);
        Draw.big(cv, th, day, W / 2f, H * 0.58f, H * 0.26f, W * 0.6f, fg(), "", acc(), 0, p, false);
    }

    private void calendar(Canvas cv, float W, float H) {
        Calendar c = Calendar.getInstance();
        int today = c.get(Calendar.DAY_OF_MONTH);
        int days = c.getActualMaximum(Calendar.DAY_OF_MONTH);
        Calendar first = (Calendar) c.clone();
        first.set(Calendar.DAY_OF_MONTH, 1);
        int offset = (first.get(Calendar.DAY_OF_WEEK) + 5) % 7; // lunedì = 0
        int weeks = (offset + days + 6) / 7;
        float pad = Math.min(W, H) * 0.1f;
        float headerH = H * 0.2f;
        String mo = cap(new SimpleDateFormat("MMMM", T.loc()).format(c.getTime()));
        Draw.big(cv, th, mo, pad, pad + headerH * 0.35f, headerH * 0.42f, W * 0.6f, fg(), "", acc(), -1, p, true);
        float gx = pad, gw = W - pad * 2;
        float gy = pad + headerH * 0.8f, gh = H - gy - pad * 0.7f;
        float cw = gw / 7f, ch = gh / (weeks + 1);
        float ts = Math.min(ch * 0.5f, cw * 0.42f);
        String[] wn = T.en ? new String[]{"M", "T", "W", "T", "F", "S", "S"} : new String[]{"L", "M", "M", "G", "V", "S", "D"};
        p.setTypeface(body());
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(ts);
        for (int i = 0; i < 7; i++) {
            p.setColor(i >= 5 ? accT() : sub());
            cv.drawText(wn[i], gx + cw * i + cw / 2f, gy + ch * 0.5f + ts * 0.36f, p);
        }
        for (int dd = 1; dd <= days; dd++) {
            int idx = offset + dd - 1;
            int col = idx % 7, row = idx / 7 + 1;
            float x = gx + cw * col + cw / 2f;
            float y = gy + ch * row + ch / 2f;
            if (dd == today) {
                p.setColor(acc());
                if (!badge(cv, x, y, Math.min(cw, ch) * 1.02f)) cv.drawCircle(x, y, Math.min(cw, ch) * 0.44f, p);
                p.setColor(on(acc()));
            } else {
                p.setColor(dd < today ? sub() : fg());
            }
            cv.drawText(String.valueOf(dd), x, y + ts * 0.36f, p);
        }
        p.setTextAlign(Paint.Align.LEFT);
    }

    // ---------- meteo ----------

    private void weather(Canvas cv, float W, float H) {
        if (!State.wOk) {
            Draw.icon(cv, Draw.CLOUD, W / 2f, H * 0.42f, Math.min(W, H) * 0.3f, p, fg(), acc());
            Draw.label(cv, th, T.t("Tocca per il meteo"), W / 2f, H * 0.78f, Math.min(W, H) * 0.08f, sub(), 0, p, W * 0.8f);
            return;
        }
        String temp = State.wTemp + "°";
        if (isCircle()) {
            Draw.icon(cv, Draw.weatherIcon(State.wCode), W / 2f, H * 0.34f, W * 0.26f, p, fg(), acc());
            Draw.big(cv, th, temp, W / 2f, H * 0.66f, H * 0.17f, W * 0.6f, fg(), "°", acc(), 0, p, false);
            return;
        }
        float pad = Math.min(W, H) * 0.14f;
        if (skin != PLAIN) {
            boolean row = dh == 1;
            float d = row ? H * 0.7f : W * 0.41f, bx = row ? H * 0.15f + d / 2f : W - pad * 0.75f - d / 2f, by = row ? H / 2f : pad * 0.75f + d / 2f;
            boolean b = badge(cv, bx, by, d);
            Draw.icon(cv, Draw.weatherIcon(State.wCode), bx, by, d * (b ? 0.56f : 0.8f), p, b ? on(acc()) : fg(), acc());
            if (row) {
                Draw.big(cv, th, temp, W - H * 0.3f, H / 2f, H * 0.36f, W - d - H * 0.6f, fg(), "", acc(), 1, p, false);
                return;
            }
            Draw.label(cv, th, "↑ " + State.wMax + "°", pad, pad + H * 0.07f, H * 0.075f, sub(), -1, p, W * 0.3f);
            Draw.label(cv, th, "↓ " + State.wMin + "°", pad, pad + H * 0.18f, H * 0.075f, sub(), -1, p, W * 0.3f);
            Draw.big(cv, th, temp, pad, H * 0.655f, H * 0.21f, W - pad * 2, fg(), "", acc(), -1, p, false);
            Draw.label(cv, th, State.describe(State.wCode), pad, H - pad, H * 0.08f, sub(), -1, p, W - pad * 2);
            return;
        }
        if (dh == 1) {
            Draw.icon(cv, Draw.weatherIcon(State.wCode), pad + H * 0.25f, H / 2f, H * 0.42f, p, fg(), acc());
            Draw.big(cv, th, temp, W - pad, H / 2f, H * 0.36f, W * 0.45f, fg(), "°", acc(), 1, p, false);
            return;
        }
        Draw.icon(cv, Draw.weatherIcon(State.wCode), pad + W * 0.12f, pad + W * 0.12f, W * 0.24f, p, fg(), acc());
        Draw.label(cv, th, "↑" + State.wMax + "°  ↓" + State.wMin + "°", W - pad, pad + W * 0.1f, H * 0.07f, sub(), 1, p, W * 0.5f);
        Draw.label(cv, th, State.describe(State.wCode), pad, H * 0.6f, H * 0.075f, sub(), -1, p, W - pad * 2);
        Draw.big(cv, th, temp, pad, H * 0.78f, H * 0.2f, W - pad * 2, fg(), "°", acc(), -1, p, false);
    }

    // ---------- riepilogo: data, meteo e prossimo evento ----------

    private static String eventTitle(NextEvent.Ev e) {
        return e.title == null || e.title.trim().isEmpty() ? T.t("(senza titolo)") : e.title.trim();
    }

    /** Riga dell'evento: quando (in accento) e titolo; senza permesso, l'invito a toccare. */
    private void glanceEvent(Canvas cv, float x, float y1, float y2, float size, float maxW) {
        NextEvent.Ev e = NextEvent.current;
        if (e == null) {
            String msg = NextEvent.permitted ? T.t("Nessun evento nei prossimi 7 giorni") : T.t("Tocca per vedere i prossimi eventi");
            Draw.label(cv, th, msg, x, y2, size, NextEvent.permitted ? sub() : accT(), -1, p, maxW);
            return;
        }
        Draw.label(cv, th, NextEvent.when(e, System.currentTimeMillis(), h24), x, y1, size * 0.85f, accT(), -1, p, maxW);
        Draw.label(cv, th, fit(eventTitle(e), size, maxW), x, y2, size, fg(), -1, p, maxW);
    }

    /**
     * Accorcia un testo con "…" perché stia in maxW alla dimensione data:
     * Draw.label altrimenti rimpicciolirebbe i titoli lunghi fino a renderli illeggibili.
     */
    private String fit(String s, float size, float maxW) {
        p.setTypeface(lab());
        p.setTextSize(size);
        p.setLetterSpacing(th.upperLabels ? 0.04f : 0f);
        String out = s;
        if (p.measureText(shown(s)) > maxW) {
            int n = s.length();
            while (n > 1 && p.measureText(shown(s.substring(0, n)) + "…") > maxW) n--;
            out = s.substring(0, n).trim() + "…";
        }
        p.setLetterSpacing(0f);
        return out;
    }

    /** Il testo come lo scrive Draw.label (maiuscolo nello stile Classico). */
    private String shown(String s) {
        return th.upperLabels ? s.toUpperCase(T.loc()) : s;
    }

    /**
     * Agenda: i prossimi eventi uno sotto l'altro, con il giorno in alto. Le misure seguono una cella
     * della griglia (non l'altezza del widget), così testo e righe hanno la stessa grandezza in ogni misura.
     */
    private void agenda(Canvas cv, float W, float H) {
        float u = Math.min(W / Math.max(1, dw), H / Math.max(1, dh));
        float pad = u * 0.2f;
        Date now = new Date();
        String day = new SimpleDateFormat("EEEE d MMMM", T.loc()).format(now);
        boolean side = skin != PLAIN && W > u * 3f;
        if (side) {
            // a sinistra il giorno, grande; a destra gli eventi
            float d = Math.min(u * (skin == DOTS ? 0.8f : 1.05f), H - pad * 2), cx = pad * 0.8f + d / 2f;
            boolean b = badge(cv, cx, pad * 0.8f + d / 2f, d);
            Draw.big(cv, th, new SimpleDateFormat("d", T.loc()).format(now), cx, pad * 0.8f + d / 2f, d * (b ? 0.4f : 0.55f), d * (b ? 0.7f : 1f), b ? on(acc()) : acc(), "", acc(), 0, p, false);
            if (H > d + pad * 2.2f) {
                Draw.label(cv, th, cap(new SimpleDateFormat("EEEE", T.loc()).format(now)), cx, pad * 0.8f + d + u * 0.26f, u * 0.15f, fg(), 0, p, d);
                Draw.label(cv, th, cap(new SimpleDateFormat("MMMM", T.loc()).format(now)), cx, pad * 0.8f + d + u * 0.46f, u * 0.13f, sub(), 0, p, d);
            }
            cv.translate(d + pad * 0.8f, 0);
            W -= d + pad * 0.8f;
            day = T.t("Prossimi eventi");
        }
        float maxW = W - pad * 2;
        float hs = u * 0.17f;
        p.setTypeface(body());
        p.setTextSize(hs);
        if (!side && p.measureText(day) > maxW) day = new SimpleDateFormat("EEE d MMMM", T.loc()).format(now);
        day = day.substring(0, 1).toUpperCase(T.loc()) + day.substring(1);
        Draw.label(cv, th, fit(day, hs, maxW), pad, pad + hs, hs, accT(), -1, p, maxW);
        float y = pad + hs + u * 0.16f;
        java.util.List<NextEvent.Ev> evs = NextEvent.upcoming;
        float ts = u * 0.16f, ws = u * 0.125f;
        if (!NextEvent.permitted || evs == null || evs.isEmpty()) {
            String msg = NextEvent.permitted ? T.t("Nessun evento nei prossimi 7 giorni") : T.t("Tocca per vedere i prossimi eventi");
            p.setTextSize(ws * 1.1f);
            if (p.measureText(msg) > maxW - u * 0.45f) msg = NextEvent.permitted ? T.t("Nessun evento") : T.t("Tocca qui");
            Draw.icon(cv, SectionIcons.CALENDAR, pad + u * 0.16f, y + u * 0.2f, u * 0.3f, p, sub(), acc());
            Draw.label(cv, th, fit(msg, ws * 1.1f, maxW - u * 0.45f), pad + u * 0.42f, y + u * 0.25f, ws * 1.1f,
                    NextEvent.permitted ? sub() : accT(), -1, p, maxW - u * 0.45f);
            return;
        }
        float rowH = u * 0.52f;
        long t = System.currentTimeMillis();
        float bx = pad, tx = pad + u * 0.14f, tw = maxW - u * 0.14f;
        for (NextEvent.Ev e : evs) {
            if (y + rowH > H - pad * 0.6f) break;
            // barretta tonale a sinistra, come gli eventi del calendario di Google
            p.setStyle(Paint.Style.FILL);
            p.setColor(e.allDay ? Theme.alpha(acc(), 0.5f) : acc());
            rf.set(bx, y + rowH * 0.1f, bx + u * 0.045f, y + rowH * 0.86f);
            cv.drawRoundRect(rf, u * 0.03f, u * 0.03f, p);
            Draw.label(cv, th, fit(eventTitle(e), ts, tw), tx, y + rowH * 0.42f, ts, fg(), -1, p, tw);
            Draw.label(cv, th, fit(NextEvent.when(e, t, h24), ws, tw), tx, y + rowH * 0.8f, ws, sub(), -1, p, tw);
            y += rowH;
        }
    }

    private void glance(Canvas cv, float W, float H) {
        Date now = new Date();
        float pad = Math.min(W, H) * (dh == 1 ? 0.2f : 0.12f);
        String wd = new SimpleDateFormat("EEEE", T.loc()).format(now);
        String dm = new SimpleDateFormat("d MMMM", T.loc()).format(now); // solo nelle etichette
        if (dw <= 2) {
            // quadrato: data in alto, meteo a destra, evento in basso
            Draw.label(cv, th, wd, pad, pad + H * 0.07f, H * 0.075f, sub(), -1, p, W * 0.55f);
            Draw.big(cv, th, new SimpleDateFormat("d", T.loc()).format(now), pad, pad + H * 0.22f, H * 0.15f, W * 0.4f,
                    accT(), "", acc(), -1, p, false);
            if (State.wOk) {
                Draw.icon(cv, Draw.weatherIcon(State.wCode), W - pad - W * 0.1f, pad + H * 0.1f, W * 0.18f, p, fg(), acc());
                Draw.label(cv, th, State.wTemp + "°", W - pad, pad + H * 0.32f, H * 0.075f, fg(), 1, p, W * 0.3f);
            }
            glanceEvent(cv, pad, H * 0.72f, H * 0.86f, H * 0.075f, W - pad * 2);
            return;
        }
        float right = W - pad;
        float weatherW = 0;
        if (State.wOk) {
            // meteo a destra: icona e temperatura
            String temp = State.wTemp + "°";
            float th1 = dh == 1 ? H * 0.22f : H * 0.12f;
            float tw = Draw.big(cv, th, temp, right, dh == 1 ? H / 2f : pad + H * 0.12f, th1, W * 0.22f, fg(), "°", acc(), 1, p, false);
            float isz = dh == 1 ? H * 0.36f : H * 0.2f;
            Draw.icon(cv, Draw.weatherIcon(State.wCode), right - tw - isz * 0.75f, dh == 1 ? H / 2f : pad + H * 0.12f, isz, p, fg(), acc());
            weatherW = tw + isz * 1.4f;
            if (dh > 1) Draw.label(cv, th, State.describe(State.wCode), right, pad + H * 0.3f, H * 0.065f, sub(), 1, p, W * 0.35f);
        }
        float textW = W - pad * 2 - weatherW - pad * 0.5f;
        if (dh == 1) {
            // una riga: data sopra, evento sotto
            float lx = pad;
            if (skin != PLAIN) {
                // il giorno in una pastiglia a sinistra
                float d = H * 0.7f;
                boolean b = badge(cv, H * 0.15f + d / 2f, H / 2f, d);
                Draw.big(cv, th, new SimpleDateFormat("d", T.loc()).format(now), H * 0.15f + d / 2f, H / 2f, H * (b ? 0.27f : 0.34f), d * (b ? 0.7f : 0.95f), b ? on(acc()) : acc(), "", acc(), 0, p, false);
                lx = H * 0.15f + d + H * 0.16f;
                textW -= lx - pad;
            }
            Draw.label(cv, th, cap(skin != PLAIN ? wd : wd + " " + dm), lx, H * 0.42f, H * 0.17f, fg(), -1, p, textW);
            NextEvent.Ev e = NextEvent.current;
            String line;
            int col;
            if (e != null) {
                line = NextEvent.when(e, System.currentTimeMillis(), h24) + " · " + eventTitle(e);
                col = accT();
            } else {
                line = NextEvent.permitted ? T.t("Nessun evento nei prossimi 7 giorni") : T.t("Tocca per vedere i prossimi eventi");
                p.setTypeface(lab());
                p.setTextSize(H * 0.14f);
                if (p.measureText(line) > textW) line = NextEvent.permitted ? T.t("Nessun evento") : T.t("Tocca qui");
                col = NextEvent.permitted ? sub() : accT();
            }
            Draw.label(cv, th, fit(line, H * 0.14f, textW), lx, H * 0.74f, H * 0.14f, col, -1, p, textW);
            return;
        }
        // due righe: data grande a sinistra, evento in basso su tutta la larghezza
        Draw.label(cv, th, wd, pad, pad + H * 0.06f, H * 0.075f, sub(), -1, p, textW);
        // il numero a puntini o sottile, il mese accanto (i caratteri a puntini sono pensati per le cifre)
        float dw = Draw.big(cv, th, new SimpleDateFormat("d", T.loc()).format(now), pad, pad + H * 0.22f, H * 0.12f,
                textW * 0.4f, accT(), "", acc(), -1, p, false);
        Draw.label(cv, th, new SimpleDateFormat("MMMM", T.loc()).format(now), pad + dw + H * 0.05f, pad + H * 0.27f,
                H * 0.085f, fg(), -1, p, Math.max(1f, textW - dw - H * 0.05f));
        glanceEvent(cv, pad, H * 0.68f, H * 0.84f, H * 0.085f, W - pad * 2);
    }

    // ---------- At a Glance (Panoramica), come sulla home dei Pixel ----------

    /**
     * Prima riga: data e meteo. Seconda riga: la cosa più utile adesso, nell'ordine musica in riproduzione,
     * evento imminente, sveglia nelle prossime 12 ore, ricarica, poi la descrizione del meteo.
     */
    private void smartspace(Canvas cv, float W, float H) {
        float dp = getResources().getDisplayMetrics().density;
        float pad = 8f * dp;
        int col = pal != null ? wallOwn() : th.onWall;
        // ombra leggera come sui Pixel: il testo si legge su qualsiasi sfondo
        if (th.wall) p.setShadowLayer(3f * dp, 0, dp * 0.5f, th.darkOnWall ? 0x33FFFFFF : 0x66000000);
        float s1 = Math.min(H * (dh == 1 ? 0.3f : 0.17f), 26f * dp);
        float s2 = Math.min(H * (dh == 1 ? 0.19f : 0.11f), 16f * dp);
        float y1 = dh == 1 ? H * 0.46f : H * 0.34f;
        float y2 = y1 + s1 * 0.55f + s2 * 1.25f;
        String date = new SimpleDateFormat(T.en ? "EEE, MMM d" : "EEE d MMM", T.loc()).format(new Date());
        date = date.substring(0, 1).toUpperCase(T.loc()) + date.substring(1);
        p.setTypeface(title());
        p.setTextSize(s1);
        p.setColor(col);
        cv.drawText(date, pad, y1, p);
        float x = pad + p.measureText(date);
        if (State.wOk) {
            x += s1 * 0.7f;
            float isz = s1 * 1.05f;
            Draw.icon(cv, Draw.weatherIcon(State.wCode), x + isz / 2f, y1 - s1 * 0.35f, isz, p, col, col);
            x += isz * 1.1f;
            p.setTypeface(title());
            p.setTextSize(s1);
            p.setColor(col);
            cv.drawText(State.wTemp + "°", x, y1, p);
        }
        String[] ctx = glanceContext();
        if (ctx != null) {
            float isz = s2 * 1.2f;
            float cx = pad;
            if (ctx[0] != null) {
                Draw.icon(cv, symbolFor(ctx[0]), cx + isz / 2f, y2 - s2 * 0.35f, isz, p, col, col);
                cx += isz * 1.35f;
            }
            p.setTypeface(body());
            p.setTextSize(s2);
            p.setColor(col);
            cv.drawText(fit(ctx[1], s2, W - cx - pad), cx, y2, p);
        }
        p.clearShadowLayer();
    }

    private static String[] symbolFor(String kind) {
        switch (kind) {
            case "music": return SectionIcons.MUSIC;
            case "event": return SectionIcons.CALENDAR;
            case "alarm": return SettingsScreen.CLOCK;
            case "charge": return Draw.BOLT;
            case "call": return SectionIcons.PHONE;
            case "nav": return SectionIcons.PIN;
            case "timer": return SectionIcons.TIMER;
            case "progress": return SectionIcons.DOWNLOAD;
            default: return null;
        }
    }

    /** {tipo, testo} della seconda riga di At a Glance, o null se non c'è niente da dire. */
    private String[] glanceContext() {
        // prima le attività in corso: chiamata, navigazione, timer, download o consegne
        String ok = DotNotifications.ongoingKind;
        if (!ok.isEmpty() && !"progress".equals(ok) || "progress".equals(ok) && !DotNotifications.mPlaying) {
            String txt = DotNotifications.ongoingText;
            long w = DotNotifications.ongoingWhen;
            if ("timer".equals(ok) && w > 0) {
                long ms = DotNotifications.ongoingCountDown ? w - System.currentTimeMillis() : System.currentTimeMillis() - w;
                long sec = Math.max(0, ms / 1000);
                String clock = sec >= 3600 ? String.format(T.loc(), "%d:%02d:%02d", sec / 3600, sec / 60 % 60, sec % 60)
                        : String.format(T.loc(), "%d:%02d", sec / 60, sec % 60);
                txt = clock + (txt.isEmpty() ? "" : " · " + txt);
                postInvalidateDelayed(1000); // il tempo scorre
            }
            if (!txt.isEmpty()) return new String[]{ok, txt};
        }
        if (DotNotifications.mActive && DotNotifications.mPlaying && !DotNotifications.mTitle.isEmpty()) {
            String a = DotNotifications.mArtist;
            return new String[]{"music", DotNotifications.mTitle + (a == null || a.isEmpty() ? "" : " · " + a)};
        }
        NextEvent.Ev e = NextEvent.current;
        long now = System.currentTimeMillis();
        if (e != null && e.begin - now < 24L * 3600 * 1000) {
            return new String[]{"event", NextEvent.when(e, now, h24) + " · " + eventTitle(e)};
        }
        if (!State.nextAlarm.isEmpty() && alarmSoon()) {
            return new String[]{"alarm", T.t("Sveglia alle ") + State.nextAlarm};
        }
        if (State.charging && State.battery >= 0) {
            return new String[]{"charge", T.t("In carica") + " · " + State.battery + "%"};
        }
        if (State.wOk) return new String[]{null, T.t(State.describe(State.wCode))};
        return null;
    }

    /** La prossima sveglia suona entro 12 ore. */
    private boolean alarmSoon() {
        try {
            android.app.AlarmManager am = (android.app.AlarmManager) getContext().getSystemService(Context.ALARM_SERVICE);
            android.app.AlarmManager.AlarmClockInfo info = am == null ? null : am.getNextAlarmClock();
            return info != null && info.getTriggerTime() - System.currentTimeMillis() < 12L * 3600 * 1000;
        } catch (Exception e) {
            return false;
        }
    }

    private void weatherWeek(Canvas cv, float W, float H) {
        float pad = Math.min(W, H) * 0.12f;
        if (!State.wOk) {
            Draw.label(cv, th, T.t("Tocca per il meteo"), W / 2f, H / 2f, H * 0.08f, sub(), 0, p, W * 0.8f);
            return;
        }
        Draw.icon(cv, Draw.weatherIcon(State.wCode), pad + H * 0.12f, pad + H * 0.12f, H * 0.24f, p, fg(), acc());
        Draw.big(cv, th, State.wTemp + "°", pad + H * 0.32f, pad + H * 0.12f, H * 0.2f, W * 0.3f, fg(), "°", acc(), -1, p, false);
        String right = State.wCity.isEmpty() ? State.describe(State.wCode) : State.wCity;
        Draw.label(cv, th, right, W - pad, pad + H * 0.08f, H * 0.065f, fg(), 1, p, W * 0.4f);
        Draw.label(cv, th, State.describe(State.wCode), W - pad, pad + H * 0.18f, H * 0.06f, sub(), 1, p, W * 0.4f);
        int n = Math.min(5, State.dCode.length - 1);
        if (n <= 0) return;
        float top = H * 0.5f;
        float cw = (W - pad * 2) / n;
        for (int i = 0; i < n; i++) {
            int k = i + 1;
            float x = pad + cw * i + cw / 2f;
            if (skin != PLAIN) {
                // ogni giorno è una pillola; domani è piena
                boolean hot = i == 0;
                float pw = Math.min(cw * 0.86f, H * 0.34f);
                p.setStyle(Paint.Style.FILL);
                p.setColor(hot ? acc() : Theme.alpha(fg(), 0.08f));
                rf.set(x - pw / 2f, top - H * 0.05f, x + pw / 2f, H - pad * 0.6f);
                cv.drawRoundRect(rf, pw / 2f, pw / 2f, p);
                int c1 = hot ? on(acc()) : fg();
                Draw.label(cv, th, State.dName[k], x, top + H * 0.07f, H * 0.06f, hot ? c1 : sub(), 0, p, pw * 0.8f);
                Draw.icon(cv, Draw.weatherIcon(State.dCode[k]), x, top + H * 0.17f, H * 0.13f, p, c1, c1);
                Draw.label(cv, th, State.dMax[k] + "°", x, top + H * 0.325f, H * 0.068f, c1, 0, p, pw * 0.8f);
                continue;
            }
            Draw.label(cv, th, State.dName[k], x, top + H * 0.06f, H * 0.06f, i == 0 ? accT() : sub(), 0, p, cw * 0.9f);
            Draw.icon(cv, Draw.weatherIcon(State.dCode[k]), x, top + H * 0.2f, H * 0.14f, p, fg(), acc());
            Draw.label(cv, th, State.dMax[k] + "°", x, top + H * 0.38f, H * 0.065f, fg(), 0, p, cw * 0.9f);
        }
    }

    // ---------- batteria ----------

    private int pct() {
        return Math.max(0, State.battery);
    }

    private void batteryRing(Canvas cv, float W, float H) {
        float cx = W / 2f, cy = H / 2f;
        float R = Math.min(W, H) * (isCircle() ? 0.34f : 0.3f);
        float sw = R * 0.32f;
        if (skin != PLAIN) {
            R *= 1.16f;
            sw = R * 0.17f;
            progressRing(cv, cx, cy, R, sw, pct() / 100f);
        } else {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeWidth(sw);
            p.setColor(Theme.alpha(fg(), 0.15f));
            cv.drawCircle(cx, cy, R, p);
            p.setColor(acc());
            rf.set(cx - R, cy - R, cx + R, cy + R);
            cv.drawArc(rf, -90, 360f * pct() / 100f, false, p);
        }
        p.setStyle(Paint.Style.FILL);
        if (State.charging && Draw.anim && pct() < 100) {
            chargeAnim = true;
            // una scia di punti che gira sull'anello
            float ph = phase(1600);
            for (int k = 0; k < 4; k++) {
                double a = Math.PI * 2 * (ph - k * 0.035f) - Math.PI / 2;
                p.setColor(Theme.alpha(pal != null ? fg() : item.tone == 2 ? th.accent : th.light ? th.onTile : 0xFFFFFFFF, 0.9f - k * 0.22f));
                cv.drawCircle(cx + (float) Math.cos(a) * R, cy + (float) Math.sin(a) * R, sw * (0.3f - k * 0.05f), p);
            }
        }
        if (State.charging) {
            Draw.icon(cv, Draw.BOLT, cx, cy - R * 0.25f, R * 0.45f, p, fg(), acc());
            Draw.big(cv, th, pct() + "%", cx, cy + R * 0.32f, R * 0.28f, R * 1.3f, fg(), "", acc(), 0, p, false);
        } else {
            Draw.big(cv, th, pct() + "%", cx, cy, R * 0.42f, R * 1.4f, fg(), "%", sub(), 0, p, false);
        }
    }

    private void batteryPill(Canvas cv, float W, float H) {
        float in = H * 0.12f;
        float r = (H - in * 2) / 2f;
        float trackW = W - in * 2;
        int pc = pct();
        p.setStyle(Paint.Style.FILL);
        if (skin == DOTS) {
            // quattro file di punti che si riempiono da sinistra; la percentuale a destra
            float tx = W - H * 0.32f, tw = Draw.big(cv, th, pc + "%", tx, H / 2f, H * 0.3f, W * 0.42f, fg(), "%", acc(), 1, p, false);
            float x0 = H * 0.36f, x1 = tx - tw - H * 0.2f, dd = H * 0.135f;
            int nc = Math.max(3, (int) ((x1 - x0) / dd)), fill = Math.round(nc * 4 * pc / 100f * grow());
            for (int q = 0; q < nc * 4; q++) {
                p.setColor(q < fill ? acc() : Theme.alpha(acc(), 0.2f));
                cv.drawCircle(x0 + dd * (q / 4 + 0.5f), H / 2f + dd * (1.5f - q % 4), dd * 0.4f, p);
            }
            if (State.charging) Draw.label(cv, th, "+", x1 + H * 0.02f, H * 0.56f, H * 0.2f, acc(), 0, p, H);
            return;
        }
        // binario
        p.setColor(Theme.alpha(fg(), 0.12f));
        rf.set(in, in, W - in, H - in);
        cv.drawRoundRect(rf, r, r, p);
        // riempimento
        float fillW = Math.max(r * 2, trackW * pc / 100f);
        p.setColor(acc());
        rf.set(in, in, in + fillW, H - in);
        cv.drawRoundRect(rf, r, r, p);
        String t = pc + "%";
        int fillText = on(acc());
        float free = trackW - fillW - r * 1.2f;
        boolean inside = pc >= 55 || free < H * 0.55f;
        if (State.charging && Draw.anim && pc < 100) {
            chargeAnim = true;
            // puntini che scorrono nella parte vuota, verso destra
            float startX = in + fillW + r * 0.6f;
            float textW = Math.min(free, t.length() * H * 0.3f * 0.62f);
            float endX = inside ? W - in - r * 0.6f : W - in - r * 0.7f - textW - r * 0.5f;
            float step = r * 0.7f;
            int n = (int) ((endX - startX) / step);
            float ph = phase(1400);
            for (int k = 0; k <= n; k++) {
                float pos = k / (float) Math.max(1, n);
                float d = ph - pos;
                if (d < 0) d += 1f;
                float a = Math.max(0f, 1f - d * 3.2f);
                p.setColor(Theme.alpha(acc(), 0.12f + 0.7f * a));
                cv.drawCircle(startX + k * step, H / 2f, r * 0.14f, p);
            }
        }
        if (inside) {
            // testo dentro il riempimento, in bianco
            float maxW = fillW - r * (State.charging ? 2.6f : 1.4f);
            Draw.big(cv, th, t, in + fillW - r * 0.7f, H / 2f, H * 0.3f, maxW, fillText, "", acc(), 1, p, false);
        } else {
            // testo nello spazio libero a destra
            float maxW = free;
            Draw.big(cv, th, t, W - in - r * 0.7f, H / 2f, H * 0.3f, maxW, fg(), "", acc(), 1, p, false);
        }
        if (State.charging) Draw.icon(cv, Draw.BOLT, in + r, H / 2f, H * 0.4f, p, fillText, fillText);
    }

    private void batteryDots(Canvas cv, float W, float H) {
        float pad = Math.min(W, H) * 0.14f;
        Draw.big(cv, th, pct() + "%", W - pad, pad + H * 0.05f, H * 0.08f, W * 0.5f, accT(), "", acc(), 1, p, true);
        int n = 5;
        float gTop = pad + H * 0.18f;
        float size = Math.min(W - pad * 2, H - gTop - pad);
        float pitch = size / n;
        float x0 = (W - size) / 2f;
        int filled = Math.round(pct() / 4f);
        int idx = 0;
        for (int row = 0; row < n; row++) {
            for (int col = 0; col < n; col++) {
                idx++;
                boolean on = idx <= filled;
                float rad = pitch * 0.42f;
                int color = on ? (idx == filled ? acc() : fg()) : Theme.alpha(fg(), 0.15f);
                if (State.charging && Draw.anim && pct() < 100 && idx > filled && idx <= filled + 3) {
                    chargeAnim = true;
                    // i prossimi punti si accendono a turno
                    float ph = phase(1500) * 3f - (idx - filled - 1);
                    float a = ph > 0 && ph < 1 ? (float) Math.sin(Math.PI * ph) : 0f;
                    color = Theme.alpha(acc(), 0.15f + 0.75f * a);
                    rad *= 0.8f + 0.2f * a;
                }
                p.setColor(color);
                // segmenti a quadrato arrotondato, come le forme di Material 3
                float scx = x0 + col * pitch + pitch / 2f, scy = gTop + row * pitch + pitch / 2f;
                rf.set(scx - rad, scy - rad, scx + rad, scy + rad);
                cv.drawRoundRect(rf, rad * (skin == DOTS ? 1f : 0.45f), rad * (skin == DOTS ? 1f : 0.45f), p);
            }
        }
    }

    // ---------- bussola ----------

    private static final String[] DIRS = {"N", "NE", "E", "SE", "S", T.t("SO"), "O", T.t("NO")};

    private void compass(Canvas cv, float W, float H) {
        float cx = W / 2f, cy = H / 2f, R = Math.min(W, H) / 2f;
        if (!State.hasCompass) {
            Draw.label(cv, th, T.t("Bussola non disponibile"), cx, cy, R * 0.13f, sub(), 0, p, W * 0.8f);
            return;
        }
        float hd = State.heading;
        boolean small = dw == 1;
        float rr = R * 0.84f;
        // quadrante a tacche che ruota: lunghe ogni 30°, corte ogni 10°
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < 36; i++) {
            if (i == 0) continue; // al nord c'è il segno d'accento
            double a = Math.toRadians(i * 10 - hd);
            boolean major = i % 3 == 0;
            float len = R * (major ? 0.11f : 0.06f);
            p.setStrokeWidth(R * (major ? 0.028f : 0.018f));
            p.setColor(Theme.alpha(fg(), major ? 0.7f : 0.3f));
            float sx = (float) Math.sin(a), sy = (float) -Math.cos(a);
            if (skin == DOTS) {
                p.setStyle(Paint.Style.FILL);
                cv.drawCircle(cx + sx * (rr - R * 0.04f), cy + sy * (rr - R * 0.04f), R * (major ? 0.034f : 0.02f), p);
                continue;
            }
            if (skin == YOU && !major) continue;
            if (skin == YOU) p.setStrokeWidth(R * 0.05f);
            cv.drawLine(cx + sx * rr, cy + sy * rr, cx + sx * (rr - len), cy + sy * (rr - len), p);
        }
        p.setStyle(Paint.Style.FILL);
        // nord: goccia d'accento sul quadrante
        double an = Math.toRadians(-hd);
        float nx = (float) Math.sin(an), ny = (float) -Math.cos(an);
        p.setColor(acc());
        float nq = R * 0.26f, nr = rr - R * 0.05f;
        if (skin == YOU && badge(cv, cx + nx * nr, cy + ny * nr, nq)) {
            Draw.big(cv, th, "N", cx + nx * nr, cy + ny * nr, nq * 0.4f, nq, on(acc()), "", acc(), 0, p, true);
        } else cv.drawCircle(cx + nx * (rr - R * 0.04f), cy + ny * (rr - R * 0.04f), R * 0.065f, p);
        // indicatore fisso in alto: dove punta il telefono
        p.setColor(fg());
        Path tri = new Path();
        tri.moveTo(cx, cy - R * 0.99f);
        tri.lineTo(cx - R * 0.06f, cy - R * 0.89f);
        tri.lineTo(cx + R * 0.06f, cy - R * 0.89f);
        tri.close();
        cv.drawPath(tri, p);
        int deg = Math.round(hd) % 360;
        String dir = DIRS[Math.round(deg / 45f) % 8];
        if (small) {
            Draw.big(cv, th, deg + "°", cx, cy, R * 0.28f, R * 1.0f, fg(), "°", acc(), 0, p, true);
            return;
        }
        String[] card = {"N", "E", "S", T.en ? "W" : "O"};
        for (int k = 1; k < 4; k++) {
            double a = Math.toRadians(k * 90 - hd);
            float lr = R * 0.56f;
            Draw.big(cv, th, card[k], cx + (float) Math.sin(a) * lr, cy - (float) Math.cos(a) * lr,
                    R * 0.1f, R * 0.2f, sub(), "", acc(), 0, p, true);
        }
        Draw.big(cv, th, deg + "°", cx, cy - R * 0.04f, R * 0.24f, R * 0.8f, fg(), "°", acc(), 0, p, true);
        Draw.label(cv, th, dir, cx, cy + R * 0.28f, R * 0.12f, accT(), 0, p, R);
    }

    // ---------- conto alla rovescia ----------

    /** Widget ancora da impostare: simbolo e invito, leggibili a ogni misura (nel cerchio solo il simbolo). */
    private void prompt(Canvas cv, float W, float H, String[] icon, String text) {
        float m = Math.min(W, H);
        if (dh >= 2) {
            if (skin != PLAIN) emblem(cv, icon, W / 2f, H * 0.4f, m * 0.46f);
            else Draw.icon(cv, icon, W / 2f, H * 0.4f, m * 0.3f, p, fg(), acc());
            Draw.label(cv, th, text, W / 2f, H * 0.76f, m * 0.085f, sub(), 0, p, W * 0.86f);
        } else if (W > H * 1.5f) {
            float is = H * 0.36f, size = H * 0.16f, gap = H * 0.16f, max = W - H * 0.6f - is - gap;
            p.setTypeface(body());
            p.setTextSize(size);
            float tw = Math.min(max, p.measureText(text)), x = (W - is - gap - tw) / 2f;
            if (skin != PLAIN) {
                float d = H * 0.66f;
                emblem(cv, icon, H * 0.17f + d / 2f, H / 2f, d);
                Draw.label(cv, th, text, H * 0.98f, H / 2f + size * 0.36f, size, fg(), -1, p, W - H * 1.2f);
                return;
            }
            Draw.icon(cv, icon, x + is / 2f, H / 2f, is, p, fg(), acc());
            Draw.label(cv, th, text, x + is + gap, H / 2f + size * 0.36f, size, sub(), -1, p, max);
        } else {
            Draw.icon(cv, icon, W / 2f, H / 2f, m * 0.4f, p, fg(), acc());
        }
    }

    private void countdown(Canvas cv, float W, float H) {
        float m = Math.min(W, H), pad = m * 0.14f;
        long target = WData.getLong(item, "d", 0);
        String title = WData.get(item, "t", T.t("Evento"));
        if (target == 0) {
            prompt(cv, W, H, SectionIcons.CALENDAR, T.t("Tocca per impostare"));
            return;
        }
        int d = WData.daysTo(target);
        String num = d == 0 ? T.t("OGGI") : String.valueOf(Math.abs(d));
        String unit = d == 0 ? title : T.n(Math.abs(d), "giorno", "giorni") + (d < 0 ? T.t(" fa") : "");
        int numColor = d == 0 ? accT() : fg();
        if (isCircle()) {
            Draw.big(cv, th, num, W / 2f, H * 0.44f, H * 0.24f, W * 0.62f, numColor, "", acc(), 0, p, true);
            Draw.label(cv, th, d == 0 ? "" : unit, W / 2f, H * 0.74f, H * 0.09f, sub(), 0, p, W * 0.6f);
            return;
        }
        if (dh == 1) {
            float w = Draw.big(cv, th, num, pad, H / 2f, H * 0.38f, W * 0.5f, numColor, "", acc(), -1, p, true);
            float x = pad + w + H * 0.18f, maxW = W - x - pad;
            Draw.label(cv, th, title, x, H * 0.46f, H * 0.16f, fg(), -1, p, maxW);
            if (d != 0) Draw.label(cv, th, unit, x, H * 0.7f, H * 0.13f, accT(), -1, p, maxW);
            return;
        }
        String date0 = new SimpleDateFormat("d MMM yyyy", T.loc()).format(new Date(target));
        if (skin != PLAIN) {
            tag(cv, title, pad * 0.9f, pad + m * 0.06f, m * 0.08f, W - pad * 1.8f);
            Draw.big(cv, th, num, pad, H * 0.53f, H * 0.3f, W - pad * 2, fg(), "", acc(), -1, p, true);
            Draw.label(cv, th, d == 0 ? date0 : cap(unit) + " · " + date0, pad, H - pad, m * 0.075f, sub(), -1, p, W - pad * 2);
            return;
        }
        Draw.label(cv, th, title, pad, pad + m * 0.08f, m * 0.085f, fg(), -1, p, W - pad * 2);
        Draw.big(cv, th, num, W / 2f, H * 0.5f, H * 0.3f, W - pad * 2, numColor, "", acc(), 0, p, true);
        if (d != 0) Draw.label(cv, th, unit, W / 2f, H * 0.76f, m * 0.08f, accT(), 0, p, W - pad * 2);
        Draw.label(cv, th, date0, W / 2f, H - pad * 0.8f, m * 0.065f, sub(), 0, p, W - pad * 2);
    }

    // ---------- fusi orari ----------

    private String zoneTime(String zone) {
        SimpleDateFormat f = new SimpleDateFormat(h24 ? "HH:mm" : "h:mm", T.loc());
        f.setTimeZone(TimeZone.getTimeZone(zone));
        return f.format(new Date());
    }

    private boolean night(String zone) {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone(zone));
        int h = c.get(Calendar.HOUR_OF_DAY);
        return h < 6 || h >= 20;
    }

    private void worldClock(Canvas cv, float W, float H) {
        List<String[]> z = WData.zones(item);
        float m = Math.min(W, H), pad = m * 0.13f;
        if (z.isEmpty()) {
            Draw.label(cv, th, T.t("Tocca per scegliere"), W / 2f, H / 2f, m * 0.09f, sub(), 0, p, W * 0.8f);
            return;
        }
        if (isCircle()) {
            String[] c0 = z.get(0);
            Draw.big(cv, th, zoneTime(c0[1]), W / 2f, H * 0.47f, H * 0.2f, W * 0.66f, fg(), ":", acc(), 0, p, true);
            Draw.label(cv, th, c0[0], W / 2f, H * 0.74f, H * 0.085f, sub(), 0, p, W * 0.6f);
            return;
        }
        if (dh >= 2 && dw <= 2) {
            // elenco verticale: città a sinistra, ora a destra
            int n = Math.min(z.size(), dh >= 3 ? 5 : 3);
            float rowH = (H - pad * 2) / n;
            for (int i = 0; i < n; i++) {
                String[] c = z.get(i);
                float y = pad + rowH * i + rowH / 2f;
                Draw.label(cv, th, c[0], pad, y - rowH * 0.02f, rowH * 0.22f, fg(), -1, p, W * 0.42f);
                Draw.label(cv, th, WData.offsetLabel(c[1]), pad, y + rowH * 0.24f, rowH * 0.17f,
                        night(c[1]) ? accT() : sub(), -1, p, W * 0.42f);
                Draw.big(cv, th, zoneTime(c[1]), W - pad, y, rowH * 0.36f, W * 0.48f, fg(), ":", acc(), 1, p, true);
            }
            return;
        }
        int n = Math.min(z.size(), dw <= 2 ? 2 : 4);
        float cw = (W - pad * 2) / n;
        boolean tall = dh >= 2;
        for (int i = 0; i < n; i++) {
            String[] c = z.get(i);
            float x = pad + cw * i + cw / 2f;
            if (skin != PLAIN) {
                float pw = cw * 0.93f, y0 = tall ? H * 0.14f : H * 0.13f;
                p.setStyle(Paint.Style.FILL);
                p.setColor(Theme.alpha(acc(), night(c[1]) ? 0.09f : 0.24f));
                rf.set(x - pw / 2f, y0, x + pw / 2f, H - y0);
                float q = Math.min(pw, H - y0 * 2) * (tall ? 0.3f : 0.5f);
                shade(false);
                cv.drawRoundRect(rf, q, q, p);
                shade(true);
            }
            Draw.label(cv, th, c[0], x, tall ? H * 0.3f : H * 0.33f, tall ? H * 0.075f : H * 0.13f, sub(), 0, p, cw * 0.92f);
            Draw.big(cv, th, zoneTime(c[1]), x, tall ? H * 0.52f : H * 0.62f, tall ? H * 0.17f : H * 0.26f,
                    cw * (skin != PLAIN ? 0.72f : 0.86f), fg(), ":", acc(), 0, p, true);
            if (tall) Draw.label(cv, th, WData.offsetLabel(c[1]), x, H * 0.78f, H * 0.065f,
                    night(c[1]) ? accT() : sub(), 0, p, cw * 0.9f);
        }
    }

    // ---------- contapassi ----------

    private void steps(Canvas cv, float W, float H) {
        float cx = W / 2f, cy = H / 2f, m = Math.min(W, H), pad = m * 0.14f;
        if (!State.hasSteps || !State.stepPerm) {
            prompt(cv, W, H, Draw.STEPS, State.hasSteps ? T.t("Tocca per attivare") : T.t("Contapassi assente"));
            return;
        }
        int goal = Math.max(100, State.stepGoal);
        int s = State.steps;
        float frac = Math.min(1f, s / (float) goal);
        if (dh >= 2 || isCircle()) {
            boolean circ = isCircle();
            float R = m * (circ ? 0.38f : 0.36f);
            progressRing(cv, cx, cy, R, m * (circ ? 0.075f : 0.06f), frac);
            if (circ) {
                Draw.big(cv, th, String.valueOf(s), cx, cy, R * 0.42f, R * 1.4f, fg(), "", acc(), 0, p, true);
                return;
            }
            Draw.icon(cv, Draw.STEPS, cx, cy - R * 0.46f, R * 0.3f, p, accT(), acc());
            Draw.big(cv, th, String.valueOf(s), cx, cy + R * 0.02f, R * 0.4f, R * 1.4f, fg(), "", acc(), 0, p, true);
            Draw.label(cv, th, T.t("di ") + goal + T.t(" passi"), cx, cy + R * 0.52f, R * 0.15f, sub(), 0, p, R * 1.5f);
            return;
        }
        if (skin != PLAIN) {
            // pastiglia a sinistra, passi e barra a destra
            float d = H * 0.7f, sx = H * 0.15f + d + H * 0.18f;
            emblem(cv, Draw.STEPS, H * 0.15f + d / 2f, H / 2f, d);
            Draw.big(cv, th, String.valueOf(s), sx, H * 0.38f, H * 0.27f, W - sx - H * 0.3f, fg(), "", acc(), -1, p, true);
            progressBar(cv, sx, H * 0.73f, W - sx - H * 0.32f, H * 0.075f, frac, acc());
            return;
        }
        Draw.icon(cv, Draw.STEPS, pad + H * 0.18f, H * 0.4f, H * 0.32f, p, accT(), acc());
        float x = pad + H * 0.45f;
        Draw.big(cv, th, String.valueOf(s), x, H * 0.4f, H * 0.3f, W - x - pad, fg(), "", acc(), -1, p, true);
        progressBar(cv, pad, H * 0.78f, W - pad * 2, Math.max(4f, H * 0.07f), frac, acc());
    }

    /**
     * Anello di avanzamento di Material 3 Expressive: arco pieno nel colore d'accento, traccia tenue
     * e un piccolo stacco tra le due parti.
     */
    private void progressRing(Canvas cv, float cx, float cy, float R, float sw, float frac) {
        frac = Math.max(0f, Math.min(1f, frac)) * grow();
        if (skin == DOTS) {
            int n = Math.max(24, Math.round((float) (2 * Math.PI * R / (sw * 1.15f))));
            p.setStyle(Paint.Style.FILL);
            for (int i = 0; i < n; i++) {
                double a = Math.PI * 2 * i / n - Math.PI / 2;
                p.setColor(i < frac * n ? acc() : Theme.alpha(acc(), 0.22f));
                cv.drawCircle(cx + (float) Math.cos(a) * R, cy + (float) Math.sin(a) * R, sw * 0.42f, p);
            }
            return;
        }
        if (skin == YOU && frac > 0.02f && frac < 0.998f) {
            wavyRing(cv, cx, cy, R, sw, frac);
            return;
        }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(sw);
        rf.set(cx - R, cy - R, cx + R, cy + R);
        int track = Theme.alpha(acc(), 0.22f);
        if (frac <= 0.002f) {
            p.setColor(track);
            cv.drawCircle(cx, cy, R, p);
        } else if (frac >= 0.998f) {
            p.setColor(acc());
            cv.drawCircle(cx, cy, R, p);
        } else {
            float gap = (float) Math.toDegrees(sw * 1.6f / R);
            float sweep = 360f * frac;
            float ts = 360f - sweep - gap * 2;
            if (ts > 0) {
                p.setColor(track);
                cv.drawArc(rf, -90 + sweep + gap, ts, false, p);
            }
            p.setColor(acc());
            cv.drawArc(rf, -90, Math.max(0.5f, sweep), false, p);
        }
        p.setStyle(Paint.Style.FILL);
    }

    /** Indicatore ondulato di Material 3 Expressive: la parte fatta è un'onda, quella che manca una linea liscia. */
    private void wavyRing(Canvas cv, float cx, float cy, float R, float sw, float frac) {
        float amp = sw * 0.34f;
        int waves = Math.max(6, Math.round((float) (2 * Math.PI * R / (sw * 3.6f))));
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(sw * 0.86f);
        float gap = (float) Math.toDegrees(sw * 1.7f / R), sweep = Math.min(360f * frac, 360f - gap), rest = 360f - sweep - gap * 2;
        rf.set(cx - R, cy - R, cx + R, cy + R);
        if (rest > 0) {
            p.setColor(Theme.alpha(acc(), 0.24f));
            cv.drawArc(rf, -90 + sweep + gap, rest, false, p);
        }
        clip.reset();
        for (float d = 0; ; d += 2f) {
            float at = Math.min(d, sweep);
            double a = Math.toRadians(at - 90);
            float r = R + amp * (float) Math.sin(Math.toRadians(at) * waves);
            float x = cx + (float) Math.cos(a) * r, y = cy + (float) Math.sin(a) * r;
            if (d == 0) clip.moveTo(x, y);
            else clip.lineTo(x, y);
            if (d >= sweep) break;
        }
        p.setColor(acc());
        p.setStrokeJoin(Paint.Join.ROUND);
        cv.drawPath(clip, p);
        p.setStyle(Paint.Style.FILL);
    }

    private void wavyBar(Canvas cv, float x, float y, float w, float h, float frac, int color) {
        float sw = h * 0.8f, len = h * 3.6f, x0 = x + sw / 2f, x1 = x + Math.max(sw, w * frac) - sw / 2f, end = x + w - sw / 2f;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeWidth(sw);
        if (x1 + sw * 1.9f < end) {
            p.setColor(Theme.alpha(color, 0.24f));
            cv.drawLine(x1 + sw * 1.9f, y, end, y, p);
        }
        clip.reset();
        clip.moveTo(x0, y);
        for (float a = x0; a < x1; a += Math.max(1f, h * 0.2f)) clip.lineTo(a, y + h * 0.42f * (float) Math.sin((a - x0) / len * 2 * Math.PI));
        p.setColor(color);
        cv.drawPath(clip, p);
        p.setStyle(Paint.Style.FILL);
    }

    /** Pastiglia nel colore d'accento: biscotto in Material You, niente nei puntini. */
    private void shade(boolean on) {
        float dp = getResources().getDisplayMetrics().density;
        if (!wallish()) return;
        if (on) p.setShadowLayer(3f * dp, 0, dp * 0.5f, th.darkOnWall ? 0x33FFFFFF : 0x66000000);
        else p.clearShadowLayer();
    }

    private boolean badge(Canvas cv, float cx, float cy, float d) {
        if (skin != YOU) return false;
        cv.save();
        cv.translate(cx - d / 2f, cy - d / 2f);
        p.setStyle(Paint.Style.FILL);
        p.setColor(acc());
        cv.drawPath(Shapes.path(8, d, d, 0), p);
        cv.restore();
        return true;
    }

    /** Simbolo del widget: in una pastiglia d'accento (Material You), a puntini, o da solo. */
    private void emblem(Canvas cv, String[] icon, float cx, float cy, float d) {
        if (badge(cv, cx, cy, d)) {
            shade(false);
            Draw.icon(cv, icon, cx, cy, d * 0.54f, p, on(acc()), on(acc()));
            shade(true);
        } else Draw.icon(cv, icon, cx, cy, d * 0.74f, p, fg(), acc());
    }

    /** Etichetta in una pillola tenue, come i titoli dei contenitori di Material. Restituisce la larghezza. */
    private float tag(Canvas cv, String s, float x, float cy, float size, float maxW) {
        p.setTypeface(lab());
        p.setTextSize(size);
        float h = size * 1.9f, w = Math.min(maxW, p.measureText(s) + h * 0.9f);
        p.setStyle(Paint.Style.FILL);
        p.setColor(acc());
        rf.set(x, cy - h / 2f, x + w, cy + h / 2f);
        cv.drawRoundRect(rf, h / 2f, h / 2f, p);
        shade(false);
        Draw.label(cv, th, s, x + w / 2f, cy + size * 0.36f, size, on(acc()), 0, p, w - h * 0.6f);
        shade(true);
        return w;
    }

    private static String cap(String s) {
        return s.isEmpty() ? s : s.substring(0, 1).toUpperCase(T.loc()) + s.substring(1);
    }

    /** Barra di avanzamento lineare di Material 3: traccia tenue e parte piena con un piccolo stacco. */
    private void progressBar(Canvas cv, float x, float y, float w, float h, float frac, int color) {
        frac = Math.max(0f, Math.min(1f, frac)) * grow();
        if (skin == DOTS) {
            float d = h * 1.05f, gap = d * 1.35f;
            int n = Math.max(2, (int) ((w - d) / gap) + 1);
            gap = (w - d) / (n - 1);
            p.setStyle(Paint.Style.FILL);
            for (int i = 0; i < n; i++) {
                p.setColor(i < Math.max(1, Math.round(frac * n)) ? color : Theme.alpha(color, 0.24f));
                cv.drawCircle(x + d / 2f + i * gap, y, d / 2f, p);
            }
            return;
        }
        if (skin == YOU && frac * w > h * 5 && w > h * 9) {
            wavyBar(cv, x, y, w, h, frac, color);
            return;
        }
        p.setStyle(Paint.Style.FILL);
        float done = frac * w, gap = h * 0.9f;
        if (done < w - gap) {
            p.setColor(Theme.alpha(color, 0.22f));
            rf.set(Math.min(x + w - h, x + done + (done > 0 ? gap : 0)), y - h / 2f, x + w, y + h / 2f);
            cv.drawRoundRect(rf, h / 2f, h / 2f, p);
        }
        if (done > 0) {
            p.setColor(color);
            rf.set(x, y - h / 2f, x + Math.max(h, done), y + h / 2f);
            cv.drawRoundRect(rf, h / 2f, h / 2f, p);
        }
    }

    // ---------- foto ----------

    private void photo(Canvas cv, float W, float H) {
        float m = Math.min(W, H);
        String u = WData.get(item, "u", "");
        if (u.isEmpty() || Photos.failed(u)) {
            if (skin != PLAIN) {
                prompt(cv, W, H, Draw.PHOTO, u.isEmpty() ? T.t("Tocca per scegliere") : T.t("Foto non disponibile"));
                return;
            }
            Draw.icon(cv, Draw.PHOTO, W / 2f, H * 0.42f, m * 0.26f, p, fg(), acc());
            Draw.label(cv, th, u.isEmpty() ? T.t("Tocca per scegliere") : T.t("Foto non disponibile"), W / 2f, H * 0.76f,
                    m * 0.075f, sub(), 0, p, W * 0.8f);
            return;
        }
        Bitmap b = Photos.get(getContext(), u, (int) Math.max(W, H), this);
        if (b == null) return;
        clip.set(shapePath(W, H));
        // ritaglio centrale (center crop)
        float bw = b.getWidth(), bh = b.getHeight();
        float sc = Math.max(W / bw, H / bh);
        float cw = W / sc, ch = H / sc;
        src.set(Math.round((bw - cw) / 2f), Math.round((bh - ch) / 2f),
                Math.round((bw + cw) / 2f), Math.round((bh + ch) / 2f));
        cv.save();
        cv.clipPath(clip);
        rf.set(0, 0, W, H);
        cv.drawBitmap(b, src, rf, bp);
        cv.restore();
    }

    // =====================================================================
    // widget della serie 3
    // =====================================================================

    // ---------- anno in punti ----------

    private void year(Canvas cv, float W, float H) {
        Calendar c = Calendar.getInstance();
        int days = c.getActualMaximum(Calendar.DAY_OF_YEAR), today = c.get(Calendar.DAY_OF_YEAR);
        float m = Math.min(W, H), pad = m * 0.13f;
        float head = Math.min(H * 0.2f, m * 0.3f);
        int pct = Math.round(100f * (today - 1) / days);
        Draw.big(cv, th, String.valueOf(c.get(Calendar.YEAR)), pad, pad + head * 0.4f, head * 0.55f, W * 0.5f, fg(), "",
                acc(), -1, p, true);
        Draw.big(cv, th, pct + "%", W - pad, pad + head * 0.4f, head * 0.55f, W * 0.4f, accT(), "", acc(), 1, p, true);
        // dodici mesi come barre verticali: piene quelle passate, a metà quella in corso
        int rows = dw <= 2 ? 2 : 1, cols = 12 / rows;
        int month = c.get(Calendar.MONTH);
        float frac = (c.get(Calendar.DAY_OF_MONTH) - 1 + c.get(Calendar.HOUR_OF_DAY) / 24f) / c.getActualMaximum(Calendar.DAY_OF_MONTH);
        String[] ini = T.en ? new String[]{"J", "F", "M", "A", "M", "J", "J", "A", "S", "O", "N", "D"}
                : new String[]{"G", "F", "M", "A", "M", "G", "L", "A", "S", "O", "N", "D"};
        float gx = pad, gy = pad + head + m * 0.04f, gw = W - pad * 2, gh = H - gy - pad * 0.8f;
        float cellW = gw / cols, cellH = gh / rows;
        float ls = Math.min(cellW * 0.55f, m * 0.085f);
        float bw = Math.min(cellW * 0.56f, m * 0.11f);
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 12; i++) {
            int col = i % cols, row = i / cols;
            float bx = gx + col * cellW + (cellW - bw) / 2f;
            float top = gy + row * cellH, bot = top + cellH - ls * 1.6f;
            float r = bw / 2f;
            if (skin == DOTS) {
                int nd = Math.max(3, (int) ((bot - top) / (bw * 0.74f)));
                float dd = (bot - top) / nd, full = i < month ? nd : i == month ? frac * nd : 0;
                for (int q = 0; q < nd; q++) {
                    p.setColor(q < full ? (i == month ? acc() : fg()) : Theme.alpha(fg(), 0.16f));
                    cv.drawCircle(bx + bw / 2f, bot - dd * (q + 0.5f), Math.min(dd, bw) * 0.4f, p);
                }
                Draw.label(cv, th, ini[i], bx + bw / 2f, top + cellH - ls * 0.3f, ls, i == month ? accT() : sub(), 0, p, cellW);
                continue;
            }
            p.setColor(Theme.alpha(fg(), 0.14f));
            rf.set(bx, top, bx + bw, bot);
            cv.drawRoundRect(rf, r, r, p);
            float f = i < month ? 1f : i == month ? frac : 0f;
            if (f > 0) {
                float fh = Math.max(bw, (bot - top) * f);
                p.setColor(i == month ? acc() : Theme.alpha(acc(), 0.5f));
                rf.set(bx, bot - fh, bx + bw, bot);
                cv.drawRoundRect(rf, r, r, p);
            }
            Draw.label(cv, th, ini[i], bx + bw / 2f, top + cellH - ls * 0.3f, ls, i == month ? accT() : sub(), 0, p, cellW);
        }
    }

    // ---------- giornata ----------

    private void dayProgress(Canvas cv, float W, float H) {
        Calendar c = Calendar.getInstance();
        int hr = c.get(Calendar.HOUR_OF_DAY), min = c.get(Calendar.MINUTE);
        float frac = (hr * 60 + min) / 1440f;
        float pad = H * 0.27f;
        Draw.label(cv, th, T.t("Giornata"), pad, H * 0.36f, H * 0.14f, sub(), -1, p, W * 0.5f);
        Draw.big(cv, th, Math.round(frac * 100) + "%", W - pad, H * 0.3f, H * 0.2f, W * 0.4f, accT(), "", acc(), 1, p, true);
        // indicatore lineare di Material 3, spesso e arrotondato
        float bw = W - pad * 2, bh = Math.min(H * 0.16f, 16f * getResources().getDisplayMetrics().density), cy = H * 0.68f;
        progressBar(cv, pad, cy, bw, bh, frac, acc());
    }

    // ---------- orologio ad anello ----------

    private void clockRing(Canvas cv, float W, float H) {
        Calendar c = Calendar.getInstance();
        int min = c.get(Calendar.MINUTE);
        String hh = time("HH", "h");
        float cx = W / 2f, cy = H / 2f, R = Math.min(W, H) * 0.4f;
        // indicatore circolare di Material 3: traccia tenue e arco dei minuti nel primario
        float sw = R * 0.12f;
        if (skin != PLAIN) {
            progressRing(cv, cx, cy, R * 0.94f, R * 0.14f, min / 60f);
            Draw.big(cv, th, hh, cx, cy, R * 0.62f, R * 1.2f, fg(), "", acc(), 0, p, true, prog(1, hh));
            return;
        }
        rf.set(cx - R, cy - R, cx + R, cy + R);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(sw);
        p.setColor(Theme.alpha(acc(), 0.24f));
        cv.drawArc(rf, 0, 360, false, p);
        p.setColor(acc());
        cv.drawArc(rf, -90, Math.max(1f, 360f * min / 60f), false, p);
        p.setStyle(Paint.Style.FILL);
        Draw.big(cv, th, hh, cx, cy, R * 0.62f, R * 1.2f, fg(), "", acc(), 0, p, true, prog(1, hh));
    }

    // ---------- luna ----------

    static final double SYNODIC = 29.530588853;

    /** Età della luna in giorni (0 = luna nuova). */
    static double moonAge() {
        long ref = 947182440000L; // 6 gennaio 2000, 18:14 UTC: luna nuova
        double days = (System.currentTimeMillis() - ref) / 86400000.0;
        double age = days % SYNODIC;
        return age < 0 ? age + SYNODIC : age;
    }

    static String moonName(double age) {
        String[] n = {T.t("Luna nuova"), T.t("Crescente"), T.t("Primo quarto"), T.t("Gibbosa crescente"), T.t("Luna piena"),
                T.t("Gibbosa calante"), T.t("Ultimo quarto"), T.t("Calante")};
        return n[(int) Math.floor((age / SYNODIC) * 8 + 0.5) % 8];
    }

    /** Fila di punti lungo un tracciato: pieni fino a frac, tenui dopo. */
    private void dotted(Canvas cv, Path path, float r, float frac) {
        android.graphics.PathMeasure pm = new android.graphics.PathMeasure(path, false);
        float len = pm.getLength(), step = r * 3.2f;
        int n = Math.max(2, Math.round(len / step));
        float[] at = new float[2];
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i <= n; i++) {
            if (!pm.getPosTan(len * i / n, at, null)) continue;
            p.setColor(i <= frac * n && frac > 0 ? acc() : Theme.alpha(acc(), 0.24f));
            cv.drawCircle(at[0], at[1], r, p);
        }
    }

    /**
     * I mari della faccia visibile, al posto giusto (nord in alto): x, y, semiassi e inclinazione, in parti del raggio.
     * Procellarum, Imbrium, Serenitatis, Tranquillitatis, Crisium, Fecunditatis, Nectaris, Nubium, Humorum, Cognitum, Frigoris, Vaporum.
     */
    private static final float[][] SEAS = {{-0.66f, -0.20f, 0.20f, 0.44f, 8}, {-0.27f, -0.50f, 0.30f, 0.26f, 0}, {0.27f, -0.44f, 0.19f, 0.17f, 0},
            {0.46f, -0.13f, 0.24f, 0.17f, 25}, {0.80f, -0.29f, 0.075f, 0.12f, 10}, {0.76f, 0.09f, 0.11f, 0.19f, -10}, {0.55f, 0.27f, 0.10f, 0.10f, 0},
            {-0.24f, 0.37f, 0.18f, 0.15f, 0}, {-0.60f, 0.41f, 0.10f, 0.12f, 0}, {-0.38f, 0.17f, 0.17f, 0.11f, 20}, {0f, -0.82f, 0.36f, 0.045f, 0}, {0.05f, -0.22f, 0.09f, 0.07f, 0}};
    /** Crateri chiari: Tycho, Copernico, Keplero, Aristarco, Langrenus, Proclo. */
    private static final float[][] RAYS = {{-0.15f, 0.69f, 0.045f}, {-0.33f, -0.17f, 0.042f}, {-0.61f, -0.14f, 0.026f}, {-0.68f, -0.40f, 0.024f}, {0.86f, 0.15f, 0.03f}, {0.70f, -0.27f, 0.02f}};
    private static Path seas;

    /** Contorno unico dei mari per un disco di raggio 1, con bordi irregolari. */
    private static Path seas() {
        if (seas != null) return seas;
        Path all = new Path();
        for (int k = 0; k < SEAS.length; k++) {
            float[] q = SEAS[k], pt = new float[20];
            double tilt = Math.toRadians(q[4]);
            for (int i = 0; i < 10; i++) {
                double a = Math.PI * 2 * i / 10;
                float w = 0.92f + 0.17f * CatArt.hash(k * 31 + i * 7 + 5), x = q[2] * w * (float) Math.cos(a), y = q[3] * w * (float) Math.sin(a);
                pt[i * 2] = q[0] + x * (float) Math.cos(tilt) - y * (float) Math.sin(tilt);
                pt[i * 2 + 1] = q[1] + x * (float) Math.sin(tilt) + y * (float) Math.cos(tilt);
            }
            all.op(CatArt.blob(pt), Path.Op.UNION);
        }
        return seas = all;
    }

    /** Parte illuminata di un disco: mezzo cerchio più mezza ellisse (il terminatore). c = coseno della fase. */
    private static Path lit(float cx, float cy, float R, double c, boolean waxing) {
        Path l = new Path();
        float e = Math.max(0.01f, R * (float) Math.abs(c));
        l.arcTo(new RectF(cx - R, cy - R, cx + R, cy + R), -90, waxing ? 180 : -180, true);
        // dal basso si risale lungo il terminatore: verso la luce quando è una falce, dall'altra parte quando è gibbosa
        boolean right = waxing == c > 0;
        l.arcTo(new RectF(cx - e, cy - R, cx + e, cy + R), 90, right ? -180 : 180, false);
        l.close();
        return l;
    }

    private void moonDisc(Canvas cv, float cx, float cy, float R, double age) {
        double c = Math.cos(2 * Math.PI * age / SYNODIC);
        boolean waxing = age < SYNODIC / 2;
        p.setStyle(Paint.Style.FILL);
        if (skin == DOTS) {
            // disco di punti: pieni alla luce, a metà nei mari, tenui in ombra
            int n = R > 60 ? 17 : 11;
            float d = R * 2 / n;
            for (int i = 0; i < n * n; i++) {
                float x = (i % n + 0.5f) * d - R, y = (i / n + 0.5f) * d - R;
                if (x * x + y * y > R * R * 0.98f) continue;
                float edge = (float) (Math.sqrt(R * R - y * y) * c);
                boolean on = waxing ? x > edge : x < -edge, sea = false;
                for (float[] q : SEAS) {
                    float u = (x / R - q[0]) / q[2], v = (y / R - q[1]) / q[3];
                    if (u * u + v * v < 1) sea = true;
                }
                p.setColor(on ? (sea ? Theme.alpha(fg(), 0.5f) : fg()) : Theme.alpha(fg(), 0.13f));
                cv.drawCircle(cx + x, cy + y, d * 0.4f, p);
            }
            return;
        }
        Palette q = th.palette;
        boolean bright = Color.luminance(fg()) < 0.4f;                       // scheda chiara: l'ombra è più scura, la luce resta crema
        int dark = q.tone(Palette.N2, bright ? 52 : 25), darkSea = q.tone(Palette.N2, bright ? 46 : 21);
        int land = Theme.blend(q.tone(Palette.N2, 95), 0xFFFFF3D6, 0.45f), sea = Theme.blend(q.tone(Palette.N2, 78), 0xFFE2D3B4, 0.3f);
        Path m = new Path();
        android.graphics.Matrix mx = new android.graphics.Matrix();
        mx.setScale(R, R);
        mx.postTranslate(cx, cy);
        seas().transform(mx, m);
        Path disc = new Path();
        disc.addCircle(cx, cy, R, Path.Direction.CW);
        m.op(disc, Path.Op.INTERSECT);
        p.setColor(dark);
        cv.drawPath(disc, p);
        p.setColor(darkSea);
        cv.drawPath(m, p);
        // più passaggi: la penombra ammorbidisce il terminatore
        int steps = R > 90 ? 7 : 4;
        for (int k = 0; k < steps; k++) {
            double cc = Math.max(-1, Math.min(1, c - (steps - 1 - k) * 0.12 / steps));
            int al = k == steps - 1 ? 255 : 255 / (steps - k);
            if (cc > 0.999) continue;
            int save = cv.saveLayerAlpha(cx - R, cy - R, cx + R, cy + R, al);
            cv.clipPath(lit(cx, cy, R, cc, waxing));
            p.setColor(land);
            cv.drawPath(disc, p);
            p.setColor(sea);
            cv.drawPath(m, p);
            for (int i = 0; i < RAYS.length; i++) {
                float[] t = RAYS[i];
                float x = cx + t[0] * R, y = cy + t[1] * R, r = t[2] * R;
                if (i < 2) {
                    // raggiera di Tycho e Copernico
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeCap(Paint.Cap.ROUND);
                    for (int g = 0; g < 9; g++) {
                        double a = g * 0.698 + CatArt.hash(g * 5 + i) * 0.4;
                        float len = r * (i == 0 ? 3.2f + 5.5f * CatArt.hash(g * 3 + 1) : 2.4f + 1.6f * CatArt.hash(g * 3 + 2));
                        p.setStrokeWidth(r * 0.34f);
                        p.setColor(Theme.alpha(0xFFFFFFFF, 0.34f));
                        cv.drawLine(x + (float) Math.cos(a) * r * 1.4f, y + (float) Math.sin(a) * r * 1.4f, x + (float) Math.cos(a) * len, y + (float) Math.sin(a) * len, p);
                    }
                    p.setStyle(Paint.Style.FILL);
                }
                p.setColor(0xFFFFFFFF);
                cv.drawCircle(x, y, r * 1.25f, p);
                p.setColor(Theme.blend(land, sea, 0.6f));
                cv.drawCircle(x + r * 0.15f, y + r * 0.12f, r * 0.7f, p);
            }
            cv.restoreToCount(save);
        }
        // il bordo si scurisce appena: il disco sembra una sfera
        p.setShader(new android.graphics.RadialGradient(cx, cy, R, new int[]{0, 0, 0x30000000}, new float[]{0, 0.72f, 1}, android.graphics.Shader.TileMode.CLAMP));
        cv.drawCircle(cx, cy, R, p);
        p.setShader(null);
    }

    private void moon(Canvas cv, float W, float H) {
        double age = moonAge();
        int illum = (int) Math.round((1 - Math.cos(2 * Math.PI * age / SYNODIC)) / 2 * 100);
        boolean circ = isCircle();
        float m = Math.min(W, H);
        if (circ) {
            shade(false);
            moonDisc(cv, W / 2f, H / 2f, m * 0.36f, age);
            return;
        }
        float R = m * 0.275f, cy = H * 0.385f;
        shade(false);
        if (skin == YOU) {
            // alone a biscotto dietro il disco
            float d = R * 2.5f;
            cv.save();
            cv.translate(W / 2f - d / 2f, cy - d / 2f);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Theme.alpha(acc(), 0.2f));
            cv.drawPath(Shapes.path(8, d, d, 0), p);
            cv.restore();
        }
        moonDisc(cv, W / 2f, cy, R, age);
        shade(true);
        // quando arriva la prossima luna piena o nuova
        double toFull = (SYNODIC / 2 - age + SYNODIC) % SYNODIC, toNew = SYNODIC - age;
        boolean full = toFull < toNew;
        int days = (int) Math.round(Math.min(toFull, toNew));
        String next = days == 0 ? "" : " · " + (full ? T.t("piena") : T.t("nuova")) + " " + T.t("tra ") + days + T.n(days, " giorno", " giorni");
        Draw.label(cv, th, moonName(age), W / 2f, H * 0.82f, H * 0.08f, fg(), 0, p, W * 0.85f);
        Draw.label(cv, th, illum + "%" + next, W / 2f, H * 0.915f, H * 0.06f, sub(), 0, p, W * 0.86f);
    }

    // ---------- alba e tramonto ----------

    private void sun(Canvas cv, float W, float H) {
        if (!State.wOk || State.sunrise.isEmpty()) {
            Draw.icon(cv, Draw.SUN, W / 2f, H * 0.42f, Math.min(W, H) * 0.3f, p, fg(), acc());
            Draw.label(cv, th, T.t("Tocca per il meteo"), W / 2f, H * 0.8f, Math.min(W, H) * 0.08f, sub(), 0, p, W * 0.8f);
            return;
        }
        float pad = Math.min(W, H) * 0.14f, cx = W / 2f, frac = State.sunFraction();
        boolean tall = dh >= 2;
        float ls = tall ? H * 0.075f : H * 0.13f, side = H * 0.27f;
        // nella pillola gli orari stanno ai lati dell'arco, lontani dalla curva
        float baseY = tall ? H * 0.6f : H * 0.7f, ry = tall ? Math.min((W - pad * 2) / 2f, baseY - pad * 1.3f) : H * 0.42f;
        float rx = tall ? ry : Math.max(H * 0.3f, Math.min(H * 1.5f, W / 2f - side - H * 0.57f));
        float sw = Math.min(W, H) * 0.035f;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(sw);
        p.setColor(Theme.alpha(acc(), 0.24f));
        rf.set(cx - rx, baseY - ry, cx + rx, baseY + ry);
        if (skin == DOTS) {
            clip.reset();
            clip.addArc(rf, 180, 180);
            dotted(cv, clip, sw * 0.62f, Math.max(0f, Math.min(1f, frac)));
        } else {
            if (skin == YOU) p.setStrokeWidth(sw *= 1.5f);
            cv.drawArc(rf, 180, 180, false, p);
            if (frac > 0) {
                p.setColor(acc());
                cv.drawArc(rf, 180, 180 * Math.min(1f, frac), false, p);
            }
        }
        p.setStyle(Paint.Style.FILL);
        if (frac >= 0 && frac <= 1) {
            double a = Math.PI * frac;
            float sx = cx - (float) Math.cos(a) * rx, sy = baseY - (float) Math.sin(a) * ry;
            if (skin == YOU) {
                float d = Math.min(ry * 0.62f, sw * 6f);
                badge(cv, sx, sy, d);
                Draw.icon(cv, Draw.SUN, sx, sy, d * 0.56f, p, on(acc()), on(acc()));
            } else {
                p.setColor(Theme.alpha(acc(), 0.3f));
                cv.drawCircle(sx, sy, sw * 3.4f, p);
                p.setColor(acc());
                cv.drawCircle(sx, sy, sw * 2.1f, p);
            }
        }
        float ty = tall ? baseY + ls * 1.9f : H / 2f, tx = tall ? pad : side;
        Draw.big(cv, th, State.sunrise, tx, ty, ls, tall ? W * 0.4f : H * 0.62f, fg(), ":", acc(), -1, p, true);
        Draw.big(cv, th, State.sunset, W - tx, ty, ls, tall ? W * 0.4f : H * 0.62f, fg(), ":", acc(), 1, p, true);
        if (tall && State.uvMax >= 0) {
            Draw.label(cv, th, "UV max " + State.uvMax, W / 2f, H - pad * 0.8f, H * 0.06f, sub(), 0, p, W * 0.8f);
        }
    }

    // ---------- meteo delle prossime ore ----------

    private void weatherHours(Canvas cv, float W, float H) {
        if (!State.wOk || State.hTemp.length == 0) {
            prompt(cv, W, H, Draw.PARTLY, T.t("Tocca per il meteo"));
            return;
        }
        int start = State.hourIndex();
        int n = Math.min(dw >= 4 ? 6 : 4, State.hTemp.length - start);
        if (n <= 0) return;
        float pad = Math.min(W, H) * 0.1f;
        float cw = (W - pad * 2) / n;
        int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
        for (int i = 0; i < n; i++) {
            lo = Math.min(lo, State.hTemp[start + i]);
            hi = Math.max(hi, State.hTemp[start + i]);
        }
        boolean tall = dh >= 2;
        if (skin != PLAIN) {
            // l'ora di adesso dentro una pillola
            float pw = Math.min(cw * 0.9f, H * 0.36f);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Theme.alpha(acc(), 0.2f));
            rf.set(pad + cw / 2f - pw / 2f, tall ? H * 0.09f : H * 0.1f, pad + cw / 2f + pw / 2f, tall ? H * 0.63f : H * 0.88f);
            cv.drawRoundRect(rf, pw / 2f, pw / 2f, p);
        }
        if (tall) {
            // andamento della temperatura: una curva morbida, con il punto di adesso in evidenza
            clip.reset();
            float[] ys = new float[n];
            for (int i = 0; i < n; i++) ys[i] = H * (0.84f - 0.14f * (hi == lo ? 0.5f : (State.hTemp[start + i] - lo) / (float) (hi - lo)));
            clip.moveTo(pad + cw / 2f, ys[0]);
            for (int i = 1; i < n; i++) {
                float x = pad + cw * i + cw / 2f;
                float m0 = (ys[i] - ys[Math.max(0, i - 2)]) / 2f, m1 = (ys[Math.min(n - 1, i + 1)] - ys[i - 1]) / 2f; // pendenze ai due capi
                clip.cubicTo(x - cw * 2 / 3f, ys[i - 1] + m0 / 3f, x - cw / 3f, ys[i] - m1 / 3f, x, ys[i]);
            }
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeWidth(H * 0.018f);
            p.setColor(acc());
            if (skin == DOTS) dotted(cv, clip, H * 0.016f, 1f);
            else {
                if (skin == YOU) p.setStrokeWidth(H * 0.026f);
                cv.drawPath(clip, p);
            }
            p.setStyle(Paint.Style.FILL);
            cv.drawCircle(pad + cw / 2f, ys[0], H * (skin == PLAIN ? 0.024f : 0.034f), p);
        }
        for (int i = 0; i < n; i++) {
            int k = start + i;
            float x = pad + cw * i + cw / 2f;
            String lab = i == 0 ? T.t("ora") : State.hLabel[k];
            Draw.label(cv, th, lab, x, tall ? H * 0.2f : H * 0.28f, tall ? H * 0.065f : H * 0.13f,
                    i == 0 ? accT() : sub(), 0, p, cw * 0.9f);
            if (tall) {
                Draw.icon(cv, Draw.weatherIcon(State.hCode[k]), x, H * 0.38f, Math.min(cw * 0.6f, H * 0.18f), p, fg(), acc());
                Draw.big(cv, th, State.hTemp[k] + "°", x, H * 0.55f, H * 0.075f, cw * 0.9f, fg(), "°", acc(), 0, p, true);
            } else {
                Draw.big(cv, th, State.hTemp[k] + "°", x, H * 0.64f, H * 0.2f, cw * 0.9f, fg(), "°", acc(), 0, p, true);
            }
        }
    }

    // ---------- contatore ----------

    private void counter(Canvas cv, float W, float H) {
        long n = WData.getLong(item, "n", 0);
        String title = WData.get(item, "t", "");
        String s = String.valueOf(n);
        if (isCircle()) {
            Draw.big(cv, th, s, W / 2f, title.isEmpty() ? H / 2f : H * 0.45f, H * 0.26f, W * 0.62f, fg(), "", acc(), 0, p, true,
                    prog(0, s));
            if (!title.isEmpty()) Draw.label(cv, th, title, W / 2f, H * 0.76f, H * 0.08f, sub(), 0, p, W * 0.6f);
            return;
        }
        float pad = H * 0.2f;
        if (skin != PLAIN) {
            float d = H * 0.62f, cx = W - H * 0.19f - d / 2f;
            Draw.big(cv, th, s, H * 0.3f, title.isEmpty() ? H / 2f : H * 0.42f, H * 0.36f, W - d - H * 0.7f, fg(), "", acc(), -1, p, true, prog(0, s));
            if (!title.isEmpty()) Draw.label(cv, th, title, H * 0.3f, H * 0.82f, H * 0.13f, sub(), -1, p, W - d - H * 0.7f);
            p.setColor(acc());
            if (!badge(cv, cx, H / 2f, d)) cv.drawCircle(cx, H / 2f, d / 2f, p);
            p.setColor(on(acc()));
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeWidth(d * 0.09f);
            cv.drawLine(cx - d * 0.18f, H / 2f, cx + d * 0.18f, H / 2f, p);
            cv.drawLine(cx, H / 2f - d * 0.18f, cx, H / 2f + d * 0.18f, p);
            return;
        }
        Draw.big(cv, th, s, pad, H / 2f, H * 0.42f, W * 0.55f, fg(), "", acc(), -1, p, true, prog(0, s));
        Draw.label(cv, th, title.isEmpty() ? T.t("Contatore") : title, W - pad, H * 0.44f, H * 0.13f, sub(), 1, p, W * 0.4f);
        p.setColor(acc());
        cv.drawCircle(W - pad - H * 0.08f, H * 0.66f, H * 0.08f, p);
        p.setColor(on(acc()));
        p.setStrokeWidth(H * 0.025f);
        float px = W - pad - H * 0.08f, py = H * 0.66f, l = H * 0.04f;
        cv.drawLine(px - l, py, px + l, py, p);
        cv.drawLine(px, py - l, px, py + l, p);
    }

    // ---------- proverbio del giorno ----------

    static final String[] PROVERBS = {
            T.t("Chi dorme non piglia pesci."), T.t("Chi va piano va sano e va lontano."), T.t("Meglio tardi che mai."),
            T.t("L'abito non fa il monaco."), T.t("Chi trova un amico trova un tesoro."),
            T.t("Tra il dire e il fare c'è di mezzo il mare."), T.t("Non tutte le ciambelle riescono col buco."),
            T.t("Chi semina vento raccoglie tempesta."), T.t("Rosso di sera, bel tempo si spera."),
            T.t("Il buongiorno si vede dal mattino."), T.t("Chi la dura la vince."), T.t("L'unione fa la forza."),
            T.t("Sbagliando s'impara."), T.t("Paese che vai, usanza che trovi."), T.t("Chi fa da sé fa per tre."),
            T.t("A caval donato non si guarda in bocca."), T.t("Ogni lasciata è persa."), T.t("Chi cerca trova."),
            T.t("Meglio un uovo oggi che una gallina domani."), T.t("Una mela al giorno toglie il medico di torno."),
            T.t("Chi ben comincia è a metà dell'opera."), T.t("Non c'è rosa senza spine."), T.t("Volere è potere."),
            T.t("Il riso fa buon sangue."), T.t("Chi tace acconsente."), T.t("Fidarsi è bene, non fidarsi è meglio."),
            T.t("Occhio non vede, cuore non duole."), T.t("Can che abbaia non morde."), T.t("L'appetito vien mangiando."),
            T.t("Aiutati che il ciel t'aiuta."), T.t("Tutto è bene quel che finisce bene."),
            T.t("La pazienza è la virtù dei forti."), T.t("Dimmi con chi vai e ti dirò chi sei."),
            T.t("Batti il ferro finché è caldo."), T.t("Non rimandare a domani quello che puoi fare oggi."),
            T.t("Ride bene chi ride ultimo."), T.t("Gallina vecchia fa buon brodo."), T.t("Chi non risica non rosica."),
            T.t("Il tempo è galantuomo."), T.t("Acqua passata non macina più.")
    };

    static String proverb(Item it) {
        int day = Calendar.getInstance().get(Calendar.DAY_OF_YEAR);
        int off = (int) WData.getLong(it, "o", 0);
        int i = (day + off) % PROVERBS.length;
        return PROVERBS[i < 0 ? i + PROVERBS.length : i];
    }

    private void proverb(Canvas cv, float W, float H) {
        float pad = Math.min(W, H) * 0.14f;
        if (skin != PLAIN) tag(cv, T.t("Proverbio del giorno"), pad * 0.9f, pad + H * 0.03f, Math.min(W, H) * 0.07f, W - pad * 1.8f);
        else Draw.label(cv, th, T.t("Proverbio del giorno"), pad, pad + H * 0.06f, Math.min(W, H) * 0.07f, accT(), -1, p, W - pad * 2);
        android.text.TextPaint tp = new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG);
        tp.setColor(fg());
        tp.setTypeface(th.nuovo ? title() : Fonts.medium);
        float size = Math.min(W, H) * (dw >= 4 ? 0.13f : 0.11f);
        String text = proverb(item);
        android.text.StaticLayout sl;
        float maxH = H - pad * 2 - H * 0.12f;
        do {
            tp.setTextSize(size);
            sl = android.text.StaticLayout.Builder.obtain(text, 0, text.length(), tp, (int) (W - pad * 2))
                    .setLineSpacing(0, 1.05f).build();
            size *= 0.92f;
        } while (sl.getHeight() > maxH && size > 8);
        cv.save();
        cv.translate(pad, H - pad - sl.getHeight());
        sl.draw(cv);
        cv.restore();
    }

    // ---------- dado ----------

    private long rollTime;

    void roll() {
        rollTime = SystemClock.uptimeMillis();
        WData.put(item, "v", String.valueOf(1 + new java.util.Random().nextInt(6)));
        invalidate();
    }

    private void dice(Canvas cv, float W, float H) {
        int v = (int) WData.getLong(item, "v", 5);
        long el = SystemClock.uptimeMillis() - rollTime;
        if (rollTime > 0 && el < 500) {
            v = 1 + (int) ((el / 70) % 6);
            animating = true;
        }
        float m = Math.min(W, H), s = m * 0.5f;
        float cx = W / 2f, cy = H / 2f;
        float[][] pos = {{0, 0}, {-1, -1}, {1, 1}, {-1, 1}, {1, -1}, {-1, 0}, {1, 0}};
        int[][] faces = {{0}, {1, 2}, {1, 0, 2}, {1, 2, 3, 4}, {1, 2, 3, 4, 0}, {1, 2, 3, 4, 5, 6}};
        float d = s * 0.33f;
        for (int i : faces[Math.max(0, Math.min(5, v - 1))]) {
            p.setColor(v == 1 ? acc() : fg());
            cv.drawCircle(cx + pos[i][0] * d, cy + pos[i][1] * d, s * 0.12f, p);
        }
    }

    // ---------- settimana ----------

    private void week(Canvas cv, float W, float H) {
        Calendar c = Calendar.getInstance();
        int dow = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7; // lunedì = 0
        Calendar d = (Calendar) c.clone();
        d.add(Calendar.DAY_OF_MONTH, -dow);
        String[] names = T.en ? new String[]{"M", "T", "W", "T", "F", "S", "S"} : new String[]{"L", "M", "M", "G", "V", "S", "D"};
        float pad = H * 0.14f, cw = (W - pad * 2) / 7f;
        for (int i = 0; i < 7; i++) {
            float x = pad + cw * i + cw / 2f;
            boolean today = i == dow;
            Draw.label(cv, th, names[i], x, H * 0.33f, H * 0.14f, i >= 5 ? accT() : sub(), 0, p, cw);
            if (today) {
                p.setColor(acc());
                if (!badge(cv, x, H * 0.64f, Math.min(cw * 1.04f, H * 0.5f))) cv.drawCircle(x, H * 0.64f, Math.min(cw * 0.48f, H * 0.23f), p);
            }
            String num = String.valueOf(d.get(Calendar.DAY_OF_MONTH));
            Draw.big(cv, th, num, x, H * 0.64f, H * 0.165f, cw * 0.6f,
                    today ? (on(acc())) : (i < dow ? sub() : fg()), "", acc(), 0, p, true);
            d.add(Calendar.DAY_OF_MONTH, 1);
        }
    }

    // ---------- memoria ----------

    private void storage(Canvas cv, float W, float H) {
        long total = 0, free = 0;
        try {
            android.os.StatFs st = new android.os.StatFs(android.os.Environment.getDataDirectory().getPath());
            total = st.getTotalBytes();
            free = st.getAvailableBytes();
        } catch (Exception ignored) {
        }
        float used = total > 0 ? (total - free) / (float) total : 0;
        float pad = Math.min(W, H) * (dh >= 2 ? 0.14f : 0.28f);
        String gb = String.format(T.loc(), "%.0f", free / 1e9);
        boolean tall = dh >= 2;
        int col = used > 0.9f ? (th.light ? 0xFFC0161D : 0xFFFF8A80) : acc();
        if (skin != PLAIN && !tall) {
            float d = H * 0.7f, sx = H * 0.15f + d + H * 0.18f;
            emblem(cv, SectionIcons.CHIP, H * 0.15f + d / 2f, H / 2f, d);
            Draw.big(cv, th, gb + " GB", sx, H * 0.38f, H * 0.23f, W - sx - H * 0.3f, fg(), "", acc(), -1, p, true);
            progressBar(cv, sx, H * 0.73f, W - sx - H * 0.32f, H * 0.075f, used, col);
            return;
        }
        Draw.label(cv, th, T.t("Memoria libera"), pad, tall ? pad + H * 0.06f : H * 0.3f, tall ? H * 0.065f : H * 0.13f, sub(), -1,
                p, W - pad * 2);
        Draw.big(cv, th, gb + " GB", pad, tall ? H * 0.42f : H * 0.52f, tall ? H * 0.16f : H * 0.22f, W - pad * 2, fg(), "",
                acc(), -1, p, true);
        float bh = Math.max(5f, Math.min(W, H) * (tall ? 0.05f : 0.08f));
        progressBar(cv, pad, tall ? H * 0.66f : H * 0.76f, W - pad * 2, bh, used, col);
        if (tall) {
            String t = String.format(T.loc(), "%.0f%%", used * 100) + T.t(" usata di ")
                    + String.format(T.loc(), "%.0f GB", total / 1e9);
            Draw.label(cv, th, t, pad, H * 0.82f, H * 0.06f, sub(), -1, p, W - pad * 2);
        }
    }

    // ---------- nota ----------

    private void note(Canvas cv, float W, float H) {
        String t = WData.get(item, "t", "");
        float pad = Math.min(W, H) * 0.14f;
        if (skin != PLAIN && dh > 1) tag(cv, T.t("Nota"), pad * 0.9f, pad + H * 0.03f, Math.min(W, H) * 0.07f, W * 0.5f);
        else Draw.label(cv, th, T.t("Nota"), pad, pad + H * 0.04f, Math.min(W, H) * (dh == 1 ? 0.12f : 0.07f), accT(), -1, p,
                W * 0.5f);
        android.text.TextPaint tp = new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG);
        tp.setColor(t.isEmpty() ? sub() : fg());
        tp.setTypeface(body());
        float size = Math.min(W, H) * (dh == 1 ? 0.22f : 0.1f);
        String text = t.isEmpty() ? T.t("Tocca per scrivere") : t;
        float top = pad + H * (dh == 1 ? 0.12f : skin != PLAIN ? 0.15f : 0.1f);
        float maxH = H - top - pad * 0.7f;
        android.text.StaticLayout sl;
        do {
            tp.setTextSize(size);
            sl = android.text.StaticLayout.Builder.obtain(text, 0, text.length(), tp, (int) (W - pad * 2))
                    .setEllipsize(android.text.TextUtils.TruncateAt.END).setMaxLines(12).build();
            size *= 0.92f;
        } while (sl.getHeight() > maxH && size > 9);
        cv.save();
        cv.translate(pad, top);
        cv.clipRect(0, 0, W - pad * 2, maxH);
        sl.draw(cv);
        cv.restore();
    }

    // ---------- torcia ----------

    static final String[] BULB = {
            "...###...", "..#####..", ".#######.", ".#######.", ".#######.",
            "..#####..", "...###...", "...RRR...", "....R...."};

    private void torch(Canvas cv, float W, float H) {
        boolean on = State.torchOn;
        if (skin != PLAIN) {
            float d = Math.min(W, H) * 0.76f;
            if (on) emblem(cv, BULB, W / 2f, H / 2f, d);
            else Draw.icon(cv, BULB, W / 2f, H / 2f, d * 0.58f, p, fg(), acc());
            return;
        }
        if (on) {
            p.setColor(Theme.alpha(acc(), 0.25f));
            cv.drawCircle(W / 2f, H / 2f, Math.min(W, H) * 0.38f, p);
        }
        Draw.icon(cv, BULB, W / 2f, H / 2f, Math.min(W, H) * 0.42f, p, on ? acc() : Theme.alpha(fg(), 0.55f),
                on ? fg() : sub());
    }

    // ---------- musica ----------

    private float touchX = -1, touchY = -1;

    @Override
    public boolean onTouchEvent(android.view.MotionEvent ev) {
        squeeze(ev);
        if (ev.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) {
            touchX = ev.getX();
            touchY = ev.getY();
        }
        return super.onTouchEvent(ev);
    }

    /** Pulsante della musica sotto l'ultimo tocco: 1 indietro, 2 play/pausa, 3 avanti, 0 nessuno. */
    int mediaHit() {
        float W = getWidth(), H = contentH(), s = zoom();
        layoutBox(W, H);
        RectF[] b = mediaButtons(box.w, box.h);
        // il tocco riportato nelle coordinate del disegno (che può essere ingrandito o rimpicciolito)
        float tx = W / 2f + (touchX - W / 2f) / s - box.x, ty = H / 2f + (touchY - H / 2f) / s - box.y;
        for (int i = 0; i < 3; i++) {
            RectF r = new RectF(b[i]);
            r.inset(-r.width() * 0.15f, -r.height() * 0.2f);
            if (r.contains(tx, ty)) return i + 1;
        }
        return 0;
    }

    private RectF[] mediaButtons(float W, float H) {
        RectF[] out = new RectF[3];
        boolean tall = dh >= 2;
        float bs = tall ? Math.min(W, H) * 0.2f : H * 0.42f;
        float gap = bs * 0.35f;
        float total = bs * 3 + gap * 2;
        float x0 = tall ? (W - total) / 2f : W - H * 0.2f - total;
        float cy = tall ? H - Math.min(W, H) * 0.12f - bs / 2f : H / 2f;
        for (int i = 0; i < 3; i++) {
            float x = x0 + i * (bs + gap);
            out[i] = new RectF(x, cy - bs / 2f, x + bs, cy + bs / 2f);
        }
        return out;
    }

    // due note unite, 12×12 e senza righe o colonne vuote: così sta al centro del riquadro
    static final String[] NOTE = {
            "....#######R", "....########", "....#......#", "....#......#", "....#......#", "....#......#",
            "....#......#", "..###....###", ".####...####", "#####..#####", "#####..#####", ".###....###."};

    private void media(Canvas cv, float W, float H) {
        float m = Math.min(W, H);
        if (!DotNotifications.active()) {
            if (dh == 1 && dw > 1) {
                // una riga: simbolo a sinistra e invito accanto, leggibile
                if (skin != PLAIN) {
                    prompt(cv, W, H, SectionIcons.MUSIC, T.t("Tocca per vedere la musica in riproduzione"));
                    return;
                }
                Draw.icon(cv, SectionIcons.MUSIC, H * 0.55f, H / 2f, H * 0.38f, p, accT(), acc());
                Draw.label(cv, th, T.t("Tocca per vedere la musica in riproduzione"), H * 0.98f, H / 2f + H * 0.07f, H * 0.19f,
                        fg(), -1, p, W - H * 1.3f);
                return;
            }
            prompt(cv, W, H, SectionIcons.MUSIC, T.t("Tocca per attivare"));
            return;
        }
        boolean tall = dh >= 2;
        float pad = tall ? m * 0.12f : H * 0.16f;
        float artS = tall ? Math.min(H * 0.42f, W * 0.4f) : H - pad * 2;
        RectF art = new RectF(pad, pad, pad + artS, pad + artS);
        float rad = artS * 0.22f;
        if (DotNotifications.mArt != null) {
            cv.save();
            Path pa = new Path();
            if (skin == YOU) {
                pa.addPath(Shapes.path(8, artS, artS, 0), pad, pad);          // copertina a biscotto
            } else pa.addRoundRect(art, rad, rad, Path.Direction.CW);
            cv.clipPath(pa);
            Bitmap a = DotNotifications.mArt;
            float sc = Math.max(artS / a.getWidth(), artS / a.getHeight());
            float cw = artS / sc, ch = artS / sc;
            src.set(Math.round((a.getWidth() - cw) / 2f), Math.round((a.getHeight() - ch) / 2f),
                    Math.round((a.getWidth() + cw) / 2f), Math.round((a.getHeight() + ch) / 2f));
            cv.drawBitmap(a, src, art, bp);
            cv.restore();
        } else if (skin != PLAIN) {
            emblem(cv, SectionIcons.MUSIC, art.centerX(), art.centerY(), artS);
        } else {
            p.setColor(Theme.alpha(fg(), 0.1f));
            cv.drawRoundRect(art, rad, rad, p);
            Draw.icon(cv, NOTE, art.centerX(), art.centerY(), artS * 0.5f, p, fg(), acc());
        }
        String title = DotNotifications.mActive && !DotNotifications.mTitle.isEmpty() ? DotNotifications.mTitle
                : T.t("Niente in riproduzione");
        String artist = DotNotifications.mArtist;
        RectF[] b = mediaButtons(W, H);
        float tx, tw, ty;
        if (tall) {
            tx = tall && W >= H * 1.5f ? art.right + pad : pad;
            ty = tall && W >= H * 1.5f ? pad + artS * 0.35f : art.bottom + m * 0.12f;
            tw = W - tx - pad;
        } else {
            tx = art.right + pad * 0.8f;
            ty = H * 0.45f;
            tw = b[0].left - tx - pad * 0.5f;
        }
        android.text.TextPaint tp = new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG);
        tp.setColor(fg());
        tp.setTypeface(Fonts.medium);
        tp.setTextSize(tall ? m * 0.095f : H * 0.2f);
        if (tw > 10) {
            cv.drawText(android.text.TextUtils.ellipsize(title, tp, tw, android.text.TextUtils.TruncateAt.END).toString(),
                    tx, ty, tp);
            if (!artist.isEmpty()) {
                tp.setColor(sub());
                tp.setTypeface(body());
                tp.setTextSize(tall ? m * 0.075f : H * 0.16f);
                cv.drawText(android.text.TextUtils.ellipsize(artist, tp, tw, android.text.TextUtils.TruncateAt.END)
                        .toString(), tx, ty + tp.getTextSize() * 1.35f, tp);
            }
        }
        // pulsanti: indietro, play/pausa, avanti
        for (int i = 0; i < 3; i++) {
            RectF r = b[i];
            float cx = r.centerX(), cy = r.centerY(), s = r.width();
            if (i == 1) {
                p.setColor(acc());
                if (!badge(cv, cx, cy, s * 1.14f)) cv.drawCircle(cx, cy, s / 2f, p);
                p.setColor(on(acc()));
                if (DotNotifications.mPlaying) {
                    float bw = s * 0.1f, bh = s * 0.34f;
                    cv.drawRoundRect(cx - bw * 1.8f, cy - bh, cx - bw * 0.6f, cy + bh, bw / 2, bw / 2, p);
                    cv.drawRoundRect(cx + bw * 0.6f, cy - bh, cx + bw * 1.8f, cy + bh, bw / 2, bw / 2, p);
                } else {
                    Path t = new Path();
                    t.moveTo(cx - s * 0.13f, cy - s * 0.2f);
                    t.lineTo(cx + s * 0.22f, cy);
                    t.lineTo(cx - s * 0.13f, cy + s * 0.2f);
                    t.close();
                    cv.drawPath(t, p);
                }
            } else {
                p.setColor(fg());
                float dir = i == 0 ? -1 : 1;
                Path t = new Path();
                t.moveTo(cx - dir * s * 0.16f, cy - s * 0.18f);
                t.lineTo(cx + dir * s * 0.12f, cy);
                t.lineTo(cx - dir * s * 0.16f, cy + s * 0.18f);
                t.close();
                cv.drawPath(t, p);
                float bx = cx + dir * s * 0.16f;
                cv.drawRect(bx - s * 0.035f, cy - s * 0.18f, bx + s * 0.035f, cy + s * 0.18f, p);
            }
        }
    }

    // ---------- benessere digitale ----------

    static final String[] HOURGLASS = {
            "#########", ".#.....#.", "..#...#..", "...#R#...", "....R....",
            "...#.#...", "..#.R.#..", ".#RRRRR#.", "#########"};
    static final String[] TARGET = {
            "..#####..", ".#.....#.", "#..###..#", "#.#...#.#", "#.#.R.#.#",
            "#.#...#.#", "#..###..#", ".#.....#.", "..#####.."};

    private void usage(Canvas cv, float W, float H) {
        float m = Math.min(W, H);
        if (!Usage.permitted) {
            prompt(cv, W, H, HOURGLASS, T.t("Tocca per attivare"));
            return;
        }
        List<Usage.App> top = Usage.today;
        String total = Usage.shortFmt(Usage.total);
        float pad = dh >= 2 ? m * 0.12f : H * 0.2f;
        if (dh == 1) {
            Draw.label(cv, th, T.t("Oggi"), pad, H * 0.36f, H * 0.14f, sub(), -1, p, W * 0.4f);
            Draw.big(cv, th, total, pad, H * 0.64f, H * 0.26f, W * 0.5f, fg(), "hmHM", acc(), -1, p, false);
            if (W > H * 3 && !top.isEmpty()) {
                // app più usata a destra
                String name = Usage.name(top.get(0).pkg);
                Draw.label(cv, th, name, W - pad, H * 0.42f, H * 0.14f, fg(), 1, p, W * 0.4f);
                Draw.label(cv, th, Usage.fmt(top.get(0).ms), W - pad, H * 0.68f, H * 0.12f, sub(), 1, p, W * 0.4f);
            }
            return;
        }
        boolean wide = W >= H * 1.6f;
        float leftW = wide ? W * 0.42f : W - pad * 2;
        Draw.label(cv, th, T.t("Tempo di utilizzo"), pad, pad + m * 0.06f, m * 0.07f, sub(), -1, p, leftW);
        Draw.big(cv, th, total, pad, pad + m * 0.27f, m * 0.17f, leftW, fg(), "hmHM", acc(), -1, p, false);
        if (wide) {
            Draw.label(cv, th, Usage.unlocks + T.n(Usage.unlocks, " sblocco", " sblocchi"), pad, H - pad, m * 0.065f, sub(), -1, p, leftW);
        }
        float x0 = wide ? W * 0.5f : pad, x1 = W - pad;
        float y0 = wide ? pad : pad + m * 0.48f, y1 = H - pad * 0.8f;
        int rows = wide ? 4 : 3;
        float rh = (y1 - y0) / rows;
        long max = top.isEmpty() ? 1 : Math.max(1, top.get(0).ms);
        android.text.TextPaint tp = new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG);
        tp.setTypeface(body());
        tp.setTextSize(Math.min(rh * 0.36f, m * 0.075f));
        if (top.isEmpty()) {
            tp.setColor(sub());
            cv.drawText(T.t("Ancora niente oggi"), x0, y0 + rh * 0.6f, tp);
            return;
        }
        for (int i = 0; i < rows && i < top.size(); i++) {
            Usage.App a = top.get(i);
            float y = y0 + rh * i;
            String t = Usage.shortFmt(a.ms);
            tp.setColor(sub());
            float tw = tp.measureText(t);
            cv.drawText(t, x1 - tw, y + rh * 0.45f, tp);
            tp.setColor(fg());
            cv.drawText(android.text.TextUtils.ellipsize(Usage.name(a.pkg), tp, x1 - x0 - tw - m * 0.04f,
                    android.text.TextUtils.TruncateAt.END).toString(), x0, y + rh * 0.45f, tp);
            progressBar(cv, x0, y + rh * 0.72f, x1 - x0, Math.max(4f, rh * 0.15f), Math.max(0.03f, a.ms / (float) max), i == 0 ? acc() : sub());
        }
    }

    private void focus(Canvas cv, float W, float H) {
        boolean on = Usage.focusActive;
        long until = Usage.focusUntil;
        float m = Math.min(W, H);
        if (skin != PLAIN) {
            float d = isCircle() ? m * 0.76f : H * 0.68f, ix = isCircle() ? W / 2f : H / 2f;
            if (on) emblem(cv, TARGET, ix, H / 2f, d);
            else Draw.icon(cv, TARGET, ix, H / 2f, d * 0.58f, p, fg(), acc());
            if (isCircle()) return;
        } else if (isCircle()) {
            if (on) {
                p.setColor(Theme.alpha(acc(), 0.22f));
                cv.drawCircle(W / 2f, H / 2f, m * 0.4f, p);
            }
            Draw.icon(cv, TARGET, W / 2f, H / 2f, m * 0.42f, p, on ? acc() : Theme.alpha(fg(), 0.55f), on ? fg() : acc());
            return;
        }
        if (skin == PLAIN) Draw.icon(cv, TARGET, H / 2f, H / 2f, H * 0.42f, p, on ? acc() : Theme.alpha(fg(), 0.55f), on ? fg() : acc());
        float x = H * 0.95f;
        Draw.label(cv, th, "Focus", x, H * 0.44f, H * 0.17f, fg(), -1, p, W - x - H * 0.2f);
        String st = !on ? T.t("Spento") : until == Long.MAX_VALUE ? T.t("Attivo")
                : T.t("Fino alle ") + new SimpleDateFormat(h24 ? "HH:mm" : "h:mm", T.loc()).format(new Date(until));
        Draw.label(cv, th, st, x, H * 0.7f, H * 0.13f, on ? accT() : sub(), -1, p, W - x - H * 0.2f);
    }

    // ---------- sveglia e ricerca ----------

    private void alarm(Canvas cv, float W, float H) {
        String next = State.nextAlarm;
        if (isCircle()) {
            if (next.isEmpty()) {
                Draw.icon(cv, Draw.BELL, W / 2f, H / 2f, W * 0.36f, p, fg(), acc());
            } else {
                Draw.icon(cv, Draw.BELL, W / 2f, H * 0.33f, W * 0.2f, p, fg(), acc());
                Draw.big(cv, th, next, W / 2f, H * 0.64f, H * 0.12f, W * 0.66f, fg(), ":", acc(), 0, p, false);
            }
            return;
        }
        if (skin != PLAIN) emblem(cv, Draw.BELL, H / 2f, H / 2f, H * 0.68f);
        else Draw.icon(cv, Draw.BELL, H / 2f, H / 2f, H * 0.42f, p, fg(), acc());
        Draw.big(cv, th, next.isEmpty() ? "--:--" : next, W - H * 0.35f, H / 2f, H * 0.3f, W * 0.55f,
                fg(), ":", acc(), 1, p, false);
    }

    private void search(Canvas cv, float W, float H) {
        if (skin != PLAIN) {
            emblem(cv, Draw.SEARCH, H / 2f, H / 2f, H * 0.68f);
            Draw.label(cv, th, T.t("Cerca app"), H, H / 2f + H * 0.07f, H * 0.2f, fg(), -1, p, W - H * 1.3f);
            return;
        }
        Draw.icon(cv, Draw.SEARCH, H * 0.55f, H / 2f, H * 0.34f, p, fg(), acc());
        Draw.label(cv, th, T.t("Cerca app"), H * 0.95f, H / 2f + H * 0.07f, H * 0.2f, sub(), -1, p, W - H * 1.3f);
    }
}
