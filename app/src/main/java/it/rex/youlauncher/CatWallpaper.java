package it.rex.youlauncher;

import android.content.SharedPreferences;
import android.graphics.Bitmap;

/** Sfondi animati "gatto alla finestra" (vedi CatScene): seguono l'ora vera, alba e tramonto compresi. */
public class CatWallpaper extends CanvasWallpaper {
    static final String PREF = "catStyle";
    static final String[] FILES = {"catcountry", "catcity"};
    static final String[] NAMES = {"Gatto in campagna", "Gatto in città"};
    /** Colori dichiarati ad Android per momento della giornata (notte, alba, giorno, tramonto). */
    private static final int[][] SEEDS = {{0xFF6A68B4, 0xFFC27A6B, 0xFF6F8F72, 0xFFCF8A62}, {0xFF6A68B4, 0xFFC27A6B, 0xFF6C909A, 0xFFCF8A62}};

    static int scene(SharedPreferences p) {
        return Math.max(0, Math.min(FILES.length - 1, p.getInt(PREF, 0)));
    }

    static int seed(int scene) {
        return SEEDS[scene][CatScene.phase(CatScene.now())];
    }

    static Bitmap still(int scene, int w, int h) {
        return still(new CatScene(scene), w, h, 21f);
    }

    @Override
    String pref() {
        return PREF;
    }

    @Override
    int scenes() {
        return FILES.length;
    }

    @Override
    Scene open(int scene) {
        return new CatScene(scene);
    }

    @Override
    android.app.WallpaperColors colors(int scene) {
        return declare(new int[]{seed(scene), 0xFF5A4448, 0xFFC27A6B}, false);
    }
}
