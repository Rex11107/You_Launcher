package it.rex.youlauncher;

import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Temi salvati: l'aspetto completo del launcher (colori, materiale, caratteri, icone, forme, schermate) e quello
 * dei singoli widget. Non toccano disposizione, griglia, app, note o altri contenuti.
 */
final class Looks {
    /** Impostazioni che fanno parte di un tema. Una chiave assente nel tema torna al valore di partenza. */
    static final String[] KEYS = {"mode", "accentC", "material", "smoothCorners", "font", "wall", "wallDim", "tiltLight",
            "icons", "iconPack", "iconShape", "iconShapes", "iconScale", "dimIcons", "labels", "labelSize", "labelColor", "indicator",
            "dockBg", "dockAlpha", "dockRadius", "widgetShape", "widgetCatShapes", "widgetFont", "widgetColor", "widgetScale", "widgetLabels",
            "drawerStyle", "drawerBgL", "drawerIcon", "drawerNames", "drawerShape", "drawerGlance", "drawerCards", "drawerSecOpen", "drawerTint", "drawerEnter", "drawerTop", "drawerBar", "drawerBox", "drawerGap", "drawerTopR", "drawerBotR", "drawerFolders", "folderLook", "widgetHue", "widgetSkin", "widgetPress", "panelBgL", "panelCard", "panelRadius", "panelText",
            "badgeStyle", "badgeSize", "badgePos", "badgeColor"};
    /** Aspetto dell'isola: sta a parte, così i temi salvati prima (che non lo dicono) la lasciano com'è. */
    private static List<String> isola() {
        List<String> l = new java.util.ArrayList<>(java.util.Arrays.asList(IsolaView.Look.KEYS));
        l.addAll(java.util.Arrays.asList(IsolaBar.KEYS));
        return l;
    }

    /** I temi pronti non toccano queste: pacchetto di icone e cassetto sono scelte a parte. */
    static boolean kept(String k) {
        return "iconPack".equals(k) || k.startsWith("drawer");
    }

    /** Aspetto del singolo widget. */
    static final String[] ITEM = {"skin", "style", "color", "font", "shape", "size"};

    private static boolean own(Item it) {
        return !it.isSys() && Widgets.free(it.type);
    }

    /** Posto e misura del widget: servono solo a ritrovarlo quando ce n'è più d'uno dello stesso tipo. */
    private static String place(Item it) {
        return it.page + "," + it.col + "," + it.row + "," + size(it);
    }

    private static String size(Item it) {
        return it.w + "," + it.h;
    }

    /** Tipo di dock del tema ("bar", "right", "left", "none"); vuoto se il tema è di prima e non lo dice. */
    static String dock(JSONObject look) {
        JSONObject d = look.optJSONObject("dock");
        String s = d == null ? "" : d.optString("style");
        return "bar".equals(s) || "right".equals(s) || "left".equals(s) || "none".equals(s) ? s : "";
    }

    /** places: annota anche dove stanno i widget (per i temi da salvare, non per confrontare due aspetti). */
    static JSONObject capture(SharedPreferences p, List<Item> leaves, boolean places) {
        JSONObject out = new JSONObject();
        try {
            JSONObject data = new JSONObject();
            java.util.Map<String, ?> all = p.getAll();
            for (String k : KEYS) {
                Object v = all.get(k);
                if (v == null) continue;
                put(data, k, v);
            }
            out.put("prefs", data);
            if (places) {
                JSONObject is = new JSONObject();
                for (String k : isola()) if (all.get(k) != null) put(is, k, all.get(k));
                out.put("isola", is); // anche vuoto: vuol dire "tutto di partenza"
            }
            out.put("dock", new JSONObject().put("style", p.getInt("dockMax", 5) == 0 ? "none" : p.getString("dockStyle", "bar"))
                    .put("radius", p.getInt("arcRadius", 215)).put("icon", (double) p.getFloat("arcIcon", 1f)));
            JSONArray w = new JSONArray();
            for (Item it : leaves) {
                if (!own(it)) continue;
                JSONObject o = new JSONObject();
                o.put("t", it.type);
                o.put("o", it.tone);
                if (places) o.put("at", place(it));
                for (String k : ITEM) {
                    String v = WData.get(it, k, "");
                    if (!v.isEmpty()) o.put(k, v);
                }
                w.put(o);
            }
            out.put("widgets", w);
        } catch (Exception ignored) {
        }
        return out;
    }

    private static void put(JSONObject data, String k, Object v) throws Exception {
        JSONObject o = new JSONObject();
        if (v instanceof String) o.put("t", "s").put("v", v);
        else if (v instanceof Boolean) o.put("t", "b").put("v", v);
        else if (v instanceof Integer) o.put("t", "i").put("v", v);
        else if (v instanceof Float) o.put("t", "f").put("v", (double) (Float) v);
        else return;
        data.put(k, o);
    }

