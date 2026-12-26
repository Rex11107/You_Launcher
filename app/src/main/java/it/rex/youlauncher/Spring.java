package it.rex.youlauncher;

import android.view.Choreographer;

/**
 * Molla vera, calcolata sul tempo reale di ogni fotogramma: parte dalla velocità che le si dà (quella del dito),
 * si può fermare o mandare altrove a metà e continua da dove si trova, con la velocità che ha in quel momento.
 * È ciò che manca a un'animazione di durata fissa, che a ogni cambio riparte da ferma.
 */
final class Spring implements Choreographer.FrameCallback {
    interface Step {
        void at(float value);
    }

    /** Valore, velocità al secondo e arrivo. */
    float value, velocity, target;
    private final Step step;
    private float stiffness = 380f, damping = 0.9f, rest = 0.5f;
    private boolean running;
    private long last;
    private Runnable end;

    Spring(Step s) {
        step = s;
    }

    /** Rigidità e smorzamento (1 = nessun rimbalzo); near = distanza sotto la quale è arrivata. */
    Spring tune(float stiffness, float damping, float near) {
        this.stiffness = stiffness;
        this.damping = damping;
        rest = near;
        return this;
    }

    boolean running() {
        return running;
    }

    void to(float t, Runnable onEnd) {
        target = t;
        end = onEnd;
        if (!Motion.systemOn()) {
            finish();
            return;
        }
        if (running) return;
        running = true;
        last = 0;
        Choreographer.getInstance().postFrameCallback(this);
    }

    /** Si ferma dov'è; la velocità resta leggibile. */
    void stop() {
        if (!running) return;
        running = false;
        Choreographer.getInstance().removeFrameCallback(this);
    }

    /** Subito all'arrivo. */
    void finish() {
        stop();
        velocity = 0;
        value = target;
        step.at(value);
        Runnable e = end;
        end = null;
        if (e != null) e.run();
    }

    @Override
    public void doFrame(long now) {
        if (!running) return;
        // al primo fotogramma si muove già: aspettarne uno in più si sente come un ritardo
        float dt = last == 0 ? 0.008f : Math.min(0.05f, (now - last) / 1e9f);
        last = now;
        float[] s = advance(value - target, velocity, stiffness / (Motion.factor * Motion.factor), Motion.damp(damping), dt);
        value = target + s[0];
        velocity = s[1];
        if (Math.abs(s[0]) < rest && Math.abs(velocity) < rest * 24) {
            finish();
            return;
        }
        step.at(value);
        if (running) Choreographer.getInstance().postFrameCallback(this);
    }

    /**
     * Posizione (rispetto all'arrivo) e velocità dopo dt secondi: soluzione esatta, quindi il movimento è lo stesso
     * a 60, 90 o 120 Hz e non si altera se un fotogramma arriva tardi.
     */
    static float[] advance(float x, float v, float k, float z, float dt) {
        double w = Math.sqrt(k);
        if (z >= 0.999) {
            double b = v + w * x, e = Math.exp(-w * dt);
            return new float[]{(float) ((x + b * dt) * e), (float) ((v - w * b * dt) * e)};
        }
        double wd = w * Math.sqrt(1 - z * z), b = (v + z * w * x) / wd, e = Math.exp(-z * w * dt);
        double c = Math.cos(wd * dt), s = Math.sin(wd * dt);
        return new float[]{(float) (e * (x * c + b * s)), (float) (e * ((b * wd - z * w * x) * c - (x * wd + z * w * b) * s))};
    }

    /** Resistenza oltre il bordo: segue sempre meno, senza fermarsi di colpo. size = spazio oltre cui non si va. */
    static float rubber(float over, float size) {
        float a = Math.abs(over);
        return Math.signum(over) * (1f - 1f / (a * 0.55f / size + 1f)) * size;
    }

    /** Il contrario di rubber: quanto dito c'è dietro a uno spostamento, per riafferrarlo senza salti. */
    static float unrubber(float shown, float size) {
        float a = Math.min(Math.abs(shown), size * 0.98f);
        return Math.signum(shown) * (1f / (1f - a / size) - 1f) * size / 0.55f;
    }
}
