package it.rex.youlauncher;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

/**
 * Il gatto nero alla finestra, in stile Material: poche forme piatte e arrotondate, tre toni della stessa tinta.
 * Ogni posa è una fila di numeri (corpo, testa, zampe, coda) con lo stesso ordine: per cambiare posa le forme si trasformano
 * l'una nell'altra. Tutto passa da un filtro morbido, quindi nessun gesto può scattare o spezzarsi.
 * Unità: larghezza schermo = 100; origine sul davanzale; y negativa = verso l'alto; il gatto è rivolto a sinistra.
 */
final class CatArt {
    static final int SLEEP = 0, WAKE = 1, STRETCH = 2, GROOM = 3, WATCH = 4, EAT = 5, NAP = 6, PLAY = 7, REST = 8, AWAKE = 9;

    // posti nella fila di numeri: corpo (9 punti), testa, coda (4 punti), zampe (3 punti l'una), coscia, oggetti
    private static final int BODY = 0, HX = 18, HY = 19, ROT = 20, FACE = 21, OPEN = 22, YAW = 23, EARS = 24, TAIL = 25, FORE = 33, FORE2 = 39, HIND = 45, HIND2 = 51,
            HAUNCH = 57, BOWL = 62, YARN = 63, BALL = 64, LIT = 65, N = 66;

    private static final float[] SIT = {
            -6, 0, -8.2f, -8.5f, -6.8f, -16.5f, -1, -19.5f, 5, -14.5f, 9.6f, -8, 10.4f, -3, 7, 0, 0, 0,
            -4.2f, -22.6f, 0, 1, 1, -0.35f, 0,
            8, -2.2f, 13.5f, -1.4f, 18, -2.4f, 19.5f, -7.5f,
            -4.6f, -9, -5.4f, -5, -6.6f, -1.5f, -2, -9, -2, -5, -2.6f, -1.5f,
            5, -5, 5, -3, 2.6f, -1.5f, 5, -5, 5, -3, 5, -1.6f,
            5, -5.6f, 5.2f, 5.4f, 1, 0, 0, 0, 1};
    private static final float[] LOAF = {
            -10.5f, 0, -12.6f, -4.6f, -10, -9.6f, -3.5f, -12, 4, -12.6f, 10.4f, -10.2f, 13.2f, -5, 11, 0, 0, 0,
            -8.4f, -14.2f, 0, 1, 1, -0.2f, 0,
            11.4f, -2.4f, 15.6f, -0.2f, 11, 1.1f, 3.5f, 0.6f,
            -8.6f, -3.4f, -11.5f, -1.5f, -14.6f, -1.5f, -9, -3.4f, -12, -1.6f, -16.6f, -1.6f,
            8, -5, 8, -3, 6, -1.6f, 8, -5, 8, -3, 7, -1.6f,
            7.4f, -5.4f, 5, 5, 1, 0, 0, 0, 1};
    private static final float[][] POSES = new float[10][];

