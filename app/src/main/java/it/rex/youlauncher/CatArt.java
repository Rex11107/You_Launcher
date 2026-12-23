package it.rex.youlauncher;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

/**
 * Il gatto nero alla finestra: sagome vere (vedi Sagoma) trattate come una xilografia, nero pieno e pochi tagli di luce
 * dalla parte del sole o della luna. Sta quasi sempre fermo; respira, muove coda e orecchie, gira la testa.
 * Unità: larghezza schermo = 100; origine sul davanzale; y negativa = verso l'alto.
 */
final class CatArt {
    static final int SLEEP = 0, WAKE = 1, STRETCH = 2, GROOM = 3, WATCH = 4, EAT = 5, NAP = 6, PLAY = 7, REST = 8, AWAKE = 9;
    private static final String[] SHAPE = {"dorme", "sdraiato", "stira", "lava", "guarda", "sdraiato", "dorme", "gioca", "riposa", "sveglio"};
    private static final int INK = 0xFF0D0C10, FUR = 0xFF28252D;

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
    /** Quanto è buio, da 0 a 1 (pupille larghe). */
    float night;
    /** Luce del sole o della luna: colore dei tagli e lato (-1 sinistra, 1 destra). */
    int edge = FUR;
    float side = 1f;

    CatArt(int iris) {
        this.iris = iris;
        s.setStyle(Paint.Style.STROKE);
        s.setStrokeCap(Paint.Cap.ROUND);
    }

    // ---------- tempo: pause e scatti, mai onde regolari ----------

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

    /** Attenzione che resta ferma, poi si sposta in mezzo secondo: valori tra -1 e 1. */
    static float glance(float t, float hold, int seed) {
        int n = (int) (t / hold);
        float a = hash(n * 3 + seed) * 2f - 1f, b = hash(n * 3 + 3 + seed) * 2f - 1f;
        return a + (b - a) * ease((t - n * hold - hold * 0.8f) / 0.55f);
    }

    /** Respiro: si riempie, si svuota più piano, poi una pausa. */
    private static float breath(float t, float period) {
        float x = t % period / period;
        return x < 0.38f ? ease(x / 0.38f) : x < 0.88f ? 1f - ease((x - 0.38f) / 0.5f) : 0f;
    }

    static float window(float x) {
        return x <= 0f ? 0f : ease(x * 6f) * ease((1f - x) * 6f);
    }

    private static float bump(float x) {
        return x <= 0f || x >= 1f ? 0f : (float) Math.sin(Math.PI * x);
    }

    // ---------- regia ----------

