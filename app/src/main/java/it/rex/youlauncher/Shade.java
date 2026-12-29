package it.rex.youlauncher;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Tendina di You Launcher sopra a tutte le app, al posto di quella di Android.
 *
 * Android non permette di sostituirla: il servizio di accessibilità può solo mettere due finestre sopra alle altre, una
 * striscia invisibile alta quanto la barra di stato e il pannello. Dopo pochi pixel il sistema si riprende comunque lo
 * scorrimento (la striscia riceve ACTION_CANCEL) e apre la sua tendina: in quell'istante si apre la nostra, che sta sopra,
 * e si chiude quella di sistema. Per questo dal bordo il pannello scende da solo; dalla home segue il dito.
 *
 * Sulla schermata di blocco, in orizzontale, a schermo intero, con TalkBack e nelle app escluse la striscia non c'è e resta la tendina di Android.
 */
final class Shade {
    /**
     * Messa da parte: il codice resta, ma non parte e non compare nelle impostazioni. Per riprenderla servono anche i permessi
     * ACCESS_NETWORK_STATE e WRITE_SETTINGS nel manifesto; da correggere volume (non segue i tasti) e scala della luminosità.
     */
    static final boolean AVAILABLE = Boolean.parseBoolean("false");
    static final String PREF = "shadeOn", SKIP = "shadeSkip";
    /** GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE, da Android 12. */
    private static final int DISMISS = 15;

    private static Shade now;

    private final AccessibilityService s;
    private final WindowManager wm;
    private final SharedPreferences prefs;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Spring move = new Spring(this::at);
    private View strip;
    private ShadeView view;
    private WindowManager.LayoutParams lp;
    private boolean open, off;
    private String front = "";
    private Set<String> skip = new HashSet<>();

    private Shade(AccessibilityService s) {
        this.s = s;
        wm = (WindowManager) s.getSystemService(Context.WINDOW_SERVICE);
        prefs = s.getSharedPreferences("dot", Context.MODE_PRIVATE);
    }

    // ---------- vita del servizio ----------

