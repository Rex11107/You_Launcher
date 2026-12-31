package it.rex.youlauncher;

import android.app.Notification;
import android.content.Context;
import android.graphics.Bitmap;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.service.notification.StatusBarNotification;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Una cosa in corso (o appena successa) che l'isola può mostrare. Più è bassa la priorità, più è importante. */
final class IsolaItem {
    static final int CALL = 0, NAV = 1, TIMER = 2, TORCH = 3, PROGRESS = 4, MEDIA = 5, NOTE = 6, CHARGE = 7, RINGER = 8, AUDIO = 9, NET = 10, USB = 11, PANEL = 12, HOME = 13;
    /** Nomi per le impostazioni, nello stesso ordine dei tipi. */
    static final String[] IDS = {"call", "nav", "timer", "torch", "progress", "media", "note", "charge", "ringer", "audio", "net", "usb", "panel", "home"};

    final int kind;
    String key = "", pkg = "", title = "", text = "", trail = "";
    /** Stato a destra della fotocamera negli avvisi su una riga ("VPN … Attiva"). */
    String state = "";
    /** Codice di verifica trovato nel testo, da mostrare grande e copiare. */
    String code = "";
    int icon;
    /** Copertina o foto di chi scrive (tonda), e icona vera dell'app. */
    Bitmap cover, face, app;
    /** Colore di chi l'ha mandata (copertina, app): 0 = quello del tema. */
    int color;
    /** Chiamata che sta squillando. */
    boolean ringing;
    /** Quello che si vede resta anche passato il momento (la ricarica, se lo si sceglie). */
    boolean stay;
    ShadeNote note;
    /** Istante di fine (conto alla rovescia) o di inizio (cronometro); 0 se non c'è. */
    long when;
    boolean down;
    /** Avanzamento 0..1, o -1. */
    float part = -1;
    /** Avanzamento a tratti: dove finisce ognuno (0..1), il suo colore (0 = del tema) e le tappe; null se è una barra sola. */
    float[] steps, stops;
    int[] inks;
    /** Colore proprio (es. rosso per la batteria scarica), 0 = quello del tema. */
    int tint;
    /** Appena successo: passa davanti a tutto fino a questo istante (uptime), poi torna al suo posto o sparisce. */
    long until;
    /** Quando è successo (ora del telefono): tra due avvisi ancora freschi viene prima l'ultimo. */
    long born;

    IsolaItem(int kind, String key) {
        this.kind = kind;
        this.key = key;
    }

    int order(long now) {
        return until > now ? kind - 100 : kind;
    }

    /** Cose che durano solo un momento: finito quello, spariscono. */
    boolean momentary() {
        return !stay && kind >= NOTE && kind < PANEL;
    }

