package it.rex.youlauncher;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Converte la home da una griglia a un'altra (es. da 5×9 a 3×5): ogni elemento tiene, per quanto possibile,
 * la stessa porzione di schermo e la stessa posizione. Niente si sovrappone e niente sparisce: se un elemento
 * non trova posto prova una misura più piccola, poi un'altra pagina. Nessuna dipendenza da Android.
 */
final class GridScaler {
    /** Un elemento da convertire. */
    static final class Box {
        int page, col, row, w, h;
        /** Misure consentite nella griglia nuova; null = qualsiasi (widget di sistema). */
        int[][] allowed;
        /** Misura minima in celle nuove, solo con allowed == null. */
        int minW = 1, minH = 1;

        Box(int page, int col, int row, int w, int h, int[][] allowed) {
            this.page = page;
            this.col = col;
            this.row = row;
            this.w = w;
            this.h = h;
            this.allowed = allowed;
        }

        Box copy() {
            Box b = new Box(page, col, row, w, h, allowed);
            b.minW = minW;
            b.minH = minH;
            return b;
        }
    }

    /** Costo di una soluzione: spostamenti, misure ridotte, cambi di pagina. */
    private static double cost;

    /** Converte tutti gli elementi (stesso ordine in uscita). */
    static List<Box> scale(List<Box> in, int oc, int or, int nc, int nr) {
        List<Integer> reading = new ArrayList<>();
        for (int i = 0; i < in.size(); i++) reading.add(i);
        List<Integer> big = new ArrayList<>(reading);
        Collections.sort(reading, (a, b) -> {
            Box x = in.get(a), y = in.get(b);
            if (x.page != y.page) return Integer.compare(x.page, y.page);
            return x.row != y.row ? Integer.compare(x.row, y.row) : Integer.compare(x.col, y.col);
        });
        Collections.sort(big, (a, b) -> {
            Box x = in.get(a), y = in.get(b);
            if (x.page != y.page) return Integer.compare(x.page, y.page);
            return Integer.compare(y.w * y.h, x.w * x.h);
        });
        // due ordini: dall'alto in basso (tiene meglio la disposizione) e prima i più grandi (incastra meglio)
        List<Box> r1 = place(in, reading, oc, or, nc, nr);
        double c1 = cost;
        List<Box> r2 = place(in, big, oc, or, nc, nr);
        return c1 <= cost ? r1 : r2;
    }

