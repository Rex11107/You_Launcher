package it.rex.youlauncher;

import android.app.WallpaperColors;
import android.app.WallpaperManager;
import android.content.Context;
import android.os.Build;

/**
 * Palette tonale Material You. Su Android 12 e successivi è quella del sistema, presa dallo sfondo
 * (android.R.color.system_accent1_*, system_neutral1_* …). Sulle versioni precedenti la si calcola qui
 * dal colore principale dello sfondo, o da un colore scelto, con lo stesso schema di toni.
 *
 * I toni vanno da 0 (nero) a 100 (bianco), come in Material 3: tone(a1, 40) è il primario del tema chiaro,
 * tone(a1, 80) quello del tema scuro.
 */
final class Palette {
    /** Colore di partenza di Material 3 quando non c'è niente da cui prendere i colori. */
    static final int BASELINE = 0xFF6750A4;

    /** Famiglie di toni: tre d'accento e due neutre, come nel sistema. */
    static final int A1 = 0, A2 = 1, A3 = 2, N1 = 3, N2 = 4;

    private final Context c;
    private final boolean system;
    private final float hue;
    private final float sat;

    private Palette(Context c, boolean system, int seed) {
        this.c = c;
        this.system = system;
        float[] hsl = hsl(seed);
        hue = hsl[0];
        sat = hsl[1];
    }

    /**
     * seed = 0: colori dinamici dallo sfondo (sistema su Android 12+, calcolati prima).
     * seed ≠ 0: colore scelto dall'utente, su ogni versione.
     */
    static Palette of(Context c, int seed) {
        if (seed != 0) return new Palette(c, false, seed);
        int live = ShaderWallpaper.activeSeed(c);
        if (Build.VERSION.SDK_INT >= 31) {
            Palette sys = new Palette(c, true, BASELINE);
            // con uno sfondo animato del launcher alcuni telefoni tengono i colori dello sfondo di prima:
            // se la tinta del sistema è lontana da quella della scena, la palette si calcola qui
            if (live == 0 || hueGap(sys.tone(A1, 40), live) < 40f) return sys;
        }
        if (live != 0) return new Palette(c, false, live);
        return new Palette(c, false, wallpaperSeed(c));
    }

    private static float hueGap(int a, int b) {
        float d = Math.abs(hsl(a)[0] - hsl(b)[0]) % 360f;
        return d > 180f ? 360f - d : d;
    }

    /** Colore della famiglia f al tono t (0..100). */
    int tone(int f, int t) {
        if (system) {
            Integer v = systemTone(f, t);
            if (v != null) return v;
        }
        return computed(f, t);
    }

    // ---------- toni del sistema (Android 12+) ----------

    /** Tono del sistema più vicino: il sistema ne offre 13 per famiglia (0, 10, 50, 100 … 900, 1000). */
    private Integer systemTone(int f, int t) {
        if (Build.VERSION.SDK_INT < 31) return null;
        // shade di Android: 0 = tono 100 (bianco), 1000 = tono 0 (nero), 500 ≈ tono 50
        int[] shades = {0, 10, 50, 100, 200, 300, 400, 500, 600, 700, 800, 900, 1000};
        int[] tones = {100, 99, 95, 90, 80, 70, 60, 50, 40, 30, 20, 10, 0};
        int best = 0;
        for (int i = 1; i < tones.length; i++) if (Math.abs(tones[i] - t) < Math.abs(tones[best] - t)) best = i;
        int id = systemId(f, shades[best]);
        if (id == 0) return null;
        try {
            int col = c.getColor(id);
            if (tones[best] == t) return col;
            // tono intermedio (es. 6, 12, 17 per le superfici): si mescola con il vicino
            int other = best + (t > tones[best] ? -1 : 1);
            if (other < 0 || other >= tones.length) return col;
            int id2 = systemId(f, shades[other]);
            if (id2 == 0) return col;
            float k = Math.abs(t - tones[best]) / (float) Math.abs(tones[other] - tones[best]);
            return Theme.blend(col, c.getColor(id2), k);
        } catch (Exception e) {
            return null;
        }
    }

    private static int systemId(int f, int shade) {
        if (Build.VERSION.SDK_INT < 31) return 0;
        String fam = f == A1 ? "system_accent1_" : f == A2 ? "system_accent2_" : f == A3 ? "system_accent3_"
                : f == N1 ? "system_neutral1_" : "system_neutral2_";
        try {
            return android.R.color.class.getField(fam + shade).getInt(null);
        } catch (Exception e) {
            return 0;
        }
    }

