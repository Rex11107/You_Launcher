package it.rex.youlauncher;

import android.app.Notification;
import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.session.MediaController;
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
    /** Copertina della schermata di blocco, mentre è visibile. */
    static Listener lock;
    /** Una chiamata o una sveglia chiede tutto lo schermo. */
    static volatile boolean urgent;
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
        try {
            msm = (MediaSessionManager) getSystemService(Context.MEDIA_SESSION_SERVICE);
            ComponentName me = new ComponentName(this, DotNotifications.class);
            msm.addOnActiveSessionsChangedListener(sessions, me, UI);
            pickSession(msm.getActiveSessions(me));
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onListenerDisconnected() {
        instance = null;
        byPkg = new HashMap<>();
        urgent = false;
        try {
            if (msm != null) msm.removeOnActiveSessionsChangedListener(sessions);
        } catch (Exception ignored) {
        }
        setController(null);
        notifyChanged();
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        rebuild();
    }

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
                if (Notification.CATEGORY_CALL.equals(cat)) k = "call";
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
                when = chrono ? no.when : 0;
                down = chrono && android.os.Build.VERSION.SDK_INT >= 24 && ex.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN);
            }
        }
        ongoingKind = kind;
        ongoingText = text;
        ongoingWhen = when;
        ongoingCountDown = down;
    }

    private void rebuild() {
        Map<String, List<StatusBarNotification>> m = new HashMap<>();
        boolean call = false;
        try {
            StatusBarNotification[] all = getActiveNotifications();
            readOngoing(all);
            if (all != null) {
                for (StatusBarNotification n : all) {
                    Notification no = n.getNotification();
                    call |= no.fullScreenIntent != null && (Notification.CATEGORY_CALL.equals(no.category) || Notification.CATEGORY_ALARM.equals(no.category));
                    if (n.isOngoing() || (no.flags & Notification.FLAG_GROUP_SUMMARY) != 0) continue;
                    List<StatusBarNotification> l = m.get(n.getPackageName());
                    if (l == null) m.put(n.getPackageName(), l = new ArrayList<>());
                    l.add(n);
                }
            }
        } catch (Exception ignored) {
        }
        byPkg = m;
        urgent = call;
        notifyChanged();
    }

    private static void notifyChanged() {
        UI.post(() -> {
            if (listener != null) listener.onNotificationsChanged();
            if (lock != null) lock.onNotificationsChanged();
        });
    }

    // ---------- musica ----------

    private final MediaSessionManager.OnActiveSessionsChangedListener sessions = this::pickSession;

    /** Sceglie la sessione da mostrare: quella in riproduzione, altrimenti la più recente. */
    private void pickSession(List<MediaController> list) {
        MediaController best = null;
        if (list != null) {
            for (MediaController c : list) {
                PlaybackState st = c.getPlaybackState();
                if (st != null && st.getState() == PlaybackState.STATE_PLAYING) {
                    best = c;
                    break;
                }
            }
            if (best == null && !list.isEmpty()) best = list.get(0);
        }
        setController(best);
    }

    private static final MediaController.Callback CB = new MediaController.Callback() {
        @Override
        public void onPlaybackStateChanged(PlaybackState state) {
            readMedia();
        }

        @Override
        public void onMetadataChanged(MediaMetadata metadata) {
            readMedia();
        }

        @Override
        public void onSessionDestroyed() {
            setController(null);
        }
    };

    private static void setController(MediaController c) {
        if (controller != null) {
            try {
                controller.unregisterCallback(CB);
            } catch (Exception ignored) {
            }
        }
        controller = c;
        if (c != null) {
            try {
                c.registerCallback(CB, UI);
            } catch (Exception ignored) {
            }
        }
        readMedia();
    }

    private static void readMedia() {
        MediaController c = controller;
        if (c == null) {
            mActive = false;
            mPlaying = false;
            mTitle = mArtist = mPkg = "";
            mArt = null;
        } else {
            MediaMetadata md = c.getMetadata();
            PlaybackState st = c.getPlaybackState();
            mActive = true;
            mPkg = c.getPackageName();
            mPlaying = st != null && st.getState() == PlaybackState.STATE_PLAYING;
            mTitle = md == null ? "" : str(md.getString(MediaMetadata.METADATA_KEY_TITLE));
            mArtist = md == null ? "" : str(md.getString(MediaMetadata.METADATA_KEY_ARTIST));
            if (mArtist.isEmpty() && md != null) mArtist = str(md.getString(MediaMetadata.METADATA_KEY_ALBUM));
            Bitmap art = md == null ? null : md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
            if (art == null && md != null) art = md.getBitmap(MediaMetadata.METADATA_KEY_ART);
            // copertina di ripiego del lettore (nota su fondo bianco): meglio la nostra, in tinta col widget
            mArt = art == null || placeholderArt(art) ? null : art;
        }
        UI.post(() -> {
            if (listener != null) listener.onMediaChanged();
            if (lock != null) lock.onMediaChanged();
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
