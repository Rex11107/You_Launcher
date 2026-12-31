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
    /** Al posto di un colore scelto: i colori del sistema così come sono. */
    static final int ANDROID = 1;

    /** Il tema segue lo sfondo (o Android), non un colore scelto. */
    static boolean dynamic(int seed) {
        return seed == 0 || seed == ANDROID;
    }

    /** Famiglie di toni: tre d'accento e due neutre, come nel sistema. */
    static final int A1 = 0, A2 = 1, A3 = 2, N1 = 3, N2 = 4;

    private final Context c;
    private final boolean system;
    private final float hue;
    private final float sat;
    /** Il secondario del sistema è di tutt'altra tinta: si calcola qui da quello principale. */
    private final boolean second;

    private Palette(Context c, boolean system, int seed) {
        this(c, system, seed, false);
    }

    private Palette(Context c, boolean system, int seed, boolean second) {
        this.c = c;
        this.system = system;
        this.second = second;
        float[] hsl = hsl(seed);
        hue = hsl[0];
        sat = second ? Math.max(hsl[1], 0.45f) : hsl[1];
    }

    /**
     * Con certi stili Android abbina al verde un secondario marrone: su barre, cerchi e cursori (superfici grandi) sembra
     * che il tema sia marrone. Il secondario deve restare una versione spenta del principale, come nello stile di base.
     */
    static boolean clash(int first, int second) {
        return hsl(first)[1] >= 0.08f && hsl(second)[1] >= 0.08f && hueGap(first, second) > 35f;
    }

    /**
     * seed = 0: colori dinamici dallo sfondo (sistema su Android 12+, calcolati prima).
     * seed = ANDROID: sempre e solo i colori del sistema. Altri: colore scelto dall'utente, su ogni versione.
     */
    static Palette of(Context c, int seed) {
        if (seed == ANDROID && Build.VERSION.SDK_INT >= 31) return new Palette(c, true, BASELINE);
        if (seed != 0 && seed != ANDROID) return new Palette(c, false, seed);
        int live = ShaderWallpaper.activeSeed(c);
        if (live == 0) {
            int[] own = Glass.colors(c);
            if (own.length > 0) live = own[0];
        }
        if (Build.VERSION.SDK_INT >= 31) {
            Palette sys = new Palette(c, true, BASELINE);
            // Android guarda quanto un colore è esteso (un fondo beige dà un tema marrone), segue l'ultimo sfondo cambiato
            // anche se è quello della schermata di blocco, e con uno sfondo animato a volte tiene i colori di prima:
            // se la sua tinta è lontana da quella che si vede sulla home, la palette si calcola qui
            if (live == 0 || hueGap(sys.tone(A1, 40), live) < 30f)
                return clash(sys.tone(A1, 40), sys.tone(A2, 40)) ? new Palette(c, true, sys.tone(A1, 40), true) : sys;
        }
        if (live != 0) return new Palette(c, false, live);
        return new Palette(c, false, wallpaperSeed(c));
    }

    static float hueGap(int a, int b) {
        float d = Math.abs(hsl(a)[0] - hsl(b)[0]) % 360f;
        return d > 180f ? 360f - d : d;
    }

    /** Colore della famiglia f al tono t (0..100). */
    int tone(int f, int t) {
        if (system && !(second && f == A2)) {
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

    /** Lo stesso colore più chiaro o più scuro: stessa tinta, luminosità percepita l (0..100). */
    static int relight(int col, float l) {
        float[] k = hsl(col);
        float lo = 0, hi = 1;
        for (int i = 0; i < 12; i++) {
            float mid = (lo + hi) / 2f;
            if (lstar(rgb(k[0], k[1], mid)) < l) lo = mid;
            else hi = mid;
        }
        return rgb(k[0], k[1], (lo + hi) / 2f);
    }

    /** Quanto due colori sembrano diversi: la luminosità conta di più, poi la tinta. */
    static double distance(int a, int b) {
        double l = lstar(a) - lstar(b), r = (a >> 16 & 255) - (b >> 16 & 255), g = (a >> 8 & 255) - (b >> 8 & 255), u = (a & 255) - (b & 255);
        return Math.abs(l) * 2 + Math.sqrt(r * r + g * g + u * u) / 4;
    }

    private static double lin(int v) {
        double x = v / 255.0;
        return x <= 0.04045 ? x / 12.92 : Math.pow((x + 0.055) / 1.055, 2.4);
    }

    /** Solo per le prove: la palette calcolata da un colore, senza telefono. */
    static Palette from(int seed) {
        return new Palette(null, false, seed);
    }

    static float[] hsl(int col) {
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

    /**
     * Colori che si notano in un'immagine, dal più importante; vuoto se è quasi grigia. Un fondo beige o grigiastro
     * copre molta superficie ma non è "il colore" dello sfondo: conta quanto un colore è vivo, non solo quanto è esteso.
     */
    static int[] seeds(int[] px) {
        final int bins = 36;
        double[] sum = new double[bins], r = new double[bins], g = new double[bins], b = new double[bins];
        double all = 0;
        for (int col : px) {
            float[] k = hsl(col);
            int cr = col >> 16 & 255, cg = col >> 8 & 255, cb = col & 255, max = Math.max(cr, Math.max(cg, cb)), min = Math.min(cr, Math.min(cg, cb));
            float live = (max - min) / (float) Math.max(60, max); // intensità; sul quasi nero le differenze non si vedono
            boolean sand = k[0] > 12f && k[0] < 55f && live < 0.45f; // beige, sabbia e legno: accanto a un colore vero contano meno
            float from = sand ? 0.11f : 0.06f;
            if (live < from) continue;
            double w = Math.min(0.5f, live - from + 0.02f) * (k[2] > 0.72f ? 0.35 : 1) * (sand ? 0.35 : 1); // i toni pallidi sono quasi sempre il fondo
            int i = Math.min(bins - 1, (int) (k[0] / 360f * bins));
            sum[i] += w;
            r[i] += w * cr;
            g[i] += w * cg;
            b[i] += w * cb;
            all += w;
        }
        java.util.List<Integer> out = new java.util.ArrayList<>();
        if (all < px.length * 0.004) return new int[0];
        boolean[] used = new boolean[bins];
        while (out.size() < 4) {
            int best = -1;
            double top = 0;
            for (int i = 0; i < bins; i++) {
                if (used[i]) continue;
                double s = 0;
                for (int d = -2; d <= 2; d++) if (!used[(i + d + bins) % bins]) s += sum[(i + d + bins) % bins] * (d == 0 ? 1.01 : 1);
                if (s > top) {
                    top = s;
                    best = i;
                }
            }
            if (best < 0 || top < all * 0.06) break;
            double w = 0, cr = 0, cg = 0, cb = 0;
            for (int d = -2; d <= 2; d++) {
                int i = (best + d + bins) % bins;
                if (used[i]) continue;
                w += sum[i];
                cr += r[i];
                cg += g[i];
                cb += b[i];
            }
            for (int d = -3; d <= 3; d++) used[(best + d + bins) % bins] = true;
            out.add(0xFF000000 | (int) (cr / w) << 16 | (int) (cg / w) << 8 | (int) (cb / w));
        }
        int[] o = new int[out.size()];
        for (int i = 0; i < o.length; i++) o[i] = out.get(i);
        return o;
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