    /** Applica il tema alle impostazioni e ai widget (che poi vanno salvati con la disposizione). */
    static void apply(SharedPreferences p, List<Item> leaves, JSONObject look) {
        SharedPreferences.Editor e = p.edit();
        boolean preset = !look.has("widgets") && look.has("all");
        for (String k : KEYS) if (!preset || !kept(k)) e.remove(k);
        JSONObject data = look.optJSONObject("prefs"), is = look.optJSONObject("isola");
        if (data != null) for (String k : KEYS) if (!preset || !kept(k)) set(e, k, data.optJSONObject(k));
        if (is != null) for (String k : isola()) {
            e.remove(k);
            set(e, k, is.optJSONObject(k));
        }
        String ds = dock(look);
        if (!ds.isEmpty()) {
            if ("none".equals(ds)) e.putInt("dockMax", 0);
            else {
                if (p.getInt("dockMax", 5) == 0) e.putInt("dockMax", 5);
                e.putString("dockStyle", ds);
            }
            JSONObject d = look.optJSONObject("dock");
            e.putInt("arcRadius", d.optInt("radius", 215)).putFloat("arcIcon", (float) d.optDouble("icon", 1));
        }
        e.commit();
        JSONArray w = look.optJSONArray("widgets");
        if (w != null) {
            // ogni widget ritrova il suo aspetto: prima chi è rimasto allo stesso posto, poi chi ha la stessa misura,
            // infine nell'ordine (il primo orologio del tema al primo orologio della home)
            Set<Integer> used = new HashSet<>();
            Set<Item> done = new HashSet<>();
            for (int pass = 0; pass < 3; pass++) {
                for (Item it : leaves) {
                    if (!own(it) || done.contains(it)) continue;
                    for (int i = 0; i < w.length(); i++) {
                        JSONObject o = w.optJSONObject(i);
                        if (o == null || used.contains(i) || !it.type.equals(o.optString("t"))) continue;
                        String at = o.optString("at");
                        if (pass == 0 && !at.equals(place(it)) || pass == 1 && !at.endsWith("," + size(it))) continue;
                        used.add(i);
                        done.add(it);
                        it.tone = Math.max(0, Math.min(4, o.optInt("o")));
                        for (String k : ITEM) set(it, k, o.optString(k, ""));
                        break;
                    }
                }
            }
        } else if (look.has("all")) {
            // temi pronti: lo stesso fondo per tutti, senza scelte singole
            for (Item it : leaves) {
                if (!own(it)) continue;
                if (!"smartspace".equals(it.type)) it.tone = look.optInt("all");
                for (String k : ITEM) if (!"style".equals(k)) set(it, k, "");
            }
        }
    }

    private static void set(SharedPreferences.Editor e, String k, JSONObject o) {
        String t = o == null ? "" : o.optString("t");
        if (o == null || !Backup.typeOk(k, t)) return;
        switch (t) {
            case "s": e.putString(k, o.optString("v")); break;
            case "b": e.putBoolean(k, o.optBoolean("v")); break;
            case "i": e.putInt(k, o.optInt("v")); break;
            case "f": e.putFloat(k, (float) o.optDouble("v", 1)); break;
            default: break;
        }
    }

    private static void set(Item it, String k, String v) {
        if (!v.equals(WData.get(it, k, ""))) WData.put(it, k, v);
    }

    // ---------- temi pronti ----------

    private static JSONObject make(String id, String name, String info, int tone, Object... kv) {
        JSONObject o = new JSONObject();
        try {
            JSONObject data = new JSONObject();
            for (int i = 0; i + 1 < kv.length; i += 2) put(data, (String) kv[i], kv[i + 1]);
            o.put("id", id).put("name", name).put("info", info).put("prefs", data).put("all", tone);
        } catch (Exception ignored) {
        }
        return o;
    }

    static JSONObject[] ready() {
        return new JSONObject[]{
                make("p_pixel", T.t("Di base"), T.t("Colori dello sfondo e carattere di sistema"), 0),
                make("p_glass", T.t("Vetro notturno"), T.t("Sempre scuro, superfici e dock traslucidi"), 4, "mode", "dark", "material", "glass", "panelBgL", 60,
                        "dockBg", true, "dockAlpha", 40, "indicator", 1),
                make("p_paper", T.t("Editoriale"), T.t("Carattere elegante, widget neutri, angoli più netti"), 3, "font", "@elegant", "panelCard", 2, "panelRadius", 12, "indicator", 2,
                        "dockRadius", 14, "iconShape", 2),
                make("p_retro", T.t("Rétro"), T.t("Arancio, carattere rétro, sfondo del dock"), 0, "font", "@retro", "accentC", 0xFFE8732A, "iconShape", 8, "indicator", 1, "dockBg", true),
                make("p_min", T.t("Essenziale"), T.t("Carattere sottile, niente nomi sotto le app, widget neutri"), 3, "font", "@thin", "labels", false, "panelCard", 3, "indicator", 3)
        };
    }

    private Looks() {}
}
