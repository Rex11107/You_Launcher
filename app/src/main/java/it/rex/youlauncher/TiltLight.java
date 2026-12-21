package it.rex.youlauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.View;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

/**
 * Riflesso di luce che si sposta quando si inclina il telefono (come su dock e cartelle di iOS 26),
 * pensato per costare poco:
 * - un solo sensore (gravità, o accelerometro), alla frequenza più bassa che resta fluida;
 * - acceso solo mentre la home è in primo piano, mai con il risparmio energetico;
 * - le viste si ridisegnano solo quando il riflesso si è spostato in modo visibile, al massimo ~20 volte al secondo.
 */
final class TiltLight implements SensorEventListener {
    private static TiltLight instance;

    static TiltLight get() {
        if (instance == null) instance = new TiltLight();
        return instance;
    }

    /** Posizione del riflesso, da -1 a 1 su ciascun asse (0, 0 = al centro, telefono dritto davanti). */
    float x, y = -0.4f;
    private float drawnX = 9, drawnY = 9;
    private long lastInvalidate;
    private boolean running;
    private final List<WeakReference<View>> views = new ArrayList<>();

    /** Aggiunge una vista il cui primo piano disegna il riflesso. */
    void attach(View v) {
        for (WeakReference<View> r : views) if (r.get() == v) return;
        views.add(new WeakReference<>(v));
    }

    void clearViews() {
        views.clear();
    }

    /** Accende o spegne il sensore. Con il risparmio energetico resta spento. */
    void setRunning(Context c, boolean on) {
        if (on) {
            PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
            if (pm != null && pm.isPowerSaveMode()) on = false;
        }
        if (on == running) return;
        SensorManager sm = (SensorManager) c.getSystemService(Context.SENSOR_SERVICE);
        if (sm == null) return;
        if (on) {
            Sensor s = sm.getDefaultSensor(Sensor.TYPE_GRAVITY);
            if (s == null) s = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            if (s == null) return;
            // ~16 letture al secondo, consegnate a gruppi: il processore si sveglia meno spesso
            running = sm.registerListener(this, s, 60_000, 120_000);
        } else {
            sm.unregisterListener(this);
            running = false;
        }
    }

    @Override
    public void onSensorChanged(SensorEvent e) {
        // inclinazione: gravità sugli assi del telefono, normalizzata e filtrata (passa-basso)
        float tx = clamp(-e.values[0] / 6f), ty = clamp((e.values[1] - 7f) / 5f);
        x += (tx - x) * 0.18f;
        y += (ty - y) * 0.18f;
        long now = SystemClock.uptimeMillis();
        if (now - lastInvalidate < 50) return;
        if (Math.abs(x - drawnX) < 0.02f && Math.abs(y - drawnY) < 0.02f) return;
        drawnX = x;
        drawnY = y;
        lastInvalidate = now;
        for (int i = views.size() - 1; i >= 0; i--) {
            View v = views.get(i).get();
            if (v == null) {
                views.remove(i);
                continue;
            }
            if (v.isShown()) v.invalidate();
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }

    private static float clamp(float v) {
        return Math.max(-1f, Math.min(1f, v));
    }

    /**
     * Primo piano che disegna il riflesso: una macchia di luce morbida e un filo di luce sul bordo,
     * dentro la forma della vista (rettangolo arrotondato o cerchio).
     */
    static final class Glow extends Drawable {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clip = new Path();
        private final float radius;
        private final int strength;

        /** radius &lt; 0: cerchio. strength: opacità massima del riflesso (0-255). */
        Glow(float radius, int strength) {
            this.radius = radius;
            this.strength = strength;
            rim.setStyle(Paint.Style.STROKE);
        }

        @Override
        public void draw(Canvas c) {
            Rect b = getBounds();
            if (b.isEmpty()) return;
            TiltLight t = get();
            if (!t.running) return;
            float w = b.width(), h = b.height();
            clip.reset();
            if (radius < 0) clip.addCircle(b.exactCenterX(), b.exactCenterY(), Math.min(w, h) / 2f, Path.Direction.CW);
            else clip.addRoundRect(b.left, b.top, b.right, b.bottom, radius, radius, Path.Direction.CW);
            float cx = b.left + w * (0.5f + 0.45f * t.x), cy = b.top + h * (0.5f + 0.5f * t.y);
            float r = Math.max(w, h) * 0.75f;
            p.setShader(new RadialGradient(cx, cy, r, (strength << 24) | 0xFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
            c.save();
            c.clipPath(clip);
            c.drawRect(b, p);
            c.restore();
            // filo di luce sul bordo, più acceso dal lato verso cui pende il telefono
            rim.setStrokeWidth(Math.max(1f, Math.min(w, h) * 0.02f));
            rim.setShader(new RadialGradient(cx, cy, r * 1.2f, (Math.min(255, strength * 2) << 24) | 0xFFFFFF, 0x00FFFFFF,
                    Shader.TileMode.CLAMP));
            c.drawPath(clip, rim);
        }

        @Override
        public void setAlpha(int alpha) {
        }

        @Override
        public void setColorFilter(ColorFilter cf) {
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    private TiltLight() {}
}
