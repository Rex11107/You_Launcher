package it.rex.youlauncher;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Process;
import android.service.wallpaper.WallpaperService;
import android.util.DisplayMetrics;
import android.view.Choreographer;
import android.view.SurfaceHolder;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Motore degli sfondi animati disegnati con forme (gatto alla finestra, natura): fermo quando non si vede, in pausa
 * mentre si tocca la home, a tempo con lo schermo. Le scene sanno solo disegnarsi.
 */
abstract class CanvasWallpaper extends WallpaperService {
    interface Scene {
        /** hour: ora del giorno; t: secondi di animazione; shift: pagina della home, da -1 a 1. */
        void draw(Canvas c, int w, int h, float hour, float t, float shift);

        /** Fotogrammi al secondo che servono adesso. */
        int fps();

        /** Lo sfondo è tornato visibile. */
        void wake(float t);

        /** Un tocco sullo sfondo. */
        void poke(float t);

        void release();
    }

    /** Preferenza con la scena scelta. */
    abstract String pref();

    /** Quante scene ci sono (la scelta salvata resta sotto questo numero). */
    abstract int scenes();

    abstract Scene open(int scene);

    abstract android.app.WallpaperColors colors(int scene);

    /** Principale, secondario, terzo; dark = va bene il testo scuro sopra. Da Android 8.1. */
    static android.app.WallpaperColors declare(int[] c, boolean dark) {
        android.graphics.Color a = android.graphics.Color.valueOf(c[0]), b = android.graphics.Color.valueOf(c[1]), d = android.graphics.Color.valueOf(c[2]);
        return android.os.Build.VERSION.SDK_INT >= 31
                ? new android.app.WallpaperColors(a, b, d, dark ? android.app.WallpaperColors.HINT_SUPPORTS_DARK_TEXT : android.app.WallpaperColors.HINT_SUPPORTS_DARK_THEME)
                : new android.app.WallpaperColors(a, b, d);
    }

    /** Fotogramma fisso di una scena con la luce di adesso. */
    static Bitmap still(Scene s, int w, int h, float t) {
        try {
            Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            s.draw(new Canvas(b), w, h, CatScene.now(), t, 0f);
            s.release();
            return b;
        } catch (Throwable e) {
            return null;
        }
    }

    @Override
    public Engine onCreateEngine() {
        return new CanvasEngine();
    }

    private final class CanvasEngine extends Engine implements SharedPreferences.OnSharedPreferenceChangeListener {
        private HandlerThread thread;
        private Handler bg;
        private SharedPreferences prefs;
        private Choreographer choreo;
        private volatile boolean visible, taps = true;
        private volatile int scene;
        private volatile float shift;
        private boolean ready;                 // superficie disponibile (solo sul thread del disegno)
        private Scene art;
        private int artScene = -1, w = 1, h = 1, fails, hint;
        private float shown, clock, pokeAt = -100f;
        private long lastNs;
        private final Cadence pace = new Cadence();
        private float cost;                    // millisecondi di un fotogramma, in media
        private int frames;
        private boolean slow;
        private int phase = -1;
        private final LiveScreen screen = new LiveScreen();
        private final Runnable frame = () -> drawFrame(System.nanoTime());
        private final Choreographer.FrameCallback vsync = new Choreographer.FrameCallback() {
            @Override
            public void doFrame(long t) {
                if (!visible) return;
                if (pace.due(t, fps())) drawFrame(t);
                else choreo.postFrameCallback(this);
            }
        };

        @Override
        public void onCreate(SurfaceHolder holder) {
            super.onCreate(holder);
            LiveSaver.start(CanvasWallpaper.this);
            prefs = getSharedPreferences("dot", MODE_PRIVATE);
            prefs.registerOnSharedPreferenceChangeListener(this);
            scene = LiveScreen.scene(prefs, pref(), this, scenes());
            taps = prefs.getBoolean("wallRipple", true);
            setOffsetNotificationsEnabled(true);
            applySize(holder);
            thread = new HandlerThread("dot-canvas", Process.THREAD_PRIORITY_DEFAULT);      // in "background" finirebbe sui processori lenti: scatti
            thread.start();
            bg = new Handler(thread.getLooper());
            bg.post(() -> choreo = Choreographer.getInstance());
        }

