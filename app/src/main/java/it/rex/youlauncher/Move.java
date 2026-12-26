package it.rex.youlauncher;

import android.view.View;
import java.util.WeakHashMap;

/**
 * Movimento a molla di una vista: spostamento, misura e trasparenza insieme. Ce n'è uno solo per vista, così una nuova
 * destinazione prende il posto della vecchia e ne eredita la velocità: si può chiudere mentre si apre, senza scatti.
 */
final class Move {
    private static final WeakHashMap<View, Move> ALL = new WeakHashMap<>();
    private static final int X = 0, Y = 1, S = 2, A = 3;

    static Move of(View v) {
        Move m = ALL.get(v);
        if (m == null) ALL.put(v, m = new Move(v));
        return m;
    }

    private final java.lang.ref.WeakReference<View> view;
    private final Spring[] ch = new Spring[4];
    private final float[] to = new float[4];
    private boolean layer, leaving;
    private Runnable end;
    private float span = 1;
    private int turn;
    private boolean starting;

    private Move(View v) {
        view = new java.lang.ref.WeakReference<>(v);
        for (int i = 0; i < 4; i++) {
            final int c = i;
            ch[i] = new Spring(x -> set(c, x));
        }
        spring(380f, 0.9f);
    }

    private void set(int c, float x) {
        View v = view.get();
        if (v == null) return;
        if (c == X) v.setTranslationX(x);
        else if (c == Y) v.setTranslationY(x);
        else if (c == A) v.setAlpha(Math.max(0f, Math.min(1f, x)));
        else {
            v.setScaleX(x);
            v.setScaleY(x);
        }
        if (leaving && gone(v)) finish();
    }

    /** Chi esce ha finito appena non si vede più: non resta lì, invisibile, a prendersi i tocchi. */
    private boolean gone(View v) {
        return to[A] == 0 ? v.getAlpha() < 0.03f
                : Math.abs(v.getTranslationX() - to[X]) + Math.abs(v.getTranslationY() - to[Y]) < span * 0.02f;
    }

    /** Molla dello spazio; la trasparenza ne ha sempre una sua, più rapida e senza rimbalzo. */
    Move spring(float stiffness, float damping) {
        ch[X].tune(stiffness, damping, 0.5f);
        ch[Y].tune(stiffness, damping, 0.5f);
        ch[S].tune(stiffness, damping, 0.0006f);
        ch[A].tune(Math.max(1200f, stiffness * 2f), 1f, 0.004f);
        return this;
    }

    /** Trasparenza più lenta, per ciò che svanisce insieme al movimento. */
    Move fade(float stiffness) {
        ch[A].tune(stiffness, 1f, 0.004f);
        return this;
    }

    /** Destinazione. Parte da dove la vista si trova adesso. */
    Move to(float alpha, float tx, float ty, float scale) {
        to[X] = tx;
        to[Y] = ty;
        to[S] = scale;
        to[A] = alpha;
        layer = leaving = false;
        end = null;
        View v = view.get();
        if (v != null) {
            v.animate().cancel();
            float[] now = {v.getTranslationX(), v.getTranslationY(), v.getScaleX(), v.getAlpha()};
            for (int i = 0; i < 4; i++) {
                if (!ch[i].running()) ch[i].velocity = 0;
                ch[i].value = now[i];
            }
        }
        return this;
    }

    /** Velocità del dito al rilascio, in pixel al secondo. */
    Move velocity(float vx, float vy) {
        ch[X].velocity = vx;
        ch[Y].velocity = vy;
        return this;
    }

    /** La vista si muove come un'immagine già pronta, senza ridisegnarla a ogni fotogramma. */
    Move withLayer() {
        layer = true;
        return this;
    }

    /** È un'uscita: finisce appena la vista non si vede più. */
    Move out(float distance) {
        leaving = true;
        span = Math.max(1, distance);
        return this;
    }

    Move withEndAction(Runnable r) {
        end = r;
        return this;
    }

    void start() {
        View v = view.get();
        if (v == null) return;
        turn++;
        final int mine = turn;
        starting = true;
        if (layer && Motion.systemOn()) v.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        for (int i = 0; i < 4; i++) {
            if (mine != turn) return; // la fine ha già avviato altro
            ch[i].to(to[i], this::settled);
        }
        if (mine != turn) return;
        starting = false;
        settled();
    }

    private void settled() {
        if (starting) return;
        for (Spring s : ch) if (s.running()) return;
        done();
    }

    private void done() {
        View v = view.get();
        if (v != null && v.getLayerType() == View.LAYER_TYPE_HARDWARE) v.setLayerType(View.LAYER_TYPE_NONE, null);
        leaving = false;
        Runnable e = end;
        end = null;
        if (e != null) e.run();
    }

    private void finish() {
        for (Spring s : ch) s.stop();
        for (Spring s : ch) s.velocity = 0;
        done();
    }

    /** Trasparenza verso cui sta andando. */
    float alpha() {
        return to[A];
    }

    boolean running() {
        for (Spring s : ch) if (s.running()) return true;
        return false;
    }

    /** Si ferma dov'è, senza chiamare la fine. */
    void cancel() {
        end = null;
        leaving = false;
        for (Spring s : ch) {
            s.stop();
            s.velocity = 0;
        }
        View v = view.get();
        if (v != null) {
            v.animate().cancel();
            if (v.getLayerType() == View.LAYER_TYPE_HARDWARE) v.setLayerType(View.LAYER_TYPE_NONE, null);
        }
    }

    static void stop(View v) {
        Move m = ALL.get(v);
        if (m != null) m.cancel();
        else v.animate().cancel();
    }
}
