package it.rex.youlauncher;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;

/**
 * Colori e caratteri di You Launcher, secondo Material You (Material 3): una palette tonale presa dallo
 * sfondo (o da un colore scelto) e i ruoli di colore di Material 3 (superficie, contenitori, primario…).
 * Tema chiaro, scuro o automatico come il telefono.
 *
 * I nomi dei campi restano quelli usati in tutta l'app: tile = superficie delle schede, tileAlt = contenitore
 * primario (le schede in evidenza), accent = primario, sub = testo secondario e così via.
 */
final class Theme {
    /** Colore di riserva per gli errori e per i pallini delle notifiche quando serve un rosso. */
    static final int RED = 0xFFB3261E;

    final boolean light;
    final boolean grey;          // non più usato: un solo tema scuro tonale
    final boolean nuovo;         // sempre vero: un solo stile, Material You
    final boolean wall;
    /** Materiale "vetro tonale": superfici tonali semitrasparenti, con lo sfondo sfocato dietro quando c'è. */
    final boolean glassUi;
    /** C'è la copia sfocata dello sfondo (applicato da You Launcher): widget e cartelle la disegnano dietro di sé. */
    final boolean glass;
    final android.graphics.Bitmap glassBmp;
    /** Icone a colori un po' più scure con il tema scuro, come il modo Scuro di iOS. */
    final boolean dimIcons;
    /** Angoli continui (squircle) per widget e schede, invece degli angoli tondi semplici. */
    final boolean smooth;
    /** Nomi sotto i widget e misura del contenuto dei widget (0,8 … 1,2). */
    final boolean widgetLabels;
    final float widgetScale;
    final boolean darkIcons;     // icone scure nelle barre di sistema
    final boolean dots;          // sempre falso: niente testo a puntini
    final boolean upperLabels;   // sempre falso: etichette normali
    final int bg, tile, tileAlt, onTile, onTileAlt, sub, accent, stroke, drawerBg, scrim;
    final int iconBg, iconFg, iconBgAlt, iconFgAlt, iconStroke, sheetBg;
    /** Colore del testo sopra il primario. */
    final int onAccent;
    /** Primario per il testo sulle schede (contrasto ≥ 4,5:1). */
    final int accentText;
    /** Ruoli in più di Material 3. */
    final int surfaceHigh, secondaryContainer, onSecondaryContainer, tertiary, tertiaryContainer, outline;
    final Palette palette;
    /** Un tono della palette fissato alla costruzione: quella del sistema cambia da sola, questo dice se è successo. */
    final int paletteKey;
    /** Testo direttamente sopra lo sfondo (At a Glance, nomi delle app): scuro solo se lo sfondo è chiaro. */
    final int onWall;
    final boolean darkOnWall;
    final Typeface numFace, labelFace, bodyFace, titleFace;