        private void applySize(SurfaceHolder holder) {
            try {
                DisplayMetrics m = new DisplayMetrics();
                ((android.view.WindowManager) getSystemService(WINDOW_SERVICE)).getDefaultDisplay().getRealMetrics(m);
                float s = 0.8f * (ShaderWallpaper.lowEnd(CanvasWallpaper.this) ? 0.75f : 1f);
                holder.setFixedSize(Math.max(1, Math.round(m.widthPixels * s)), Math.max(1, Math.round(m.heightPixels * s)));
            } catch (Exception ignored) {
            }
        }

        @Override
        public void onSharedPreferenceChanged(SharedPreferences p, String key) {
            if (key != null && key.startsWith(pref())) {
                int s = LiveScreen.scene(p, pref(), this, scenes());
                if (s == scene) return;
                scene = s;
                if (android.os.Build.VERSION.SDK_INT >= 27) notifyColorsChanged();
                bg.post(frame);
            } else if ("wallRipple".equals(key)) {
                taps = p.getBoolean("wallRipple", true);
            }
        }

        /** Android ha spostato lo sfondo tra home e schermata di blocco: cambia la scena da mostrare. */
        @Override
        public void onWallpaperFlagsChanged(int which) {
            super.onWallpaperFlagsChanged(which);
            if (prefs != null) onSharedPreferenceChanged(prefs, pref());
        }

        @Override
        public android.app.WallpaperColors onComputeColors() {
            if (android.os.Build.VERSION.SDK_INT < 27) return null;
            return colors(scene);
        }

        /** Un tocco sullo sfondo: una carezza al gatto, una folata di vento. */
        @Override
        public android.os.Bundle onCommand(String action, int x, int y, int z, android.os.Bundle extras, boolean result) {
            if (taps && android.app.WallpaperManager.COMMAND_TAP.equals(action)) bg.post(() -> {
                pokeAt = clock;
                if (art != null) art.poke(clock);
                drawFrame(System.nanoTime());
            });
            return null;
        }

        @Override
        public void onSurfaceChanged(SurfaceHolder holder, int format, int width, int height) {
            super.onSurfaceChanged(holder, format, width, height);
            bg.post(() -> {
                w = width;
                h = height;
                ready = true;
                hint = 0;
                drawFrame(System.nanoTime());
            });
        }

        @Override
        public void onSurfaceDestroyed(SurfaceHolder holder) {
            visible = false;
            CountDownLatch done = new CountDownLatch(1);
            bg.post(() -> {
                ready = false;
                bg.removeCallbacks(frame);
                if (choreo != null) choreo.removeFrameCallback(vsync);
                done.countDown();
            });
            try {
                done.await(1, TimeUnit.SECONDS);
            } catch (InterruptedException ignored) {
            }
            super.onSurfaceDestroyed(holder);
        }

        @Override
        public void onVisibilityChanged(boolean v) {
            visible = v;
            bg.removeCallbacks(frame);
            if (!v) return;
            LiveSaver.check(CanvasWallpaper.this);
            bg.post(() -> {
                slow = false;
                frames = 0;
                cost = 0;
                lastNs = 0;
                pace.reset();
                if (art != null) art.wake(clock);
                drawFrame(System.nanoTime());
            });
        }

        @Override
        public void onOffsetsChanged(float xOff, float yOff, float xStep, float yStep, int xPx, int yPx) {
            shift = (xOff - 0.5f) * 2f;
        }

        @Override
        public void onDestroy() {
            super.onDestroy();
            prefs.unregisterOnSharedPreferenceChangeListener(this);
            bg.post(() -> {
                if (art != null) art.release();
                art = null;
                thread.quitSafely();
            });
        }

        /** Fluido di norma; più leggero a risparmio (vedi LiveSaver), su telefoni lenti e mentre si tocca la home. */
        private int fps() {
            int f = art == null ? 30 : art.fps();
            if (ShaderWallpaper.lowEnd(CanvasWallpaper.this)) f = Math.max(10, f / 3);
            else if (slow || LiveQuiet.touching()) f = Math.min(30, f);
            return Math.min(f, LiveSaver.limit(art == null ? 30 : art.fps()));
        }

