package it.rex.youlauncher;

import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;

import java.util.Random;

/**
 * Sfondi originali generati al volo, nello spirito degli sfondi dei Pixel: forme morbide di Material You
 * (biscotti, trifogli, pillole, archi), colline, onde e gradienti, in palette pastello e una notturna.
 * I colori del launcher si prendono poi dallo sfondo scelto.
 */
final class WallpaperGen {
    static final String[] NAMES = {
            T.t("Forme morbide"), T.t("Colline"), T.t("Onde pastello"), T.t("Gradiente"),
            T.t("Biscotto"), T.t("Ciottoli"), T.t("Archi"), T.t("Petali"),
            T.t("Tramonto"), T.t("Notte"), T.t("Carta"), T.t("Cerchi"),
            T.t("Nastri"), T.t("Mare"), T.t("Trifogli"), T.t("Aurora"),
            T.t("Vette"), T.t("Curve di livello"), T.t("Pianeta"), T.t("Città di notte"),
            T.t("Sole rétro"), T.t("Dune"), T.t("Vetro soffiato"), T.t("Bosco"),
            T.t("Archi di luce"), T.t("Foglie")
    };

    /** Palette di quattro toni, dal più chiaro al più scuro (l'ultima è notturna: fondo scuro). */
    private static final int[][] PAL = {
            {0xFFEADDFF, 0xFFCDB8F5, 0xFF9A82DB, 0xFF4F378B}, // lavanda
            {0xFFDCE8D4, 0xFFB5D0A9, 0xFF7FA374, 0xFF3D5A3A}, // salvia
            {0xFFFFE2D4, 0xFFFFBFA4, 0xFFE58A6B, 0xFF8C3B2E}, // pesca
            {0xFFD9E5FF, 0xFFA9C4F7, 0xFF6688CF, 0xFF27457F}, // cielo
            {0xFFF5E8CC, 0xFFE6CB92, 0xFFBC9550, 0xFF6B5428}, // sabbia
            {0xFFFFDCE4, 0xFFF6AFC2, 0xFFCC6B88, 0xFF7A2E48}, // rosa
            {0xFFD0EEE9, 0xFF9AD6CC, 0xFF4E9F93, 0xFF1D5C55}, // verde acqua
            {0xFF1C1B2B, 0xFF2F2D4A, 0xFF6A63A8, 0xFFE8DEF8}, // notte
    };

    /** Palette dello sfondo: spesso la sua, a volte un'altra, così ogni nuova variante può cambiare anche colore. */
    private static int[] tones(Random r, int own) {
        return PAL[r.nextInt(5) < 3 ? own : r.nextInt(PAL.length - 1)];
    }

    static Bitmap make(int style, int w, int h, long seed) {
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Random r = new Random(seed);
        switch (style) {
            case 0: shapes(c, w, h, r, tones(r, 0)); break;
            case 1: hills(c, w, h, r, tones(r, 1)); break;
            case 2: waves(c, w, h, r, tones(r, 5)); break;
            case 3: gradient(c, w, h, r, PAL[3], PAL[5]); break;
            case 4: cookie(c, w, h, r, tones(r, 2)); break;
            case 5: pebbles(c, w, h, r, PAL[4]); break;
            case 6: arches(c, w, h, r, tones(r, 6)); break;
            case 7: petals(c, w, h, r, tones(r, 0)); break;
            case 8: sunset(c, w, h, r, PAL[2]); break;
            case 9: night(c, w, h, r, PAL[7]); break;
            case 10: paper(c, w, h, r, tones(r, 3)); break;
            case 11: circles(c, w, h, r, tones(r, 6)); break;
            case 12: ribbons(c, w, h, r, tones(r, 0)); break;
            case 13: sea(c, w, h, r, tones(r, 3)); break;
            case 14: clovers(c, w, h, r, tones(r, 1)); break;
            case 15: aurora(c, w, h, r, PAL[7]); break;
            default: WallpaperArt.draw(style, c, w, h, r); break;
        }
        return b;
    }

    // =====================================================================
    // forme di Material You
    // =====================================================================

