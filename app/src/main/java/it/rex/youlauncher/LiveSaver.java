package it.rex.youlauncher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.PowerManager;

/**
 * Sfondi animati fluidi o a risparmio. Conta la scelta nelle impostazioni, ma con il risparmio energetico del telefono
 * vale sempre il risparmio: la scelta non viene toccata, quindi quando si spegne torna da sola quella di prima.
 */
final class LiveSaver {
    static final String PREF = "liveSave";
    private static volatile boolean chosen, power;
    private static boolean started;
    /** Solo durante la prova della batteria: 0 fluido, 1 risparmio, 2 fermo; -1 = come nelle impostazioni. */
    private static volatile int forced = -1;
    // le preferenze tengono solo un riferimento debole: senza questo campo l'ascolto sparirebbe
    private static SharedPreferences.OnSharedPreferenceChangeListener listener;

    private LiveSaver() {
    }

    static synchronized void start(Context c) {
        if (started) return;
        started = true;
        final Context app = c.getApplicationContext();
        SharedPreferences prefs = app.getSharedPreferences("dot", Context.MODE_PRIVATE);
        chosen = prefs.getInt(PREF, 0) == 1;
        power = powerSaving(app);
        listener = (p, key) -> {
            if (PREF.equals(key) || key == null) chosen = p.getInt(PREF, 0) == 1;
        };
        prefs.registerOnSharedPreferenceChangeListener(listener);
        app.registerReceiver(new BroadcastReceiver() {
            @Override
            public void onReceive(Context x, Intent i) {
                power = powerSaving(app);
                android.util.Log.i("YouSfondo", "risparmio energetico: " + power);
            }
        }, new IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED));
    }

    /** Riletto anche a ogni ritorno dello sfondo, nel caso l'avviso di Android non sia arrivato. */
    static void check(Context c) {
        power = powerSaving(c);
    }

    static boolean powerSaving(Context c) {
        PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
        return pm != null && pm.isPowerSaveMode();
    }

    static void force(int mode) {
        forced = mode;
    }

    static boolean frozen() {
        return forced == 2;
    }

    /** Fotogrammi al secondo da usare al posto di quelli fluidi. */
    static int limit(int fps) {
        if (forced >= 0 ? forced == 0 : !chosen && !power) return fps;
        return fps > 30 ? 30 : Math.max(10, fps * 2 / 3);
    }
}