        /** Dice allo schermo a che ritmo si muove lo sfondo, così sceglie una frequenza che va d'accordo. */
        private void hint(android.view.Surface s, int fps) {
            if (fps == hint || android.os.Build.VERSION.SDK_INT < 30) return;
            hint = fps;
            android.util.Log.i("YouSfondo", "fotogrammi al secondo: " + fps);
            try {
                s.setFrameRate(fps, android.view.Surface.FRAME_RATE_COMPATIBILITY_DEFAULT);
            } catch (Exception ignored) {
            }
        }

        private void drawFrame(long now) {
            if (choreo != null) choreo.removeFrameCallback(vsync);
            bg.removeCallbacks(frame);
            if (!visible || !ready) return;
            boolean poked = clock - pokeAt < 2.6f;
            long wait = screen.quiet(CanvasWallpaper.this, this);
            boolean glide = LiveQuiet.touching() && !ShaderWallpaper.lowEnd(CanvasWallpaper.this);    // fermarsi a ogni tocco si vede
            if (wait > 0 && !poked && !glide) {
                lastNs = 0;
                bg.postDelayed(frame, wait + 16);
                return;
            }
            if (artScene != scene) {
                if (art != null) art.release();
                art = open(scene);
                artScene = scene;
                frames = 0;
                slow = false;
                art.wake(clock);
            }
            // si usa l'istante dello schermo, non quello del processore: il movimento resta regolare anche se si disegna in ritardo
            float dt = lastNs == 0 ? 0 : Math.max(0, Math.min(0.15f, (now - lastNs) / 1e9f));
            clock += dt;
            lastNs = now;
            if (clock > 7200f) {
                clock = 0f;
                pokeAt = -100f;
                art.poke(-100f);
                art.wake(-100f);
            }
            shown += (shift - shown) * (1 - (float) Math.exp(-dt * 6f));
            if (Math.abs(shift - shown) < 0.002f) shown = shift;
            SurfaceHolder holder = getSurfaceHolder();
            Canvas c = null;
            int fps = fps();
            long begin = System.nanoTime();
            try {
                if (!LiveQuiet.touching()) hint(holder.getSurface(), fps);
                c = holder.getSurface().lockHardwareCanvas();
                art.draw(c, w, h, CatScene.now(), clock, shown);
                fails = 0;
            } catch (Exception e) {
                fails++;
            } finally {
                if (c != null) try {
                    holder.getSurface().unlockCanvasAndPost(c);
                } catch (Exception ignored) {
                }
            }
            // all'alba, di giorno, al tramonto e di notte il launcher cambia colori insieme al cielo
            int ph = CatScene.phase(CatScene.now());
            if (ph != phase) {
                if (phase >= 0 && android.os.Build.VERSION.SDK_INT >= 27) notifyColorsChanged();
                phase = ph;
            }
            // i primi fotogrammi preparano le immagini: contano quelli dopo
            if (++frames > 20) cost += ((System.nanoTime() - begin) / 1e6f - cost) * 0.05f;
            if (frames > 80 && cost > 11f) slow = true;
            pace.drew(now);
            if (choreo != null && fails == 0) choreo.postFrameCallback(vsync);
            else bg.postDelayed(frame, fails > 3 ? 1000 : 66);
        }
    }

    /** Anteprima nella pagina Sfondi: una giornata intera in poco più di un minuto. */
    static final class Preview extends android.view.View {
        private final Scene art;
        private final float speed;
        private final long start = android.os.SystemClock.uptimeMillis();
        private final float from = CatScene.now();
        boolean running = true;

        /** day: la giornata scorre veloce; altrimenti la luce resta quella di adesso. */
        Preview(Context c, Scene scene, boolean day) {
            super(c);
            art = scene;
            speed = day ? 24f / 72f : 0f;
        }

        @Override
        protected void onDraw(Canvas c) {
            float t = (android.os.SystemClock.uptimeMillis() - start) / 1000f;
            art.draw(c, getWidth(), getHeight(), (from + t * speed) % 24f, t + 5f, 0f);
            if (running) postInvalidateOnAnimation();
        }

        void setRunning(boolean on) {
            running = on;
            if (on) invalidate();
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            running = false;
            art.release();
        }
    }
}
