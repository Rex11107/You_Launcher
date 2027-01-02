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
    private boolean playing;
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
        NextEvent.refreshIfNeeded(s, false, null);
    }

    static void detach() {
        Isola i = now;
        now = null;
        if (i != null) i.listen(false);
        HomeActivity.statusBar(); // senza isola torna quella di Android
    }

    static boolean on() {
        return now != null && now.listening;
    }

    /** Dopo aver cambiato un'impostazione. */
    static void sync() {
        if (now != null) now.apply();
    }

    private static String worn = "";

    /** La home si è rifatta: se colori o caratteri sono altri, si rifà anche l'isola. */
    static void themed(String sig) {
        if (sig.equals(worn)) return;
        worn = sig;
        sync();
    }

    private void apply() {
        homes.clear(); // il launcher predefinito può essere cambiato
        remove();
        pages();
        likeWidgets();
        listen(prefs.getBoolean(PREF, false));
        HomeActivity.statusBar();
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

    /** TalkBack acceso o spento: l'isola lascia il posto alla barra di Android, o se lo riprende, senza aspettare di tornare sulla home. */
    private final android.view.accessibility.AccessibilityManager.TouchExplorationStateChangeListener talk = on -> {
        refresh(false);
        HomeActivity.statusBar();
    };

    private void listen(boolean on) {
        if (!on) {
            ui.removeCallbacksAndMessages(null);
            remove();
            HeadsUp.sync(s, prefs, false);
        }
        if (on == listening) return;
        listening = on;
        android.view.accessibility.AccessibilityManager am = (android.view.accessibility.AccessibilityManager) s.getSystemService(Context.ACCESSIBILITY_SERVICE);
        if (am != null && on) am.addTouchExplorationStateChangeListener(talk);
        else if (am != null) am.removeTouchExplorationStateChangeListener(talk);
        CameraManager cm = (CameraManager) s.getSystemService(Context.CAMERA_SERVICE);
        if (on) {
            IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
            for (String x : new String[]{Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT, Intent.ACTION_CONFIGURATION_CHANGED, Intent.ACTION_POWER_CONNECTED,
                    Intent.ACTION_POWER_DISCONNECTED, Intent.ACTION_BATTERY_LOW, AudioManager.RINGER_MODE_CHANGED_ACTION, UsbManager.ACTION_USB_DEVICE_ATTACHED, UsbManager.ACTION_USB_DEVICE_DETACHED}) f.addAction(x);
            if (Build.VERSION.SDK_INT >= 33) s.registerReceiver(phone, f, Context.RECEIVER_EXPORTED); // solo avvisi di sistema
            else s.registerReceiver(phone, f);
            seen = null;
            musicOn = false;
            musicFrom = 0;
            wifi.up.clear();
            vpn.up.clear();
            since = SystemClock.uptimeMillis();
            DotNotifications.setIsola(new DotNotifications.Listener() {
                @Override
                public void onNotificationsChanged() {
                    fresh();
                    refresh(false);
                }

                @Override
                public void onMediaChanged() {
                    if (DotNotifications.mPlaying != playing) {
                        playing = DotNotifications.mPlaying;
                        if (playing) away.remove("media"); // mandata via prima, ma ora è ripartita
                        log("musica " + (playing ? "parte" : "ferma") + " " + DotNotifications.mPkg);
                    }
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
                    tries = 0;
                    break;
                case Intent.ACTION_SCREEN_ON:
                    off = locked();
                    tries = 0;
                    break;
                case Intent.ACTION_CONFIGURATION_CHANGED:
                    remove(); // schermo girato, tema o carattere cambiati: si rifà
                    break;
                case Intent.ACTION_POWER_CONNECTED:
                    ui.removeCallbacks(unplug);
                    int level = IsolaPhone.level(s);
                    boolean same = IsolaItem.samePlug(unplugged == 0 ? -1 : SystemClock.uptimeMillis() - unplugged, level);
                    log("corrente attaccata " + level + "%" + (same ? " (ripresa, niente avviso)" : ""));
                    if (!same) {
                        charge(true);
                        return;
                    }
                    if (stay()) own.put("charge", charging());
                    break;
                case Intent.ACTION_POWER_DISCONNECTED:
                    log("corrente staccata");
                    unplugged = SystemClock.uptimeMillis();
                    ui.removeCallbacks(unplug);
                    ui.postDelayed(unplug, 2500);
                    return;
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

    private long unplugged;
    private final Runnable unplug = () -> {
        own.remove("charge");
        refresh(false);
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

    private final Net wifi = new Net(0xe63e, 0xe648, "Wi-Fi"), vpn = new Net(0xe0da, 0xe0da, "VPN");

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
            if (!off) refresh(false);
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

        @Override
        public void onTorchModeUnavailable(String id) { // un'app ha preso la fotocamera: la torcia si è spenta e nessun altro avviso lo dice
            if (own.remove("torch" + id) != null) refresh(false);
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

    /** Un'azione scelta per un gesto o per un tasto degli strumenti. i = ciò che l'isola mostra, null se è vuota. */
    static void act(String id, IsolaItem i) {
        Isola n = now;
        if (n == null || id == null || id.equals("none")) return;
        n.host.buzz(true);
        if (id.startsWith("app:")) {
            n.own.remove("panel");
            n.refresh(false);
            Intent x = n.s.getPackageManager().getLaunchIntentForPackage(id.substring(4));
            if (x != null) ShadeTiles.start(n.s, x);
            return;
        }
        switch (id) {
            case "app": if (i != null) n.host.open(i); return;
            case "away": if (i != null) n.host.dismiss(i); return;
            case "play": DotNotifications.control(2); return;
            case "next": DotNotifications.control(3); return;
            case "prev": DotNotifications.control(1); return;
            case "tools": case "today": case "inbox": case "weather": panel(id); return;
            case "clear": DotNotifications.clear(); return;
            case "torch": IsolaPhone.torchTo(n.s, !torchOn()); return;
            case "ring": IsolaPhone.ringer(n.s); return;
            case "clock":
                n.own.remove("panel");
                n.refresh(false);
                String c = IsolaPhone.clock(n.s);
                Intent x = c.isEmpty() ? null : n.s.getPackageManager().getLaunchIntentForPackage(c);
                if (x != null) ShadeTiles.start(n.s, x);
                else IsolaPhone.timers(n.s);
                return;
            case "shot": system(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT); return;
            case "lock": system(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN); return;
            case "shade": system(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS); return;
            case "quick": system(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS); return;
            case "recents": system(AccessibilityService.GLOBAL_ACTION_RECENTS); return;
            case "power": system(AccessibilityService.GLOBAL_ACTION_POWER_DIALOG); return;
            default:
        }
    }

    /** Gesto scelto per la fotocamera vuota. */
    private String empty(String key) {
        return prefs.getString(key, key.equals("isoETap") ? "tools" : "none");
    }

    /** Qualcosa di momentaneo: passa davanti e si allarga per ms, poi si ritira. */
    private void event(IsolaItem i, long ms) {
        if (!wanted(i.kind)) return;
        i.until = SystemClock.uptimeMillis() + ms + 900;
        if (i.born == 0) i.born = System.currentTimeMillis();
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
        if (!DotNotifications.active()) { // accesso interrotto: al ritorno le notifiche che ci sono già non sono novità
            own.values().removeIf(i -> i.kind == IsolaItem.NOTE);
            seen = null;
            return;
        }
        Map<String, Long> all = new HashMap<>();
        List<IsolaItem> news = new ArrayList<>();
        int mode = prefs.getInt("isolaNotes", 0);
        boolean alone = HeadsUp.off(s); // Android non mostra più il suo riquadro: qui si vedono tutte, anche dell'app davanti
        for (Object[] o : DotNotifications.alerts()) {
            StatusBarNotification n = (StatusBarNotification) o[0];
            all.put(n.getKey(), n.getPostTime());
            Long old = seen == null ? null : seen.get(n.getKey());
            if (seen == null || mode == 2 || old != null && (old == n.getPostTime() || (n.getNotification().flags & Notification.FLAG_ONLY_ALERT_ONCE) != 0)) continue;
            if (System.currentTimeMillis() - n.getPostTime() > 60000) continue; // rimaste in attesa (Non disturbare): non sono appena arrivate
            boolean banner = (int) o[1] >= 4;
            if (mode == 0 && banner && !alone || !Reminders.QUIET.equals(n.getNotification().getChannelId()) && (n.getPackageName().equals(inFront()) && !(banner && alone) || n.getPackageName().equals(s.getPackageName()))) continue;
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
            i.born = n.getPostTime();
            dress(i);
            news.add(i);
        }
        seen = all;
        for (String k : new ArrayList<>(own.keySet())) if (own.get(k).kind == IsolaItem.NOTE && !all.containsKey(k) && !"prova".equals(k)) own.remove(k);
        if (news.isEmpty()) return;
        news.sort((a, b) -> Long.compare(b.born, a.born)); // si annuncia l'ultima; le altre arrivate insieme aspettano in una bolla
        for (IsolaItem o : news) {
            if (!wanted(o.kind)) continue;
            o.until = SystemClock.uptimeMillis() + seconds(prefs) * 1000L + 6900;
            own.put(o.key, o);
            away.remove(o.key);
        }
        IsolaItem i = news.get(0);
        event(i, seconds(prefs) * 1000L);
        i.until += i.code.isEmpty() ? 6000 : 20000; // dopo l'avviso resta un po' da piccola, per riaprirla
    }

    /** Durata degli avvisi; parte dalla scelta a tre della 1.0.58. */
    static int seconds(SharedPreferences p) {
        int old = p.getInt("isolaTime", 1);
        return Math.max(2, Math.min(15, p.getInt("isolaSec", old == 0 ? 3 : old == 2 ? 7 : 5)));
    }

    /** Icona vera e colore dell'app; molte notifiche dichiarano nero o grigio, che non dice niente. */
    private void dress(IsolaItem i) {
        if (i.pkg.isEmpty()) return;
        if (i.pkg.equals(s.getPackageName())) { // un nostro promemoria
            i.icon = 0xe9de;
            return;
        }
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
        if (i.recents(pkg)) return;
        boolean known = !i.front.isEmpty();
        i.front = pkg;
        i.log("davanti " + pkg);
        if (known && i.view != null && i.view.stage() == IsolaView.OPEN && !(i.view.typing() && pkg.equals(i.s.getPackageName()))) { // scrivendo, la finestra attiva è la nostra
            i.keep(i.view);
            i.view.go(IsolaView.COMPACT);
        }
        i.look();
    }

    /** Tasto o gesto Home: ciò che è aperto si richiude, come fa tutto il resto. */
    static void close() {
        if (now != null && now.view != null) now.view.close();
    }

    /** La nostra home compare o se ne va: lo dice lei, senza aspettare gli avvisi di Android che a volte si perdono. */
    static void home() {
        if (now == null || !now.listening) return;
        if (!HomeActivity.shown) now.leftHome = SystemClock.uptimeMillis();
        now.look();
    }

    private void look() {
        tries = 0;
        if (off && !locked() && awake()) off = false; // sbloccato senza che Android lo dicesse
        refresh(false);
        ui.removeCallbacks(late);
        ui.postDelayed(late, 1650); // la barra di stato sparisce poco dopo l'apertura dell'app
    }

    private long leftHome;
    private final Runnable late = () -> refresh(false);

    private final Map<String, Boolean> homes = new HashMap<>();

    /**
     * Il launcher di serie continua a gestire le app recenti anche quando la home è un'altra, e manda avvisi senza essere
     * davvero davanti: contarlo faceva credere di essere usciti dall'app aperta.
     */
    private boolean recents(String pkg) {
        if (pkg.equals(s.getPackageName())) return false;
        Boolean b = homes.get(pkg);
        if (b == null) {
            Intent h = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            b = false;
            try {
                if (!s.getPackageManager().queryIntentActivities(new Intent(h).setPackage(pkg), 0).isEmpty()) {
                    android.content.pm.ResolveInfo d = s.getPackageManager().resolveActivity(h, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
                    b = d != null && s.getPackageName().equals(d.activityInfo.packageName);
                    if (!b && Build.VERSION.SDK_INT >= 29) b = s.getSystemService(android.app.role.RoleManager.class).isRoleHeld(android.app.role.RoleManager.ROLE_HOME);
                }
            } catch (RuntimeException ignored) {
            }
            homes.put(pkg, b);
        }
        return b;
    }

    private String inFront() {
        return HomeActivity.shown ? s.getPackageName() : front;
    }

    // ---------- al posto della barra di stato ----------

    /** Fin dove scende la barra sulla home (in pixel), 0 se non c'è: chi apre una pagina a schermo intero comincia sotto. */
    static int barBottom() {
        Isola i = now;
        if (i == null || !bar()) return 0;
        if (i.view != null && i.view.stage() == IsolaView.COMPACT) i.deep = Math.round(i.view.touch().bottom);
        return i.deep; // nascosta per un attimo o aperta: vale l'ultima misura da ferma
    }

    private int deep;

    /** Come sotto, per gli avvisi di un'altra app: non se l'isola la ignora. */
    static boolean tells(String pkg) {
        return tells() && !now.prefs.getStringSet(MUTE, java.util.Collections.emptySet()).contains(pkg);
    }

    /** L'isola è accesa e mostra le notifiche: un nostro avviso compare lì, senza anche il riquadro di Android. */
    static boolean tells() {
        Isola i = now;
        return i != null && i.listening && i.prefs.getInt("isolaNotes", 0) != 2 && i.wanted(IsolaItem.NOTE);
    }

    /** Sulla home l'isola fa da barra di stato; se per qualche motivo non può comparire, quella di Android deve restare. */
    static boolean bar() {
        Isola i = now;
        if (i == null || !i.listening || !i.prefs.getBoolean(IsolaBar.PREF, false) || i.prefs.getStringSet(SKIP, new HashSet<>()).contains(i.s.getPackageName())) return false;
        android.view.accessibility.AccessibilityManager am = (android.view.accessibility.AccessibilityManager) i.s.getSystemService(Context.ACCESSIBILITY_SERVICE);
        return am == null || !am.isTouchExplorationEnabled();
    }

    /** Chi aveva già scelto le pagine del pannello non vedrebbe mai quelle arrivate dopo: si aggiungono una volta sola. */
    private void pages() {
        String had = prefs.getString("isolaPages", null);
        if (had == null || prefs.getBoolean("isolaPagesNew", false)) return;
        prefs.edit().putString("isolaPages", IsolaActs.merge(had)).putBoolean("isolaPagesNew", true).apply();
    }

    /** La barra prende l'aspetto dei widget: una volta sola, poi vale ciò che si sceglie. */
    private void likeWidgets() {
        if (prefs.getBoolean("isolaBarLike", false)) return;
        android.content.SharedPreferences.Editor e = prefs.edit().putBoolean("isolaBarLike", true);
        for (String k : IsolaBar.KEYS) e.remove(k);
        e.apply();
    }

    private long shadeAt;

    /** Una finestra di Android (tendina, menu di spegnimento) è comparsa. */
    static void systemUi() {
        Isola i = now;
        if (i == null || !i.listening) return;
        i.shadeAt = SystemClock.uptimeMillis();
        if (HomeActivity.shown) i.look();
    }

    /** Con la tendina aperta l'isola larga coprirebbe la sua prima riga: la home è ancora lì, ma non ha più il fuoco. */
    private boolean asBar() {
        return HomeActivity.shown && bar() && (view != null && view.typing() || HomeActivity.focused || shadeAt < HomeActivity.unfocusedAt - 1200);
    }

    private final IsolaItem home = new IsolaItem(IsolaItem.HOME, "home");

    private boolean awake() {
        android.os.PowerManager p = (android.os.PowerManager) s.getSystemService(Context.POWER_SERVICE);
        return p != null && p.isInteractive();
    }

    // ---------- timer avviato dall'isola ----------

    private static final String MINE = "timer mio";
    private long asked;
    private boolean heard;

    /**
     * Il timer lo tiene l'app Orologio, ma l'isola lo mostra subito da sola. Appena l'Orologio mette la sua notifica vale quella;
     * se non dà segni di vita non si finge che sia partito: si apre la sua pagina.
     */
    static boolean timer(int minutes) {
        Isola i = now;
        if (i == null || !IsolaPhone.timer(i.s, minutes)) return false;
        IsolaItem t = new IsolaItem(IsolaItem.TIMER, MINE);
        t.icon = 0xe425;
        t.title = "Timer";
        t.pkg = IsolaPhone.clock(i.s);
        t.when = System.currentTimeMillis() + minutes * 60000L;
        t.down = true;
        i.asked = System.currentTimeMillis();
        i.heard = false;
        i.own.remove("panel");
        i.log("timer chiesto a " + t.pkg);
        i.ui.removeCallbacks(i.doubt);
        if (DotNotifications.active()) i.ui.postDelayed(i.doubt, 8000);
        i.event(t, 2600);
        return true;
    }

    private final Runnable doubt = this::doubt;

    private void doubt() {
        IsolaItem m = own.get(MINE);
        if (m == null || heard || DotNotifications.clockSince(m.pkg, asked - 1000)) return;
        log("timer non confermato dall'Orologio");
        own.remove(MINE);
        refresh(false);
        android.widget.Toast.makeText(s, T.t("L'Orologio non ha confermato il timer: controlla qui"), android.widget.Toast.LENGTH_LONG).show();
        IsolaPhone.timers(s);
    }

    /** Toglie il nostro quando c'è quello dell'Orologio, quando finisce o quando lo si annulla lì. */
    private void mine(List<IsolaItem> all) {
        IsolaItem m = own.get(MINE);
        if (m == null) return;
        boolean real = false, sign = DotNotifications.clockSince(m.pkg, asked - 1000);
        for (IsolaItem i : all) if (i.kind == IsolaItem.TIMER && i != m && (i.pkg.equals(m.pkg) || IsolaItem.clockApp(i.pkg))) real = true;
        if (sign) heard = true;
        if (real || heard && !sign || System.currentTimeMillis() > m.when) {
            own.remove(MINE);
            all.remove(m);
        }
    }

    // ---------- diagnosi ----------

    private static final java.util.ArrayDeque<String> LOG = new java.util.ArrayDeque<>();

    /** Gli ultimi fatti, solo in memoria: nomi di app e motivi, mai testi di notifiche o titoli. */
    private void log(String x) {
        if (LOG.size() >= 60) LOG.removeFirst();
        LOG.add(new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.ROOT).format(new java.util.Date()) + " " + x);
    }

    static String report() {
        Isola i = now;
        StringBuilder b = new StringBuilder("Android ").append(Build.VERSION.RELEASE).append(", ").append(Build.MODEL).append('\n');
        b.append("servizio ").append(i != null).append(", accesa ").append(on()).append(", notifiche ").append(DotNotifications.active()).append('\n');
        if (i != null) {
            b.append("codici di verifica: ").append(Build.VERSION.SDK_INT < 35 ? "visibili" : i.s.checkSelfPermission("android.permission.RECEIVE_SENSITIVE_NOTIFICATIONS") == android.content.pm.PackageManager.PERMISSION_GRANTED
                    ? "permesso dato" : "Android può nasconderli").append('\n');
            float[] k = i.camera();
            b.append("davanti ").append(i.inFront()).append(", ferma per: ").append(i.stopped() == null ? "niente" : i.stopped()).append('\n');
            b.append("fotocamera ").append(Math.round(k[0])).append(' ').append(Math.round(k[1])).append(" r").append(Math.round(k[2]))
                    .append(", isola ").append(i.view == null ? "no" : String.valueOf(i.view.stage())).append(", punto da toccare ").append(i.spot != null).append('\n');
        }
        b.append("lettori:\n").append(DotNotifications.sessions()).append('\n');
        for (String x : LOG) b.append(x).append('\n');
        return b.toString();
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
        return stopped() == null;
    }

    /** Perché adesso non può comparire, o null. */
    private String stopped() {
        if (!listening) return "spenta";
        if (off) return "schermo spento";
        if (SystemClock.uptimeMillis() < quiet) return "attesa";
        if (locked()) return "blocco schermo";
        if (s.getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE) return "orizzontale";
        if (prefs.getStringSet(SKIP, new HashSet<>()).contains(inFront())) return "app esclusa";
        android.view.accessibility.AccessibilityManager am = (android.view.accessibility.AccessibilityManager) s.getSystemService(Context.ACCESSIBILITY_SERVICE);
        if (am != null && am.isTouchExplorationEnabled()) return "TalkBack";
        // sulla nostra home la barra può essere nascosta per scelta: non è un'app a schermo intero
        // e uscendone la barra impiega un attimo a tornare: senza aspettare, l'isola spariva e ricompariva a ogni app aperta
        return !HomeActivity.shown && SystemClock.uptimeMillis() - leftHome > 1500 && barHidden() ? "schermo intero" : null;
    }

    private List<IsolaItem> items(long t) {
        own.values().removeIf(i -> i.momentary() && i.until <= t); // finite: tenerle terrebbe in memoria anche foto e icone
        List<IsolaItem> all = new ArrayList<>(own.values());
        for (IsolaItem i : DotNotifications.live(s)) {
            if (prefs.getStringSet(MUTE, new HashSet<>()).contains(i.pkg)) continue;
            dress(i);
            all.add(i);
        }
        mine(all);
        // Assistente e simili aprono un lettore senza titolo per i loro suoni: non è musica
        boolean named = !DotNotifications.mTitle.isEmpty() || !"com.google.android.googlequicksearchbox".equals(DotNotifications.mPkg);
        if (DotNotifications.mActive && named && music(t)) {
            IsolaItem m = new IsolaItem(IsolaItem.MEDIA, "media");
            m.pkg = DotNotifications.mPkg;
            m.title = DotNotifications.mTitle.isEmpty() ? ShadeNote.label(s, m.pkg) : DotNotifications.mTitle;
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
        // ciò che è finito si dimentica: la prossima chiamata o il prossimo timer hanno la stessa chiave, ma sono altri
        Set<String> keys = new HashSet<>();
        for (IsolaItem i : all) keys.add(i.key);
        away.keySet().retainAll(keys);
        if (!keys.contains(first)) first = "";
        String app = inFront();
        boolean inside = prefs.getBoolean("isolaSelf", true);
        List<IsolaItem> out = new ArrayList<>();
        for (IsolaItem i : IsolaItem.sort(all, t)) {
            if (!wanted(i.kind)) continue;
            if (!i.pkg.isEmpty() && i.pkg.equals(app) && i.until <= t && !(inside && i.kind == IsolaItem.MEDIA)) continue; // l'app è già davanti
            String gone = away.get(i.key);
            if (gone != null && gone.equals(sign(i))) continue;
            if (i.key.equals(first)) out.add(0, i); // scelta toccando la bolla: resta davanti finché non arriva altro
            else out.add(i);
        }
        return out;
    }

    private long musicFrom;
    private boolean musicOn;

    /**
     * Le anteprime mute (YouTube, social) e i suoni brevissimi si dichiarano "in riproduzione" come la musica: si aspetta un attimo
     * e si controlla che qualcosa si senta. Dopo sei secondi vale comunque, perché chi trasmette a una cassa o a una TV qui tace.
     */
    private boolean music(long t) {
        if (DotNotifications.mPlaying) {
            if (musicFrom == 0) musicFrom = t;
            if (!musicOn) musicOn = t - musicFrom > 6000 || t - musicFrom > 900 && audio().isMusicActive();
            if (!musicOn) {
                ui.removeCallbacks(soon);
                ui.postDelayed(soon, 950);
            }
            return musicOn;
        }
        musicFrom = 0;
        long rest = Math.max(0, Math.min(120, prefs.getInt("isolaPause", 5))) * 1000L;
        if (musicOn && (pausedAt == 0 || t - pausedAt >= rest)) musicOn = false;
        return musicOn;
    }

    private final Runnable soon = () -> refresh(false);

    private static String sign(IsolaItem i) {
        return i.kind == IsolaItem.MEDIA ? i.title : i.kind + "|" + (i.kind == IsolaItem.NOTE ? i.text : "");
    }

    private final Runnable again = () -> refresh(false);

    /** Un errore qui chiuderebbe anche la home: meglio perdere un aggiornamento e scriverlo nella diagnosi. */
    private void refresh(boolean news) {
        try {
            update(news);
        } catch (RuntimeException e) {
            log("errore " + e + (e.getStackTrace().length > 0 ? " " + e.getStackTrace()[0] : ""));
            remove();
            if (listening && !off) ui.postDelayed(again, 5000);
        }
    }

    /** Errore mentre disegnava: si toglie e si riprova tra poco. */
    static void broken(RuntimeException e) {
        android.util.Log.w("Isola", e);
        Isola i = now;
        if (i == null || i.view == null) return;
        i.log("errore nel disegno " + e + (e.getStackTrace().length > 0 ? " " + e.getStackTrace()[0] : ""));
        i.ui.post(() -> {
            i.remove();
            if (i.listening && !i.off) i.ui.postDelayed(i.again, 5000);
        });
    }

    /** Si smette di scrivere per forza: il testo resta da parte, e l'avviso ancora un minuto per poterlo riaprire. */
    private void keep(IsolaView v) {
        if (!v.typing()) return;
        IsolaItem m = v.main() == null ? null : own.get(v.main().key);
        if (v.endTyping() && m != null && m.until > 0) m.until = Math.max(m.until, SystemClock.uptimeMillis() + 60000);
    }

    /** La chiamata già portata davanti: succede una volta sola, poi decide chi guarda. */
    private String rung = "";

    private int tries;
    private long emptyAt;
    private String told = "";

    private void update(boolean news) {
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
        IsolaItem call = null;
        for (IsolaItem i : l) if (i.ringing) call = i;
        if (call == null) rung = "";
        else if (!call.key.equals(rung)) {
            rung = call.key;
            first = "";
            l.remove(call);
            l.add(0, call);
            if (open && !view.main().key.equals(call.key)) { // si legge o si scrive altro: torna piccola, senza tasti nuovi sotto il dito
                keep(view);
                view.go(IsolaView.COMPACT);
                open = false;
            }
        }
        String why = stopped();
        HeadsUp.sync(s, prefs, why == null && prefs.getInt("isolaNotes", 0) != 2 && wanted(IsolaItem.NOTE));
        boolean ok = why == null, bar = ok && asBar();
        if (bar && l.isEmpty()) l.add(home);
        StringBuilder now = new StringBuilder(ok ? "mostra" : "ferma: " + why);
        for (IsolaItem i : l) now.append(' ').append(IsolaItem.IDS[i.kind]);
        if (!told.contentEquals(now)) log(told = now.toString());
        if (l.isEmpty() || !ok) {
            if (view != null) {
                keep(view);
                if (emptyAt == 0) emptyAt = t;
                if (l.isEmpty() && t - emptyAt < 1500) {
                    view.set(null, null, null, false);
                    ui.postDelayed(again, 1600); // l'uscita dura meno: se per qualunque motivo è ancora lì, si toglie
                } else {
                    if (l.isEmpty()) log("tolta: era rimasta vuota");
                    remove(); // schermo intero, blocco, app esclusa: via subito
                }
            }
            if (view == null) spot(ok);
            // appena sbloccato, o uscendo dallo schermo intero, il permesso arriva un attimo dopo e nessuno avvisa: si riguarda
            boolean wait = !ok || view == null && spot == null && wanted(IsolaItem.PANEL);
            if (view == null) emptyAt = 0;
            if (listening && !off && wait) ui.postDelayed(again, tries++ < 4 ? 400 : tries < 14 ? 2000
                    : l.isEmpty() || !"schermo intero".equals(why) ? 10000 : 5000); // un film: si controlla sempre più di rado
            return;
        }
        tries = 0;
        emptyAt = 0;
        spot(false);
        if (open) for (IsolaItem i : l) { // e nemmeno si sposta: ciò che è arrivato aspetta in una bolla
            if (!i.key.equals(view.main().key)) continue;
            if (l.indexOf(i) > 0) news = false;
            l.remove(i);
            l.add(0, i);
            break;
        }
        int bubbles = prefs.getInt("isolaBubbles", 2);
        if (call != null && l.get(0) == call) news = false; // l'avviso arrivato intanto aspetta in una bolla
        IsolaItem a = l.get(0), b = bubbles > 0 && l.size() > 1 ? l.get(1) : null, d = bubbles > 1 && l.size() > 2 ? l.get(2) : null;
        if (view == null) add();
        if (view == null) {
            ui.postDelayed(again, 1500);
            return;
        }
        view.bar(bar ? IsolaBar.read(s, prefs) : null);
        view.set(a, b, d, news);
        if (news && view.stage() != IsolaView.OPEN) view.go(IsolaView.PEEK);
        long next = 3000; // intanto controlla che la barra di stato ci sia ancora
        if (a == home) next = 60020 - System.currentTimeMillis() % 60000; // ferma sulla home: basta il minuto che scatta
        for (IsolaItem i : l) if (i.until > t) next = Math.min(next, i.until - t + 20);
        if (view.ticking()) ui.post(second);
        ui.postDelayed(again, next);
        if (view.stage() == IsolaView.OPEN && !view.typing() && t - view.touched() > (view.main() != null && view.main().kind == IsolaItem.PANEL ? 20000 : Math.max(4, Math.min(60, prefs.getInt("isolaIdle", 9))) * 1000)) view.go(IsolaView.COMPACT);
    }

    /** Apre gli strumenti rapidi, da fermo. */
    static void tools() {
        panel("tools");
    }

    /** Apre il pannello su una pagina; se non è tra quelle scelte, sulla prima. */
    static void panel(String page) {
        Isola i = now;
        if (i == null) return;
        if (!i.allowed()) {
            i.log("strumenti: " + i.stopped());
            return;
        }
        i.first = "panel"; // anche se c'è musica: chiuso il pannello, torna lei
        IsolaItem p = new IsolaItem(IsolaItem.PANEL, "panel");
        p.text = page;
        i.own.put("panel", p);
        if (State.wOk || HomeActivity.shown) NextEvent.refreshIfNeeded(i.s, false, () -> i.refresh(false));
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
        // più largo della fotocamera: sul vetro bucato il dito viene sentito attorno, quasi mai al centro
        int side = Math.max(Math.round(k[2] * 2 + px(26)), px(54)), tall = Math.round(k[1] + k[2] + px(10));
        View v = new View(s);
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        float[] y0 = new float[1], x0 = new float[1];
        boolean[] pulled = new boolean[1], held = new boolean[1];
        long[] tapAt = new long[1];
        final Runnable tap = () -> act(empty("isoETap"), null), press = () -> {
            if (!v.isAttachedToWindow()) return;
            held[0] = true;
            act(empty("isoEHold"), null);
        };
        v.setOnTouchListener((x, e) -> {
            int k0 = e.getActionMasked();
            if (k0 == MotionEvent.ACTION_DOWN) {
                x0[0] = e.getRawX();
                y0[0] = e.getRawY();
                pulled[0] = held[0] = false;
                if (!"none".equals(empty("isoEHold"))) ui.postDelayed(press, 450);
            } else if (k0 == MotionEvent.ACTION_MOVE) {
                if (Math.hypot(e.getRawX() - x0[0], e.getRawY() - y0[0]) > px(12)) ui.removeCallbacks(press);
                if (e.getRawY() - y0[0] > px(12) && e.getRawY() - y0[0] > Math.abs(e.getRawX() - x0[0])) pulled[0] = true;
            }
            else if (held[0] && k0 != MotionEvent.ACTION_DOWN) return true;
            else if ((k0 == MotionEvent.ACTION_UP || k0 == MotionEvent.ACTION_CANCEL) && pulled[0]) { // tirava giù la tendina: il punto copre un pezzetto di barra, la apriamo noi
                ui.postDelayed(() -> s.performGlobalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS), 120);
            } else if (k0 == MotionEvent.ACTION_UP || k0 == MotionEvent.ACTION_CANCEL && e.getEventTime() - e.getDownTime() < 250) { // la barra di stato può annullare anche un tocco fermo
                ui.removeCallbacks(press);
                float dx = e.getRawX() - x0[0];
                if (Math.abs(dx) > px(22)) {
                    act(empty(dx < 0 ? "isoELeft" : "isoERight"), null);
                    return true;
                }
                if (Math.hypot(dx, e.getRawY() - y0[0]) > px(16)) return true;
                log("tocco sulla fotocamera");
                boolean twice = !"none".equals(empty("isoEDouble")), second = twice && SystemClock.uptimeMillis() - tapAt[0] < 300;
                tapAt[0] = SystemClock.uptimeMillis();
                ui.removeCallbacks(tap);
                if (second) ui.post(() -> act(empty("isoEDouble"), null));
                else ui.postDelayed(tap, twice ? 300 : 0); // fuori dal tocco: aprendosi toglie questa stessa finestra
            } else if (k0 == MotionEvent.ACTION_CANCEL) ui.removeCallbacks(press); // annullato tardi: non è una pressione lunga
            return true;
        });
        WindowManager.LayoutParams p = params(side, tall, "You: isola, punto");
        p.x = Math.round(k[0] - side / 2f);
        p.y = 0;
        try {
            wm.addView(v, p);
            spot = v;
            token = p.token; // Android a volte lo dimentica: la finestra grande riusa questo
        } catch (Exception e) {
            log("punto: " + e);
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
            if (view.ticking()) ui.postDelayed(this, 1000 - System.currentTimeMillis() % 1000 + 15);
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
        boolean hole = Build.VERSION.SDK_INT < 30; // prima di Android 11 non si sa: si disegna come sempre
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
                    hole = true;
                    if (f.width() < px(60)) { // un foro; una tacca larga resta al centro della barra
                        r = Math.min(f.width(), f.top > 1 ? f.height() : f.width()) / 2f;
                        cx = f.centerX();
                        cy = f.bottom - r;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return new float[]{cx + px(prefs.getInt("isolaX", 0)), cy + px(prefs.getInt("isolaY", 0)), Math.max(px(6), r + px(prefs.getInt("isolaSize", 0)) / 2f), hole ? 1 : 0};
    }

    private void add() {
        Motion.setSpeed(prefs.getInt("animSpeed", 1));
        Motion.bounce = Math.max(0, Math.min(2, prefs.getInt("animBounce", 1)));
        float[] k = camera();
        IsolaView v = new IsolaView(s, Theme.build(s, prefs), prefs, IsolaView.Look.of(prefs), host, k[0], k[1], k[2]);
        v.hole = k[3] > 0;
        WindowManager.LayoutParams p = params(WindowManager.LayoutParams.MATCH_PARENT, px(560), "You: isola");
        p.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        try {
            wm.addView(v, p);
            view = v;
            emptyAt = 0;
            log("isola comparsa");
            token = p.token;
        } catch (Exception e) {
            log("finestra: " + e);
            token = null;
            return;
        }
        pad = new IsolaPad(s, () -> view);
        pad.setOnTouchListener((x, e) -> {
            if (view == null) return true;
            if (e.getActionMasked() == MotionEvent.ACTION_OUTSIDE) {
                // anche i tasti della tastiera sono "fuori": mentre si scrive chiude solo un tocco sul resto dello schermo, che arriva alla vista
                if (view.stage() > IsolaView.COMPACT && !view.typing()) view.go(IsolaView.COMPACT);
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
        if (v != null) try {
            keep(v);
        } catch (RuntimeException e) {
            log("bozza persa " + e);
        }
        view = null;
        if (v != null) {
            log("isola tolta");
            v.stop();
            try {
                wm.removeViewImmediate(v);
            } catch (Exception e) {
                log("non si toglie: " + e);
                v.setVisibility(View.GONE); // almeno non si vede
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
            pad.sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED);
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
            if (Build.VERSION.SDK_INT >= 30) { // fino al bordo della tastiera: anche lì un tocco fuori chiude la scrittura
                p.height = on ? WindowManager.LayoutParams.MATCH_PARENT : px(560);
                p.setFitInsetsTypes(on ? WindowInsets.Type.ime() : 0);
            }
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
            if (view != null) view.go(IsolaView.COMPACT);
            if (i.note != null && ShadeNote.fire(s, i.note.open)) {
                if (i.kind != IsolaItem.NOTE) return;
                if (i.note.autoCancel && i.note.clearable) DotNotifications.cancel(Arrays.asList(i.note)); // come aprirla dalla tendina
                dismiss(i);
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
