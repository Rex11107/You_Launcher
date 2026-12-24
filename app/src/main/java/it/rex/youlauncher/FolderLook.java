package it.rex.youlauncher;

import org.json.JSONObject;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Aspetto di un contenitore di app (nel cassetto o sulla home): forma, colore, cosa mostra da chiuso,
 * misura, modo di aprirsi e ordine delle app. Ogni contenitore può avere le sue scelte; quelle che mancano
 * vengono dall'aspetto generale ({@link #base}).
 */
final class FolderLook {
    // cosa mostra da chiuso
    static final int GRID = 0, NINE = 1, FAN = 2, FIRST = 3, SYMBOL = 4;
    // colore
    static final int TONAL = 0, PRIMARY = 1, SECONDARY = 2, TERTIARY = 3, CLEAR = 4, OUTLINE = 5, ACCENT = 6;
    // misura nel cassetto
    static final int NORMAL = 0, BIG = 1, BAND = 2;
    // apertura
    static final int CENTER = 0, BOTTOM = 1, FULL = 2;
    // ordine delle app
    static final int AUTO = 0, HAND = 1, USED = 2;

    static final String VIEW = "fv", SHAPE = "fs", TINT = "ft", SIZE = "fz", OPEN = "fo", ORDER = "fr", ICON = "fi";
    static final String[] KEYS = {VIEW, SHAPE, TINT, SIZE, OPEN, ORDER, ICON};

    /** Aspetto generale, dalle impostazioni. */
    static JSONObject base = new JSONObject();

    final int view, shape, tint, size, open, order;
    final String icon;

    private FolderLook(JSONObject o) {
        view = in(o, VIEW, GRID, 0, SYMBOL);
        shape = in(o, SHAPE, Shapes.AUTO, Shapes.AUTO, Shapes.COUNT - 1);
        tint = in(o, TINT, TONAL, 0, ACCENT);
        size = in(o, SIZE, NORMAL, 0, BAND);
        open = in(o, OPEN, CENTER, 0, FULL);
        order = in(o, ORDER, AUTO, 0, USED);
        icon = o.optString(ICON, base.optString(ICON, "star"));
    }

    private static int in(JSONObject o, String k, int def, int min, int max) {
        return Math.max(min, Math.min(max, o.optInt(k, base.optInt(k, def))));
    }

    static FolderLook of(JSONObject o) {
        return new FolderLook(o == null ? new JSONObject() : o);
    }

    static FolderLook of(String data) {
        return of(parse(data));
    }

    static JSONObject parse(String data) {
        try {
            return new JSONObject(data == null || data.isEmpty() ? "{}" : data);
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    /** Toglie le scelte proprie: vale di nuovo l'aspetto generale. */
    static void clear(JSONObject o) {
        for (String k : KEYS) o.remove(k);
    }

    static boolean own(JSONObject o) {
        for (String k : KEYS) if (o.has(k)) return true;
        return false;
    }

    /** Colore pieno del fondo; 0 = nessuno. */
    int color(Theme th) {
        switch (tint) {
            case PRIMARY: return th.palette.tone(Palette.A1, th.light ? 85 : 30);
            case SECONDARY: return th.palette.tone(Palette.A2, th.light ? 85 : 30);
            case TERTIARY: return th.palette.tone(Palette.A3, th.light ? 85 : 30);
            case ACCENT: return 0xFF000000 | th.accent;
            case CLEAR: case OUTLINE: return 0;
            // un gradino sopra le schede del cassetto: così il contenitore si stacca sempre dal fondo
            default: return th.palette.tone(Palette.N2, th.light ? 84 : 30);
        }
    }

    /** Colore di simboli e numeri sul fondo. */
    int ink(Theme th) {
        switch (tint) {
            case PRIMARY: return th.palette.tone(Palette.A1, th.light ? 20 : 90);
            case SECONDARY: return th.palette.tone(Palette.A2, th.light ? 20 : 90);
            case TERTIARY: return th.palette.tone(Palette.A3, th.light ? 20 : 90);
            case ACCENT: return th.onAccent;
            default: return th.accent;
        }
    }

    /** Fondo della scheda aperta: la stessa tinta, più calma. */
    int sheet(Theme th) {
        int fam = tint == PRIMARY || tint == ACCENT ? Palette.A1 : tint == SECONDARY ? Palette.A2 : tint == TERTIARY ? Palette.A3 : -1;
        return fam < 0 ? 0xFF000000 | th.surfaceHigh : th.palette.tone(fam, th.light ? 94 : 16);
    }

    static String[] viewNames() {
        return new String[]{T.t("Quattro app"), T.t("Nove app"), T.t("Ventaglio"), T.t("Una in evidenza"), T.t("Simbolo")};
    }

    /** Le app nell'ordine scelto. free = l'ordine salvato è già quello deciso dall'utente. */
    List<String> sorted(List<String> keys, boolean free, Sections.LabelSource labels) {
        List<String> out = new ArrayList<>(keys);
        if (order == HAND || order == AUTO && free) return out;
        final Collator col = Collator.getInstance(T.loc());
        Collections.sort(out, (x, y) -> col.compare(labels.labelFor(x), labels.labelFor(y)));
        if (order == USED) Collections.sort(out, (x, y) -> Integer.compare(Freq.score(y), Freq.score(x)));
        return out;
    }
}