    /** gx: dove sta la luce (-1 sinistra, 1 destra); poke: 1 appena toccato, poi scende a 0. */
    void draw(Canvas c, int pose, float t, float gx, float poke) {
        Sagoma g = Sagoma.get(SHAPE[pose]);
        if (g == null) return;
        g.rest();
        boolean asleep = pose == SLEEP || pose == NAP;
        float look = glance(t, 5.3f, 31), head = 0f, paw = 0f, open = 1f, wide = 1f, tongue = 0f, ball = 0f;
        float touch = ease(Math.min(1f, (1f - poke) * 5f)) * ease(poke * 4f) * (poke > 0 ? 1f : 0f);
        switch (pose) {
            case WAKE: {
                // ciondola: la testa scende piano, poi si riprende di colpo
                float c1 = t % 9f / 9f;
                head = c1 < 0.8f ? -13f * ease(c1 / 0.8f) : -13f * (1f - ease((c1 - 0.8f) / 0.07f));
                open = c1 < 0.8f ? 0.55f * (1f - ease(c1 / 0.6f)) : 0.55f * ease((c1 - 0.82f) / 0.1f);
                break;
            }
            case AWAKE:
                head = 7f * look;
                paw = -4f * window(gesture(t, 13f, 2.4f, 17));
                open = 0.8f;
                break;
            case STRETCH: {
                float push = window(t % 11f / 8f);                              // si allunga, tiene, molla
                wide = 1f + 0.030f * push;
                head = -5f * push;
                open = 0f;
                break;
            }
            case GROOM: {
                float c1 = t % 15f, on = ease(c1 / 0.9f) * ease((11f - c1) / 0.9f);
                boolean lick = c1 > 1.2f && c1 < 4.8f || c1 > 6f && c1 < 10.2f;
                float b = lick ? bump(c1 * 2.4f % 1f) : 0f;
                paw = on * (63f + 3f * b);
                head = on * (-54f + 8f * b) + (1f - on) * 5f * look;
                tongue = b * on;
                open = 1f - 0.75f * on;
                break;
            }
            case EAT: {
                float c1 = t % 17f, up = ease((c1 - 12.6f) / 0.6f) * ease((16.6f - c1) / 0.6f);   // ogni tanto si ferma e ascolta
                boolean chew = c1 % 5f < 3.9f && up == 0f;
                g.turn("n", -44f * (1f - up));
                head = -24f * (1f - up) + (chew ? 5f * bump(c1 * 2.2f % 1f) : 0f) + 6f * up * look;
                open = up > 0.5f ? 1f : -1f;                                    // a testa bassa il muso è nella ciotola
                break;
            }
            case PLAY: {
                float c1 = t % 9f, hit = 0f;
                if (c1 > 3f && c1 < 4.2f) hit = c1 < 3.14f ? (c1 - 3f) / 0.14f : 1f - ease((c1 - 3.3f) / 0.7f);
                float tap = c1 > 6.4f && c1 < 8.4f ? bump((c1 - 6.4f) * 1.5f % 1f) : 0f;   // la richiama a colpetti
                paw = 15f * ease((c1 - 1.6f) / 1f) * ease((3f - c1) / 0.1f) - 13f * hit + 7f * tap;
                head = -4f * hit + 3f * look;
                ball = -7.5f * (c1 < 3.1f ? 0f : 1f - (float) Math.exp(-(c1 - 3.1f) * 2.4f)) + 7.5f * ease((c1 - 6.4f) / 2f);
                break;
            }
            case REST:
                head = 6f * look + 3f * gx;
                open = 0.65f + 0.35f * ease(glance(t, 7f, 2) + 0.7f);
                break;
            case WATCH: {
                // segue la luce, con piccoli scatti dietro a uccelli e auto
                head = 5f * gx + 4.5f * look;
                break;
            }
            default: break;
        }
        if (touch > 0) {                                                    // toccato: alza la testa e socchiude gli occhi
            head += (asleep ? 0f : pose == EAT || pose == GROOM ? 20f : 5f) * touch;
            open = Math.max(open, touch) * (1f - 0.9f * bump((1f - poke - 0.45f) / 0.25f));
        }
        if (!asleep && open > 0f && gesture(t, 5.6f, 0.16f, 21) > 0) open = 0f;
        g.turn("h", head);
        g.turn("p", paw);
        float ear = gesture(t, 6.7f, 0.32f, 61);
        g.turn("e", 17f * bump(ear) + 14f * touch * bump((1f - poke) * 5f % 1f) + 3f * glance(t, 4.3f, 80));
        // coda: la punta arriva dopo la radice; colpetti a gruppi, poi riposo
        float life = asleep ? 0.22f : pose == PLAY ? 0.8f : pose == WATCH ? 1.15f : 0.7f;
        for (int j = 0; j < 4; j++) {
            float q = t - j * 0.16f, burst = window(gesture(q, 7.4f, 3.2f, 41));
            g.turn("t" + j, life * (0.35f + 0.25f * j) * (7f * glance(q, 6.1f, 51) + 15f * burst * (float) Math.sin(q * 4.6f)));
        }
        g.pose(1f + (asleep ? 0.020f : 0.010f) * breath(t, asleep ? 4.8f : 3.5f), wide);

        c.save();
        if (pose == NAP) c.scale(-1, 1);
        shadow(c, g);
        if (pose == EAT) bowl(c, false);
        if (pose == PLAY) yarn(c, ball);
        paint(c, g, pose == NAP ? -side : side, open, tongue);
        if (pose == EAT) bowl(c, true);
        c.restore();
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
        Path out = new Path();
        int n = p.length / 2;
        out.moveTo(p[0], p[1]);
        for (int i = 0; i < n; i++) {
            int a = (i + n - 1) % n * 2, b = i * 2, c = (i + 1) % n * 2, d = (i + 2) % n * 2;
            out.cubicTo(p[b] + (p[c] - p[a]) / 6f, p[b + 1] + (p[c + 1] - p[a + 1]) / 6f, p[c] - (p[d] - p[b]) / 6f, p[c + 1] - (p[d + 1] - p[b + 1]) / 6f, p[c], p[c + 1]);
        }
        out.close();
        return out;
    }

