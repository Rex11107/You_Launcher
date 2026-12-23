package it.rex.youlauncher;

import android.app.KeyguardManager;
import android.app.WallpaperInfo;
import android.app.WallpaperManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.SystemClock;
import android.service.wallpaper.WallpaperService;

/**
 * Su quale schermata si muove uno sfondo animato. Da Android 14 la home e la schermata di blocco possono avere
 * due sfondi animati separati: ognuno legge la propria scena. Prima di Android 14 lo sfondo è uno solo per tutte e due.
 */
final class LiveScreen {
    /** Suffissi della preferenza: scena della schermata di blocco, e scena mostrata nell'anteprima di Android. */
    static final String LOCK = "Lock", PICK = "Pick";

    private boolean locked;
    private long checked = -10_000;

    /** Vero se questo sfondo serve solo la schermata di blocco. */
    static boolean lockOnly(WallpaperService.Engine e) {
        return Build.VERSION.SDK_INT >= 34 && !e.isPreview() && e.getWallpaperFlags() == WallpaperManager.FLAG_LOCK;
    }

    /** Scena da disegnare per questo sfondo. */
    static int scene(SharedPreferences p, String pref, WallpaperService.Engine e, int count) {
        int s = p.getInt(pref, 0);
        if (e.isPreview()) s = p.getInt(pref + PICK, s);
        else if (lockOnly(e)) s = p.getInt(pref + LOCK, s);
        return Math.max(0, Math.min(count - 1, s));
    }

    /**
     * Millisecondi di pausa chiesti dal launcher (vedi LiveQuiet). Non valgono nell'anteprima e sulla schermata di blocco:
     * lì la home è ferma per forza, e lo sfondo resterebbe immobile.
     */
    long quiet(Context c, WallpaperService.Engine e) {
        long wait = LiveQuiet.remaining();
        if (wait <= 0 || e.isPreview() || lockOnly(e)) return 0;
        long now = SystemClock.uptimeMillis();
        if (now - checked > 400) {
            checked = now;
            KeyguardManager k = c.getSystemService(KeyguardManager.class);
            locked = k != null && k.isKeyguardLocked();
        }
        return locked ? 0 : wait;
    }

    /** Numero dello sfondo proprio della schermata di blocco; negativo se usa lo stesso della home. */
    static int lockId(Context c) {
        try {
            return WallpaperManager.getInstance(c).getWallpaperId(WallpaperManager.FLAG_LOCK);
        } catch (Exception e) {
            return -1;
        }
    }

    /** Vero se la schermata di blocco ha un proprio sfondo animato di questo tipo. */
    static boolean lockUses(Context c, Class<?> svc) {
        if (Build.VERSION.SDK_INT < 34 || lockId(c) < 0) return false;
        try {
            WallpaperInfo i = WallpaperManager.getInstance(c).getWallpaperInfo(WallpaperManager.FLAG_LOCK);
            return i != null && new android.content.ComponentName(c, svc).equals(i.getComponent());
        } catch (Exception e) {
            return false;
        }
    }
}