    /**
     * Stessa griglia ma con meno righe: chi ci sta ancora non si muove e non cambia misura; gli altri vanno nel
     * posto libero più vicino.
     */
    static List<Box> fit(List<Box> in, int nc, int nr) {
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < in.size(); i++) if (in.get(i).row + in.get(i).h <= nr) order.add(i);
        for (int i = 0; i < in.size(); i++) if (in.get(i).row + in.get(i).h > nr) order.add(i);
        return place(in, order, nc, nr, nc, nr);
    }

    private static List<Box> place(List<Box> in, List<Integer> order, int oc, int or, int nc, int nr) {
        cost = 0;
        Box[] out = new Box[in.size()];
        List<boolean[][]> used = new ArrayList<>();
        int last = 0;
        for (Box b : in) last = Math.max(last, b.page);
        for (int idx : order) {
            Box b = in.get(idx);
            List<int[]> sizes = candidates(b, oc, or, nc, nr);
            Box n = b.copy();
            boolean ok = false;
            for (int k = 0; k < sizes.size() && !ok; k++) {
                int[] at = spot(page(used, b.page, nc, nr), b, sizes.get(k), oc, or, nc, nr);
                if (at == null) continue;
                set(n, b.page, at, sizes.get(k));
                cost += at[2] + k * 6;
                ok = true;
            }
            // pagina piena: prima quelle dopo, poi quelle prima, infine una pagina nuova
            for (int d = 1; !ok; d++) {
                int p = b.page + d <= last ? b.page + d : b.page - (d - (last - b.page));
                if (p < 0) p = last = last + 1;
                int[] at = spot(page(used, p, nc, nr), b, sizes.get(0), oc, or, nc, nr);
                if (at == null) continue;
                set(n, p, at, sizes.get(0));
                cost += 100;
                ok = true;
            }
            boolean[][] u = page(used, n.page, nc, nr);
            for (int r = n.row; r < n.row + n.h; r++) for (int c = n.col; c < n.col + n.w; c++) u[r][c] = true;
            out[idx] = n;
        }
        List<Box> res = new ArrayList<>();
        Collections.addAll(res, out);
        return res;
    }

    private static void set(Box n, int page, int[] at, int[] z) {
        n.page = page;
        n.col = at[0];
        n.row = at[1];
        n.w = z[0];
        n.h = z[1];
    }

    private static boolean[][] page(List<boolean[][]> used, int p, int nc, int nr) {
        while (used.size() <= p) used.add(new boolean[nr][nc]);
        return used.get(p);
    }

    /** Misure da provare: la più vicina alla porzione di schermo di prima, poi quelle via via più piccole. */
    private static List<int[]> candidates(Box b, int oc, int or, int nc, int nr) {
        double tw = b.w >= oc ? nc : b.w * (double) nc / oc, th = b.h * (double) nr / or;
        List<int[]> all = new ArrayList<>();
        if (b.allowed != null) {
            for (int[] z : b.allowed) if (z[0] <= nc && z[1] <= nr) all.add(z);
        } else {
            // il minimo dell'app vale solo finché non ingrandisce il widget rispetto a prima
            int lw = Math.max(1, Math.min(nc, Math.min(b.minW, (int) Math.ceil(tw - 0.01))));
            int lh = Math.max(1, Math.min(nr, Math.min(b.minH, (int) Math.ceil(th - 0.01))));
            for (int w = lw; w <= nc; w++) for (int h = lh; h <= nr; h++) all.add(new int[]{w, h});
        }
        // griglia con le stesse proporzioni: la misura attuale è sempre ammessa
        if (oc == nc && or == nr && b.w <= nc && b.h <= nr) all.add(0, new int[]{b.w, b.h});
        if (all.isEmpty()) all.add(new int[]{Math.min(b.w, nc), Math.min(b.h, nr)});
        int[] best = null;
        double bd = 0;
        for (int[] z : all) {
            double d = dist(z, tw, th);
            if (best == null || d < bd - 1e-9 || (Math.abs(d - bd) <= 1e-9 && z[0] * z[1] < best[0] * best[1])) {
                best = z;
                bd = d;
            }
        }
        final int[] first = best;
        List<int[]> out = new ArrayList<>();
        out.add(first);
        List<int[]> rest = new ArrayList<>();
        for (int[] z : all) if (z != first && z[0] <= first[0] && z[1] <= first[1]) rest.add(z);
        Collections.sort(rest, (x, y) -> Double.compare(dist(x, tw, th), dist(y, tw, th)));
        out.addAll(rest);
        return out;
    }

    private static double dist(int[] z, double tw, double th) {
        return Math.abs(Math.log(z[0] / tw)) + Math.abs(Math.log(z[1] / th));
    }

    /** Posto libero più vicino a dove l'elemento stava (stesso centro; i bordi restano attaccati ai bordi). */
    private static int[] spot(boolean[][] u, Box b, int[] z, int oc, int or, int nc, int nr) {
        double wc = (b.col + b.w / 2.0) * nc / oc - z[0] / 2.0, wr = (b.row + b.h / 2.0) * nr / or - z[1] / 2.0;
        if (b.col + b.w >= oc) wc = nc - z[0];
        if (b.col == 0) wc = 0;
        if (b.row + b.h >= or) wr = nr - z[1];
        if (b.row == 0) wr = 0;
        int[] best = null;
        double bd = 0;
        for (int r = 0; r + z[1] <= nr; r++) {
            for (int c = 0; c + z[0] <= nc; c++) {
                boolean free = true;
                for (int y = r; y < r + z[1] && free; y++) for (int x = c; x < c + z[0]; x++) if (u[y][x]) free = false;
                if (!free) continue;
                double d = Math.abs(c - wc) * 1.2 + Math.abs(r - wr);
                if (best == null || d < bd - 1e-9) {
                    best = new int[]{c, r, (int) Math.round(d)};
                    bd = d;
                }
            }
        }
        return best;
    }

    private GridScaler() {}
}
