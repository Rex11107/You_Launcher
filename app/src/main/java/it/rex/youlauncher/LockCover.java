package it.rex.youlauncher;

import android.accessibilityservice.AccessibilityService;
import android.annotation.SuppressLint;
import android.app.KeyguardManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.hardware.display.DisplayManager;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.view.Display;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityManager;

import java.util.ArrayList;
import java.util.List;

/**
 * Copertina della schermata di blocco: una finestra del servizio di accessibilità disegnata sopra quella di Android.
 * Non sostituisce il blocco e non lo aggira: PIN, impronta e volto restano di Android. La finestra visibile non
 * riceve tocchi; li raccolgono finestre trasparenti intorno alla zona dell'impronta, che resta libera per il sensore.
 * Si toglie da sola per chiamate, sveglie, menu di spegnimento e app che si mostrano sopra il blocco.
 */
final class LockCover {
    /** Mezzo lato della zona lasciata libera per il sensore (dp). */
    static final int HOLE = 52;
    private static LockCover now;

    private final AccessibilityService srv;
    private final SharedPreferences prefs;
    private final WindowManager wm;
    private final KeyguardManager km;
    private final AudioManager audio;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private LockFace face;
    private final List<View> pads = new ArrayList<>();
    private boolean attached, shown, preview, stopped;
    private long shownAt;
    private int outside;
    private long outsideAt;

    static boolean enabled(SharedPreferences p) {
        return p.getBoolean("lockCover", false);
    }

    /** Accende o spegne secondo le impostazioni; da chiamare quando il servizio parte o la scelta cambia. */
    static void sync(AccessibilityService s) {
        SharedPreferences p = s.getSharedPreferences("dot", Context.MODE_PRIVATE);
        stop();
        if (!enabled(p)) return;
        if (p.getBoolean("lockRun", false)) {
            // l'ultima volta l'app si è chiusa mentre la copertina compariva: meglio restare senza
            p.edit().putBoolean("lockCover", false).remove("lockRun").apply();
            return;
        }
        now = new LockCover(s, p);
        now.start();
    }

    static void stop() {
        LockCover c = now;
        now = null;
        if (c != null) c.end();
    }

    /** Prova dalle impostazioni, a telefono sbloccato. adjust = si sposta la zona dell'impronta. */
    static boolean preview(AccessibilityService s, boolean adjust) {
        if (now == null) {
            now = new LockCover(s, s.getSharedPreferences("dot", Context.MODE_PRIVATE));
            now.start();
        }
        LockCover c = now;
        c.detach();
        c.preview = true;
        if (!c.attach()) return false;
        c.face.adjust = adjust;
        c.show();
        return true;
    }

    /** Lo sblocco è stato annullato: si torna alla copertina. */
    static void back() {
        LockCover c = now;
        if (c == null) return;
        c.ui.removeCallbacks(c.fallback);
        c.ui.postDelayed(c::wake, 60);
    }

    /** La schermata del PIN è pronta: la copertina può lasciarle il posto. */
    static void giveWay() {
        LockCover c = now;
        if (c != null && c.shown) c.ui.postDelayed(() -> c.hide(false), 120);
    }

    /** Una finestra di un'altra app o un menu di sistema è comparso sopra il blocco. */
    static void onWindow(String pkg, CharSequence cls) {
        LockCover c = now;
        if (c == null || !c.shown || c.preview || pkg.equals(c.srv.getPackageName())) return;
        if ("android".equals(pkg) || "com.android.systemui".equals(pkg)) {
            // il menu di spegnimento e gli altri avvisi di sistema devono restare raggiungibili; il volume no
            String n = cls == null ? "" : cls.toString().toLowerCase(java.util.Locale.ROOT);
            if (n.contains("volume") || !(n.contains("globalaction") || n.contains("dialog"))) return;
        }
        c.hide(false);
    }

    private LockCover(AccessibilityService s, SharedPreferences p) {
        srv = s;
        prefs = p;
        wm = (WindowManager) s.getSystemService(Context.WINDOW_SERVICE);
        km = (KeyguardManager) s.getSystemService(Context.KEYGUARD_SERVICE);
        audio = (AudioManager) s.getSystemService(Context.AUDIO_SERVICE);
    }