    static {
        POSES[SLEEP] = with(LOAF, BODY, -12, 0, -13.4f, -4.6f, -9.6f, -9.6f, -2.6f, -12, 4.6f, -11.4f, 11, -8.2f, 13.6f, -3.8f, 11, 0, 0, 0, -8.2f, -5.2f, -9, 1, 0, 0, 0,
                12, -3, 14.6f, 1.6f, 6, 1.6f, -2.6f, 0.2f,
                -8, -3, -8, -2.4f, -8, -1.7f, -8, -3, -8, -2.4f, -8, -1.7f);
        POSES[NAP] = with(LOAF, HX, -9.4f, -8.8f, -7, 1, 0, -0.1f, 0, 11.4f, -2.4f, 15.6f, 0.6f, 20, 0.4f, 22.5f, -1.6f);
        POSES[WAKE] = with(LOAF, HX, -8.8f, -12.4f, -3, 1, 0.45f, -0.1f, 0);
        POSES[AWAKE] = LOAF;
        POSES[REST] = with(LOAF, TAIL, 11.4f, -2.4f, 16, 0.2f, 18.6f, 5, 16.6f, 10.4f);
        POSES[STRETCH] = with(LOAF, BODY, -12, -0.8f, -13.4f, -3.4f, -9.4f, -7, -2.4f, -9.4f, 4.4f, -14, 10.6f, -17.4f, 14.4f, -13.6f, 12, -7.4f, 0, -3.6f,
                -12.4f, -8.4f, -5, 1, 0, -0.1f, 0, 12.6f, -14.5f, 19.5f, -16.5f, 20, -24.5f, 15.6f, -29,
                -9.4f, -4, -14.5f, -1.9f, -20.4f, -1.5f, -8, -4, -12, -1.9f, -17, -1.5f, 10.4f, -10, 12.6f, -5.6f, 10.8f, -1.6f, 12.2f, -10, 14.4f, -5.6f, 14, -1.6f, 10, -11.4f, 4.6f, 5.4f, 1);
        POSES[GROOM] = with(with(SIT, FORE, -5, -11.5f, -10.6f, -11, -9.2f, -17.6f), HX, -4.4f, -21.8f, -8, 1, 0, -0.5f, 0);
        POSES[WATCH] = with(with(SIT, BODY, -7.4f, 0, -9, -6.6f, -6, -14.8f, 0, -18.8f, 6, -14.8f, 9, -6.6f, 7.4f, 0, 4, 0.2f, -4, 0.2f, 0, -21.8f, 0, 0, 0, 0, 0,
                4.6f, -1.6f, 11, 0.4f, 14.6f, 4.4f, 13, 10.4f), FORE, -2, -7, -2, -5, -2, -3, 2, -7, 2, -5, 2, -3);
        POSES[WATCH][LIT] = 0;
        POSES[WATCH][HAUNCH] = 0;
        POSES[WATCH][HAUNCH + 1] = -5;
        POSES[WATCH][HAUNCH + 4] = 0;
        POSES[EAT] = with(LOAF, BODY, -6.4f, 0, -8.8f, -4.6f, -6.8f, -9.4f, 0, -12.6f, 6.4f, -13.4f, 11.4f, -10.4f, 13.2f, -4.6f, 10.6f, 0, 2, 0, -12.4f, -7.2f, -4, 1, 0, -0.1f, 0,
                12, -2.4f, 17, -0.6f, 21, -2.6f, 21.6f, -7,
                -4, -4, -4, -3, -4.6f, -1.6f, -3, -4, -3, -3, -3, -1.6f);
        POSES[EAT][BOWL] = 1;
        POSES[PLAY] = with(LOAF, BODY, -7, -1.2f, -9.4f, -5, -7.6f, -10, -1, -11.6f, 5, -13.4f, 10.6f, -12.6f, 13.2f, -7.4f, 10.6f, -1.6f, 1, -2.2f,
                -8.8f, -14, 0, 1, 1, -0.6f, 0, 12, -10, 19.5f, -10.5f, 20.6f, -17, 16.6f, -21.6f,
                -7, -6, -11, -5, -13.4f, -1.6f, -5, -6, -6.4f, -4, -6.8f, -1.6f, 8.4f, -6, 9.8f, -4, 7, -1.6f, 11, -6, 12.6f, -4, 10.6f, -1.6f, 8.4f, -7.4f, 4.8f, 5.2f, 1);
        POSES[PLAY][YARN] = 1;
    }

    private static float[] with(float[] base, int at, float... v) {
        float[] o = base.clone();
        System.arraycopy(v, 0, o, at, v.length);
        return o;
    }

    /** Cosa fa il gatto a quest'ora (0-24). */
    static int pose(float h) {
        if (h < 5f) return SLEEP;
        if (h < 6f) return WAKE;
        if (h < 7f) return AWAKE;
        if (h < 8f) return STRETCH;
        if (h < 10f) return GROOM;
        if (h < 12f) return WATCH;
        if (h < 14f) return EAT;
        if (h < 16f) return NAP;
        if (h < 18f) return PLAY;
        if (h < 20f) return WATCH;
        if (h < 22f) return REST;
        if (h < 23.5f) return WATCH;
        return SLEEP;
    }

