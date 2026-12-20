package it.rex.youlauncher;

import android.content.Context;
import android.graphics.Typeface;
import android.os.Build;

/**
 * Caratteri di Material You: quello di sistema del telefono (Google Sans dove c'è, altrimenti Roboto
 * o il sans-serif del produttore), in quattro pesi. Più un carattere scelto dall'utente, se c'è.
 */
final class Fonts {
    static Typeface thin, light, regular, medium, mono;
    /** Carattere scelto dall'utente (file .ttf/.otf copiato nell'app), o null. */
    static Typeface custom;
    private static String customName = "";

    static void loadCustom(Context c, String file) {
        if (file == null) file = "";
        if (file.equals(customName)) return;
        customName = file;
        custom = null;
        if (file.isEmpty()) return;
        try {
            java.io.File f = new java.io.File(c.getFilesDir(), "fonts/" + file);
            if (f.exists()) custom = Typeface.createFromFile(f);
        } catch (Exception ignored) {
            custom = null;
        }
    }

    static void init(Context c) {
        Symbols.init(c);
        if (regular != null) return;
        Typeface title = family("google-sans");
        Typeface text = family("google-sans-text");
        if (text == null) text = title;
        if (title == null) title = Typeface.SANS_SERIF;
        if (text == null) text = Typeface.SANS_SERIF;
        thin = weight(title, 300);
        light = weight(title, 400);
        regular = weight(text, 400);
        medium = weight(title, 500);
        mono = Typeface.MONOSPACE;
    }

    /** La famiglia di sistema con quel nome, o null se il telefono non ce l'ha. */
    private static Typeface family(String name) {
        try {
            Typeface t = Typeface.create(name, Typeface.NORMAL);
            return t == null || t.equals(Typeface.DEFAULT) ? null : t;
        } catch (Exception e) {
            return null;
        }
    }

    private static Typeface weight(Typeface base, int w) {
        if (Build.VERSION.SDK_INT >= 28) return Typeface.create(base, w, false);
        // Android 8: niente pesi liberi, si usano le famiglie di Roboto con il peso nel nome
        if (w >= 500) return Typeface.create("sans-serif-medium", Typeface.NORMAL);
        if (w <= 300) return Typeface.create("sans-serif-light", Typeface.NORMAL);
        return base;
    }

    private Fonts() {}
}
