package it.rex.youlauncher;

import android.accessibilityservice.AccessibilityService;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.ActivityOptions;
import android.app.KeyguardManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.MediaStore;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;

/**
 * Copertina della schermata di blocco. È una schermata che Android mostra sopra il blocco (showWhenLocked):
 * quella originale resta chiusa sotto, non si vede e non riceve tocchi. Non sblocca nulla da sola: PIN e volto
 * li chiede Android quando si scorre in su, e il sensore d'impronta sotto lo schermo continua ad ascoltare.
 * Chiamate, sveglie e menu di spegnimento compaiono sopra come sempre.
 */
public class LockActivity extends Activity implements LockFace.Host {
    static LockActivity now;
    /** Lo schermo si spegne dopo questo tempo senza tocchi, come sulla schermata di Android. */
    private static final int IDLE = 15000;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private KeyguardManager km;
    private LockFace face;
    private boolean preview, resumed, leaving, asking, entered;
    /** Notifica da aprire appena il telefono è sbloccato, in qualunque modo lo sia. */
    private PendingIntent next;

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("dot", MODE_PRIVATE);
        km = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        begin();
        IntentFilter f = new IntentFilter(Intent.ACTION_TIME_TICK);
        f.addAction(Intent.ACTION_USER_PRESENT);
        f.addAction(Intent.ACTION_BATTERY_CHANGED);
        f.addAction(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_SCREEN_ON);
        registerReceiver(events, f);
    }

    /** Si riapre a ogni spegnimento: la schermata è una sola, ma le impostazioni possono essere cambiate. */
    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        ui.removeCallbacksAndMessages(null);
        begin();
    }

    private void begin() {
        leaving = asking = entered = false;
        next = null;
        preview = getIntent().getBooleanExtra("preview", false);
        if (Build.VERSION.SDK_INT >= 27) setShowWhenLocked(!preview);
        else if (!preview) getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED);
        if (!preview) {
            now = this;
            prefs.edit().putBoolean("lockRun", true).commit();
        }
        build();
    }

    private void build() {
        if (face != null) face.rest();
        face = new LockFace(this, prefs, this);
        face.adjust = getIntent().getBooleanExtra("adjust", false);
        setContentView(face);
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        if (Build.VERSION.SDK_INT >= 28) lp.layoutInDisplayCutoutMode = Build.VERSION.SDK_INT >= 30
                ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        if (Build.VERSION.SDK_INT >= 31) {
            // sfoca lo sfondo del telefono: dietro non c'è altro
            if (face.blur) lp.flags |= WindowManager.LayoutParams.FLAG_BLUR_BEHIND;
            else lp.flags &= ~WindowManager.LayoutParams.FLAG_BLUR_BEHIND;
            lp.setBlurBehindRadius(face.blur ? 110 : 0);
        }
        getWindow().setAttributes(lp);
        bars();
    }

    @SuppressWarnings("deprecation")
    private void bars() {
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                // con le barre nascoste il gesto dal fondo arriva a noi e non riporta alla home
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                c.hide(WindowInsets.Type.systemBars());
            }
        } else getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    private final BroadcastReceiver events = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_USER_PRESENT.equals(i.getAction())) {
                if (!preview) exit();
            } else if (Intent.ACTION_SCREEN_ON.equals(i.getAction())) {
                if (resumed && !entered) wake();
            } else if (Intent.ACTION_SCREEN_OFF.equals(i.getAction())) {
                if (preview) quit();
                else {
                    asking = entered = false;
                    next = null;
                    if (face != null) face.hideAll();
                }
            } else if (resumed && face != null) face.refresh();
        }
    };

    private boolean awake() {
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        return pm == null || pm.isInteractive();
    }

    // ---------- ciclo di vita ----------

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        if (awake()) wake();
    }

    private void wake() {
        if (!preview && !km.isKeyguardLocked()) {
            // riacceso prima che Android bloccasse, o sbloccato mentre eravamo dietro
            quit();
            return;
        }
        if (!asking) face.enter();
        entered = true;
        face.postDelayed(this::safe, 1000);
        touched();
    }

    @Override
    protected void onPause() {
        super.onPause();
        resumed = false;
        ui.removeCallbacks(idle);
    }

    @Override
    protected void onStop() {
        super.onStop();
        safe();
        if (preview) quit();
        else if (awake() && !km.isKeyguardLocked()) quit();
    }

    @Override
    protected void onDestroy() {
        if (now == this) now = null;
        ui.removeCallbacksAndMessages(null);
        try {
            unregisterReceiver(events);
        } catch (Exception ignored) {
        }
        if (face != null) face.rest();
        super.onDestroy();
    }

    /** È comparsa senza problemi: il freno d'emergenza di LockCover non serve. */
    private void safe() {
        if (!preview) prefs.edit().remove("lockRun").apply();
    }

    @SuppressLint("MissingSuperCall")
    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        if (preview) quit();
    }

    @Override
    public void onWindowFocusChanged(boolean has) {
        super.onWindowFocusChanged(has);
        if (has) {
            bars();
            touched();
        } else ui.removeCallbacks(idle);                    // tendina, PIN o menu davanti: non si spegne sotto le dita
    }

    private final Runnable idle = () -> {
        if (resumed && !preview && hasWindowFocus() && km.isKeyguardLocked() && Build.VERSION.SDK_INT >= 28)
            DotAccessibility.perform(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN);
    };

    private void touched() {
        ui.removeCallbacks(idle);
        if (!preview) ui.postDelayed(idle, IDLE);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent e) {
        touched();
        if (!leaving && face != null) face.touch(e);
        return true;
    }

    // ---------- sblocco ----------

    @Override
    public void unlock(PendingIntent then) {
        next = then;
        if (preview || !km.isKeyguardLocked()) {
            exit();
            return;
        }
        asking = true;
        km.requestDismissKeyguard(this, new KeyguardManager.KeyguardDismissCallback() {
            @Override
            public void onDismissSucceeded() {
                exit();
            }

            @Override
            public void onDismissCancelled() {
                back();
            }

            @Override
            public void onDismissError() {
                back();
            }

            private void back() {
                asking = false;
                next = null;
                if (!leaving && face != null) face.settle();
            }
        });
    }

    /** Il telefono è sbloccato: la copertina si apre verso chi guarda e lascia il posto all'app sotto. */
    private void exit() {
        if (leaving) return;
        leaving = true;
        PendingIntent then = preview ? null : next;
        ui.removeCallbacksAndMessages(null);
        if (then != null) {
            try {
                ActivityOptions o = ActivityOptions.makeBasic();
                if (Build.VERSION.SDK_INT >= 34) o.setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED);
                then.send(this, 0, null, null, null, null, o.toBundle());
            } catch (Exception ignored) {
            }
            quit();
            return;
        }
        if (!resumed || face == null) quit();
        else face.leave(this::quit);
    }

    @SuppressWarnings("deprecation")
    private void quit() {
        leaving = true;
        if (isFinishing()) return;
        finish();
        overridePendingTransition(0, resumed ? android.R.anim.fade_out : 0);
    }

    // ---------- pulsanti ----------

    @Override
    public void camera() {
        try {
            startActivity(new Intent(preview ? MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA : MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE));
        } catch (Exception ignored) {
        }
    }

    @Override
    public void shade() {
        DotAccessibility.perform(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS);
    }

    @Override
    public void done() {
        quit();
    }
}
