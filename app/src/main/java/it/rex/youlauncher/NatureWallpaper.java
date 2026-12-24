package it.rex.youlauncher;

import android.content.SharedPreferences;
import android.graphics.Bitmap;

/** Mare, Foglie, Nastri e Radura animati (vedi NatureScene). La scelta salvata contiene anche la variante. */
public class NatureWallpaper extends CanvasWallpaper {
    static final String PREF = "natStyle";

    static int seed(SharedPreferences p) {
        return NatureScene.colors(Math.max(0, p.getInt(PREF, 0)), CatScene.now())[0];
    }

    static Bitmap still(int scene, int w, int h) {
        return still(new NatureScene(scene), w, h, 40f);
    }

    static String name(int scene) {
        return NatureScene.NAMES[scene % NatureScene.KINDS];
    }

    @Override
    String pref() {
        return PREF;
    }

    @Override
    int scenes() {
        return Integer.MAX_VALUE;
    }

    @Override
    Scene open(int scene) {
        return new NatureScene(scene);
    }

    @Override
    android.app.WallpaperColors colors(int scene) {
        float hour = CatScene.now();
        return declare(NatureScene.colors(scene, hour), NatureScene.bright(scene, hour));
    }
}
