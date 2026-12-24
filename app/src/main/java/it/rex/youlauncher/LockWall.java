package it.rex.youlauncher;

import android.app.WallpaperInfo;
import android.app.WallpaperManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/**
 * Lo sfondo del telefono per la copertina del blocco. Android non lascia leggere lo sfondo alle app: si usa la copia
 * tenuta da parte quando lo si applica dal launcher, o un fotogramma della scena se è uno dei nostri sfondi animati.
 */
final class LockWall {
    private static Bitmap kept;
    private static String keptId = "";

    /** Null se lo sfondo l'ha messo un'altra app: allora la copertina usa i colori del tema. */
    static Bitmap get(Context c, SharedPreferences p, boolean blurred) {
        String live = scene(c, p);
        String id = (live == null ? "s" + p.getInt("blurWallId", 0) : live) + blurred;
        if (kept != null && id.equals(keptId)) return kept;
        Bitmap b = null;
        try {
            if (live != null && live.startsWith("nat")) {
                b = NatureWallpaper.still(Integer.parseInt(live.substring(3, live.indexOf('@'))), 540, 1212);
                if (b != null && blurred) b = Glass.blur(b);
            } else if (live != null) {
                try (InputStream in = c.getAssets().open(live)) {
                    b = BitmapFactory.decodeStream(in);
                }
                if (b != null && blurred) b = Glass.blur(b);
            } else {
                Bitmap soft = Glass.get(c);                       // valida solo se lo sfondo è ancora quello
                File f = new File(c.getFilesDir(), "wall_lock.jpg");
                if (soft != null && !blurred && f.exists() && p.getInt("lockWallId", -1) == p.getInt("blurWallId", -2)) b = BitmapFactory.decodeFile(f.getPath());
                if (b == null) b = soft;
            }
        } catch (Exception | OutOfMemoryError e) {
            b = null;
        }
        kept = b;
        keptId = id;
        return b;
    }

    /** Fotogramma del nostro sfondo animato in uso sul blocco, o null. */
    private static String scene(Context c, SharedPreferences p) {
        try {
            WallpaperManager m = WallpaperManager.getInstance(c);
            boolean own = LiveScreen.lockId(c) >= 0;
            WallpaperInfo i = own && android.os.Build.VERSION.SDK_INT >= 34 ? m.getWallpaperInfo(WallpaperManager.FLAG_LOCK) : m.getWallpaperInfo();
            if (i == null || !i.getPackageName().equals(c.getPackageName())) return null;
            if (i.getServiceName().equals(NatureWallpaper.class.getName())) {
                int n = Math.max(0, own ? p.getInt(NatureWallpaper.PREF + LiveScreen.LOCK, p.getInt(NatureWallpaper.PREF, 0)) : p.getInt(NatureWallpaper.PREF, 0));
                // il mare cambia con l'ora: ogni quarto d'ora un fotogramma nuovo
                return "nat" + n + "@" + (n % NatureScene.KINDS == NatureScene.SEA ? (int) (CatScene.now() * 4) : 0);
            }
            boolean cat = i.getServiceName().equals(CatWallpaper.class.getName());
            String pref = cat ? CatWallpaper.PREF : ShaderWallpaper.PREF;
            String[] files = cat ? CatWallpaper.FILES : ShaderWallpaper.FILES;
            int s = p.getInt(pref, 0);
            if (own) s = p.getInt(pref + LiveScreen.LOCK, s);
            return "live/" + files[Math.max(0, Math.min(files.length - 1, s))] + ".jpg";
        } catch (Exception e) {
            return null;
        }
    }

    /** Copia nitida dello sfondo appena applicato, larga al massimo come lo schermo. */
    static void save(Context c, Bitmap full, int id) {
        try {
            if (full.getWidth() < 600) return;                    // è già solo un'anteprima
            float k = Math.min(1f, 1080f / full.getWidth());
            Bitmap b = k < 1 ? Bitmap.createScaledBitmap(full, Math.round(full.getWidth() * k), Math.round(full.getHeight() * k), true) : full;
            try (FileOutputStream out = new FileOutputStream(new File(c.getFilesDir(), "wall_lock.jpg"))) {
                b.compress(Bitmap.CompressFormat.JPEG, 90, out);
            }
            c.getSharedPreferences("dot", Context.MODE_PRIVATE).edit().putInt("lockWallId", id).apply();
        } catch (Exception | OutOfMemoryError ignored) {
        }
    }

    private LockWall() {}
}
