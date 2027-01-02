package it.rex.youlauncher;

import android.app.Notification;
import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Accesso alle notifiche (facoltativo): pallini sulle icone, anteprima nel menu delle app
 * e controllo della musica in riproduzione. Nulla viene salvato o inviato altrove.
 */
public class DotNotifications extends NotificationListenerService {
    interface Listener {
        void onNotificationsChanged();
        void onMediaChanged();
    }

    private static DotNotifications instance;
    private static Listener listener;
    private static final Handler UI = new Handler(Looper.getMainLooper());

    /** Notifiche visibili per pacchetto (solo quelle che l'utente vede, non i servizi in corso). */
    private static Map<String, List<StatusBarNotification>> byPkg = new HashMap<>();

    // musica
    static String mTitle = "", mArtist = "", mPkg = "";
    static Bitmap mArt;
    static boolean mPlaying, mActive;
    private static MediaController controller;
    private MediaSessionManager msm;

    static boolean active() {
        return instance != null;
    }

    static void setListener(Listener l) {
        listener = l;
    }

    /** La tendina ascolta mentre è aperta, insieme alla home. */
    private static Listener shade;

    static void setShade(Listener l) {
        shade = l;
    }

    /** Tutto ciò che mostrerebbe la tendina di Android, nel suo ordine. */
    private static StatusBarNotification[] raw = new StatusBarNotification[0];

    static List<ShadeNote> shade(Context c) {
        List<ShadeNote> out = new ArrayList<>();
        DotNotifications s = instance;
        if (s == null) return out;
        java.util.Set<String> kids = new java.util.HashSet<>();
        for (StatusBarNotification n : raw) if ((n.getNotification().flags & Notification.FLAG_GROUP_SUMMARY) == 0) kids.add(n.getGroupKey());
        RankingMap rank = null;
        try {
            rank = s.getCurrentRanking();
        } catch (Exception ignored) {
        }
        Ranking r = new Ranking();
        for (StatusBarNotification n : raw) {
            if (out.size() >= 40) break;
            Notification no = n.getNotification();
            boolean summary = (no.flags & Notification.FLAG_GROUP_SUMMARY) != 0;
            if (summary && kids.contains(n.getGroupKey())) continue; // il riassunto di un gruppo ripete le notifiche che contiene
            if (Notification.CATEGORY_TRANSPORT.equals(no.category) || no.extras != null && no.extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) continue;
            boolean quiet = rank != null && rank.getRanking(n.getKey(), r) && r.getImportance() < android.app.NotificationManager.IMPORTANCE_DEFAULT;
            try {
                ShadeNote x = ShadeNote.of(c, n, quiet);
                if (!x.title.isEmpty() || !x.text.isEmpty()) out.add(x);
            } catch (Exception ignored) {
            }
        }
        return out;
    }

    /** L'isola ascolta sempre, se è accesa. */
    private static Listener isola;

    static void setIsola(Listener l) {
        isola = l;
    }

    /** Attività in corso per l'isola: chiamate, navigazione, timer, avanzamenti. */
    static List<IsolaItem> live(Context c) {
        List<IsolaItem> out = new ArrayList<>();
        Map<String, IsolaItem> now = new HashMap<>();
        for (StatusBarNotification n : raw) {
            if (n.getPackageName().equals(c.getPackageName())) continue;
            IsolaItem i = null;
            String id = n.getKey() + "|" + n.getPostTime(); // l'elenco si rilegge a ogni avviso e gli oggetti sono sempre nuovi
            if (read.containsKey(id)) i = read.get(id);
            else try {
                i = IsolaItem.live(c, n);
            } catch (Exception ignored) {
            }
            now.put(id, i);
            if (i != null) out.add(i);
        }
        read = now;
        return out;
    }

    /** Notifiche già lette: rileggerle ogni pochi secondi vorrebbe dire ricaricarne le icone ogni volta. */
    private static Map<String, IsolaItem> read = new HashMap<>();