    // ---------- schermo acceso e spento ----------

    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            String a = String.valueOf(i.getAction());
            switch (a) {
                case Intent.ACTION_SCREEN_OFF: sleep(); break;
                case Intent.ACTION_SCREEN_ON: wake(); break;
                case Intent.ACTION_USER_PRESENT: if (!preview) hide(true); break;
                default: if (face != null) face.refresh();
            }
        }
    };

    private final DisplayManager.DisplayListener display = new DisplayManager.DisplayListener() {
        private int last = -1;

        @Override public void onDisplayAdded(int id) {}
        @Override public void onDisplayRemoved(int id) {}

        @Override
        public void onDisplayChanged(int id) {
            if (id != Display.DEFAULT_DISPLAY) return;
            int st = displayState();
            if (st == last) return;
            last = st;
            // arriva prima dell'avviso "schermo acceso": la copertina è pronta un attimo prima
            if (st == Display.STATE_ON) wake();
            else if (shown) sleep();
        }
    };

    private int displayState() {
        Display d = ((DisplayManager) srv.getSystemService(Context.DISPLAY_SERVICE)).getDisplay(Display.DEFAULT_DISPLAY);
        return d == null ? Display.STATE_UNKNOWN : d.getState();
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    private void start() {
        IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_USER_PRESENT);
        f.addAction(Intent.ACTION_TIME_TICK);
        f.addAction(Intent.ACTION_BATTERY_CHANGED);
        // solo avvisi di sistema protetti: nessun'altra app li può inviare
        if (Build.VERSION.SDK_INT >= 33) srv.registerReceiver(screen, f, Context.RECEIVER_NOT_EXPORTED);
        else srv.registerReceiver(screen, f);
        ((DisplayManager) srv.getSystemService(Context.DISPLAY_SERVICE)).registerDisplayListener(display, ui);
    }

    private void end() {
        stopped = true;
        detach();
        try {
            srv.unregisterReceiver(screen);
        } catch (Exception ignored) {
        }
        ((DisplayManager) srv.getSystemService(Context.DISPLAY_SERVICE)).unregisterDisplayListener(display);
    }

    /** Schermo spento (o always-on): si prepara la finestra, nascosta, con i dati aggiornati. */
    private void sleep() {
        ui.removeCallbacks(watch);
        shown = false;
        preview = false;
        detach();
        if (allowed()) attach();
    }

    private void wake() {
        if (stopped || shown || !allowed() || displayState() != Display.STATE_ON) return;
        android.os.PowerManager pm = (android.os.PowerManager) srv.getSystemService(Context.POWER_SERVICE);
        if (pm != null && !pm.isInteractive()) return;       // schermo acceso solo per l'always-on
        if (!km.isKeyguardLocked() || busy()) return;
        if (attached || attach()) show();
    }

    /** Con TalkBack la schermata di Android è più adatta: la copertina non compare. */
    private boolean allowed() {
        AccessibilityManager am = (AccessibilityManager) srv.getSystemService(Context.ACCESSIBILITY_SERVICE);
        return enabled(prefs) && (am == null || !am.isTouchExplorationEnabled());
    }

    /** Una chiamata o una sveglia usa lo schermo: non va coperta. */
    private boolean busy() {
        int m = audio == null ? AudioManager.MODE_NORMAL : audio.getMode();
        return m == AudioManager.MODE_RINGTONE || m == AudioManager.MODE_IN_CALL || m == AudioManager.MODE_IN_COMMUNICATION || DotNotifications.urgent;
    }

    private final Runnable watch = new Runnable() {
        @Override
        public void run() {
            if (!shown || preview) return;
            if (busy()) hide(false);
            else if (!km.isKeyguardLocked()) hide(true);
            else ui.postDelayed(this, 250);
        }
    };

    // ---------- finestre ----------

    private WindowManager.LayoutParams params(boolean touch) {
        int flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED;
        flags |= touch ? WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
                : WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, flags, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.screenOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT;
        lp.setTitle("You Launcher lock");
        if (Build.VERSION.SDK_INT >= 30) {
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            lp.setFitInsetsTypes(0);
        } else if (Build.VERSION.SDK_INT >= 28) lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        return lp;
    }

    @SuppressWarnings("deprecation")
    private boolean attach() {
        if (attached) return true;
        try {
            Point size = new Point();
            wm.getDefaultDisplay().getRealSize(size);
            int W = Math.min(size.x, size.y), H = Math.max(size.x, size.y);
            face = new LockFace(srv, prefs, new LockFace.Host() {
                @Override public void unlock(PendingIntent then) { LockCover.this.unlock(then); }
                @Override public void camera() { LockCover.this.camera(); }
                @Override public void shade() {
                    hide(false);
                    srv.performGlobalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS);
                }
                @Override public void done() { hide(false); }
            });
            WindowManager.LayoutParams lp = params(false);
            lp.width = W;
            lp.height = H;
            if (face.glass && Build.VERSION.SDK_INT >= 31) {
                lp.flags |= WindowManager.LayoutParams.FLAG_BLUR_BEHIND;
                lp.setBlurBehindRadius(150);
            }
            face.setVisibility(View.INVISIBLE);
            wm.addView(face, lp);
            attached = true;
            float dp = srv.getResources().getDisplayMetrics().density;
            int r = Math.round(HOLE * dp), cy = Math.round(face.finger * H);
            if (face.finger <= 0 || preview) pad(0, 0, W, H);
            else {
                pad(0, 0, W, cy - r);
                pad(0, cy - r, W / 2 - r, r * 2);
                pad(W / 2 + r, cy - r, W - W / 2 - r, r * 2);
                pad(0, cy + r, W, H - cy - r);
            }
            return true;
        } catch (Exception e) {
            detach();
            return false;
        }
    }

    /** Finestra trasparente che passa i suoi tocchi alla copertina, nelle coordinate dello schermo. */
    private void pad(int x, int y, int w, int h) {
        if (w <= 0 || h <= 0) return;
        final boolean first = pads.isEmpty();
        View v = new View(srv) {
            @Override
            public boolean dispatchTouchEvent(MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_OUTSIDE) {
                    if (first) touchedHole();
                    return false;
                }
                if (face == null || !shown) return true;
                MotionEvent c = MotionEvent.obtain(e);
                c.offsetLocation(x, y);
                face.touch(c);
                c.recycle();
                return true;
            }
        };
        v.setVisibility(View.INVISIBLE);
        WindowManager.LayoutParams lp = params(true);
        lp.x = x;
        lp.y = y;
        lp.width = w;
        lp.height = h;
        wm.addView(v, lp);
        pads.add(v);
    }

    /** Tocchi ripetuti sulla zona dell'impronta senza sblocco: si mostra la schermata di Android, che spiega cosa non va. */
    private void touchedHole() {
        ui.postDelayed(() -> {
            long t = android.os.SystemClock.uptimeMillis();
            if (!shown || preview || face == null || t - face.lastDown < 200) return;
            outside = t - outsideAt > 8000 ? 1 : outside + 1;
            outsideAt = t;
            if (outside >= 4) hide(false);
        }, 60);
    }

    private void detach() {
        ui.removeCallbacks(watch);
        shown = false;
        attached = false;
        List<View> all = new ArrayList<>(pads);
        if (face != null) {
            face.rest();
            all.add(face);
        }
        pads.clear();
        face = null;
        for (View v : all) {
            try {
                wm.removeViewImmediate(v);
            } catch (Exception ignored) {
            }
        }
    }

    private void show() {
        shown = true;
        outside = 0;
        shownAt = android.os.SystemClock.uptimeMillis();
        prefs.edit().putBoolean("lockRun", true).commit();
        final long mine = shownAt;
        ui.postDelayed(() -> {
            if (shownAt == mine) prefs.edit().remove("lockRun").apply();
        }, 1500);
        face.setVisibility(View.VISIBLE);
        for (View v : pads) v.setVisibility(View.VISIBLE);
        face.enter();
        if (!preview) ui.postDelayed(watch, 250);
    }

    /** unlocked = il telefono è sbloccato: la copertina si apre verso chi guarda. Altrimenti sparisce e basta. */
    private void hide(boolean unlocked) {
        if (!shown || face == null) return;
        shown = false;
        ui.removeCallbacks(watch);
        prefs.edit().remove("lockRun").apply();
        for (View v : pads) v.setVisibility(View.GONE);
        final LockFace f = face;
        f.leave(unlocked, () -> {
            if (face == f && !shown) detach();
        });
    }

    // ---------- azioni ----------

    private final Runnable fallback = () -> hide(false);

    private void unlock(PendingIntent then) {
        if (preview) {
            hide(true);
            return;
        }
        UnlockActivity.next = then;
        try {
            srv.startActivity(new Intent(srv, UnlockActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION));
            // se per qualche motivo non si apre, resta comunque la schermata di Android
            ui.postDelayed(fallback, 900);
        } catch (Exception e) {
            hide(false);
        }
    }

    private void camera() {
        boolean lock = !preview;
        hide(false);
        try {
            srv.startActivity(new Intent(lock ? MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE : MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception ignored) {
        }
    }
}
