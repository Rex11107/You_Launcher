package it.rex.youlauncher;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.provider.Settings;
import android.service.notification.NotificationListenerService.Ranking;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Il riquadro con cui Android annuncia le notifiche, da togliere quando le mostra già l'isola. Ci sono due strade: spegnerlo del
 * tutto, con un permesso che si concede una volta sola (dal telefono con il debug wireless, o da un computer), oppure a mano per ogni tipo di avviso dalle impostazioni
 * di Android. Con la prima si spegne solo mentre l'isola può comparire: a schermo intero o in orizzontale Android torna a mostrarlo.
 */
final class HeadsUp {
    static final String PREF = "isolaOnly";
    /** Vero se l'abbiamo spento noi: solo allora lo riaccendiamo. */
    private static final String OURS = "headsOurs";
    private static final String SETTING = "heads_up_notifications_enabled";

    private HeadsUp() {}

    static boolean granted(Context c) {
        return c.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED;
    }

    static String command(Context c) {
        return "pm grant " + c.getPackageName() + " " + Manifest.permission.WRITE_SECURE_SETTINGS;
    }

    static boolean off(Context c) {
        return Settings.Global.getInt(c.getContentResolver(), SETTING, 1) == 0;
    }

    /** L'isola può mostrare gli avvisi adesso, oppure no. */
    static void sync(Context c, SharedPreferences p, boolean isola) {
        boolean ours = p.getBoolean(OURS, false), hide = isola && p.getBoolean(PREF, false);
        if (hide == ours && (!hide || off(c)) || !granted(c)) return;
        try {
            if (hide && !off(c)) {
                p.edit().putBoolean(OURS, true).commit(); // prima la nota, poi il gesto: se il processo muore in mezzo si sa che va riacceso
                Settings.Global.putInt(c.getContentResolver(), SETTING, 0);
            } else if (!hide) {
                Settings.Global.putInt(c.getContentResolver(), SETTING, 1);
                p.edit().putBoolean(OURS, false).apply();
            }
        } catch (RuntimeException ignored) { // permesso tolto nel frattempo
        }
    }

    // ---------- app per app ----------

    /** Tipi di avviso che hanno appena mostrato sia il riquadro sia l'isola: dove cambiarli nelle impostazioni di Android. */
    private static final Map<String, Intent> TWICE = new LinkedHashMap<>();

    static void saw(Context c, String pkg, Ranking r) {
        if (Build.VERSION.SDK_INT < 26 || r.getChannel() == null) return;
        android.app.NotificationChannel ch = r.getChannel();
        String name = IsolaPhone.label(c, pkg) + " · " + ch.getName();
        if (r.getImportance() < 4) {
            TWICE.remove(name);
            return;
        }
        Intent i = new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, pkg).putExtra(Settings.EXTRA_CHANNEL_ID, ch.getId());
        if (Build.VERSION.SDK_INT >= 30 && ch.getConversationId() != null) i.putExtra(Settings.EXTRA_CHANNEL_ID, ch.getParentChannelId()).putExtra(Settings.EXTRA_CONVERSATION_ID, ch.getConversationId());
        TWICE.put(name, i);
    }

    static Map<String, Intent> twice() {
        return new LinkedHashMap<>(TWICE);
    }
}
