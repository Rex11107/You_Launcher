package it.rex.youlauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/**
 * Interruttore di Material 3: binario pieno nel primario quando è acceso, con il pomello grande e un segno
 * di spunta; spento, binario tenue con bordo e pomello piccolo. Lo stesso nelle impostazioni e nella pagina a sinistra.
 */
final class PillSwitch extends View {
    boolean on;
    private final Theme th;
    private final float dp;
    private float pos;
    private long last;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();

    PillSwitch(Context c, Theme th, boolean on) {
        super(c);
        this.th = th;
        this.on = on;
        dp = c.getResources().getDisplayMetrics().density;
        pos = on ? 1f : 0f;
    }

    void set(boolean v) {
        on = v;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas cv) {
        float target = on ? 1f : 0f;
        if (Math.abs(pos - target) > 0.01f) {
            // conta il tempo passato, non i fotogrammi: stessa velocità a 60 e a 120 Hz
            long now = android.os.SystemClock.uptimeMillis();
            float dt = last == 0 ? 8f : Math.min(50f, now - last);
            last = now;
            pos = Motion.systemOn() ? pos + (target - pos) * (1f - (float) Math.exp(-dt / 38f)) : target;
            postInvalidateOnAnimation();
        } else {
            pos = target;
            last = 0;
        }
        float W = getWidth(), H = getHeight();
        r.set(0, 0, W, H);
        p.setStyle(Paint.Style.FILL);
        // binario: primario (acceso) o surfaceContainerHighest con bordo outline (spento)
        p.setColor(Theme.blend(th.surfaceHigh, th.accent, pos));
        cv.drawRoundRect(r, H / 2f, H / 2f, p);
        if (pos < 1f) {
            float sw = Math.max(1f, dp * 2f);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(sw);
            p.setColor(Theme.alpha(th.outline, 1f - pos));
            r.inset(sw / 2f, sw / 2f);
            cv.drawRoundRect(r, r.height() / 2f, r.height() / 2f, p);
            p.setStyle(Paint.Style.FILL);
        }
        // pomello: 16dp spento, 24dp acceso (su un binario alto 32dp)
        float rad = H * (0.25f + 0.125f * pos);
        float x = H / 2f + (W - H) * pos;
        p.setColor(Theme.blend(th.outline, th.onAccent, pos));
        cv.drawCircle(x, H / 2f, rad, p);
        if (pos > 0.5f) {
            // segno di spunta nel colore del contenitore primario
            Symbols.draw(cv, Symbols.CHECK, x, H / 2f, rad * 1.3f, p, Theme.alpha(0xFF000000 | th.onTileAlt, (pos - 0.5f) * 2f), true);
        }
    }
}
