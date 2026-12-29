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
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.os.BatteryManager;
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
    static final String PREF = "isolaOn", SKIP = "isolaSkip", OFF = "isolaOff";

    @SuppressLint("StaticFieldLeak") // vive e finisce con il servizio
    private static Isola now;

    private final AccessibilityService s;
    private final WindowManager wm;
    private final SharedPreferences prefs;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private IsolaView view;
    private View pad;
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
    private long pausedAt;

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
        refresh(false);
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
                    Intent.ACTION_POWER_DISCONNECTED, Intent.ACTION_BATTERY_LOW, AudioManager.RINGER_MODE_CHANGED_ACTION}) f.addAction(x);
            if (Build.VERSION.SDK_INT >= 33) s.registerReceiver(phone, f, Context.RECEIVER_EXPORTED); // solo avvisi di sistema
            else s.registerReceiver(phone, f);
            seen = null;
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
            try {
                cm.registerTorchCallback(torch, ui);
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
                default:
                    break;
            }
            refresh(false);
        }
    };

    private void charge(boolean in) {
        BatteryManager bm = (BatteryManager) s.getSystemService(Context.BATTERY_SERVICE);
        int p = bm == null ? 0 : bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        IsolaItem i = new IsolaItem(IsolaItem.CHARGE, "charge");
        i.icon = in ? 0xea0b : 0xefde;
        i.title = in ? T.t("In carica") : T.t("Batteria scarica");
        i.trail = p + "%";
        i.text = p + "%";
        long left = in && Build.VERSION.SDK_INT >= 28 && bm != null ? bm.computeChargeTimeRemaining() : 0;
        if (left > 60000) i.text += "  ·  " + T.t("carica completa tra ") + (left >= 3600000 ? left / 3600000 + " h " : "") + left / 60000 % 60 + " min";
        i.tint = in ? 0xFF2E7D32 : Theme.RED;
        event(i, 3600);
    }

    private void ringer() {
        int m = ((AudioManager) s.getSystemService(Context.AUDIO_SERVICE)).getRingerMode();
        IsolaItem i = new IsolaItem(IsolaItem.RINGER, "ringer");
        i.icon = m == AudioManager.RINGER_MODE_NORMAL ? 0xe7f5 : m == AudioManager.RINGER_MODE_VIBRATE ? 0xe62d : 0xe04f;
        i.title = m == AudioManager.RINGER_MODE_NORMAL ? T.t("Suoneria attiva") : m == AudioManager.RINGER_MODE_VIBRATE ? T.t("Vibrazione") : T.t("Silenzioso");
        event(i, 2200);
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

    /** Qualcosa di momentaneo: passa davanti e si allarga per ms, poi si ritira. */
    private void event(IsolaItem i, long ms) {
        if (!wanted(i.kind)) return;
        i.until = SystemClock.uptimeMillis() + ms + 900;
        own.put(i.key, i);
        away.remove(i.key);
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
            IsolaItem i = new IsolaItem(IsolaItem.NOTE, n.getKey());
            i.note = ShadeNote.of(s, n, false);
            i.pkg = n.getPackageName();
            i.title = i.note.title.isEmpty() ? i.note.app : i.note.title;
            i.text = i.note.text;
            i.icon = 0xe7f5;
            news.add(i);
        }
        seen = all;
        for (String k : new ArrayList<>(own.keySet())) if (own.get(k).kind == IsolaItem.NOTE && !all.containsKey(k) && !"prova".equals(k)) own.remove(k);
        if (news.isEmpty()) return;
        IsolaItem i = news.get(0);
        event(i, 4500);
        i.until += 6000; // dopo l'avviso resta un po' da piccola, per riaprirla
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
        i.front = pkg;
        if (i.view != null && i.view.stage() == IsolaView.OPEN && !i.view.typing()) i.view.go(IsolaView.COMPACT);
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
        return listening && !off && !locked() && s.getResources().getConfiguration().orientation != android.content.res.Configuration.ORIENTATION_LANDSCAPE
                && !prefs.getStringSet(SKIP, new HashSet<>()).contains(front) && (am == null || !am.isTouchExplorationEnabled()) && !barHidden();
    }

    private List<IsolaItem> items(long t) {
        List<IsolaItem> all = new ArrayList<>(own.values());
        all.addAll(DotNotifications.live(s));
        if (DotNotifications.mActive && !DotNotifications.mTitle.isEmpty() && (DotNotifications.mPlaying || pausedAt > 0 && t - pausedAt < 30000)) {
            IsolaItem m = new IsolaItem(IsolaItem.MEDIA, "media");
            m.pkg = DotNotifications.mPkg;
            m.title = DotNotifications.mTitle;
            m.text = DotNotifications.mArtist;
            m.cover = DotNotifications.mArt;
            m.icon = 0xe405;
            all.add(m);
        }
        List<IsolaItem> out = new ArrayList<>();
        for (IsolaItem i : IsolaItem.sort(all, t)) {
            if (!wanted(i.kind)) continue;
            if (!i.pkg.isEmpty() && i.pkg.equals(front) && i.until <= t) continue; // l'app è già davanti
            String gone = away.get(i.key);
            if (gone != null && gone.equals(sign(i))) continue;
            if (i.key.equals(first) && !out.isEmpty() && out.get(0).until <= t) out.add(0, i);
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
        List<IsolaItem> l = listening ? items(t) : new ArrayList<>();
        if (l.isEmpty() || !allowed()) {
            if (view != null) {
                if (view.typing()) view.endTyping();
                if (l.isEmpty()) view.set(null, null, false);
                else remove(); // schermo intero, blocco, app esclusa: via subito
            }
            if (!l.isEmpty() && !off) ui.postDelayed(again, 2000);
            return;
        }
        IsolaItem a = l.get(0), b = l.size() > 1 ? l.get(1) : null;
        if (view != null && view.stage() == IsolaView.OPEN && view.main() != null) { // aperta: ciò che si sta guardando non si sposta
            for (IsolaItem i : l) {
                if (!i.key.equals(view.main().key) || i == a) continue;
                b = a;
                a = i;
                news = false;
                break;
            }
        }
        if (view == null) add();
        if (view == null) return;
        view.set(a, b, news);
        if (news && view.stage() != IsolaView.OPEN) view.go(IsolaView.PEEK);
        long next = 3000; // intanto controlla che la barra di stato ci sia ancora
        for (IsolaItem i : l) if (i.until > t) next = Math.min(next, i.until - t + 20);
        if (a.when > 0 || b != null && b.when > 0) ui.post(second);
        ui.postDelayed(again, next);
        if (view.stage() == IsolaView.OPEN && !view.typing() && t - view.touched() > 9000) view.go(IsolaView.COMPACT);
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
        IsolaView v = new IsolaView(s, Theme.build(s, prefs), host, k[0], k[1], k[2], prefs.getInt("isolaStyle", 1), prefs.getBoolean("isolaStill", true));
        WindowManager.LayoutParams p = params(WindowManager.LayoutParams.MATCH_PARENT, px(420), "You: isola");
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
                if (view != null && view.stage() == IsolaView.HIDDEN) remove();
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
            away.put(i.key, sign(i));
            if (i.momentary()) own.remove(i.key);
            if (view != null && view.stage() == IsolaView.OPEN) view.go(IsolaView.COMPACT);
            refresh(false);
        }

        @Override
        public void open(IsolaItem i) {
            if (i == null) { // la bolla e l'isola si scambiano
                List<IsolaItem> l = items(SystemClock.uptimeMillis());
                if (l.size() < 2) return;
                for (IsolaItem x : own.values()) x.until = Math.min(x.until, SystemClock.uptimeMillis() + (x == l.get(1) ? 8000 : 0));
                first = l.get(1).key;
                refresh(false);
                return;
            }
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
