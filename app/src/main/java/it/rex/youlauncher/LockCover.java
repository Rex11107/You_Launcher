package it.rex.youlauncher;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.os.PowerManager;
import android.view.accessibility.AccessibilityManager;

/**
 * Prepara la copertina della schermata di blocco: quando lo schermo si spegne apre LockActivity, così alla
 * riaccensione è già lì e quella di Android non si vede. Vive nel servizio di accessibilità perché Android
 * permette solo a pochi componenti di aprire una schermata mentre l'app non è in primo piano.
 */
final class LockCover {
    private static LockCover now;

    private final AccessibilityService srv;
    private final SharedPreferences prefs;

    static boolean enabled(SharedPreferences p) {
        return p.getBoolean("lockCover", false);
    }

    /** Accende o spegne secondo le impostazioni; da chiamare quando il servizio parte o la scelta cambia. */
    static void sync(AccessibilityService s) {
        SharedPreferences p = s.getSharedPreferences("dot", Context.MODE_PRIVATE);
        stop();
        if (!enabled(p)) return;
        if (p.getBoolean("lockRun", false)) {
            // l'ultima volta l'app si è chiusa mentre la copertina compariva: meglio restare senza
            p.edit().putBoolean("lockCover", false).remove("lockRun").apply();
            return;
        }
        now = new LockCover(s, p);
        IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_SCREEN_ON);
        // avvisi di sistema protetti: nessun'altra app li può inviare
        s.registerReceiver(now.screen, f);
    }

    static void stop() {
        LockCover c = now;
        now = null;
        if (c != null) {
            try {
                c.srv.unregisterReceiver(c.screen);
            } catch (Exception ignored) {
            }
        }
    }

    private LockCover(AccessibilityService s, SharedPreferences p) {
        srv = s;
        prefs = p;
    }

    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            boolean on = Intent.ACTION_SCREEN_ON.equals(i.getAction());
            PowerManager pm = (PowerManager) srv.getSystemService(Context.POWER_SERVICE);
            if (pm != null && pm.isInteractive() != on) return;          // nel frattempo è già cambiato
            // di norma si apre a schermo spento; all'accensione solo se prima non era stato possibile
            if (on && (LockActivity.now != null || !locked())) return;
            if (!allowed() || busy()) return;
            try {
                srv.startActivity(new Intent(srv, LockActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS));
            } catch (Exception ignored) {
            }
        }
    };

    private boolean locked() {
        return ((KeyguardManager) srv.getSystemService(Context.KEYGUARD_SERVICE)).isKeyguardLocked();
    }

    /** Con TalkBack la schermata di Android è più adatta: la copertina non compare. */
    private boolean allowed() {
        AccessibilityManager am = (AccessibilityManager) srv.getSystemService(Context.ACCESSIBILITY_SERVICE);
        return enabled(prefs) && (am == null || !am.isTouchExplorationEnabled());
    }

    /** Durante una chiamata o una sveglia lo schermo è loro. */
    private boolean busy() {
        AudioManager a = (AudioManager) srv.getSystemService(Context.AUDIO_SERVICE);
        int m = a == null ? AudioManager.MODE_NORMAL : a.getMode();
        return m == AudioManager.MODE_RINGTONE || m == AudioManager.MODE_IN_CALL || m == AudioManager.MODE_IN_COMMUNICATION || DotNotifications.urgent;
    }
}