    private final int iris;
    private final Paint f = new Paint(Paint.ANTI_ALIAS_FLAG), s = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final float[] want = new float[N], now = new float[N], from = new float[N];
    private int pose = -1;
    private float changed, last = Float.NaN, speed;
    /** Quanto è buio, da 0 a 1 (pupille larghe). */
    float night;
    /** Tre toni della stessa tinta (lontano, corpo, vicino) e l'accento degli oggetti. */
    int deep = 0xFF17151C, body = 0xFF211F27, soft = 0xFF302D38, accent = 0xFFC27A6B;

    CatArt(int iris) {
        this.iris = iris;
        s.setStyle(Paint.Style.STROKE);
        s.setStrokeCap(Paint.Cap.ROUND);
        s.setStrokeJoin(Paint.Join.ROUND);
    }

    // ---------- tempo ----------

    static float ease(float x) {
        x = Math.max(0f, Math.min(1f, x));
        return x * x * (3f - 2f * x);
    }

    /** Numero fisso ma imprevedibile tra 0 e 1. */
    static float hash(int n) {
        n = (n << 13) ^ n;
        return ((n * (n * n * 15731 + 789221) + 1376312589) & 0x7FFFFFFF) / 2147483648f;
    }

    /** Un gesto ogni tanto: va da 0 a 1 mentre accade (dura len secondi), 0 per il resto. */
    static float gesture(float t, float every, float len, int seed) {
        int n = (int) (t / every);
        float x = (t - n * every - hash(n * 7 + seed) * (every - len)) / len;
        return x <= 0f || x >= 1f ? 0f : x;
    }

    /** Attenzione che resta ferma, poi si sposta: valori tra -1 e 1. */
    static float glance(float t, float hold, int seed) {
        int n = (int) (t / hold);
        float a = hash(n * 3 + seed) * 2f - 1f, b = hash(n * 3 + 3 + seed) * 2f - 1f;
        return a + (b - a) * ease((t - n * hold - hold + 0.9f) / 0.9f);
    }

    static float window(float x) {
        return x <= 0f || x >= 1f ? 0f : ease(x * 5f) * ease((1f - x) * 5f);
    }

    private static float wave(float x) {
        return 0.5f - 0.5f * (float) Math.cos(2 * Math.PI * x);
    }

    /** Vero mentre si muove in fretta: allora servono più fotogrammi. */
    boolean lively() {
        return speed > 2.5f;
    }

    // ---------- regia ----------

    /** what: posa; gx: dove sta la luce (-1 sinistra, 1 destra); poke: 1 appena toccato, poi scende a 0. */
    void draw(Canvas c, int what, float t, float gx, float poke) {
        boolean first = pose < 0;
        float dt = Float.isNaN(last) ? 0f : t - last;
        if (dt < 0f || dt > 0.5f) dt = 0.05f;                               // l'orologio è ripartito
        if (t < last) changed = t - 10f;
        last = t;
        if (first) {
            pose = what;
            changed = t - 10f;
            System.arraycopy(POSES[what], 0, from, 0, N);
        } else if (what != pose) {
            System.arraycopy(want, 0, from, 0, N);                          // riparte da com'è adesso, anche a metà strada
            pose = what;
            changed = t;
        }
        float k = ease((t - changed) / 1.5f);
        for (int i = 0; i < N; i++) want[i] = from[i] + (POSES[pose][i] - from[i]) * k;
        float[] base = k < 1f ? want.clone() : null;                        // la forma di base, senza i gesti
        act(want, t, gx, poke, k);
        float top = 0f;
        for (int i = 0; i < N; i++) {
            float rate = i >= FORE && i < FORE2 || i == OPEN || i == EARS || i == BALL ? 20f : i >= TAIL && i < FORE ? 7f : 10f;
            float d = first ? want[i] - now[i] : (want[i] - now[i]) * (1f - (float) Math.exp(-rate * dt));
            now[i] += d;
            if (dt > 0f && i != ROT) top = Math.max(top, Math.abs(d) / dt);
        }
        speed = first ? 0f : top;
        if (base != null) System.arraycopy(base, 0, want, 0, N);
        paint(c);
    }

