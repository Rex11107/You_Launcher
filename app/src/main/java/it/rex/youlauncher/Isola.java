package it.rex.youlauncher;

import android.accessibilityservice.AccessibilityService;
import android.annotation.SuppressLint;
import android.app.KeyguardManager;
import android.app.Notification;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.hardware.camera2.CameraManager;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbManager;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.service.notification.StatusBarNotification;
import android.view.DisplayCutout;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Isola attorno alla fotocamera: musica, chiamate, navigazione, timer, avanzamenti e avvisi, sopra a tutte le app.
 *
 * Due finestre del servizio di accessibilità. Quella che disegna è larga quanto lo schermo, non si sposta mai e lascia passare
 * i tocchi: così le animazioni non fanno muovere finestre, che è ciò che le rende scattose. Quella che riceve il dito è
 * invisibile e grande solo quanto l'isola, quindi il resto dello schermo resta libero. Se non c'è niente da mostrare non esistono.
 */
final class Isola {
    static final String PREF = "isolaOn", SKIP = "isolaSkip", OFF = "isolaOff", MUTE = "isolaMute";

    @SuppressLint("StaticFieldLeak") // vive e finisce con il servizio
    private static Isola now;

    private final AccessibilityService s;
    private final WindowManager wm;
    private final SharedPreferences prefs;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private IsolaView view;
    private View pad;
    /** Punto invisibile sulla fotocamera quando non c'è niente da mostrare: toccato apre il pannello rapido. */
    private View spot;
    private IBinder token;
    private boolean off, listening;
    private String front = "";

    /** Cose del telefono (carica, torcia, suoneria) e avvisi appena arrivati. */
    private final Map<String, IsolaItem> own = new HashMap<>();
    /** Notifiche già viste: chiave e istante. */
    private Map<String, Long> seen;
    /** Mandate via col dito: tornano solo quando cambiano. */
    private final Map<String, String> away = new HashMap<>();
    private String first = "";
    private long pausedAt, since;
    private Bitmap coverOf;
    private int coverColor;

    private Isola(AccessibilityService s) {
        this.s = s;
        wm = (WindowManager) s.getSystemService(Context.WINDOW_SERVICE);
        prefs = s.getSharedPreferences("dot", Context.MODE_PRIVATE);
    }

    // ---------- vita ----------

    static void attach(AccessibilityService s) {
        detach();
        now = new Isola(s);
        now.apply();
    }

    static void detach() {
        Isola i = now;
        now = null;
        if (i != null) i.listen(false);
    }

    static boolean on() {
        return now != null && now.listening;
    }

    /** Dopo aver cambiato un'impostazione. */
    static void sync() {
        if (now != null) now.apply();
    }

    private void apply() {
        remove();
        listen(prefs.getBoolean(PREF, false));
        if (listening) {
            IsolaItem c = own.get("charge");
            if (stay() && IsolaPhone.charging(s)) {
                if (c == null) own.put("charge", c = charging());
                c.stay = true;
            } else if (c != null && c.stay) own.remove("charge");
        }
        refresh(false);
    }

    /** La ricarica resta visibile finché il cavo è attaccato. */
    private boolean stay() {
        return prefs.getBoolean("isolaCharge", false);
    }

    private AudioManager audio() {
        return (AudioManager) s.getSystemService(Context.AUDIO_SERVICE);
    }

    private ConnectivityManager net() {
        return (ConnectivityManager) s.getSystemService(Context.CONNECTIVITY_SERVICE);
    }