    // ---------- toni calcolati (Android 8-11, o colore scelto) ----------

    private int computed(int f, int t) {
        float h = hue, s;
        switch (f) {
            // un colore di partenza quasi grigio resta grigio, invece di prendere una tinta che non ha
            case A1: s = grey() ? sat : Math.max(sat, 0.45f); break;
            case A2: s = Math.min(sat, 1f) * 0.35f; break;
            case A3: h = (hue + 60f) % 360f; s = grey() ? sat : Math.max(sat, 0.4f) * 0.75f; break;
            case N1: s = 0.06f; break;
            default: s = 0.12f; break;
        }
        // la saturazione si spegne verso il bianco e il nero, come nei toni veri
        float l = t / 100f;
        float edge = 1f - Math.abs(l - 0.5f) * 2f;
        float ss = s * (0.35f + 0.65f * (float) Math.sqrt(Math.max(0f, edge)));
        if (f == N1 || f == N2 || t <= 0 || t >= 100) return rgb(h, ss, l);
        // un giallo e un blu con la stessa "l" non sono chiari uguale: si cerca quella che dà il tono giusto
        // all'occhio (L* da 0 a 100, come in Material 3), così il testo si legge con ogni colore
        float lo = 0, hi = 1;
        for (int i = 0; i < 12; i++) {
            float mid = (lo + hi) / 2f;
            if (lstar(rgb(h, ss, mid)) < t) lo = mid;
            else hi = mid;
        }
        return rgb(h, ss, (lo + hi) / 2f);
    }

    private boolean grey() {
        return sat < 0.08f;
    }

    /** Da tinta, saturazione e luminosità (HSL) a colore opaco. */
    static int rgb(float h, float s, float l) {
        float a = s * Math.min(l, 1 - l);
        int[] c = new int[3];
        int[] n = {0, 8, 4};
        for (int i = 0; i < 3; i++) {
            float k = (n[i] + h / 30f) % 12f;
            c[i] = Math.max(0, Math.min(255, Math.round(255 * (l - a * Math.max(-1f, Math.min(1f, Math.min(k - 3f, 9f - k)))))));
        }
        return 0xFF000000 | c[0] << 16 | c[1] << 8 | c[2];
    }

    /** Luminosità percepita (L*), da 0 a 100. */
    static float lstar(int col) {
        double y = 0.2126 * lin(col >> 16 & 255) + 0.7152 * lin(col >> 8 & 255) + 0.0722 * lin(col & 255);
        return (float) (y <= 0.008856 ? y * 903.3 : 116 * Math.cbrt(y) - 16);
    }

    private static double lin(int v) {
        double x = v / 255.0;
        return x <= 0.04045 ? x / 12.92 : Math.pow((x + 0.055) / 1.055, 2.4);
    }

    /** Solo per le prove: la palette calcolata da un colore, senza telefono. */
    static Palette from(int seed) {
        return new Palette(null, false, seed);
    }

    private static float[] hsl(int col) {
        float r = (col >> 16 & 255) / 255f, g = (col >> 8 & 255) / 255f, b = (col & 255) / 255f;
        float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
        float l = (max + min) / 2f, h = 0, s = 0;
        if (max != min) {
            float d = max - min;
            s = l > 0.5f ? d / (2f - max - min) : d / (max + min);
            if (max == r) h = (g - b) / d + (g < b ? 6 : 0);
            else if (max == g) h = (b - r) / d + 2;
            else h = (r - g) / d + 4;
            h *= 60f;
        }
        return new float[]{h, s, l};
    }

    /** Colore principale dello sfondo (Android 8.1+), o quello di base se lo sfondo è quasi grigio. */
    static int wallpaperSeed(Context c) {
        if (Build.VERSION.SDK_INT < 27) return BASELINE;
        try {
            WallpaperColors wc = WallpaperManager.getInstance(c).getWallpaperColors(WallpaperManager.FLAG_SYSTEM);
            if (wc == null) return BASELINE;
            int col = wc.getPrimaryColor().toArgb();
            return hsl(col)[1] < 0.12f ? BASELINE : col;
        } catch (Throwable e) {
            return BASELINE;
        }
    }
}
