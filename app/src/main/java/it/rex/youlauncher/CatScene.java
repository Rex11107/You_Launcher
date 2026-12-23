package it.rex.youlauncher;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;

import java.util.Calendar;
import java.util.Random;

/**
 * Sfondi "gatto alla finestra": una stanza, una finestra e fuori la campagna o la città, che cambiano con l'ora vera.
 * Tutto è disegnato qui, in unità in cui la larghezza dello schermo vale 100. Le parti ferme stanno in tre immagini
 * rifatte una volta al minuto (cielo, paesaggio, stanza); a ogni fotogramma si muovono solo nuvole, persone, auto e gatto.
 */
final class CatScene {
    static final int COUNTRY = 0, CITY = 1;
    private static final float WL = 11, WR = 89, PAD = 6, CAT_X = 65, CAT_Z = 0.86f;

    private final int kind;
    private final CatArt cat;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), bmp = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF r = new RectF();
    /** Ogni quanti minuti si rifanno le parti ferme; durata del passaggio da una posa all'altra. */
    float stepMin = 1f, fade = 3f;

    private Bitmap sky, land, room;
    private int key = -1;
    private float u = 1, H = 220, top, sill, hor;
    // luce del momento
    private float el, night, sunX, sunY, moonX, moonY, lamp;
    private boolean day;
    private int amb, roomAmb, cHor, cMid, cTop;
    private int pose = -1, prev = -1;
    private float changed, poked = -100f;

    CatScene(int kind) {
        this.kind = kind;
        cat = new CatArt(kind == COUNTRY);
    }

    // ---------- l'ora e la luce ----------

    /** Ora del giorno con i decimali (0-24). */
    static float now() {
        Calendar c = Calendar.getInstance();
        return c.get(Calendar.HOUR_OF_DAY) + c.get(Calendar.MINUTE) / 60f + c.get(Calendar.SECOND) / 3600f;
    }

    /** Alba e tramonto in ore: quelli del meteo se ci sono, altrimenti una stima dalla stagione. */
    static float[] sun() {
        if (State.sunriseMs > 0 && State.sunsetMs > State.sunriseMs) return new float[]{State.sunriseMs / 3600000f, State.sunsetMs / 3600000f};
        Calendar c = Calendar.getInstance();
        float len = 12.2f + 3f * (float) Math.sin(2 * Math.PI * (c.get(Calendar.DAY_OF_YEAR) - 80) / 365.0);
        float noon = 12.2f + c.get(Calendar.DST_OFFSET) / 3600000f;
        return new float[]{noon - len / 2f, noon + len / 2f};
    }

    /** Altezza del sole: 1 a mezzogiorno, 0 all'alba e al tramonto, -1 a notte fonda. */
    static float elevation(float hour, float[] s) {
        if (hour >= s[0] && hour <= s[1]) return (float) Math.sin(Math.PI * (hour - s[0]) / (s[1] - s[0]));
        return -(float) Math.sin(Math.PI * nightPart(hour, s));
    }

    /** Quanta notte è passata (0 tramonto, 1 alba). */
    private static float nightPart(float hour, float[] s) {
        float h = hour < s[0] ? hour + 24f : hour;
        return Math.max(0f, Math.min(1f, (h - s[1]) / (24f - s[1] + s[0])));
    }

    /** Momento della giornata, per i colori del launcher: 0 notte, 1 alba, 2 giorno, 3 tramonto. */
    static int phase(float hour) {
        float[] s = sun();
        float e = elevation(hour, s);
        return e < -0.20f ? 0 : e > 0.30f ? 2 : hour < (s[0] + s[1]) / 2f ? 1 : 3;
    }

    /** Fase della luna vera, 0-1 (0 nuova, 0,5 piena). */
    private static float moonPhase() {
        double days = (System.currentTimeMillis() - 947182440000L) / 86400000.0;   // luna nuova del 6 gennaio 2000
        double k = days / 29.530588853;
        return (float) (k - Math.floor(k));
    }

    private static final float[] EL = {-0.30f, -0.12f, 0f, 0.14f, 0.42f};
    private static final int[] TOP = {0xFF0A1030, 0xFF1E2A5C, 0xFF40558F, 0xFF5E8DC4, 0xFF4B97D6};
    private static final int[] MID = {0xFF151F48, 0xFF5C4C82, 0xFFC78AA0, 0xFFB9C3D2, 0xFF86C0E8};
    private static final int[] HOR = {0xFF2A3764, 0xFFC4748A, 0xFFFFAE78, 0xFFFFD9A2, 0xFFD3EBF5};
    private static final int[] AMB = {0xFF39456F, 0xFF726A92, 0xFFC99D98, 0xFFFFE3C2, 0xFFFFFFFF};
    private static final int[] ROOM = {0xFF59628C, 0xFF7D7898, 0xFFC2A09C, 0xFFF6DEC4, 0xFFFFFFFF};

    private int at(int[] cs) {
        if (el <= EL[0]) return cs[0];
        for (int i = 1; i < EL.length; i++) {
            if (el <= EL[i]) return Theme.blend(cs[i - 1], cs[i], (el - EL[i - 1]) / (EL[i] - EL[i - 1]));
        }
        return cs[cs.length - 1];
    }

    private static float ramp(float a, float b, float x) {
        float k = Math.max(0f, Math.min(1f, (x - a) / (b - a)));
        return k * k * (3 - 2 * k);
    }

    /** Valore interpolato tra coppie (ora, valore). */
    private static float table(float x, float... t) {
        for (int i = 2; i < t.length; i += 2) if (x <= t[i]) return t[i - 1] + (t[i + 1] - t[i - 1]) * (x - t[i - 2]) / (t[i] - t[i - 2]);
        return t[t.length - 1];
    }

    private void light(float hour) {
        float[] s = sun();
        el = elevation(hour, s);
        day = hour >= s[0] && hour <= s[1];
        night = 1f - ramp(-0.26f, 0.10f, el);
        float f = (hour - s[0]) / (s[1] - s[0]), g = nightPart(hour, s);
        sunX = 18 + 64 * Math.max(-0.1f, Math.min(1.1f, hour < s[0] && hour > s[0] - 1.5f || day || hour < s[1] + 1.5f && hour > s[1] ? f : 0.5f));
        sunY = hor + 5 - (hor - top - 18) * el;
        moonX = 20 + 60 * g;
        moonY = hor + 8 - (hor - top - 16) * (float) Math.sin(Math.PI * g);
        cTop = at(TOP);
        cMid = at(MID);
        cHor = at(HOR);
        amb = at(AMB);
        // la lampada: la sera fino a mezzanotte circa e nelle mattine ancora buie
        float hours = hour > 12 ? 1f - ramp(23.2f, 23.7f, hour) : ramp(5.8f, 6.3f, hour) * (1f - ramp(8.5f, 9f, hour));
        lamp = ramp(0.25f, 0.75f, night) * hours;
        roomAmb = Theme.blend(at(ROOM), 0xFFF2CFA4, lamp * 0.72f);
    }

    // ---------- fotogramma ----------

    void poke(float t) {
        poked = t;
    }

    /** hour: ora del giorno; t: secondi di animazione; shift: pagina della home, da -1 a 1. */
    void draw(Canvas c, int w, int h, float hour, float t, float shift) {
        int k = (int) (hour * 60f / stepMin);
        boolean size = sky == null || room.getWidth() != w || room.getHeight() != h;
        u = w / 100f;
        H = h / u;
        top = H * 0.115f;
        sill = H * 0.655f;
        hor = H * (kind == COUNTRY ? 0.455f : 0.50f);
        light(hour);
        if (size || k != key) {
            key = k;
            if (size) {
                release();
                int ew = Math.round(w * (100 + 2 * PAD) / 100f), eh = Math.max(1, Math.round(sill * u) + 1);
                sky = Bitmap.createBitmap(ew, eh, Bitmap.Config.ARGB_8888);
                land = Bitmap.createBitmap(ew, eh, Bitmap.Config.ARGB_8888);
                room = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            }
            layer(sky, PAD, 0);
            layer(land, PAD, 1);
            layer(room, 0, 2);
        }
        float dx = -shift * 2.5f;
        c.save();
        c.scale(u, u);
        c.save();
        c.clipRect(WL, top, WR, sill);
        c.translate(dx, 0);
        picture(c, sky);
        clouds(c, t, hour);
        if (kind == CITY) plane(c, t);
        picture(c, land);
        if (kind == COUNTRY) countryLife(c, t, hour);
        else cityLife(c, t, hour);
        c.restore();
        c.save();
        c.scale(1 / u, 1 / u);
        c.drawBitmap(room, 0, 0, bmp);
        c.restore();
        cat(c, t, hour);
        c.restore();
    }

    private void layer(Bitmap b, float pad, int what) {
        b.eraseColor(0);
        Canvas c = new Canvas(b);
        c.scale(u, u);
        c.translate(pad, 0);
        if (what == 0) sky(c);
        else if (what == 1 && kind == COUNTRY) country(c);
        else if (what == 1) city(c, key * stepMin / 60f);
        else room(c);
    }

    private void picture(Canvas c, Bitmap b) {
        c.save();
        c.translate(-PAD, 0);
        c.scale(1 / u, 1 / u);
        c.drawBitmap(b, 0, 0, bmp);
        c.restore();
    }

    void release() {
        for (Bitmap b : new Bitmap[]{sky, land, room}) if (b != null) b.recycle();
        sky = land = room = null;
    }

    private void cat(Canvas c, float t, float hour) {
        int now = CatArt.pose(hour);
        if (pose < 0) pose = now;
        if (now != pose) {
            prev = pose;
            pose = now;
            changed = t;
        }
        float k = prev < 0 || t < changed ? 1f : (t - changed) / fade;
        if (k >= 1f) prev = -1;
        cat.tint = Theme.blend(roomAmb, 0xFFFFFFFF, 0.24f * night);        // si deve vedere anche al buio
        cat.night = Math.max(0.05f, night * (1f - 0.4f * lamp));
        float target = day ? sunX : moonX, gx = Math.max(-1f, Math.min(1f, (target - CAT_X) / 34f));
        float poke = t >= poked && t - poked < 2.6f ? 1f - (t - poked) / 2.6f : 0f;
        c.save();
        c.translate(CAT_X, sill + 1.6f);
        c.scale(CAT_Z, CAT_Z);
        if (prev >= 0) {
            faded(c, Math.min(1f, 2f * (1f - k)), prev, t, hour, gx, 0);
            faded(c, Math.min(1f, 2f * k), pose, t, hour, gx, poke);
        } else {
            cat.draw(c, pose, t, hour, gx, poke);
        }
        c.restore();
    }

    private void faded(Canvas c, float a, int pose, float t, float hour, float gx, float poke) {
        if (a <= 0.01f) return;
        int s = c.saveLayerAlpha(-34, -56, 34, 20, Math.round(255 * a));
        cat.draw(c, pose, t, hour, gx, poke);
        c.restoreToCount(s);
    }

    // ---------- strumenti ----------

    /** Colore del paesaggio con la luce di adesso. */
    private Paint out(int c) {
        return raw(CatArt.mul(c, amb));
    }

    /** Colore della stanza con la luce di adesso. */
    private Paint in(int c) {
        return raw(CatArt.mul(c, roomAmb));
    }

    private Paint raw(int c) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(c);
        return p;
    }

    private Paint stroke(int c, float w) {
        raw(c);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(w);
        return p;
    }

    private void glow(Canvas c, float x, float y, float rad, int col, float a) {
        if (a <= 0.004f) return;
        raw(0xFFFFFFFF);
        p.setShader(new RadialGradient(x, y, rad, new int[]{Theme.alpha(col, a), Theme.alpha(col, a * 0.35f), Theme.alpha(col, 0f)},
                new float[]{0f, 0.4f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(x, y, rad, p);
        p.setShader(null);
    }

    private void box(Canvas c, float l, float t, float rr, float b, float round, Paint q) {
        r.set(l, t, rr, b);
        c.drawRoundRect(r, round, round, q);
    }

    private void oval(Canvas c, float x, float y, float rx, float ry, Paint q) {
        r.set(x - rx, y - ry, x + rx, y + ry);
        c.drawOval(r, q);
    }

    // ---------- cielo ----------

    private void sky(Canvas c) {
        raw(0xFFFFFFFF);
        p.setShader(new LinearGradient(0, top, 0, hor + 4, new int[]{cTop, cMid, cHor}, new float[]{0f, 0.58f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(-PAD, 0, 100 + PAD, sill + 1, p);
        p.setShader(null);
        Random rnd = new Random(7);
        float stars = ramp(0.55f, 1f, night) * (kind == CITY ? 0.6f : 1f);
        for (int i = 0; i < 120; i++) {
            float x = -PAD + rnd.nextFloat() * (100 + 2 * PAD), y = top + rnd.nextFloat() * (hor - top), z = rnd.nextFloat();
            float a = stars * (0.25f + 0.75f * z) * (1f - 0.7f * (y - top) / (hor - top));
            if (a > 0.02f) c.drawCircle(x, y, 0.13f + 0.24f * z * z, raw(Theme.alpha(0xFFFFFFFF, a)));
        }
        // sole
        float low = 1f - ramp(0.05f, 0.5f, el);
        if (el > -0.30f) {
            glow(c, sunX, sunY, 58, Theme.blend(0xFFFFF3D0, 0xFFFF9A5C, low), 0.55f * ramp(-0.30f, 0.02f, el));
            if (el > -0.14f) {
                glow(c, sunX, sunY, 15, 0xFFFFF2C8, 0.75f);
                c.drawCircle(sunX, sunY, 5.2f + 1.3f * low, raw(Theme.blend(0xFFFFF8E2, 0xFFFFC07A, low)));
            }
        }
        // luna, con la fase vera (almeno uno spicchio)
        float m = ramp(0.35f, 0.9f, night);
        if (m > 0 && !day) {
            glow(c, moonX, moonY, 30, 0xFFC9D6FF, 0.30f * m);
            float ph = Math.max(0.16f, Math.min(0.84f, moonPhase())), rad = 5.4f, lit = (float) Math.cos(2 * Math.PI * ph);
            c.drawCircle(moonX, moonY, rad, raw(Theme.alpha(Theme.blend(cMid, 0xFF8E99C0, 0.35f), m)));
            Path l = new Path();
            boolean wax = ph < 0.5f;
            r.set(moonX - rad, moonY - rad, moonX + rad, moonY + rad);
            l.addArc(r, wax ? -90 : 90, 180);
            float k = Math.abs(lit) * rad;
            r.set(moonX - k, moonY - rad, moonX + k, moonY + rad);
            Path e = new Path();
            e.addOval(r, Path.Direction.CW);
            l.op(e, lit > 0 ? Path.Op.DIFFERENCE : Path.Op.UNION);
            c.drawPath(l, raw(Theme.alpha(0xFFF7F2DE, m)));
            c.save();
            c.clipPath(l);
            for (float[] q : new float[][]{{-1.6f, -1.4f, 1.2f}, {1.4f, 0.6f, 1.5f}, {-0.6f, 2.6f, 0.9f}, {2.4f, -2.4f, 0.8f}})
                c.drawCircle(moonX + q[0], moonY + q[1], q[2], raw(Theme.alpha(0xFFCFC9B8, 0.55f * m)));
            c.restore();
        }
    }

    private void clouds(Canvas c, float t, float hour) {
        int col = Theme.blend(Theme.blend(0xFFFFFFFF, cHor, 0.45f), Theme.blend(cHor, 0xFFFFFFFF, 0.25f), night);
        float a = 0.80f - 0.64f * night;
        for (int i = 0; i < 4; i++) {
            // la posizione dipende anche dall'ora: riaprendo il telefono il cielo non è sempre uguale
            float z = 0.7f + 0.22f * (i % 3), x = (i * 41f + t * (0.34f + 0.13f * i) + hour * 53f) % 160f - 30f, y = top + 14 + i * 11.5f;
            raw(Theme.alpha(col, a * (0.62f + 0.12f * i)));
            Path q = new Path();
            q.addRoundRect(x - 11 * z, y - 2.4f * z, x + 12 * z, y + 2.2f * z, 2.3f * z, 2.3f * z, Path.Direction.CW);
            q.addCircle(x - 3.6f * z, y - 2.6f * z, 4.1f * z, Path.Direction.CW);
            q.addCircle(x + 3.2f * z, y - 3.4f * z, 5.0f * z, Path.Direction.CW);
            q.addCircle(x + 7.8f * z, y - 1.2f * z, 2.9f * z, Path.Direction.CW);
            c.save();
            c.clipRect(-40, 0, 140, y + 2.2f * z);
            c.drawPath(q, p);
            c.restore();
        }
    }

    // ---------- campagna ----------

    private void hill(Canvas c, float y, float amp, float f, float ph, int col) {
        Path q = new Path();
        q.moveTo(-PAD, sill + 1);
        for (float x = -PAD; x <= 100 + PAD; x += 2)
            q.lineTo(x, y - amp * (float) (0.6 * Math.sin(x * f + ph) + 0.4 * Math.sin(x * f * 2.1 + ph * 1.7)));
        q.lineTo(100 + PAD, sill + 1);
        q.close();
        c.drawPath(q, raw(col));
    }

    private int far(int c, float haze) {
        return Theme.blend(CatArt.mul(c, amb), cHor, haze);
    }

    private void tree(Canvas c, float x, float y, float z, int col) {
        c.drawRect(x - 0.35f * z, y - 3 * z, x + 0.35f * z, y, out(0xFF6B4A35));
        oval(c, x, y - 5.4f * z, 2.9f * z, 3.5f * z, out(col));
        oval(c, x - 0.9f * z, y - 6.3f * z, 1.5f * z, 1.9f * z, out(Theme.blend(col, 0xFFFFFFFF, 0.13f)));
    }

    private void cypress(Canvas c, float x, float y, float z) {
        c.drawPath(CatArt.blob(x, y - 10 * z, x + 1.2f * z, y - 5 * z, x + 0.9f * z, y - 0.5f * z, x, y, x - 0.9f * z, y - 0.5f * z, x - 1.2f * z, y - 5 * z), out(0xFF3F6B48));
    }

    private void country(Canvas c) {
        hill(c, hor - 1, 4.5f, 0.055f, 0.6f, far(0xFF7FA6B0, 0.55f));
        hill(c, hor + 4, 4f, 0.070f, 2.4f, far(0xFF7DAA7A, 0.34f));
        hill(c, hor + 10, 3f, 0.062f, 4.4f, far(0xFF86B566, 0.14f));
        for (int i = 0; i < 6; i++) cypress(c, 52 + i * 3.1f, hor + 10.6f - i * 0.45f, 0.62f + 0.04f * i);
        // strada bianca verso la casa
        Path road = new Path();
        road.moveTo(30, hor + 15);
        road.cubicTo(40, hor + 19, 22, hor + 24, 35, hor + 30);
        road.lineTo(41, hor + 30);
        road.cubicTo(27, hor + 24, 45, hor + 19, 32, hor + 15);
        road.close();
        hill(c, hor + 14.5f, 1.4f, 0.05f, 1f, CatArt.mul(0xFF93BD5E, amb));
        c.drawPath(road, out(0xFFE7D6AE));
        house(c, 24.5f, hor + 15.6f);
        tree(c, 15.5f, hor + 16.2f, 1.25f, 0xFF5E9450);
        tree(c, 37.2f, hor + 15.2f, 0.95f, 0xFF6FA354);
        tree(c, 41.0f, hor + 15.6f, 0.8f, 0xFF5E9450);
        tree(c, 88f, hor + 16f, 1.2f, 0xFF6FA354);
        // campo arato e grano, con i solchi in prospettiva
        Path field = new Path();
        field.moveTo(-PAD, hor + 27);
        field.quadTo(40, hor + 22.5f, 100 + PAD, hor + 25);
        field.lineTo(100 + PAD, sill + 1);
        field.lineTo(-PAD, sill + 1);
        field.close();
        c.drawPath(field, out(0xFFB98A5A));
        c.save();
        c.clipPath(field);
        for (int i = -14; i <= 14; i++) {
            Path f = new Path();
            f.moveTo(48 + i * 2.6f, hor + 22);
            f.quadTo(48 + i * 6f, hor + 34, 48 + i * 12f, sill + 6);
            c.drawPath(f, stroke(CatArt.mul(i % 2 == 0 ? 0xFF9C7146 : 0xFF7FA653, amb), 0.9f));
        }
        c.restore();
        // staccionata
        for (int i = 0; i < 6; i++) {
            float x = -4 + i * 4.6f;
            box(c, x, hor + 21.2f, x + 0.9f, hor + 26.6f, 0.3f, out(0xFFF1E8D6));
        }
        c.drawRect(-PAD, hor + 22.4f, 20, hor + 23.1f, out(0xFFF1E8D6));
        c.drawRect(-PAD, hor + 24.4f, 20, hor + 25.1f, out(0xFFF1E8D6));
    }

    private void house(Canvas c, float x, float y) {
        float lit = ramp(0.35f, 0.8f, night) * homeHours(key * stepMin / 60f);
        c.drawRect(x + 3.4f, y - 13.2f, x + 5.2f, y - 8, out(0xFFA2604A));                // comignolo
        c.drawRect(x - 6.5f, y - 7.2f, x + 6.5f, y, out(0xFFF3E3C6));
        c.drawRect(x + 6.5f, y - 5.2f, x + 11, y, out(0xFFE3CDA8));                        // stalla
        Path q = new Path();
        q.moveTo(x - 7.8f, y - 6.8f);
        q.lineTo(x, y - 12.2f);
        q.lineTo(x + 7.8f, y - 6.8f);
        q.close();
        c.drawPath(q, out(0xFFC5694B));
        q = new Path();
        q.moveTo(x + 6.5f, y - 7);
        q.lineTo(x + 11.8f, y - 4.9f);
        q.lineTo(x + 6.5f, y - 4.9f);
        q.close();
        c.drawPath(q, out(0xFFB05A40));
        box(c, x - 1.2f, y - 4.3f, x + 1.2f, y, 0.4f, out(0xFF7A4B34));
        for (float wx : new float[]{x - 4.2f, x + 4.2f}) {
            c.drawRect(wx - 1.9f, y - 5.3f, wx + 1.9f, y - 2.5f, out(0xFF6F9A6A));           // persiane
            c.drawRect(wx - 1.1f, y - 5.3f, wx + 1.1f, y - 2.5f, raw(Theme.blend(CatArt.mul(0xFF7FA0B0, amb), 0xFFFFD27A, lit)));
            glow(c, wx, y - 4, 7, 0xFFFFC060, 0.42f * lit);
        }
    }

    /** Quando in casa c'è qualcuno alzato. */
    private static float homeHours(float h) {
        return h > 12 ? 1f - ramp(22.6f, 23.2f, h) : ramp(5f, 5.5f, h);
    }

    private void countryLife(Canvas c, float t, float hour) {
        // fumo del comignolo la mattina e la sera
        float smoke = Math.max(ramp(5.5f, 6.5f, hour) * (1 - ramp(9, 10, hour)), ramp(17, 18, hour) * (1 - ramp(22.5f, 23.5f, hour)));
        if (smoke > 0) for (int i = 0; i < 6; i++) {
            float k = (t * 0.075f + i / 6f) % 1f;
            float x = 28.8f + 7f * k * k + 1.1f * (float) Math.sin(k * 7 + t * 0.35f);
            c.drawCircle(x, hor + 2 - 15 * k, 0.7f + 2.1f * k, raw(Theme.alpha(Theme.blend(0xFFF2F2F2, cMid, 0.3f + 0.4f * night), smoke * 0.5f * (1 - k) * Math.min(1f, k * 6))));
        }
        boolean bright = el > 0.10f;
        if (bright) birds(c, t);
        if (bright) for (int i = 0; i < 4; i++) {
            float x = 44 + i * 6.2f + 2.4f * (float) Math.sin(t * 0.05f + i * 2.1f), y = hor + 18.6f + (i % 2) * 2.1f;
            sheep(c, x, y, Math.cos(t * 0.05f + i * 2.1f) > 0, (float) Math.sin(t * 0.33f + i * 1.7f) > 0.1f);
        }
        if (bright && (hour > 8.5f && hour < 12.3f || hour > 16 && hour < 18.5f)) {
            farmer(c, 20 + 1.6f * (float) Math.sin(t * 0.04f), hor + 33.5f, t, 0xFF4F78B0, 0xFFE9CF8A, true);
            farmer(c, 34 - 1.6f * (float) Math.sin(t * 0.05f), hor + 30.8f, t + 1.1f, 0xFFC2564C, 0xFFF0E3C0, false);
            farmer(c, 45 + 1.2f * (float) Math.sin(t * 0.03f), hor + 35.5f, t + 2.0f, 0xFF6A9A5A, 0xFFE9CF8A, true);
        }
        if (bright && hour >= 14 && hour <= 16) tractor(c, (t * 1.5f) % 150 - 25, hor + 31, t);
        if (night > 0.8f) for (int i = 0; i < 9; i++) {                                 // lucciole
            float a = Math.max(0, (float) Math.sin(t * (0.7f + 0.09f * i) + i * 2.3f));
            float x = 14 + (i * 23.7f % 74) + 3 * (float) Math.sin(t * 0.21f + i), y = hor + 20 + (i * 7.3f % 17) + 1.6f * (float) Math.sin(t * 0.33f + i * 1.4f);
            glow(c, x, y, 1.9f, 0xFFE9F58A, 0.7f * a * a);
            c.drawCircle(x, y, 0.32f, raw(Theme.alpha(0xFFF8FFC0, a * a)));
        }
    }

    private void birds(Canvas c, float t) {
        float x0 = (t * 2.2f) % 190 - 45;
        for (int i = 0; i < 5; i++) {
            float x = x0 - 3.1f * Math.abs(i - 2) - i, y = top + 32 + i * 1.7f + (float) Math.sin(t * 0.5f + i), f = 0.95f * (float) Math.sin(t * 6 + i * 1.3f);
            Path q = new Path();
            q.moveTo(x - 1.8f, y - f);
            q.quadTo(x - 0.8f, y - 0.8f - f * 0.3f, x, y);
            q.quadTo(x + 0.8f, y - 0.8f - f * 0.3f, x + 1.8f, y - f);
            c.drawPath(q, stroke(CatArt.mul(0xFF4A5560, amb), 0.38f));
        }
    }

    private void sheep(Canvas c, float x, float y, boolean right, boolean graze) {
        float d = right ? 1 : -1;
        for (float k : new float[]{-1.1f, -0.4f, 0.5f, 1.1f}) c.drawRect(x + k - 0.15f, y - 1, x + k + 0.15f, y, out(0xFF4B4140));
        Paint wool = out(0xFFF7F2E8);
        oval(c, x, y - 1.8f, 1.9f, 1.15f, wool);
        c.drawCircle(x - 0.9f, y - 2.4f, 0.75f, wool);
        c.drawCircle(x + 0.5f, y - 2.6f, 0.8f, wool);
        oval(c, x + d * 2.1f, graze ? y - 0.7f : y - 2.5f, 0.62f, 0.75f, out(0xFF4B4140));
    }

    /** Contadino che zappa. */
    private void farmer(Canvas c, float x, float y, float t, int shirt, int hat, boolean right) {
        float swing = (float) Math.sin(t * 2.1f), up = 0.5f + 0.5f * swing;
        c.save();
        c.translate(x, y);
        c.scale(right ? 0.95f : -0.95f, 0.95f);
        c.drawLine(-0.6f, -3.6f, -1.1f, 0, stroke(CatArt.mul(0xFF46536B, amb), 1.1f));
        c.drawLine(0.4f, -3.6f, 1.0f, 0, stroke(CatArt.mul(0xFF46536B, amb), 1.1f));
        c.save();
        c.rotate(26 - 22 * up, 0, -3.6f);
        box(c, -1.35f, -8.2f, 1.35f, -3.1f, 1.1f, out(shirt));
        c.drawCircle(0.3f, -9.4f, 1.25f, out(0xFFE3B08C));
        oval(c, 0.3f, -10.1f, 2.4f, 0.55f, out(hat));
        box(c, -0.9f, -11.5f, 1.5f, -9.9f, 0.7f, out(hat));
        c.restore();
        // braccia e zappa ruotano insieme
        double a = Math.toRadians(38 - 88 * up);
        float sx = 1.6f - 0.9f * up, sy = -6.4f - 0.9f * up, hx = sx + 3 * (float) Math.cos(a), hy = sy + 3 * (float) Math.sin(a);
        float ex = sx + 7.4f * (float) Math.cos(a), ey = sy + 7.4f * (float) Math.sin(a);
        c.drawLine(sx + 0.6f * (float) Math.cos(a), sy + 0.6f * (float) Math.sin(a), ex, ey, stroke(CatArt.mul(0xFF8A6238, amb), 0.42f));
        c.drawLine(ex, ey, ex - 1.5f * (float) Math.sin(a + 0.25f), ey + 1.5f * (float) Math.cos(a + 0.25f), stroke(CatArt.mul(0xFF6D7680, amb), 0.7f));
        c.drawLine(sx - 1.2f, sy - 0.4f, hx, hy, stroke(CatArt.mul(shirt, amb), 0.95f));
        c.restore();
    }

    private void tractor(Canvas c, float x, float y, float t) {
        float b = 0.12f * (float) Math.sin(t * 19);
        c.save();
        c.translate(x, y + b);
        for (int i = 0; i < 4; i++) {
            float k = (t * 0.6f + i / 4f) % 1f;
            c.drawCircle(3.6f - 4 * k, -9.6f - 4 * k, 0.4f + 0.9f * k, raw(Theme.alpha(0xFF8A8A8A, 0.4f * (1 - k))));
        }
        c.drawRect(3.3f, -9.4f, 3.9f, -5, out(0xFF555555));
        box(c, 0, -6, 7, -2, 0.8f, out(0xFFCB4B3C));
        box(c, -4.4f, -5.2f, 0.6f, -2, 0.6f, out(0xFFB33E31));
        c.drawRect(-3.6f, -9.4f, -3.1f, -5, out(0xFF444444));
        c.drawRect(-0.2f, -9.4f, 0.3f, -5, out(0xFF444444));
        box(c, -4.5f, -10.1f, 1.1f, -9.2f, 0.4f, out(0xFFCB4B3C));
        c.drawCircle(-1.8f, -7.4f, 0.95f, out(0xFFE3B08C));
        oval(c, -1.8f, -8.1f, 1.6f, 0.45f, out(0xFFE9CF8A));
        box(c, -2.7f, -6.5f, -0.9f, -4.6f, 0.6f, out(0xFF4F78B0));
        for (float[] q : new float[][]{{-2.6f, -2.1f, 2.7f}, {5.2f, -1.4f, 1.8f}}) {
            c.drawCircle(q[0], q[1], q[2], out(0xFF3A3A3A));
            c.drawCircle(q[0], q[1], q[2] * 0.5f, out(0xFFE8C24A));
            float a = t * 1.5f / q[2] * 1.6f;
            c.drawCircle(q[0] + q[2] * 0.72f * (float) Math.cos(a), q[1] + q[2] * 0.72f * (float) Math.sin(a), q[2] * 0.1f, out(0xFF666666));
        }
        c.restore();
    }

    // ---------- città ----------

    /** Quante finestre sono accese: sempre di più fino a mezzanotte, poi ne restano poche. */
    static float litShare(float h) {
        return table(h, 0, 0.80f, 1, 0.42f, 2, 0.16f, 3, 0.07f, 5, 0.06f, 6.5f, 0.24f, 8, 0.12f, 9, 0.04f, 15.5f, 0.05f, 17, 0.20f, 18, 0.32f, 20, 0.50f, 22, 0.66f, 24, 0.80f);
    }

    private void city(Canvas c, float hour) {
        Random rnd = new Random(21);
        float share = litShare(hour);
        int[][] tones = {{0xFF8FA3B8, 0xFF9AA9BC, 0xFF8496AE}, {0xFF7C8AA3, 0xFF9A8791, 0xFF6F86A0, 0xFF8D8398}, {0xFF5E6B86, 0xFF8A6A66, 0xFF55708A, 0xFF77667F}};
        for (int l = 0; l < 3; l++) {
            float base = hor + 6 + l * 9, x = -PAD - rnd.nextFloat() * 4;
            while (x < 100 + PAD) {
                float w = 6.5f + rnd.nextFloat() * (5 + l * 2.2f), h = (l == 0 ? 20 : l == 1 ? 17 : 12) + rnd.nextFloat() * (l == 0 ? 26 : l == 1 ? 18 : 9);
                int tone = tones[l][rnd.nextInt(tones[l].length)];
                building(c, rnd, x, base - h, w, l, far(tone, 0.50f - 0.23f * l), share);
                x += w + (l == 0 ? 0.3f : 0.5f + rnd.nextFloat() * 1.6f);
            }
            // un velo d'aria tra una fila e l'altra
            raw(0xFFFFFFFF);
            p.setShader(new LinearGradient(0, base - 16, 0, base + 4, Theme.alpha(cHor, 0f), Theme.alpha(cHor, 0.30f), Shader.TileMode.CLAMP));
            if (l < 2) c.drawRect(-PAD, base - 16, 100 + PAD, sill + 1, p);
            p.setShader(null);
        }
        // viale: alberi, corsie e lampioni
        float y = hor + 23;
        c.drawRect(-PAD, y, 100 + PAD, sill + 1, out(0xFF6E8A62));
        for (int i = 0; i < 17; i++) oval(c, -4 + i * 6.9f, y - 0.4f, 3.1f, 2.7f, out(i % 2 == 0 ? 0xFF5F8F5A : 0xFF6F9F62));
        c.drawRect(-PAD, y + 2, 100 + PAD, y + 11, out(0xFF59606E));
        for (int i = 0; i < 16; i++) c.drawRect(-4 + i * 7, y + 6.3f, i * 7, y + 6.7f, out(0xFFD8DCE2));
        c.drawRect(-PAD, y + 11, 100 + PAD, sill + 1, out(0xFFB4B0A8));
        float on = ramp(0.35f, 0.7f, night);
        for (int i = 0; i < 6; i++) {
            float x = 4 + i * 19;
            c.drawRect(x - 0.25f, y - 7, x + 0.25f, y + 2.4f, out(0xFF3E444E));
            box(c, x - 0.3f, y - 7.4f, x + 2.6f, y - 6.8f, 0.3f, out(0xFF3E444E));
            if (on > 0) {
                glow(c, x + 2, y - 6.4f, 7, 0xFFFFD08A, 0.60f * on);
                glow(c, x + 2, y + 4, 8, 0xFFFFD08A, 0.22f * on);
                c.drawCircle(x + 2, y - 6.5f, 0.6f, raw(Theme.alpha(0xFFFFF1CF, on)));
            }
        }
    }

    private void building(Canvas c, Random rnd, float x, float y, float w, int l, int col, float share) {
        int top = rnd.nextInt(4);
        raw(col);
        if (top == 0) c.drawRect(x + w * 0.2f, y - 2.4f, x + w * 0.8f, y + 0.1f, p);
        if (top == 1) c.drawRect(x + w * 0.5f - 0.2f, y - 5.5f, x + w * 0.5f + 0.2f, y, p);
        if (top == 2 && l == 2) {                                                           // serbatoio dell'acqua
            box(c, x + w * 0.55f, y - 3.6f, x + w * 0.55f + 2.6f, y - 1, 0.3f, p);
            c.drawRect(x + w * 0.55f + 0.3f, y - 1, x + w * 0.55f + 0.6f, y, p);
            c.drawRect(x + w * 0.55f + 2, y - 1, x + w * 0.55f + 2.3f, y, p);
        }
        c.drawRect(x, y, x + w, sill + 1, p);
        c.drawRect(x + w * 0.80f, y, x + w, sill + 1, raw(Theme.alpha(0xFF000022, 0.10f)));
        if (top == 1 && night > 0.4f) c.drawCircle(x + w * 0.5f, y - 5.6f, 0.4f, raw(0xFFFF5A50));
        float ww = 0.85f + 0.16f * l, wh = 1.15f + 0.24f * l, gx = ww * 1.75f, gy = wh * 1.8f;
        int cols = Math.max(1, (int) ((w - 1.2f) / gx));
        float off = (w - cols * gx + (gx - ww)) / 2f, on = ramp(0.15f, 0.6f, night);
        int glass = Theme.blend(col, cTop, 0.30f), shine = Theme.blend(glass, 0xFFFFFFFF, 0.34f * (1 - night));
        for (float yy = y + 1.4f; yy < sill; yy += gy) for (int i = 0; i < cols; i++) {
            float k = rnd.nextFloat(), warm = rnd.nextFloat(), wx = x + off + i * gx;
            // ogni finestra ha la sua soglia: si accendono e si spengono una alla volta
            int lit = warm < 0.62f ? 0xFFFFD27E : warm < 0.88f ? 0xFFFFEBC2 : 0xFFBFDCFF;
            float a = on * ramp(0f, 0.03f, share - k * 0.97f) * (0.70f + 0.15f * l);
            c.drawRect(wx, yy, wx + ww, yy + wh, raw(Theme.blend(k > 0.8f ? shine : glass, lit, a)));
        }
    }

    private void cityLife(Canvas c, float t, float hour) {
        if (el > 0.10f) birds(c, t);
        // il traffico segue l'orario: punta la mattina e la sera, quasi vuoto di notte
        int n = Math.round(table(hour, 0, 3, 2, 1, 5, 1, 7, 5, 8, 9, 10, 6, 13, 7, 16, 6, 18, 10, 20, 7, 24, 3));
        int[] cols = {0xFFD9534A, 0xFFF0EFEA, 0xFF3F6FA8, 0xFFE8B84A, 0xFF4A4F58, 0xFF6FAF9A, 0xFFC9CDD4, 0xFF9A5A8A, 0xFF7FA8D0, 0xFFE0E0E0};
        float y = hor + 23, on = ramp(0.25f, 0.6f, night);
        for (int i = 0; i < n; i++) {
            boolean right = i % 2 == 0;
            float v = 5.2f + (right ? 0 : 0.9f), x = (i * 27.3f + t * v) % 150 - 25;
            car(c, right ? x : 100 - x, right ? y + 10.2f : y + 5.8f, right, cols[i], on, i == 3 || i == 6);
        }
        // qualcuno a passeggio
        if (hour > 6.5f && hour < 23.5f) for (int i = 0; i < 4; i++) {
            boolean right = i % 2 == 0;
            float x = (i * 37f + t * (1.1f + 0.12f * i)) % 130 - 15, w = (float) Math.sin(t * 5 + i);
            if (!right) x = 100 - x;
            float yy = y + 15.8f + (i % 2) * 1.2f;
            c.drawLine(x, yy - 2.4f, x + 0.8f * w, yy, stroke(CatArt.mul(0xFF39404E, amb), 0.6f));
            c.drawLine(x, yy - 2.4f, x - 0.8f * w, yy, stroke(CatArt.mul(0xFF39404E, amb), 0.6f));
            box(c, x - 0.9f, yy - 5.4f, x + 0.9f, yy - 2, 0.8f, out(cols[(i * 3 + 2) % 10]));
            c.drawCircle(x, yy - 6.3f, 0.85f, out(0xFFDDAA88));
        }
    }

    private void car(Canvas c, float x, float y, boolean right, int col, float on, boolean bus) {
        float d = right ? 1 : -1, len = bus ? 6.6f : 4f, hh = bus ? 4.6f : 1.7f;
        if (on > 0) glow(c, x + d * (len + 3.4f), y - 0.8f, 4.6f, 0xFFFFF0C0, 0.5f * on);
        box(c, x - len, y - 0.5f - hh, x + len, y - 0.5f, 0.6f, out(bus ? 0xFFE08A3C : col));
        int glass = Theme.blend(CatArt.mul(0xFF9FC0D6, amb), 0xFFFFDC9A, bus ? on * 0.8f : 0);
        if (bus) for (int i = 0; i < 5; i++) box(c, x - len + 0.7f + i * 2.5f, y - 4.4f, x - len + 2.6f + i * 2.5f, y - 2.7f, 0.2f, raw(glass));
        else {
            box(c, x - 2.3f, y - 3.7f, x + 2.1f, y - 1.6f, 0.9f, out(col));
            box(c, x - 1.8f, y - 3.3f, x - 0.2f, y - 2.1f, 0.3f, raw(glass));
            box(c, x + 0.1f, y - 3.3f, x + 1.7f, y - 2.1f, 0.3f, raw(glass));
        }
        c.drawCircle(x - len * 0.58f, y - 0.4f, 0.8f, out(0xFF2B2E34));
        c.drawCircle(x + len * 0.58f, y - 0.4f, 0.8f, out(0xFF2B2E34));
        c.drawCircle(x + d * (len - 0.2f), y - 1.5f, 0.38f, raw(Theme.blend(CatArt.mul(0xFFE8E6D8, amb), 0xFFFFF6D8, on)));
        c.drawCircle(x - d * (len - 0.2f), y - 1.5f, 0.34f, raw(Theme.blend(CatArt.mul(0xFFB03A34, amb), 0xFFFF4A3C, on)));
    }

    /** Un aereo ogni tanto: di notte si vedono solo le luci. */
    private void plane(Canvas c, float t) {
        float x = (t * 2.6f) % 420 - 60, y = top + 26 - x * 0.05f;
        if (x > 110) return;
        c.save();
        c.translate(x, y);
        c.rotate(-3);
        float a = 0.9f - 0.45f * night;
        if (night < 0.5f) c.drawLine(-26, 0, -3, 0, stroke(Theme.alpha(0xFFFFFFFF, 0.28f), 0.5f));
        raw(Theme.alpha(Theme.blend(0xFFF4F6FA, cTop, night * 0.7f), a));
        box(c, -2.6f, -0.4f, 2.6f, 0.4f, 0.4f, p);
        Path q = new Path();
        q.moveTo(0.6f, 0);
        q.lineTo(-1.4f, 1.8f);
        q.lineTo(-0.7f, 0);
        q.close();
        q.moveTo(-1.9f, 0);
        q.lineTo(-2.9f, -1.5f);
        q.lineTo(-2.5f, 0);
        q.close();
        c.drawPath(q, p);
        if (night > 0.3f && t % 1.4f < 0.18f) glow(c, 0, 0.4f, 2.2f, 0xFFFF5A50, 0.95f);
        c.restore();
    }

    // ---------- stanza ----------

    private void room(Canvas c) {
        boolean cn = kind == COUNTRY;
        int wall = cn ? 0xFF8A6450 : 0xFF46606C, panel = cn ? 0xFF6E4C3B : 0xFF374C57;
        c.drawRect(0, 0, 100, H, in(wall));
        // sotto il davanzale: perlinato in campagna, boiserie in città
        c.drawRect(0, sill + 9, 100, H, in(panel));
        c.drawRect(0, sill + 9, 100, sill + 10.4f, in(Theme.blend(panel, 0xFFFFFFFF, 0.16f)));
        if (cn) {
            for (int i = 1; i < 10; i++) c.drawRect(i * 10 - 0.2f, sill + 10.4f, i * 10 + 0.2f, H, in(Theme.blend(panel, 0xFF000000, 0.18f)));
        } else {
            for (int i = 0; i < 3; i++) {
                r.set(4 + i * 32, sill + 15, 32 + i * 32, H - 6);
                raw(0);
                c.drawRoundRect(r, 1, 1, stroke(CatArt.mul(Theme.blend(panel, 0xFFFFFFFF, 0.13f), roomAmb), 0.45f));
            }
        }
        // la luce della finestra che si allarga sulla parete
        glow(c, 50, (top + sill) / 2, 74, Theme.blend(cHor, 0xFFFFFFFF, 0.3f), 0.16f * (1 - night) + 0.05f);
        if (lamp > 0) glow(c, 30, sill - 14, 66, 0xFFFFB45E, 0.34f * lamp);

        int frame = cn ? 0xFFF0E4CF : 0xFF2C3238, edge = Theme.blend(frame, 0xFF000000, cn ? 0.16f : 0.35f);
        box(c, WL - 4, top - 4, WR + 4, sill + 1, cn ? 1.2f : 0.6f, in(frame));
        Paint hole = raw(0xFF000000);
        hole.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        c.drawRect(WL, top, WR, sill, hole);
        p.setXfermode(null);
        // riflesso leggero sul vetro
        c.save();
        c.clipRect(WL, top, WR, sill);
        Path g = new Path();
        g.moveTo(WL + 8, top);
        g.lineTo(WL + 22, top);
        g.lineTo(WL - 14, sill);
        g.lineTo(WL - 28, sill);
        g.close();
        g.moveTo(WL + 58, top);
        g.lineTo(WL + 64, top);
        g.lineTo(WL + 28, sill);
        g.lineTo(WL + 22, sill);
        g.close();
        c.drawPath(g, raw(Theme.alpha(0xFFFFFFFF, 0.055f)));
        // di sera la lampada si riflette nel vetro
        if (lamp > 0) glow(c, 40, sill - 26, 12, 0xFFFFC27A, 0.20f * lamp);
        c.restore();
        // montanti
        float cross = top + (sill - top) * 0.30f;
        if (cn) {
            c.drawRect(48.9f, top, 51.1f, sill, in(frame));
            c.drawRect(50.7f, top, 51.1f, sill, in(edge));
            c.drawRect(WL, cross - 0.9f, WR, cross + 0.9f, in(frame));
            c.drawRect(WL, cross + 0.6f, WR, cross + 0.9f, in(edge));
        } else {
            c.drawRect(36.4f, top, 37.6f, sill, in(frame));
        }
        c.drawRect(WL, top, WR, top + 0.7f, in(edge));
        c.drawRect(WL, top, WL + 0.6f, sill, in(edge));
        if (cn) curtains(c);
        else blind(c);
        // davanzale
        box(c, WL - 8, sill - 0.6f, WR + 8, sill + 5, 0.9f, in(cn ? 0xFFB98A5C : 0xFFC9A57A));
        box(c, WL - 8, sill - 0.6f, WR + 8, sill + 1.2f, 0.8f, in(cn ? 0xFFD2A674 : 0xFFDDBD92));
        c.drawRect(WL - 6, sill + 5, WR + 6, sill + 6.2f, raw(0x30000000));
        // il sole disegna una macchia di luce sul davanzale, dalla parte opposta
        if (el > 0) {
            float x = 100 - sunX;
            glow(c, x, sill + 0.4f, 16, 0xFFFFF0C0, 0.30f * ramp(0f, 0.3f, el));
        }
        if (cn) {
            geranium(c, 20, sill + 1);
            lantern(c, 33.5f, sill + 1);
        } else {
            books(c, 14, sill + 0.8f);
            deskLamp(c, 31, sill + 0.8f);
        }
    }

    private void curtains(Canvas c) {
        for (int k = 0; k < 2; k++) {
            c.save();
            if (k == 1) c.scale(-1, 1, 50, 0);
            float tie = top + (sill - top) * 0.62f;
            Path q = new Path();
            q.moveTo(3, top - 6);
            q.lineTo(27, top - 6);
            q.cubicTo(25, tie - 26, 19, tie - 10, 9.6f, tie);
            q.cubicTo(13, tie + 10, 13.5f, sill - 8, 13, sill + 1);
            q.lineTo(3.4f, sill + 1);
            q.cubicTo(4, tie + 12, 5, tie + 6, 4.6f, tie);
            q.cubicTo(3, tie - 20, 3, top + 12, 3, top - 6);
            q.close();
            c.drawPath(q, in(0xFFD98C78));
            c.save();
            c.clipPath(q);
            for (int i = 0; i < 4; i++) {
                Path f = new Path();
                f.moveTo(7 + i * 5.4f, top - 6);
                f.cubicTo(7 + i * 4.6f, tie - 26, 6 + i * 2.4f, tie - 8, 5.6f + i * 1.0f, tie);
                f.cubicTo(5.4f + i * 1.8f, tie + 12, 5 + i * 2.4f, sill - 8, 5 + i * 2.4f, sill + 1);
                c.drawPath(f, stroke(CatArt.mul(0xFFBE705E, roomAmb), 0.8f));
            }
            c.restore();
            box(c, 3.8f, tie - 1.1f, 10.4f, tie + 1.1f, 1f, in(0xFFF0D9B8));
            c.restore();
        }
        box(c, 0.5f, top - 8.4f, 99.5f, top - 6.8f, 0.8f, in(0xFF6B4530));
        c.drawCircle(1.4f, top - 7.6f, 1.5f, in(0xFF6B4530));
        c.drawCircle(98.6f, top - 7.6f, 1.5f, in(0xFF6B4530));
    }

    /** Città: tenda a rullo quasi tutta alzata. */
    private void blind(Canvas c) {
        box(c, WL - 2, top - 2.4f, WR + 2, top + 1, 1.4f, in(0xFFE6DFD2));
        c.drawRect(WL, top, WR, top + 9, in(0xFFDAD2C4));
        for (int i = 1; i < 4; i++) c.drawRect(WL, top + i * 2.4f, WR, top + i * 2.4f + 0.18f, in(0xFFC6BDAE));
        box(c, WL - 0.5f, top + 8.6f, WR + 0.5f, top + 10, 0.5f, in(0xFFB9AE9C));
        c.drawLine(82, top + 10, 82, top + 19, stroke(CatArt.mul(0xFFB9AE9C, roomAmb), 0.28f));
        c.drawCircle(82, top + 19.6f, 0.8f, in(0xFFB9AE9C));
    }

    private void geranium(Canvas c, float x, float y) {
        Random rnd = new Random(5);
        for (int i = 0; i < 15; i++) {
            double a = Math.PI * (0.06 + 0.88 * rnd.nextDouble());
            float d = 3 + 4.4f * rnd.nextFloat(), lx = x + d * (float) Math.cos(a), ly = y - 7.2f - d * (float) Math.sin(a);
            c.drawLine(x, y - 6.6f, lx, ly, stroke(CatArt.mul(0xFF4E7D43, roomAmb), 0.45f));
            c.drawCircle(lx, ly, 1.7f, in(i % 2 == 0 ? 0xFF5E9450 : 0xFF6FAA5C));
        }
        for (float[] q : new float[][]{{-3.6f, -14.4f}, {1.2f, -16.4f}, {4.6f, -12.8f}}) {
            c.drawLine(x, y - 7, x + q[0], y + q[1], stroke(CatArt.mul(0xFF4E7D43, roomAmb), 0.45f));
            for (int i = 0; i < 7; i++) {
                double a = i * Math.PI * 2 / 6;
                float d = i == 6 ? 0 : 1.15f;
                c.drawCircle(x + q[0] + d * (float) Math.cos(a), y + q[1] + d * (float) Math.sin(a), 0.85f, in(i % 2 == 0 ? 0xFFE0524E : 0xFFF07A6A));
            }
        }
        Path pot = new Path();
        pot.moveTo(x - 4.2f, y - 6.6f);
        pot.lineTo(x + 4.2f, y - 6.6f);
        pot.lineTo(x + 3.1f, y);
        pot.lineTo(x - 3.1f, y);
        pot.close();
        c.drawPath(pot, in(0xFFC8704A));
        box(c, x - 4.8f, y - 7.6f, x + 4.8f, y - 5.6f, 0.5f, in(0xFFD98259));
    }

    private void lantern(Canvas c, float x, float y) {
        int metal = 0xFF4A4038;
        c.drawArc(new RectF(x - 2.4f, y - 14.6f, x + 2.4f, y - 9), 180, 180, false, stroke(CatArt.mul(metal, roomAmb), 0.5f));
        box(c, x - 1.6f, y - 11.4f, x + 1.6f, y - 10, 0.5f, in(metal));
        box(c, x - 3, y - 10.4f, x + 3, y - 9.2f, 0.4f, in(metal));
        box(c, x - 2.6f, y - 9.4f, x + 2.6f, y - 1.2f, 0.8f, raw(Theme.blend(Theme.alpha(CatArt.mul(0xFFDCE8E8, roomAmb), 0.65f), 0xFFFFD98E, lamp)));
        box(c, x - 0.8f, y - 4.8f, x + 0.8f, y - 1.2f, 0.3f, in(0xFFF6EBD4));
        if (lamp > 0) {
            glow(c, x, y - 6, 15, 0xFFFFB650, 0.60f * lamp);
            c.drawPath(CatArt.blob(x, y - 8, x + 0.7f, y - 6, x, y - 4.9f, x - 0.7f, y - 6), raw(Theme.alpha(0xFFFFF4CE, lamp)));
        }
        c.drawLine(x, y - 9.2f, x, y - 8.4f, stroke(CatArt.mul(metal, roomAmb), 0.3f));
        box(c, x - 3.2f, y - 1.4f, x + 3.2f, y, 0.4f, in(metal));
    }

    private void books(Canvas c, float x, float y) {
        int[] cs = {0xFFC75B4E, 0xFFE3B45A, 0xFF4F8F8A, 0xFFEDE3D0, 0xFF5C6FA8};
        float[] hs = {11, 9.4f, 12, 10, 11.4f}, ws = {2.1f, 1.7f, 2.4f, 1.6f, 2f};
        for (int i = 0; i < 5; i++) {
            box(c, x, y - hs[i], x + ws[i], y, 0.3f, in(cs[i]));
            c.drawRect(x + 0.2f, y - hs[i] + 1.6f, x + ws[i] - 0.2f, y - hs[i] + 2.1f, in(Theme.blend(cs[i], 0xFFFFFFFF, 0.45f)));
            x += ws[i] + 0.15f;
        }
        // una piantina grassa accanto ai libri
        x += 2.4f;
        for (int i = -2; i <= 2; i++) {
            c.save();
            c.rotate(i * 24, x, y - 3);
            oval(c, x, y - 5.6f, 0.85f, 2.5f, in(i % 2 == 0 ? 0xFF6FAA7C : 0xFF5A9468));
            c.restore();
        }
        box(c, x - 1.9f, y - 3.4f, x + 1.9f, y, 0.7f, in(0xFFEDE7DC));
    }

    private void deskLamp(Canvas c, float x, float y) {
        x += 3.5f;
        int metal = 0xFFE0A84A;
        box(c, x - 2.6f, y - 1, x + 2.6f, y, 0.5f, in(metal));
        c.drawLine(x, y - 1, x - 1.8f, y - 9, stroke(CatArt.mul(metal, roomAmb), 0.6f));
        c.drawLine(x - 1.8f, y - 9, x + 2.6f, y - 15, stroke(CatArt.mul(metal, roomAmb), 0.6f));
        if (lamp > 0) {
            Path beam = new Path();
            beam.moveTo(x + 1.2f, y - 13);
            beam.lineTo(x + 6.6f, y - 13);
            beam.lineTo(x + 12, y);
            beam.lineTo(x - 5, y);
            beam.close();
            raw(0xFFFFFFFF);
            p.setShader(new LinearGradient(0, y - 13, 0, y, Theme.alpha(0xFFFFD890, 0.50f * lamp), Theme.alpha(0xFFFFD890, 0.10f * lamp), Shader.TileMode.CLAMP));
            c.drawPath(beam, p);
            p.setShader(null);
            glow(c, x + 3.8f, y - 12.6f, 13, 0xFFFFC46A, 0.55f * lamp);
        }
        Path head = new Path();
        head.moveTo(x + 2.4f, y - 16.6f);
        head.lineTo(x + 5.4f, y - 16.6f);
        head.lineTo(x + 7, y - 12.8f);
        head.lineTo(x + 0.8f, y - 12.8f);
        head.close();
        c.drawPath(head, in(metal));
    }
}