    private Theme(Context c, SharedPreferences p) {
        Fonts.init(c);
        Fonts.loadCustom(c, p.getString("font", ""));
        String mode = p.getString("mode", "auto");
        boolean sysNight = (c.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        light = "light".equals(mode) || ("auto".equals(mode) && !sysNight);
        grey = false;
        nuovo = true;
        dots = false;
        upperLabels = false;
        wall = p.getBoolean("wall", true);
        glassUi = wall && "glass".equals(p.getString("material", "tonal"));
        glassBmp = glassUi ? Glass.get(c) : null;
        glass = glassBmp != null;
        smooth = p.getBoolean("smoothCorners", true);
        widgetLabels = p.getBoolean("widgetLabels", false);
        widgetScale = Math.max(0.8f, Math.min(1.2f, p.getFloat("widgetScale", 1f)));

        Palette pal = Palette.of(c, p.getInt("accentC", 0));
        palette = pal;
        paletteKey = pal.tone(Palette.A1, 40);
        final int A1 = Palette.A1, A2 = Palette.A2, A3 = Palette.A3, N1 = Palette.N1, N2 = Palette.N2;
        // con lo sfondo visibile le schede sono appena trasparenti, così il colore dello sfondo affiora;
        // con il vetro tonale lo sono molto di più
        int a = glassUi ? (light ? 0xB8000000 : 0xA6000000) : wall ? 0xF0000000 : 0xFF000000;
        if (light) {
            bg = pal.tone(N1, 98);
            tile = a | (0x00FFFFFF & pal.tone(N2, 94));      // surfaceContainer
            surfaceHigh = pal.tone(N2, 92);                  // surfaceContainerHigh
            sheetBg = pal.tone(N1, 96);                      // surfaceContainerLow
            onTile = pal.tone(N1, 10);
            sub = pal.tone(N2, 30);                          // onSurfaceVariant
            accent = pal.tone(A1, 40);
            onAccent = pal.tone(A1, 100);
            tileAlt = a | (0x00FFFFFF & pal.tone(A1, 90));   // primaryContainer
            onTileAlt = pal.tone(A1, 10);
            secondaryContainer = pal.tone(A2, 90);
            onSecondaryContainer = pal.tone(A2, 10);
            tertiary = pal.tone(A3, 40);
            tertiaryContainer = pal.tone(A3, 90);
            outline = pal.tone(N2, 50);
            drawerBg = Theme.alpha(pal.tone(N1, 98), glassUi ? 0.72f : 0.97f);
            scrim = 0x14000000;
        } else {
            bg = pal.tone(N1, 6);
            tile = a | (0x00FFFFFF & pal.tone(N2, 12));
            surfaceHigh = pal.tone(N2, 17);
            sheetBg = pal.tone(N1, 10);
            onTile = pal.tone(N1, 90);
            sub = pal.tone(N2, 80);
            accent = pal.tone(A1, 80);
            onAccent = pal.tone(A1, 20);
            tileAlt = a | (0x00FFFFFF & pal.tone(A1, 30));
            onTileAlt = pal.tone(A1, 90);
            secondaryContainer = pal.tone(A2, 30);
            onSecondaryContainer = pal.tone(A2, 90);
            tertiary = pal.tone(A3, 80);
            tertiaryContainer = pal.tone(A3, 30);
            outline = pal.tone(N2, 60);
            drawerBg = Theme.alpha(pal.tone(N1, 6), glassUi ? 0.66f : 0.97f);
            scrim = 0x33000000;
        }
        // nessun bordo: in Material 3 le schede si distinguono per il tono, non per il contorno
        stroke = 0;
        // icone a tema con gli stessi colori delle icone a tema di Android 13 sulla home dei Pixel
        iconBg = light ? pal.tone(A1, 90) : pal.tone(N1, 20);
        iconFg = light ? pal.tone(N2, 30) : pal.tone(A1, 90);
        iconBgAlt = 0xFF000000 | tileAlt;
        iconFgAlt = onTileAlt;
        iconStroke = 0;
        numFace = Fonts.custom != null ? Fonts.custom : Fonts.light;
        labelFace = Fonts.custom != null ? Fonts.custom : Fonts.medium;
        titleFace = Fonts.custom != null ? Fonts.custom : Fonts.regular;
        bodyFace = Fonts.custom != null ? Fonts.custom : Fonts.regular;
        darkIcons = light;
        dimIcons = !light && p.getBoolean("dimIcons", true);
        darkOnWall = wall ? wallpaperIsLight(c) : light;
        onWall = darkOnWall ? 0xFF1B1B1F : 0xFFFFFFFF;
        accentText = textOn(accent, 0xFF000000 | tile, light);
    }

    /** Lo sfondo del telefono chiede testo scuro (Android 8.1+ lo dice, come per la home dei Pixel). */
    private static boolean wallpaperIsLight(Context c) {
        if (android.os.Build.VERSION.SDK_INT < 27) return false;
        try {
            android.app.WallpaperColors wc = android.app.WallpaperManager.getInstance(c)
                    .getWallpaperColors(android.app.WallpaperManager.FLAG_SYSTEM);
            if (wc == null) return false;
            if (android.os.Build.VERSION.SDK_INT >= 31)
                return (wc.getColorHints() & android.app.WallpaperColors.HINT_SUPPORTS_DARK_TEXT) != 0;
            return Color.luminance(wc.getPrimaryColor().toArgb()) > 0.6f;
        } catch (Throwable e) {
            return false;
        }
    }

    /** Rapporto di contrasto WCAG tra due colori opachi. */
    static double contrast(int a, int b) {
        double la = Color.luminance(0xFF000000 | a), lb = Color.luminance(0xFF000000 | b);
        return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
    }

    /** Avvicina il colore al nero (tema chiaro) o al bianco (scuro) quel tanto che basta per 4,5:1 su ref. */
    private static int textOn(int col, int ref, boolean light) {
        int target = light ? 0xFF000000 : 0xFFFFFFFF;
        for (int i = 0; i <= 20; i++) {
            int c = blend(col, target, i * 0.05f);
            if (contrast(c, ref) >= 4.5) return 0xFF000000 | c;
        }
        return target;
    }

    /**
     * Rettangolo con angoli continui (squircle, curvatura senza scatti) come le forme di Void e One UI:
     * ogni angolo è un quarto di superellisse un po' più ampio del raggio, così appare morbido come un raggio r.
     */
    static android.graphics.Path smoothRect(float l, float t, float r, float b, float radius) {
        android.graphics.Path path = new android.graphics.Path();
        float w = r - l, h = b - t;
        float s = Math.min(radius * 1.28f, Math.min(w, h) / 2f);
        int n = 14;
        // angoli: in alto a destra, in basso a destra, in basso a sinistra, in alto a sinistra
        float[][] c = {{r - s, t + s, 0}, {r - s, b - s, 1}, {l + s, b - s, 2}, {l + s, t + s, 3}};
        boolean first = true;
        for (float[] k : c) {
            double a0 = -Math.PI / 2 + k[2] * Math.PI / 2;
            for (int i = 0; i <= n; i++) {
                double a = a0 + (Math.PI / 2) * i / n;
                double cs = Math.cos(a), sn = Math.sin(a);
                // superellisse con esponente 4: |x|^4 + |y|^4 = 1
                float x = k[0] + (float) (Math.signum(cs) * Math.pow(Math.abs(cs), 0.5) * s);
                float y = k[1] + (float) (Math.signum(sn) * Math.pow(Math.abs(sn), 0.5) * s);
                if (first) {
                    path.moveTo(x, y);
                    first = false;
                } else path.lineTo(x, y);
            }
        }
        path.close();
        return path;
    }

    /** Raggio degli angoli delle schede: forma "extra large" di Material 3 (28dp), mai oltre metà del lato. */
    static float radius(float minSide, float dp) {
        return Math.min(minSide * 0.5f, 28f * dp);
    }

    static Theme build(Context c, SharedPreferences p) {
        return new Theme(c, p);
    }

    /** Cambia quando cambia qualcosa che richiede di ridisegnare il launcher. */
    static String signature(SharedPreferences p) {
        return p.getString("mode", "auto") + "|"
                + p.getString("icons", "auto") + "|" + p.getBoolean("wall", true) + "|"
                + p.getBoolean("labels", true) + "|" + p.getInt("wallVer", 0) + "|"
                + p.getString("iconPack", "") + "|"
                + p.getBoolean("anim", true) + "|" + p.getInt("accentC", 0) + "|" + p.getInt("iconShape", 0) + "|"
                + p.getFloat("iconScale", 1f) + "|" + p.getInt("rows", 0) + "|" + p.getString("font", "") + "|"
                + p.getInt("dockMax", 5) + "|" + p.getString("dockStyle", "bar") + "|" + p.getBoolean("dockBg", false) + "|" + p.getBoolean("hideStatus", false) + "|"
                + p.getString("material", "tonal") + "|" + p.getBoolean("dimIcons", true) + "|" + p.getBoolean("smoothCorners", true) + "|"
                + p.getBoolean("widgetLabels", false) + "|" + p.getFloat("widgetScale", 1f) + "|" + p.getString("drawerStyle", "pixel") + "|" + p.getString("widgetSkin", "you") + p.getInt("widgetHue", 0);
    }

    static int blend(int a, int b, float t) {
        int aa = (int) (Color.alpha(a) + (Color.alpha(b) - Color.alpha(a)) * t);
        int r = (int) (Color.red(a) + (Color.red(b) - Color.red(a)) * t);
        int g = (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * t);
        int bl = (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t);
        return Color.argb(aa, r, g, bl);
    }

    static int alpha(int color, float a) {
        return (color & 0x00FFFFFF) | (Math.round(Color.alpha(color) * a) << 24);
    }
}