    private void act(float[] q, float t, float gx, float poke, float k) {
        boolean asleep = pose == SLEEP || pose == NAP;
        float look = glance(t, 5.3f, 31), since = t - changed;
        // respiro: il dorso sale appena, la testa lo segue
        float in = (asleep ? 0.045f : 0.022f) * wave(t / (asleep ? 4.6f : 3.4f));
        for (int i = 1; i < 18; i += 2) q[i] *= 1f + in;
        q[HY] += q[HY] * in * 0.7f;
        // coda: un'onda lenta che parte dalla radice, a momenti
        float life = asleep ? 0.12f : pose == PLAY ? 1.1f : pose == WATCH ? 1f : 0.55f;
        for (int i = 1; i < 4; i++) {
            float at = t - i * 0.22f, a = life * i * (0.06f * glance(at, 6.1f, 51) + 0.13f * window(gesture(at, 8f, 4.6f, 41)) * (float) Math.sin(at * 2.7f));
            float ox = q[TAIL], oy = q[TAIL + 1], x = q[TAIL + i * 2] - ox, y = q[TAIL + i * 2 + 1] - oy, cs = (float) Math.cos(a), sn = (float) Math.sin(a);
            q[TAIL + i * 2] = ox + x * cs - y * sn;
            q[TAIL + i * 2 + 1] = oy + x * sn + y * cs;
        }
        q[EARS] = 14f * wave(gesture(t, 7.3f, 0.45f, 61));
        switch (pose) {
            case WAKE: {
                float n = t % 9f / 9f, drop = n < 0.75f ? ease(n / 0.75f) : 1f - ease((n - 0.75f) / 0.08f);   // ciondola, poi si riprende
                q[HY] += 3f * drop * k;
                q[ROT] -= 5f * drop * k;
                q[OPEN] = 0.6f * (1f - drop);
                break;
            }
            case STRETCH: {
                float push = window((t % 9f) / 6f) * k;                     // si allunga, tiene, molla
                for (int i : new int[]{FORE + 4, FORE2 + 4}) q[i] -= 1.6f * push;
                q[HX] -= 0.9f * push;
                q[HY] += 1.1f * push;
                for (int i : new int[]{9, 11, 13}) q[i] -= 1.1f * push;
                break;
            }
            case GROOM: {
                // lecca la zampa, poi se la passa dietro l'orecchio
                float n = since % 10f, lick = ease((n - 1f) / 0.6f) * ease((4.6f - n) / 0.6f), rub = ease((n - 4.8f) / 0.6f) * ease((8.4f - n) / 0.6f), rest = Math.max(0f, 1f - lick - rub);
                float l = wave(n * 1.5f), u = wave(n * 0.85f);
                q[FORE + 2] += (0.6f * rub) * k;
                q[FORE + 3] += (-3f * rub + 1.6f * rest) * k;
                q[FORE + 4] += ((0.9f - 0.3f * l) * lick + (0.4f + 1.2f * u) * rub - 0.6f * rest) * k;
                q[FORE + 5] += ((-0.6f + 1.2f * l) * lick - (7.4f - 4.6f * u) * rub + 5f * rest) * k;
                q[ROT] += (3f * l * lick - 7f * rub + 7f * rest) * k;
                q[HY] += 0.5f * l * lick * k;
                q[OPEN] = rest * k;
                break;
            }
            case EAT: {
                float n = since % 13f, up = ease((n - 8.6f) / 0.8f) * ease((12.4f - n) / 0.8f);
                q[HY] += ((1f - up) * 1.1f * wave(n * 1.7f) - 5.6f * up) * k;
                q[HX] += 1.4f * up * k;
                q[ROT] += (4f * up + 3f * look * up) * k;
                q[YAW] += 0.5f * look * up;
                q[OPEN] = up;
                break;
            }
            case PLAY: {
                float n = since % 8f, aim = ease((n - 1f) / 0.8f) * (n < 2.4f ? 1f : 0f), hit = n > 2.4f ? ease((n - 2.4f) / 0.12f) * ease((3.5f - n) / 0.7f) : 0f;
                float tap = window((n - 5f) / 2.2f) * wave((n - 5f) * 1.4f);
                q[FORE + 2] += (0.8f * aim - 1.8f * hit) * k;
                q[FORE + 3] += (-3.4f * aim - 0.8f * hit - 1.4f * tap) * k;
                q[FORE + 4] += (1.2f * aim - 3.4f * hit - 0.8f * tap) * k;
                q[FORE + 5] += (-6.4f * aim - 0.4f * hit - 2.4f * tap) * k;
                q[BALL] = -6f * ease((n - 2.5f) / 1.5f) * (1f - ease((n - 5f) / 2.2f));
                q[HX] -= (0.8f * aim + 0.4f * hit) * k;
                q[HY] += 1.4f * aim * k;
                q[YAW] -= 0.2f * aim;
                for (int i : new int[]{8, 10, 12}) q[i] += 0.5f * aim * (float) Math.sin(n * 13f) * k;   // sculetta prima del colpo
                break;
            }
            case WATCH:
                // segue la luce e gli uccelli; ogni tanto si volta verso la stanza
                q[HX] += (0.9f * gx + 0.7f * look) * k;
                q[ROT] += (6f * gx + 5f * look) * k;
                break;
            case SLEEP: case NAP:
                break;
            default:
                q[ROT] += 4f * look * k;
                q[YAW] += 0.55f * look + 0.2f * gx;
                q[OPEN] = pose == REST ? 0.55f + 0.45f * ease(glance(t, 7f, 2) + 0.7f) : 1f;
        }
        if (poke > 0f) {                                                    // una carezza: guarda verso di te e chiude piano gli occhi
            float a = ease((1f - poke) * 6f) * ease(poke * 4f), slow = window((1f - poke - 0.35f) / 0.4f);
            q[FACE] = Math.max(q[FACE], a);
            q[YAW] *= 1f - a;
            q[ROT] += (4f - q[ROT]) * a * 0.8f;
            q[HY] -= (pose == SLEEP ? 1.2f : 0.7f) * a;
            q[EARS] += 8f * a;
            q[OPEN] = Math.max(q[OPEN], a) * (1f - slow * a);
        } else if (q[OPEN] > 0.3f && gesture(t, 4.7f, 0.18f, 21) > 0f) q[OPEN] = 0f;
        if (pose != WATCH) q[HX] = Math.max(q[HX], -15f);
    }

