package it.rex.youlauncher;

import android.graphics.Canvas;
import android.graphics.Paint;


/** Funzioni di disegno condivise: numeri, etichette e icone (simboli Material). */
final class Draw {

    // Icone a puntini 9x9: '#' = colore principale, 'R' = colore d'accento.
    static final String[] SUN = {
            "....#....", ".#.....#.", "...###...", "..#####..", "#.##R##.#",
            "..#####..", "...###...", ".#.....#.", "....#...."};
    static final String[] PARTLY = {"R..R..R..", ".RRRRR...", "RRRRRR...", ".RR.##...", "R.######.", ".########", "#########", ".#######.", "........."};
    static final String[] CLOUD = {
            ".........", "..##.....", ".####.##.", ".########", "#########",
            "#########", ".#######.", ".........", "........."};
    static final String[] RAIN = {
            "..##.....", ".####.##.", ".########", "#########", ".#######.",
            ".........", ".R..R..R.", "R..R..R..", "........."};
    static final String[] SNOW = {
            "..##.....", ".####.##.", ".########", "#########", ".#######.",
            ".........", "#...#...#", "..#...#..", "#...#...#"};
    static final String[] FOG = {
            "#######..", ".........", "..#######", ".........", "#########",
            ".........", ".#######.", ".........", "........."};
    static final String[] STORM = {"...###...", ".#######.", "#########", "#########", ".##RR###.", "...RR....", "..RRRR...", "....RR...", "....R...."};
    static final String[] BELL = {
            "....#....", "...###...", "..#####..", "..#####..", "..#####..",
            ".#######.", "#########", ".........", "....R...."};
    static final String[] BOLT = {"....###..", "...###...", "..###....", ".#######.", "....###..", "...###...", "..###....", ".##......", "........."};
    static final String[] SEARCH = {
            "..###....", ".#...#...", "#.....#..", "#.....#..", "#.....#..",
            ".#...#...", "..###.#..", ".......#.", "........#"};
    static final String[] STEPS = {
            ".##......", "####.....", "####.....", "####..##.", ".##..####",
            ".....####", ".##..####", ".##...##.", "......##."};
    static final String[] PHOTO = {
            "#########", "#.......#", "#....RR.#", "#....RR.#", "#.#.....#",
            "####..#.#", "#####.###", "#########", "........."};
    static final String[] PLUS = {".......", "...#...", "...#...", ".#####.", "...#...", "...#...", "......."};

    static String[] weatherIcon(int code) {
        if (code == 0) return SUN;
        if (code <= 2) return PARTLY;
        if (code == 3) return CLOUD;
        if (code == 45 || code == 48) return FOG;
        if ((code >= 71 && code <= 77) || code == 85 || code == 86) return SNOW;
        if (code >= 95) return STORM;
        if (code >= 51) return RAIN;
        return CLOUD;
    }

    /** Animazioni dei widget (ricarica e simili). */
    static boolean anim = true;

    static float easeOutBack(float t) {
        float c1 = 1.70158f, c3 = c1 + 1f;
        float u = t - 1f;
        return 1f + c3 * u * u * u + c1 * u * u;
    }

    /**
     * Numeri e titoli grandi nel carattere dei numeri (forceDots e progress restano per compatibilità e non cambiano nulla).
     * align: -1 sinistra, 0 centro, 1 destra. (ax, cy) = ancoraggio orizzontale e centro verticale.
     */
    /** Carattere del widget che si sta disegnando (null = quello del tema). Solo dal thread dell'interfaccia. */
    static android.graphics.Typeface face;
    /** Carattere delle cifre grandi scelto dal look del widget (null = quello del tema). */
    static android.graphics.Typeface numFace;
    /** Look "Puntini": cifre e simboli disegnati a cerchi. */
    static boolean dots;

    static float big(Canvas cv, Theme th, String text, float ax, float cy, float h, float maxW,
                     int color, String accentChars, int accent, int align, Paint p, boolean forceDots) {
        return big(cv, th, text, ax, cy, h, maxW, color, accentChars, accent, align, p, forceDots, null);
    }

