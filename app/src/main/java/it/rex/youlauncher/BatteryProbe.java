package it.rex.youlauncher;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;

/**
 * Prova della batteria: confronta lo sfondo fluido, a risparmio e fermo leggendo la corrente che esce dalla batteria.
 * Ogni modo si misura due volte, in ordine inverso, così il calore o altre app che cambiano nel frattempo pesano meno.
 */
final class BatteryProbe {
    interface Listener {
        /** Secondi che mancano. */
        void tick(int left);

        /** mA in media: fluido, risparmio, fermo; margin = quanto le due misure dello stesso modo differiscono. null = interrotta. */
        void done(float[] ma, float margin);
    }

    private static final int[] ORDER = {0, 1, 2, 2, 1, 0};
    /** Secondi per misura; i primi non contano, il telefono si deve assestare. */
    static final int PHASE = 30, SETTLE = 8;

    private final Context c;
    private final Listener out;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final BatteryManager bm;
    private final float[] sum = new float[6];
    private final int[] n = new int[6];
    private int sec;
    private boolean running;

    BatteryProbe(Context c, Listener out) {
        this.c = c.getApplicationContext();
        this.out = out;
        bm = (BatteryManager) c.getSystemService(Context.BATTERY_SERVICE);
    }

    /** Corrente in mA, 0 se il telefono non la dice. */
    static float current(BatteryManager bm) {
        long v = bm == null ? 0 : bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
        if (v == Long.MIN_VALUE || v == Integer.MIN_VALUE) return 0;
        float a = Math.abs(v);
        return a > 20000 ? a / 1000f : a;                        // quasi tutti rispondono in µA, alcuni in mA
    }

    static boolean plugged(Context c) {
        Intent i = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        return i != null && i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
    }

    void start() {
        running = true;
        ui.post(step);
    }

    void stop() {
        if (!running) return;
        finish();
        out.done(null, 0);
    }

    private void finish() {
        running = false;
        ui.removeCallbacks(step);
        LiveSaver.force(-1);
    }

    private final Runnable step = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            int ph = sec / PHASE;
            if (ph >= ORDER.length) {
                finish();
                float[] ma = means(sum, n);
                out.done(ma, margin(sum, n));
                return;
            }
            if (plugged(c)) {
                stop();
                return;
            }
            LiveSaver.force(ORDER[ph]);
            float a = current(bm);
            if (sec % PHASE >= SETTLE && a > 0) {
                sum[ph] += a;
                n[ph]++;
            }
            out.tick(ORDER.length * PHASE - sec);
            sec++;
            ui.postDelayed(this, 1000);
        }
    };

    /** Capacità della batteria in mAh, da quanto contiene adesso e dalla percentuale; 0 se il telefono non lo dice. */
    static float capacity(Context c) {
        BatteryManager b = (BatteryManager) c.getSystemService(Context.BATTERY_SERVICE);
        if (b == null) return 0;
        return capacity(b.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER), b.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY));
    }

    static float capacity(int microAh, int percent) {
        if (microAh <= 0 || percent < 10 || percent > 100) return 0;
        float mah = microAh / 10f / percent;
        return mah < 1500 || mah > 15000 ? 0 : mah;
    }

    static float[] means(float[] sum, int[] n) {
        float[] m = new float[3];
        for (int p = 0; p < ORDER.length; p++) {
            if (n[p] == 0) return null;
            m[ORDER[p]] += sum[p] / n[p] / 2f;
        }
        return m;
    }

    static float margin(float[] sum, int[] n) {
        float worst = 0;
        for (int p = 0; p < 3; p++) {
            int q = ORDER.length - 1 - p;
            if (n[p] > 0 && n[q] > 0) worst = Math.max(worst, Math.abs(sum[p] / n[p] - sum[q] / n[q]));
        }
        return worst;
    }
}