    private void paint(Canvas c, Sagoma g, float lx, float open, float tongue) {
        Path body = g.path('o'), fur = g.path('f');
        c.save();
        c.translate(lx * 0.30f, -0.24f);
        c.drawPath(body, ink(edge));
        c.restore();
        c.drawPath(body, ink(INK));
        boolean carved = !fur.isEmpty();
        if (carved) c.drawPath(fur, ink(Theme.blend(FUR, edge, 0.10f)));
        else hatch(c, g.parts.get(0), lx, edge);
        int cut = Theme.blend(INK, edge, 0.46f);
        for (Sagoma.Part p : g.parts) {
            if (p.kind == 'c') c.drawPath(lens(p, 0.40f), ink(cut));
            else if (p.kind == 'e' && open >= 0f) eye(c, p, open);
        }
        if (tongue > 0.15f) for (Sagoma.Part p : g.parts) if (p.kind == 'e') {   // appena sotto il muso, dalla parte della zampa
            float dx = p.px[1] - p.px[0], dy = p.py[1] - p.py[0], l = Math.max(1e-3f, (float) Math.hypot(dx, dy)), x = p.px[0] + (-dx * 3.5f - dy * 1.0f) / l, y = p.py[0] + (-dy * 3.5f + dx * 1.0f) / l;
            c.drawCircle(x, y, 0.42f * tongue, ink(0xFFB4685F));
        }
    }

    /** Linea incisa: sottile alle estremità, più larga in mezzo. */
    private static Path lens(Sagoma.Part p, float w) {
        int n = p.px.length;
        Path out = new Path();
        for (int s = 0; s < 2; s++) for (int i = 0; i < n; i++) {
            int k = s == 0 ? i : n - 1 - i, a = Math.max(0, k - 1), b = Math.min(n - 1, k + 1);
            float dx = p.px[b] - p.px[a], dy = p.py[b] - p.py[a], l = Math.max(1e-3f, (float) Math.hypot(dx, dy));
            float h = (s == 0 ? 0.5f : -0.5f) * w * (float) Math.sin(Math.PI * (k + 0.15f) / (n - 0.7f)), x = p.px[k] - dy / l * h, y = p.py[k] + dx / l * h;
            if (s + i == 0) out.moveTo(x, y);
            else out.lineTo(x, y);
        }
        out.close();
        return out;
    }

