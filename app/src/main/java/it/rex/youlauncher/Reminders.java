package it.rex.youlauncher;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.drawable.Icon;
import android.os.Build;

import org.json.JSONArray;

/**
 * Promemoria delle attività con scadenza. C'è sempre una sveglia sola, per la prossima: quando arriva si avvisa e si prepara
 * quella dopo. Si rifà anche dopo un riavvio, un aggiornamento o un cambio d'ora.
 */
public class Reminders extends BroadcastReceiver {
    /** Con il riquadro di Android; oppure solo il suono, quando a mostrarlo è l'isola. */
    private static final String CHANNEL = "tasks";
    static final String QUIET = "tasksIsola";
    private static final String RING = "it.rex.youlauncher.RING", DONE = "it.rex.youlauncher.DONE", LATER = "it.rex.youlauncher.LATER";
    private static final long SNOOZE = 10 * 60000L;
    @SuppressLint("StaticFieldLeak") // è il contesto dell'app
    private static Context app;

    static void init(Context c) {
        app = c.getApplicationContext();
        update();
    }

    private static SharedPreferences prefs() {
        return app.getSharedPreferences("dot", Context.MODE_PRIVATE);
    }

    /** L'elenco è cambiato: avvisa di ciò che è scaduto e prepara la prossima sveglia. */
    static void update() {
        if (app == null) return; // nei test
        try {
            long now = System.currentTimeMillis(), next = 0;
            JSONArray a = Tasks.all(prefs());
            for (int i = 0; i < a.length(); i++) {
                long w = Tasks.when(a, i);
                if (w == 0 || Tasks.done(a, i) || Tasks.told(a, i)) continue;
                if (w <= now) {
                    show(Tasks.text(a, i), w);
                    Tasks.tell(prefs(), i, Tasks.text(a, i)); // salvando si torna qui per le altre
                    return;
                }
                if (next == 0 || w < next) next = w;
            }
            AlarmManager am = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
            PendingIntent ring = PendingIntent.getBroadcast(app, 0, new Intent(app, Reminders.class).setAction(RING), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            if (next == 0) am.cancel(ring);
            else if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, ring);
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, ring);
        } catch (RuntimeException ignored) {
            // un promemoria che non si può preparare non deve fermare il launcher
        }
    }

    private static int id(String text) {
        return ("task:" + text).hashCode();
    }

    /** Fatta o eliminata: il suo avviso non serve più. */
    static void hide(String text) {
        if (app != null) ((NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE)).cancel(id(text));
    }

    private static void show(String text, long when) {
        NotificationManager nm = (NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE);
        boolean isola = Isola.tells();
        String channel = isola ? QUIET : CHANNEL;
        nm.createNotificationChannel(new NotificationChannel(channel, T.t(isola ? "Promemoria nell'isola" : "Promemoria delle attività"), isola ? NotificationManager.IMPORTANCE_DEFAULT : NotificationManager.IMPORTANCE_HIGH));
        Intent home = new Intent(app, HomeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        nm.notify(id(text), new Notification.Builder(app, channel)
                .setSmallIcon(R.drawable.ic_task)
                .setContentTitle(text)
                .setContentText(T.t("Attività") + " · " + IsolaPhone.hour(app, when))
                .setCategory(Notification.CATEGORY_REMINDER)
                .setWhen(when).setShowWhen(true).setAutoCancel(true)
                .setContentIntent(PendingIntent.getActivity(app, 0, home, PendingIntent.FLAG_IMMUTABLE))
                .addAction(button(DONE, T.t("Fatta"), text))
                .addAction(button(LATER, T.t("Tra 10 minuti"), text))
                .build());
    }

    private static Notification.Action button(String act, String label, String text) {
        Intent i = new Intent(app, Reminders.class).setAction(act).putExtra("t", text);
        return new Notification.Action.Builder((Icon) null, label, PendingIntent.getBroadcast(app, id(text), i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE)).build();
    }

    @Override
    public void onReceive(Context c, Intent i) {
        app = c.getApplicationContext();
        String act = String.valueOf(i.getAction()), text = i.getStringExtra("t");
        if (text != null && act.equals(DONE)) {
            if (!Tasks.done(Tasks.all(prefs()), Tasks.find(Tasks.all(prefs()), -1, text))) Tasks.check(prefs(), -1, text);
        } else if (text != null && act.equals(LATER)) Tasks.due(prefs(), -1, text, System.currentTimeMillis() + SNOOZE);
        if (text != null) hide(text);
        update();
    }

    /** Da Android 13 gli avvisi vanno permessi: si chiede solo quando c'è una scadenza, e una volta sola. */
    static void ask(Activity a, SharedPreferences p) {
        if (Build.VERSION.SDK_INT < 33 || p.getBoolean("askedNotif", false) || a.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return;
        JSONArray l = Tasks.all(p);
        for (int i = 0; i < l.length(); i++) {
            if (Tasks.when(l, i) == 0) continue;
            p.edit().putBoolean("askedNotif", true).apply();
            a.requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 18);
            return;
        }
    }

    /** "Oggi · 18:30", "Tra 20 min"; se è passata, quando era. */
    static String label(Context c, long when) {
        long now = System.currentTimeMillis();
        if (when <= now) return T.t("Scaduta") + " · " + (now - when < 86400000L ? IsolaPhone.hour(c, when) : new java.text.SimpleDateFormat("d MMM", T.loc()).format(new java.util.Date(when)));
        return NextEvent.when(new NextEvent.Ev(0, "", when, when, false), now, IsolaPhone.h24(c));
    }
}
