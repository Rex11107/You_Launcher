package it.rex.youlauncher;

import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;

import java.util.Random;

/**
 * Mare, Foglie, Nastri e Radura. Lo stesso codice disegna lo sfondo fisso e quello animato, quindi ogni versione
 * (il numero di variante decide colori e disposizione) esiste in tutti e due i modi.
 * Il vento è uno solo per scena: rami, ombre e fasci di luce si muovono insieme perché leggono la stessa funzione.
 */
final class NatureScene implements CanvasWallpaper.Scene {
    static final int SEA = 0, LEAVES = 1, RIBBONS = 2, CLEARING = 3, KINDS = 4;
    static final String[] NAMES = {"Mare", "Foglie", "Nastri", "Radura"};
    /** Numero dello stesso sfondo nella pagina "Fissi" (vedi WallpaperGen). */
    static final int[] STYLE = {13, 25, 12, 27};

    /** Una scena è un solo numero: il tipo e la variante. */
    static int code(int kind, int variant) {
        return kind + KINDS * variant;
    }

    /** Numeri vicini darebbero varianti quasi uguali: si mescolano. */
    static long seed(int variant) {
        long z = (variant + 1) * 0x9E3779B97F4A7C15L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        return z ^ (z >>> 27);
    }

    static int kindOf(int style) {
        for (int k = 0; k < KINDS; k++) if (STYLE[k] == style) return k;
        return -1;
    }