    static float big(Canvas cv, Theme th, String text, float ax, float cy, float h, float maxW,
                     int color, String accentChars, int accent, int align, Paint p, boolean forceDots,
                     float[] progress) {
        if (dots && DotFont.can(text)) return DotFont.draw(cv, text, ax, cy, h, maxW, color, accentChars, accent, align, p);
        p.setStyle(Paint.Style.FILL);
        p.setTypeface(face != null ? face : numFace != null ? numFace : th.numFace);
        p.setTextSize(h * 1.38f);
        float w = p.measureText(text);
        if (w > maxW) {
            p.setTextSize(p.getTextSize() * maxW / w);
            w = maxW;
        }
        float x = align < 0 ? ax : align == 0 ? ax - w / 2f : ax - w;
        float base = cy + p.getTextSize() * 0.36f;
        for (int i = 0; i < text.length(); i++) {
            String s = String.valueOf(text.charAt(i));
            p.setColor(accentChars != null && accentChars.contains(s) ? accent : color);
            cv.drawText(s, x, base, p);
            x += p.measureText(s);
        }
        return w;
    }

    /** Etichetta piccola nel carattere delle etichette. */
    static float label(Canvas cv, Theme th, String s, float ax, float baseline, float size,
                       int color, int align, Paint p, float maxW) {
        p.setStyle(Paint.Style.FILL);
        p.setTypeface(face != null ? face : th.labelFace);
        p.setTextSize(size);
        p.setColor(color);
        s = T.t(s);
        if (th.upperLabels) s = s.toUpperCase(T.loc());
        p.setLetterSpacing(th.upperLabels ? 0.04f : 0f);
        float w = p.measureText(s);
        if (maxW > 0 && w > maxW) {
            p.setTextSize(size * maxW / w);
            w = maxW;
        }
        float x = align < 0 ? ax : align == 0 ? ax - w / 2f : ax - w;
        cv.drawText(s, x, baseline, p);
        p.setLetterSpacing(0f);
        return w;
    }

    static void icon(Canvas cv, String[] pat, float cx, float cy, float size, Paint p, int color, int accent) {
        icon(cv, pat, cx, cy, size, p, color, accent, true);
    }

    /** Icona: il simbolo Material corrispondente (pieno o a contorno); a puntini solo se il carattere manca. */
    static void icon(Canvas cv, String[] pat, float cx, float cy, float size, Paint p, int color, int accent, boolean fill) {
        if (!dots && Symbols.draw(cv, Symbols.of(pat), cx, cy, size, p, color, fill)) return;
        int n = pat.length, w = 0;
        int minX = Integer.MAX_VALUE, maxX = -1, minY = Integer.MAX_VALUE, maxY = -1;
        for (int row = 0; row < n; row++) {
            String r0 = pat[row];
            w = Math.max(w, r0.length());
            for (int col = 0; col < r0.length(); col++) {
                if (r0.charAt(col) == '.') continue;
                minX = Math.min(minX, col);
                maxX = Math.max(maxX, col);
                minY = Math.min(minY, row);
                maxY = Math.max(maxY, row);
            }
        }
        if (maxX < 0) return;
        float pitch = size / Math.max(n, w);
        // si centra il disegno vero, non la griglia: righe o colonne vuote su un lato non lo spostano più
        float x0 = cx - (minX + maxX + 1) * pitch / 2f;
        float y0 = cy - (minY + maxY + 1) * pitch / 2f;
        float r = pitch * 0.4f;
        p.setStyle(Paint.Style.FILL);
        for (int row = 0; row < n; row++) {
            for (int col = 0; col < pat[row].length(); col++) {
                char ch = pat[row].charAt(col);
                if (ch == '.') continue;
                p.setColor(ch == 'R' ? accent : color);
                cv.drawCircle(x0 + col * pitch + pitch / 2f, y0 + row * pitch + pitch / 2f, r, p);
            }
        }
    }

    private Draw() {}
}
