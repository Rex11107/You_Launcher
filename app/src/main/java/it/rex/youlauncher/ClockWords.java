package it.rex.youlauncher;

/** L'ora scritta a parole, in italiano e in inglese (es. "sono le / dodici / e ventinove"). Senza Android. */
final class ClockWords {
    private static final String[] IT = {"zero", "uno", "due", "tre", "quattro", "cinque", "sei", "sette", "otto", "nove", "dieci",
            "undici", "dodici", "tredici", "quattordici", "quindici", "sedici", "diciassette", "diciotto", "diciannove"};
    private static final String[] IT10 = {"", "", "venti", "trenta", "quaranta", "cinquanta"};
    private static final String[] EN = {"zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten",
            "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen"};
    private static final String[] EN10 = {"", "", "twenty", "thirty", "forty", "fifty"};

    static String it(int n) {
        if (n < 20) return IT[n];
        int u = n % 10;
        String t = IT10[n / 10];
        if (u == 0) return t;
        if (u == 1 || u == 8) t = t.substring(0, t.length() - 1);
        return t + (u == 3 ? "tré" : IT[u]);
    }

    static String en(int n) {
        if (n < 20) return EN[n];
        return EN10[n / 10] + (n % 10 == 0 ? "" : "-" + EN[n % 10]);
    }

    /** Tre righe: introduzione, ore, minuti. h da 0 a 23. */
    static String[] lines(int h, int m, boolean english) {
        int h12 = h % 12 == 0 ? 12 : h % 12;
        if (english) {
            return new String[]{"it's", en(h12), m == 0 ? "o'clock" : m < 10 ? "oh " + en(m) : en(m)};
        }
        String min = m == 0 ? "in punto" : m == 15 ? "e un quarto" : m == 30 ? "e mezza" : m == 45 ? "e tre quarti" : "e " + it(m);
        if (h == 0) return new String[]{"è", "mezzanotte", min};
        if (h12 == 1) return new String[]{"è", "l'una", min};
        return new String[]{"sono le", it(h12), min};
    }

    private ClockWords() {}
}
