package it.rex.youlauncher;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

/**
 * Forme per le icone delle app e per i widget, come la scelta della forma di Android 16.
 * I numeri sono salvati nelle impostazioni: le forme nuove si aggiungono in fondo.
 */
final class Shapes {
    static final int COUNT = 12;
    /** Solo per i widget: pillola, cerchio o rettangolo arrotondato secondo la misura. */
    static final int AUTO = -1;
    /** Nessuna scelta: vale la forma della sezione (o categoria) e poi quella generale. */
    static final int INHERIT = -2;

    static String[] names() {
        return new String[]{T.t("Cerchio"), "Squircle", T.t("Quadrato arrotondato"), T.t("Quadrato"),
                T.t("Arco"), T.t("Biscotto a 4 lati"), T.t("Biscotto a 7 lati"), T.t("Trifoglio"),
                T.t("Biscotto a 12 lati"), T.t("Fiore"), T.t("Goccia"), T.t("Foglia")};
    }

    static String name(int id) {
        return id == INHERIT ? T.t("Come il tema") : id == AUTO ? T.t("Automatica") : names()[clamp(id)];
    }

    static int clamp(int id) {
        return Math.max(0, Math.min(COUNT - 1, id));
    }

    static int parse(String s, int def) {
        try {
            return Math.max(INHERIT, Math.min(COUNT - 1, Integer.parseInt(s)));
        } catch (Exception e) {
            return def;
        }
    }

    /** La forma dentro W × H, con un margine su ogni lato. Sulle misure molto allungate le forme a lobi diventano pillole. */
    static Path path(int id, float W, float H, float inset) {
        Path p = new Path();
        float l = inset, t = inset, r = W - inset, b = H - inset, w = r - l, h = b - t, m = Math.min(w, h);
        switch (id) {
            case 1: return Theme.smoothRect(l, t, r, b, m / 2f);
            case 2: round(p, l, t, r, b, m * 0.24f, m * 0.24f, m * 0.24f, m * 0.24f); break;
            case 3: round(p, l, t, r, b, m * 0.06f, m * 0.06f, m * 0.06f, m * 0.06f); break;
            case 4: {
                float R = Math.min(w / 2f, h * 0.8f), c = m * 0.16f;
                round(p, l, t, r, b, R, R, c, c);
                break;
            }
            case 5: lobes(p, l, t, w, h, 4, 0.075f); break;
            case 6: lobes(p, l, t, w, h, 7, 0.06f); break;
            case 7: lobes(p, l, t, w, h, 4, 0.2f); break;
            case 8: lobes(p, l, t, w, h, 12, 0.04f); break;
            case 9: lobes(p, l, t, w, h, 8, 0.1f); break;
            case 10: round(p, l, t, r, b, m / 2f, m / 2f, m * 0.1f, m / 2f); break;
            case 11: round(p, l, t, r, b, m / 2f, m * 0.12f, m / 2f, m * 0.12f); break;
            default: round(p, l, t, r, b, m / 2f, m / 2f, m / 2f, m / 2f);
        }
        return p;
    }

    private static void round(Path p, float l, float t, float r, float b, float tl, float tr, float br, float bl) {
        p.addRoundRect(new android.graphics.RectF(l, t, r, b), new float[]{tl, tl, tr, tr, br, br, bl, bl}, Path.Direction.CW);
    }

    /** Cerchio con n lobi morbidi, profondi quanto depth (0..1); i lobi puntano in alto. */
    private static void lobes(Path p, float l, float t, float w, float h, int n, float depth) {
        float m = Math.min(w, h);
        if (Math.max(w, h) > m * 1.6f) {
            round(p, l, t, l + w, t + h, m / 2f, m / 2f, m / 2f, m / 2f);
            return;
        }
        float cx = l + w / 2f, cy = t + h / 2f, base = 1f / (1f + depth);
        int steps = 240;
        for (int i = 0; i <= steps; i++) {
            double a = Math.PI * 2 * i / steps;
            float k = base * (1f + depth * (float) Math.cos(n * (a + Math.PI / 2)));
            float x = cx + (float) Math.cos(a) * k * w / 2f, y = cy + (float) Math.sin(a) * k * h / 2f;
            if (i == 0) p.moveTo(x, y);
            else p.lineTo(x, y);
        }
        p.close();
    }

    /** Quanta parte del lato corto va lasciata libera perché il contenuto non finisca fuori dalla forma. */
    static float inset(int id) {
        switch (id) {
            case 0: return 0.22f;
            case 1: return 0.06f;
            case 4: return 0.16f;
            case 5: case 8: return 0.14f;
            case 6: return 0.16f;
            case 7: return 0.34f;
            case 9: case 10: case 11: return 0.2f;
            default: return 0f;
        }
    }

    /** Esempio della forma in un colore pieno (per i menu). */
    static Bitmap sample(int id, int size, int color) {
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        Canvas c = new Canvas(b);
        if (id >= 0) c.drawPath(path(id, size, size, 0), p);
        else {
            // automatica: le tre schede che il widget può diventare
            float g = size * 0.08f, h = (size - g) / 2f;
            c.drawRoundRect(0, 0, size, h, h / 2f, h / 2f, p);
            c.drawCircle(h / 2f, size - h / 2f, h / 2f, p);
            c.drawRoundRect(h + g, size - h, size, size, h * 0.28f, h * 0.28f, p);
        }
        return b;
    }

    private Shapes() {}
}
