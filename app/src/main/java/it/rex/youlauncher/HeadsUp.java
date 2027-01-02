package it.rex.youlauncher;

import android.Manifest;
import android.annotation.TargetApi;
import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.companion.AssociationInfo;
import android.companion.AssociationRequest;
import android.companion.BluetoothDeviceFilter;
import android.companion.CompanionDeviceManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentSender;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.os.Build;
import android.os.UserHandle;
import android.os.UserManager;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.NotificationListenerService.Ranking;
import android.service.notification.StatusBarNotification;

import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Il riquadro con cui Android annuncia le notifiche, da togliere quando le mostra già l'isola. Ci sono tre strade: abbassare di un
 * gradino ogni tipo di avviso appena arriva, cosa che Android permette a chi è abbinato a un accessorio; spegnerlo del tutto, con un permesso che si concede una volta sola (dal telefono con il debug wireless, o da un computer), oppure a mano per ogni tipo di avviso dalle impostazioni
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

    // ---------- con un accessorio Bluetooth ----------

    /** I tipi di avviso abbassati da noi ("app|profilo|tipo"), da rimettere com'erano; e quelli da non toccare, perché portano anche chiamate. */
    private static final String LOWERED = "bannersOff", KEEP = "bannersKeep";

    static boolean canLink() {
        return Build.VERSION.SDK_INT >= 33;
    }

    /** You Launcher è abbinato a un dispositivo: può cambiare i tipi di avviso delle altre app. */
    static boolean linked(Context c) {
        if (!canLink()) return false;
        try {
            CompanionDeviceManager m = (CompanionDeviceManager) c.getSystemService(Context.COMPANION_DEVICE_SERVICE);
            return m != null && !m.getMyAssociations().isEmpty();
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Chiede ad Android di abbinare un dispositivo già associato al telefono. Compare la sua finestra di conferma. */
    @TargetApi(33)
    static void link(Activity a, String mac, int req, Runnable done, Runnable failed) {
        try {
            CompanionDeviceManager m = (CompanionDeviceManager) a.getSystemService(Context.COMPANION_DEVICE_SERVICE);
            m.associate(new AssociationRequest.Builder().setSingleDevice(true).addDeviceFilter(new BluetoothDeviceFilter.Builder().setAddress(mac).build()).build(), a.getMainExecutor(), new CompanionDeviceManager.Callback() {
                @Override
                public void onAssociationPending(IntentSender s) {
                    try {
                        a.startIntentSenderForResult(s, req, null, 0, 0, 0);
                    } catch (IntentSender.SendIntentException e) {
                        failed.run();
                    }
                }

                @Override
                public void onAssociationCreated(AssociationInfo i) {
                    done.run();
                }

                @Override
                public void onFailure(CharSequence why) {
                    failed.run();
                }
            });
        } catch (RuntimeException e) {
            failed.run();
        }
    }

    /** Chiamate, sveglie e avvisi a tutto schermo: senza il riquadro si rischia di perderli, perciò restano com'erano. */
    static boolean urgent(Notification n) {
        String cat = n.category, look = n.extras == null ? null : n.extras.getString(Notification.EXTRA_TEMPLATE);
        return n.fullScreenIntent != null || Notification.CATEGORY_CALL.equals(cat) || Notification.CATEGORY_ALARM.equals(cat) || look != null && look.endsWith("CallStyle");
    }

    /** È arrivato un avviso: se lo mostra l'isola, dal prossimo il suo tipo non ha più il riquadro (il suono resta). */
    static void arrived(NotificationListenerService s, SharedPreferences p, StatusBarNotification n) {
        Set<String> low = p.getStringSet(LOWERED, Collections.emptySet());
        boolean want = p.getBoolean(PREF, false) && p.getBoolean(Isola.PREF, false);
        if (!want) {
            if (!low.isEmpty()) raise(s, p);
            return;
        }
        if (granted(s) || n.getPackageName().equals(s.getPackageName())) return;
        Ranking r = new Ranking();
        NotificationListenerService.RankingMap map = s.getCurrentRanking();
        if (map == null || !map.getRanking(n.getKey(), r) || r.getChannel() == null) return;
        NotificationChannel ch = r.getChannel();
        String key = n.getPackageName() + "|" + users(s).getSerialNumberForUser(n.getUser()) + "|" + ch.getId();
        AudioAttributes sound = ch.getAudioAttributes();
        boolean ring = sound != null && (sound.getUsage() == AudioAttributes.USAGE_NOTIFICATION_RINGTONE || sound.getUsage() == AudioAttributes.USAGE_ALARM);
        if (ring || urgent(n.getNotification())) {
            if (!add(p, KEEP, key) || !low.contains(key)) return;
            set(s, n.getPackageName(), n.getUser(), ch.getId(), 3, 4);
            Set<String> rest = new HashSet<>(low);
            rest.remove(key);
            p.edit().putStringSet(LOWERED, rest).apply();
            return;
        }
        if (r.getImportance() < 4 || p.getStringSet(KEEP, Collections.emptySet()).contains(key) || !Isola.tells(n.getPackageName()) || !linked(s)) return;
        add(p, LOWERED, key); // prima la nota: qualunque cosa succeda si sa cosa rimettere
        set(s, n.getPackageName(), n.getUser(), ch.getId(), 4, 3);
    }

    /** Rimette il riquadro a tutti i tipi di avviso a cui l'avevamo tolto. */
    static void raise(NotificationListenerService s, SharedPreferences p) {
        for (String k : p.getStringSet(LOWERED, Collections.emptySet())) {
            String[] w = k.split("\\|", 3);
            UserHandle u = users(s).getUserForSerialNumber(Long.parseLong(w[1]));
            if (u != null) set(s, w[0], u, w[2], 3, 4);
        }
        p.edit().remove(LOWERED).apply();
    }

    private static UserManager users(Context c) {
        return (UserManager) c.getSystemService(Context.USER_SERVICE);
    }

    private static boolean add(SharedPreferences p, String pref, String key) {
        Set<String> now = p.getStringSet(pref, Collections.emptySet());
        if (now.contains(key)) return false;
        Set<String> next = new HashSet<>(now);
        next.add(key);
        p.edit().putStringSet(pref, next).commit();
        return true;
    }

    /** Cambia l'importanza di un tipo di avviso, solo se è ancora quella che ci aspettiamo: le scelte fatte a mano non si toccano. */
    private static void set(NotificationListenerService s, String pkg, UserHandle u, String id, int from, int to) {
        try {
            for (NotificationChannel c : s.getNotificationChannels(pkg, u)) {
                if (!c.getId().equals(id) || c.getImportance() != from) continue;
                c.setImportance(to);
                s.updateNotificationChannel(pkg, u, c);
            }
        } catch (RuntimeException ignored) { // abbinamento tolto, o app disinstallata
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
