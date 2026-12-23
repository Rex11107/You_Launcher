package it.rex.youlauncher;

import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;

import java.util.Random;

/**
 * Sfondi dipinti e ritagliati, secondo la guida in STILE.md: luci calde e ombre che virano al blu, una sola luce,
 * forme grandi e asimmetriche tagliate dal bordo, dettagli raccolti in basso e zona alta calma per i widget.
 */
final class WallpaperPaint {
    /** Cielo, sole, poi sei fasce dalla più lontana alla più vicina: scendendo cambia la tinta, non solo la luce. */
    private static final int[][] LAND = {
            {0xFFF1E3CC, 0xFFFFFAEE, 0xFFF3CBB2, 0xFFE9A98F, 0xFFC4978F, 0xFF99977A, 0xFF67807A, 0xFF3A5A66},
            {0xFFD9E6E2, 0xFFFFF6DF, 0xFFB7D0CF, 0xFFD8C39B, 0xFFB79C78, 0xFF7F9079, 0xFF4B706F, 0xFF27475A},
            {0xFFF3DACB, 0xFFFFF2DD, 0xFFEFB49B, 0xFFD78882, 0xFFA66C86, 0xFF6F5883, 0xFF474670, 0xFF243054},
            {0xFF27304F, 0xFFF1DFBE, 0xFF3D476C, 0xFF6A5C84, 0xFF9A6A80, 0xFF56607C, 0xFF2D475C, 0xFF152532},
    };
    /** Ritagli pastello: fondo, poi quattro tinte. */
    private static final int[][] CUT = {
            {0xFFF8EFE2, 0xFFF1B49E, 0xFFB9D6D6, 0xFFEBDDB4, 0xFFE3A49A},
            {0xFFF1E9DD, 0xFFC9B8D6, 0xFFF0C38E, 0xFFA9C3B0, 0xFFD98F86},
            {0xFFE4ECE8, 0xFF7FA6AC, 0xFFF0CDB0, 0xFFD9DDB6, 0xFF40616F},
            {0xFF22364B, 0xFFDF6A5C, 0xFF4C6D92, 0xFFE9D7B8, 0xFF1A2A3B},
    };

