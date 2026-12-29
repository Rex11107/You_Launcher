package it.rex.youlauncher;

import android.app.Notification;
import android.content.Context;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.service.notification.StatusBarNotification;

import java.util.ArrayList;
import java.util.List;

/** Una cosa in corso (o appena successa) che l'isola può mostrare. Più è bassa la priorità, più è importante. */
final class IsolaItem {
    static final int CALL = 0, NAV = 1, TIMER = 2, TORCH = 3, PROGRESS = 4, MEDIA = 5, NOTE = 6, CHARGE = 7, RINGER = 8;
    /** Nomi per le impostazioni, nello stesso ordine dei tipi. */
    static final String[] IDS = {"call", "nav", "timer", "torch", "progress", "media", "note", "charge", "ringer"};

    final int kind;
    String key = "", pkg = "", title = "", text = "", trail = "";
    int icon;
    Bitmap cover;
    ShadeNote note;
    /** Istante di fine (conto alla rovescia) o di inizio (cronometro); 0 se non c'è. */
    long when;
    boolean down;
    /** Avanzamento 0..1, o -1. */
    float part = -1;
    /** Colore proprio (es. rosso per la batteria scarica), 0 = quello del tema. */
    int tint;
    /** Appena successo: passa davanti a tutto fino a questo istante (uptime), poi torna al suo posto o sparisce. */
    long until;

    IsolaItem(int kind, String key) {
        this.kind = kind;
        this.key = key;
    }

    int order(long now) {
        return until > now ? kind - 100 : kind;
    }

    /** Cose che durano solo un momento: finito quello, spariscono. */
    boolean momentary() {
        return kind == NOTE || kind == CHARGE || kind == RINGER;
    }

    /** Il testo piccolo accanto alla fotocamera, aggiornato a questo istante. */
    String trail(long wall) {
        return when > 0 ? clock(down ? when - wall : wall - when) : trail;
    }

    static String clock(long ms) {
        long s = Math.max(0, ms) / 1000;
        long h = s / 3600, m = s / 60 % 60;
        s %= 60;
        return h > 0 ? h + ":" + two(m) + ":" + two(s) : m + ":" + two(s);
    }

    private static String two(long v) {
        return v < 10 ? "0" + v : String.valueOf(v);
    }

    /** Il più importante per primo; a parità resta l'ordine di arrivo. */
    static List<IsolaItem> sort(List<IsolaItem> all, long now) {
        List<IsolaItem> out = new ArrayList<>();
        for (IsolaItem i : all) if (!i.momentary() || i.until > now) out.add(i);
        java.util.Collections.sort(out, (a, b) -> Integer.compare(a.order(now), b.order(now)));
        return out;
    }

    /** Prima parola utile di una riga lunga: "200 m · Via Roma" diventa "200 m". */
    static String brief(String s) {
        if (s == null) return "";
        String t = s.trim();
        for (String cut : new String[]{" · ", " - ", " – ", " • ", "\n", ","}) {
            int i = t.indexOf(cut);
            if (i > 0) t = t.substring(0, i);
        }
        return t.length() <= 8 ? t : "";
    }

    /** Chiamate, navigazione, timer e avanzamenti dalle notifiche fisse; null per tutte le altre. */
    static IsolaItem live(Context c, StatusBarNotification n) {
        Notification no = n.getNotification();
        Bundle x = no.extras;
        if (x == null || !n.isOngoing() || (no.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return null;
        String cat = no.category == null ? "" : no.category;
        if (Notification.CATEGORY_TRANSPORT.equals(cat) || x.containsKey(Notification.EXTRA_MEDIA_SESSION)) return null;
        boolean chrono = x.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER);
        int max = x.getInt(Notification.EXTRA_PROGRESS_MAX, 0);
        boolean busy = x.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE);
        CharSequence crit = x.getCharSequence("android.shortCriticalText"); // attività in diretta di Android 16
        int kind;
        if (Notification.CATEGORY_CALL.equals(cat)) kind = CALL;
        else if (Notification.CATEGORY_NAVIGATION.equals(cat)) kind = NAV;
        else if (Notification.CATEGORY_STOPWATCH.equals(cat) || chrono) kind = TIMER;
        else if (Notification.CATEGORY_PROGRESS.equals(cat) || max > 0 || busy || crit != null) kind = PROGRESS;
        else return null;
        IsolaItem i = new IsolaItem(kind, n.getKey());
        i.note = ShadeNote.of(c, n, false);
        i.pkg = n.getPackageName();
        i.title = i.note.title;
        i.text = i.note.text;
        if (i.title.isEmpty()) i.title = i.note.app;
        i.icon = kind == CALL ? 0xf0d4 : kind == TIMER ? 0xe425 : kind == PROGRESS ? 0xf090 : 0xe7f5;
        if (chrono) {
            i.when = no.when;
            i.down = x.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN);
        }
        if (max > 0 && !busy) {
            i.part = i.note.part;
            i.trail = Math.round(i.part * 100) + "%";
        }
        if (crit != null && crit.length() > 0) i.trail = crit.toString();
        else if (i.trail.isEmpty() && kind == NAV) {
            i.trail = brief(i.title);
            if (i.trail.isEmpty()) i.trail = brief(i.text);
        }
        return i;
    }
}