    private final int kind;
    private final long seed;
    /** Falso per lo sfondo fisso: tutto fermo nella posizione di partenza, con la luce originale. */
    private final boolean live;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), bmp = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF r = new RectF();
    private final Path path = new Path();
    private Paint grain;
    private int w, h;
    private float t, woke = -100f;

    NatureScene(int code) {
        this(code % KINDS, seed(code / KINDS), true);
    }

    private NatureScene(int kind, long seed, boolean live) {
        this.kind = kind;
        this.seed = seed;
        this.live = live;
    }

    /** Versione fissa. */
    static void still(int kind, Canvas c, int w, int h, long seed) {
        NatureScene s = new NatureScene(kind, seed, false);
        s.draw(c, w, h, 12f, 0f, 0f);
        s.release();
    }

    /** Colori dichiarati ad Android: principale, secondario, terzo. */
    static int[] colors(int code, float hour) {
        int kind = code % KINDS;
        if (kind == SEA) {
            int ph = CatScene.phase(hour);
            return ph == 0 ? new int[]{0xFF4F74B0, 0xFF3F5E7C, 0xFFC9BFA0} : ph == 2 ? new int[]{0xFF3A6A9C, 0xFFCB6149, 0xFF9DBFC2} : new int[]{0xFFCB6149, 0xFF3B4A74, 0xFFC9A296};
        }
        if (kind == CLEARING) return new int[]{0xFF4F8F5E, 0xFF3F7F7C, 0xFFE8C95A};
        int[] q = palette(code);
        return kind == LEAVES ? new int[]{q[1], q[3], q[2]} : new int[]{q[2], q[1], q[3]};
    }

    /** Sfondo chiaro: Android scrive l'orologio in scuro. */
    static boolean bright(int code, float hour) {
        int kind = code % KINDS;
        if (kind == SEA) return CatScene.phase(hour) == 2;
        return kind == LEAVES && (palette(code)[0] & 0xFF) > 0x80;
    }

    /** Quale tavolozza tocca a questa variante: la prima scelta del caso. */
    static int[] palette(int code) {
        int[][] all = code % KINDS == LEAVES ? LEAF : RIB;
        return all[new Random(seed(code / KINDS)).nextInt(all.length)];
    }

    // ---------- fotogramma ----------

    @Override
    public void draw(Canvas c, int cw, int ch, float hour, float time, float shift) {
        if (cw != w || ch != h) {
            release();
            w = cw;
            h = ch;
            Random q = new Random(seed);
            if (kind == SEA) seaSetup(q);
            else if (kind == LEAVES) leavesSetup(q);
            else if (kind == RIBBONS) ribbonSetup(q);
            else clearingSetup(q);
            grain = WallpaperArt.grainPaint(kind == SEA ? 0.06f : kind == RIBBONS ? 0.04f : 0.05f);
        }
        t = time;
        if (kind == SEA) sea(c, hour, shift);
        else if (kind == LEAVES) leaves(c);
        else if (kind == RIBBONS) ribbon(c);
        else clearing(c, shift);
        c.drawRect(0, 0, w, h, grain);
    }

    /** Appena torna visibile arriva una folata, che poi si calma. */
    @Override
    public void wake(float time) {
        woke = time;
    }

    @Override
    public void poke(float time) {
        woke = time;
    }

    @Override
    public int fps() {
        return t - woke < 3f ? 30 : kind == LEAVES || kind == RIBBONS ? 24 : 20;
    }

    @Override
    public void release() {
        for (Bitmap b : new Bitmap[]{back, canopy[0], canopy[1], canopy[2], ground, front, dapple, pool}) if (b != null) b.recycle();
        if (shafts != null) for (Shaft s : shafts) s.img.recycle();
        back = ground = front = dapple = pool = null;
        canopy[0] = canopy[1] = canopy[2] = null;
        shafts = null;
        w = h = 0;
    }

    // ---------- vento ----------

    /**
     * Vento tra circa -1 e 1 nel punto x (0-1). Onde lente con periodi diversi che corrono da sinistra a destra,
     * dentro un respiro ancora più lento: a tratti quasi si ferma, a tratti rinforza.
     */
    private float wind(float x, float late) {
        if (!live) return 0f;
        float s = t - late;
        float breath = 0.42f + 0.34f * sin(s * 0.23f - x * 0.8f) + 0.24f * sin(s * 0.097f + 1.7f);
        float g = (s - woke) / 3f;
        if (g > 0 && g < 1) breath += 0.75f * (1 - g) * (1 - g) * Math.min(1, g * 8);
        return (0.28f + 0.52f * sin(s * 0.95f - x * 2.2f) + 0.26f * sin(s * 1.63f - x * 3.7f + 0.9f) + 0.13f * sin(s * 2.9f - x * 6f + 2.2f)) * Math.max(0.12f, breath);
    }

    private static float sin(float a) {
        return (float) Math.sin(a);
    }

    private static float cos(float deg) {
        return (float) Math.cos(Math.toRadians(deg));
    }

    private static float sinD(float deg) {
        return (float) Math.sin(Math.toRadians(deg));
    }

    private static float rnd(Random q, float a, float b) {
        return a + q.nextFloat() * (b - a);
    }

    private static float ramp(float a, float b, float x) {
        float k = Math.max(0f, Math.min(1f, (x - a) / (b - a)));
        return k * k * (3 - 2 * k);
    }

    private Paint fill(int col) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(col);
        return p;
    }

    private Paint pen(int col, float width) {
        fill(col);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(width);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        return p;
    }

    // =====================================================================
    // Foglie: tre rami, la luna piena o il sole dietro
    // =====================================================================

    private static final int[][] LEAF = {{0xFFF3EDE0, 0xFF6F8F72, 0xFF3F5E4B, 0xFFC98B6B}, {0xFF14231F, 0xFF4E8A72, 0xFF8FC1A0, 0xFFE0B07A}, {0xFFF6E4DC, 0xFFC27A6B, 0xFF7E4A4E, 0xFF8FA58C}};
    private static final float[][] BRANCH = {{1.04f, 1.02f, -118f, 0.62f}, {-0.04f, 1.0f, -66f, 0.50f}, {0.52f, 1.05f, -92f, 0.42f}};
    private int[] tones;
    private float discX;
    private final float[] bends = new float[3];

    private void leavesSetup(Random q) {
        tones = LEAF[q.nextInt(LEAF.length)];
        discX = rnd(q, 0.35f, 0.65f);
        for (int i = 0; i < 3; i++) bends[i] = rnd(q, 16f, 34f) * (BRANCH[i][2] < -90 ? 1 : -1);
    }

    private void leaves(Canvas c) {
        float m = Math.min(w, h);
        c.drawColor(tones[0]);
        c.drawCircle(w * discX, h * 0.58f, m * 0.34f, fill(Theme.alpha(tones[3], 0.35f)));
        for (int i = 0; i < 3; i++) {
            float[] b = BRANCH[i];
            branch(c, w * b[0], h * b[1], b[2], bends[i], h * b[3], m, i == 0 ? tones[2] : i == 1 ? tones[1] : Theme.blend(tones[1], tones[3], 0.55f), i);
        }
    }

    /** Il ramo si piega sempre di più verso la punta; ogni foglia segue con un attimo di ritardo e trema un poco. */
    private void branch(Canvas c, float x, float y, float deg, float bend, float len, float m, int col, int id) {
        int n = 11, dark = Theme.blend(col, 0xFF000000, 0.12f);
        float px = x, py = y, at = 0.15f + 0.3f * id;
        float[] pts = new float[n * 4], ang = new float[n + 1];
        for (int i = 1; i <= n; i++) {
            float k = i / (float) n, a = deg + bend * k + 17f * wind(at, k * 0.55f + id * 0.4f) * k * k;
            pts[i * 4 - 2] = px += cos(a) * len / n;
            pts[i * 4 - 1] = py += sinD(a) * len / n;
            ang[i] = a;
        }
        // gambo come sagoma piena, appena più sottile verso la punta: il bordo resta liscio su ogni telefono
        path.rewind();
        for (int side = -1; side <= 1; side += 2) for (int q = 0; q <= n; q++) {
            int i = side < 0 ? q : n - q;
            float wide = side * m * (0.0046f - 0.0018f * i / n), a = i == 0 ? ang[1] : i < n ? (ang[i] + ang[i + 1]) / 2 : ang[n];
            float sx = (i == 0 ? x : pts[i * 4 - 2]) - sinD(a) * wide, sy = (i == 0 ? y : pts[i * 4 - 1]) + cos(a) * wide;
            if (side < 0 && q == 0) path.moveTo(sx, sy);
            else path.lineTo(sx, sy);
        }
        path.close();
        c.drawPath(path, fill(col));
        for (int i = 2; i <= n; i++) {
            float k = i / (float) n, size = m * 0.30f * (1.05f - 0.65f * k), g = wind(at, 0.35f + k * 0.55f + id * 0.4f);
            float shake = live ? (1.2f + 3.2f * Math.abs(g)) * sin(t * 2.1f + i * 1.9f + id) : 0f;
            leaf(c, pts[i * 4 - 2], pts[i * 4 - 1], ang[i] - 48 + 7f * g + shake, size, col);
            leaf(c, pts[i * 4 - 2], pts[i * 4 - 1], ang[i] + 48 + 7f * g - shake * 0.8f, size, dark);
        }
        leaf(c, px, py, ang[n] + 6f * wind(at, 1.1f + id * 0.4f), m * 0.13f, col);
    }

    private static final Path LEAF_SHAPE = new Path();

    static {
        LEAF_SHAPE.moveTo(0, 0);
        LEAF_SHAPE.cubicTo(0.25f, -0.24f, 0.70f, -0.20f, 1, 0);
        LEAF_SHAPE.cubicTo(0.70f, 0.20f, 0.25f, 0.24f, 0, 0);
        LEAF_SHAPE.close();
    }

    private void leaf(Canvas c, float x, float y, float deg, float len, int col) {
        c.save();
        c.translate(x, y);
        c.rotate(deg);
        c.scale(len, len);
        c.drawPath(LEAF_SHAPE, fill(Theme.alpha(col, 0.94f)));
        fill(Theme.alpha(0xFFFFFFFF, 0.22f));
        p.setStrokeWidth(Math.max(1f / len, 0.012f));
        c.drawLine(0, 0, 0.88f, 0, p);
        c.restore();
    }

    // =====================================================================
    // Nastri: un fiume di stoffa, una macchia di colore e un ramo
    // =====================================================================

    private static final int[][] RIB = {{0xFF20384C, 0xFF46708A, 0xFFE0705A, 0xFFEDE3CF}, {0xFFEFE6D6, 0xFFA9C2BC, 0xFFDD8A5E, 0xFF2F4A57}, {0xFF33304F, 0xFF6C6796, 0xFFE8A46C, 0xFFF0DFD3}, {0xFF1F3D3A, 0xFF4E7F73, 0xFFE3B455, 0xFFEFE9D2}};

    /** Foglia incisa: a quale nodo è attaccata, con che angolo rispetto al ramo, e la sua sagoma. */
    private static final class Petal {
        int node;
        float deg;
        Path shape;
    }

    private boolean mirror;
    private float[] river, cloth;
    private float twigLen;
    private final float[] twigTurn = new float[9];
    private final java.util.List<Petal> petals = new java.util.ArrayList<>();

    private void ribbonSetup(Random q) {
        tones = RIB[q.nextInt(RIB.length)];
        mirror = q.nextBoolean();
        float a = rnd(q, -0.05f, 0.05f);
        // le due rive non sono parallele: il fiume si apre verso chi guarda
        river = new float[]{0.80f, 0.02f, 0.83f, 0.10f, 0.70f + a, 0.22f, 0.60f, 0.34f, 0.72f - a, 0.45f, 0.90f - a, 0.56f, 0.80f, 0.70f,
                0.76f, 0.82f, 0.98f, 1.06f, 0.34f, 1.06f, 0.40f, 0.92f, 0.36f + a, 0.80f, 0.54f, 0.68f, 0.62f - a, 0.56f,
                0.52f, 0.45f, 0.45f + a, 0.34f, 0.60f, 0.20f, 0.78f, 0.10f};
        cloth = new float[]{-0.1f, -0.06f, 0.98f, -0.06f, 0.88f, 0.045f, 0.68f, 0.10f, 0.60f + a, 0.20f, 0.44f, 0.275f, 0.24f, 0.30f,
                0.15f, 0.38f + a, 0.0f, 0.41f, -0.14f, 0.36f};
        petals.clear();
        twigLen = h * 0.36f;
        int n = twigTurn.length;
        for (int i = 0; i < n; i++) {
            float k = i / (float) n;
            twigTurn[i] = 26 * k + rnd(q, -5, 5);
            if (i == 0) continue;
            float side = i % 2 == 0 ? 1 : -1, l = twigLen * rnd(q, 0.15f, 0.25f) * (1.1f - 0.4f * k);
            petal(i, twigTurn[i] + side * rnd(q, 34, 62), l, l * rnd(q, 0.13f, 0.21f), q);
            if (q.nextInt(3) == 0) petal(i, twigTurn[i] - side * rnd(q, 30, 50), l * 0.55f, l * 0.10f, q);
        }
        petal(n - 1, 30, twigLen * 0.17f, twigLen * 0.026f, q);
    }

    private void petal(int node, float deg, float len, float wide, Random q) {
        Petal l = new Petal();
        l.node = node;
        l.deg = deg - twigTurn[node];
        l.shape = new Path();
        int n = 12;
        float bend = rnd(q, -0.16f, 0.16f) * len;
        for (int s = 0; s < 2; s++) for (int i = 0; i <= n; i++) {
            float k = s == 0 ? i / (float) n : 1 - i / (float) n;
            float th = 0.12f + (k < 0.18f ? 0 : (float) Math.sin(Math.PI * Math.pow((k - 0.18) / 0.82, 0.8)));
            float py = bend * k * k + (s == 0 ? -1 : 1) * wide * th * rnd(q, 0.88f, 1.1f);
            if (s + i == 0) l.shape.moveTo(0, py);
            else l.shape.lineTo(len * k, py);
        }
        l.shape.close();
        petals.add(l);
    }

    private void ribbon(Canvas c) {
        c.drawColor(tones[0]);
        c.save();
        if (mirror) c.scale(-1, 1, w / 2f, 0);
        c.drawPath(waving(river, 0.042f, 5.2f, 0.8f), fill(tones[1]));
        c.drawPath(waving(cloth, 0.030f, 4.1f, 0.6f), fill(tones[2]));
        twig(c);
        c.restore();
    }

    /** Stoffa al vento: un'onda che scende lungo il nastro, più ampia dove il bordo è libero. */
    private Path waving(float[] q, float amp, float wave, float speed) {
        float[] o = new float[q.length];
        for (int i = 0; i < q.length; i += 2) {
            float x = q[i], y = q[i + 1], dx = 0, dy = 0;
            if (live && x > -0.05f && y > -0.02f) {
                float g = wind(0.5f, y * 1.6f), hold = Math.min(1, y / 0.12f + 0.15f) * (y > 1 ? 0.5f : 1);
                dx = amp * hold * (0.75f * sin(y * wave * 2 - t * speed) + 0.45f * sin(y * wave * 3.3f - t * speed * 1.45f + x * 2f) + 0.9f * g);
                dy = amp * 0.22f * hold * sin(x * wave * 2 - t * speed * 0.9f + 1f);
            }
            o[i] = w * (x + dx);
            o[i + 1] = h * (y + dy);
        }
        return CatArt.blob(o);
    }

    private void twig(Canvas c) {
        int n = twigTurn.length;
        float x = w * 1.02f, y = h * 0.70f, s = twigLen / n;
        float[] nx = new float[n], ny = new float[n], a = new float[n];
        for (int i = 0; i < n; i++) {
            float k = i / (float) n;
            a[i] = -122 + twigTurn[i] + 19f * wind(0.8f, k * 0.6f) * (0.15f + k);
            nx[i] = x + s * cos(a[i]);
            ny[i] = y + s * sinD(a[i]);
            c.drawLine(x, y, nx[i], ny[i], pen(tones[3], twigLen * (0.019f - 0.012f * k)));
            x = nx[i];
            y = ny[i];
        }
        for (int i = 0; i < petals.size(); i++) {
            Petal l = petals.get(i);
            float g = wind(0.8f, 0.3f + l.node / (float) n * 0.6f), shake = live ? (1.5f + 4f * Math.abs(g)) * sin(t * 2.3f + i * 2.1f) : 0;
            c.save();
            c.translate(nx[l.node], ny[l.node]);
            c.rotate(a[l.node] + l.deg + 9f * g + shake);
            c.drawPath(l.shape, fill(tones[3]));
            c.restore();
        }
    }

    // =====================================================================
    // Mare: xilografia, con l'ora vera
    // =====================================================================

    /** Una fila di onde: fase, asimmetria e altezza di ogni cresta. */
    private static final class Swell {
        float ph, skew;
        final float[] tall = new float[12];
    }

    private static final int PTS = 180;
    private final Swell[] swells = new Swell[6];
    private final float[] ys = new float[PTS + 1], hash = new float[256];
    private float fixedX, fixedY;

    // luce del momento: notte, crepuscolo, sole basso, giorno, mezzogiorno
    private static final float[] EL = {-0.32f, -0.10f, 0.07f, 0.34f, 0.92f};
    private static final int[][] DAWN = {{0xFF131C34, 0xFF1B2A47, 0xFF294059, 0xFF3A566B}, {0xFF3F4A74, 0xFF7A6F92, 0xFFDFA9A0, 0xFFB39AA0}, {0xFFAFA6B8, 0xFFE4C0AF, 0xFFF6DFC0, 0xFFCDBFB8}, {0xFFD9C49C, 0xFFEBDCBF, 0xFFEBDCBF, 0xFFB9B6A6}, {0xFFB7C9C6, 0xFFE4DEC6, 0xFFF1E7CD, 0xFFC0CBC2}};
    private static final int[][] DUSK = {DAWN[0], {0xFF433F68, 0xFF845D75, 0xFFDA8B72, 0xFFB57A76}, {0xFFC98A74, 0xFFE8AE82, 0xFFF4CE99, 0xFFD8A68A}, DAWN[3], DAWN[4]};
    /** Fondo, chiaro, schiuma, inchiostro. */
    private static final int[][] WATER_AM = {{0xFF13233F, 0xFF3B5975, 0xFFC3D0DA, 0xFF0A1226}, {0xFF2E3C68, 0xFF8A7F9A, 0xFFE9D2CC, 0xFF1A1D3A}, {0xFF3F5A82, 0xFFBDB2BC, 0xFFF9EBDD, 0xFF262E4C}, {0xFF28507A, 0xFF9DBFC2, 0xFFF6EDD9, 0xFF1D3049}, {0xFF2D6088, 0xFFABCDC8, 0xFFFBF5E6, 0xFF1F3A55}};
    private static final int[][] WATER_PM = {WATER_AM[0], {0xFF2C3560, 0xFF8B6F86, 0xFFEBC8B8, 0xFF1A1C38}, {0xFF3B4A74, 0xFFCBA08F, 0xFFFCE4C6, 0xFF2A2846}, WATER_AM[3], WATER_AM[4]};
    private static final int[] SUN = {0xFFB9483C, 0xFFC4503E, 0xFFCF543D, 0xFFCB6149, 0xFFD98A55};

    private static int mix(int[][] t, float el, int col) {
        if (el <= EL[0]) return t[0][col];
        for (int i = 1; i < EL.length; i++) if (el <= EL[i]) return Theme.blend(t[i - 1][col], t[i][col], (el - EL[i - 1]) / (EL[i] - EL[i - 1]));
        return t[EL.length - 1][col];
    }

    private void seaSetup(Random q) {
        fixedX = rnd(q, 0.55f, 0.72f);
        fixedY = rnd(q, 0.20f, 0.34f);
        for (int i = 0; i < 6; i++) {
            Swell s = swells[i] = new Swell();
            s.ph = q.nextFloat() * 12;
            s.skew = q.nextInt(2) == 0 ? 0.30f : 0.34f;
            for (int k = 0; k < 12; k++) s.tall[k] = rnd(q, 0.5f, 1.25f);
        }
        for (int i = 0; i < hash.length; i++) hash[i] = q.nextFloat();
    }

    private float hash(int i) {
        return hash[i & 255];
    }

    private void sea(Canvas c, float hour, float shift) {
        float[] day = CatScene.sun();
        float el = live ? CatScene.elevation(hour, day) : 0.34f, hz = h * 0.47f;
        boolean pm = hour > (day[0] + day[1]) / 2f || hour < day[0] - 4f;
        int[][] sky = pm ? DUSK : DAWN, water = pm ? WATER_PM : WATER_AM;
        fill(0xFFFFFFFF);
        p.setShader(new LinearGradient(0, 0, 0, hz, new int[]{mix(sky, el, 0), mix(sky, el, 1), mix(sky, el, 2), mix(sky, el, 3)}, null, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, hz + h * 0.06f, p);
        float night = 1f - ramp(-0.28f, -0.04f, el);
        if (live && night > 0.02f) for (int i = 0; i < 46; i++) {
            float y = hz * 0.92f * hash(i * 3 + 1), z = hash(i * 3 + 2), tw = 0.75f + 0.25f * sin(t * (0.5f + z) + i);
            c.drawCircle(w * hash(i * 3), y, w * (0.0014f + 0.0026f * z * z), fill(Theme.alpha(0xFFF1E6CC, night * tw * (0.3f + 0.6f * z) * (1 - 0.7f * y / hz))));
        }
        // sole e luna attraversano lo stesso cielo, da sinistra a destra
        float lightX = w * fixedX, glow = 0.35f, rad = w * 0.155f;
        int lightC = 0xFFCB6149;
        if (!live) c.drawCircle(lightX, hz - w * fixedY, rad, fill(lightC));
        else {
            float g = nightPart(hour, day), f = (hour - day[0]) / (day[1] - day[0]);
            if (el > -0.24f) {
                float k = hour >= day[0] && hour <= day[1] ? f : pm ? 1.03f : -0.03f;
                rad = w * (0.165f - 0.035f * Math.max(0, el));
                lightX = w * (0.17f + 0.66f * k);
                float y = hz - (el > 0 ? h * 0.245f * el : rad * 5.5f * el);
                lightC = el <= EL[0] ? SUN[0] : 0;
                for (int i = 1; i < EL.length && lightC == 0; i++) if (el <= EL[i]) lightC = Theme.blend(SUN[i - 1], SUN[i], (el - EL[i - 1]) / (EL[i] - EL[i - 1]));
                if (lightC == 0) lightC = SUN[SUN.length - 1];
                float low = 1 - ramp(0.05f, 0.55f, el), a = ramp(-0.24f, -0.08f, el);
                c.drawCircle(lightX, y, rad * 2.5f, fill(Theme.alpha(Theme.blend(0xFFFFF0CF, 0xFFF6A777, low), a * (0.16f + 0.10f * low))));
                c.drawCircle(lightX, y, rad * 1.65f, fill(Theme.alpha(Theme.blend(0xFFFFF0CF, 0xFFF6A777, low), a * (0.18f + 0.12f * low))));
                c.drawCircle(lightX, y, rad, fill(lightC));
                glow = a * (0.30f + 0.55f * low);
                lightC = Theme.blend(lightC, 0xFFFFD9A6, 0.55f);
            }
            if (el < -0.12f) {
                float a = ramp(0.12f, 0.24f, -el);
                rad = w * 0.095f;
                float x = w * (0.17f + 0.66f * g), y = hz + rad * 1.1f - (h * 0.24f + rad * 1.1f) * (float) Math.sin(Math.PI * g);
                c.drawCircle(x, y, rad * 2.6f, fill(Theme.alpha(0xFFDCE4EE, 0.06f * a)));
                c.drawCircle(x, y, rad * 1.7f, fill(Theme.alpha(0xFFDCE4EE, 0.07f * a)));
                c.drawCircle(x, y, rad, fill(Theme.alpha(0xFFDCE4EE, 0.12f * a)));
                c.drawPath(CatScene.moon(x, y, rad), fill(Theme.alpha(0xFFF3EAD3, a)));
                if (a > 0.5f) {
                    lightX = x;
                    lightC = 0xFFF3EAD3;
                    glow = 0.62f * a;
                }
            }
            clouds(c, mix(sky, el, 1), hz, night);
        }
        int deep = mix(water, el, 0), pale = mix(water, el, 1), foam = mix(water, el, 2), ink = mix(water, el, 3), haze = mix(sky, el, 3);
        for (int i = 0; i < 6; i++) swell(c, i, hz, deep, pale, foam, ink, haze, lightX, lightC, glow, shift);
    }

    private static float nightPart(float hour, float[] s) {
        float q = hour < s[0] ? hour + 24f : hour;
        return Math.max(0f, Math.min(1f, (q - s[1]) / (24f - s[1] + s[0])));
    }

    /** Nuvole da stampa: strisce lunghe e tonde, appena più chiare del cielo. */
    private void clouds(Canvas c, int sky, float hz, float night) {
        fill(Theme.alpha(Theme.blend(sky, 0xFFFFF6E4, 0.45f), 0.42f - 0.30f * night));
        for (int i = 0; i < 4; i++) {
            float z = w * (0.75f + 0.5f * hash(i + 60)), x = (hash(i + 70) * 1.9f * w + t * w * (0.0022f + 0.0012f * i)) % (1.9f * w) - 0.45f * w, y = hz * (0.42f + 0.125f * i + 0.05f * hash(i + 80)), th = h * 0.0085f;
            r.set(x - z * 0.24f, y, x + z * 0.20f, y + th);
            c.drawRoundRect(r, th / 2, th / 2, p);
            r.set(x - z * 0.10f, y + th * 0.98f, x + z * 0.31f, y + th * 1.98f);
            c.drawRoundRect(r, th / 2, th / 2, p);
        }
    }

    private float crest(Swell s, int n) {
        float q = s.tall[Math.floorMod(n, 12)];
        return live ? q * (0.92f + 0.20f * sin(t * 0.33f + n * 2.4f)) : q;
    }

    private void swell(Canvas c, int i, float hz, int deep, int pale, int foam, int ink, int haze, float lightX, int lightC, float glow, float shift) {
        Swell s = swells[i];
        float k = i / 5f, amp = h * (0.010f + 0.062f * k * k), len = w * (0.24f + 0.62f * k), base = hz + (h - hz) * (0.02f + 0.80f * (float) Math.pow(k, 1.25));
        float run = live ? t * w * (0.007f + 0.026f * k) : 0, x0 = -w * 0.05f, dx = w * 1.1f / PTS;
        if (live) base += amp * 0.16f * sin(t * 0.55f - i * 0.9f);
        run += shift * w * 0.02f * k;
        float u0 = s.ph - run / len, du = dx / len;
        for (int x = 0; x <= PTS; x++) {
            float u = u0 + du * x, f = u - (float) Math.floor(u);
            // salita lunga, cresta stretta, discesa ripida: non una sinusoide. Il lato ripido guarda dove l'onda va
            float v = f < 1 - s.skew ? (float) Math.pow(f / (1 - s.skew), 2.4) : (float) Math.pow((1 - f) / s.skew, 1.7);
            ys[x] = base - amp * v * crest(s, (int) Math.floor(u)) + amp * 0.10f * sin(u * 9 + (live ? t * 0.5f : 0));
        }
        for (int q = 0; q < 2; q++) for (int x = 1; x < PTS; x++) ys[x] = (ys[x - 1] + 2 * ys[x] + ys[x + 1]) / 4f;   // il taglio della sgorbia arrotonda
        float air = live ? 0.30f * (1 - k) * (1 - k) : 0;
        int d = Theme.blend(deep, haze, air), l = Theme.blend(pale, haze, air);
        c.drawPath(band(0, base, 0), fill(i % 2 == 0 ? l : d));
        for (int q = 1; q <= 4; q++) {
            float o = amp * (0.10f + 0.42f * q) + h * 0.006f * q;
            c.drawPath(band(o, base, 0.20f * q), fill(q % 2 == 1 ? Theme.blend(d, ink, 0.15f * k) : i % 2 == 0 ? l : Theme.blend(d, l, 0.45f)));
        }
        if (live) glints(c, i, k, amp, x0, dx, lightX, lightC, glow);
        // schiuma sulla cresta e spruzzi: appartengono all'onda e viaggiano con lei
        float edge = w * (0.0035f + 0.012f * k);
        int from = (int) Math.floor(u0), to = (int) Math.floor(u0 + du * PTS);
        fill(foam);
        for (int n = from; n <= to; n++) {
            float cx = (n + 1 - s.skew - u0) * len + x0, tall = crest(s, n);
            for (int g = 0; g < 40; g++) {
                float x = cx + (g / 39f - 0.62f) * len * 0.42f, y = height(x, x0, dx), up = (base - y) / amp;
                if (up < 0.42f || x < x0) continue;
                float q = edge * up;
                c.drawCircle(x, y + q * 0.55f, q * (0.7f + 0.45f * hash(n * 41 + g)), p);
            }
            if (tall < 0.72f) continue;
            for (int g = 0; g < 11; g++) {
                float z = hash(n * 13 + g * 7), life = live ? t * (0.22f + 0.12f * z) + hash(n * 5 + g) : 0.2f + 0.6f * hash(n * 5 + g);
                life -= (float) Math.floor(life);
                float q = edge * tall, x = cx + q * ((z - 0.55f) * 9f + (live ? 5f * life : 2f)), y = height(cx, x0, dx) - q * (1.2f + (2.5f + 6f * z) * 4 * life * (1 - life) * 0.8f);
                fill(Theme.alpha(foam, Math.min(1, 5 * life * (1 - life))));
                c.drawCircle(x, y, q * (0.12f + 0.24f * hash(n + g * 3)), p);
            }
            fill(foam);
        }
        path.rewind();
        for (int x = 0; x <= PTS; x++) {
            float up = Math.max(0, (base - ys[x]) / amp - 0.42f), y = ys[x] - w * 0.010f * k * up;
            if (x == 0) path.moveTo(x0, y);
            else path.lineTo(x0 + dx * x, y);
        }
        c.drawPath(path, pen(ink, w * (0.0018f + 0.0032f * k)));
    }

    private float height(float x, float x0, float dx) {
        float q = Math.max(0, Math.min(PTS - 0.001f, (x - x0) / dx));
        int i = (int) q;
        return ys[i] + (ys[i + 1] - ys[i]) * (q - i);
    }

    /** Onda spostata in basso di off e spianata di flat (0-1): le righe interne si distendono con la profondità. */
    private Path band(float off, float base, float flat) {
        path.rewind();
        path.moveTo(-w * 0.05f, h * 1.02f);
        for (int x = 0; x <= PTS; x++) path.lineTo(-w * 0.05f + x / (float) PTS * w * 1.1f, ys[x] + (base - ys[x]) * flat + off);
        path.lineTo(w * 1.05f, h * 1.02f);
        path.close();
        return path;
    }

    /** Il riflesso del sole o della luna: tratti orizzontali che si accendono e si spengono sotto la luce. */
    private void glints(Canvas c, int i, float k, float amp, float x0, float dx, float lightX, int col, float glow) {
        for (int g = 0; g < 9; g++) {
            float z = hash(i * 17 + g * 5 + 9), beat = 0.5f + 0.5f * sin(t * (0.7f + 0.8f * z) + g * 2.3f + i), half = w * (0.012f + 0.045f * z) * (0.5f + 0.8f * k) * (0.45f + 0.55f * beat);
            float x = lightX + w * (hash(i * 17 + g * 5 + 10) - 0.5f) * (0.20f + 0.34f * k) + w * 0.006f * sin(t * 0.8f + g), th = h * (0.0011f + 0.0026f * k);
            float y = height(x, x0, dx) + amp * (0.35f + 0.20f * g) + h * 0.004f;
            fill(Theme.alpha(col, glow * beat * (1 - 0.45f * k)));
            r.set(x - half, y - th, x + half, y + th);
            c.drawRoundRect(r, th, th, p);
        }
    }

    // =====================================================================
    // Radura: bosco, ombre e fasci di luce
    // =====================================================================

    private static final float PAD = 0.07f;
    /** Fascia di ogni strato di chiome (dall'alto al basso, in altezze di schermo). */
    private static final float[][] CROWN = {{0.02f, 0.34f}, {0.18f, 0.50f}, {0.33f, 0.66f}};
    private static final float SOIL = 0.60f, FRONT = 0.73f;
    private final Bitmap[] canopy = new Bitmap[3];
    private Bitmap back, ground, front, dapple, pool;
    private Shaft[] shafts;
    private final float[] trunks = new float[18];
    private float openX;
    private float[] thick;
    private int thickW, thickH;
    private final float[] mesh = new float[2 * 27 * 13];

    /** Un fascio di luce, o una lama più sottile dentro un fascio. */
    private static final class Shaft {
        Bitmap img;
        float x, x1, wide, power, mean, dev, now = -1;
    }

    private Bitmap strip(float from, float to, float pad) {
        return Bitmap.createBitmap(Math.max(1, Math.round(w * (1 + 2 * pad))), Math.max(1, Math.round(h * (to - from))), Bitmap.Config.ARGB_8888);
    }

    private Canvas on(Bitmap b, float from, float pad) {
        Canvas c = new Canvas(b);
        c.translate(Math.round(w * pad), -h * from);
        return c;
    }

    private void clearingSetup(Random q) {
        float lx = -0.35f, ly = -0.9f, cx = w * rnd(q, 0.42f, 0.62f);
        openX = cx;
        back = strip(0, 1, 0);
        fill(0xFFFFFFFF);
        p.setShader(new LinearGradient(0, 0, 0, h * 0.7f, new int[]{0xFF0F1F2B, 0xFF17333D, 0xFF24504F}, null, Shader.TileMode.CLAMP));
        new Canvas(back).drawRect(0, 0, w, h, p);
        int[][] tone = {{0xFF17333E, 0xFF22505A, 0xFF3F7F7C}, {0xFF132C35, 0xFF245048, 0xFF6FA05A}, {0xFF10252C, 0xFF1F4638, 0xFF85B255}};
        for (int l = 0; l < 3; l++) {
            canopy[l] = strip(CROWN[l][0], CROWN[l][1], PAD);
            Canvas c = on(canopy[l], CROWN[l][0], PAD);
            for (int i = 0; i < 9; i++) {
                float x = w * (i / 8f + rnd(q, -0.07f, 0.07f)), gap = 1 - Math.min(1, Math.abs(x - cx) / (w * 0.42f));   // al centro la luce entra
                float y = h * (0.16f + 0.155f * l + rnd(q, -0.03f, 0.03f)) + h * 0.05f * gap;
                WallpaperPaint.foliage(c, x, y, w * rnd(q, 0.13f, 0.21f), h * rnd(q, 0.055f, 0.085f), tone[l][0], Theme.blend(tone[l][0], tone[l][1], 0.35f + 0.65f * gap), Theme.blend(tone[l][1], tone[l][2], gap), lx, ly, w * 0.013f, q);
            }
        }
        for (int i = 0; i < 6; i++) {
            trunks[i * 3] = w * (0.05f + 0.18f * i + rnd(q, -0.03f, 0.03f));
            trunks[i * 3 + 1] = trunks[i * 3] + w * rnd(q, -0.02f, 0.02f);
            trunks[i * 3 + 2] = w * rnd(q, 0.012f, 0.026f);
        }
        // prato: la macchia chiara è una sola
        ground = strip(SOIL, 1, 0);
        Canvas c = on(ground, SOIL, 0);
        Path soil = WallpaperPaint.land(new float[]{h * 0.655f, h * 0.632f, h * 0.640f, h * 0.622f, h * 0.645f}, w, h);
        fill(0xFFFFFFFF);
        p.setShader(new LinearGradient(0, h * 0.62f, 0, h, new int[]{0xFF2C5F4C, 0xFF2F6A4C, 0xFF16363A}, null, Shader.TileMode.CLAMP));
        c.drawPath(soil, p);
        c.save();
        c.clipPath(soil);
        for (int i = 0; i < 5200; i++) {
            float x = w * rnd(q, -0.02f, 1.02f), y = h * (0.625f + 0.30f * (float) Math.pow(q.nextFloat(), 0.8)), k = (y / h - 0.625f) / 0.30f;
            float d = (float) Math.hypot((x - cx) / (w * (0.40f + 0.14f * k)), (y - h * 0.715f) / (h * 0.075f)), sun = Math.max(0, 1 - d * d * 0.75f) * rnd(q, 0.75f, 1.1f);
            int col = Theme.blend(Theme.blend(0xFF23564A, 0xFF1A4140, k), sun > 0.55f ? 0xFFC9D867 : 0xFF7FAE4E, Math.min(1, sun));
            float len = w * (0.010f + 0.030f * k) * rnd(q, 0.6f, 1.3f);
            c.drawLine(x, y, x + len * rnd(q, -0.5f, 0.6f), y - len, pen(Theme.alpha(col, 0.8f), w * (0.0028f + 0.0042f * k)));
        }
        c.restore();
        int[] bloom = {0xFFF6EBCB, 0xFFF0A35E, 0xFFE8D25A, 0xFFD98BB0};
        for (int g = 0; g < 16; g++) {
            float gx = cx + w * rnd(q, -0.42f, 0.42f), gy = h * rnd(q, 0.665f, 0.80f), z = w * (0.0035f + 0.03f * (gy / h - 0.65f));
            for (int i = 0; i < 9; i++) WallpaperPaint.dab(c, gx + w * rnd(q, -0.07f, 0.07f), gy + h * rnd(q, -0.008f, 0.008f), z * rnd(q, 0.7f, 1.4f), 0, fill(bloom[g % 4]));
        }
        // fasci di luce, tutti dallo stesso punto in alto a sinistra
        java.util.List<Shaft> all = new java.util.ArrayList<>();
        for (int i = 0; i < 5; i++) {
            float x0 = w * (0.10f + 0.135f * i) + (cx - w * 0.52f), x1 = x0 + w * rnd(q, 0.12f, 0.17f), th = w * rnd(q, 0.02f, 0.055f);
            all.add(shaft(x0, x1, th, 1f));
            if (live) for (int s = 0; s < 3; s++) {              // lame sottili: si accendono dove i rami si aprono
                float o = (s - 1) * th * 0.9f + w * 0.012f;
                all.add(shaft(x0 + o, x1 + o * 2.6f, w * 0.009f * (1 + (s + i) % 2), 0.75f));
            }
        }
        front = strip(FRONT, 1, PAD);
        c = on(front, FRONT, PAD);
        WallpaperPaint.meadow(c, w, h, q, h * 0.86f, 0xFF0E272C, 0xFF1D4A40, 0xFF7FAE58, new int[]{0xFF9C74B8, 0xFFE8C95A, 0xFFF0EBD8});
        shafts = all.toArray(new Shaft[0]);
        if (live) {
            shade(new Random(seed ^ 77));
            measure();
        }
    }

    private Shaft shaft(float x0, float x1, float th, float power) {
        float left = Math.min(x0, x1) - w * 0.05f, right = Math.max(x0 + th, x1 + th * 2.6f) + w * 0.05f, k = 0.4f;
        Shaft s = new Shaft();
        s.x = left;
        s.wide = right - left;
        s.x1 = (x1 + th * 1.3f - x0 - th * 0.5f);
        s.power = power;
        s.mean = x0 + th * 0.5f;                                 // per ora: da dove parte, serve a measure()
        s.img = Bitmap.createBitmap(Math.max(1, Math.round((right - left) * k)), Math.max(1, Math.round(h * 0.78f * k)), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(s.img);
        c.scale(k, k);
        c.translate(-left, 0);
        Path ray = new Path();
        ray.moveTo(x0, -h * 0.02f);
        ray.lineTo(x0 + th, -h * 0.02f);
        ray.lineTo(x1 + th * 2.6f, h * 0.76f);
        ray.lineTo(x1, h * 0.76f);
        ray.close();
        Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
        q.setShader(new LinearGradient(0, 0, 0, h * 0.76f, new int[]{0x2ED6F0D8, 0x3DE6F2C0, 0x00E6F2C0}, null, Shader.TileMode.CLAMP));
        q.setMaskFilter(new BlurMaskFilter(Math.max(1f, w * (power < 1 ? 0.007f : 0.012f) * k), BlurMaskFilter.Blur.NORMAL));
        c.drawPath(ray, q);
        return s;
    }

    /** Ombre delle fronde sul prato, schiacciate dalla prospettiva, e la chiazza di luce dove arriva un fascio. */
    private void shade(Random q) {
        float k = 0.4f;
        dapple = Bitmap.createBitmap(Math.round(w * (1 + 2 * PAD) * k), Math.round(h * 0.22f * k), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(dapple);
        c.scale(k, k);
        c.translate(w * PAD, 0);
        Paint s = new Paint(Paint.ANTI_ALIAS_FLAG);
        s.setMaskFilter(new BlurMaskFilter(Math.max(1f, w * 0.006f * k), BlurMaskFilter.Blur.NORMAL));
        for (int g = 0; g < 34; g++) {                            // rametti: gruppi di foglie in fila, non macchie a caso
            float x = w * rnd(q, -0.06f, 1.06f), y = h * rnd(q, 0.02f, 0.20f), dir = rnd(q, -30, 30), size = w * rnd(q, 0.012f, 0.024f) * (0.6f + 3f * y / h);
            s.setColor(Theme.alpha(0xFF0B2A2E, rnd(q, 0.55f, 0.95f) * ramp(0.005f, 0.05f, y / h)));
            for (int i = 0; i < 9; i++) {
                float a = dir + (i % 2 == 0 ? 42 : -42), px = x + cos(dir) * size * 1.3f * i, py = y + sinD(dir) * size * 0.45f * i;
                WallpaperPaint.dab(c, px + cos(a) * size, py + sinD(a) * size * 0.4f, size * rnd(q, 0.7f, 1.2f), a * 0.4f, s);
            }
        }
        pool = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
        Paint g = new Paint();
        g.setShader(new RadialGradient(32, 32, 32, new int[]{0xFFEAF3B4, 0x70EAF3B4, 0x00EAF3B4}, new float[]{0, 0.5f, 1}, Shader.TileMode.CLAMP));
        new Canvas(pool).drawRect(0, 0, 64, 64, g);
    }

    /** Quanto sono fitte le chiome in ogni punto, in piccolo: è quello che i fasci devono attraversare. */
    private void measure() {
        thickW = 72;
        thickH = 60;
        thick = new float[3 * thickW * thickH];
        for (int l = 0; l < 3; l++) {
            Bitmap s = Bitmap.createScaledBitmap(canopy[l], thickW, thickH, true);
            int[] px = new int[thickW * thickH];
            s.getPixels(px, 0, thickW, 0, 0, thickW, thickH);
            for (int i = 0; i < px.length; i++) thick[l * thickW * thickH + i] = (px[i] >>> 24) / 255f * (1.25f - Math.min(1f, ((px[i] >> 8) & 255) / 150f));   // le foglie in luce lasciano passare di più
            if (s != canopy[l]) s.recycle();
        }
        float keep = t;
        for (Shaft s : shafts) {
            float from = s.mean, sum = 0, sq = 0;
            s.now = from;
            for (int i = 0; i < 60; i++) {
                t = 200 + i * 1.7f;
                float q = blocked(from, s.x1);
                sum += q;
                sq += q * q;
            }
            s.mean = sum / 60;
            s.dev = (float) Math.sqrt(Math.max(1e-7f, sq / 60 - s.mean * s.mean));
        }
        t = keep;
    }

    /** Spostamento orizzontale delle chiome dello strato l nel punto (x, y) in parti di schermo. */
    private float sway(int l, float x, float y) {
        return (0.014f + 0.007f * l) * wind(x, y * 1.4f + l * 0.35f) + (live ? 0.0022f * sin(t * 2.4f + x * 31 + y * 23 + l) : 0);
    }

    /** Fogliame incontrato da un fascio che parte da x0 in cima e si sposta di dx scendendo. */
    private float blocked(float x0, float dx) {
        float sum = 0;
        for (int l = 0; l < 3; l++) for (int i = 0; i < 6; i++) {
            float y = CROWN[l][0] + (CROWN[l][1] - CROWN[l][0]) * (i + 0.5f) / 6f, x = (x0 + dx * y / 0.76f) / w;
            x -= 2.6f * sway(l, x, y);                           // visti di sbieco, i rami si spostano di più
            float u = (x + PAD) / (1 + 2 * PAD) * (thickW - 1), v = (i + 0.5f) / 6f * (thickH - 1);
            int a = Math.max(0, Math.min(thickW - 2, (int) u)), b = Math.max(0, Math.min(thickH - 1, (int) v)), at = (l * thickH + b) * thickW + a;
            sum += thick[at] + (thick[at + 1] - thick[at]) * Math.max(0, Math.min(1, u - a));
        }
        return sum;
    }

    private void clearing(Canvas c, float shift) {
        c.drawBitmap(back, 0, 0, null);
        for (int l = 0; l < 3; l++) {
            if (!live) c.drawBitmap(canopy[l], -Math.round(w * PAD), h * CROWN[l][0], bmp);
            else crown(c, l, shift);
        }
        for (int i = 0; i < 6; i++) c.drawLine(trunks[i * 3], h * 0.50f, trunks[i * 3 + 1], h * 0.66f, pen(i % 2 == 0 ? 0xFF1B3B40 : 0xFF0F242B, trunks[i * 3 + 2]));
        if (live) {
            grass(c, ground, SOIL, 0, 0.0055f, 0.66f, 1f, 0.7f);
            dapples(c);
        } else c.drawBitmap(ground, 0, h * SOIL, bmp);
        for (int i = 0; i < shafts.length; i++) light(c, shafts[i], i);
        if (live) motes(c);
        if (live) grass(c, front, FRONT, PAD, 0.030f, FRONT, 0.93f, 1.4f);
        else c.drawBitmap(front, -Math.round(w * PAD), h * FRONT, bmp);
        bmp.setAlpha(255);
    }

    private void crown(Canvas c, int l, float shift) {
        int mx = 26, my = 8, n = 0;
        float a = CROWN[l][0], b = CROWN[l][1], page = -shift * 0.012f * (l + 1) / 3f;
        for (int y = 0; y <= my; y++) for (int x = 0; x <= mx; x++) {
            float u = -PAD + (1 + 2 * PAD) * x / mx, v = a + (b - a) * y / my, s = sway(l, u, v);
            mesh[n++] = w * (u + s + page);
            mesh[n++] = h * v + w * 0.25f * Math.abs(s);           // piegandosi, la fronda si abbassa
        }
        c.drawBitmapMesh(canopy[l], mx, my, mesh, 0, null, 0, bmp);
    }

    /** Erba: ferma alla base, sempre più mossa verso le punte. still e tips sono le quote (0-1) tra cui cresce il movimento. */
    private void grass(Canvas c, Bitmap img, float from, float pad, float amp, float tips, float still, float pow) {
        int mx = 26, my = 12, n = 0;
        for (int y = 0; y <= my; y++) for (int x = 0; x <= mx; x++) {
            float u = -pad + (1 + 2 * pad) * x / mx, v = from + (1 - from) * y / my;
            float k = v < tips ? (pad > 0 ? 1 : 0) : (float) Math.pow(Math.max(0, Math.min(1, (still - v) / (still - tips))), pow);
            if (pad == 0) k *= Math.min(1, Math.min(u, 1 - u) * 12);   // ai lati resta attaccata al bordo
            float s = amp * k * (wind(u, 0.5f) + 0.35f * sin(t * 1.9f - u * 13 + v * 9));
            mesh[n++] = w * (u + s);
            mesh[n++] = h * v;
        }
        c.drawBitmapMesh(img, mx, my, mesh, 0, null, 0, bmp);
    }

    /** Le ombre seguono i rami che le fanno: stesso vento, movimento più largo perché proiettato da lontano. */
    private void dapples(Canvas c) {
        for (int pass = 0; pass < 2; pass++) {
            int mx = 20, my = 5, n = 0;
            float top = 0.635f + 0.012f * pass, tall = pass == 0 ? 0.22f : 0.17f;
            for (int y = 0; y <= my; y++) for (int x = 0; x <= mx; x++) {
                float u = -PAD + (1 + 2 * PAD) * x / mx, v = y / (float) my, q = pass == 0 ? u : 1 - u;
                float s = 2.7f * sway(2 - pass, u, 0.45f + pass * 0.1f) + 0.004f * sin(t * 1.3f + x * 0.9f + y * 1.7f + pass * 2);
                mesh[n++] = w * (q + s * (0.6f + 0.7f * v));
                mesh[n++] = h * (top + tall * v) + w * 0.35f * s * (v - 0.2f);
            }
            bmp.setAlpha(pass == 0 ? 120 : 84);
            c.drawBitmapMesh(dapple, mx, my, mesh, 0, null, 0, bmp);
        }
        bmp.setAlpha(255);
    }

    private void light(Canvas c, Shaft s, int i) {
        float k = 1, dx = 0;
        if (live) {
            float z = (blocked(s.now, s.x1) - s.mean) / s.dev;     // più foglie della media: il fascio si spegne
            boolean thin = s.power < 1;
            k = thin ? Math.max(0, Math.min(1.5f, 0.55f - 0.55f * z)) : Math.max(0.35f, Math.min(1.25f, 0.80f - 0.27f * z));
            dx = w * 0.9f * sway(1, s.now / w, 0.3f);
            float gx = s.now + s.x1 + dx * 1.6f, rx = w * (thin ? 0.055f : 0.11f), y = h * 0.722f;
            bmp.setAlpha(Math.round(255 * Math.min(1, (thin ? 0.13f : 0.10f) * k)));
            r.set(gx - rx, y - rx * 0.42f, gx + rx, y + rx * 0.42f);
            c.drawBitmap(pool, null, r, bmp);
        }
        bmp.setAlpha(Math.round(255 * Math.min(1, k * s.power * (live ? 0.95f : 1f))));
        r.set(s.x + dx, 0, s.x + s.wide + dx * 1.6f, h * 0.78f);
        c.drawBitmap(s.img, null, r, bmp);
        bmp.setAlpha(255);
    }

    /** Pulviscolo: pochi puntini che galleggiano e si vedono solo dentro la luce. */
    private void motes(Canvas c) {
        for (int i = 0; i < 16; i++) {
            float a = i * 2.399f, x = openX / w + 0.30f * sin(a * 3.1f) + 0.03f * sin(t * 0.19f + a) + 0.02f * wind(0.5f, i * 0.1f);
            float y = 0.40f + 0.30f * ((i * 0.618f + t * (0.004f + 0.002f * (i % 3))) % 1f), k = 0.5f + 0.5f * sin(t * 0.6f + a * 5);
            float fade = Math.min(1, Math.min(y - 0.40f, 0.70f - y) * 16);
            c.drawCircle(w * x, h * (1.10f - y), w * (0.0018f + 0.0016f * (i % 3)), fill(Theme.alpha(0xFFF4F2C8, 0.55f * k * Math.max(0, fade))));
        }
    }
}