    /** Avvisi del telefono: una riga sola, larga, ai lati della fotocamera. */
    boolean line() {
        return kind == CHARGE || kind == RINGER || kind == AUDIO || kind == NET || kind == USB;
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
        java.util.Collections.sort(out, (a, b) -> {
            if (a.ringing != b.ringing) return a.ringing ? -1 : 1; // chi chiama non aspetta dietro a un messaggio
            if (a.until > now && b.until > now && a.born != b.born) return Long.compare(b.born, a.born);
            return Integer.compare(a.order(now), b.order(now));
        });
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
        long[] time = chrono && no.when > 0 ? null : time(c, n);
        int kind;
        if (time != null) kind = TIMER;
        else if (Notification.CATEGORY_CALL.equals(cat)) kind = CALL;
        else if (Notification.CATEGORY_NAVIGATION.equals(cat)) kind = NAV;
        else if (Notification.CATEGORY_STOPWATCH.equals(cat) || chrono) kind = TIMER;
        else if (Notification.CATEGORY_PROGRESS.equals(cat) || max > 0 || busy || crit != null) kind = PROGRESS;
        else {
            String all = x.getCharSequence(Notification.EXTRA_TITLE, "") + " " + x.getCharSequence(Notification.EXTRA_TEXT, "");
            if (eta(all).isEmpty() && (no.flags & PROMOTED) == 0) return null; // corse e consegne che dicono i minuti solo a parole
            kind = PROGRESS;
        }
        IsolaItem i = new IsolaItem(kind, n.getKey());
        i.note = ShadeNote.of(c, n, false);
        i.color = no.color;
        i.pkg = n.getPackageName();
        i.title = i.note.title;
        i.text = i.note.text;
        if (i.title.isEmpty()) i.title = i.note.app;
        i.icon = kind == CALL ? 0xf0d4 : kind == TIMER ? 0xe425 : kind == PROGRESS ? 0xf090 : 0xe7f5;
        if (time != null) {
            i.when = time[0];
            i.down = time[2] == 1;
            if (i.when == 0) i.trail = clock(time[1]); // in pausa
        } else if (chrono) {
            i.when = no.when;
            i.down = x.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN);
        }
        if (max > 0 && !busy) {
            i.part = i.note.part;
            i.trail = Math.round(i.part * 100) + "%";
        }
        if (kind == PROGRESS && Build.VERSION.SDK_INT >= 36 && x.getString(Notification.EXTRA_TEMPLATE, "").endsWith("ProgressStyle")) i.trip(c, no);
        i.ringing = kind == CALL && x.getInt("android.callType", 0) == 1;
        if (kind == CALL) i.face = i.note.face();
        if (crit != null && crit.length() > 0) i.trail = crit.toString();
        else if (i.trail.isEmpty() && kind == NAV) {
            i.trail = brief(i.title);
            if (i.trail.isEmpty()) i.trail = brief(i.text);
        } else if (i.trail.isEmpty() && kind == PROGRESS) i.trail = eta(i.title + " " + i.text);
        return i;
    }

    /** Attività che Android stesso mette in evidenza (da Android 16); 0 dove non esiste. */
    private static final int PROMOTED = promoted();

    private static int promoted() {
        try {
            return Notification.class.getField("FLAG_PROMOTED_ONGOING").getInt(null);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return 0;
        }
    }

    /** Tratti e tappe di una corsa o di una consegna. Metodi pubblici di Android 16, chiamati per nome perché l'app si compila ancora con il 15. */
    private void trip(Context c, Notification no) {
        try {
            Object st = Notification.Builder.recoverBuilder(c, no).getStyle();
            if (st == null) return;
            java.util.List<?> seg = (java.util.List<?>) call(st, "getProgressSegments"), pts = (java.util.List<?>) call(st, "getProgressPoints");
            float all = 0;
            for (Object o : seg) all += (Integer) call(o, "getLength");
            if (all <= 0) all = (Integer) call(st, "getProgressMax");
            if (all <= 0 || seg.size() < 2 && pts.isEmpty()) return;
            int n = Math.max(1, seg.size());
            float[] ends = new float[n], at = new float[pts.size()];
            int[] cols = new int[n];
            float sum = 0;
            for (int i = 0; i < seg.size(); i++) {
                ends[i] = (sum += (Integer) call(seg.get(i), "getLength")) / all;
                cols[i] = (Integer) call(seg.get(i), "getColor");
            }
            if (seg.isEmpty()) ends[0] = 1;
            for (int i = 0; i < at.length; i++) at[i] = Math.max(0, Math.min(1, (Integer) call(pts.get(i), "getPosition") / all));
            if (!(Boolean) call(st, "isProgressIndeterminate")) {
                part = Math.max(0, Math.min(1, (Integer) call(st, "getProgress") / all));
                if (trail.isEmpty()) trail = Math.round(part * 100) + "%";
            }
            if (part < 0) return;
            steps = ends;
            inks = cols;
            stops = at;
        } catch (ReflectiveOperationException | RuntimeException ignored) { // resta la barra semplice
        }
    }

    private static Object call(Object o, String name) throws ReflectiveOperationException {
        return o.getClass().getMethod(name).invoke(o);
    }

    private static final Pattern CLOCKS = Pattern.compile("clock|timer|alarm|stopwatch|orologio", Pattern.CASE_INSENSITIVE);
    private static final Pattern GO_ON = Pattern.compile("riprendi|resume|continu|avvia|start", Pattern.CASE_INSENSITIVE), PAUSE = Pattern.compile("paus|sospendi", Pattern.CASE_INSENSITIVE);

    static boolean clockApp(String pkg) {
        return CLOCKS.matcher(pkg).find();
    }

    /**
     * Tempo di un timer o di un cronometro che non usa il contatore classico delle notifiche: le app Orologio recenti lo mettono
     * tra le "misure" delle attività in diretta di Android, quelle meno recenti in un disegno proprio.
     * Restituisce {istante zero in ms, o 0 se è in pausa; tempo fermo in ms; 1 se conta alla rovescia}, o null.
     */
    static long[] time(Context c, StatusBarNotification n) {
        Notification no = n.getNotification();
        if (no.extras == null || !n.isOngoing()) return null;
        long[] m = metric(no.extras, System.currentTimeMillis(), SystemClock.elapsedRealtime());
        return m != null || !clockApp(n.getPackageName()) ? m : drawn(c, no);
    }

    @SuppressWarnings("deprecation")
    static long[] metric(Bundle x, long wall, long up) {
        try {
            Object l = x.get("android.metrics");
            Object[] all = l instanceof List ? ((List<?>) l).toArray() : l instanceof Object[] ? (Object[]) l : new Object[0];
            int main = x.getInt("android.metrics.criticalIndex", 0);
            for (int i = -1; i < all.length; i++) { // prima quella principale, poi le altre
                int k = i < 0 ? main : i;
                if (k < 0 || k >= all.length || !(all[k] instanceof Bundle)) continue;
                Bundle v = ((Bundle) all[k]).getBundle("value");
                if (v == null) continue;
                long[] t = zero(v.getLong("zeroElapsedRealtime", -1), v.containsKey("pausedDuration") ? Math.max(0, v.getLong("pausedDuration")) : -1, v.getBoolean("countDown"), wall, up);
                if (t != null) return t;
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    /** Da "tempo dall'accensione" a orologio; senza né l'uno né l'altro non è un tempo. */
    static long[] zero(long zeroUp, long paused, boolean down, long wall, long up) {
        if (zeroUp > 0) return new long[]{wall + zeroUp - up, 0, down ? 1 : 0};
        return paused >= 0 ? new long[]{0, paused, down ? 1 : 0} : null;
    }

    /** Il cronometro dentro al disegno della notifica di un'app Orologio. */
    @SuppressWarnings("deprecation")
    private static long[] drawn(Context c, Notification no) {
        for (android.widget.RemoteViews v : new android.widget.RemoteViews[]{no.contentView, no.bigContentView}) {
            if (v == null) continue;
            try {
                android.widget.Chronometer k = chronometer(v.apply(c, new android.widget.FrameLayout(c)));
                if (k == null) continue;
                long up = SystemClock.elapsedRealtime(), left = k.getBase() - up;
                boolean stop = false, run = false;
                if (no.actions != null) for (Notification.Action a : no.actions) {
                    if (a == null || a.title == null) continue;
                    stop |= GO_ON.matcher(a.title).find();
                    run |= PAUSE.matcher(a.title).find();
                }
                k.stop();
                return zero(stop && !run ? -1 : k.getBase(), Math.abs(left), k.isCountDown(), System.currentTimeMillis(), up);
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    private static android.widget.Chronometer chronometer(android.view.View v) {
        if (v.getVisibility() != android.view.View.VISIBLE) return null;
        if (v instanceof android.widget.Chronometer) return (android.widget.Chronometer) v;
        if (v instanceof android.view.ViewGroup) for (int i = 0; i < ((android.view.ViewGroup) v).getChildCount(); i++) {
            android.widget.Chronometer k = chronometer(((android.view.ViewGroup) v).getChildAt(i));
            if (k != null) return k;
        }
        return null;
    }

    /**
     * Arrivati al 100% (o al limite scelto) molti telefoni staccano e riattaccano la corrente da soli: per Android è come se si
     * togliesse e rimettesse il cavo. gap = da quanto era staccato (-1 se non si sa).
     */
    static boolean samePlug(long gap, int level) {
        return gap >= 0 && (gap < 15000 || level >= 98 && gap < 30 * 60000L);
    }

    private static final Pattern MIN = Pattern.compile("(\\d{1,3})\\s?(min\\b|minut|mins\\b)", Pattern.CASE_INSENSITIVE);
    private static final Pattern WAY = Pattern.compile("arriv|consegn|corsa|rider|driver|autista|ordine|delivery|deliver|pickup|on the way|in viaggio|ritiro", Pattern.CASE_INSENSITIVE);

    /** "Il rider arriva tra 12 minuti" diventa "12 min"; vuoto se non parla di qualcosa in arrivo. */
    static String eta(String s) {
        if (s == null || !WAY.matcher(s).find()) return "";
        Matcher m = MIN.matcher(s);
        return m.find() ? m.group(1) + " min" : "";
    }

    private static final Pattern CODE = Pattern.compile("(?<![\\d.,€$/:]|\\d-)(\\d{3}[ -]\\d{3}|\\d{4,8})(?![\\d€%/:]|[.,]\\d)");
    private static final Pattern ASK = Pattern.compile("codic|code\\b|otp|\\bpin\\b|verific|verif|password monouso|one-time|autenticazion|2fa|accesso", Pattern.CASE_INSENSITIVE);

    /** Codice usa e getta dentro a un messaggio; vuoto se il testo non parla di codici. */
    static String code(String s) {
        if (s == null || !ASK.matcher(s).find()) return "";
        Matcher m = CODE.matcher(s);
        while (m.find()) {
            String k = m.group(1).replaceAll("[ -]", "");
            if (k.length() == 4 && (k.startsWith("19") || k.startsWith("20"))) continue; // è un anno
            return k;
        }
        return "";
    }

    /** Il colore più vivo di un'immagine, 0 se è grigia. */
    static int vivid(Bitmap b) {
        if (b == null) return 0;
        try {
            Bitmap k = b.getConfig() == Bitmap.Config.HARDWARE ? b.copy(Bitmap.Config.ARGB_8888, false) : b;
            k = Bitmap.createScaledBitmap(k, 20, 20, true);
            int[] px = new int[400];
            k.getPixels(px, 0, 20, 0, 0, 20, 20);
            return vivid(px);
        } catch (Exception e) {
            return 0;
        }
    }

    static int vivid(int[] px) {
        float[] sum = new float[12], r = new float[12], g = new float[12], bl = new float[12];
        for (int p : px) {
            int R = p >> 16 & 255, G = p >> 8 & 255, B = p & 255, hi = Math.max(R, Math.max(G, B)), lo = Math.min(R, Math.min(G, B));
            if ((p >>> 24) < 128 || hi < 40 || hi - lo < 28) continue;
            float h = hi == R ? (G - B) / (float) (hi - lo) : hi == G ? 2 + (B - R) / (float) (hi - lo) : 4 + (R - G) / (float) (hi - lo);
            int k = Math.floorMod(Math.round(h * 2), 12);
            float w = (hi - lo) / (float) hi * hi;
            sum[k] += w;
            r[k] += R * w;
            g[k] += G * w;
            bl[k] += B * w;
        }
        int best = 0;
        float all = 0;
        for (int i = 0; i < 12; i++) {
            all += sum[i];
            if (sum[i] > sum[best]) best = i;
        }
        if (all < px.length * 4f) return 0;
        return 0xFF000000 | Math.round(r[best] / sum[best]) << 16 | Math.round(g[best] / sum[best]) << 8 | Math.round(bl[best] / sum[best]);
    }
}