    /** C'è una notifica fissa di un'app Orologio messa dopo questo istante? Dice se il timer chiesto è partito davvero. */
    static boolean clockSince(String pkg, long wall) {
        for (StatusBarNotification n : raw) {
            if (n.isOngoing() && n.getPostTime() >= wall && (n.getPackageName().equals(pkg) || IsolaItem.clockApp(n.getPackageName()))) return true;
        }
        return false;
    }

    /** "Solo l'isola" spenta: torna il riquadro di Android dove l'avevamo tolto. */
    static void bannersBack(android.content.SharedPreferences p) {
        if (instance != null) HeadsUp.raise(instance, p);
    }

    /** Notifiche che suonano o vibrano, con l'importanza data da Android (4 = mostra già il suo banner). */
    static List<Object[]> alerts() {
        List<Object[]> out = new ArrayList<>();
        DotNotifications s = instance;
        if (s == null) return out;
        try {
            RankingMap rank = s.getCurrentRanking();
            for (List<StatusBarNotification> l : byPkg.values()) {
                for (StatusBarNotification n : l) {
                    Ranking r = new Ranking();
                    if (!rank.getRanking(n.getKey(), r) || r.getImportance() < android.app.NotificationManager.IMPORTANCE_DEFAULT || !r.matchesInterruptionFilter()) continue;
                    if (!n.isOngoing()) HeadsUp.saw(s, n.getPackageName(), r);
                    out.add(new Object[]{n, r.getImportance()});
                }
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    /** Durata del brano e punto in cui è, in millisecondi; 0 se il lettore non li dice. */
    static long duration() {
        return mLong;
    }

    /** Stato e durata tenuti da parte: chiederli al lettore a ogni fotogramma rallenterebbe le animazioni. */
    private static PlaybackState mState;
    private static long mLong;

    static long position() {
        PlaybackState p = mState;
        if (p == null) return 0;
        long at = p.getPosition();
        if (p.getState() == PlaybackState.STATE_PLAYING) at += (long) ((android.os.SystemClock.elapsedRealtime() - p.getLastPositionUpdateTime()) * p.getPlaybackSpeed());
        return Math.max(0, mLong > 0 ? Math.min(mLong, at) : at);
    }

    /** Tasti in più del lettore (casuale, mi piace…), al massimo due. */
    static List<PlaybackState.CustomAction> extras() {
        List<PlaybackState.CustomAction> out = new ArrayList<>();
        try {
            PlaybackState p = mState;
            if (p != null) for (PlaybackState.CustomAction a : p.getCustomActions()) if (out.size() < 2 && a.getIcon() != 0) out.add(a);
        } catch (Exception ignored) {
        }
        return out;
    }

    static void extra(PlaybackState.CustomAction a) {
        try {
            if (controller != null) controller.getTransportControls().sendCustomAction(a, a.getExtras());
        } catch (Exception ignored) {
        }
    }

    /** I prossimi brani, se il lettore li racconta. */
    static List<MediaSession.QueueItem> queue(int max) {
        List<MediaSession.QueueItem> out = new ArrayList<>();
        try {
            List<MediaSession.QueueItem> q = controller == null ? null : controller.getQueue();
            if (q == null) return out;
            PlaybackState p = controller.getPlaybackState();
            long now = p == null ? -1 : p.getActiveQueueItemId();
            boolean after = false;
            for (MediaSession.QueueItem i : q) if (i.getQueueId() == now) after = true;
            boolean past = after;
            for (MediaSession.QueueItem i : q) {
                if (past) {
                    if (i.getQueueId() == now) past = false;
                    continue;
                }
                if (out.size() < max && i.getDescription().getTitle() != null) out.add(i);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    static void play(long id) {
        try {
            if (controller != null) controller.getTransportControls().skipToQueueItem(id);
        } catch (Exception ignored) {
        }
    }

    static void seek(long ms) {
        try {
            if (controller != null) controller.getTransportControls().seekTo(ms);
        } catch (Exception ignored) {
        }
    }

    static void cancel(List<ShadeNote> l) {
        DotNotifications s = instance;
        if (s == null) return;
        java.util.Set<String> gone = new java.util.HashSet<>();
        for (ShadeNote n : l) if (n.clearable) gone.add(n.key);
        // spariscono subito dall'elenco: la conferma di Android arriva dopo e intanto non devono ricomparire
        List<StatusBarNotification> left = new ArrayList<>();
        for (StatusBarNotification n : raw) if (!gone.contains(n.getKey())) left.add(n);
        raw = left.toArray(new StatusBarNotification[0]);
        for (ShadeNote n : l) {
            if (!n.clearable) continue;
            try {
                s.cancelNotification(n.key);
            } catch (Exception ignored) {
            }
        }
    }

    /** Di importanza minima: nemmeno Android ne mostra l'icona in alto. */
    static boolean minor(StatusBarNotification n) {
        DotNotifications s = instance;
        try {
            Ranking r = new Ranking();
            return s != null && s.getCurrentRanking().getRanking(n.getKey(), r) && r.getImportance() <= android.app.NotificationManager.IMPORTANCE_MIN;
        } catch (Exception e) {
            return false;
        }
    }

    /** Cambia ogni volta che cambiano le notifiche. */
    static int stamp;

    /** Toglie tutto ciò che si può togliere, come "Cancella tutto" della tendina. */
    static void clear() {
        DotNotifications s = instance;
        if (s == null) return;
        for (StatusBarNotification n : all()) {
            if (!n.isClearable()) continue;
            try {
                s.cancelNotification(n.getKey());
            } catch (Exception ignored) {
            }
        }
    }

    static int count(String pkg) {
        List<StatusBarNotification> l = byPkg.get(pkg);
        return l == null ? 0 : l.size();
    }

    static List<StatusBarNotification> of(String pkg) {
        List<StatusBarNotification> l = byPkg.get(pkg);
        return l == null ? new ArrayList<>() : new ArrayList<>(l);
    }

    /** Tutte le notifiche visibili (senza quelle fisse). */
    static List<StatusBarNotification> all() {
        List<StatusBarNotification> out = new ArrayList<>();
        for (List<StatusBarNotification> l : byPkg.values()) out.addAll(l);
        return out;
    }

    /** Messaggi (chat, SMS, email) di tutte le app, dal più recente. */
    static List<StatusBarNotification> messages(int max) {
        List<StatusBarNotification> out = new ArrayList<>();
        for (List<StatusBarNotification> l : byPkg.values()) {
            for (StatusBarNotification n : l) {
                Notification no = n.getNotification();
                String tpl = no.extras == null ? null : no.extras.getString(Notification.EXTRA_TEMPLATE);
                boolean msg = Notification.CATEGORY_MESSAGE.equals(no.category) || Notification.CATEGORY_EMAIL.equals(no.category)
                        || (tpl != null && tpl.contains("MessagingStyle"));
                if (msg) out.add(n);
            }
        }
        java.util.Collections.sort(out, (x, y) -> Long.compare(y.getPostTime(), x.getPostTime()));
        return out.size() > max ? new ArrayList<>(out.subList(0, max)) : out;
    }

    /** Risponde a una notifica come dalla tendina (azione con RemoteInput). Restituisce false se non riesce. */
    static boolean reply(android.content.Context c, Notification.Action ac, String text) {
        if (ac == null || text == null || text.trim().isEmpty()) return false;
        try {
            android.app.RemoteInput[] ins = ac.getRemoteInputs();
            android.os.Bundle res = new android.os.Bundle();
            for (android.app.RemoteInput ri : ins) if (ri.getAllowFreeFormInput()) res.putCharSequence(ri.getResultKey(), text.trim());
            android.content.Intent fill = new android.content.Intent();
            android.app.RemoteInput.addResultsToIntent(ins, fill, res);
            ac.actionIntent.send(c, 0, fill);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    static void dismissAll(String pkg) {
        DotNotifications s = instance;
        if (s == null) return;
        for (StatusBarNotification n : of(pkg)) {
            try {
                s.cancelNotification(n.getKey());
            } catch (Exception ignored) {
            }
        }
    }

    /** Non disturbare (solo priorità) acceso o spento; false se l'accesso alle notifiche non è attivo. */
    static boolean setDnd(boolean on) {
        DotNotifications s = instance;
        if (s == null) return false;
        try {
            s.requestInterruptionFilter(on ? INTERRUPTION_FILTER_PRIORITY : INTERRUPTION_FILTER_ALL);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    // ---------- ciclo di vita ----------

    @Override
    public void onListenerConnected() {
        instance = this;
        rebuild();
        listenMedia(5);
    }

    /** Subito dopo un aggiornamento o l'accensione Android può rifiutare: si riprova invece di restare senza musica. */
    private void listenMedia(int tries) {
        if (instance != this) return;
        try {
            msm = (MediaSessionManager) getSystemService(Context.MEDIA_SESSION_SERVICE);
            ComponentName me = new ComponentName(this, DotNotifications.class);
            List<MediaController> now = msm.getActiveSessions(me);
            msm.removeOnActiveSessionsChangedListener(sessions);
            msm.addOnActiveSessionsChangedListener(sessions, me, UI);
            watch(now);
        } catch (Exception e) {
            if (tries > 0) UI.postDelayed(() -> listenMedia(tries - 1), 2000);
        }
    }

    @Override
    public void onListenerDisconnected() {
        instance = null;
        byPkg = new HashMap<>();
        raw = new StatusBarNotification[0];
        readOngoing(null); // senza accesso non si saprebbe quando finiscono
        try {
            if (msm != null) msm.removeOnActiveSessionsChangedListener(sessions);
        } catch (Exception ignored) {
        }
        watch(null);
        notifyChanged();
        try {
            requestRebind(new ComponentName(this, DotNotifications.class)); // se l'ha staccato il sistema, si riattacca
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        try {
            if (sbn != null && (!sbn.isOngoing() || HeadsUp.urgent(sbn.getNotification()))) HeadsUp.arrived(this, getSharedPreferences("dot", MODE_PRIVATE), sbn);
        } catch (RuntimeException ignored) { // gli avvisi si leggono comunque
        }
        // un download avvisa più volte al secondo: gli avanzamenti di chi c'è già si leggono insieme, tutto il resto subito
        boolean step = false;
        if (sbn != null && sbn.isOngoing() && sbn.getNotification().extras != null && sbn.getNotification().extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0) > 0)
            for (StatusBarNotification n : raw) if (n.getKey().equals(sbn.getKey())) step = true;
        if (!step) rebuild();
        else if (!waiting) {
            waiting = true;
            UI.postDelayed(later, 400);
        }
    }

    private boolean waiting;
    private final Runnable later = () -> {
        waiting = false;
        if (instance == this) rebuild();
    };

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        rebuild();
    }

    // ---------- attività in corso (per At a Glance, come la Now Bar di One UI) ----------

    /** Tipo dell'attività in corso più importante: "call", "nav", "timer", "progress" o "" se non ce n'è. */
    static volatile String ongoingKind = "";
    static volatile String ongoingText = "";
    /** Per i timer: istante di fine (conto alla rovescia) o di inizio (cronometro); 0 se non c'è. */
    static volatile long ongoingWhen;
    static volatile boolean ongoingCountDown;

    private static int rank(String kind) {
        switch (kind) {
            case "call": return 4;
            case "nav": return 3;
            case "timer": return 2;
            case "progress": return 1;
            default: return 0;
        }
    }

    /** Legge le notifiche fisse (chiamata, navigazione, timer, avanzamento) e tiene la più importante. */
    private void readOngoing(StatusBarNotification[] all) {
        String kind = "", text = "";
        long when = 0;
        boolean down = false;
        if (all != null) {
            for (StatusBarNotification n : all) {
                if (!n.isOngoing()) continue;
                String pkg = n.getPackageName();
                if (pkg.equals(getPackageName()) || "android".equals(pkg) || "com.android.systemui".equals(pkg)) continue;
                Notification no = n.getNotification();
                String cat = no.category == null ? "" : no.category;
                if (Notification.CATEGORY_TRANSPORT.equals(cat)) continue; // la musica ha già la sua riga
                android.os.Bundle ex = no.extras;
                boolean chrono = ex != null && ex.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER);
                int max = ex == null ? 0 : ex.getInt(Notification.EXTRA_PROGRESS_MAX, 0);
                String k;
                long[] time = chrono ? null : IsolaItem.time(this, n);
                if (time != null) k = "timer";
                else if (Notification.CATEGORY_CALL.equals(cat)) k = "call";
                else if (Notification.CATEGORY_NAVIGATION.equals(cat)) k = "nav";
                else if (Notification.CATEGORY_STOPWATCH.equals(cat) || Notification.CATEGORY_ALARM.equals(cat) || chrono) k = "timer";
                else if (Notification.CATEGORY_PROGRESS.equals(cat) || max > 0) k = "progress";
                else continue;
                if (rank(k) <= rank(kind)) continue;
                CharSequence t = ex == null ? null : ex.getCharSequence(Notification.EXTRA_TITLE);
                CharSequence x = ex == null ? null : ex.getCharSequence(Notification.EXTRA_TEXT);
                String s = t == null ? "" : t.toString();
                if (x != null && x.length() > 0) s = s.isEmpty() ? x.toString() : s + " · " + x;
                if ("progress".equals(k) && max > 0) {
                    int pr = ex.getInt(Notification.EXTRA_PROGRESS, 0);
                    s = (s.isEmpty() ? "" : s + " · ") + Math.round(100f * pr / max) + "%";
                }
                if ("call".equals(k) && s.isEmpty()) s = T.t("Chiamata in corso");
                kind = k;
                text = s;
                when = chrono ? no.when : time != null ? time[0] : 0;
                down = time != null ? time[2] == 1 : chrono && android.os.Build.VERSION.SDK_INT >= 24 && ex.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN);
            }
        }
        ongoingKind = kind;
        ongoingText = text;
        ongoingWhen = when;
        ongoingCountDown = down;
    }

    private void rebuild() {
        Map<String, List<StatusBarNotification>> m = new HashMap<>();
        StatusBarNotification[] all;
        try {
            all = getActiveNotifications();
        } catch (Exception e) {
            return; // Android a volte rifiuta per un attimo: meglio l'elenco di prima che uno vuoto
        }
        try {
            readOngoing(all);
        } catch (Exception ignored) {
        }
        try {
            raw = all == null ? new StatusBarNotification[0] : all;
            if (all != null) {
                for (StatusBarNotification n : all) {
                    if (n.isOngoing() || (n.getNotification().flags & Notification.FLAG_GROUP_SUMMARY) != 0) continue;
                    List<StatusBarNotification> l = m.get(n.getPackageName());
                    if (l == null) m.put(n.getPackageName(), l = new ArrayList<>());
                    l.add(n);
                }
            }
        } catch (Exception ignored) {
        }
        byPkg = m;
        stamp++;
        notifyChanged();
    }

    private static void notifyChanged() {
        UI.post(() -> {
            if (listener != null) listener.onNotificationsChanged();
            if (shade != null) shade.onNotificationsChanged();
            if (isola != null) isola.onNotificationsChanged();
        });
    }

    // ---------- musica ----------

    private final MediaSessionManager.OnActiveSessionsChangedListener sessions = DotNotifications::watch;

    /**
     * Tutti i lettori aperti, ognuno con il suo ascolto. Android avvisa quando la lista cambia, non quando un lettore
     * già in lista riparte: ascoltandone uno solo, la musica avviata dagli altri passava inosservata.
     */
    private static final Map<MediaSession.Token, Player> players = new HashMap<>();
    private static long plays;

    private static final class Player extends MediaController.Callback {
        final MediaController c;
        /** Quando è partito l'ultima volta (numero crescente), 0 = mai. */
        long last;
        boolean on;

        Player(MediaController c) {
            this.c = c;
        }

        void look() {
            boolean now = playing(c.getPlaybackState());
            if (now && !on) last = ++plays;
            on = now;
        }

        @Override
        public void onPlaybackStateChanged(PlaybackState state) {
            look();
            choose();
        }

        @Override
        public void onMetadataChanged(MediaMetadata metadata) {
            artOf = null;
            choose();
        }

        @Override
        public void onSessionDestroyed() {
            players.remove(c.getSessionToken());
            choose();
        }
    }

    /** Anche mentre carica o salta la musica sta suonando: tra un brano e l'altro l'isola non deve sparire. */
    static boolean playing(PlaybackState p) {
        if (p == null) return false;
        int s = p.getState();
        return s == PlaybackState.STATE_PLAYING || s == PlaybackState.STATE_BUFFERING || s == PlaybackState.STATE_FAST_FORWARDING || s == PlaybackState.STATE_REWINDING
                || s == PlaybackState.STATE_SKIPPING_TO_NEXT || s == PlaybackState.STATE_SKIPPING_TO_PREVIOUS || s == PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM;
    }

    private static void watch(List<MediaController> list) {
        Map<MediaSession.Token, MediaController> now = new java.util.LinkedHashMap<>();
        if (list != null) for (MediaController c : list) now.put(c.getSessionToken(), c);
        for (MediaSession.Token t : new ArrayList<>(players.keySet())) {
            if (now.containsKey(t)) continue;
            Player p = players.remove(t);
            try {
                p.c.unregisterCallback(p);
            } catch (Exception ignored) {
            }
        }
        for (Map.Entry<MediaSession.Token, MediaController> e : now.entrySet()) {
            if (players.containsKey(e.getKey())) continue;
            Player p = new Player(e.getValue());
            players.put(e.getKey(), p);
            try {
                p.c.registerCallback(p, UI);
            } catch (Exception ignored) {
            }
            p.look();
        }
        choose();
    }

    /** Il lettore da mostrare: tra quelli che suonano l'ultimo partito, altrimenti l'ultimo che ha suonato. */
    private static void choose() {
        Player best = null;
        for (Player p : players.values()) if (best == null || (p.on != best.on ? p.on : p.last > best.last)) best = p;
        controller = best == null ? null : best.c;
        readMedia();
    }

    /** Per la diagnosi: nome dell'app, stato e se dichiara un titolo. Mai il titolo. */
    static String sessions() {
        StringBuilder b = new StringBuilder();
        for (Player p : players.values()) {
            PlaybackState st = p.c.getPlaybackState();
            MediaMetadata md = p.c.getMetadata();
            b.append("- ").append(p.c.getPackageName()).append(" stato=").append(st == null ? "?" : st.getState())
                    .append(" titolo=").append(md == null ? "no" : title(md).isEmpty() ? "vuoto" : "sì").append(p.c == controller ? " (scelto)" : "").append('\n');
        }
        return b.length() == 0 ? "nessuno\n" : b.toString();
    }

    private static String title(MediaMetadata md) {
        String t = str(md.getString(MediaMetadata.METADATA_KEY_TITLE));
        if (t.isEmpty()) t = str(md.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE));
        return t;
    }

    private static String artist(MediaMetadata md) {
        for (String k : new String[]{MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_ALBUM_ARTIST, MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE,
                MediaMetadata.METADATA_KEY_AUTHOR, MediaMetadata.METADATA_KEY_ALBUM}) {
            String t = str(md.getString(k));
            if (!t.isEmpty()) return t;
        }
        return "";
    }

    private static Bitmap art(MediaMetadata md) {
        for (String k : new String[]{MediaMetadata.METADATA_KEY_ALBUM_ART, MediaMetadata.METADATA_KEY_ART, MediaMetadata.METADATA_KEY_DISPLAY_ICON}) {
            Bitmap b = md.getBitmap(k);
            if (b != null) return b;
        }
        return null;
    }

    /** Il lettore di cui mArt è la copertina; null se il brano è cambiato. */
    private static MediaController artOf;

    private static void readMedia() {
        MediaController c = controller;
        if (c == null) {
            mActive = false;
            mPlaying = false;
            mState = null;
            mLong = 0;
            mTitle = mArtist = mPkg = "";
            mArt = null;
            artOf = null;
        } else {
            MediaMetadata md = c.getMetadata();
            PlaybackState st = c.getPlaybackState();
            mActive = true;
            mPkg = c.getPackageName();
            mState = st;
            mLong = md == null ? 0 : Math.max(0, md.getLong(MediaMetadata.METADATA_KEY_DURATION));
            mPlaying = playing(st);
            mTitle = md == null ? "" : title(md);
            mArtist = md == null ? "" : artist(md);
            if (artOf != c || mArt == null) { // a ogni pausa o salto la copertina è la stessa: si rilegge solo se cambia il brano
                Bitmap art = md == null ? null : art(md);
                // copertina di ripiego del lettore (nota su fondo bianco): meglio la nostra, in tinta col widget
                mArt = art == null || placeholderArt(art) ? null : art;
                artOf = c;
            }
        }
        UI.post(() -> {
            if (listener != null) listener.onMediaChanged();
            if (shade != null) shade.onMediaChanged();
            if (isola != null) isola.onMediaChanged();
        });
    }

    /** "<unknown>" è il segnaposto di Android per i brani senza artista: non va mostrato. */
    private static String str(String s) {
        if (s == null) return "";
        String t = s.trim();
        return t.equalsIgnoreCase("<unknown>") || t.equalsIgnoreCase("unknown") ? "" : t;
    }

    /**
     * Copertina generica: quasi tutta di un solo colore e con pochissime tinte
     * (es. la nota rossa su fondo bianco che alcuni lettori usano quando il brano non ha copertina).
     * Si guarda l'immagine rimpicciolita: un fondo unico più una sola tinta per il simbolo.
     */
    static boolean placeholderArt(Bitmap art) {
        try {
            Bitmap s = Bitmap.createScaledBitmap(art, 24, 24, true);
            int[] px = new int[24 * 24];
            s.getPixels(px, 0, 24, 0, 0, 24, 24);
            java.util.HashMap<Integer, Integer> hist = new java.util.HashMap<>();
            for (int c : px) {
                int k = ((c >> 20) & 0xF) << 8 | ((c >> 12) & 0xF) << 4 | ((c >> 4) & 0xF); // 4 bit per canale
                Integer v = hist.get(k);
                hist.put(k, v == null ? 1 : v + 1);
            }
            int top = 0, second = 0;
            for (int v : hist.values()) {
                if (v > top) {
                    second = top;
                    top = v;
                } else if (v > second) second = v;
            }
            // un fondo che copre metà immagine e, con il simbolo, quasi tutto il resto
            return top >= px.length * 0.5f && top + second >= px.length * 0.75f;
        } catch (Exception e) {
            return false;
        }
    }

    /** 1 indietro, 2 play/pausa, 3 avanti. */
    static boolean control(int what) {
        MediaController c = controller;
        if (c == null) return false;
        try {
            MediaController.TransportControls t = c.getTransportControls();
            if (what == 1) t.skipToPrevious();
            else if (what == 3) t.skipToNext();
            else if (mPlaying) t.pause();
            else t.play();
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