    private void listen(boolean on) {
        if (!on) {
            ui.removeCallbacksAndMessages(null);
            remove();
        }
        if (on == listening) return;
        listening = on;
        CameraManager cm = (CameraManager) s.getSystemService(Context.CAMERA_SERVICE);
        if (on) {
            IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
            for (String x : new String[]{Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT, Intent.ACTION_CONFIGURATION_CHANGED, Intent.ACTION_POWER_CONNECTED,
                    Intent.ACTION_POWER_DISCONNECTED, Intent.ACTION_BATTERY_LOW, AudioManager.RINGER_MODE_CHANGED_ACTION, UsbManager.ACTION_USB_DEVICE_ATTACHED, UsbManager.ACTION_USB_DEVICE_DETACHED}) f.addAction(x);
            if (Build.VERSION.SDK_INT >= 33) s.registerReceiver(phone, f, Context.RECEIVER_EXPORTED); // solo avvisi di sistema
            else s.registerReceiver(phone, f);
            seen = null;
            since = SystemClock.uptimeMillis();
            DotNotifications.setIsola(new DotNotifications.Listener() {
                @Override
                public void onNotificationsChanged() {
                    fresh();
                    refresh(false);
                }

                @Override
                public void onMediaChanged() {
                    pausedAt = DotNotifications.mPlaying ? 0 : pausedAt == 0 ? SystemClock.uptimeMillis() : pausedAt;
                    refresh(false);
                }
            });
            if (DotNotifications.active()) fresh(); // quelle che ci sono già non sono novità, la prossima sì
            try {
                cm.registerTorchCallback(torch, ui);
            } catch (Exception ignored) {
            }
            audio().registerAudioDeviceCallback(devices, ui);
            try {
                net().registerNetworkCallback(new NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(), wifi, ui);
                net().registerNetworkCallback(new NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_VPN)
                        .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN).build(), vpn, ui);
            } catch (Exception ignored) {
            }
        } else {
            DotNotifications.setIsola(null);
            try {
                s.unregisterReceiver(phone);
            } catch (Exception ignored) {
            }
            try {
                cm.unregisterTorchCallback(torch);
            } catch (Exception ignored) {
            }
            audio().unregisterAudioDeviceCallback(devices);
            for (ConnectivityManager.NetworkCallback k : new ConnectivityManager.NetworkCallback[]{wifi, vpn}) {
                try {
                    net().unregisterNetworkCallback(k);
                } catch (Exception ignored) {
                }
            }
            own.clear();
        }
    }

    // ---------- cosa succede sul telefono ----------

    private final BroadcastReceiver phone = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            String x = i.getAction() == null ? "" : i.getAction();
            switch (x) {
                case Intent.ACTION_SCREEN_OFF:
                    off = true;
                    remove();
                    return;
                case Intent.ACTION_USER_PRESENT:
                    off = false;
                    break;
                case Intent.ACTION_SCREEN_ON:
                    off = locked();
                    break;
                case Intent.ACTION_CONFIGURATION_CHANGED:
                    remove(); // schermo girato, tema o carattere cambiati: si rifà
                    break;
                case Intent.ACTION_POWER_CONNECTED:
                    charge(true);
                    return;
                case Intent.ACTION_POWER_DISCONNECTED:
                    own.remove("charge");
                    break;
                case Intent.ACTION_BATTERY_LOW:
                    charge(false);
                    return;
                case AudioManager.RINGER_MODE_CHANGED_ACTION:
                    if (!isInitialStickyBroadcast()) ringer();
                    return;
                case UsbManager.ACTION_USB_DEVICE_ATTACHED:
                case UsbManager.ACTION_USB_DEVICE_DETACHED:
                    boolean in = x.equals(UsbManager.ACTION_USB_DEVICE_ATTACHED);
                    UsbDevice d = i.getParcelableExtra(UsbManager.EXTRA_DEVICE);
                    String name = d == null || d.getProductName() == null ? "" : d.getProductName().trim();
                    quick(IsolaItem.USB, in ? 0xe1e0 : 0xe4fa, name.isEmpty() ? "USB" : name, in ? T.t("Collegato") : T.t("Rimosso"));
                    return;
                default:
                    break;
            }
            refresh(false);
        }
    };

    /** Avviso su una riga: nome a sinistra della fotocamera, stato a destra. */
    private void quick(int kind, int icon, String title, String state) {
        IsolaItem i = new IsolaItem(kind, IsolaItem.IDS[kind]);
        i.icon = icon;
        i.title = title;
        i.state = state;
        event(i, 2800);
    }

    /** Appena accesa Android racconta ciò che c'è già: non è una novità. */
    private boolean early() {
        return SystemClock.uptimeMillis() - since < 3000;
    }

    private final AudioDeviceCallback devices = new AudioDeviceCallback() {
        @Override
        public void onAudioDevicesAdded(AudioDeviceInfo[] l) {
            if (!early()) say(l, true);
        }

        @Override
        public void onAudioDevicesRemoved(AudioDeviceInfo[] l) {
            say(l, false);
        }

        private void say(AudioDeviceInfo[] l, boolean in) {
            for (AudioDeviceInfo d : l) {
                int t = d.getType();
                boolean wire = t == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || t == AudioDeviceInfo.TYPE_WIRED_HEADSET || t == 22; // 22 = cuffie USB
                boolean air = t == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || t == 23 || t == 26 || t == 27; // apparecchi acustici, cuffie e casse Bluetooth LE
                if (!d.isSink() || !wire && !air) continue;
                String name = air && d.getProductName() != null ? d.getProductName().toString().trim() : "";
                quick(IsolaItem.AUDIO, t == 27 ? 0xe32d : 0xf01f, name.isEmpty() ? T.t("Cuffie") : name, in ? T.t("Collegate") : T.t("Scollegate"));
                return;
            }
        }
    };

    private final ConnectivityManager.NetworkCallback wifi = new Net(0xe63e, 0xe648, "Wi-Fi"), vpn = new Net(0xe0da, 0xe0da, "VPN");

    /** Una rete che va e viene: conta solo il cambiamento che dura, non i passaggi da un ripetitore all'altro. */
    private final class Net extends ConnectivityManager.NetworkCallback {
        private final int icon, gone;
        private final String name;
        private final Set<Network> up = new HashSet<>();
        private boolean said;
        private final Runnable tell = this::tell;

        Net(int icon, int gone, String name) {
            this.icon = icon;
            this.gone = gone;
            this.name = name;
        }

        @Override
        public void onAvailable(Network n) {
            up.add(n);
            later();
        }

        @Override
        public void onLost(Network n) {
            up.remove(n);
            later();
        }

        private void later() {
            ui.removeCallbacks(tell);
            if (early()) said = !up.isEmpty();
            else ui.postDelayed(tell, 1200);
        }

        private void tell() {
            boolean on = !up.isEmpty();
            if (on == said) return;
            said = on;
            if (!off) quick(IsolaItem.NET, on ? icon : gone, name, on ? T.t("Attiva") : T.t("Spenta"));
        }
    }

    private void charge(boolean in) {
        IsolaItem i = in ? charging() : new IsolaItem(IsolaItem.CHARGE, "low");
        if (!in) {
            i.icon = 0xefde;
            i.title = T.t("Batteria scarica");
            i.tint = Theme.RED;
            i.trail = i.state = IsolaPhone.level(s) + "%";
        }
        event(i, 3600);
    }

    private IsolaItem charging() {
        IsolaItem i = new IsolaItem(IsolaItem.CHARGE, "charge");
        i.icon = 0xea0b;
        i.title = T.t("In carica");
        i.trail = i.state = IsolaPhone.level(s) + "%";
        i.tint = 0xFF2E7D32;
        i.stay = stay();
        own.remove("low");
        return i;
    }

    private void ringer() {
        int m = ((AudioManager) s.getSystemService(Context.AUDIO_SERVICE)).getRingerMode();
        quick(IsolaItem.RINGER, m == AudioManager.RINGER_MODE_NORMAL ? 0xe7f5 : m == AudioManager.RINGER_MODE_VIBRATE ? 0xe62d : 0xe04f, T.t("Suoneria"),
                m == AudioManager.RINGER_MODE_NORMAL ? T.t("Attiva") : m == AudioManager.RINGER_MODE_VIBRATE ? T.t("Vibrazione") : T.t("Silenziosa"));
    }

    private final CameraManager.TorchCallback torch = new CameraManager.TorchCallback() {
        @Override
        public void onTorchModeChanged(String id, boolean on) {
            boolean had = own.containsKey("torch" + id);
            if (on == had) return;
            if (on) {
                IsolaItem i = new IsolaItem(IsolaItem.TORCH, "torch" + id);
                i.icon = 0xf00b;
                i.title = T.t("Torcia accesa");
                own.put(i.key, i);
            } else own.remove("torch" + id);
            refresh(false);
        }
    };

    static void torchOff(Context c) {
        try {
            CameraManager cm = (CameraManager) c.getSystemService(Context.CAMERA_SERVICE);
            if (now != null) for (String k : new ArrayList<>(now.own.keySet())) if (k.startsWith("torch")) cm.setTorchMode(k.substring(5), false);
        } catch (Exception ignored) {
        }
    }

    static boolean torchOn() {
        if (now != null) for (String k : now.own.keySet()) if (k.startsWith("torch")) return true;
        return false;
    }

    /** Screenshot e blocco: prima l'isola si chiude, così non finisce nell'immagine. */
    static void system(int action) {
        Isola i = now;
        if (i == null) return;
        i.own.remove("panel");
        i.remove();
        i.quiet = SystemClock.uptimeMillis() + 1500;
        i.ui.postDelayed(() -> i.s.performGlobalAction(action), 250);
        i.ui.postDelayed(() -> i.refresh(false), 1600);
    }

    private long quiet;

    /** Qualcosa di momentaneo: passa davanti e si allarga per ms, poi si ritira. */
    private void event(IsolaItem i, long ms) {
        if (!wanted(i.kind)) return;
        i.until = SystemClock.uptimeMillis() + ms + 900;
        own.put(i.key, i);
        away.remove(i.key);
        first = "";
        refresh(true);
        ui.removeCallbacks(rest);
        ui.postDelayed(rest, ms);
    }

    private final Runnable rest = () -> {
        if (view != null && view.stage() == IsolaView.PEEK) view.go(IsolaView.COMPACT);
    };

    /** Notifiche appena arrivate. isolaNotes: 0 quelle senza il banner di Android, 1 tutte, 2 nessuna. */
    private void fresh() {
        Map<String, Long> all = new HashMap<>();
        List<IsolaItem> news = new ArrayList<>();
        int mode = prefs.getInt("isolaNotes", 0);
        for (Object[] o : DotNotifications.alerts()) {
            StatusBarNotification n = (StatusBarNotification) o[0];
            all.put(n.getKey(), n.getPostTime());
            Long old = seen == null ? null : seen.get(n.getKey());
            if (seen == null || mode == 2 || old != null && (old == n.getPostTime() || (n.getNotification().flags & Notification.FLAG_ONLY_ALERT_ONCE) != 0)) continue;
            if (mode == 0 && (int) o[1] >= 4 || n.getPackageName().equals(front) || n.getPackageName().equals(s.getPackageName())) continue;
            if (prefs.getStringSet(MUTE, new HashSet<>()).contains(n.getPackageName())) continue;
            IsolaItem i = new IsolaItem(IsolaItem.NOTE, n.getKey());
            i.note = ShadeNote.of(s, n, false);
            i.color = n.getNotification().color;
            i.face = i.note.face();
            i.code = IsolaItem.code(i.note.title + " " + (i.note.big.isEmpty() ? i.note.text : i.note.big));
            i.pkg = n.getPackageName();
            i.title = i.note.title.isEmpty() ? i.note.app : i.note.title;
            i.text = i.note.text;
            i.icon = 0xe7f5;
            dress(i);
            news.add(i);
        }
        seen = all;
        for (String k : new ArrayList<>(own.keySet())) if (own.get(k).kind == IsolaItem.NOTE && !all.containsKey(k) && !"prova".equals(k)) own.remove(k);
        if (news.isEmpty()) return;
        IsolaItem i = news.get(0);
        int time = prefs.getInt("isolaTime", 1);
        event(i, time == 0 ? 3000 : time == 2 ? 7000 : 4500);
        i.until += i.code.isEmpty() ? 6000 : 20000; // dopo l'avviso resta un po' da piccola, per riaprirla
    }

    /** Icona vera e colore dell'app; molte notifiche dichiarano nero o grigio, che non dice niente. */
    private void dress(IsolaItem i) {
        if (i.pkg.isEmpty()) return;
        if (i.kind != IsolaItem.NAV && i.kind != IsolaItem.TIMER) i.app = IsolaPhone.icon(s, i.pkg);
        i.color = IsolaItem.vivid(new int[]{0xFF000000 | i.color});
        if (i.color == 0) i.color = IsolaPhone.color(s, i.pkg);
    }

    /** Un avviso finto, per provarla dalle impostazioni. */
    static void demo() {
        if (now == null) return;
        IsolaItem i = new IsolaItem(IsolaItem.NOTE, "prova");
        ShadeNote n = new ShadeNote();
        n.app = "You Launcher";
        n.title = i.title = T.t("Ecco la tua isola");
        n.text = n.big = i.text = T.t("Toccala per aprirla, tirala in su per chiuderla, di lato per mandarla via.");
        n.when = System.currentTimeMillis();
        i.note = n;
        i.icon = 0xe7f5;
        now.event(i, 4500);
        i.until += 6000;
    }

    /** App in primo piano. */
    static void front(String pkg) {
        Isola i = now;
        if (i == null || !i.listening || pkg.equals(i.front) || "com.android.systemui".equals(pkg) || "android".equals(pkg)) return;
        String ime = android.provider.Settings.Secure.getString(i.s.getContentResolver(), android.provider.Settings.Secure.DEFAULT_INPUT_METHOD);
        if (ime != null && ime.startsWith(pkg + "/")) return;
        boolean known = !i.front.isEmpty();
        i.front = pkg;
        if (known && i.view != null && i.view.stage() == IsolaView.OPEN && !i.view.typing()) i.view.go(IsolaView.COMPACT);
        i.refresh(false);
        i.ui.postDelayed(() -> i.refresh(false), 700); // la barra di stato sparisce poco dopo l'apertura dell'app
    }

    // ---------- cosa mostrare ----------

    private boolean wanted(int kind) {
        return !prefs.getStringSet(OFF, new HashSet<>()).contains(IsolaItem.IDS[kind]);
    }

    private boolean locked() {
        KeyguardManager km = (KeyguardManager) s.getSystemService(Context.KEYGUARD_SERVICE);
        return km != null && km.isKeyguardLocked();
    }

    private boolean barHidden() {
        if (Build.VERSION.SDK_INT < 30) return false;
        try {
            return !wm.getMaximumWindowMetrics().getWindowInsets().isVisible(WindowInsets.Type.statusBars());
        } catch (Exception e) {
            return false;
        }
    }

    private boolean allowed() {
        android.view.accessibility.AccessibilityManager am = (android.view.accessibility.AccessibilityManager) s.getSystemService(Context.ACCESSIBILITY_SERVICE);
        return listening && !off && SystemClock.uptimeMillis() >= quiet && !locked() && s.getResources().getConfiguration().orientation != android.content.res.Configuration.ORIENTATION_LANDSCAPE
                && !prefs.getStringSet(SKIP, new HashSet<>()).contains(front) && (am == null || !am.isTouchExplorationEnabled()) && !barHidden();
    }

    private List<IsolaItem> items(long t) {
        List<IsolaItem> all = new ArrayList<>(own.values());
        for (IsolaItem i : DotNotifications.live(s)) {
            if (prefs.getStringSet(MUTE, new HashSet<>()).contains(i.pkg)) continue;
            dress(i);
            all.add(i);
        }
        if (DotNotifications.mActive && !DotNotifications.mTitle.isEmpty() && (DotNotifications.mPlaying || pausedAt > 0 && t - pausedAt < 30000)) {
            IsolaItem m = new IsolaItem(IsolaItem.MEDIA, "media");
            m.pkg = DotNotifications.mPkg;
            m.title = DotNotifications.mTitle;
            m.text = DotNotifications.mArtist;
            m.cover = DotNotifications.mArt;
            m.icon = 0xe405;
            if (coverOf != m.cover) {
                coverOf = m.cover;
                coverColor = IsolaItem.vivid(m.cover);
            }
            m.color = coverColor != 0 ? coverColor : IsolaPhone.color(s, m.pkg);
            all.add(m);
        }
        List<IsolaItem> out = new ArrayList<>();
        for (IsolaItem i : IsolaItem.sort(all, t)) {
            if (!wanted(i.kind)) continue;
            if (!i.pkg.isEmpty() && i.pkg.equals(front) && i.until <= t) continue; // l'app è già davanti
            String gone = away.get(i.key);
            if (gone != null && gone.equals(sign(i))) continue;
            if (i.key.equals(first)) out.add(0, i); // scelta toccando la bolla: resta davanti finché non arriva altro
            else out.add(i);
        }
        return out;
    }

    private static String sign(IsolaItem i) {
        return i.kind == IsolaItem.MEDIA ? i.title : i.kind + "|" + (i.kind == IsolaItem.NOTE ? i.text : "");
    }

    private final Runnable again = () -> refresh(false);

    private void refresh(boolean news) {
        ui.removeCallbacks(again);
        long t = SystemClock.uptimeMillis();
        boolean open = view != null && view.stage() == IsolaView.OPEN && view.main() != null;
        IsolaItem c = own.get("charge");
        if (c != null) c.trail = c.state = IsolaPhone.level(s) + "%";
        if (open) { // ciò che si sta leggendo non scade
            IsolaItem m = own.get(view.main().key);
            if (m != null && m.until > 0) m.until = Math.max(m.until, t + 2500);
        }
        List<IsolaItem> l = listening ? items(t) : new ArrayList<>();
        boolean ok = allowed();
        if (l.isEmpty() || !ok) {
            if (view != null) {
                if (view.typing()) view.endTyping();
                if (l.isEmpty()) view.set(null, null, null, false);
                else remove(); // schermo intero, blocco, app esclusa: via subito
            }
            if (view == null) spot(ok);
            if (!l.isEmpty() && !off) ui.postDelayed(again, 2000);
            return;
        }
        spot(false);
        if (open) for (IsolaItem i : l) { // e nemmeno si sposta: ciò che è arrivato aspetta in una bolla
            if (!i.key.equals(view.main().key)) continue;
            if (l.indexOf(i) > 0) news = false;
            l.remove(i);
            l.add(0, i);
            break;
        }
        int bubbles = prefs.getInt("isolaBubbles", 2);
        IsolaItem a = l.get(0), b = bubbles > 0 && l.size() > 1 ? l.get(1) : null, d = bubbles > 1 && l.size() > 2 ? l.get(2) : null;
        if (view == null) add();
        if (view == null) return;
        view.set(a, b, d, news);
        if (news && view.stage() != IsolaView.OPEN) view.go(IsolaView.PEEK);
        long next = 3000; // intanto controlla che la barra di stato ci sia ancora
        for (IsolaItem i : l) if (i.until > t) next = Math.min(next, i.until - t + 20);
        if (a.when > 0) ui.post(second);
        ui.postDelayed(again, next);
        if (view.stage() == IsolaView.OPEN && !view.typing() && t - view.touched() > 9000) view.go(IsolaView.COMPACT);
    }

    /** Apre gli strumenti rapidi, da fermo. */
    static void tools() {
        Isola i = now;
        if (i == null || !i.allowed()) return;
        i.own.put("panel", new IsolaItem(IsolaItem.PANEL, "panel"));
        i.host.buzz(true);
        i.refresh(false);
    }

    private void spot(boolean on) {
        on = on && wanted(IsolaItem.PANEL);
        if (on == (spot != null)) return;
        if (!on) {
            try {
                wm.removeViewImmediate(spot);
            } catch (Exception ignored) {
            }
            spot = null;
            return;
        }
        float[] k = camera();
        int side = Math.round(k[2] * 2 + px(14));
        View v = new View(s);
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        float[] y0 = new float[1];
        boolean[] pulled = new boolean[1];
        v.setOnTouchListener((x, e) -> {
            int k0 = e.getActionMasked();
            if (k0 == MotionEvent.ACTION_DOWN) {
                y0[0] = e.getRawY();
                pulled[0] = false;
            } else if (k0 == MotionEvent.ACTION_MOVE && e.getRawY() - y0[0] > px(12)) pulled[0] = true;
            else if ((k0 == MotionEvent.ACTION_UP || k0 == MotionEvent.ACTION_CANCEL) && pulled[0]) { // tirava giù la tendina: il punto copre un pezzetto di barra, la apriamo noi
                ui.postDelayed(() -> s.performGlobalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS), 120);
            } else if (k0 == MotionEvent.ACTION_UP) {
                if (allowed()) tools();
                else spot(false);
            }
            return true;
        });
        WindowManager.LayoutParams p = params(side, side, "You: isola, punto");
        p.x = Math.round(k[0] - side / 2f);
        p.y = Math.max(0, Math.round(k[1] - side / 2f));
        try {
            wm.addView(v, p);
            spot = v;
            token = p.token; // Android a volte lo dimentica: la finestra grande riusa questo
        } catch (Exception e) {
            token = null;
        }
    }

    /** Un colpo al secondo, solo mentre c'è un tempo da mostrare. */
    private final Runnable second = new Runnable() {
        @Override
        public void run() {
            ui.removeCallbacks(this);
            if (view == null || view.main() == null) return;
            view.tick();
            if (view.main().when > 0) ui.postDelayed(this, 1000 - System.currentTimeMillis() % 1000 + 15);
        }
    };

    // ---------- finestre ----------

    private int px(float v) {
        return Math.round(v * s.getResources().getDisplayMetrics().density);
    }

    private WindowManager.LayoutParams params(int w, int h, String name) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(w, h, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
                        | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.LEFT;
        p.setTitle(name);
        if (Build.VERSION.SDK_INT >= 30) {
            p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            p.setFitInsetsTypes(0);
        } else if (Build.VERSION.SDK_INT >= 28) p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        if (token != null) p.token = token;
        return p;
    }

    /** Centro e raggio della fotocamera, in pixel: dal ritaglio dichiarato dal telefono, più le correzioni dell'utente. */
    private float[] camera() {
        float W = s.getResources().getDisplayMetrics().widthPixels, cx = W / 2f, cy = 0, r = px(10);
        int id = s.getResources().getIdentifier("status_bar_height", "dimen", "android");
        cy = (id > 0 ? s.getResources().getDimensionPixelSize(id) : px(28)) / 2f;
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                DisplayCutout d = wm.getMaximumWindowMetrics().getWindowInsets().getDisplayCutout();
                Rect b = d == null ? null : d.getBoundingRectTop();
                if (b != null && !b.isEmpty()) {
                    RectF f = new RectF(b);
                    if (Build.VERSION.SDK_INT >= 31 && d.getCutoutPath() != null) {
                        RectF q = new RectF();
                        d.getCutoutPath().computeBounds(q, true);
                        if (q.width() > 0 && q.bottom <= b.bottom + 2) f = q;
                    }
                    if (f.width() < px(60)) { // un foro; una tacca larga resta al centro della barra
                        r = Math.min(f.width(), f.top > 1 ? f.height() : f.width()) / 2f;
                        cx = f.centerX();
                        cy = f.bottom - r;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return new float[]{cx + px(prefs.getInt("isolaX", 0)), cy + px(prefs.getInt("isolaY", 0)), Math.max(px(6), r + px(prefs.getInt("isolaSize", 0)) / 2f)};
    }

    private void add() {
        Motion.setSpeed(prefs.getInt("animSpeed", 1));
        Motion.bounce = Math.max(0, Math.min(2, prefs.getInt("animBounce", 1)));
        float[] k = camera();
        IsolaView v = new IsolaView(s, Theme.build(s, prefs), prefs, IsolaView.Look.of(prefs), host, k[0], k[1], k[2]);
        WindowManager.LayoutParams p = params(WindowManager.LayoutParams.MATCH_PARENT, px(560), "You: isola");
        p.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        try {
            wm.addView(v, p);
            view = v;
            token = p.token;
        } catch (Exception e) {
            token = null;
            return;
        }
        pad = new View(s);
        pad.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        pad.setOnTouchListener((x, e) -> {
            if (view == null) return true;
            if (e.getActionMasked() == MotionEvent.ACTION_OUTSIDE) {
                if (view.stage() > IsolaView.COMPACT) view.go(IsolaView.COMPACT);
                return true;
            }
            return view.touch(e, e.getRawX(), e.getRawY());
        });
        WindowManager.LayoutParams q = params(1, 1, "You: isola, dito");
        q.flags |= WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH;
        try {
            wm.addView(pad, q);
        } catch (Exception e) {
            pad = null;
        }
    }

    private void remove() {
        spot(false);
        own.remove("panel");
        IsolaView v = view;
        view = null;
        if (v != null) {
            v.stop();
            try {
                wm.removeViewImmediate(v);
            } catch (Exception ignored) {
            }
        }
        if (pad != null) {
            try {
                wm.removeViewImmediate(pad);
            } catch (Exception ignored) {
            }
        }
        pad = null;
    }

    private void place(boolean typing) {
        if (view == null || pad == null) return;
        RectF r = view.touch();
        WindowManager.LayoutParams p = (WindowManager.LayoutParams) pad.getLayoutParams();
        int f = typing ? p.flags | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE : p.flags & ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        int x = Math.round(r.left), y = Math.max(0, Math.round(r.top)), w = Math.round(r.width()), h = Math.round(r.bottom) - y;
        if (p.x == x && p.y == y && p.width == w && p.height == h && p.flags == f) return;
        p.x = x;
        p.y = y;
        p.width = w;
        p.height = h;
        p.flags = f;
        try {
            wm.updateViewLayout(pad, p);
        } catch (Exception ignored) {
        }
    }

    private final IsolaView.Host host = new IsolaView.Host() {
        @Override
        public void bounds() {
            place(view != null && view.typing());
        }

        @Override
        public void gone() {
            ui.post(() -> {
                if (view != null && view.stage() == IsolaView.HIDDEN) {
                    remove();
                    refresh(false);
                }
            });
        }

        @Override
        public void typing(boolean on) {
            if (view == null) return;
            // per scrivere la finestra che disegna deve poter ricevere tastiera e tocchi; poi torna trasparente al dito
            WindowManager.LayoutParams p = (WindowManager.LayoutParams) view.getLayoutParams();
            int no = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
            p.flags = on ? p.flags & ~no : p.flags | no;
            try {
                wm.updateViewLayout(view, p);
            } catch (Exception ignored) {
            }
            place(on);
        }

        @Override
        public void dismiss(IsolaItem i) {
            if (i == null) return;
            if (i.kind == IsolaItem.PANEL) {
                own.remove(i.key);
                refresh(false);
                return;
            }
            away.put(i.key, sign(i));
            if (i.momentary()) own.remove(i.key);
            if (view != null && view.stage() == IsolaView.OPEN) view.go(IsolaView.COMPACT);
            refresh(false);
        }

        @Override
        public void swap(IsolaItem i) {
            long t = SystemClock.uptimeMillis();
            if (i.until > 0) i.until = Math.max(i.until, t + 8000);
            first = i.key;
            refresh(false);
        }

        @Override
        public void open(IsolaItem i) {
            view.go(IsolaView.COMPACT);
            if (i.note != null && ShadeNote.fire(s, i.note.open)) {
                if (i.kind == IsolaItem.NOTE) dismiss(i);
                return;
            }
            Intent n = i.pkg.isEmpty() ? null : s.getPackageManager().getLaunchIntentForPackage(i.pkg);
            if (n != null) ShadeTiles.start(s, n);
        }

        @Override
        public void buzz(boolean strong) {
            try {
                Vibrator v = (Vibrator) s.getSystemService(Context.VIBRATOR_SERVICE);
                if (Build.VERSION.SDK_INT >= 29) v.vibrate(VibrationEffect.createPredefined(strong ? VibrationEffect.EFFECT_CLICK : VibrationEffect.EFFECT_TICK));
            } catch (Exception ignored) {
            }
        }
    };

    static List<String> ids() {
        return Arrays.asList(IsolaItem.IDS);
    }
}
