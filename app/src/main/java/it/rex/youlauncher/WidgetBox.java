package it.rex.youlauncher;

/**
 * Riquadro in cui un widget disegna il suo contenuto quando ha una misura libera.
 * Ogni widget è impaginato per alcune misure ("disegni", es. 2×2 e 5×1): per tutte le altre si prende il disegno
 * con le proporzioni più vicine e lo si ingrandisce o rimpicciolisce fino a riempire lo spazio, senza deformarlo.
 * Nessuna dipendenza da Android.
 */
final class WidgetBox {
    float x, y, w, h;
    /** Misura (in celle) del disegno usato. */
    int cols, rows;

    /** Quanto un disegno si può allungare o schiacciare restando ben impaginato. */
    private static final float FLEX = 1.3f;

    /**
     * W, H: spazio in pixel; cw, ch: celle occupate; inset: bordo da lasciare libero in tutto (forme non rettangolari);
     * left: allineato a sinistra invece che al centro.
     */
    void fit(float W, float H, int cw, int ch, int[][] designs, float gap, float inset, boolean left) {
        float aw = Math.max(1f, W - inset), ah = Math.max(1f, H - inset);
        float cell = Math.max(1f, (W - (cw - 1) * gap) / cw), cellH = Math.max(1f, (H - (ch - 1) * gap) / ch);
        int[] best = null;
        float bestAsp = 1f;
        double bd = 0;
        for (int[] d : designs) {
            float asp = (d[0] * cell + (d[0] - 1) * gap) / (d[1] * cellH + (d[1] - 1) * gap);
            double dist = d[0] == cw && d[1] == ch ? -1
                    : Math.abs(Math.log(asp / (aw / ah))) + 0.35 * Math.abs(Math.log(d[0] * d[1] / (double) (cw * ch)));
            if (best == null || dist < bd) {
                best = d;
                bd = dist;
                bestAsp = asp;
            }
        }
        if (best == null) best = new int[]{cw, ch};
        cols = best[0];
        rows = best[1];
        if (bd < 0 && inset <= 0 || designs.length == 0) {
            x = inset / 2f;
            y = inset / 2f;
            w = aw;
            h = ah;
            return;
        }
        float asp = Math.max(bestAsp / FLEX, Math.min(bestAsp * FLEX, aw / ah));
        w = Math.min(aw, ah * asp);
        h = w / asp;
        x = left ? inset / 2f : (W - w) / 2f;
        y = (H - h) / 2f;
    }

    /** Il più grande ingrandimento dal centro (fino a max) che tiene ogni punto disegnato dentro la forma, con un margine del 9%. */
    static float fits(int[] in, int[] shape, int w, int h, float max) {
        float cx = w / 2f, cy = h / 2f;
        for (float z = max; z > 1.02f; z -= 0.03f) {
            boolean ok = true;
            for (int i = 0; ok && i < in.length; i++) {
                if ((in[i] >>> 24) < 40) continue;
                int x = (int) Math.floor(cx + (i % w + 0.5f - cx) * z * 1.09f), y = (int) Math.floor(cy + (i / w + 0.5f - cy) * z * 1.09f);
                ok = x >= 0 && y >= 0 && x < w && y < h && (shape[y * w + x] >>> 24) > 127;
            }
            if (ok) return z;
        }
        return 1f;
    }
}