    // ---------- disegno ----------

    private Paint ink(int col) {
        f.setColor(col);
        return f;
    }

    private Paint pen(int col, float w) {
        s.setColor(col);
        s.setStrokeWidth(w);
        return s;
    }

    /** Sagoma morbida e chiusa che passa per i punti dati (x, y alternati). */
    static Path blob(float... p) {
        return smooth(p, 0, p.length / 2);
    }

    private static Path smooth(float[] p, int at, int n) {
        Path out = new Path();
        out.moveTo(p[at], p[at + 1]);
        for (int i = 0; i < n; i++) {
            int a = at + (i + n - 1) % n * 2, b = at + i * 2, c = at + (i + 1) % n * 2, d = at + (i + 2) % n * 2;
            out.cubicTo(p[b] + (p[c] - p[a]) / 6f, p[b + 1] + (p[c + 1] - p[a + 1]) / 6f, p[c] - (p[d] - p[b]) / 6f, p[c + 1] - (p[d + 1] - p[b + 1]) / 6f, p[c], p[c + 1]);
        }
        out.close();
        return out;
    }

    private void oval(Canvas c, float x, float y, float rx, float ry, int col) {
        r.set(x - rx, y - ry, x + rx, y + ry);
        c.drawOval(r, ink(col));
    }

