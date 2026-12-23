package it.rex.youlauncher;

import android.graphics.Canvas;
import android.graphics.Paint;

/**
 * Cifre e lettere a puntini del look "Puntini", su una griglia 5 × 7 disegnata per questo progetto:
 * nessun file di caratteri, solo cerchi. Serve per numeri grandi e parole brevi; i testi restano normali.
 */
final class DotFont {
    private static final String CHARS = "0123456789:%°-.↑↓ ABCDEFGHIJKLMNOPQRSTUVWXYZ";
    /** Per ogni carattere sette righe, dall'alto in basso; ogni riga è un numero binario, larghezza a parte. */
    private static final int[][] ROWS = {
            {14, 17, 17, 17, 17, 17, 14}, {4, 12, 4, 4, 4, 4, 14}, {14, 17, 1, 6, 8, 16, 31}, {30, 1, 1, 14, 1, 1, 30}, {2, 6, 10, 18, 31, 2, 2},
            {31, 16, 30, 1, 1, 17, 14}, {6, 8, 16, 30, 17, 17, 14}, {31, 1, 2, 4, 4, 8, 8}, {14, 17, 17, 14, 17, 17, 14}, {14, 17, 17, 15, 1, 2, 12},
            {0, 0, 1, 0, 1, 0, 0}, {25, 25, 2, 4, 8, 19, 19}, {2, 5, 2, 0, 0, 0, 0}, {0, 0, 0, 7, 0, 0, 0}, {0, 0, 0, 0, 0, 0, 1},
            {4, 14, 21, 4, 4, 4, 4}, {4, 4, 4, 4, 21, 14, 4}, {0, 0, 0, 0, 0, 0, 0},
            {14, 17, 17, 31, 17, 17, 17}, {30, 17, 17, 30, 17, 17, 30}, {14, 17, 16, 16, 16, 17, 14}, {30, 17, 17, 17, 17, 17, 30}, {31, 16, 16, 30, 16, 16, 31},
            {31, 16, 16, 30, 16, 16, 16}, {14, 17, 16, 23, 17, 17, 14}, {17, 17, 17, 31, 17, 17, 17}, {7, 2, 2, 2, 2, 2, 7}, {1, 1, 1, 1, 1, 17, 14},
            {17, 18, 20, 24, 20, 18, 17}, {16, 16, 16, 16, 16, 16, 31}, {17, 27, 21, 21, 17, 17, 17}, {17, 25, 21, 19, 17, 17, 17}, {14, 17, 17, 17, 17, 17, 14},
            {30, 17, 17, 30, 16, 16, 16}, {14, 17, 17, 17, 21, 18, 13}, {30, 17, 17, 30, 20, 18, 17}, {15, 16, 16, 14, 1, 1, 30}, {31, 4, 4, 4, 4, 4, 4},
            {17, 17, 17, 17, 17, 17, 14}, {17, 17, 17, 17, 17, 10, 4}, {17, 17, 17, 21, 21, 27, 17}, {17, 17, 10, 4, 10, 17, 17}, {17, 17, 10, 4, 4, 4, 4}, {31, 1, 2, 4, 8, 16, 31}};

    private static String plain(String s) {
        return s.toUpperCase(java.util.Locale.ROOT).replace('À', 'A').replace('È', 'E').replace('É', 'E').replace('Ì', 'I').replace('Ò', 'O').replace('Ù', 'U');
    }

    private static int cols(char c) {
        switch (c) {
            case ':': case '.': return 1;
            case '°': case '-': case 'I': return 3;
            case ' ': return 2;
            default: return 5;
        }
    }

    static boolean can(String s) {
        if (s.isEmpty() || s.length() > 11) return false;
        String t = plain(s);
        for (int i = 0; i < t.length(); i++) if (CHARS.indexOf(t.charAt(i)) < 0) return false;
        return true;
    }

    /** Larghezza del testo per un'altezza di 1. */
    static float ratio(String s) {
        String t = plain(s);
        int n = -1;
        for (int i = 0; i < t.length(); i++) n += cols(t.charAt(i)) + 1;
        return Math.max(1, n) / 7f;
    }

    /** Disegna il testo alto h con il centro in cy; align come in Draw.big. Restituisce la larghezza. */
    static float draw(Canvas cv, String s, float ax, float cy, float h, float maxW, int color, String accentChars, int accent, int align, Paint p) {
        float w = ratio(s) * h;
        if (w > maxW) {
            h *= maxW / w;
            w = maxW;
        }
        float u = h / 7f, x = align < 0 ? ax : align == 0 ? ax - w / 2f : ax - w, y = cy - h / 2f;
        String t = plain(s);
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            int n = cols(c);
            int[] g = ROWS[CHARS.indexOf(c)];
            p.setColor(accentChars.indexOf(c) >= 0 ? accent : color);
            for (int r = 0; r < 7; r++)
                for (int k = 0; k < n; k++)
                    if ((g[r] >> (n - 1 - k) & 1) != 0) cv.drawCircle(x + (k + 0.5f) * u, y + (r + 0.5f) * u, u * 0.43f, p);
            x += (n + 1) * u;
        }
        return w;
    }

    private DotFont() {}
}
