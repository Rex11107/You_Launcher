package it.rex.youlauncher;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.Shader;

import java.util.Calendar;
import java.util.Random;

/**
 * Sfondi "gatto alla finestra": una stanza, una finestra e fuori la campagna o la città, che cambiano con l'ora vera.
 * Forme piatte e pochi colori. Tutto è disegnato qui, in unità in cui la larghezza dello schermo vale 100. Le parti ferme stanno in tre immagini
 * rifatte una volta al minuto (cielo, paesaggio, stanza); a ogni fotogramma si muovono solo nuvole, persone, auto e gatto.
 */
final class CatScene implements CanvasWallpaper.Scene {
    static final int COUNTRY = 0, CITY = 1;
    private static final float WL = 4.5f, WR = 95.5f, PAD = 6, CAT_X = 70, CAT_Z = 1.05f;

    private final int kind;
    private final CatArt cat;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), bmp = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF r = new RectF();
    /** Ogni quanti minuti si rifanno le parti ferme. */
    float stepMin = 1f;

    private Bitmap sky, land, room;
    private int key = -1, drawn = -1;
    private float u = 1, H = 220, top, sill, hor;
    // luce del momento
    private float el, night, sunX, sunY, moonX, moonY;
    private boolean day;
    /** Tempo vero, se il meteo è attivo: 0 asciutto, 1 pioggia, 2 neve. */
    int wet;
    private int cTop, cLow, cFar, cMid, cClay, cNear, cWood;
    private float poked = -100f;

    CatScene(int kind) {
        this.kind = kind;
        cat = new CatArt(kind == COUNTRY ? 0xFFE0B45E : 0xFFB9C07E);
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

    // pochi toni spenti per momento (notte, crepuscolo, luce bassa, giorno), come nello sfondo "Foglie"
    private static final float[] EL = {-0.30f, -0.10f, 0.07f, 0.32f};
    private static final int[] TOP = {0xFF2F2F58, 0xFF54466F, 0xFFB98A7C, 0xFF88A0A2};
    private static final int[] LOW = {0xFF4A4879, 0xFFB9747E, 0xFFEBC39E, 0xFFDAD2BE};
    private static final int[][] FAR = {{0xFF3A3967, 0xFF8A5C77, 0xFFCF9C82, 0xFFAFB6A3}, {0xFF3A3967, 0xFF8A5C77, 0xFFCF9C82, 0xFFAEB4B2}};
    private static final int[][] MID = {{0xFF29294C, 0xFF643F5E, 0xFFA8735F, 0xFF7F937C}, {0xFF29274C, 0xFF643F5E, 0xFFA96F64, 0xFF8C8588}};
    private static final int[] CLAY = {0xFF1E1D36, 0xFF4A2E46, 0xFF8A5548, 0xFFB58269};
    private static final int[] NEAR = {0xFF15141E, 0xFF33233A, 0xFF5A3C42, 0xFF544B4B};
    private static final int[] WOOD = {0xFF2B2A31, 0xFF372C37, 0xFF44353A, 0xFF483E40};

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
        sunX = 16 + 68 * Math.max(-0.1f, Math.min(1.1f, hour < s[0] && hour > s[0] - 1.5f || day || hour < s[1] + 1.5f && hour > s[1] ? f : 0.5f));
        sunY = hor + 8 - (hor - top - 26) * el;
        moonX = 20 + 60 * g;
        moonY = hor + 8 - (hor - top - 24) * (float) Math.sin(Math.PI * g);
        cTop = at(TOP);
        cLow = at(LOW);
        cFar = at(FAR[kind]);
        if (wet > 0) {                                      // cielo coperto: i colori si spengono e si avvicinano
            int gray = Theme.blend(wet == 2 ? 0xFFB9C2CC : 0xFF7F909A, 0xFF23293A, night * 0.85f);
            cTop = Theme.blend(cTop, gray, 0.62f);
            cLow = Theme.blend(cLow, Theme.blend(gray, 0xFFFFFFFF, 0.12f), 0.62f);
            cFar = Theme.blend(cFar, gray, 0.35f);
        }
        cMid = at(MID[kind]);
        cClay = at(CLAY);
        cNear = at(NEAR);
        cWood = at(WOOD);
    }

    // ---------- fotogramma ----------

    /** Quando il gatto fa un gesto conviene disegnare più spesso. */
    @Override
    public int fps() {
        return cat.lively() ? 30 : 15;
    }

    @Override
    public void wake(float t) {}

    @Override
    public void poke(float t) {
        poked = t;
    }

    /** hour: ora del giorno; t: secondi di animazione; shift: pagina della home, da -1 a 1. */
    @Override
    public void draw(Canvas c, int w, int h, float hour, float t, float shift) {
        wet = falling();
        int k = (int) (hour * 60f / stepMin);
        boolean size = sky == null || room.getWidth() != w || room.getHeight() != h;
        u = w / 100f;
        H = h / u;
        top = H * 0.026f;
        sill = H * 0.79f;
        hor = H * 0.52f;
        light(hour);
        if (size || k != key || wet != drawn) {
            key = k;
            drawn = wet;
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
        if (wet > 0) falls(c, t);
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
        c.setMatrix(null);
        if (what == 0) WallpaperArt.grain(c, b.getWidth(), b.getHeight(), 0.045f);
    }

    private void picture(Canvas c, Bitmap b) {
        c.save();
        c.translate(-PAD, 0);
        c.scale(1 / u, 1 / u);
        c.drawBitmap(b, 0, 0, bmp);
        c.restore();
    }

    @Override
    public void release() {
        for (Bitmap b : new Bitmap[]{sky, land, room}) if (b != null) b.recycle();
        sky = land = room = null;
    }

    private void cat(Canvas c, float t, float hour) {
        cat.night = Math.max(0.05f, night);
        // quasi nero, con una punta del colore dell'ora; di notte appena più chiaro delle case dietro
        int tint = Theme.blend(Theme.blend(cNear, cTop, 0.5f), 0xFF55527E, night * 0.8f);
        cat.deep = Theme.blend(0xFF131218, tint, 0.10f + 0.16f * night);
        cat.body = Theme.blend(0xFF1B1A21, tint, 0.14f + 0.27f * night);
        cat.soft = Theme.blend(0xFF2B2933, tint, 0.18f + 0.38f * night);
        cat.accent = Theme.blend(0xFFC27A6B, cNear, 0.45f * night);
        float target = day ? sunX : moonX, gx = Math.max(-1f, Math.min(1f, (target - CAT_X) / 34f));
        float poke = t >= poked && t - poked < 2.6f ? 1f - (t - poked) / 2.6f : 0f;
        c.save();
        c.translate(CAT_X, sill + 1.4f);
        c.scale(CAT_Z, CAT_Z);
        cat.draw(c, CatArt.pose(hour), t, gx, poke);
        c.restore();
    }

    // ---------- strumenti ----------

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
        p.setShader(new LinearGradient(0, top, 0, hor + 10, cTop, cLow, Shader.TileMode.CLAMP));
        c.drawRect(-PAD, 0, 100 + PAD, sill + 1, p);
        p.setShader(null);
        Random rnd = new Random(7);
        float stars = (wet > 0 ? 0f : 1f) * ramp(0.55f, 1f, night) * (kind == CITY ? 0.55f : 0.9f);
        for (int i = 0; i < 70; i++) {
            float x = -PAD + rnd.nextFloat() * (100 + 2 * PAD), y = top + rnd.nextFloat() * (hor - top) * 0.9f, z = rnd.nextFloat();
            float a = stars * (0.25f + 0.75f * z) * (1f - 0.8f * (y - top) / (hor - top));
            if (a > 0.02f) c.drawCircle(x, y, 0.16f + 0.24f * z * z, raw(Theme.alpha(0xFFF3EDE0, a)));
        }
        // sole: un disco piatto con un alone pieno, come il cerchio dietro le foglie
        float s = (wet > 0 ? 0.22f : 1f) * ramp(-0.22f, -0.04f, el), low = 1f - ramp(0.05f, 0.45f, el);
        if (s > 0) {
            int col = Theme.blend(0xFFF6E8C6, 0xFFE58F6C, low);
            c.drawCircle(sunX, sunY, 19, raw(Theme.alpha(col, 0.20f * s)));
            c.drawCircle(sunX, sunY, 11.5f, raw(Theme.alpha(col, 0.95f * s)));
        }
        // luna, con la fase vera (almeno uno spicchio)
        float m = (wet > 0 ? 0.25f : 1f) * ramp(0.35f, 0.9f, night);
        if (m > 0 && !day) {
            float rad = 7.6f;
            c.drawCircle(moonX, moonY, 14, raw(Theme.alpha(0xFFE9E4F2, 0.07f * m)));
            c.drawCircle(moonX, moonY, rad, raw(Theme.alpha(0xFFE9E4F2, 0.10f * m)));
            c.drawPath(moon(moonX, moonY, rad), raw(Theme.alpha(0xFFF0EADB, m)));
        }
    }

    /** Parte illuminata della luna, con la fase vera (almeno uno spicchio). */
    static Path moon(float x, float y, float rad) {
        float ph = Math.max(0.16f, Math.min(0.84f, moonPhase())), lit = (float) Math.cos(2 * Math.PI * ph), k = Math.abs(lit) * rad;
        Path l = new Path(), e = new Path();
        l.addArc(new RectF(x - rad, y - rad, x + rad, y + rad), ph < 0.5f ? -90 : 90, 180);
        e.addOval(new RectF(x - k, y - rad, x + k, y + rad), Path.Direction.CW);
        l.op(e, lit > 0 ? Path.Op.DIFFERENCE : Path.Op.UNION);
        return l;
    }

    /** Nuvole basse e lunghe, appena più chiare del cielo. */
    private void clouds(Canvas c, float t, float hour) {
        raw(Theme.alpha(Theme.blend(cLow, 0xFFFFFFFF, 0.18f), 0.42f - 0.30f * night));
        for (int i = 0; i < 4; i++) {
            // la posizione dipende anche dall'ora: riaprendo il telefono il cielo non è sempre uguale
            float z = 0.8f + 0.25f * (i % 3), x = (i * 43f + t * (0.30f + 0.12f * i) + hour * 53f) % 170f - 35f, y = top + (hor - top) * (0.20f + 0.18f * i);
            Path q = new Path();
            q.addRoundRect(x - 15 * z, y, x + 13 * z, y + 2.6f * z, 1.3f * z, 1.3f * z, Path.Direction.CW);
            q.addRoundRect(x - 7 * z, y - 2.4f * z, x + 18 * z, y + 0.2f, 1.3f * z, 1.3f * z, Path.Direction.CW);
            c.drawPath(q, p);
        }
    }

    /** Codici meteo WMO: pioggia, rovesci e temporali; neve. */
    private static int falling() {
        int w = State.wCode;
        return w >= 71 && w <= 77 || w == 85 || w == 86 ? 2 : w >= 51 && w <= 67 || w >= 80 && w <= 82 || w >= 95 ? 1 : 0;
    }

    private void falls(Canvas c, float t) {
        for (int i = 0; i < 46; i++) {
            float z = 0.45f + 0.55f * (i * 0.618f % 1f), x = (i * 37.7f) % 118 - 6;
            if (wet == 1) {
                float y = (i * 61.3f + t * 95 * z) % (sill + 20) - 10, l = 7 * z;
                c.drawLine(x - y * 0.10f, y, x - (y + l) * 0.10f, y + l, stroke(Theme.alpha(Theme.blend(cLow, 0xFFFFFFFF, 0.45f), 0.42f * z), 0.32f * z));
            } else {
                float y = (i * 61.3f + t * 9 * z) % (sill + 10) - 5;
                c.drawCircle(x + 3 * (float) Math.sin(t * 0.5f + i), y, 0.85f * z, raw(Theme.alpha(0xFFF6F4EE, 0.85f * z)));
            }
        }
    }

    private void birds(Canvas c, float t) {
        float x0 = (t * 2.2f) % 190 - 45;
        for (int i = 0; i < 5; i++) {
            float x = x0 - 3.4f * Math.abs(i - 2) - i, y = top + 52 + i * 1.9f + (float) Math.sin(t * 0.5f + i), f = 1.0f * (float) Math.sin(t * 6 + i * 1.3f);
            Path q = new Path();
            q.moveTo(x - 2, y - f);
            q.quadTo(x - 0.9f, y - 0.9f - f * 0.3f, x, y);
            q.quadTo(x + 0.9f, y - 0.9f - f * 0.3f, x + 2, y - f);
            c.drawPath(q, stroke(cNear, 0.42f));
        }
    }

    // ---------- campagna ----------

    private void hill(Canvas c, float y, float amp, float f, float ph, int col) {
        Path q = new Path();
        q.moveTo(-PAD, sill + 1);
        for (float x = -PAD; x <= 100 + PAD; x += 2)
            q.lineTo(x, y - amp * (float) (0.7 * Math.sin(x * f + ph) + 0.3 * Math.sin(x * f * 2.1 + ph * 1.7)));
        q.lineTo(100 + PAD, sill + 1);
        q.close();
        c.drawPath(q, raw(col));
    }

    private void cypress(Canvas c, float x, float y, float z, int col) {
        c.drawPath(CatArt.blob(x, y - 11 * z, x + 1.3f * z, y - 5 * z, x + 0.9f * z, y, x - 0.9f * z, y, x - 1.3f * z, y - 5 * z), raw(col));
    }

    private void country(Canvas c) {
        int deep = Theme.blend(cMid, cNear, 0.45f);
        hill(c, hor + 2, 7f, 0.050f, 0.5f, cFar);
        hill(c, hor + 13, 5.5f, 0.058f, 2.7f, Theme.blend(cFar, cMid, 0.55f));
        for (int i = 0; i < 5; i++) cypress(c, 74 + i * 4.4f, hor + 24.5f - i * 0.5f, 0.95f + 0.05f * i, deep);
        house(c, 31, hor + 25.5f, deep);
        cypress(c, 17.5f, hor + 26, 1.35f, deep);
        cypress(c, 21, hor + 26, 1.05f, deep);
        oval(c, 45.5f, hor + 21, 4.6f, 5.2f, raw(deep));
        c.drawRect(45.1f, hor + 22, 45.9f, hor + 29, p);
        hill(c, hor + 25, 1.8f, 0.045f, 1.1f, cMid);
        // campo: una tinta sola, con i solchi appena accennati
        hill(c, hor + 38, 2.2f, 0.040f, 3.6f, cClay);
        for (int i = -7; i <= 8; i++) {
            Path f = new Path();
            f.moveTo(48 + i * 7.5f, hor + 42);
            f.quadTo(48 + i * 10f, hor + 50, 48 + i * 15f, sill + 4);
            c.drawPath(f, stroke(Theme.blend(cClay, cNear, 0.22f), 0.5f));
        }
        // erba in primo piano
        hill(c, sill - 4, 1.6f, 0.07f, 0.4f, cNear);
        Random rnd = new Random(3);
        for (int i = 0; i < 46; i++) {
            float x = -PAD + i * 2.45f + rnd.nextFloat() * 1.4f, h = 2.5f + 4.5f * rnd.nextFloat(), b = 2.4f * (rnd.nextFloat() - 0.5f);
            Path g = new Path();
            g.moveTo(x - 0.45f, sill);
            g.quadTo(x, sill - 4 - h * 0.6f, x + b, sill - 4 - h);
            g.quadTo(x + 0.5f, sill - 4 - h * 0.5f, x + 0.5f, sill);
            g.close();
            c.drawPath(g, raw(cNear));
        }
    }

    private void house(Canvas c, float x, float y, int col) {
        Path q = new Path();
        q.moveTo(x - 8, y + 2);
        q.lineTo(x - 8, y - 7);
        q.lineTo(x - 9.4f, y - 7);
        q.lineTo(x - 0.5f, y - 13);
        q.lineTo(x + 3.2f, y - 10.5f);
        q.lineTo(x + 3.2f, y - 14);
        q.lineTo(x + 5.2f, y - 14);
        q.lineTo(x + 5.2f, y - 9.2f);
        q.lineTo(x + 8.4f, y - 7);
        q.lineTo(x + 7, y - 7);
        q.lineTo(x + 7, y - 5.6f);
        q.lineTo(x + 13, y - 3.6f);
        q.lineTo(x + 13, y + 2);
        q.close();
        c.drawPath(q, raw(col));
        float lit = ramp(0.35f, 0.8f, night) * homeHours(key * stepMin / 60f);
        int dim = Theme.blend(col, cFar, 0.35f);
        for (float wx : new float[]{x - 4.6f, x + 3.2f}) {
            c.drawRect(wx - 1.1f, y - 5.6f, wx + 1.1f, y - 2.8f, raw(Theme.blend(dim, 0xFFFFC069, lit)));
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
            float k = (t * 0.07f + i / 6f) % 1f, x = 35.2f + 8 * k * k + 1.2f * (float) Math.sin(k * 7 + t * 0.35f);
            c.drawCircle(x, hor + 10.5f - 17 * k, 0.8f + 2.4f * k, raw(Theme.alpha(Theme.blend(cLow, 0xFFFFFFFF, 0.25f), smoke * 0.42f * (1 - k) * Math.min(1f, k * 6))));
        }
        boolean bright = el > 0.10f && wet == 0;
        if (bright) {
            birds(c, t);
            // bestie al pascolo: brucano a lungo, poi alzano la testa
            sheep(c, 41, hor + 27.6f, 0.62f, 1, t, 3);
            sheep(c, 33.5f, hor + 31.5f, 0.74f, -1, t + 40, 5);
            cow(c, 63, hor + 31.5f, 0.72f, 1, t, 7);
            cow(c, 86, hor + 29.5f, 0.60f, -1, t + 25, 11);
        }
        if (bright && hour > 12.3f) for (int i = 0; i < 3; i++) bale(c, 27.4f + i * 4.6f - (i == 2 ? 2.3f + 4.6f : 0), hor + 42.5f - (i == 2 ? 3.7f : 0), 2.1f);
        if (bright && hour > 7.5f && hour < 12.3f) {
            farmer(c, 37.5f, hor + 48.5f, -1.05f, t, 0);
            farmer(c, 30.5f, hor + 51f, 1.15f, t + 1.7f, 1);
        }
        if (bright && hour > 15.5f) farmer(c, 43, hor + 50.5f, 1.15f, t, 1);
        if (bright && (hour >= 12.3f && hour <= 15.5f || hour > 16.5f)) {
            // una donna torna a casa lungo il campo, a passi lenti
            float way = (t * 0.7f) % 130;
            walker(c, 112 - way, hor + 45, 1.05f, t);
        }
        if (night > 0.8f) for (int i = 0; i < 9; i++) {                                 // lucciole
            float a = Math.max(0, (float) Math.sin(t * (0.7f + 0.09f * i) + i * 2.3f));
            float x = 10 + (i * 23.7f % 80) + 3 * (float) Math.sin(t * 0.21f + i), y = hor + 30 + (i * 7.3f % 24) + 1.6f * (float) Math.sin(t * 0.33f + i * 1.4f);
            c.drawCircle(x, y, 1.3f, raw(Theme.alpha(0xFFFFD98E, 0.16f * a)));
            c.drawCircle(x, y, 0.42f, raw(Theme.alpha(0xFFFFE3AE, a)));
        }
    }

    // Figure lontane: solo cerchi, rettangoli tondi e tubi. I colori (ocra, mattone, petrolio) prendono la luce dell'ora.

    private int cloth(int col) {
        return Theme.blend(col, cLow, 0.24f);
    }

    private void tube(Canvas c, float x, float y, float x2, float y2, float w, int col) {
        c.drawLine(x, y, x2, y2, stroke(col, w));
    }

    /** Quanto è alzata la testa di una bestia (0 bruca, 1 guarda), con un leggero masticare. */
    private static float grazing(float t, int seed) {
        float up = CatArt.ease(CatArt.glance(t, 11f, seed) * 2.5f);
        return up + (1f - up) * 0.07f * (float) Math.sin(t * 2.6f);
    }

    private void cow(Canvas c, float x, float y, float z, int dir, float t, int seed) {
        int light = Theme.blend(0xFFF4EBDD, cLow, 0.30f), patch = cloth(0xFF8C5A48), far = Theme.blend(light, cNear, 0.34f);
        c.save();
        c.translate(x, y);
        oval(c, 0, 0, 7.6f * z, 0.9f * z, raw(Theme.alpha(cNear, 0.20f)));
        c.scale(z * dir, z);
        tube(c, -3, -4, -3, -0.8f, 1.4f, far);
        tube(c, 5, -4, 5, -0.8f, 1.4f, far);
        float wag = 1.6f * CatArt.window(CatArt.gesture(t, 8f, 2.6f, seed)) * (float) Math.sin(t * 4.5f);
        Path tail = new Path();
        tail.moveTo(6.4f, -8.6f);
        tail.quadTo(8, -7, 7.6f + wag, -3.4f);
        c.drawPath(tail, stroke(light, 0.6f));
        box(c, -6.4f, -10, 6.8f, -3.2f, 2.8f, raw(light));
        c.save();
        Path hide = new Path();
        r.set(-6.4f, -10, 6.8f, -3.2f);
        hide.addRoundRect(r, 2.8f, 2.8f, Path.Direction.CW);
        c.clipPath(hide);
        oval(c, 3.8f, -9.4f, 3.4f, 2.8f, raw(patch));
        oval(c, -2.6f, -4.2f, 2.4f, 1.9f, p);
        c.restore();
        tube(c, -4.8f, -4, -4.8f, -0.7f, 1.5f, light);
        tube(c, 3.4f, -4, 3.4f, -0.7f, 1.5f, light);
        c.translate(-5.6f, -8.2f);
        c.rotate(-58 + 62 * grazing(t, seed));
        tube(c, 0, 0, -3.2f, -1, 2.6f, light);
        box(c, -7.2f, -3, -2.6f, 0.4f, 1.5f, raw(patch));
        box(c, -7.4f, -1.9f, -5.7f, 0.5f, 0.85f, raw(cloth(0xFFD9A08C)));
        tube(c, -3, -2.9f, -2.2f, -4.2f, 0.5f, far);
        c.restore();
    }

    private void sheep(Canvas c, float x, float y, float z, int dir, float t, int seed) {
        int wool = Theme.blend(0xFFF1E8DA, cLow, 0.34f), dark = Theme.blend(cNear, cMid, 0.18f);
        c.save();
        c.translate(x, y);
        oval(c, 0, 0, 4.4f * z, 0.7f * z, raw(Theme.alpha(cNear, 0.20f)));
        c.scale(z * dir, z);
        for (float lx : new float[]{-1.9f, -0.7f, 1.3f, 2.4f}) tube(c, lx, -2, lx, -0.5f, 0.8f, dark);
        // la lana è una forma a petali, come quelle di Material
        for (int i = 0; i < 9; i++) {
            double a = i * 2 * Math.PI / 9;
            c.drawCircle(0.2f + 2.7f * (float) Math.cos(a), -4 + 1.5f * (float) Math.sin(a), 1.25f, raw(wool));
        }
        oval(c, 0.2f, -4, 3, 1.8f, p);
        c.translate(-2.9f, -4.8f);
        c.rotate(-48 + 50 * grazing(t, seed));
        box(c, -2.7f, -1.1f, 0.3f, 0.9f, 0.95f, raw(dark));
        oval(c, 0, -1, 0.95f, 0.7f, raw(wool));
        c.restore();
    }

    /** Balla di fieno rotonda. */
    private void bale(Canvas c, float x, float y, float q) {
        int hay = cloth(0xFFDDAE5C);
        c.drawCircle(x, y - q, q, raw(hay));
        for (int i = 1; i <= 2; i++) c.drawCircle(x, y - q, q * (0.34f * i - 0.04f), stroke(Theme.blend(hay, cNear, 0.24f), 0.35f));
    }

    /** Contadino (0 donna con il fazzoletto, 1 uomo con il cappello; z negativo = girato a destra) che zappa: alza piano, cala deciso, poi riposa. */
    private void farmer(Canvas c, float x, float y, float z, float t, int who) {
        int skin = cloth(0xFFC98F6E), straw = cloth(0xFFE0B768), top = cloth(who == 0 ? 0xFFE9DCC4 : 0xFFCF9A48), low = cloth(who == 0 ? 0xFF9C4F43 : 0xFF3F5D66), wood = Theme.blend(cNear, 0xFF7B5A44, 0.5f);
        float n = t % 9f, beat = n < 6.4f ? n % 1.6f / 1.6f : 0f, up = beat < 0.6f ? CatArt.ease(beat / 0.6f) : 1f - CatArt.ease((beat - 0.6f) / 0.2f);
        c.save();
        c.translate(x, y);
        oval(c, 0, 0, 3.2f * Math.abs(z), 0.6f * Math.abs(z), raw(Theme.alpha(cNear, 0.24f)));
        c.scale(z, Math.abs(z));
        if (who == 0) skirt(c, low, 0);
        else {
            tube(c, -0.7f, -4.6f, -1, -0.7f, 1.5f, low);
            tube(c, 0.8f, -4.6f, 1.1f, -0.7f, 1.5f, Theme.blend(low, cNear, 0.22f));
        }
        c.rotate(-20 + 12 * up, 0, -4.6f);                                  // la schiena si raddrizza quando alza la zappa
        box(c, -1.6f, -8.8f, 1.6f, -4, 1.4f, raw(top));
        c.save();
        c.rotate(74 * up, -0.2f, -7.8f);
        tube(c, -2.4f, -6.4f, -8.4f, -3.4f, 0.45f, wood);
        tube(c, -8.4f, -3.4f, -8.9f, -1.9f, 0.9f, Theme.blend(cNear, cLow, 0.35f));
        tube(c, -0.2f, -7.8f, -3.6f, -6, 1.1f, top);
        c.drawCircle(-3.8f, -5.8f, 0.6f, raw(skin));
        c.restore();
        c.drawCircle(-0.4f, -10.2f, 1.45f, raw(skin));
        if (who == 0) scarf(c, -0.4f, -10.2f, cloth(0xFFE9DCC4));
        else {
            box(c, -3.1f, -11.4f, 2.3f, -10.6f, 0.4f, raw(straw));
            box(c, -1.8f, -12.9f, 1, -10.9f, 0.9f, p);
        }
        c.restore();
    }

    private void skirt(Canvas c, int col, float sway) {
        Path s = new Path();
        s.moveTo(-1.3f, -5.2f);
        s.lineTo(1.3f, -5.2f);
        s.quadTo(1.9f, -2.6f, 2.5f + sway, -0.7f);
        s.quadTo(sway, 0.2f, -2.5f + sway, -0.7f);
        s.quadTo(-1.9f, -2.6f, -1.3f, -5.2f);
        s.close();
        c.drawPath(s, raw(col));
    }

    /** Fazzoletto: mezzo cerchio sulla nuca. */
    private void scarf(Canvas c, float x, float y, int col) {
        r.set(x - 1.65f, y - 1.65f, x + 1.65f, y + 1.65f);
        c.drawArc(r, 235, 200, true, raw(col));
    }

    /** Donna che cammina con la cesta sul fianco. */
    private void walker(Canvas c, float x, float y, float z, float t) {
        float s = (float) Math.sin(t * 2.4f);
        c.save();
        c.translate(x, y);
        oval(c, 0, 0, 3 * z, 0.55f * z, raw(Theme.alpha(cNear, 0.24f)));
        c.scale(z, z);
        c.translate(0, -0.18f * Math.abs(s));
        tube(c, -0.6f, -1.2f, -0.6f + 0.8f * s, -0.4f, 0.8f, Theme.blend(cNear, cLow, 0.1f));
        tube(c, 0.6f, -1.2f, 0.6f - 0.8f * s, -0.4f, 0.8f, Theme.blend(cNear, cLow, 0.1f));
        skirt(c, cloth(0xFF3F6B66), 0.22f * s);
        box(c, -1.5f, -9, 1.5f, -4.2f, 1.3f, raw(cloth(0xFFC27A6B)));
        box(c, 0.2f, -6.4f, 3.8f, -4, 0.9f, raw(cloth(0xFFDDAE5C)));
        tube(c, 0.3f, -7.8f, 1.9f, -6, 1, cloth(0xFFB66C5E));
        c.drawCircle(-0.2f, -10.4f, 1.45f, raw(cloth(0xFFC98F6E)));
        scarf(c, -0.2f, -10.4f, cloth(0xFFE0B768));
        c.restore();
    }

    // ---------- città ----------

    /** Quante finestre sono accese: sempre di più fino a mezzanotte, poi ne restano poche. */
    static float litShare(float h) {
        return table(h, 0, 0.46f, 1, 0.26f, 2, 0.12f, 3, 0.06f, 5, 0.05f, 6.5f, 0.16f, 8, 0.08f, 9, 0.03f, 15.5f, 0.03f, 17, 0.12f, 18, 0.18f, 20, 0.28f, 22, 0.38f, 24, 0.46f);
    }

    private void city(Canvas c, float hour) {
        Random rnd = new Random(34);
        float share = litShare(hour), on = ramp(0.15f, 0.6f, night);
        int[] cols = {cFar, cMid, cNear};
        // cima minima e massima di ogni fila, in frazioni dell'altezza
        float[][] tops = {{0.30f, 0.47f}, {0.43f, 0.57f}, {0.56f, 0.665f}};
        for (int l = 0; l < 3; l++) {
            float x = -PAD - rnd.nextFloat() * 4, last = 0;
            while (x < 100 + PAD) {
                float w = 8 + rnd.nextFloat() * (7 + 2 * l), y;
                do y = H * (tops[l][0] + (tops[l][1] - tops[l][0]) * rnd.nextFloat()); while (Math.abs(y - last) < 3.5f);
                last = y;
                building(c, rnd, x, y, w, l, cols[l], share, on);
                x += w + (l == 0 && rnd.nextInt(3) == 0 ? 5 : 0);
            }
        }
        // la sopraelevata: ci passano auto e tram
        float d = deck();
        raw(Theme.blend(cNear, cMid, 0.40f));
        c.drawRect(-PAD, d, 100 + PAD, d + 1.9f, p);
        c.drawRect(-PAD, d - 1.5f, 100 + PAD, d - 1.1f, p);
        for (int i = 0; i < 28; i++) c.drawRect(-PAD + i * 4, d - 1.5f, -PAD + i * 4 + 0.35f, d, p);
        for (int i = 0; i < 5; i++) {
            float px = 6 + i * 23;
            Path q = new Path();
            q.moveTo(px - 4, d + 1.8f);
            q.quadTo(px - 1.1f, d + 2.4f, px - 1.1f, d + 6);
            q.lineTo(px - 1.1f, sill + 1);
            q.lineTo(px + 1.1f, sill + 1);
            q.lineTo(px + 1.1f, d + 6);
            q.quadTo(px + 1.1f, d + 2.4f, px + 4, d + 1.8f);
            q.close();
            c.drawPath(q, p);
        }
    }

    private float deck() {
        return H * 0.725f;
    }

    /** Palazzo in silhouette: gradoni, antenne e poche finestre quadrate. */
    private void building(Canvas c, Random rnd, float x, float y, float w, int l, int col, float share, float on) {
        raw(col);
        c.drawRect(x, y, x + w + 0.1f, sill + 1, p);
        int kind = rnd.nextInt(5);
        float sh = 2 + rnd.nextFloat() * 3;
        if (kind == 0) c.drawRect(x + w * 0.22f, y - sh, x + w * 0.78f, y + 0.1f, p);
        if (kind == 1) {
            c.drawRect(x + w * 0.22f, y - sh, x + w * 0.78f, y + 0.1f, p);
            c.drawRect(x + w * 0.38f, y - sh * 1.8f, x + w * 0.62f, y, p);
            c.drawRect(x + w * 0.5f - 0.35f, y - sh * 1.8f - 5, x + w * 0.5f + 0.35f, y, p);
        }
        if (kind == 2) c.drawRect(x, y - sh, x + w * 0.45f, y + 0.1f, p);
        if (kind == 3) c.drawRect(x + w * 0.7f - 0.3f, y - 5.5f, x + w * 0.7f + 0.3f, y, p);
        float s = 0.95f + 0.12f * l, pitch = 2.25f + 0.2f * l;
        int n = Math.max(1, (int) ((w - 1) / pitch));
        float off = (w - n * pitch + pitch - s) / 2f, a0 = 0.45f + 0.25f * l;
        for (float yy = y + 2; yy < sill; yy += pitch * 1.15f) for (int i = 0; i < n; i++) {
            float k = rnd.nextFloat(), warm = rnd.nextFloat(), wx = x + off + i * pitch;
            // ogni finestra ha la sua soglia: si accendono e si spengono una alla volta
            float a = on * ramp(0f, 0.02f, share - k * 0.98f) * a0;
            int lit = warm < 0.15f ? 0xFF9FD3E8 : warm < 0.5f ? 0xFFFFE3AE : 0xFFFFC069;
            if (a > 0.01f) c.drawRect(wx, yy, wx + s, yy + s, raw(Theme.alpha(lit, a)));
            else if (k > 0.72f) c.drawRect(wx, yy, wx + s, yy + s, raw(Theme.alpha(cLow, 0.16f * (1 - on))));
        }
    }

    private void cityLife(Canvas c, float t, float hour) {
        if (el > 0.10f && wet == 0) birds(c, t);
        // il traffico segue l'orario: punta la mattina e la sera, quasi vuoto di notte
        int n = Math.round(table(hour, 0, 2, 2, 1, 5, 1, 7, 4, 8, 7, 10, 4, 13, 5, 16, 4, 18, 7, 20, 5, 24, 2));
        float d = deck(), on = ramp(0.25f, 0.6f, night);
        for (int i = 0; i < n; i++) {
            boolean right = i % 2 == 0;
            float x = (i * 23.3f + t * (5.4f + (right ? 0 : 1.1f))) % 150 - 25;
            car(c, right ? x : 100 - x, d - (right ? 0 : 0.5f), right, i % 3 == 1 ? Theme.blend(cNear, 0xFFC27A6B, 0.45f - 0.3f * night) : cNear, on);
        }
        // tram ogni tanto, tranne a notte fonda
        float x = (t * 9f) % 520 - 60;
        if (x < 150 && (hour > 5 || hour < 0.7f)) {
            for (int k = 0; k < 3; k++) {
                float l = x - k * 15.4f;
                box(c, l - 14.8f, d - 7, l, d - 0.7f, 1, raw(Theme.blend(cNear, cMid, 0.25f)));
                for (int i = 0; i < 5; i++) box(c, l - 13.7f + i * 2.8f, d - 5.7f, l - 11.7f + i * 2.8f, d - 3.3f, 0.3f, raw(Theme.blend(Theme.blend(cNear, cLow, 0.55f), 0xFFFFD78E, on)));
            }
        }
    }

    private void car(Canvas c, float x, float y, boolean right, int col, float on) {
        float d = right ? 1 : -1;
        box(c, x - 3.8f, y - 2.6f, x + 3.8f, y - 0.6f, 0.8f, raw(col));
        box(c, x - 2.2f, y - 4.1f, x + 1.9f, y - 1.8f, 1, p);
        c.drawCircle(x - 2.2f, y - 0.7f, 0.75f, raw(cNear));
        c.drawCircle(x + 2.2f, y - 0.7f, 0.75f, p);
        if (on <= 0) return;
        Path q = new Path();
        q.moveTo(x + d * 3.7f, y - 1.9f);
        q.lineTo(x + d * 11, y - 2.9f);
        q.lineTo(x + d * 11, y - 0.2f);
        q.close();
        c.drawPath(q, raw(Theme.alpha(0xFFFFE3AE, 0.20f * on)));
        c.drawCircle(x + d * 3.6f, y - 1.7f, 0.45f, raw(Theme.alpha(0xFFFFF0CC, on)));
        c.drawCircle(x - d * 3.6f, y - 1.7f, 0.4f, raw(Theme.alpha(0xFFD9605A, on)));
    }

    /** Un aereo ogni tanto: di notte si vedono solo le luci. */
    private void plane(Canvas c, float t) {
        float x = (t * 2.6f) % 420 - 60, y = top + 34 - x * 0.05f;
        if (x > 110) return;
        if (night < 0.5f) {
            c.drawLine(x - 26, y + 1.3f, x - 3, y, stroke(Theme.alpha(0xFFF3EDE0, 0.30f), 0.5f));
            c.drawLine(x - 2, y, x + 2, y - 0.2f, stroke(0xFFF3EDE0, 0.8f));
            c.drawLine(x + 0.3f, y, x - 1.3f, y + 1.6f, stroke(0xFFF3EDE0, 0.5f));
        } else {
            c.drawCircle(x, y, 0.35f, raw(0xFFF3EDE0));
            if (t % 1.4f < 0.2f) c.drawCircle(x - 1.2f, y, 0.55f, raw(0xFFD9605A));
        }
    }

    // ---------- finestra ----------

    private void room(Canvas c) {
        int dark = Theme.blend(cWood, 0xFF000000, 0.42f), lightWood = Theme.blend(cWood, 0xFFFFFFFF, 0.07f);
        c.drawRect(0, 0, 100, H, raw(cWood));
        Paint hole = raw(0xFF000000);
        hole.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        c.drawRect(WL, top, WR, sill, hole);
        p.setXfermode(null);
        // quattro vetri: ognuno con l'ombra del telaio in alto e a sinistra
        float cross = top + (sill - top) * 0.47f, half = 1.7f;
        float[] xs = {WL, 50 - half, 50 + half, WR}, ys = {top, cross - half, cross + half, sill};
        for (int i = 0; i < 4; i += 2) for (int j = 0; j < 4; j += 2) {
            raw(Theme.alpha(0xFF08070C, 0.26f));
            c.drawRect(xs[i], ys[j], xs[i + 1], ys[j] + 2.6f, p);
            c.drawRect(xs[i], ys[j] + 2.6f, xs[i] + 1.7f, ys[j + 1], p);
        }
        raw(cWood);
        c.drawRect(50 - half, top, 50 + half, sill, p);
        c.drawRect(WL, cross - half, WR, cross + half, p);
        raw(lightWood);
        c.drawRect(WL, cross + half - 0.35f, 50 - half, cross + half, p);
        c.drawRect(50 + half, cross + half - 0.35f, WR, cross + half, p);
        // sotto: davanzale e parete in ombra
        c.drawRect(0, sill, 100, H, raw(dark));
        c.drawRect(0, sill + 6.5f, 100, sill + 10, raw(Theme.alpha(0xFF000000, 0.22f)));
        c.drawRect(0, sill - 0.4f, 100, sill + 6.5f, raw(cWood));
        c.drawRect(0, sill - 0.4f, 100, sill + 1.8f, raw(lightWood));
        int ink = Theme.blend(cWood, 0xFF000000, 0.55f);
        if (kind == COUNTRY) vase(c, 17, sill + 1, ink);
        else books(c, 11, sill + 1, ink);
    }

    /** Vaso con due rami, le stesse foglie dello sfondo "Foglie". */
    private void vase(Canvas c, float x, float y, int ink) {
        int a = Theme.blend(0xFFC27A6B, cNear, 0.30f + 0.45f * night), b = Theme.blend(0xFF6F8F72, cNear, 0.35f + 0.45f * night);
        WallpaperArt.branch(c, x, y - 9, -128, 33, 21, b, new Random(4));
        WallpaperArt.branch(c, x, y - 9, -48, 25, 17, a, new Random(9));
        c.drawPath(CatArt.blob(x - 1.7f, y - 11, x + 1.7f, y - 11, x + 1.9f, y - 8.4f, x + 4.4f, y - 4.6f, x + 2.8f, y, x - 2.8f, y, x - 4.4f, y - 4.6f, x - 1.9f, y - 8.4f), raw(ink));
    }

    private void books(Canvas c, float x, float y, int ink) {
        int[] cs = {0xFF7E4A4E, 0xFFA89480, 0xFFC27A6B};
        float[][] q = {{0, 19, 2.6f}, {1.5f, 17, 2.2f}, {0.6f, 14.6f, 2.4f}};
        for (int i = 0; i < 3; i++) {
            box(c, x + q[i][0], y - q[i][2], x + q[i][1], y, 0.4f, raw(Theme.blend(cs[i], ink, 0.45f + 0.35f * night)));
            y -= q[i][2];
        }
        // tazza
        float m = x + 6.5f;
        c.drawArc(new RectF(m + 2, y - 4, m + 5.2f, y - 1.2f), -100, 200, false, stroke(ink, 0.7f));
        box(c, m - 2.8f, y - 4.8f, m + 2.8f, y, 0.9f, raw(ink));
    }
}
