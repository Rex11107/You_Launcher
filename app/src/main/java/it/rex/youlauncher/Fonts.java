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
        if (file.startsWith("@")) {
            custom = face(c, file.substring(1)); // uno dei caratteri dell'app
            return;
        }
        try {
            java.io.File f = new java.io.File(c.getFilesDir(), "fonts/" + file);
            if (f.exists()) custom = Typeface.createFromFile(f);
        } catch (Exception ignored) {
            custom = null;
        }
    }

    /** Caratteri da scegliere: i primi sono del telefono, gli altri stanno nell'app (assets/fonts, licenza OFL). */
    static final String[] KEYS = {"thin", "bold", "condensed", "serif", "mono", "tall", "retro", "elegant", "tech", "round", "hand", "future"};

    static String name(String key) {
        switch (key) {
            case "thin": return T.t("Sottile");
            case "bold": return T.t("Grassetto");
            case "condensed": return T.t("Stretto");
            case "serif": return T.t("Con grazie");
            case "mono": return T.t("Macchina da scrivere");
            case "tall": return T.t("Alto");
            case "retro": return T.t("Rétro");
            case "elegant": return T.t("Elegante");
            case "tech": return T.t("Tecnico");
            case "round": return T.t("Tondo");
            case "hand": return T.t("A mano");
            case "future": return T.t("Futuro");
            case "system": return T.t("Del telefono");
            default: return T.t("Come il tema");
        }
    }

    private static final java.util.Map<String, Typeface> faces = new java.util.HashMap<>();

    /** Il carattere con quel nome, o null se non c'è (allora vale quello del tema). */
    static synchronized Typeface face(Context c, String key) {
        if (key == null || key.isEmpty()) return null;
        Typeface f = faces.get(key);
        if (f != null) return f;
        init(c);
        try {
            switch (key) {
                case "system": f = regular; break;
                case "thin": f = weight(light, 200); break;
                case "bold": f = Build.VERSION.SDK_INT >= 28 ? weight(medium, 800) : Typeface.DEFAULT_BOLD; break;
                case "condensed": f = Typeface.create("sans-serif-condensed", Typeface.NORMAL); break;
                case "serif": f = Typeface.SERIF; break;
                case "mono": f = Typeface.MONOSPACE; break;
                default:
                    if (java.util.Arrays.asList(KEYS).contains(key)) {
                        f = Typeface.createFromAsset(c.getAssets(), "fonts/You-" + key + ".ttf");
                    }
            }
        } catch (Exception ignored) {
        }
        if (f != null) faces.put(key, f);
        return f;
    }

    /** Lo stesso carattere più grosso o più sottile, dove il telefono lo permette. */
    static Typeface heavier(Typeface f, boolean heavy) {
        if (Build.VERSION.SDK_INT >= 28) return Typeface.create(f, heavy ? 800 : 200, false);
        return Typeface.create(f, heavy ? Typeface.BOLD : Typeface.NORMAL);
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