    /** Cerchio con n lobi morbidi (biscotto, trifoglio), centro (cx, cy), raggio massimo rad, ruotato di rot. */
    private static Path lobed(float cx, float cy, float rad, int n, float depth, float rot) {
        Path path = new Path();
        float base = rad / (1f + depth);
        int steps = 200;
        for (int i = 0; i <= steps; i++) {
            double t = Math.PI * 2 * i / steps;
            float rr = base * (1f + depth * (float) Math.cos(n * (t + rot)));
            float x = cx + (float) Math.cos(t) * rr, y = cy + (float) Math.sin(t) * rr;
            if (i == 0) path.moveTo(x, y);
            else path.lineTo(x, y);
        }
        path.close();
        return path;
    }

    /** Pillola lunga len e spessa thick, centrata in (cx, cy) e ruotata di deg gradi. */
    private static Path pill(float cx, float cy, float len, float thick, float deg) {
        Path path = new Path();
        path.addRoundRect(new RectF(cx - len / 2f, cy - thick / 2f, cx + len / 2f, cy + thick / 2f),
                thick / 2f, thick / 2f, Path.Direction.CW);
        Matrix m = new Matrix();
        m.setRotate(deg, cx, cy);
        path.transform(m);
        return path;
    }

    private static Paint fill(int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        return p;
    }

    /** Ombra morbida sotto una forma: la forma stessa, scura e sfocata, appena spostata in basso. */
    private static void shadow(Canvas c, Path path, float size, int color) {
        Paint s = fill(Theme.alpha(color, 0.22f));
        s.setMaskFilter(new BlurMaskFilter(Math.max(1f, size * 0.06f), BlurMaskFilter.Blur.NORMAL));
        c.save();
        c.translate(0, size * 0.03f);
        c.drawPath(path, s);
        c.restore();
    }

