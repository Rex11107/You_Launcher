package it.rex.youlauncher;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

/**
 * Il gatto degli sfondi "Finestra": tutto in vettoriale, in unità in cui la larghezza dello schermo vale 100.
 * L'origine è il punto del davanzale su cui sta il gatto; y negativa = verso l'alto.
 */
final class CatArt {
    static final int SLEEP = 0, WAKE = 1, STRETCH = 2, GROOM = 3, WATCH = 4, EAT = 5, NAP = 6, PLAY = 7, REST = 8;

    /** Cosa fa il gatto a quest'ora (0-24). */
    static int pose(float h) {
        if (h < 5f) return SLEEP;
        if (h < 7f) return WAKE;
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

    /** Colori del pelo: base, scuro (strisce), chiaro (muso e petto), occhi. */
    private final int base, dark, light, iris;
    private final Paint f = new Paint(Paint.ANTI_ALIAS_FLAG), s = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    /** Colore della luce nella stanza, da moltiplicare; e quanto è buio (pupille larghe). */
    int tint = 0xFFFFFFFF;
    float night;

    CatArt(boolean ginger) {
        base = ginger ? 0xFFE39A52 : 0xFF8C93A0;
        dark = ginger ? 0xFFB9672C : 0xFF555C6B;
        light = ginger ? 0xFFFBE9D2 : 0xFFEDEFF3;
        iris = ginger ? 0xFF8CBF5A : 0xFFF0C04A;
        s.setStyle(Paint.Style.STROKE);
        s.setStrokeCap(Paint.Cap.ROUND);
        s.setStrokeJoin(Paint.Join.ROUND);
    }

    // ---------- strumenti ----------

    static int mul(int c, int t) {
        return (c & 0xFF000000) | (((c >> 16 & 255) * (t >> 16 & 255) / 255) << 16) | (((c >> 8 & 255) * (t >> 8 & 255) / 255) << 8) | ((c & 255) * (t & 255) / 255);
    }

    private Paint fill(int c) {
        f.setColor(mul(c, tint));
        return f;
    }

    private Paint line(int c, float w) {
        s.setColor(mul(c, tint));
        s.setStrokeWidth(w);
        return s;
    }

    /** Sagoma morbida e chiusa che passa per i punti dati (x, y alternati). */
    static Path blob(float... p) {
        Path out = new Path();
        int n = p.length / 2;
        out.moveTo(p[0], p[1]);
        for (int i = 0; i < n; i++) {
            int a = (i + n - 1) % n, b = i, c = (i + 1) % n, d = (i + 2) % n;
            out.cubicTo(p[b * 2] + (p[c * 2] - p[a * 2]) / 6f, p[b * 2 + 1] + (p[c * 2 + 1] - p[a * 2 + 1]) / 6f,
                    p[c * 2] - (p[d * 2] - p[b * 2]) / 6f, p[c * 2 + 1] - (p[d * 2 + 1] - p[b * 2 + 1]) / 6f, p[c * 2], p[c * 2 + 1]);
        }
        out.close();
        return out;
    }

    private void oval(Canvas c, float x, float y, float rx, float ry, int col) {
        r.set(x - rx, y - ry, x + rx, y + ry);
        c.drawOval(r, fill(col));
    }

    private void limb(Canvas c, float x1, float y1, float cx, float cy, float x2, float y2, float w, int col) {
        Path p = new Path();
        p.moveTo(x1, y1);
        p.quadTo(cx, cy, x2, y2);
        c.drawPath(p, line(col, w));
    }

    /** Coda: base, due punti di controllo e punta; l'estremità è scura. */
    private void tail(Canvas c, float x, float y, float ax, float ay, float bx, float by, float ex, float ey, float w) {
        Path p = new Path();
        p.moveTo(x, y);
        p.cubicTo(ax, ay, bx, by, ex, ey);
        c.drawPath(p, line(base, w));
        android.graphics.PathMeasure m = new android.graphics.PathMeasure(p, false);
        float len = m.getLength();
        for (float k : new float[]{0.42f, 0.58f, 0.73f}) {      // anelli
            Path q = new Path();
            m.getSegment(len * k, len * (k + 0.045f), q, true);
            s.setStrokeCap(Paint.Cap.BUTT);
            c.drawPath(q, line(dark, w * 0.98f));
            s.setStrokeCap(Paint.Cap.ROUND);
        }
        Path tip = new Path();
        m.getSegment(len * 0.88f, len, tip, true);
        c.drawPath(tip, line(dark, w * 0.98f));
    }

    private void shadow(Canvas c, float x, float w) {
        r.set(x - w, -1.1f, x + w, 1.5f);
        f.setColor(0x33000000);
        c.drawOval(r, f);
    }

    // ---------- testa ----------

    /**
     * Testa di fronte. open: occhi da 0 (chiusi) a 1; look: sguardo da -1 a 1; yawn: sbadiglio; ear: scatto di un orecchio;
     * tongue: linguetta fuori.
     */
    private void face(Canvas c, float x, float y, float deg, float open, float look, float lookY, float yawn, float ear, boolean tongue) {
        c.save();
        c.translate(x, y);
        c.rotate(deg);
        ears(c, ear, 0xFFE9A6A0);
        c.drawPath(blob(0, -7.6f, 5.4f, -6.3f, 8.8f, -1f, 7.9f, 3.6f, 4.2f, 6.6f, 0, 7.2f, -4.2f, 6.6f, -7.9f, 3.6f, -8.8f, -1f, -5.4f, -6.3f), fill(base));
        // strisce sulla fronte e sulle guance
        c.drawLine(0, -6.9f, 0, -3.9f, line(dark, 1f));
        c.drawLine(2.5f, -6.4f, 2.1f, -4.2f, line(dark, 0.9f));
        c.drawLine(-2.5f, -6.4f, -2.1f, -4.2f, line(dark, 0.9f));
        for (int k = -1; k <= 1; k += 2) {
            c.drawLine(k * 8.4f, 0.3f, k * 6.3f, 0.7f, line(dark, 0.8f));
            c.drawLine(k * 7.9f, 2.6f, k * 6.0f, 2.4f, line(dark, 0.8f));
        }
        oval(c, 0, 5.1f, 2.5f, 1.9f, light);
        oval(c, -1.9f, 3.5f, 2.7f, 2.1f, light);
        oval(c, 1.9f, 3.5f, 2.7f, 2.1f, light);
        if (yawn > 0.05f) {
            oval(c, 0, 4.7f + yawn * 0.7f, 1.5f + 0.7f * yawn, 0.5f + 2.3f * yawn, 0xFF7A2F35);
            oval(c, 0, 5.4f + yawn * 1.5f, 1.2f, 0.4f + 0.9f * yawn, 0xFFEE8F8F);
        } else {
            limb(c, 0, 2.7f, 0, 4.3f, -1.7f, 4.2f, 0.32f, 0xFF6B4238);
            limb(c, 0, 2.7f, 0, 4.3f, 1.7f, 4.2f, 0.32f, 0xFF6B4238);
            if (tongue) oval(c, 0.2f, 5.0f, 0.95f, 1.15f, 0xFFEE8F8F);
        }
        c.drawPath(blob(-1.05f, 1.5f, 0, 1.25f, 1.05f, 1.5f, 0, 2.75f), fill(0xFFD9807F));
        float e = Math.max(0f, open - yawn);
        for (int k = -1; k <= 1; k += 2) {
            float ex = k * 3.75f;
            if (e < 0.14f) {
                limb(c, ex - 1.6f, -0.3f, ex, 0.95f, ex + 1.6f, -0.3f, 0.55f, 0xFF4A3029);
                continue;
            }
            float ry = 2.05f * e;
            c.save();
            r.set(ex - 1.85f, -0.4f - ry, ex + 1.85f, -0.4f + ry);
            Path lid = new Path();
            lid.addOval(r, Path.Direction.CW);
            c.clipPath(lid);
            oval(c, ex, -0.4f, 1.95f, 2.05f, iris);
            oval(c, ex + look * 0.55f, -0.4f + lookY * 0.5f, 0.42f + 0.85f * night, 1.65f, 0xFF1B1513);
            oval(c, ex + look * 0.55f + 0.55f, -1.15f, 0.42f, 0.42f, 0xFFFFFFFF);
            c.restore();
            r.set(ex - 1.85f, -0.4f - ry, ex + 1.85f, -0.4f + ry);
            c.drawArc(r, 195, 150, false, line(0xFF4A3029, 0.42f));
        }
        for (int k = -1; k <= 1; k += 2) for (int i = 0; i < 3; i++) {
            limb(c, k * 4.1f, 3.2f + i * 0.55f, k * 7.5f, 2.3f + i * 1.0f, k * 10.6f, 2.0f + i * 1.7f, 0.2f, 0xCCFFFFFF);
        }
        c.restore();
    }

    private void ears(Canvas c, float twitch, int inner) {
        for (int k = -1; k <= 1; k += 2) {
            c.save();
            c.scale(k, 1);
            if (k == 1) c.rotate(twitch * 16f, 5f, -5f);
            Path e = new Path();
            e.moveTo(1.6f, -6.4f);
            e.quadTo(4.2f, -10.4f, 6.2f, -12.4f);
            e.quadTo(7.1f, -13.0f, 7.5f, -11.8f);
            e.quadTo(8.9f, -6.6f, 8.5f, -1.6f);
            e.close();
            c.drawPath(e, fill(base));
            Path in = new Path();
            in.moveTo(3.4f, -6.9f);
            in.quadTo(5.2f, -9.6f, 6.5f, -10.9f);
            in.quadTo(7.6f, -7.2f, 7.4f, -4.2f);
            in.close();
            c.drawPath(in, fill(inner));
            c.restore();
        }
    }

    /** Testa vista da dietro, girata un po' verso turn (-1..1). */
    private void nape(Canvas c, float x, float y, float turn, float ear) {
        c.save();
        c.translate(x + turn * 1.3f, y);
        c.rotate(turn * 7f);
        ears(c, ear, Theme.blend(base, dark, 0.45f));
        c.drawPath(blob(0, -7.6f, 5.4f, -6.3f, 8.8f, -1f, 7.9f, 3.6f, 4.2f, 6.6f, 0, 7.2f, -4.2f, 6.6f, -7.9f, 3.6f, -8.8f, -1f, -5.4f, -6.3f), fill(base));
        c.translate(turn * 1.4f, 0);
        c.drawLine(0, -6.6f, 0, 3.4f, line(dark, 1.3f));
        for (int k = -1; k <= 1; k += 2) {
            limb(c, k * 2.6f, -6.0f, k * 3.4f, -2.5f, k * 2.5f, 1.4f, 1.0f, dark);
            limb(c, k * 5.4f, -3.6f, k * 6.0f, -1f, k * 5.0f, 1.6f, 0.9f, dark);
        }
        c.restore();
    }

    // ---------- pose ----------

    /** gx: dove guarda (-1 sinistra, 1 destra); poke: 1 appena toccato, poi scende a 0. */
    void draw(Canvas c, int pose, float t, float hour, float gx, float poke) {
        float breath = (float) Math.sin(t * 1.5f);
        float blink = (t % 5.3f) < 0.16f || (t % 8.9f) < 0.14f ? 0.05f : 1f;
        float ear = twitch(t, 6.7f) + (poke > 0 ? (float) Math.sin(t * 22f) * poke : 0f);
        switch (pose) {
            case SLEEP: curled(c, t, 0f, 0f, breath, ear, poke); break;
            case WAKE: {
                float k = Math.min(1f, Math.max(0f, (hour - 5f) / 1.7f));      // si sveglia poco alla volta
                float yawn = k > 0.35f ? bump(t % 11f, 4f, 2.6f) : 0f;
                float doze = 0.5f + 0.5f * (float) Math.sin(t * 0.45f);
                curled(c, t, k, Math.min(blink, 0.10f + k * (0.35f + 0.55f * doze)), breath, ear, Math.max(poke, 0f) + yawn * 0f);
                break;
            }
            case STRETCH: stretch(c, t, ear); break;
            case GROOM: groom(c, t, breath, ear); break;
            case EAT: eat(c, t, blink, ear); break;
            case NAP: loaf(c, t, poke > 0 ? 0.7f : 0f, 0, breath, ear, true); break;
            case PLAY: play(c, t, blink, ear); break;
            case REST: loaf(c, t, Math.min(blink, 0.78f + 0.22f * (float) Math.sin(t * 0.3f)), (float) Math.sin(t * 0.23f) * 0.9f, breath, ear, false); break;
            default: watch(c, t, gx, breath, ear); break;
        }
        if (poke > 0) hearts(c, pose, t, poke);
    }

    /** Uno scatto breve ogni tanto. */
    private static float twitch(float t, float every) {
        float k = t % every;
        return k < 0.5f ? (float) Math.sin(k * 25f) * (0.5f - k) * 2f : 0f;
    }

    private static float bump(float x, float from, float len) {
        float k = (x - from) / len;
        return k <= 0 || k >= 1 ? 0f : (float) Math.sin(Math.PI * k);
    }

    /** Acciambellato; up = 1: testa alta. */
    private void curled(Canvas c, float t, float up, float open, float breath, float ear, float poke) {
        if (poke > 0) open = Math.max(open, poke);
        shadow(c, 0, 19);
        float b = 0.35f * breath;
        Path body = blob(-16.5f, -3.2f, -13.5f, -9.4f - b, -5.5f, -13.6f - b, 4.5f, -14f - b, 13.2f, -10.6f - b, 17.2f, -4.6f, 15.2f, -0.4f, 5f, 0.4f, -8f, 0.4f, -15f, -0.2f);
        c.drawPath(body, fill(base));
        c.save();
        c.clipPath(body);
        for (int i = 0; i < 5; i++) {
            float x = -5.5f + i * 5f;
            limb(c, x, -15f, x + 2.6f, -11.5f, x + 1.6f, -8.2f + i * 0.5f, 1.5f, dark);
        }
        c.restore();
        limb(c, 9f, -8f, 15.5f, -5.4f, 11.5f, -1.2f, 0.45f, Theme.blend(base, dark, 0.6f)); // coscia
        float hy = -5.6f - 8.2f * up, hx = -9.5f + 1.2f * up;
        if (up > 0.2f) limb(c, -5f, -7f, -8f, -9f, hx + 0.6f, hy + 3f, 9.5f, base);
        float yawn = up > 0.35f ? bump(t % 11f, 4f, 2.6f) : 0f;
        tail(c, 15.5f, -3f, 17f, 3f, 6f, 3.4f, -4.5f + 0.5f * (float) Math.sin(t * 0.8f), 0.1f, 4.1f);
        face(c, hx, hy + b * 0.4f, -14f * (1f - up) - 7f * yawn, open, 0.3f * up, 0, yawn, ear, false);
        if (up < 0.6f) {                                                     // una zampa sotto il mento
            oval(c, -5.6f, -0.3f, 3.2f, 1.7f, light);
        }
        if (open < 0.05f) dream(c, t, hx);
    }

    /** Le "z" del sonno che salgono piano. */
    private void dream(Canvas c, float t, float x) {
        for (int i = 0; i < 3; i++) {
            float k = ((t * 0.16f) + i / 3f) % 1f, sz = 1.2f + 1.7f * k, zx = x - 6.5f - 5f * k + (float) Math.sin(k * 7f), zy = -14f - 15f * k;
            Path z = new Path();
            z.moveTo(zx, zy);
            z.lineTo(zx + sz, zy);
            z.lineTo(zx, zy + sz);
            z.lineTo(zx + sz, zy + sz);
            s.setStrokeWidth(0.42f);
            s.setColor(Theme.alpha(0xFFFFFFFF, 0.75f * (float) Math.sin(Math.PI * k)));
            c.drawPath(z, s);
        }
    }

    private void stretch(Canvas c, float t, float ear) {
        shadow(c, -2, 20);
        float k = 0.5f + 0.5f * (float) Math.sin(t * 0.7f), dip = 1.6f * k;
        int back = Theme.blend(base, dark, 0.22f);
        limb(c, 10.5f, -11f, 9f, -6f, 11f, -1.1f, 4.2f, back);
        limb(c, -8f, -6f, -15f, -3.6f, -20.5f, -1.2f, 3.6f, back);
        tail(c, 14.5f, -17.5f, 21f, -21f, 14f, -29f, 19f + 2.4f * (float) Math.sin(t * 1.6f), -35f, 3.4f);
        Path body = blob(16.6f, -13f, 14.6f, -19.4f, 9f, -21.6f, 2f, -18.2f + dip * 0.6f, -5f, -11.4f + dip, -11.4f, -8.6f + dip, -13.8f, -4.6f, -9.4f, -2.6f, -1f, -5f, 7f, -7.4f, 12.6f, -8f);
        c.drawPath(body, fill(base));
        c.save();
        c.clipPath(body);
        for (int i = 0; i < 6; i++) {
            float x = -5f + i * 3.7f, y = -10f - i * 2.4f;
            limb(c, x, y - 6f, x + 1.8f, y, x + 1.4f, y + 3.4f, 1.4f, dark);
        }
        c.restore();
        limb(c, 13.8f, -11.5f, 15.2f, -6f, 14.6f, -1.2f, 4.8f, base);
        oval(c, 13.8f, -0.9f, 3.2f, 1.5f, light);
        limb(c, -9.4f, -5f, -16f, -2.4f, -22.5f, -1.2f, 3.9f, base);
        oval(c, -23f, -1.0f, 2.8f, 1.5f, light);
        face(c, -14.2f, -11.4f + dip, -6f - 5f * k, 0f, 0, 0, bump(t % 9f, 2f, 3f), ear, false);
    }

    private Path sitting(float b) {
        return blob(0, -24.6f - b, 5.2f, -22.8f - b, 7.4f, -16f, 10.2f, -7.6f, 9.8f, -1.4f, 5f, 0.3f, 0, 0.4f, -5f, 0.3f, -9.8f, -1.4f, -10.2f, -7.6f, -7.4f, -16f, -5.2f, -22.8f - b);
    }

    private void groom(Canvas c, float t, float breath, float ear) {
        shadow(c, 1, 13);
        float b = 0.3f * breath;
        // a cicli: lecca la zampa, poi se la passa sul muso
        float cyc = t % 9f, lick = (float) Math.sin(t * 5.2f);
        boolean wash = cyc > 5.6f;
        Path body = sitting(b);
        c.drawPath(body, fill(base));
        c.save();
        c.clipPath(body);
        for (int k = -1; k <= 1; k += 2) for (int i = 0; i < 3; i++) limb(c, k * 11f, -13f + i * 4.2f, k * 8f, -12f + i * 4.2f, k * 6.4f, -13.4f + i * 4.2f, 1.3f, dark);
        c.restore();
        c.drawPath(blob(0, -22f, 3.6f, -18f, 3.4f, -11f, 0, -6.4f, -3.4f, -11f, -3.6f, -18f), fill(light));
        limb(c, -2.8f, -13f, -3.4f, -6f, -3f, -1.6f, 4.2f, base);
        oval(c, -3f, -0.9f, 2.7f, 1.6f, light);
        tail(c, 8.6f, -3f, 17f, -1.6f, 12f, 3.2f, 1.5f, 0.6f, 3.5f);
        float tilt = wash ? -13f + 3f * lick : 9f + 1.5f * lick;
        face(c, wash ? 0.6f : 0f, -28.4f - b, tilt, wash ? 0f : 0.1f, 0, 0, 0, ear, !wash && lick > 0);
        float px = wash ? 4.6f + 1.2f * lick : 3.0f, py = wash ? -29.5f + 2.6f * lick : -22.8f + 0.7f * lick;
        limb(c, 4.4f, -15f, 11.4f, -16.5f, px + 0.6f, py + 1f, 4f, base);
        oval(c, px, py, 2.4f, 2.0f, light);
    }

    /** Di spalle, guarda fuori; la coda pende dal davanzale. */
    private void watch(Canvas c, float t, float gx, float breath, float ear) {
        shadow(c, 0, 12);
        float b = 0.3f * breath, sway = (float) Math.sin(t * 0.9f);
        Path body = sitting(b);
        c.drawPath(body, fill(base));
        c.save();
        c.clipPath(body);
        c.drawLine(0, -24f, 0, -4f, line(dark, 1.6f));
        for (int k = -1; k <= 1; k += 2) for (int i = 0; i < 4; i++) {
            limb(c, k * 2.4f, -19.6f + i * 4.5f, k * 6f, -19.4f + i * 4.5f, k * (8.6f + i * 0.8f), -16.8f + i * 4.5f, 1.35f, dark);
        }
        c.restore();
        nape(c, 0, -28.2f - b, gx + 0.18f * (float) Math.sin(t * 0.37f), ear);
        tail(c, 2.4f, -1.6f, 6f, 1.5f, 8.6f + 2.2f * sway, 7f, 4.6f + 5.4f * sway, 14.5f, 3.4f);
    }

    private void eat(Canvas c, float t, float blink, float ear) {
        shadow(c, 0, 16);
        float cyc = t % 10f;
        float up = bump(cyc, 6.4f, 3.2f);                                   // ogni tanto alza la testa e si lecca
        float bob = up > 0 ? 0f : (float) Math.abs(Math.sin(t * 3.1f));
        tail(c, 10.5f, -4f, 19f, -4f, 20f, -11f, 17f + 1.8f * (float) Math.sin(t * 1.3f), -16.5f, 3.4f);
        Path body = blob(0, -19.6f, 8.6f, -17.8f, 13.4f, -10.4f, 13f, -2.2f, 7f, 0.3f, -7f, 0.3f, -13f, -2.2f, -13.4f, -10.4f, -8.6f, -17.8f);
        c.drawPath(body, fill(base));
        c.save();
        c.clipPath(body);
        for (int k = -1; k <= 1; k += 2) for (int i = 0; i < 3; i++) limb(c, k * 14f, -13f + i * 4.4f, k * 11f, -12f + i * 4.4f, k * 9f, -13.6f + i * 4.4f, 1.4f, dark);
        for (int i = -1; i <= 1; i++) c.drawLine(i * 3f, -20f, i * 3.2f, -16f, line(dark, 1.3f));
        c.restore();
        oval(c, -8.6f, -0.9f, 2.9f, 1.7f, light);
        oval(c, 8.6f, -0.9f, 2.9f, 1.7f, light);
        float hy = -10.8f - 5.8f * up + 1.5f * bob;
        c.save();
        c.translate(0, hy);
        c.scale(1f, 0.90f + 0.10f * up);
        face(c, 0, 0, 0, up > 0.3f ? blink : 0.32f, 0, up > 0.3f ? 0 : 0.8f, 0, ear, up > 0.3f && (t * 2f % 1f) > 0.5f);
        c.restore();
        // ciotola davanti, con le crocchette
        for (int i = 0; i < 7; i++) oval(c, -4.8f + i * 1.6f, -4.3f - 0.5f * (i % 2), 1.15f, 0.9f, i % 3 == 0 ? 0xFF9A5B36 : 0xFFB87444);
        Path bowl = new Path();
        bowl.moveTo(-7.8f, -4.2f);
        bowl.lineTo(7.8f, -4.2f);
        bowl.quadTo(7f, 0.2f, 5.4f, 0.9f);
        bowl.lineTo(-5.4f, 0.9f);
        bowl.quadTo(-7f, 0.2f, -7.8f, -4.2f);
        bowl.close();
        c.drawPath(bowl, fill(0xFF4F8FA8));
        r.set(-8.2f, -4.9f, 8.2f, -3.7f);
        c.drawRoundRect(r, 0.6f, 0.6f, fill(0xFF6FB2C9));
        oval(c, 0, -1.6f, 1.2f, 1.0f, 0xFFF3F7F8);                           // un'impronta sul fianco
        for (int i = -1; i <= 1; i++) oval(c, i * 1.25f, -2.75f + 0.25f * Math.abs(i), 0.45f, 0.45f, 0xFFF3F7F8);
    }

    /** A "pagnotta": zampe sotto il corpo. */
    private void loaf(Canvas c, float t, float open, float look, float breath, float ear, boolean nap) {
        shadow(c, 0, 17);
        float b = 0.35f * breath;
        tail(c, 12.5f, -3f, 20.5f, -1f, 15f, 3.6f, 3.4f + 0.8f * (float) Math.sin(t * 0.9f), 0.9f, 3.7f);
        Path body = blob(0, -16.4f - b, 9.4f, -15.4f - b, 15f, -9.4f, 15.4f, -2.4f, 10f, 0.3f, 0, 0.4f, -10f, 0.3f, -15.4f, -2.4f, -15f, -9.4f, -9.4f, -15.4f - b);
        c.drawPath(body, fill(base));
        c.save();
        c.clipPath(body);
        for (int k = -1; k <= 1; k += 2) for (int i = 0; i < 3; i++) limb(c, k * (16f - i), -13f + i * 4f, k * 12.6f, -11.6f + i * 4f, k * 10f, -13f + i * 4f, 1.5f, dark);
        c.restore();
        c.drawPath(blob(0, -11f, 4.6f, -7f, 3.6f, -2.4f, -3.6f, -2.4f, -4.6f, -7f), fill(light));
        oval(c, -3.6f, -1.1f, 3.2f, 1.7f, light);
        oval(c, 3.6f, -1.1f, 3.2f, 1.7f, light);
        float nod = nap ? 1.6f + 0.8f * (float) Math.sin(t * 0.5f) : 0f;
        face(c, look * 1.1f, -17.6f - b + nod, nap ? 5f : look * 6f, open, look, 0, 0, ear, false);
        if (nap && open < 0.05f) dream(c, t, 2f);
    }

    private void play(Canvas c, float t, float blink, float ear) {
        shadow(c, 0, 17);
        float k = (float) Math.sin(t * 1.25f), bx = -13.5f - 5.2f * k, look = -0.75f - 0.25f * k;
        tail(c, 11f, -6f, 19f, -7f, 15f, -17f, 19.5f + 3.4f * (float) Math.sin(t * 3.4f), -21f, 3.5f);
        Path body = blob(0, -16f, 7f, -17.4f, 13.4f, -13.4f, 14.8f, -5f, 10.4f, 0.2f, 0, 0.4f, -8f, 0.2f, -11f, -3.6f, -8.8f, -10.6f, -5f, -14.8f);
        c.drawPath(body, fill(base));
        c.save();
        c.clipPath(body);
        for (int i = 0; i < 4; i++) limb(c, 3.4f + i * 3.4f, -18f + i * 1.2f, 5.6f + i * 3.4f, -13f + i, 4.2f + i * 3.4f, -9f + i, 1.5f, dark);
        c.restore();
        limb(c, 7.8f, -8.6f, 14f, -5.4f, 10f, -1.3f, 0.45f, Theme.blend(base, dark, 0.6f));
        oval(c, 7.4f, -0.9f, 3.4f, 1.6f, light);
        oval(c, -4.8f, -0.9f, 2.8f, 1.6f, light);
        // gomitolo, con il filo che resta indietro
        float cy = -4.0f, rr = 4.0f;
        Path thread = new Path();
        thread.moveTo(bx + 1f, -0.3f);
        thread.cubicTo(bx - 6f, 1.6f, bx - 9f, -1.6f, -29f, 0.9f);
        c.drawPath(thread, line(0xFFD25A6E, 0.55f));
        c.save();
        c.rotate(-bx * 14f, bx, cy);
        oval(c, bx, cy, rr, rr, 0xFFD25A6E);
        for (int i = -1; i <= 1; i++) {
            limb(c, bx - 3.4f, cy + i * 1.7f - 0.6f, bx, cy + i * 2.4f - 1.7f, bx + 3.4f, cy + i * 1.7f - 0.6f, 0.42f, 0xFFF08C9B);
            limb(c, bx + i * 1.7f - 0.6f, cy - 3.4f, bx + i * 2.4f + 1.2f, cy, bx + i * 1.7f - 0.6f, cy + 3.4f, 0.42f, 0xFFB04158);
        }
        c.restore();
        float px = Math.min(-7.5f, bx + 4.6f), py = -7.6f - 1.8f * (float) Math.cos(t * 1.25f);
        face(c, -3.4f, -18.6f, -7f + 3f * k, blink, look, 0.7f, 0, ear, false);
        limb(c, -5.6f, -8f, -9f, -11f, px, py, 4f, base);
        oval(c, px - 0.6f, py + 0.3f, 2.3f, 2.0f, light);
    }

    /** Coccole: cuori che salgono quando si tocca lo sfondo. */
    private void hearts(Canvas c, int pose, float t, float poke) {
        float k = 1f - poke, top = pose == SLEEP || pose == WAKE ? -20f : -36f;
        for (int i = 0; i < 4; i++) {
            float q = Math.max(0f, Math.min(1f, k * 1.5f - i * 0.14f));
            if (q <= 0 || q >= 1) continue;
            float x = -7f + i * 4.8f + 1.4f * (float) Math.sin(q * 6f + i), y = top - 13f * q, z = 1.0f + 0.35f * (i % 2);
            Path h = new Path();
            h.moveTo(x, y + 1.5f * z);
            h.cubicTo(x - 3f * z, y - 0.6f * z, x - 1.2f * z, y - 2.4f * z, x, y - 0.8f * z);
            h.cubicTo(x + 1.2f * z, y - 2.4f * z, x + 3f * z, y - 0.6f * z, x, y + 1.5f * z);
            f.setColor(Theme.alpha(0xFFFF6F8B, 0.95f * (1f - q)));
            c.drawPath(h, f);
        }
    }
}