    /** Tratteggio da incisione: colpi corti che seguono il pelo, solo sul lato in luce. */
    private void hatch(Canvas c, Sagoma.Part p, float lx, int col) {
        int n = p.px.length;
        float area = 0;
        for (int i = 0; i < n; i++) area += p.px[i] * p.py[(i + 1) % n] - p.px[(i + 1) % n] * p.py[i];
        float turn = area > 0 ? 1 : -1;
        Path all = new Path();
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            float dx = p.px[j] - p.px[i], dy = p.py[j] - p.py[i], l = (float) Math.hypot(dx, dy);
            if (l < 0.05f) continue;
            dx /= l;
            dy /= l;
            float nx = dy * turn, ny = -dx * turn, lit = nx * lx * 0.72f - ny * 0.69f;
            if (lit < 0.12f) continue;
            int m = Math.max(1, Math.round(l / 0.62f));
            for (int k = 0; k < m; k++) {
                float a = hash(i * 13 + k * 5 + 1), b = hash(i * 13 + k * 5 + 2);
                if (a < 0.24f) continue;                                    // qualche colpo manca: è fatto a mano
                float u = (k + 0.2f + 0.6f * b) / m, in = 0.40f + 0.35f * b, x = p.px[i] + (p.px[j] - p.px[i]) * u - nx * in, y = p.py[i] + (p.py[j] - p.py[i]) * u - ny * in;
                float go = dx > 0.1f || Math.abs(dx) <= 0.1f && dy > 0 ? 1 : -1, len = (0.7f + 1.5f * a) * (0.45f + 0.55f * lit);
                float vx = dx * go * 0.90f - nx * 0.42f, vy = dy * go * 0.90f - ny * 0.42f, w = 0.085f + 0.05f * b;
                all.moveTo(x - vy * w, y + vx * w);
                all.lineTo(x + vx * len, y + vy * len);
                all.lineTo(x + vy * w, y - vx * w);
                all.close();
            }
        }
        c.drawPath(all, ink(Theme.alpha(col, 0.62f)));
    }

    /** Occhio: un taglio di colore, piccolo, con la pupilla verticale. */
    private void eye(Canvas c, Sagoma.Part p, float open) {
        c.save();
        c.translate(p.px[0], p.py[0]);
        c.rotate((float) Math.toDegrees(Math.atan2(p.py[1] - p.py[0], p.px[1] - p.px[0])));
        if (open < 0.14f) {
            Path lid = new Path();
            lid.moveTo(-0.85f, -0.05f);
            lid.quadTo(0, 0.42f, 0.85f, -0.05f);
            c.drawPath(lid, pen(Theme.blend(INK, edge, 0.5f), 0.17f));
        } else {
            float h = 1.05f * Math.min(1f, open);
            Path a = new Path();
            a.moveTo(-0.98f, 0.05f);
            a.quadTo(0, -h, 0.98f, 0.05f);
            a.quadTo(0, h * 0.95f, -0.98f, 0.05f);
            a.close();
            c.drawPath(a, ink(iris));
            float q = 0.10f + 0.27f * night;
            r.set(-q, -h * 0.47f, q, h * 0.50f);
            c.drawOval(r, ink(INK));
        }
        c.restore();
    }

    // ---------- intorno al gatto ----------

    private void shadow(Canvas c, Sagoma g) {
        float a = 99, b = -99;
        Sagoma.Part p = g.parts.get(0);
        for (int i = 0; i < p.px.length; i++) if (p.py[i] > -2.5f && p.py[i] < 1.5f) {
            a = Math.min(a, p.px[i]);
            b = Math.max(b, p.px[i]);
        }
        r.set(a - 0.5f, -0.8f, b + 0.5f, 1.2f);
        c.drawOval(r, ink(0x40000000));
    }

    /** Ciotola di coccio: il fondo sta dietro al muso, il bordo davanti. */
    private void bowl(Canvas c, boolean front) {
        float x = -17.4f;
        if (!front) {
            r.set(x - 5.2f, -4.1f, x + 5.2f, -2.2f);
            c.drawOval(r, ink(0xFF6B3F38));
            r.set(x - 4.3f, -3.8f, x + 4.3f, -2.5f);
            c.drawOval(r, ink(0xFF8A6048));
            return;
        }
        Path b = new Path();
        b.moveTo(x - 5.2f, -3.1f);
        b.quadTo(x, -1.2f, x + 5.2f, -3.1f);
        b.quadTo(x + 4.6f, 0.3f, x + 3f, 1.1f);
        b.lineTo(x - 3f, 1.1f);
        b.quadTo(x - 4.6f, 0.3f, x - 5.2f, -3.1f);
        b.close();
        c.drawPath(b, ink(0xFFB0695A));
        Path hi = new Path();
        hi.moveTo(x - 5f, -3f);
        hi.quadTo(x, -1.1f, x + 5f, -3f);
        c.drawPath(hi, pen(0xFFCF8E7C, 0.35f));
    }

    private void yarn(Canvas c, float ball) {
        float x = -24.6f + ball, y = -2.4f, q = 2.8f;
        Path thread = new Path();
        thread.moveTo(x + 1f, 0.3f);
        thread.cubicTo(x + 5f, 1.6f, -16f, -0.2f, -8f, 1.1f);
        c.drawPath(thread, pen(0xFFB0695A, 0.30f));
        c.drawCircle(x, y, q, ink(0xFFB0695A));
        c.save();
        c.rotate(ball * 20f, x, y);
        for (int i = -1; i <= 1; i++) {
            Path w = new Path();
            w.moveTo(x - 2.3f, y + i * 1.2f - 0.8f);
            w.quadTo(x + 0.2f, y + i * 1.6f + 0.9f, x + 2.4f, y + i * 1.1f - 0.4f);
            c.drawPath(w, pen(i == 0 ? 0xFFCF8E7C : 0xFF8C4C44, 0.28f));
        }
        c.restore();
    }
}