    static void draw(int style, Canvas c, int w, int h, Random r) {
        // lo sfasamento evita che gli sfondi vicini nella griglia abbiano gli stessi colori
        switch (style) {
            case 1: hills(c, w, h, r, LAND[r.nextInt(LAND.length)]); break;
            case 2: tide(c, w, h, r, LAND[(r.nextInt(3) + 1) % 3]); break;
            case 10: paper(c, w, h, r, LAND[(r.nextInt(LAND.length) + 3) % LAND.length]); break;
            case 11: cuts(c, w, h, r, CUT[r.nextInt(CUT.length)]); break;
            case 12: ribbon(c, w, h, r); break;
            case 13: woodcut(c, w, h, r); break;
            case 26: lastLight(c, w, h, r); break;
            case 27: clearing(c, w, h, r); break;
            default: storm(c, w, h, r); break;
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

    private static Paint pen(int color, float width) {
        Paint p = fill(color);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(width);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        return p;
    }

    private static Paint down(float y0, float y1, int... colors) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        p.setShader(new LinearGradient(0, y0, 0, y1, colors, null, Shader.TileMode.CLAMP));
        return p;
    }

    /** Curva morbida che attraversa lo schermo passando per quote distribuite in larghezza. */
    private static Path line(float[] ys, float w) {
        Path p = new Path();
        int n = ys.length - 1;
        float s = w * 1.1f / n, x0 = -w * 0.05f;
        p.moveTo(x0, ys[0]);
        for (int i = 0; i < n; i++) {
            float a = ys[Math.max(0, i - 1)], b = ys[i], d = ys[i + 1], e = ys[Math.min(n, i + 2)];
            p.cubicTo(x0 + s * (i + 0.36f), b + (d - a) * 0.18f, x0 + s * (i + 0.64f), d - (e - b) * 0.18f, x0 + s * (i + 1), d);
        }
        return p;
    }

    private static Path land(float[] ys, float w, float h) {
        Path p = line(ys, w);
        p.lineTo(w * 1.05f, h * 1.02f);
        p.lineTo(-w * 0.05f, h * 1.02f);
        p.close();
        return p;
    }

    /**
     * Sei pendii che scendono tutti verso la stessa parte, ma con spessori diversi: la ripetizione regolare
     * (onde uguali, stessa distanza) è la prima cosa che fa sembrare finto un paesaggio.
     */
    private static float[][] slopes(Random r, float from, float to, float tilt, float h) {
        int n = 6;
        float dir = r.nextBoolean() ? 1 : -1, sum = 0;
        float[] gap = new float[n];
        for (int i = 0; i < n; i++) sum += gap[i] = rnd(r, 0.45f, 1.7f);
        float[][] out = new float[n][5];
        float y = from;
        for (int i = 0; i < n; i++) {
            float t = tilt * (0.35f + 0.9f * (float) Math.sin(Math.PI * (i + 0.6f) / n)) * dir, bow = rnd(r, -0.028f, 0.034f);
            for (int k = 0; k < 5; k++) {
                float u = k / 4f - 0.5f;
                out[i][k] = h * (y - t * u + bow * (1 - 4 * u * u) + rnd(r, -0.010f, 0.010f));
                if (i > 0) out[i][k] = Math.max(out[i][k], out[i - 1][k] + h * 0.018f);
            }
            y += (to - from) * gap[i] / sum;
        }
        return out;
    }

    /** Macchia di fronde: massa scura, poi pennellate dalla parte della luce (lx, ly). */
    private static void foliage(Canvas c, float x, float y, float rx, float ry, int dark, int mid, int lit, float lx, float ly, float dab, Random r) {
        Path mass = new Path();
        mass.addOval(new RectF(x - rx * 0.86f, y - ry * 0.84f, x + rx * 0.86f, y + ry * 0.9f), Path.Direction.CW);
        for (int i = 0; i < 15; i++) {
            double a = i * Math.PI * 2 / 15 + rnd(r, -0.2f, 0.2f);
            float q = Math.min(rx, ry) * rnd(r, 0.16f, 0.34f);
            mass.addCircle(x + rx * 0.82f * (float) Math.cos(a), y + ry * 0.80f * (float) Math.sin(a), q, Path.Direction.CW);
        }
        c.drawPath(mass, fill(dark));
        Paint p = fill(mid);
        int n = (int) Math.min(420, 1.5f * rx * ry / (dab * dab));
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < (pass == 0 ? n : n / 2); i++) {
                double a = r.nextFloat() * Math.PI * 2;
                float d = (float) Math.sqrt(r.nextFloat()), px = (float) Math.cos(a) * d, py = (float) Math.sin(a) * d;
                float side = px * lx + py * ly;                          // quanto guarda la luce
                if (side < (pass == 0 ? rnd(r, -0.35f, 0.25f) : rnd(r, 0.32f, 0.75f))) continue;
                p.setColor(Theme.blend(mid, lit, pass == 0 ? rnd(r, 0f, 0.35f) : rnd(r, 0.6f, 1f)));
                dab(c, x + px * rx, y + py * ry, dab * rnd(r, 0.6f, 1.3f), rnd(r, -50, 30), p);
            }
        }
    }

    /** Una pennellata corta. */
    private static void dab(Canvas c, float x, float y, float s, float deg, Paint p) {
        c.save();
        c.rotate(deg, x, y);
        c.drawOval(new RectF(x - s, y - s * 0.46f, x + s, y + s * 0.46f), p);
        c.restore();
    }

    /** Nuvola a tre toni: bordo in luce, corpo e pancia in ombra, con la stessa sagoma spostata. */
    private static void cloud(Canvas c, float x, float y, float cw, float ch, int lit, int body, int belly, float lx, float ly, Random r) {
        Path p = new Path();
        int n = 15;
        for (int i = 0; i < n; i++) {
            float u = i / (n - 1f), dome = (float) Math.pow(Math.sin(Math.PI * (0.06 + 0.88 * u)), 0.8) * (0.55f + 0.45f * (float) Math.sin(u * 5.3 + x));
            float q = ch * (0.13f + 0.20f * Math.abs(dome)) * rnd(r, 0.8f, 1.25f);
            p.addCircle(x + cw * (u - 0.5f), y - ch * 0.62f * Math.abs(dome), q, Path.Direction.CW);
            p.addCircle(x + cw * (u - 0.5f) + rnd(r, -0.02f, 0.02f) * cw, y - ch * 0.26f * Math.abs(dome), q * 0.95f, Path.Direction.CW);
            for (int k = 0; k < 3; k++)
                p.addCircle(x + cw * (u - 0.5f) + rnd(r, -1f, 1f) * q, y - ch * 0.62f * Math.abs(dome) - q * rnd(r, 0.3f, 0.95f), q * rnd(r, 0.18f, 0.4f), Path.Direction.CW);
        }
        p.addRoundRect(new RectF(x - cw * 0.56f, y - ch * 0.12f, x + cw * 0.56f, y + ch * 0.10f), ch * 0.1f, ch * 0.1f, Path.Direction.CW);
        c.drawPath(p, fill(lit));
        c.save();
        c.clipPath(p);
        c.translate(-lx * ch * 0.10f, -ly * ch * 0.10f);
        c.drawPath(p, fill(body));
        c.translate(-lx * ch * 0.16f, -ly * ch * 0.20f + ch * 0.12f);
        c.drawPath(p, fill(belly));
        c.restore();
    }

    /** Filo d'erba, largo in basso e a punta. */
    private static void blade(Canvas c, float x, float y, float len, float lean, float wide, Paint p) {
        Path b = new Path();
        b.moveTo(x - wide, y);
        b.quadTo(x - wide * 0.3f + lean * 0.25f, y - len * 0.6f, x + lean, y - len);
        b.quadTo(x + wide * 0.9f + lean * 0.25f, y - len * 0.5f, x + wide, y);
        b.close();
        c.drawPath(b, p);
    }

    // ---------- ritagli piatti ----------

    /** Colline: un grande sole mezzo nascosto e sei pendii in discesa. */
    private static void hills(Canvas c, int w, int h, Random r, int[] p) {
        c.drawColor(p[0]);
        float[][] s = slopes(r, rnd(r, 0.40f, 0.46f), 0.92f, 0.17f, h);
        float rad = w * rnd(r, 0.21f, 0.28f), sx = w * rnd(r, 0.28f, 0.72f);
        c.drawCircle(sx, s[0][2] - rad * rnd(r, 0.05f, 0.45f), rad, fill(p[1]));
        for (int i = 0; i < 6; i++) c.drawPath(land(s[i], w, h), fill(p[2 + i]));
        WallpaperArt.grain(c, w, h, 0.025f);
    }

    /** Onde pastello: correnti larghe che si stringono e si allargano, senza sole. */
    private static void tide(Canvas c, int w, int h, Random r, int[] p) {
        c.drawColor(p[0]);
        float[][] s = slopes(r, 0.17f, 0.86f, 0.30f, h);
        int[] order = {2, 0, 3, 4, 6, 7};
        for (int i = 0; i < 6; i++) {
            Path l = land(s[i], w, h);
            c.drawPath(l, fill(i == 1 ? Theme.blend(p[0], p[1], 0.5f) : p[order[i]]));
        }
        WallpaperArt.grain(c, w, h, 0.025f);
    }

    /** Carta: fogli tagliati a mano e sovrapposti, ognuno con la sua ombra sul foglio sotto. */
    private static void paper(Canvas c, int w, int h, Random r, int[] p) {
        c.drawColor(p[0]);
        float[][] s = slopes(r, 0.24f, 0.86f, -0.24f, h);
        for (int i = 0; i < 6; i++) {
            Path l = land(s[i], w, h);
            Paint sh = fill(Theme.alpha(Theme.blend(p[7], 0xFF101828, 0.4f), 0.34f));
            sh.setMaskFilter(new BlurMaskFilter(w * 0.022f, BlurMaskFilter.Blur.NORMAL));
            c.save();
            c.translate(w * 0.006f, -h * 0.006f);
            c.drawPath(l, sh);
            c.restore();
            c.drawPath(l, fill(p[2 + i]));
            c.drawPath(line(s[i], w), pen(Theme.alpha(0xFFFFF6E6, 0.30f), w * 0.0035f));   // il taglio prende luce
        }
        WallpaperArt.grain(c, w, h, 0.07f);
    }

    /** Ritagli: poche forme grandi, tagliate dal bordo, con molto vuoto in mezzo. */
    private static void cuts(Canvas c, int w, int h, Random r, int[] p) {
        c.drawColor(p[0]);
        c.save();
        if (r.nextBoolean()) c.scale(-1, 1, w / 2f, 0);
        float a = rnd(r, -0.04f, 0.04f), b = rnd(r, -0.05f, 0.05f);
        c.drawPath(CatArt.blob(-w * 0.1f, -h * 0.05f, w * (0.70f + a), -h * 0.04f, w * (0.46f + a), h * 0.13f, w * (0.40f + b), h * 0.26f, w * (0.50f + b), h * 0.39f,
                w * 0.36f, h * (0.445f + a), w * 0.12f, h * 0.41f, -w * 0.12f, h * 0.36f), fill(p[1]));
        c.drawPath(CatArt.blob(w * 1.12f, h * (0.22f + b), w * (0.86f + a), h * 0.29f, w * (0.76f + b), h * (0.40f + a), w * 0.84f, h * 0.51f, w * 1.0f, h * 0.60f, w * 1.15f, h * 0.62f), fill(p[3]));
        c.drawPath(CatArt.blob(-w * 0.12f, h * 0.70f, w * 0.16f, h * (0.715f + b), w * 0.42f, h * (0.67f + a), w * (0.66f + a), h * 0.60f, w * (0.78f + a), h * 0.66f,
                w * 0.77f, h * 0.84f, w * 0.80f, h * 1.05f, -w * 0.1f, h * 1.05f), fill(p[2]));
        c.drawPath(CatArt.blob(w * 1.1f, h * (0.80f + a), w * 0.90f, h * 0.83f, w * (0.60f + b), h * 0.90f, w * 0.44f, h * 1.0f, w * 0.5f, h * 1.1f, w * 1.1f, h * 1.1f), fill(p[4]));
        c.restore();
        WallpaperArt.grain(c, w, h, 0.03f);
    }

    /** Nastri: un fiume che attraversa il foglio, una macchia di colore vivo e un ramo inciso. */
    private static void ribbon(Canvas c, int w, int h, Random r) {
        int[][] all = {{0xFF20384C, 0xFF46708A, 0xFFE0705A, 0xFFEDE3CF}, {0xFFEFE6D6, 0xFFA9C2BC, 0xFFDD8A5E, 0xFF2F4A57}, {0xFF33304F, 0xFF6C6796, 0xFFE8A46C, 0xFFF0DFD3}, {0xFF1F3D3A, 0xFF4E7F73, 0xFFE3B455, 0xFFEFE9D2}};
        int[] p = all[r.nextInt(all.length)];
        c.drawColor(p[0]);
        c.save();
        if (r.nextBoolean()) c.scale(-1, 1, w / 2f, 0);
        float a = rnd(r, -0.05f, 0.05f);
        // le due rive non sono parallele: il fiume si apre verso chi guarda
        c.drawPath(CatArt.blob(w * 0.80f, h * 0.02f, w * 0.83f, h * 0.10f, w * (0.70f + a), h * 0.22f, w * 0.60f, h * 0.34f, w * (0.72f - a), h * 0.45f, w * (0.90f - a), h * 0.56f, w * 0.80f, h * 0.70f,
                w * 0.76f, h * 0.82f, w * 0.98f, h * 1.06f, w * 0.34f, h * 1.06f, w * 0.40f, h * 0.92f, w * (0.36f + a), h * 0.80f, w * 0.54f, h * 0.68f, w * (0.62f - a), h * 0.56f,
                w * 0.52f, h * 0.45f, w * (0.45f + a), h * 0.34f, w * 0.60f, h * 0.20f, w * 0.78f, h * 0.10f), fill(p[1]));
        c.drawPath(CatArt.blob(-w * 0.1f, -h * 0.06f, w * 0.98f, -h * 0.06f, w * 0.88f, h * 0.045f, w * 0.68f, h * 0.10f, w * (0.60f + a), h * 0.20f, w * 0.44f, h * 0.275f, w * 0.24f, h * 0.30f,
                w * 0.15f, h * (0.38f + a), w * 0.0f, h * 0.41f, -w * 0.14f, h * 0.36f), fill(p[2]));
        twig(c, w * 1.02f, h * 0.70f, -122, h * 0.36f, p[3], r);
        c.restore();
        WallpaperArt.grain(c, w, h, 0.04f);
    }

    /** Ramo con il tratto irregolare di un'incisione: foglie di misure diverse, non specchiate. */
    private static void twig(Canvas c, float x, float y, float deg, float len, int col, Random r) {
        int n = 9;
        Paint p = fill(col);
        for (int i = 0; i < n; i++) {
            float k = i / (float) n, a = deg + 26 * k + rnd(r, -5, 5), s = len / n;
            float nx = x + s * (float) Math.cos(Math.toRadians(a)), ny = y + s * (float) Math.sin(Math.toRadians(a));
            c.drawLine(x, y, nx, ny, pen(col, len * (0.019f - 0.012f * k)));
            x = nx;
            y = ny;
            if (i == 0) continue;
            float side = i % 2 == 0 ? 1 : -1, l = len * rnd(r, 0.15f, 0.25f) * (1.1f - 0.4f * k);
            petal(c, x, y, a + side * rnd(r, 34, 62), l, l * rnd(r, 0.13f, 0.21f), p, r);
            if (r.nextInt(3) == 0) petal(c, x, y, a - side * rnd(r, 30, 50), l * 0.55f, l * 0.10f, p, r);
        }
        petal(c, x, y, deg + 30, len * 0.17f, len * 0.026f, p, r);
    }

    private static void petal(Canvas c, float x, float y, float deg, float len, float wide, Paint p, Random r) {
        Path l = new Path();
        int n = 12;
        float bend = rnd(r, -0.16f, 0.16f) * len;
        for (int s = 0; s < 2; s++) for (int i = 0; i <= n; i++) {
            float k = s == 0 ? i / (float) n : 1 - i / (float) n;
            float t = 0.12f + (k < 0.18f ? 0 : (float) Math.sin(Math.PI * Math.pow((k - 0.18) / 0.82, 0.8)));
            float py = bend * k * k + (s == 0 ? -1 : 1) * wide * t * rnd(r, 0.88f, 1.1f);
            if (s + i == 0) l.moveTo(0, py);
            else l.lineTo(len * k, py);
        }
        l.close();
        c.save();
        c.translate(x, y);
        c.rotate(deg);
        c.drawPath(l, p);
        c.restore();
    }

    /** Mare: come una xilografia, onde a cresta con contorno a inchiostro, righe interne e spruzzi. */
    private static void woodcut(Canvas c, int w, int h, Random r) {
        int paper = 0xFFEBDCBF, ink = 0xFF1D3049, deep = 0xFF28507A, pale = 0xFF9DBFC2, foam = 0xFFF6EDD9;
        float hz = h * 0.47f;
        c.drawRect(0, 0, w, h, down(0, hz, 0xFFD9C49C, paper, paper, 0xFFB9B6A6));
        c.drawCircle(w * rnd(r, 0.55f, 0.72f), hz - w * rnd(r, 0.20f, 0.34f), w * 0.155f, fill(0xFFCB6149));
        for (int i = 0; i < 6; i++) {
            float k = i / 5f, amp = h * (0.010f + 0.062f * k * k), len = w * (0.24f + 0.62f * k), base = hz + (h - hz) * (0.02f + 0.80f * (float) Math.pow(k, 1.25));
            float ph = r.nextFloat(), skew = r.nextInt(2) == 0 ? 0.30f : 0.34f;
            float[] ys = new float[241];
            float[] tall = new float[12];
            for (int t = 0; t < tall.length; t++) tall[t] = rnd(r, 0.5f, 1.25f);
            for (int x = 0; x <= 240; x++) {
                float u = x / 240f * w * 1.1f / len + ph, f = u - (float) Math.floor(u);
                // salita lunga, cresta stretta, discesa ripida: non una sinusoide
                float v = f < 1 - skew ? (float) Math.pow(f / (1 - skew), 2.4) : (float) Math.pow((1 - f) / skew, 1.7);
                ys[x] = base - amp * v * tall[(int) u % 12] + amp * 0.10f * (float) Math.sin(u * 9);
            }
            for (int s = 0; s < 3; s++) for (int x = 1; x < 240; x++) ys[x] = (ys[x - 1] + 2 * ys[x] + ys[x + 1]) / 4f;   // il taglio della sgorbia arrotonda
            Path sea = poly(ys, w, h, 0, base, 0);
            c.drawPath(sea, fill(i % 2 == 0 ? pale : deep));
            c.save();
            c.clipPath(sea);
            for (int s = 1; s <= 4; s++) {
                float o = amp * (0.10f + 0.42f * s) + h * 0.006f * s;
                c.drawPath(poly(ys, w, h, o, base, 0.20f * s), fill(s % 2 == 1 ? Theme.blend(deep, ink, 0.15f * k) : i % 2 == 0 ? pale : Theme.blend(deep, pale, 0.45f)));
            }
            c.restore();
            // schiuma sulla cresta e spruzzi
            Paint f = fill(foam);
            for (int x = 1; x < 240; x++) {
                float up = (base - ys[x]) / amp;
                if (up < 0.42f) continue;
                float px = -w * 0.05f + x / 240f * w * 1.1f, q = w * (0.0035f + 0.012f * k) * up;
                if (x % 2 == 0) c.drawCircle(px, ys[x] + q * 0.55f, q * rnd(r, 0.7f, 1.15f), f);
                if (up > 0.62f && r.nextInt(3) == 0) c.drawCircle(px + rnd(r, -3, 5) * q, ys[x] - q * rnd(r, 1.5f, 6f), q * rnd(r, 0.12f, 0.34f), f);
            }
            Path top = new Path();
            for (int x = 0; x <= 240; x++) {
                float px = -w * 0.05f + x / 240f * w * 1.1f, up = Math.max(0, (base - ys[x]) / amp - 0.42f), y = ys[x] - w * 0.010f * k * up;
                if (x == 0) top.moveTo(px, y);
                else top.lineTo(px, y);
            }
            c.drawPath(top, pen(ink, w * (0.0018f + 0.0032f * k)));
        }
        WallpaperArt.grain(c, w, h, 0.06f);
    }

    /** Onda spostata in basso di off e spianata di flat (0-1): le righe interne si distendono con la profondità. */
    private static Path poly(float[] ys, float w, float h, float off, float base, float flat) {
        Path p = new Path();
        p.moveTo(-w * 0.05f, h * 1.02f);
        for (int x = 0; x < ys.length; x++) p.lineTo(-w * 0.05f + x / (ys.length - 1f) * w * 1.1f, ys[x] + (base - ys[x]) * flat + off);
        p.lineTo(w * 1.05f, h * 1.02f);
        p.close();
        return p;
    }

    // ---------- dipinti ----------

    /** Ultima luce: nuvole controluce, boschi, un canale che riflette il cielo e fiori in primo piano. */
    private static void lastLight(Canvas c, int w, int h, Random r) {
        float m = w, hz = h * 0.57f, lx = 0.75f, ly = -0.45f;
        c.drawRect(0, 0, w, hz + 2, down(0, hz, 0xFF4F8F96, 0xFF86B3A8, 0xFFF1D3B5, 0xFFF3AE86));
        int[] body = {0xFF6B7C90, 0xFF7E8798, 0xFFA08A93};
        for (int i = 0; i < 6; i++) {
            float k = i / 5f;
            cloud(c, w * ((i * 0.43f + 0.12f + rnd(r, -0.08f, 0.08f)) % 1.05f), h * (0.215f + 0.29f * k), m * rnd(r, 0.70f, 1.0f) * (1 - 0.35f * k), h * (0.115f - 0.075f * k),
                    Theme.blend(0xFFFFE6C8, 0xFFFFC49A, k), body[Math.min(2, i / 2)], Theme.blend(0xFF566A82, 0xFF8C7F92, k), lx, ly * (1 - k), r);
        }
        // colline lontane e boschi
        c.drawPath(land(new float[]{hz - h * 0.018f, hz - h * 0.040f, hz - h * 0.028f, hz - h * 0.050f, hz - h * 0.030f}, w, h), fill(0xFF76839A));
        for (int i = 0; i < 12; i++) foliage(c, w * (i / 11f + rnd(r, -0.03f, 0.03f)), hz - h * rnd(r, 0.002f, 0.012f), m * rnd(r, 0.07f, 0.11f), h * rnd(r, 0.016f, 0.026f), 0xFF33505C, 0xFF45646A, 0xFFB99B66, lx, ly, m * 0.008f, r);
        // campi: strisce di luce e ombra
        int[] fields = {0xFFC9A95F, 0xFF7F8E57, 0xFFDDB566, 0xFF567459, 0xFF7E9358, 0xFF35595A};
        float[][] s = slopes(r, 0.578f, 0.84f, 0.028f, h);
        for (int i = 0; i < 6; i++) c.drawPath(land(s[i], w, h), fill(fields[i]));
        // canale
        float a = rnd(r, -0.05f, 0.05f);
        Path canal = new Path();
        canal.moveTo(w * 0.66f, hz + h * 0.030f);
        canal.cubicTo(w * (0.44f + a), hz + h * 0.05f, w * 0.88f, hz + h * 0.09f, w * (0.60f + a), hz + h * 0.15f);
        canal.cubicTo(w * 0.40f, hz + h * 0.20f, w * 0.46f, h * 0.84f, w * 0.60f, h * 0.90f);
        canal.lineTo(w * 1.02f, h * 0.90f);
        canal.cubicTo(w * 0.70f, h * 0.82f, w * 0.66f, hz + h * 0.20f, w * (0.80f + a), hz + h * 0.15f);
        canal.cubicTo(w * 1.0f, hz + h * 0.09f, w * (0.52f + a), hz + h * 0.056f, w * 0.66f, hz + h * 0.030f);
        canal.close();
        c.drawPath(canal, down(hz, h * 0.9f, 0xFFF6C49C, 0xFFE9B9A0, 0xFF7E9AA0));
        c.save();
        c.clipPath(canal);
        for (int i = 0; i < 26; i++) {
            float k = r.nextFloat(), y = hz + (h * 0.9f - hz) * k, x = w * rnd(r, 0.4f, 0.95f);
            c.drawLine(x, y, x + m * rnd(r, 0.03f, 0.12f), y, pen(Theme.alpha(i % 2 == 0 ? 0xFF4F7480 : 0xFFFFE6C8, 0.5f), h * (0.0006f + 0.0014f * k)));
        }
        c.restore();
        // due alberi a mezza distanza, con l'ombra lunga
        for (float[] q : new float[][]{{0.20f, 0.655f, 0.115f}, {0.335f, 0.672f, 0.07f}, {0.90f, 0.640f, 0.085f}}) {
            float x = w * (q[0] + a * 0.4f), y = h * q[1], z = m * q[2];
            c.drawOval(new RectF(x - z * 2.3f, y - z * 0.13f, x + z * 0.35f, y + z * 0.17f), fill(0x7030504F));
            c.drawLine(x, y, x, y - z * 0.9f, pen(0xFF2B3D40, z * 0.14f));
            foliage(c, x, y - z * 1.35f, z, z * 0.95f, 0xFF264448, 0xFF3F6455, 0xFFE8BD6A, lx, ly, z * 0.10f, r);
        }
        meadow(c, w, h, r, h * 0.83f, 0xFF1B3638, 0xFF2F5548, 0xFFD9BE6B, new int[]{0xFFF08A5C, 0xFFF6D9A8, 0xFFE86F58});
        WallpaperArt.grain(c, w, h, 0.045f);
    }

    /** Erba alta in primo piano: scura alla base, con qualche filo in luce e i fiori raccolti a gruppi. */
    private static void meadow(Canvas c, int w, int h, Random r, float y, int dark, int mid, int lit, int[] flowers) {
        float side = r.nextBoolean() ? 1 : -1;
        c.drawPath(land(new float[]{y + h * (0.05f - 0.045f * side), y + h * 0.045f, y + h * 0.07f, y + h * 0.045f, y + h * (0.05f + 0.045f * side)}, w, h), fill(dark));
        for (int row = 0; row < 3; row++) {
            int col = row == 0 ? mid : row == 1 ? Theme.blend(mid, dark, 0.5f) : dark;
            for (int i = 0; i < 90; i++) {
                float u = r.nextFloat(), ground = y + h * (0.05f - 0.045f * side * (1 - 2 * u)) + h * 0.03f * row;
                float len = h * rnd(r, 0.035f, 0.095f) * (1 - 0.15f * row);
                boolean sun = row == 0 && r.nextInt(3) == 0;
                blade(c, w * u, ground + h * 0.05f, len + h * 0.03f, w * rnd(r, -0.05f, 0.08f), w * rnd(r, 0.003f, 0.0075f), fill(sun ? Theme.blend(mid, lit, rnd(r, 0.4f, 1f)) : Theme.blend(col, mid, r.nextFloat() * 0.3f)));
            }
        }
        for (int g = 0; g < 3; g++) {
            float gx = w * (side > 0 ? 0.10f + 0.20f * g : 0.90f - 0.20f * g), fy = y - h * 0.01f + h * 0.03f * g;
            for (int i = 0; i < 7 - g; i++) {
                float x = gx + w * rnd(r, -0.13f, 0.13f), t = fy + h * rnd(r, -0.03f, 0.05f), z = w * rnd(r, 0.012f, 0.026f);
                int col = flowers[(g + i / 3) % flowers.length];
                c.drawLine(x, t, x + w * rnd(r, -0.02f, 0.02f), t + h * 0.09f, pen(Theme.blend(mid, lit, 0.25f), w * 0.0035f));
                for (int k = 0; k < 5; k++) {
                    double a = Math.toRadians(-90 + (k - 2) * 38);
                    float px = x + z * 0.62f * (float) Math.cos(a), py = t + z * 0.45f * (float) Math.sin(a);
                    dab(c, px, py, z * 0.62f, (float) Math.toDegrees(a), fill(Theme.blend(col, k > 2 ? 0xFFFFF0CF : 0xFF8A3F52, k > 2 ? 0.28f : 0.16f)));
                }
                c.drawCircle(x, t, z * 0.17f, fill(0xFFFFE9B0));
            }
        }
    }

    /** Radura: bosco blu-verde in ombra, fasci di luce e un prato acceso solo dove arriva il sole. */
    private static void clearing(Canvas c, int w, int h, Random r) {
        float lx = -0.35f, ly = -0.9f, cx = w * rnd(r, 0.42f, 0.62f);
        c.drawRect(0, 0, w, h, down(0, h * 0.7f, 0xFF0F1F2B, 0xFF17333D, 0xFF24504F));
        int[][] tone = {{0xFF17333E, 0xFF22505A, 0xFF3F7F7C}, {0xFF132C35, 0xFF245048, 0xFF6FA05A}, {0xFF10252C, 0xFF1F4638, 0xFF85B255}};
        for (int l = 0; l < 3; l++) for (int i = 0; i < 9; i++) {
            float x = w * (i / 8f + rnd(r, -0.07f, 0.07f)), gap = 1 - Math.min(1, Math.abs(x - cx) / (w * 0.42f));   // al centro la luce entra
            float y = h * (0.16f + 0.155f * l + rnd(r, -0.03f, 0.03f)) + h * 0.05f * gap;
            foliage(c, x, y, w * rnd(r, 0.13f, 0.21f), h * rnd(r, 0.055f, 0.085f), tone[l][0], Theme.blend(tone[l][0], tone[l][1], 0.35f + 0.65f * gap), Theme.blend(tone[l][1], tone[l][2], gap), lx, ly, w * 0.013f, r);
        }
        // tronchi dietro, appena più chiari dell'ombra
        for (int i = 0; i < 6; i++) {
            float x = w * (0.05f + 0.18f * i + rnd(r, -0.03f, 0.03f));
            c.drawLine(x, h * 0.50f, x + w * rnd(r, -0.02f, 0.02f), h * 0.66f, pen(i % 2 == 0 ? 0xFF1B3B40 : 0xFF0F242B, w * rnd(r, 0.012f, 0.026f)));
        }
        // prato: la macchia chiara è una sola
        Path ground = land(new float[]{h * 0.655f, h * 0.632f, h * 0.640f, h * 0.622f, h * 0.645f}, w, h);
        c.drawPath(ground, down(h * 0.62f, h, 0xFF2C5F4C, 0xFF2F6A4C, 0xFF16363A));
        c.save();
        c.clipPath(ground);
        for (int i = 0; i < 5200; i++) {
            float x = w * rnd(r, -0.02f, 1.02f), y = h * (0.625f + 0.30f * (float) Math.pow(r.nextFloat(), 0.8)), k = (y / h - 0.625f) / 0.30f;
            float d = (float) Math.hypot((x - cx) / (w * (0.40f + 0.14f * k)), (y - h * 0.715f) / (h * 0.075f)), sun = Math.max(0, 1 - d * d * 0.75f) * rnd(r, 0.75f, 1.1f);
            int col = Theme.blend(Theme.blend(0xFF23564A, 0xFF1A4140, k), sun > 0.55f ? 0xFFC9D867 : 0xFF7FAE4E, Math.min(1, sun));
            float len = w * (0.010f + 0.030f * k) * rnd(r, 0.6f, 1.3f);
            c.drawLine(x, y, x + len * rnd(r, -0.5f, 0.6f), y - len, pen(Theme.alpha(col, 0.8f), w * (0.0028f + 0.0042f * k)));
        }
        c.restore();
        int[] bloom = {0xFFF6EBCB, 0xFFF0A35E, 0xFFE8D25A, 0xFFD98BB0};
        for (int g = 0; g < 16; g++) {
            float gx = cx + w * rnd(r, -0.42f, 0.42f), gy = h * rnd(r, 0.665f, 0.80f), z = w * (0.0035f + 0.03f * (gy / h - 0.65f));
            for (int i = 0; i < 9; i++) dab(c, gx + w * rnd(r, -0.07f, 0.07f), gy + h * rnd(r, -0.008f, 0.008f), z * rnd(r, 0.7f, 1.4f), 0, fill(bloom[g % 4]));
        }
        // fasci di luce, tutti dallo stesso punto in alto a sinistra
        for (int i = 0; i < 5; i++) {
            float x0 = w * (0.10f + 0.135f * i) + (cx - w * 0.52f), x1 = x0 + w * rnd(r, 0.12f, 0.17f), t = w * rnd(r, 0.02f, 0.055f);
            Path ray = new Path();
            ray.moveTo(x0, -h * 0.02f);
            ray.lineTo(x0 + t, -h * 0.02f);
            ray.lineTo(x1 + t * 2.6f, h * 0.76f);
            ray.lineTo(x1, h * 0.76f);
            ray.close();
            Paint p = down(0, h * 0.76f, 0x2ED6F0D8, 0x3DE6F2C0, 0x00E6F2C0);
            p.setMaskFilter(new BlurMaskFilter(w * 0.012f, BlurMaskFilter.Blur.NORMAL));
            c.drawPath(ray, p);
        }
        meadow(c, w, h, r, h * 0.86f, 0xFF0E272C, 0xFF1D4A40, 0xFF7FAE58, new int[]{0xFF9C74B8, 0xFFE8C95A, 0xFFF0EBD8});
        WallpaperArt.grain(c, w, h, 0.05f);
    }

    /** Temporale: cielo di piombo, acqua quasi nera, una riva ancora al sole e una vela. */
    private static void storm(Canvas c, int w, int h, Random r) {
        float hz = h * 0.60f, sx = w * rnd(r, 0.36f, 0.66f);
        c.drawRect(0, 0, w, hz + 2, down(0, hz, 0xFF191A20, 0xFF24252B, 0xFF5B5A55, 0xFF8B8470));
        // pioggia lontana
        for (int i = 0; i < 70; i++) {
            float x = w * r.nextFloat(), y = h * rnd(r, 0.30f, 0.40f);
            c.drawLine(x, y, x - w * 0.015f, hz, pen(Theme.alpha(i % 3 == 0 ? 0xFFB5AC92 : 0xFF33343A, 0.10f), w * rnd(r, 0.004f, 0.02f)));
        }
        // il fronte: nuvole basse e pesanti, col bordo inferiore rotto
        for (int l = 0; l < 3; l++) {
            int col = Theme.blend(0xFF3A3A3F, 0xFF17181E, l / 2f);
            Path front = new Path();
            front.addRect(-w * 0.1f, -h * 0.1f, w * 1.1f, h * (0.335f - 0.085f * l), Path.Direction.CW);
            for (int i = 0; i < 26; i++) {
                float q = w * rnd(r, 0.03f, 0.095f), x = w * (i / 25f), sway = (float) Math.sin(i * 0.42f + l * 1.9f) * h * 0.022f;
                front.addOval(new RectF(x - q * 1.7f, h * (0.335f - 0.085f * l) + sway - q * 0.75f, x + q * 1.7f, h * (0.335f - 0.085f * l) + sway + q * 0.75f), Path.Direction.CW);
            }
            Paint f = fill(col);
            f.setMaskFilter(new BlurMaskFilter(w * 0.012f, BlurMaskFilter.Blur.NORMAL));
            c.drawPath(front, f);
        }
        c.drawPath(land(new float[]{hz - h * 0.012f, hz - h * 0.026f, hz - h * 0.020f, hz - h * 0.030f, hz - h * 0.010f}, w, h), fill(0xFF26282C));
        c.drawRect(0, hz, w, h, down(hz, h, 0xFF22242B, 0xFF12131A, 0xFF0C0D13));
        // lingue di terra illuminate
        float side = r.nextBoolean() ? 1 : -1;
        c.save();
        if (side < 0) c.scale(-1, 1, w / 2f, 0);
        spit(c, -w * 0.05f, hz + h * 0.018f, w * 0.44f, h * 0.022f, 0xFF6F7440, 0xFFC9A152);
        spit(c, w * 1.05f, hz + h * 0.060f, -w * 0.52f, h * 0.034f, 0xFF7F8A44, 0xFFDDB45C);
        // vela e riflesso
        float y = hz + h * 0.012f, z = h * 0.040f;
        Path sail = new Path();
        sail.moveTo(sx, y - z);
        sail.quadTo(sx + z * 0.30f, y - z * 0.45f, sx + z * 0.36f, y - z * 0.06f);
        sail.lineTo(sx - z * 0.10f, y - z * 0.06f);
        sail.close();
        c.drawPath(sail, fill(0xFFF3EEDC));
        c.drawLine(sx - z * 0.16f, y, sx + z * 0.38f, y, pen(0xFF17161A, z * 0.07f));
        for (int i = 0; i < 6; i++) c.drawLine(sx - z * 0.05f + rnd(r, -2, 2), y + z * (0.16f + 0.13f * i), sx + z * (0.32f - 0.04f * i), y + z * (0.16f + 0.13f * i), pen(Theme.alpha(0xFFF3EEDC, 0.34f - 0.05f * i), z * 0.035f));
        // riva in primo piano: ocra, sassi ed erba secca
        float[] shore = {h * 0.845f, h * 0.872f, h * 0.882f, h * 0.900f, h * 0.925f};
        c.drawPath(land(shore, w, h), down(h * 0.845f, h, 0xFFCFA45A, 0xFF9A7338, 0xFF3A2B1E));
        for (int i = 0; i < 260; i++) {
            float u = r.nextFloat(), yy = h * (0.862f + 0.07f * u + 0.09f * r.nextFloat());
            dab(c, w * u, yy, w * rnd(r, 0.006f, 0.022f), rnd(r, -8, 8), fill(Theme.alpha(i % 3 == 0 ? 0xFFEBC77C : 0xFF7A5A30, 0.45f)));
        }
        float heap = rnd(r, 0.10f, 0.30f);
        for (int i = 0; i < 9; i++) {
            // un mucchio da una parte, due sassi isolati dall'altra
            float x = w * (i < 6 ? heap + rnd(r, -0.16f, 0.16f) : rnd(r, 0.55f, 0.98f)), q = w * (i == 0 ? 0.095f : rnd(r, 0.012f, 0.045f)), yy = h * (0.866f + 0.062f * (x / w)) + h * (i == 0 ? 0f : rnd(r, 0f, 0.034f));
            Path st = CatArt.blob(x - q, yy + q * 0.35f, x - q * 0.75f, yy - q * 0.25f, x - q * 0.1f, yy - q * 0.55f, x + q * 0.7f, yy - q * 0.3f, x + q, yy + q * 0.35f, x, yy + q * 0.5f);
            c.drawPath(st, fill(0xFF5B4630));
            c.save();
            c.clipPath(st);
            c.translate(-q * 0.18f, -q * 0.26f);
            c.drawPath(st, fill(0xFFD9B47A));
            c.restore();
        }
        for (int g = 0; g < 7; g++) {
            float x = w * (g < 4 ? heap + rnd(r, -0.20f, 0.26f) : rnd(r, 0.5f, 1f)), yy = h * (0.89f + 0.05f * (x / w) + rnd(r, 0f, 0.05f));
            for (int i = 0; i < 13; i++) blade(c, x + w * rnd(r, -0.02f, 0.02f), yy + h * 0.012f, h * rnd(r, 0.018f, 0.042f), w * rnd(r, -0.05f, 0.05f), w * 0.0035f, fill(i % 3 == 0 ? 0xFFE0C069 : i % 3 == 1 ? 0xFF7E7A34 : 0xFF46431F));
        }
        c.restore();
        WallpaperArt.grain(c, w, h, 0.05f);
    }

    /** Lingua di terra che entra nell'acqua: erba sopra, sabbia al bordo. */
    private static void spit(Canvas c, float x, float y, float len, float t, int grass, int sand) {
        Path p = new Path();
        p.moveTo(x, y - t * 0.7f);
        p.cubicTo(x + len * 0.35f, y - t * 0.8f, x + len * 0.7f, y - t * 0.1f, x + len, y);
        p.cubicTo(x + len * 0.7f, y + t * 0.35f, x + len * 0.4f, y + t * 0.55f, x, y + t);
        p.close();
        c.drawPath(p, fill(sand));
        c.save();
        c.clipPath(p);
        c.translate(-len * 0.05f, -t * 0.30f);
        c.drawPath(p, fill(grass));
        c.restore();
    }
}