    /** Zampa: un tubo arrotondato con il piede appena più largo. */
    private void leg(Canvas c, int at, float w, int col) {
        float[] q = now;
        Path p = new Path();
        p.moveTo(q[at], q[at + 1]);
        p.quadTo(q[at + 2], q[at + 3], q[at + 4], q[at + 5]);
        c.drawPath(p, pen(col, w));
        c.drawCircle(q[at + 4] - 0.35f, q[at + 5], w * 0.54f, ink(col));
    }

    private void paint(Canvas c) {
        float[] q = now;
        // ombra piatta sul davanzale
        float a = 99, b = -99;
        for (int i = 0; i < 18; i += 2) if (q[i + 1] > -2.6f) {
            a = Math.min(a, q[i]);
            b = Math.max(b, q[i]);
        }
        for (int i : new int[]{FORE, FORE2, HIND, HIND2}) if (q[i + 5] > -2.2f) {
            a = Math.min(a, q[i + 4] - 1.5f);
            b = Math.max(b, q[i + 4] + 1.5f);
        }
        r.set(a - 1.5f, -0.5f, b + 1.5f, 1.5f);
        c.drawOval(r, ink(0x38000000));
        if (q[BOWL] > 0.02f) bowl(c, q[BOWL], false);
        if (q[YARN] > 0.02f) yarn(c, q[YARN], q[BALL]);
        leg(c, HIND2, 3.8f, deep);
        leg(c, FORE2, 3.2f, deep);
        Path trunk = smooth(q, BODY, 9);
        c.drawPath(trunk, ink(body));
        // coda: una linea di spessore uguale, con la punta tonda
        Path t = new Path();
        t.moveTo(q[TAIL], q[TAIL + 1]);
        t.quadTo(q[TAIL + 2], q[TAIL + 3], (q[TAIL + 2] + q[TAIL + 4]) / 2f, (q[TAIL + 3] + q[TAIL + 5]) / 2f);
        t.quadTo(q[TAIL + 4], q[TAIL + 5], q[TAIL + 6], q[TAIL + 7]);
        leg(c, HIND, 3.8f, body);
        c.save();
        c.clipPath(trunk);
        oval(c, q[HAUNCH], q[HAUNCH + 1], q[HAUNCH + 2], q[HAUNCH + 3], Theme.alpha(soft, 0.55f * Math.max(0f, Math.min(1f, q[HAUNCH + 4]))));
        c.restore();
        c.drawPath(t, pen(soft, 2.7f));
        boolean raised = q[FORE + 5] < -8f;
        if (!raised) leg(c, FORE, 3.2f, Theme.blend(body, soft, Math.max(0f, Math.min(1f, q[LIT]))));
        head(c);
        if (raised) leg(c, FORE, 3.2f, Theme.blend(soft, 0xFFFFFFFF, 0.07f));
        if (q[BOWL] > 0.02f) bowl(c, q[BOWL], true);
    }

