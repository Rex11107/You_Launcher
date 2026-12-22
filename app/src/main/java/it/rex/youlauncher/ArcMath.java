package it.rex.youlauncher;

/**
 * Geometria del dock a carosello: un quarto di anello intorno a un angolo in basso dello schermo.
 * phi va da 0 a 90 gradi in senso orario lungo la fascia (45 = centro); focus è l'indice (anche frazionario)
 * dell'app che sta al centro. Nessuna dipendenza da Android.
 */
final class ArcMath {
    boolean right = true;
    float cx, cy, radius = 1f, thick = 1f;
    /** Gradi tra un'app e la successiva. */
    float step = 20f;
    int count;

    /** Con abbastanza app il carosello gira senza fine; con poche si ferma alla prima e all'ultima. */
    boolean loop() {
        return count * step >= 90f + step * 1.5f;
    }

    /** Distanza (in posti) dell'app i dal centro; nel giro senza fine si prende la strada più corta. */
    float rel(int i, float focus) {
        float r = i - focus;
        if (!loop()) return r;
        r = r % count;
        if (r > count / 2f) r -= count;
        if (r < -count / 2f) r += count;
        return r;
    }

    private double angle(float phi) {
        return Math.toRadians((right ? 180f : 270f) + phi);
    }

    float x(float rel, float r) {
        return cx + (float) Math.cos(angle(45f + rel * step)) * r;
    }

    float y(float rel, float r) {
        return cy + (float) Math.sin(angle(45f + rel * step)) * r;
    }

    /** phi del punto toccato. */
    float phi(float px, float py) {
        double a = Math.toDegrees(Math.atan2(py - cy, px - cx)) - (right ? 180 : 270);
        while (a < -180) a += 360;
        while (a > 180) a -= 360;
        return (float) a;
    }

    boolean inBand(float px, float py, float margin) {
        double d = Math.hypot(px - cx, py - cy);
        return py <= cy + margin && Math.abs(d - radius) <= thick / 2f + margin;
    }

    /** Riporta focus dentro i limiti (elenco corto) o nel giro (elenco lungo). */
    float limit(float focus) {
        if (count == 0) return 0;
        if (!loop()) return Math.max(0, Math.min(count - 1, focus));
        float f = focus % count;
        return f < 0 ? f + count : f;
    }

    /** Posto in cui inserire un'app lasciata a phi; skip = indice dell'app trascinata, se viene da qui (-1 no). */
    int insertAt(float phi, float focus, int skip) {
        if (count == 0) return 0;
        float at = focus + (phi - 45f) / step;
        if (loop()) at = limit(at);
        int ins = Math.max(0, Math.min(count, (int) Math.ceil(at)));
        return skip >= 0 && skip < ins ? ins - 1 : ins;
    }
}