    private static void verticalGradient(Canvas c, int w, int h, int top, int bottom) {
        Paint p = new Paint();
        p.setShader(new LinearGradient(0, 0, 0, h, top, bottom, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
    }

    private static float rnd(Random r, float a, float b) {
        return a + r.nextFloat() * (b - a);
    }

    // =====================================================================
    // sfondi
    // =====================================================================

    /** Poche grandi forme (biscotto, trifoglio, pillola, cerchio) sovrapposte su un fondo chiaro. */
    private static void shapes(Canvas c, int w, int h, Random r, int[] p) {
        c.drawColor(p[0]);
        float m = Math.min(w, h);
        Path a = lobed(w * rnd(r, 0.15f, 0.35f), h * rnd(r, 0.18f, 0.3f), m * 0.42f, 7, 0.07f, r.nextFloat());
        shadow(c, a, m, p[3]);
        c.drawPath(a, fill(p[1]));
        Path b = pill(w * 0.72f, h * rnd(r, 0.48f, 0.56f), m * 0.95f, m * 0.38f, rnd(r, -60, -30));
        shadow(c, b, m, p[3]);
        c.drawPath(b, fill(p[2]));
        Path d = lobed(w * rnd(r, 0.25f, 0.4f), h * rnd(r, 0.78f, 0.86f), m * 0.34f, 4, 0.2f, r.nextFloat());
        shadow(c, d, m, p[3]);
        c.drawPath(d, fill(p[3]));
        c.drawCircle(w * 0.82f, h * 0.16f, m * 0.12f, fill(p[2]));
    }

    /** Colline a strati sotto un cielo sfumato. */
    private static void hills(Canvas c, int w, int h, Random r, int[] p) {
        verticalGradient(c, w, h, p[0], Theme.blend(p[0], 0xFFFFFFFF, 0.5f));
        c.drawCircle(w * rnd(r, 0.6f, 0.8f), h * 0.22f, Math.min(w, h) * 0.11f, fill(0xFFFFF4D6));
        for (int i = 0; i < 4; i++) {
            float base = h * (0.5f + i * 0.13f);
            Path path = new Path();
            path.moveTo(0, h);
            path.lineTo(0, base);
            float ph = r.nextFloat() * 6.28f, amp = h * (0.05f - i * 0.006f), k = rnd(r, 1.2f, 2.2f);
            for (int x = 0; x <= w; x += Math.max(4, w / 120)) {
                path.lineTo(x, base + amp * (float) Math.sin(x / (float) w * Math.PI * k + ph));
            }
            path.lineTo(w, h);
            path.close();
            c.drawPath(path, fill(Theme.blend(p[1], p[3], i / 3f)));
        }
    }

    /** Bande ondulate, dalle più chiare in alto alle più scure in basso. */
    private static void waves(Canvas c, int w, int h, Random r, int[] p) {
        c.drawColor(p[0]);
        int n = 6;
        for (int i = 0; i < n; i++) {
            float base = h * (0.25f + i * 0.14f);
            float amp = h * 0.035f, ph = r.nextFloat() * 6.28f;
            Path path = new Path();
            path.moveTo(0, h);
            path.lineTo(0, base);
            for (int x = 0; x <= w; x += Math.max(4, w / 120)) {
                path.lineTo(x, base + amp * (float) Math.sin(x / (float) w * Math.PI * 2.2 + ph));
            }
            path.lineTo(w, h);
            path.close();
            c.drawPath(path, fill(Theme.blend(p[1], p[3], i / (float) (n - 1))));
        }
    }

    /** Gradiente a più colori: macchie larghe e morbide, disposte sui bordi, con una grana finissima. */
    private static void gradient(Canvas c, int w, int h, Random r, int[] p, int[] q) {
        c.drawColor(Theme.blend(p[1], q[1], 0.5f));
        int[] cols = {p[2], q[1], 0xFFFFD9B0, q[2], p[1]};
        float m = Math.max(w, h), turn = r.nextFloat() * 6.28f;
        for (int i = 0; i < cols.length; i++) {
            double a = turn + i * Math.PI * 2 / cols.length + rnd(r, -0.3f, 0.3f);
            float x = w * (0.5f + 0.55f * (float) Math.cos(a)), y = h * (0.5f + 0.5f * (float) Math.sin(a)), rad = m * rnd(r, 0.42f, 0.62f);
            Paint g = new Paint(Paint.ANTI_ALIAS_FLAG);
            g.setShader(new RadialGradient(x, y, rad, new int[]{cols[i], Theme.alpha(cols[i], 0.55f), Theme.alpha(cols[i], 0f)},
                    new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, g);
        }
        WallpaperArt.grain(c, w, h, 0.05f);
    }

    /** Un solo grande biscotto a 9 lobi, spostato verso un angolo, con un cerchio. */
    private static void cookie(Canvas c, int w, int h, Random r, int[] p) {
        verticalGradient(c, w, h, p[0], p[1]);
        float m = Math.min(w, h);
        Path a = lobed(w * 0.62f, h * rnd(r, 0.38f, 0.48f), m * 0.62f, 9, 0.05f, r.nextFloat());
        shadow(c, a, m, p[3]);
        c.drawPath(a, fill(p[2]));
        c.drawCircle(w * 0.24f, h * 0.78f, m * 0.16f, fill(p[3]));
    }

    /** Sassi levigati in equilibrio uno sull'altro, come in un giardino zen, sulla sabbia rastrellata. */
    private static void pebbles(Canvas c, int w, int h, Random r, int[] p) {
        verticalGradient(c, w, h, Theme.blend(p[0], 0xFFFFFFFF, 0.35f), p[0]);
        float m = Math.min(w, h), cx = w * rnd(r, 0.4f, 0.6f), y = h * 0.80f;
        // solchi nella sabbia, attorno alla base
        Paint rake = new Paint(Paint.ANTI_ALIAS_FLAG);
        rake.setStyle(Paint.Style.STROKE);
        rake.setStrokeWidth(m * 0.006f);
        for (int i = 0; i < 9; i++) {
            float rx = m * (0.46f + i * 0.085f), ry = rx * 0.30f;
            rake.setColor(Theme.alpha(p[2], 0.42f * (1f - i / 10f)));
            c.drawOval(new RectF(cx - rx, y - ry, cx + rx, y + ry), rake);
        }
        float sw = m * 0.33f;
        for (int i = 0; i < 5; i++) {
            float sh = sw * rnd(r, 0.42f, 0.55f), sx = cx + m * rnd(r, -0.03f, 0.03f), top = y - sh * 1.72f;
            Path st = new Path();
            st.addOval(new RectF(sx - sw, top, sx + sw, y + sh * 0.12f), Path.Direction.CW);
            Matrix t = new Matrix();
            t.setRotate(rnd(r, -4f, 4f), sx, (top + y) / 2f);
            st.transform(t);
            shadow(c, st, m * 0.8f, p[3]);
            int col = Theme.blend(p[2], p[3], ((i * 2) % 5) / 5f + 0.1f);
            Paint f = fill(col);
            f.setShader(new RadialGradient(sx - sw * 0.35f, top + sh * 0.35f, sw * 1.7f,
                    new int[]{Theme.blend(col, 0xFFFFFFFF, 0.38f), col, Theme.blend(col, 0xFF000000, 0.28f)}, null, Shader.TileMode.CLAMP));
            c.drawPath(st, f);
            y = top + sh * 0.20f;
            sw *= rnd(r, 0.70f, 0.82f);
        }
        WallpaperArt.grain(c, w, h, 0.05f);
    }

    /** Archi concentrici che salgono dal basso. */
    private static void arches(Canvas c, int w, int h, Random r, int[] p) {
        c.drawColor(p[0]);
        float cx = w * rnd(r, 0.35f, 0.65f), base = h * 1.02f;
        float step = Math.min(w, h) * 0.16f;
        for (int i = 4; i >= 1; i--) {
            float rad = step * i * 1.3f;
            Path path = new Path();
            path.moveTo(cx - rad, base);
            path.arcTo(new RectF(cx - rad, base - rad * 2.4f, cx + rad, base + rad * 0.4f), 180, 180, false);
            path.lineTo(cx + rad, base);
            path.close();
            c.drawPath(path, fill(p[i == 4 ? 1 : i == 3 ? 2 : i == 2 ? 3 : 1]));
        }
    }

    /** Fiore di pillole attorno a un cerchio. */
    private static void petals(Canvas c, int w, int h, Random r, int[] p) {
        verticalGradient(c, w, h, p[0], Theme.blend(p[0], p[1], 0.6f));
        float cx = w * 0.55f, cy = h * 0.45f, m = Math.min(w, h);
        int n = 8;
        float rot = r.nextFloat() * 45f;
        for (int i = 0; i < n; i++) {
            float deg = rot + 360f / n * i;
            double a = Math.toRadians(deg);
            float x = cx + (float) Math.cos(a) * m * 0.24f, y = cy + (float) Math.sin(a) * m * 0.24f;
            Path pt = pill(x, y, m * 0.42f, m * 0.18f, deg);
            c.drawPath(pt, fill(Theme.alpha(i % 2 == 0 ? p[2] : p[3], 0.62f)));
        }
        c.drawCircle(cx, cy, m * 0.12f, fill(p[3]));
    }

    /** Sole basso sul mare: cielo sfumato, alone caldo e riflesso spezzato sull'acqua. */
    private static void sunset(Canvas c, int w, int h, Random r, int[] p) {
        float m = Math.min(w, h), hz = h * 0.62f, sx = w * rnd(r, 0.35f, 0.65f), sy = hz - m * 0.10f, sr = m * 0.20f;
        Paint sky = new Paint();
        sky.setShader(new LinearGradient(0, 0, 0, hz, new int[]{0xFF6E5B8E, 0xFFD9828A, 0xFFFFC08A, 0xFFFFE3B8}, new float[]{0f, 0.45f, 0.8f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, hz, sky);
        Paint halo = new Paint();
        halo.setShader(new RadialGradient(sx, sy, m * 0.75f, new int[]{0xB3FFF3D6, 0x00FFF3D6}, null, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, hz, halo);
        c.drawCircle(sx, sy, sr, fill(0xFFFFF4DC));
        Paint water = new Paint();
        water.setShader(new LinearGradient(0, hz, 0, h, new int[]{0xFFE79A80, 0xFF9A5F78, 0xFF3F3559}, null, Shader.TileMode.CLAMP));
        c.drawRect(0, hz, w, h, water);
        for (int i = 0; i < 34; i++) {
            float k = i / 33f, y = hz + (h - hz) * (0.015f + 0.80f * k * k), half = sr * (0.95f - 0.25f * k) * rnd(r, 0.35f, 1.1f);
            float x = sx + sr * rnd(r, -0.35f, 0.35f) * (0.4f + k), t = m * (0.004f + 0.012f * k);
            c.drawRoundRect(new RectF(x - half, y - t, x + half, y + t), t, t, fill(Theme.alpha(0xFFFFE9C4, 0.62f * (1f - k * 0.85f))));
        }
        WallpaperArt.grain(c, w, h, 0.04f);
    }

    /** Notte: fondo scuro, luna a falce e piccole stelle tonde. */
    private static void night(Canvas c, int w, int h, Random r, int[] p) {
        verticalGradient(c, w, h, p[0], p[1]);
        float m = Math.min(w, h);
        Paint star = fill(Theme.alpha(p[3], 0.8f));
        float mx = w * 0.7f, my = h * 0.25f, mr = m * 0.13f;
        for (int i = 0; i < 40; i++) {
            float x = w * r.nextFloat(), y = h * r.nextFloat() * 0.7f, sr = m * rnd(r, 0.003f, 0.008f);
            if (Math.hypot(x - mx, y - my) > mr * 1.6f) c.drawCircle(x, y, sr, star); // niente stelle davanti alla luna
        }
        // la falce è ritagliata davvero: nessun cerchio di copertura che si intravede sul gradiente
        Path moon = new Path(), cut = new Path();
        moon.addCircle(mx, my, mr, Path.Direction.CW);
        cut.addCircle(mx + mr * 0.45f, my - mr * 0.2f, mr * 0.9f, Path.Direction.CW);
        moon.op(cut, Path.Op.DIFFERENCE);
        c.drawPath(moon, fill(0xFFF3ECD8));
        Path hill = new Path();
        hill.moveTo(0, h);
        hill.lineTo(0, h * 0.82f);
        hill.quadTo(w * 0.5f, h * 0.7f, w, h * 0.84f);
        hill.lineTo(w, h);
        hill.close();
        c.drawPath(hill, fill(p[2]));
    }

    /** Fogli di carta sovrapposti con bordi curvi e ombre. */
    private static void paper(Canvas c, int w, int h, Random r, int[] p) {
        c.drawColor(p[0]);
        float m = Math.min(w, h);
        for (int i = 0; i < 4; i++) {
            float y0 = h * (0.2f + i * 0.2f);
            Path path = new Path();
            path.moveTo(0, h);
            path.lineTo(0, y0);
            path.cubicTo(w * 0.3f, y0 - h * rnd(r, 0.05f, 0.15f), w * 0.7f, y0 + h * rnd(r, 0.05f, 0.15f), w, y0 - h * 0.05f);
            path.lineTo(w, h);
            path.close();
            shadow(c, path, m, p[3]);
            c.drawPath(path, fill(Theme.blend(p[1], p[3], i / 3f)));
        }
    }

    /** Cerchi grandi e semitrasparenti che si sovrappongono. */
    private static void circles(Canvas c, int w, int h, Random r, int[] p) {
        c.drawColor(p[0]);
        float m = Math.min(w, h);
        for (int i = 0; i < 6; i++) {
            c.drawCircle(w * r.nextFloat(), h * r.nextFloat(), m * rnd(r, 0.2f, 0.45f),
                    fill(Theme.alpha(p[1 + r.nextInt(3)], 0.55f)));
        }
    }

    /** Nastri larghi e arrotondati che attraversano lo schermo. */
    private static void ribbons(Canvas c, int w, int h, Random r, int[] p) {
        c.drawColor(p[0]);
        Paint s = new Paint(Paint.ANTI_ALIAS_FLAG);
        s.setStyle(Paint.Style.STROKE);
        s.setStrokeCap(Paint.Cap.ROUND);
        float m = Math.min(w, h);
        for (int i = 0; i < 3; i++) {
            s.setStrokeWidth(m * rnd(r, 0.14f, 0.22f));
            s.setColor(p[1 + i]);
            Path path = new Path();
            float y = h * (0.25f + i * 0.25f);
            path.moveTo(-w * 0.1f, y);
            path.cubicTo(w * 0.3f, y - h * 0.2f, w * 0.7f, y + h * 0.2f, w * 1.1f, y - h * 0.05f);
            c.drawPath(path, s);
        }
    }

    /** Mare: onde morbide dal chiaro allo scuro, con un sole pallido. */
    private static void sea(Canvas c, int w, int h, Random r, int[] p) {
        verticalGradient(c, w, h, Theme.blend(p[0], 0xFFFFFFFF, 0.4f), p[0]);
        float m = Math.min(w, h);
        c.drawCircle(w * 0.3f, h * 0.3f, m * 0.1f, fill(0xFFFFF6E5));
        for (int i = 0; i < 5; i++) {
            float base = h * (0.48f + i * 0.11f);
            Path path = new Path();
            path.moveTo(0, h);
            path.lineTo(0, base);
            float ph = r.nextFloat() * 6.28f;
            for (int x = 0; x <= w; x += Math.max(4, w / 120)) {
                path.lineTo(x, base + h * 0.015f * (float) Math.sin(x / (float) w * Math.PI * 5 + ph));
            }
            path.lineTo(w, h);
            path.close();
            c.drawPath(path, fill(Theme.blend(p[1], p[3], i / 4f)));
        }
    }

    /** Trifogli di misure diverse su un fondo tenue. */
    private static void clovers(Canvas c, int w, int h, Random r, int[] p) {
        c.drawColor(p[0]);
        float m = Math.min(w, h);
        for (int i = 0; i < 6; i++) {
            // uno per fascia, alternando i lati: niente mucchi e niente vuoti
            float x = w * (i % 2 == 0 ? rnd(r, 0.12f, 0.42f) : rnd(r, 0.58f, 0.88f)), y = h * (0.10f + 0.16f * i + rnd(r, -0.02f, 0.02f)), rad = m * rnd(r, 0.15f, 0.25f);
            Path path = lobed(x, y, rad, 4, 0.2f, r.nextFloat() * 2f);
            shadow(c, path, rad * 3f, p[3]);
            c.drawPath(path, fill(p[1 + (i % 3)]));
        }
    }

    /** Aurora: veli di colore sfumati su un cielo notturno. */
    private static void aurora(Canvas c, int w, int h, Random r, int[] p) {
        verticalGradient(c, w, h, p[0], p[1]);
        int[] cols = {0xFF7FD3B8, 0xFF8E86E0, 0xFFC08FD8};
        for (int i = 0; i < cols.length; i++) {
            Paint s = new Paint(Paint.ANTI_ALIAS_FLAG);
            s.setStyle(Paint.Style.STROKE);
            s.setStrokeCap(Paint.Cap.ROUND);
            s.setStrokeWidth(Math.min(w, h) * 0.22f);
            s.setColor(Theme.alpha(cols[i], 0.55f));
            s.setMaskFilter(new BlurMaskFilter(Math.min(w, h) * 0.12f, BlurMaskFilter.Blur.NORMAL));
            Path path = new Path();
            float y = h * (0.25f + i * 0.12f);
            path.moveTo(-w * 0.1f, y + h * 0.1f);
            path.cubicTo(w * 0.3f, y - h * 0.15f, w * 0.6f, y + h * 0.15f, w * 1.1f, y - h * 0.08f);
            c.drawPath(path, s);
        }
    }

    /** Ridimensiona e ritaglia al centro per riempire w x h. */
    static Bitmap cover(Bitmap src, int w, int h) {
        float s = Math.max(w / (float) src.getWidth(), h / (float) src.getHeight());
        Matrix m = new Matrix();
        m.setScale(s, s);
        m.postTranslate((w - src.getWidth() * s) / 2f, (h - src.getHeight() * s) / 2f);
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        new Canvas(out).drawBitmap(src, m, new Paint(Paint.FILTER_BITMAP_FLAG));
        return out;
    }

    private WallpaperGen() {}
}