    private void head(Canvas c) {
        float[] q = now;
        float face = Math.max(0f, Math.min(1f, q[FACE])), yaw = Math.max(-1f, Math.min(1f, q[YAW]));
        c.save();
        c.translate(q[HX], q[HY]);
        c.rotate(q[ROT]);
        for (int i = -1; i <= 1; i += 2) {                                  // orecchie: triangoli con gli angoli tondi
            c.save();
            c.rotate(i * (i < 0 ? q[EARS] : q[EARS] * 0.25f), i * 3f, -2.6f);
            c.translate(yaw * 0.35f, 0);
            Path e = new Path();
            e.moveTo(i * 0.9f, -3.9f);
            e.quadTo(i * 2.9f, -5.6f, i * 4.3f, -6.3f);
            e.quadTo(i * 5.3f, -4.2f, i * 5f, -1f);
            e.close();
            c.drawPath(e, ink(soft));
            c.drawPath(e, pen(soft, 1.1f));
            if (face > 0.02f) {
                Path n = new Path();
                n.moveTo(i * 2.5f, -4.1f);
                n.lineTo(i * 4.1f, -5.4f);
                n.lineTo(i * 4.5f, -3f);
                n.close();
                int in = Theme.alpha(Theme.blend(soft, accent, 0.42f), face);
                c.drawPath(n, ink(in));
            }
            c.restore();
        }
        c.drawPath(blob(-5.6f, 0.4f, -4.7f, -3.1f, 0, -4.6f, 4.7f, -3.1f, 5.6f, 0.4f, 3.9f, 3.5f, 0, 4.5f, -3.9f, 3.5f), ink(soft));
        if (face > 0.02f) {
            float open = Math.max(0f, Math.min(1f, q[OPEN])), x = yaw * 1.3f;
            for (int i = -1; i <= 1; i += 2) {
                float ex = x + i * 2.3f;
                if (open < 0.18f) {
                    Path l = new Path();
                    l.moveTo(ex - 0.95f, 0.1f);
                    l.quadTo(ex, 0.95f, ex + 0.95f, 0.1f);
                    c.drawPath(l, pen(Theme.alpha(Theme.blend(soft, 0xFFFFFFFF, 0.42f), face), 0.36f));
                } else {
                    oval(c, ex, 0.25f, 0.84f, 0.92f * open, Theme.alpha(iris, face));
                    oval(c, ex + yaw * 0.12f, 0.25f, 0.24f + 0.22f * night, 0.74f * open, Theme.alpha(deep, face));
                }
            }
            oval(c, x * 1.2f, 1.95f, 0.55f, 0.38f, Theme.alpha(accent, face * 0.9f));
        }
        c.restore();
    }

    // ---------- oggetti ----------

    /** Ciotola: il fondo sta dietro al muso, il bordo davanti. */
    private void bowl(Canvas c, float k, boolean front) {
        c.save();
        c.scale(k, k, -13.4f, 1f);
        float x = -13.4f;
        if (!front) oval(c, x, -3.5f, 5.4f, 1.1f, Theme.blend(accent, 0xFF000000, 0.42f));
        else {
            Path b = new Path();
            b.moveTo(x - 5.4f, -3.6f);
            b.lineTo(x + 5.4f, -3.6f);
            b.cubicTo(x + 5.2f, -0.6f, x + 3.8f, 1f, x + 2.4f, 1f);
            b.lineTo(x - 2.4f, 1f);
            b.cubicTo(x - 3.8f, 1f, x - 5.2f, -0.6f, x - 5.4f, -3.6f);
            b.close();
            c.drawPath(b, ink(accent));
            c.drawLine(x - 5.1f, -3.5f, x + 5.1f, -3.5f, pen(Theme.blend(accent, 0xFFFFFFFF, 0.22f), 0.8f));
        }
        c.restore();
    }

    private void yarn(Canvas c, float k, float roll) {
        float x = -19f + roll, y = -2.2f;
        c.save();
        c.scale(k, k, x, 0.8f);
        Path w = new Path();
        w.moveTo(x, 0.7f);
        w.cubicTo(x + 4, 1.4f, x + 7, 0.2f, x + 10.5f, 1.1f);
        c.drawPath(w, pen(accent, 0.45f));
        c.drawCircle(x, y, 3f, ink(accent));
        c.rotate(roll * 19f, x, y);
        int hi = Theme.blend(accent, 0xFFFFFFFF, 0.28f);
        for (int i = -1; i <= 1; i++) {
            r.set(x - 3f + i * 1.5f, y - 2f, x + 1f + i * 1.5f, y + 2f);
            c.drawArc(r, -50, 100, false, pen(hi, 0.4f));
        }
        c.restore();
    }
}