    static void attach(AccessibilityService s) {
        detach();
        now = new Shade(s);
        IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_USER_PRESENT);
        f.addAction(Intent.ACTION_CONFIGURATION_CHANGED);
        f.addAction(Intent.ACTION_CLOSE_SYSTEM_DIALOGS); // tasto o gesto home, app recenti
        if (Build.VERSION.SDK_INT >= 33) s.registerReceiver(now.phone, f, Context.RECEIVER_EXPORTED); // solo avvisi di sistema
        else s.registerReceiver(now.phone, f);
        now.update();
    }

    static void detach() {
        Shade h = now;
        now = null;
        if (h == null) return;
        try {
            h.s.unregisterReceiver(h.phone);
        } catch (Exception ignored) {
        }
        h.ui.removeCallbacksAndMessages(null);
        h.hideNow();
        h.removeStrip();
    }

    /** Da chiamare quando cambia un'impostazione della tendina. */
    static void sync() {
        if (now != null) now.update();
    }

    /** Vero se il servizio è attivo e la tendina è accesa. */
    static boolean ready() {
        return now != null && now.prefs.getBoolean(PREF, false);
    }

    /** App in primo piano: in quelle escluse la striscia sparisce. */
    static void front(String pkg) {
        if (now == null || pkg.equals(now.front) || "com.android.systemui".equals(pkg) || "android".equals(pkg)) return;
        // gli avvisi della tendina stessa e della tastiera non sono un cambio di app
        if (now.view != null && pkg.equals(now.s.getPackageName())) return;
        String ime = android.provider.Settings.Secure.getString(now.s.getContentResolver(), android.provider.Settings.Secure.DEFAULT_INPUT_METHOD);
        if (ime != null && ime.startsWith(pkg + "/")) return;
        now.front = pkg;
        if (now.open) now.settle(false, 0);
        now.update();
    }

    private final BroadcastReceiver phone = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_SCREEN_OFF.equals(i.getAction())) {
                off = true;
                hideNow();
            } else if (Intent.ACTION_USER_PRESENT.equals(i.getAction())) off = false;
            else if (Intent.ACTION_SCREEN_ON.equals(i.getAction())) {
                // il blocco può scattare un po' dopo lo spegnimento: si decide solo quando lo schermo si riaccende
                KeyguardManager km = (KeyguardManager) s.getSystemService(Context.KEYGUARD_SERVICE);
                off = km != null && km.isKeyguardLocked();
            }
            else if (Intent.ACTION_CLOSE_SYSTEM_DIALOGS.equals(i.getAction())) {
                // da notare: anche la chiusura della tendina di Android può mandarlo, e quella la chiediamo noi
                String why = i.getStringExtra("reason");
                if (view != null && open && ("homekey".equals(why) || "recentapps".equals(why))) settle(false, 0);
                return;
            } else if (view != null) hideNow(); // schermo girato o tema cambiato: si rifà alla prossima apertura
            update();
        }
    };

    private void update() {
        skip = prefs.getStringSet(SKIP, new HashSet<>());
        KeyguardManager km = (KeyguardManager) s.getSystemService(Context.KEYGUARD_SERVICE);
        android.view.accessibility.AccessibilityManager am = (android.view.accessibility.AccessibilityManager) s.getSystemService(Context.ACCESSIBILITY_SERVICE);
        boolean locked = km != null && km.isKeyguardLocked();
        boolean wideScreen = s.getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        boolean want = !wideScreen && prefs.getBoolean(PREF, false) && !off && !locked && !skip.contains(front) && (am == null || !am.isTouchExplorationEnabled());
        if (want) {
            addStrip();
            ui.postDelayed(look, 700); // la barra sparisce poco dopo l'apertura dell'app
        }
        else removeStrip();
    }

    // ---------- striscia in alto ----------

    private int stripHeight() {
        int id = s.getResources().getIdentifier("status_bar_height", "dimen", "android");
        int h = id > 0 ? s.getResources().getDimensionPixelSize(id) : 0;
        return Math.max(h, px(20));
    }

    private void addStrip() {
        int h = stripHeight();
        if (strip != null) {
            WindowManager.LayoutParams p = (WindowManager.LayoutParams) strip.getLayoutParams();
            if (p.height == h) return;
            removeStrip();
        }
        View v = new View(s);
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        v.setOnTouchListener(new Pull());
        WindowManager.LayoutParams p = params(h);
        p.flags |= WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL;
        p.setTitle("You: striscia");
        try {
            wm.addView(v, p);
            strip = v;
            token = p.token;
        } catch (Exception ignored) {
        }
    }

    /**
     * A schermo intero (giochi, video) la barra di stato non c'è: la striscia lascia passare i tocchi. Stando sopra alla barra
     * non riceve i suoi avvisi, quindi lo si chiede al sistema quando cambia l'app, a ogni tocco e, finché dorme, ogni due secondi.
     */
    private boolean barVisible() {
        if (Build.VERSION.SDK_INT < 30) return true;
        try {
            return wm.getMaximumWindowMetrics().getWindowInsets().isVisible(android.view.WindowInsets.Type.statusBars());
        } catch (Exception e) {
            return true;
        }
    }

    private final Runnable look = this::look;

    private void look() {
        ui.removeCallbacks(look);
        if (strip == null) return;
        boolean on = barVisible();
        WindowManager.LayoutParams p = (WindowManager.LayoutParams) strip.getLayoutParams();
        int f = on ? p.flags & ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE : p.flags | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        if (!on) ui.postDelayed(look, 2000);
        if (f == p.flags) return;
        p.flags = f;
        try {
            wm.updateViewLayout(strip, p);
        } catch (Exception ignored) {
        }
    }

    private void removeStrip() {
        if (strip == null) return;
        try {
            wm.removeViewImmediate(strip);
        } catch (Exception ignored) {
        }
        strip = null;
    }

    /** Permesso di stare sopra alle altre finestre: quello con cui è entrata la striscia vale anche per il pannello. */
    private android.os.IBinder token;

    private WindowManager.LayoutParams params(int height) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT, height,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.LEFT;
        if (Build.VERSION.SDK_INT >= 30) {
            p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            p.setFitInsetsTypes(0);
        } else if (Build.VERSION.SDK_INT >= 28) {
            p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        return p;
    }

    /** Il dito sulla striscia: di solito il sistema se lo riprende quasi subito. */
    private final class Pull implements View.OnTouchListener {
        private float x0, y0, x, y;
        private boolean dragging;
        private VelocityTracker vt;

        @Override
        public boolean onTouch(View v, MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                x0 = x = e.getRawX();
                y0 = y = e.getRawY();
                dragging = false;
                if (vt != null) vt.recycle();
                vt = VelocityTracker.obtain();
                vt.addMovement(e);
                look();
                prepare(side(x0));
                return true;
            }
            if (vt == null) return true;
            vt.addMovement(e);
            int slop = ViewConfiguration.get(s).getScaledTouchSlop();
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_MOVE:
                    x = e.getRawX();
                    y = e.getRawY();
                    if (!dragging && y - y0 > slop && y - y0 > Math.abs(x - x0)) {
                        dragging = true;
                        begin(side(x0));
                    }
                    if (dragging) drag(y - y0);
                    break;
                case MotionEvent.ACTION_CANCEL:
                case MotionEvent.ACTION_UP:
                    vt.computeCurrentVelocity(1000);
                    float vy = vt.getYVelocity();
                    vt.recycle();
                    vt = null;
                    if (e.getRawY() > y) { // gli ultimi movimenti possono arrivare solo qui
                        x = e.getRawX();
                        y = e.getRawY();
                    }
                    boolean taken = e.getActionMasked() == MotionEvent.ACTION_CANCEL;
                    boolean down = y - y0 > slop * 0.5f && y - y0 > Math.abs(x - x0);
                    if (taken && down) {
                        if (!dragging) begin(side(x0));
                        dismissSystem();
                        settle(true, Math.max(vy, px(600)));
                    } else if (dragging) release(vy);
                    else if (y - y0 > slop && y - y0 > Math.abs(x - x0)) {
                        begin(side(x0));
                        settle(true, vy);
                    }
                    discard();
                    break;
                default:
                    break;
            }
            return true;
        }
    }

    /** 0 = tutto insieme, 1 = notifiche, 2 = controlli (con la tendina divisa conta la metà da cui si scorre). */
    private int side(float x) {
        if (prefs.getInt("shadeSplit", 0) == 0) return 0;
        return x < s.getResources().getDisplayMetrics().widthPixels / 2f ? 1 : 2;
    }

    // ---------- tendina di sistema ----------

    private int tries;
    private boolean accepted;

    /** Chiude quella di Android sotto la nostra; insiste finché il dito la tiene aperta. */
    private void dismissSystem() {
        tries = 0;
        accepted = false;
        ui.removeCallbacks(dismiss);
        dismiss.run();
    }

    private final Runnable dismiss = new Runnable() {
        @Override
        public void run() {
            if (Build.VERSION.SDK_INT < 31) {
                try {
                    s.sendBroadcast(new Intent(Intent.ACTION_CLOSE_SYSTEM_DIALOGS));
                } catch (Exception ignored) {
                }
                return;
            }
            boolean ok = s.performGlobalAction(DISMISS);
            // da Android 16 l'azione è accettata solo se la tendina è aperta: un rifiuto dopo un sì vuol dire che è chiusa
            if (accepted && !ok) return;
            accepted |= ok;
            if (++tries < 40) ui.postDelayed(this, 60);
        }
    };

    // ---------- apertura, trascinamento, chiusura ----------

    /** Apre la tendina: side come in side(). Falso se non è pronta, e allora va aperta quella di Android. */
    static boolean show(int side) {
        if (!ready()) return false;
        Shade h = now;
        h.begin(h.prefs.getInt("shadeSplit", 0) == 0 ? 0 : side);
        h.settle(true, 0);
        return true;
    }

    /** Trascinamento dalla home: la tendina segue il dito. */
    static boolean pull(float x) {
        if (!ready()) return false;
        now.begin(now.side(x));
        return true;
    }

    static void pullTo(float dy) {
        if (now != null) now.drag(dy);
    }

    static void pullEnd(float vy, boolean cancel) {
        if (now == null) return;
        if (cancel) now.settle(false, 0);
        else now.release(vy);
    }

    static void close() {
        if (now != null) now.settle(false, 0);
    }

    private float range() {
        return Math.min(s.getResources().getDisplayMetrics().heightPixels * 0.42f, px(360));
    }

    private ShadeView ready;
    private int readySide;

    /** Costruita già quando il dito tocca la barra: al momento di mostrarla è pronta. */
    private void prepare(int side) {
        if (view != null) return;
        try {
            ready = make(side);
            readySide = side;
        } catch (Exception e) {
            ready = null;
        }
    }

    private void discard() {
        if (ready != null) ready.gone();
        ready = null;
    }

    private ShadeView make(int side) {
            Motion.setSpeed(prefs.getInt("animSpeed", 1));
            Motion.bounce = Math.max(0, Math.min(2, prefs.getInt("animBounce", 1)));
            return new ShadeView(s, prefs, new ShadeView.Host() {
                @Override
                public void close() {
                    settle(false, 0);
                }

                @Override
                public void drag(float p) {
                    move.stop();
                    move.value = p;
                    at(p);
                }

                @Override
                public void release(float v, boolean stay) {
                    settle(stay, v);
                }

                @Override
                public boolean perform(int action) {
                    ui.removeCallbacks(dismiss); // ora la tendina di Android può servire davvero
                    return s.performGlobalAction(action);
                }

                @Override
                public List<ShadeNote> notes() {
                    return DotNotifications.shade(s);
                }

                @Override
                public void dismiss(List<ShadeNote> l) {
                    DotNotifications.cancel(l);
                }
            }, side);
    }

    private void begin(int side) {
        move.stop();
        if (view == null) {
            if (ready != null && readySide == side) {
                view = ready;
                ready = null;
            } else {
                discard();
                view = make(side);
            }
            view.blurred = Build.VERSION.SDK_INT >= 31 && wm.isCrossWindowBlurEnabled();
            lp = params(WindowManager.LayoutParams.MATCH_PARENT);
            // finché scende non prende tocchi né la tastiera: chi sta sotto non se ne accorge
            lp.flags |= WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
            lp.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;
            lp.setTitle("You: tendina");
            if (token != null && strip != null) lp.token = token;
            move.value = 0;
            view.progress(0);
            try {
                wm.addView(view, lp);
                listen(true);
            } catch (Exception e) {
                view = null;
            }
        } else view.side(side);
        move.velocity = 0;
    }

    private void drag(float dy) {
        if (view == null) return;
        float p = Math.max(0, dy) / range();
        at(move.value = p <= 1 ? p : 1 + Spring.rubber(p - 1, 0.25f));
    }

    private void release(float vy) {
        boolean stay = vy > px(250) || (vy > -px(250) && move.value > 0.4f);
        settle(stay, vy);
    }

    /** Va aperta o chiusa continuando con la velocità del dito (px al secondo). */
    private void settle(boolean show, float vy) {
        if (view == null) return;
        open = show;
        touchable(show);
        float r = range();
        move.velocity = Math.max(-14, Math.min(14, vy / r));
        if (show) {
            move.tune(300f, 0.84f, 0.002f).to(1f, null);
            view.opened();
        } else {
            view.closing();
            move.tune(460f, 1f, 0.004f).to(0f, this::hideNow);
        }
    }

    private void touchable(boolean on) {
        if (view == null || lp == null) return;
        int no = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        int f = on ? lp.flags & ~no : lp.flags | no;
        if (f == lp.flags) return;
        lp.flags = f;
        apply();
    }

    private void apply() {
        try {
            if (view != null && view.isAttachedToWindow()) wm.updateViewLayout(view, lp);
            else if (view != null) view.post(() -> {
                try {
                    if (view != null) wm.updateViewLayout(view, lp);
                } catch (Exception ignored) {
                }
            });
        } catch (Exception ignored) {
        }
    }

    private void listen(boolean on) {
        DotNotifications.setShade(on ? new DotNotifications.Listener() {
            @Override
            public void onNotificationsChanged() {
                if (view != null) view.notesChanged();
            }

            @Override
            public void onMediaChanged() {
                if (view != null) view.mediaChanged();
            }
        } : null);
    }

    private int blur;

    private void at(float p) {
        if (view == null) return;
        view.progress(p);
        // la sfocatura cresce in pochi passi, non a ogni fotogramma: ogni cambio passa dal sistema
        int step = Math.round(Math.max(0, Math.min(1, p)) * 4);
        if (Build.VERSION.SDK_INT >= 31 && step != blur && wm.isCrossWindowBlurEnabled()) {
            blur = step;
            if (step > 0) lp.flags |= WindowManager.LayoutParams.FLAG_BLUR_BEHIND;
            else lp.flags &= ~WindowManager.LayoutParams.FLAG_BLUR_BEHIND;
            lp.setBlurBehindRadius(px(9) * step);
            apply();
        }
    }

    /** Via subito, senza animazione. */
    private void hideNow() {
        move.stop();
        move.value = move.velocity = 0;
        open = false;
        blur = 0;
        if (view == null) return;
        View v = view;
        listen(false);
        view.gone();
        view = null;
        try {
            wm.removeViewImmediate(v);
        } catch (Exception ignored) {
        }
    }

    private int px(float dp) {
        return Math.round(dp * s.getResources().getDisplayMetrics().density);
    }
}
