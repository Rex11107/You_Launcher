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
 * Sfondi animati "gatto alla finestra" (vedi CatScene): seguono l'ora vera, alba e tramonto compresi.
 * Come gli altri sfondi: fermo quando non si vede, in pausa mentre si tocca la home, 15 fotogrammi al secondo, 30 mentre il gatto fa un gesto.
 */
public class CatWallpaper extends WallpaperService {
    static final String PREF = "catStyle";
    static final String[] FILES = {"catcountry", "catcity"};
    static final String[] NAMES = {"Gatto in campagna", "Gatto in città"};
    private static final int FPS = 15, FPS_BUSY = 30;
    private static final float SCALE = 0.8f;
    /** Colori dichiarati ad Android per momento della giornata (notte, alba, giorno, tramonto). */
    private static final int[][] SEEDS = {{0xFF6A68B4, 0xFFC27A6B, 0xFF6F8F72, 0xFFCF8A62}, {0xFF6A68B4, 0xFFC27A6B, 0xFF6C909A, 0xFFCF8A62}};

    static int scene(SharedPreferences p) {
        return Math.max(0, Math.min(FILES.length - 1, p.getInt(PREF, 0)));
    }

    static int seed(int scene) {
        return SEEDS[scene][CatScene.phase(CatScene.now())];
    }

    /** Fotogramma fisso con la luce di adesso. */
    static Bitmap still(int scene, int w, int h) {
        try {
            Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            CatScene s = new CatScene(scene);
            s.draw(new Canvas(b), w, h, CatScene.now(), 21f, 0f);
            s.release();
            return b;
        } catch (Throwable e) {
            return null;
        }
    }

    @Override
    public Engine onCreateEngine() {
        return new CatEngine();
    }

    private final class CatEngine extends Engine implements SharedPreferences.OnSharedPreferenceChangeListener {
        private HandlerThread thread;
        private Handler bg;
        private SharedPreferences prefs;
        private Choreographer choreo;
        private volatile boolean visible, taps = true;
        private volatile int scene;
        private volatile float shift;
        private boolean ready;                 // superficie disponibile (solo sul thread del disegno)
        private CatScene art;
        private int artScene = -1, w = 1, h = 1, vsyncs, step = 4, fails;
        private float shown, clock, pokeAt = -100f;
        private long lastNs;
        private int phase = -1;
        private final LiveScreen screen = new LiveScreen();
        private final Runnable frame = this::drawFrame;
        private final Choreographer.FrameCallback vsync = new Choreographer.FrameCallback() {
            @Override
            public void doFrame(long t) {
                if (!visible) return;
                if (++vsyncs >= step) drawFrame();
                else choreo.postFrameCallback(this);
            }
        };

        @Override
        public void onCreate(SurfaceHolder holder) {
            super.onCreate(holder);
            prefs = getSharedPreferences("dot", MODE_PRIVATE);
            prefs.registerOnSharedPreferenceChangeListener(this);
            scene = LiveScreen.scene(prefs, PREF, this, FILES.length);
            taps = prefs.getBoolean("wallRipple", true);
            setOffsetNotificationsEnabled(true);
            applySize(holder);
            thread = new HandlerThread("dot-cat", Process.THREAD_PRIORITY_BACKGROUND);
            thread.start();
            bg = new Handler(thread.getLooper());
            bg.post(() -> choreo = Choreographer.getInstance());
        }

        private void applySize(SurfaceHolder holder) {
            try {
                DisplayMetrics m = new DisplayMetrics();
                ((android.view.WindowManager) getSystemService(WINDOW_SERVICE)).getDefaultDisplay().getRealMetrics(m);
                float s = SCALE * (ShaderWallpaper.lowEnd(CatWallpaper.this) ? 0.75f : 1f);
                holder.setFixedSize(Math.max(1, Math.round(m.widthPixels * s)), Math.max(1, Math.round(m.heightPixels * s)));
            } catch (Exception ignored) {
            }
        }

        @Override
        public void onSharedPreferenceChanged(SharedPreferences p, String key) {
            if (key != null && key.startsWith(PREF)) {
                int s = LiveScreen.scene(p, PREF, this, FILES.length);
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
            if (prefs != null) onSharedPreferenceChanged(prefs, PREF);
        }

        @Override
        public android.app.WallpaperColors onComputeColors() {
            if (android.os.Build.VERSION.SDK_INT < 27) return null;
            android.graphics.Color a = android.graphics.Color.valueOf(seed(scene)),
                    b = android.graphics.Color.valueOf(0xFF5A4448), d = android.graphics.Color.valueOf(0xFFC27A6B);
            return android.os.Build.VERSION.SDK_INT >= 31
                    ? new android.app.WallpaperColors(a, b, d, android.app.WallpaperColors.HINT_SUPPORTS_DARK_THEME)
                    : new android.app.WallpaperColors(a, b, d);
        }

        /** Un tocco sullo sfondo è una carezza. */
        @Override
        public android.os.Bundle onCommand(String action, int x, int y, int z, android.os.Bundle extras, boolean result) {
            if (taps && android.app.WallpaperManager.COMMAND_TAP.equals(action)) bg.post(() -> {
                pokeAt = clock;
                if (art != null) art.poke(clock);
                drawFrame();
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
                drawFrame();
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
            ShaderWallpaper.readRefresh(CatWallpaper.this);
            bg.post(() -> {
                lastNs = 0;
                drawFrame();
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

        private void drawFrame() {
            if (choreo != null) choreo.removeFrameCallback(vsync);
            bg.removeCallbacks(frame);
            if (!visible || !ready) return;
            boolean poked = clock - pokeAt < 2.6f;
            long wait = screen.quiet(CatWallpaper.this, this);
            if (wait > 0 && !poked) {
                lastNs = 0;
                bg.postDelayed(frame, wait + 16);
                return;
            }
            if (artScene != scene) {
                if (art != null) art.release();
                art = new CatScene(scene);
                artScene = scene;
            }
            long now = System.nanoTime();
            if (lastNs != 0) clock += Math.min(0.15f, (now - lastNs) / 1e9f);
            lastNs = now;
            if (clock > 7200f) {
                clock = 0f;
                pokeAt = -100f;
                art.poke(-100f);
            }
            shown += (shift - shown) * 0.25f;
            if (Math.abs(shift - shown) < 0.002f) shown = shift;
            SurfaceHolder holder = getSurfaceHolder();
            Canvas c = null;
            try {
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
            step = ShaderWallpaper.vsyncStep(CatWallpaper.this, art.lively() ? FPS_BUSY : FPS);
            vsyncs = 0;
            if (choreo != null && fails == 0) choreo.postFrameCallback(vsync);
            else bg.postDelayed(frame, fails > 3 ? 1000 : 1000 / FPS);
        }
    }

    /** Anteprima nella pagina Sfondi: una giornata intera in poco più di un minuto. */
    static final class Preview extends android.view.View {
        private final CatScene art;
        private final long start = android.os.SystemClock.uptimeMillis();
        private final float from = CatScene.now();
        boolean running = true;

        Preview(Context c, int scene) {
            super(c);
            art = new CatScene(scene);
            art.stepMin = 3f;
        }

        @Override
        protected void onDraw(Canvas c) {
            float t = (android.os.SystemClock.uptimeMillis() - start) / 1000f;
            art.draw(c, getWidth(), getHeight(), (from + t * 24f / 72f) % 24f, t + 5f, 0f);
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
