package it.rex.youlauncher;

import android.app.Notification;
import android.app.PendingIntent;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.Bundle;
import android.os.Parcelable;
import android.service.notification.StatusBarNotification;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Una notifica come la mostra la tendina: solo ciò che serve a disegnarla e a usarla, letto una volta. */
final class ShadeNote {
    String key = "", pkg = "", app = "", title = "", text = "", big = "";
    long when;
    boolean clearable = true, silent, autoCancel, bar, busy, chrono;
    /** Avanzamento da 0 a 1. */
    float part;
    /** Icona piccola (di un colore solo) e immagine a destra. */
    Drawable small, large;
    Bitmap picture;
    PendingIntent open;
    /** Chiamate: rispondi, rifiuta, chiudi. */
    PendingIntent answer, decline, hangup;
    Notification.Action[] actions = new Notification.Action[0];

    private static PendingIntent intent(Bundle x, String key) {
        Object o = x.get(key);
        return o instanceof PendingIntent ? (PendingIntent) o : null;
    }

    /** Immagine di chi scrive o chiama, se la notifica ne ha una. */
    Bitmap face() {
        return bitmap(large, 128);
    }

    static Bitmap bitmap(Drawable d, int size) {
        if (d == null) return null;
        if (d instanceof android.graphics.drawable.BitmapDrawable) return ((android.graphics.drawable.BitmapDrawable) d).getBitmap();
        try {
            Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            d.setBounds(0, 0, size, size);
            d.draw(new android.graphics.Canvas(b));
            return b;
        } catch (Exception e) {
            return null;
        }
    }

    static ShadeNote of(Context c, StatusBarNotification n, boolean silent) {
        Notification no = n.getNotification();
        Bundle x = no.extras == null ? new Bundle() : no.extras;
        ShadeNote o = new ShadeNote();
        o.key = n.getKey();
        o.pkg = n.getPackageName();
        o.app = label(c, o.pkg);
        o.title = str(x.getCharSequence(Notification.EXTRA_TITLE));
        o.text = str(x.getCharSequence(Notification.EXTRA_TEXT));
        o.big = str(x.getCharSequence(Notification.EXTRA_BIG_TEXT));
        lines(x, o);
        if (o.big.isEmpty()) o.big = o.text;
        if (o.text.isEmpty()) o.text = o.big;
        o.when = no.when > 0 ? no.when : n.getPostTime();
        o.chrono = x.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER);
        o.clearable = n.isClearable();
        o.silent = silent;
        o.autoCancel = (no.flags & Notification.FLAG_AUTO_CANCEL) != 0;
        int max = x.getInt(Notification.EXTRA_PROGRESS_MAX, 0);
        o.busy = x.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE);
        o.bar = max > 0 || o.busy;
        o.part = max > 0 ? Math.max(0f, Math.min(1f, x.getInt(Notification.EXTRA_PROGRESS, 0) / (float) max)) : 0f;
        o.small = load(c, no.getSmallIcon());
        if (o.small != null) o.small.setLevel(no.iconLevel); // alcune icone di sistema hanno più disegni, uno per livello
        o.large = load(c, no.getLargeIcon());
        o.picture = picture(x);
        o.open = no.contentIntent;
        o.answer = intent(x, "android.answerIntent");
        o.decline = intent(x, "android.declineIntent");
        o.hangup = intent(x, "android.hangUpIntent");
        if (no.actions != null) o.actions = no.actions;
        return o;
    }

    /** Conversazioni e elenchi: le ultime righe, una sotto l'altra. */
    private static void lines(Bundle x, ShadeNote o) {
        try {
            Parcelable[] ms = x.getParcelableArray(Notification.EXTRA_MESSAGES);
            StringBuilder b = new StringBuilder();
            if (ms != null && ms.length > 0) {
                for (int i = Math.max(0, ms.length - 6); i < ms.length; i++) {
                    if (!(ms[i] instanceof Bundle)) continue;
                    String who = str(((Bundle) ms[i]).getCharSequence("sender")), t = str(((Bundle) ms[i]).getCharSequence("text"));
                    if (t.isEmpty()) continue;
                    if (b.length() > 0) b.append('\n');
                    b.append(who.isEmpty() || who.equals(o.title) ? t : who + ": " + t);
                }
            } else {
                CharSequence[] ls = x.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
                if (ls != null) for (CharSequence l : ls) b.append(b.length() > 0 ? "\n" : "").append(str(l));
            }
            if (b.length() > 0) o.big = b.toString();
        } catch (Exception ignored) {
        }
    }

    @SuppressWarnings("deprecation")
    private static Bitmap picture(Bundle x) {
        try {
            Object p = x.getParcelable(Notification.EXTRA_PICTURE);
            return p instanceof Bitmap ? (Bitmap) p : null;
        } catch (Exception e) {
            return null;
        }
    }

    private static Drawable load(Context c, Icon i) {
        try {
            return i == null ? null : i.loadDrawable(c);
        } catch (Exception e) {
            return null;
        }
    }

    private static String str(CharSequence s) {
        return s == null ? "" : s.toString().trim();
    }

    static String label(Context c, String pkg) {
        try {
            PackageManager pm = c.getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (Exception e) {
            return "Android";
        }
    }

    /** L'azione "Rispondi" con testo libero, se c'è. */
    static boolean replies(Notification.Action a) {
        if (a == null || a.getRemoteInputs() == null) return false;
        for (android.app.RemoteInput r : a.getRemoteInputs()) if (r.getAllowFreeFormInput()) return true;
        return false;
    }

    /** Un gruppo per app, nell'ordine di Android; quelle silenziose vanno in fondo. */
    static List<List<ShadeNote>> groups(List<ShadeNote> all) {
        List<List<ShadeNote>> out = new ArrayList<>();
        for (int pass = 0; pass < 2; pass++) {
            Map<String, List<ShadeNote>> m = new LinkedHashMap<>();
            for (ShadeNote n : all) {
                if (n.silent != (pass == 1)) continue;
                List<ShadeNote> l = m.get(n.pkg);
                if (l == null) m.put(n.pkg, l = new ArrayList<>());
                l.add(n);
            }
            out.addAll(m.values());
        }
        return out;
    }

    /** Tempo passato, corto: "ora", "5 min", "3 h", "2 g". */
    static String ago(long when, long now) {
        long m = (now - when) / 60000L;
        if (m < 1) return T.t("ora");
        if (m < 60) return m + " min";
        if (m < 60 * 24) return m / 60 + " h";
        return m / (60 * 24) + T.t(" g");
    }

    /** Apre la notifica o esegue un'azione; false se l'app l'ha già ritirata. */
    static boolean fire(Context c, PendingIntent p) {
        if (p == null) return false;
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                android.app.ActivityOptions o = android.app.ActivityOptions.makeBasic();
                o.setPendingIntentBackgroundActivityStartMode(android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED);
                p.send(c, 0, null, null, null, null, o.toBundle());
            } else p.send();
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
