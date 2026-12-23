package it.rex.youlauncher;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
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
 * Seconda serie di sfondi generati: paesaggi, spazio, città e neri per AMOLED. Tutti disegnati qui, senza immagini.
 * La parte alta resta calma: lì stanno i widget e i nomi delle app.
 */
final class WallpaperArt {
    static void draw(int style, Canvas c, int w, int h, Random r) {
        switch (style) {
            case 16: peaks(c, w, h, r); break;
            case 17: contours(c, w, h, r); break;
            case 18: planet(c, w, h, r); break;
            case 19: city(c, w, h, r); break;
            case 20: retroSun(c, w, h, r); break;
            case 21: dunes(c, w, h, r); break;
            case 22: glass(c, w, h, r); break;
            case 23: forest(c, w, h, r); break;
            case 24: lightArcs(c, w, h, r); break;
            default: leaves(c, w, h, r); break;
        }
    }

    // ---------- strumenti ----------

    private static float rnd(Random r, float a, float b) {
        return a + r.nextFloat() * (b - a);
    }

    private static Paint fill(int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        return p;
    }

    private static Paint down(float y0, float y1, int... colors) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        p.setShader(new LinearGradient(0, y0, 0, y1, colors, null, Shader.TileMode.CLAMP));
        return p;
    }

    private static Paint glow(float x, float y, float rad, int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        p.setShader(new RadialGradient(x, y, rad, color, color & 0x00FFFFFF, Shader.TileMode.CLAMP));
        return p;
    }

    /** Grana finissima: dà materia ai gradienti e nasconde le bande di colore. */
    static void grain(Canvas c, int w, int h, float strength) {
        final int n = 160;
        int[] px = new int[n * n];
        Random r = new Random(7);
        for (int i = 0; i < px.length; i++) {
            int a = Math.round(255 * strength * r.nextFloat());
            px[i] = (a << 24) | (r.nextBoolean() ? 0xFFFFFF : 0);
        }
        Paint p = new Paint();
        p.setShader(new BitmapShader(Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
        c.drawRect(0, 0, w, h, p);
    }

    /** Profilo irregolare tra -1 e 1: onde sovrapposte con fasi a caso, sempre più fitte e più basse. */
    private static float[] profile(Random r, int n, float freq, int octaves, float rough) {
        float[] out = new float[n + 1];
        float amp = 1f, sum = 0f;
        for (int o = 0; o < octaves; o++) {
            float ph = r.nextFloat() * 6.28f, ph2 = r.nextFloat() * 6.28f, f = freq * (float) Math.pow(1.93, o);
            for (int i = 0; i <= n; i++) {
                float t = i / (float) n * 6.28f * f;
                out[i] += amp * 0.6f * ((float) Math.sin(t + ph) + 0.65f * (float) Math.sin(t * 1.37f + ph2));
            }
            sum += amp;
            amp *= rough;
        }
        for (int i = 0; i <= n; i++) out[i] /= sum;
        return out;
    }

    /** Terreno sotto un profilo, dalla quota base in giù. */
    private static Path ground(float[] prof, int w, int h, float base, float amp) {
        Path p = new Path();
        p.moveTo(0, h);
        for (int i = 0; i < prof.length; i++) p.lineTo(w * i / (float) (prof.length - 1), base - prof[i] * amp);
        p.lineTo(w, h);
        p.close();
        return p;
    }

    private static void stars(Canvas c, int w, float bottom, Random r, int n, float m) {
        for (int i = 0; i < n; i++) {
            float y = bottom * r.nextFloat();
            c.drawCircle(w * r.nextFloat(), y, m * rnd(r, 0.0010f, 0.0032f), fill(Theme.alpha(0xFFFFFFFF, rnd(r, 0.25f, 0.95f) * (1f - 0.7f * y / bottom))));
        }
    }

    // ---------- sfondi ----------

    /** Vette: catene di monti che sfumano nella foschia, all'alba. */
    private static void peaks(Canvas c, int w, int h, Random r) {
        int[][] skies = {{0xFF27406B, 0xFF7E86AE, 0xFFF3B79A, 0xFFFFDDB8}, {0xFF1F3A4D, 0xFF5D8E96, 0xFFCFE0C4, 0xFFFFF0CF}, {0xFF3A2C5C, 0xFF8A5C8F, 0xFFE99A93, 0xFFFFCFA6}};
        int[] near = {0xFF14213D, 0xFF0E2A33, 0xFF1D1636};
        int k = r.nextInt(skies.length);
        c.drawRect(0, 0, w, h, down(0, h * 0.62f, skies[k]));
        float m = Math.min(w, h), sx = w * rnd(r, 0.25f, 0.75f), sy = h * 0.40f;
        c.drawRect(0, 0, w, h, glow(sx, sy, m * 0.7f, 0x99FFF1D2));
        c.drawCircle(sx, sy, m * 0.085f, fill(0xFFFFF6E2));
        for (int i = 0; i < 6; i++) {
            float t = i / 5f, base = h * (0.52f + 0.085f * i);
            int rock = Theme.blend(Theme.blend(skies[k][2], skies[k][1], 0.55f), near[k], (float) Math.pow(t, 0.8));
            float[] prof = profile(r, 260, 0.9f + 0.25f * i, 7, 0.55f);
            c.drawPath(ground(prof, w, h, base, h * (0.050f + 0.016f * i)),
                    down(base - h * 0.05f, base + h * 0.15f, rock, Theme.blend(rock, skies[k][2], 0.42f * (1f - t))));
        }
        grain(c, w, h, 0.04f);
    }

    /** Curve di livello: una mappa in rilievo in linee sottili su fondo quasi nero. */
    private static void contours(Canvas c, int w, int h, Random r) {
        int[] acc = {0xFF7FD1C7, 0xFFE8B27A, 0xFF9DB4FF, 0xFFE79AB6};
        int col = acc[r.nextInt(acc.length)];
        c.drawColor(0xFF08090C);
        int nx = 90, ny = Math.round(nx * h / (float) w);
        // colline a caso: somme di campane larghe
        int hills = 16;
        float[] cx = new float[hills], cy = new float[hills], cr = new float[hills], ch = new float[hills];
        float ratio = h / (float) w;
        for (int i = 0; i < hills; i++) {
            cx[i] = rnd(r, -0.1f, 1.1f);
            cy[i] = rnd(r, -0.1f, 1.1f) * ratio;
            cr[i] = rnd(r, 0.16f, 0.46f);
            ch[i] = rnd(r, -0.7f, 1.2f);
        }
        float[][] f = new float[ny + 1][nx + 1];
        for (int y = 0; y <= ny; y++) {
            for (int x = 0; x <= nx; x++) {
                float px = x / (float) nx, py = y / (float) nx, v = 0;
                for (int i = 0; i < hills; i++) {
                    float dx = (px - cx[i]) / cr[i], dy = (py - cy[i]) / cr[i];
                    v += ch[i] * (float) Math.exp(-(dx * dx + dy * dy));
                }
                f[y][x] = v + 0.05f * (float) Math.sin(px * 9 + py * 5);
            }
        }
        float s = w / (float) nx, m = Math.min(w, h);
        Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
        for (int l = -14; l <= 26; l++) {
            float lev = l * 0.085f;
            boolean major = Math.floorMod(l, 5) == 0;
            line.setStrokeWidth(Math.max(1f, m * (major ? 0.0042f : 0.0022f)));
            line.setColor(Theme.alpha(col, major ? 0.72f : 0.30f));
            Path path = new Path();
            for (int y = 0; y < ny; y++) {
                for (int x = 0; x < nx; x++) {
                    float a = f[y][x] - lev, b = f[y][x + 1] - lev, d = f[y + 1][x + 1] - lev, e = f[y + 1][x] - lev;
                    float[] q = new float[8];
                    int n = 0;
                    if (a > 0 != b > 0) { q[n++] = x + a / (a - b); q[n++] = y; }
                    if (b > 0 != d > 0) { q[n++] = x + 1; q[n++] = y + b / (b - d); }
                    if (d > 0 != e > 0) { q[n++] = x + 1 - d / (d - e); q[n++] = y + 1; }
                    if (e > 0 != a > 0) { q[n++] = x; q[n++] = y + 1 - e / (e - a); }
                    for (int i = 0; i + 3 < n; i += 4) {
                        path.moveTo(q[i] * s, q[i + 1] * s);
                        path.lineTo(q[i + 2] * s, q[i + 3] * s);
                    }
                }
            }
            c.drawPath(path, line);
        }
    }

    /** Pianeta: un grande mondo in ombra con il bordo acceso, un anello e una luna. */
    private static void planet(Canvas c, int w, int h, Random r) {
        int[][] pal = {{0xFFFFB38A, 0xFFB4526B, 0xFF2A1430}, {0xFFA9D6FF, 0xFF4468C0, 0xFF0E1638}, {0xFFC9F0D8, 0xFF3E9A8B, 0xFF0A2630}};
        int[] p = pal[r.nextInt(pal.length)];
        c.drawRect(0, 0, w, h, down(0, h, 0xFF05060C, 0xFF0B0C18));
        float m = Math.min(w, h), x = w * rnd(r, 0.4f, 0.6f), y = h * 0.66f, rad = m * 0.36f;
        stars(c, w, h, r, 190, m);
        c.drawRect(0, 0, w, h, glow(x - rad * 0.4f, y - rad * 0.4f, rad * 2.1f, Theme.alpha(p[1], 0.30f)));
        float tilt = rnd(r, -26f, -14f);
        ring(c, x, y, rad, tilt, p[0], true);
        Path disc = new Path();
        disc.addCircle(x, y, rad, Path.Direction.CW);
        c.save();
        c.clipPath(disc);
        c.drawRect(0, 0, w, h, fill(p[1]));
        c.save();
        c.rotate(tilt, x, y);
        for (int i = 0; i < 15; i++) {
            float by = y - rad + rad * 2 * (i + rnd(r, 0f, 0.8f)) / 15f, t = rad * rnd(r, 0.02f, 0.11f);
            Paint b = fill(Theme.alpha(r.nextBoolean() ? p[0] : p[2], rnd(r, 0.12f, 0.34f)));
            b.setMaskFilter(new BlurMaskFilter(Math.max(1f, t * 0.35f), BlurMaskFilter.Blur.NORMAL));
            c.drawRect(x - rad * 1.2f, by - t, x + rad * 1.2f, by + t, b);
        }
        c.restore();
        Paint shade = new Paint(Paint.ANTI_ALIAS_FLAG);
        shade.setShader(new RadialGradient(x - rad * 0.55f, y - rad * 0.6f, rad * 1.95f,
                new int[]{0x55FFFFFF, 0x00000000, 0xB0000006, 0xF2000006}, new float[]{0f, 0.35f, 0.74f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(x, y, rad, shade);
        c.restore();
        ring(c, x, y, rad, tilt, p[0], false);
        c.drawCircle(w * 0.80f, h * 0.30f, m * 0.035f, moonPaint(w * 0.80f, h * 0.30f, m * 0.035f));
    }

    private static Paint moonPaint(float x, float y, float rad) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new RadialGradient(x - rad * 0.5f, y - rad * 0.5f, rad * 1.9f, new int[]{0xFFEDEBF2, 0xFF8E8C9C, 0xFF15151F}, null, Shader.TileMode.CLAMP));
        return p;
    }

    /** Metà dell'anello: quella dietro si disegna prima del pianeta, quella davanti dopo. */
    private static void ring(Canvas c, float x, float y, float rad, float tilt, int color, boolean back) {
        c.save();
        c.rotate(tilt, x, y);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        for (int i = 0; i < 9; i++) {
            float rx = rad * (1.32f + i * 0.055f), ry = rx * 0.20f;
            p.setStrokeWidth(rad * (i == 5 ? 0.006f : 0.030f));
            p.setColor(Theme.alpha(color, (back ? 0.34f : 0.72f) * (0.5f + 0.5f * (float) Math.sin(i * 1.7f + 0.8f)) + 0.05f));
            c.drawArc(new RectF(x - rx, y - ry, x + rx, y + ry), back ? 180 : 0, 180, false, p);
        }
        c.restore();
    }

    /** Città di notte: palazzi su più piani con le finestre accese e il cielo che schiarisce all'orizzonte. */
    private static void city(Canvas c, int w, int h, Random r) {
        c.drawRect(0, 0, w, h, down(0, h * 0.85f, 0xFF090B1E, 0xFF1C1D45, 0xFF4B3266, 0xFFB45A6E));
        float m = Math.min(w, h);
        stars(c, w, h * 0.42f, r, 70, m);
        for (int l = 0; l < 3; l++) {
            int wall = Theme.blend(0xFF3A2A58, 0xFF080A18, l / 2f);
            float x = -m * rnd(r, 0f, 0.08f), unit = m * (0.012f + 0.006f * l);
            while (x < w) {
                int cols = 4 + r.nextInt(5);
                float bw = unit * (cols * 2 + 1), bh = h * (rnd(r, 0.12f, 0.30f) + 0.10f * (2 - l)), top = h - bh;
                c.drawRect(x, top, x + bw, h, fill(wall));
                if (r.nextInt(3) == 0) c.drawRect(x + bw * 0.46f, top - bh * 0.13f, x + bw * 0.46f + Math.max(1f, unit * 0.28f), top, fill(wall)); // antenna
                float lit = rnd(r, 0.12f, 0.42f);
                for (float y = top + unit * 1.4f; y < h; y += unit * 2.1f) {
                    for (int i = 0; i < cols; i++) {
                        if (r.nextFloat() > lit) continue;
                        int col = r.nextInt(6) == 0 ? 0xFF9FD3E8 : r.nextInt(3) == 0 ? 0xFFFFE3AE : 0xFFFFC069;
                        c.drawRect(x + unit * (1 + i * 2), y, x + unit * (2 + i * 2), y + unit * 1.1f, fill(Theme.alpha(col, 0.35f + 0.22f * l)));
                    }
                }
                x += bw + (r.nextInt(3) == 0 ? unit * 2 : 0);
            }
            c.drawRect(0, h * 0.55f, w, h, down(h * 0.55f, h, 0x00000000, Theme.alpha(0xFFB45A6E, 0.12f * (2 - l))));
        }
        grain(c, w, h, 0.04f);
    }

    /** Sole rétro: sole a strisce sopra una griglia in prospettiva. */
    private static void retroSun(Canvas c, int w, int h, Random r) {
        float m = Math.min(w, h), hz = h * 0.63f, x = w / 2f, rad = m * 0.33f, y = hz - rad * 0.62f;
        c.drawRect(0, 0, w, hz, down(0, hz, 0xFF120B2B, 0xFF33124F, 0xFF8A2466));
        stars(c, w, hz * 0.7f, r, 90, m);
        c.drawRect(0, 0, w, hz, glow(x, y, rad * 2.2f, 0x66FF5C8A));
        Path sun = new Path();
        sun.addCircle(x, y, rad, Path.Direction.CW);
        for (int i = 0; i < 7; i++) {
            float sy = y - rad * 0.02f + i * rad * 0.155f, t = rad * (0.014f + 0.011f * i);
            Path cut = new Path();
            cut.addRect(x - rad, sy - t, x + rad, sy + t, Path.Direction.CW);
            sun.op(cut, Path.Op.DIFFERENCE);
        }
        c.save();
        c.clipRect(0, 0, w, hz);
        c.drawPath(sun, down(y - rad, y + rad, 0xFFFFE27A, 0xFFFF8A5C, 0xFFFF3D8B));
        c.restore();
        // due catene ai lati del sole: alte ai bordi, basse al centro, con un filo di luce sulla cresta
        for (int l = 0; l < 2; l++) {
            float[] prof = profile(r, 160, 1.5f + l, 6, 0.62f);
            for (int i = 0; i <= 160; i++) {
                float side = Math.abs(i / 160f - 0.5f) * 2f;
                prof[i] = (0.20f + 0.95f * side * side) * (0.75f + 0.55f * prof[i]);
            }
            Path ridge = ground(prof, w, Math.round(hz), hz, h * (0.118f - 0.040f * l));
            c.drawPath(ridge, down(hz - h * 0.11f, hz, l == 0 ? 0xFF4A1A5E : 0xFF2A0F45, l == 0 ? 0xFF2C1048 : 0xFF140826));
            Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
            edge.setStyle(Paint.Style.STROKE);
            edge.setStrokeWidth(Math.max(1f, m * 0.0030f));
            edge.setColor(Theme.alpha(l == 0 ? 0xFFFF6FB0 : 0xFFFF5CC8, l == 0 ? 0.55f : 0.85f));
            c.save();
            c.clipRect(0, 0, w, hz);
            c.drawPath(ridge, edge);
            c.restore();
        }
        c.drawRect(0, hz, w, h, down(hz, h, 0xFF2B0F48, 0xFF0C0620));
        Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        line.setStrokeWidth(Math.max(1f, m * 0.0032f));
        for (int i = 0; i <= 13; i++) {
            float k = (float) Math.pow(i / 13f, 2.1), ly = hz + (h - hz) * k;
            line.setColor(Theme.alpha(0xFFFF5CC8, 0.22f + 0.55f * k));
            c.drawLine(0, ly, w, ly, line);
        }
        line.setShader(new LinearGradient(0, hz, 0, h, 0x22FF5CC8, 0xBBFF5CC8, Shader.TileMode.CLAMP));
        for (int i = -14; i <= 14; i++) c.drawLine(x + i * w * 0.035f, hz, x + i * w * 0.30f, h, line);
    }

    /** Dune: creste morbide con un lato al sole e uno in ombra. */
    private static void dunes(Canvas c, int w, int h, Random r) {
        c.drawRect(0, 0, w, h, down(0, h * 0.6f, 0xFF7FA6C4, 0xFFD9C9BE, 0xFFF7DDBB));
        float m = Math.min(w, h);
        c.drawCircle(w * rnd(r, 0.25f, 0.75f), h * 0.27f, m * 0.075f, fill(0xFFFFF7E6));
        for (int i = 0; i < 5; i++) {
            float t = i / 4f, base = h * (0.48f + 0.12f * i), peak = w * rnd(r, 0.15f, 0.85f), amp = h * (0.05f + 0.02f * i);
            int sun = Theme.blend(0xFFF2C99A, 0xFFD08A4E, t), dark = Theme.blend(0xFFD9A47C, 0xFF7A4030, t);
            Path body = new Path();
            body.moveTo(-w * 0.1f, h);
            body.lineTo(-w * 0.1f, base + amp * 0.5f);
            body.cubicTo(peak * 0.45f, base + amp * 0.5f, peak * 0.75f, base - amp * 0.9f, peak, base - amp);
            body.cubicTo(peak + (w - peak) * 0.3f, base - amp * 0.7f, w * 0.85f, base + amp * 0.7f, w * 1.1f, base + amp * 0.4f);
            body.lineTo(w * 1.1f, h);
            body.close();
            c.drawPath(body, down(base - amp, base + h * 0.22f, sun, Theme.blend(sun, dark, 0.45f)));
            Path side = new Path(); // il versante in ombra scende dalla cresta con una curva a S
            side.moveTo(peak, base - amp);
            side.cubicTo(peak + w * 0.05f, base + amp * 0.2f, peak - w * 0.16f, base + amp * 1.3f, peak + w * 0.03f, base + h * 0.24f);
            side.lineTo(w * 1.1f, base + h * 0.24f);
            side.lineTo(w * 1.1f, base + amp * 0.4f);
            side.cubicTo(w * 0.85f, base + amp * 0.7f, peak + (w - peak) * 0.3f, base - amp * 0.7f, peak, base - amp);
            side.close();
            c.save();
            c.clipPath(body);
            c.drawPath(side, down(base - amp, base + h * 0.24f, dark, Theme.alpha(dark, 0f)));
            c.restore();
        }
        grain(c, w, h, 0.07f);
    }

    /** Vetro soffiato: sfere traslucide che sfumano una nell'altra. */
    private static void glass(Canvas c, int w, int h, Random r) {
        int[][] pal = {{0xFF101426, 0xFF5B7CFF, 0xFFFF7EB6, 0xFFFFC371}, {0xFF0D1F22, 0xFF3FD0B4, 0xFF6C8CFF, 0xFFE8F5A2}, {0xFF1C1024, 0xFFB57BFF, 0xFFFF6F61, 0xFFFFD36E}};
        int[] p = pal[r.nextInt(pal.length)];
        c.drawColor(p[0]);
        float m = Math.min(w, h);
        c.drawRect(0, 0, w, h, glow(w * 0.2f, h * 0.75f, m * 1.1f, Theme.alpha(p[1], 0.40f)));
        c.drawRect(0, 0, w, h, glow(w * 0.95f, h * 0.45f, m * 0.9f, Theme.alpha(p[2], 0.30f)));
        for (int i = 0; i < 6; i++) {
            float rad = m * (0.40f - i * 0.045f), x = w * rnd(r, 0.12f, 0.88f), y = h * (0.36f + 0.105f * i);
            int a = p[1 + i % 3], b = p[1 + (i + 1) % 3];
            Paint body = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
            body.setShader(new LinearGradient(x - rad * 0.7f, y - rad * 0.7f, x + rad * 0.7f, y + rad * 0.7f, Theme.alpha(a, 0.78f), Theme.alpha(b, 0.10f), Shader.TileMode.CLAMP));
            c.drawCircle(x, y, rad, body);
            Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
            rim.setStyle(Paint.Style.STROKE);
            rim.setStrokeWidth(Math.max(1f, m * 0.0035f));
            rim.setShader(new LinearGradient(x - rad, y - rad, x + rad, y + rad, 0xB3FFFFFF, 0x05FFFFFF, Shader.TileMode.CLAMP));
            c.drawCircle(x, y, rad, rim);
        }
        grain(c, w, h, 0.05f);
    }

    /** Bosco: abeti su più piani, sempre più chiari verso la nebbia. */
    private static void forest(Canvas c, int w, int h, Random r) {
        c.drawRect(0, 0, w, h, down(0, h * 0.8f, 0xFF9FB6B8, 0xFFCAD6D0, 0xFFE6E9DC));
        float m = Math.min(w, h);
        c.drawRect(0, 0, w, h, glow(w * rnd(r, 0.3f, 0.7f), h * 0.30f, m * 0.6f, 0x80FFFBEA));
        for (int l = 0; l < 5; l++) {
            float t = l / 4f, base = h * (0.52f + 0.115f * l), th = h * (0.075f + 0.045f * l);
            int col = Theme.blend(0xFFA9BDB8, 0xFF10261F, (float) Math.pow(t, 0.75));
            float[] prof = profile(r, 120, 0.8f, 3, 0.5f);
            Path all = ground(prof, w, h, base, h * 0.022f);
            for (float x = -m * 0.05f; x < w * 1.05f; x += th * rnd(r, 0.16f, 0.36f)) {
                float gy = base - prof[Math.max(0, Math.min(120, Math.round(x / w * 120)))] * h * 0.022f + th * 0.06f;
                pine(all, x, gy, th * rnd(r, 0.6f, 1.1f), r);
            }
            c.drawPath(all, down(base - th, base + h * 0.14f, col, Theme.blend(col, 0xFFDDE4DA, 0.55f * (1f - t))));
        }
        grain(c, w, h, 0.04f);
    }

    private static void pine(Path out, float x, float y, float th, Random r) {
        Path p = new Path();
        int n = 7;
        float half = th * rnd(r, 0.17f, 0.22f);
        p.moveTo(x, y - th);
        for (int i = 1; i <= n; i++) {
            float k = i / (float) n, yy = y - th * (1f - k * 0.94f), ww = half * (0.12f + 0.88f * k) * rnd(r, 0.86f, 1.1f);
            p.lineTo(x + ww, yy);
            p.lineTo(x + ww * 0.52f, yy - th * 0.018f);
        }
        p.lineTo(x + half * 0.1f, y);
        p.lineTo(x - half * 0.1f, y);
        for (int i = n; i >= 1; i--) {
            float k = i / (float) n, yy = y - th * (1f - k * 0.94f), ww = half * (0.12f + 0.88f * k) * rnd(r, 0.86f, 1.1f);
            p.lineTo(x - ww * 0.52f, yy - th * 0.018f);
            p.lineTo(x - ww, yy);
        }
        p.close();
        out.addPath(p);
    }

    /** Archi di luce: fili luminosi su nero pieno, per schermi AMOLED. */
    private static void lightArcs(Canvas c, int w, int h, Random r) {
        int[][] pal = {{0xFF4FC3FF, 0xFF8A6BFF, 0xFFFF5FA2}, {0xFF5CFFC9, 0xFF3EA8FF, 0xFF7A6BFF}, {0xFFFFC857, 0xFFFF6B4A, 0xFFD13D8C}};
        int[] p = pal[r.nextInt(pal.length)];
        c.drawColor(0xFF000000);
        float m = Math.min(w, h), cx = w * (r.nextBoolean() ? 1.05f : -0.05f), cy = h * 0.92f;
        for (int i = 0; i < 8; i++) {
            float rad = m * (0.32f + i * 0.135f), t = i / 7f;
            int col = t < 0.5f ? Theme.blend(p[0], p[1], t * 2f) : Theme.blend(p[1], p[2], t * 2f - 1f);
            float sweep = rnd(r, 50f, 120f), start = rnd(r, 180f, 300f);
            RectF o = new RectF(cx - rad, cy - rad, cx + rad, cy + rad);
            Paint soft = new Paint(Paint.ANTI_ALIAS_FLAG);
            soft.setStyle(Paint.Style.STROKE);
            soft.setStrokeCap(Paint.Cap.ROUND);
            soft.setStrokeWidth(m * 0.030f);
            soft.setColor(Theme.alpha(col, 0.42f));
            soft.setMaskFilter(new BlurMaskFilter(m * 0.030f, BlurMaskFilter.Blur.NORMAL));
            c.drawArc(o, start, sweep, false, soft);
            Paint core = new Paint(Paint.ANTI_ALIAS_FLAG);
            core.setStyle(Paint.Style.STROKE);
            core.setStrokeWidth(Math.max(1f, m * 0.0028f));
            core.setColor(Theme.alpha(col, 0.22f));
            c.drawArc(o, 0, 360, false, core);
            core.setStrokeCap(Paint.Cap.ROUND);
            core.setStrokeWidth(m * 0.0085f);
            core.setColor(Theme.blend(col, 0xFFFFFFFF, 0.55f));
            c.drawArc(o, start, sweep, false, core);
        }
    }

    /** Foglie: rami botanici stilizzati che entrano dagli angoli. */
    private static void leaves(Canvas c, int w, int h, Random r) {
        int[][] pal = {{0xFFF3EDE0, 0xFF6F8F72, 0xFF3F5E4B, 0xFFC98B6B}, {0xFF14231F, 0xFF4E8A72, 0xFF8FC1A0, 0xFFE0B07A}, {0xFFF6E4DC, 0xFFC27A6B, 0xFF7E4A4E, 0xFF8FA58C}};
        int[] p = pal[r.nextInt(pal.length)];
        float m = Math.min(w, h);
        c.drawColor(p[0]);
        c.drawCircle(w * rnd(r, 0.35f, 0.65f), h * 0.58f, m * 0.34f, fill(Theme.alpha(p[3], 0.35f)));
        branch(c, w * 1.04f, h * 1.02f, -118f, h * 0.62f, m, p[2], r);
        branch(c, -w * 0.04f, h * 1.0f, -66f, h * 0.50f, m, p[1], r);
        branch(c, w * 0.52f, h * 1.05f, -92f, h * 0.42f, m, Theme.blend(p[1], p[3], 0.55f), r);
        grain(c, w, h, 0.05f);
    }

    /** Ramo con foglie: usato anche dal gatto alla finestra. */
    static void branch(Canvas c, float x, float y, float deg, float len, float m, int col, Random r) {
        Paint stem = new Paint(Paint.ANTI_ALIAS_FLAG);
        stem.setStyle(Paint.Style.STROKE);
        stem.setStrokeCap(Paint.Cap.ROUND);
        stem.setStrokeWidth(m * 0.008f);
        stem.setColor(col);
        int n = 11;
        float bend = rnd(r, 16f, 34f) * (deg < -90 ? 1 : -1), px = x, py = y;
        for (int i = 1; i <= n; i++) {
            float k = i / (float) n, a = deg + bend * k;
            float nx = px + (float) Math.cos(Math.toRadians(a)) * len / n, ny = py + (float) Math.sin(Math.toRadians(a)) * len / n;
            c.drawLine(px, py, nx, ny, stem);
            float size = m * 0.30f * (1.05f - 0.65f * k);
            if (i > 1) {
                leaf(c, nx, ny, a - 48, size, col);
                leaf(c, nx, ny, a + 48, size, Theme.blend(col, 0xFF000000, 0.12f));
            }
            px = nx;
            py = ny;
        }
        leaf(c, px, py, deg + bend, m * 0.13f, col);
    }

    private static void leaf(Canvas c, float x, float y, float deg, float len, int col) {
        Path l = new Path();
        l.moveTo(0, 0);
        l.cubicTo(len * 0.25f, -len * 0.24f, len * 0.70f, -len * 0.20f, len, 0);
        l.cubicTo(len * 0.70f, len * 0.20f, len * 0.25f, len * 0.24f, 0, 0);
        l.close();
        Matrix t = new Matrix();
        t.setRotate(deg);
        t.postTranslate(x, y);
        l.transform(t);
        c.drawPath(l, fill(Theme.alpha(col, 0.94f)));
        Paint vein = new Paint(Paint.ANTI_ALIAS_FLAG);
        vein.setStrokeWidth(Math.max(1f, len * 0.012f));
        vein.setColor(Theme.alpha(0xFFFFFFFF, 0.22f));
        double a = Math.toRadians(deg);
        c.drawLine(x, y, x + (float) Math.cos(a) * len * 0.88f, y + (float) Math.sin(a) * len * 0.88f, vein);
    }

    private WallpaperArt() {}
}
