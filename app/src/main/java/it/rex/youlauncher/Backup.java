package it.rex.youlauncher;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Esporta e importa tutta la configurazione del launcher in un file JSON. */
final class Backup {
    // dati temporanei che non ha senso copiare
    private static final List<String> SKIP = Arrays.asList(
            "themeApplied", "themeUndo", "wjson", "wt", "blurWallId", "wallSeeds", "isolaBarSeen", "isolaBarSeenAcc", "isolaBarSeenFont", "askedLoc", "wcity", "layoutBeforeFit", "pagesBeforeFit",
            "stepDay", "stepBase", "stepLast", "stepAcc", "stepToday", "pendPos", "askedNotif", "headsOurs", "bannersOff", "bannersKeep", "isolaOnly", "pendingWid", "pendingSc", "newsCache", "newsTime",
            "pendIcon", "customIcons", "font", "focusUntil", "focusDndSet", "onboardPage", "crashAt", "crashNew", "layoutBad", "batTest", "setPlace");

    // tipi attesi delle impostazioni lette come numeri o sì/no (le altre sono testi o insiemi)
    private static final Set<String> BOOLS = new HashSet<>(Arrays.asList("isolaOn", "isolaBar", "isolaBarLike", "isolaBarTint", "isolaPagesNew", "isolaStill", "isolaGlow", "isolaCharge", "isolaSelf", "shadeOn", "landIcon", "homeDepth", "unlockIn", "anim", "askedLoc", "dockInit",
            "drawerAll", "ghost", "labels", "panel", "scHint", "wall", "h24", "badges", "dockBg", "hideStatus", "locked", "focusDnd", "hardBlock", "onboarded", "hiddenLock", "hiddenSearch", "oneHand",
            "dimIcons", "newDot", "rowsFill", "smoothCorners", "tiltLight", "wallDim", "wallRipple", "wallScroll", "widgetLabels",
            "inboxSeen", "workSec", "cloudAll"));
    private static final Set<String> INTS = new HashSet<>(Arrays.asList("isolaStyle", "isolaIcon", "isolaBarShape", "isolaBarFill", "isolaBarEdge", "isolaBarTall", "isolaBarCurve", "isolaBarText", "isolaBarGap", "isolaBarClock", "isolaBarSky", "isolaBarNotes", "isolaBarIcons", "isolaBarBatt", "isolaBarOpen", "isolaBarOwn", "isolaBarFont", "isolaBarShade", "isolaNotes", "isolaOpenW", "isolaHead", "isolaRows", "isolaTall", "isolaSideW", "isolaRound", "isolaGap", "isolaRoundC", "isolaText", "isolaAlpha", "isolaLight", "isolaHalo", "isolaSpeed", "isolaBounce", "isolaInk", "isolaInkColor", "isolaBack", "isolaEdge", "isolaEdgeInk", "isolaMusic", "isolaCover", "isolaIcons", "isolaSec", "isolaPause", "isolaIdle", "isolaWide", "isolaKeys", "isolaTime", "isolaBubbles", "isolaSide", "isolaX", "isolaY", "isolaSize", "shadeSplit", "shadeDim", "blurWallId", "cols", "pages", "stepAcc",
            "stepGoal", "stepToday", "wallVer", "dockRows", "accentC", "iconShape", "widgetShape", "drawerBgL", "panelBgL", "drawerNames", "labelColor", "indicator", "dockAlpha",
            "dockRadius", "arcRadius", "arcSpeed", "panelCard", "panelRadius", "panelTitle", "drawerCols", "themeFrom", "themeTo", "rows", "dockMax", "pageAnim", "menuAnim", "animSpeed", "animBounce", "openAnim",
            "badgeStyle", "badgeSize", "badgePos", "badgeColor",
            "wallStyle", "wallTab", "liveStyle", "glStyle", "catStyle", "glStyleLock", "catStyleLock", "glStylePick", "catStylePick", "natStyle", "natStyleLock", "natStylePick",
            "drawerShape", "drawerGlance", "drawerCards", "drawerSecOpen", "drawerTint", "drawerEnter", "drawerTop", "drawerBar", "drawerBox", "drawerGap", "drawerTopR", "drawerBotR", "drawerFolders", "widgetHue", "widgetPress", "liveSave"));
    private static final Set<String> LONGS = new HashSet<>(Arrays.asList("mlat", "mlon", "newsTime", "updCheck", "wt"));
    private static final Set<String> FLOATS = new HashSet<>(Arrays.asList("stepBase", "stepLast", "iconScale", "stride", "arcIcon", "labelSize", "drawerIcon", "panelText", "widgetScale"));

    static boolean typeOk(String k, String t) {
        if (BOOLS.contains(k)) return "b".equals(t);
        if (INTS.contains(k)) return "i".equals(t);
        if (LONGS.contains(k)) return "l".equals(t);
        if (FLOATS.contains(k)) return "f".equals(t);
        return "s".equals(t) || "set".equals(t);
    }

    /** Dati da non esportare: cache, stato dei sensori e soprattutto le chiavi API. */
    private static boolean skip(String k) {
        return SKIP.contains(k) || k.startsWith("aiKey_");
    }

    /**
     * Layout da condividere con altre persone: solo aspetto e disposizione. Niente posizione, note, attività,
     * notizie, app nascoste o bloccate, limiti, sveglie, chiavi o impostazioni dell'IA (elenco esplicito di ciò che entra).
     */
    static final Set<String> SHARE_KEYS = new HashSet<>(Arrays.asList(
            "style", "mode", "material", "smoothCorners", "dimIcons", "widgetLabels", "wallDim", "wallScroll", "rowsFill", "tiltLight", "drawerStyle", "drawerCols", "icons", "accentC", "iconShape", "widgetShape", "widgetFont", "widgetColor", "widgetScale", "drawerBgL", "panelBgL", "drawerNames",
            "drawerIcon", "labelColor", "labelSize", "indicator", "dockAlpha", "dockRadius", "panelCard", "panelRadius", "panelText", "widgetCatShapes", "iconScale", "iconPack", "rows", "cols", "pages",
            "dock", "dockStyle", "arcContent", "arcRadius", "arcSpeed", "arcIcon", "dockMax", "dockRows", "dockBg", "labels", "h24", "hideStatus", "wall", "wallStyle", "wallVer", "ghost",
            "anim", "animSpeed", "animBounce", "landIcon", "homeDepth", "unlockIn", "pageAnim", "menuAnim", "openAnim", "badges", "badgeStyle", "badgeSize", "badgePos",
            "badgeColor", "drawerOrder", "drawerAll", "sections", "panel", "panelOrder", "panelOff", "engine",
            "drawerShape", "drawerGlance", "drawerCards", "drawerSecOpen", "drawerTint", "drawerEnter", "drawerTop", "drawerBar", "drawerBox", "drawerGap", "drawerTopR", "drawerBotR", "drawerFolders", "widgetHue", "drawerSaved", "folderLook", "widgetPress", "widgetSkin",
            "swipeActs", "redApps", "origApps", "glyphApps", "layout", "oneHand", "liveStyle", "glStyle", "catStyle", "natStyle"));
    /** Widget con contenuti personali: nel layout condiviso restano, ma vuoti. */
    private static final Set<String> PERSONAL_WIDGETS = new HashSet<>(Arrays.asList("note", "photo", "countdown", "counter"));

    static boolean shareKey(String k) {
        return SHARE_KEYS.contains(k) || k.startsWith("g_");
    }

    /** Toglie dal layout i contenuti dei widget personali (anche dentro le pile). */
    static String cleanLayout(String layout) throws Exception {
        JSONArray a = new JSONArray(layout);
        for (int j = 0; j < a.length(); j++) {
            JSONObject it = a.getJSONObject(j);
            String type = it.optString("t");
            if (PERSONAL_WIDGETS.contains(type)) it.put("d", "");
            else if ("stack".equals(type)) {
                JSONObject st = new JSONObject(it.optString("d", "{}"));
                JSONArray kids = st.optJSONArray("k");
                if (kids != null) {
                    for (int q = 0; q < kids.length(); q++) {
                        JSONObject k = kids.getJSONObject(q);
                        if (PERSONAL_WIDGETS.contains(k.optString("t"))) k.put("d", "");
                    }
                    it.put("d", st.toString());
                }
            }
        }
        return a.toString();
    }

    /** I widget mostrati dalle icone sono legati a questo telefono: nel layout condiviso non vanno. */
    private static String cleanSwipe(String json) throws Exception {
        JSONObject o = new JSONObject(json), out = new JSONObject();
        JSONArray names = o.names();
        if (names != null) {
            for (int i = 0; i < names.length(); i++) {
                String k = names.getString(i), v = o.optString(k);
                if (!v.startsWith("widget:")) out.put(k, v);
            }
        }
        return out.toString();
    }

    /** Il valore di un'impostazione senza contenuti personali. */
    static Object cleaned(String k, Object v) throws Exception {
        if (!(v instanceof String)) return v;
        return "layout".equals(k) ? cleanLayout((String) v) : "swipeActs".equals(k) ? cleanSwipe((String) v) : v;
    }

    /** Un'impostazione come si scrive nei file: tipo e valore. null se non è di un tipo previsto. */
    private static JSONObject entry(Object v) throws Exception {
        JSONObject o = new JSONObject();
        if (v instanceof String) return o.put("t", "s").put("v", v);
        if (v instanceof Boolean) return o.put("t", "b").put("v", v);
        if (v instanceof Integer) return o.put("t", "i").put("v", v);
        if (v instanceof Long) return o.put("t", "l").put("v", v);
        if (v instanceof Float) return o.put("t", "f").put("v", (double) (Float) v);
        if (!(v instanceof Set)) return null;
        // in ordine: due copie uguali devono avere lo stesso testo
        JSONArray a = new JSONArray();
        for (Object x : new java.util.TreeSet<>((Set<?>) v)) a.put(String.valueOf(x));
        return o.put("t", "set").put("v", a);
    }

    /** Copia automatica per questo telefono: come il layout condiviso, ma con widget e contenuti della home completi. */
    static JSONObject homeCopy(SharedPreferences prefs) throws Exception {
        JSONObject data = new JSONObject();
        for (Map.Entry<String, ?> e : new java.util.TreeMap<String, Object>(prefs.getAll()).entrySet()) {
            if (!shareKey(e.getKey()) && !"gridBase".equals(e.getKey())) continue;
            JSONObject o = entry(e.getValue());
            if (o != null) data.put(e.getKey(), o);
        }
        return new JSONObject().put("app", "YouLauncher").put("version", VERSION).put("share", true).put("home", true).put("prefs", data);
    }

    /** Scrive il layout da condividere (vedi SHARE_KEYS) nel file indicato. */
    static void exportShare(SharedPreferences prefs, java.io.File f) throws Exception {
        JSONObject data = new JSONObject();
        for (Map.Entry<String, ?> e : prefs.getAll().entrySet()) {
            String k = e.getKey();
            if (!shareKey(k)) continue;
            JSONObject o = entry(cleaned(k, e.getValue()));
            if (o != null) data.put(k, o);
        }
        JSONObject root = new JSONObject();
        root.put("app", "YouLauncher");
        root.put("version", VERSION);
        root.put("share", true);
        root.put("prefs", data);
        try (OutputStream out = new java.io.FileOutputStream(f)) {
            out.write(root.toString(2).getBytes(StandardCharsets.UTF_8));
        }
    }

    /** Formato dei file di configurazione. Va alzato quando cambia il modo di scriverli e leggerli. */
    static final int VERSION = 1;

    /** Il file è stato creato da una versione di You Launcher più recente di questa. */
    static final class NewerVersion extends Exception {
        NewerVersion() {
            super("newer backup version");
        }
    }

    static void export(Context c, SharedPreferences prefs, Uri uri) throws Exception {
        JSONObject root = new JSONObject();
        root.put("app", "YouLauncher");
        root.put("version", VERSION);
        JSONObject data = new JSONObject();
        for (Map.Entry<String, ?> e : prefs.getAll().entrySet()) {
            if (skip(e.getKey())) continue;
            JSONObject o = entry(e.getValue());
            if (o != null) data.put(e.getKey(), o);
        }
        root.put("prefs", data);
        try (OutputStream out = c.getContentResolver().openOutputStream(uri, "wt")) {
            if (out == null) throw new Exception("stream");
            out.write(root.toString(2).getBytes(StandardCharsets.UTF_8));
        }
    }

    /** Restituisce quanti widget di sistema non si potevano ripristinare. */
    static int restore(Context c, SharedPreferences prefs, Uri uri) throws Exception {
        return restore(c, prefs, uri, false);
    }

    static int restore(Context c, SharedPreferences prefs, Uri uri, boolean ownCopy) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (InputStream in = c.getContentResolver().openInputStream(uri)) {
            if (in == null) throw new Exception("stream");
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;
            while ((line = r.readLine()) != null) sb.append(line).append('\n');
        }
        JSONObject root = new JSONObject(sb.toString());
        if (!"YouLauncher".equals(root.optString("app"))) throw new Exception("not a backup");
        // un file di una versione più recente può avere un formato che qui non si capisce: meglio fermarsi
        if (root.optInt("version", 1) > VERSION) throw new NewerVersion();
        JSONObject data = root.getJSONObject("prefs");
        // un layout condiviso cambia solo aspetto e disposizione: le altre impostazioni restano come sono
        final boolean share = root.optBoolean("share", false);
        // copia automatica di questo stesso telefono (non di un file qualsiasi): i widget di sistema sono ancora validi
        final boolean own = share && ownCopy;
        SharedPreferences.Editor ed = prefs.edit();
        if (own) {
            // si torna esattamente a quel giorno: via anche le scelte fatte dopo
            for (String k : prefs.getAll().keySet()) if (shareKey(k)) ed.remove(k);
        } else if (!share) {
            for (String k : prefs.getAll().keySet()) if (!skip(k)) ed.remove(k);
        }
        int droppedSys = 0;
        JSONArray keys = data.names();
        if (keys != null) {
            for (int i = 0; i < keys.length(); i++) {
                String k = keys.getString(i);
                JSONObject o = data.getJSONObject(k);
                if (share && !shareKey(k) && !(own && "gridBase".equals(k))) continue; // in un layout condiviso entra solo ciò che è ammesso
                if (!typeOk(k, o.getString("t"))) continue; // tipo inatteso: meglio saltarlo che bloccare la home
                switch (o.getString("t")) {
                    case "s":
                        String v = o.getString("v");
                        if ("layout".equals(k) && !own) {
                            // i widget di sistema hanno identificativi legati all'installazione: vanno riaggiunti
                            JSONArray a = new JSONArray(v);
                            JSONArray keep = new JSONArray();
                            for (int j = 0; j < a.length(); j++) {
                                JSONObject it = a.getJSONObject(j);
                                String type = it.optString("t");
                                if ("sys".equals(type)) {
                                    droppedSys++;
                                    continue;
                                }
                                if ("stack".equals(type)) {
                                    // anche dentro le pile i widget di sistema vanno riaggiunti
                                    JSONObject st = new JSONObject(it.optString("d", "{}"));
                                    JSONArray kids = st.optJSONArray("k"), left = new JSONArray();
                                    if (kids != null) {
                                        for (int q = 0; q < kids.length(); q++) {
                                            if ("sys".equals(kids.getJSONObject(q).optString("t"))) droppedSys++;
                                            else left.put(kids.getJSONObject(q));
                                        }
                                    }
                                    if (left.length() == 0) continue;
                                    st.put("k", left);
                                    st.put("i", 0);
                                    it.put("d", st.toString());
                                }
                                keep.put(it);
                            }
                            v = keep.toString();
                        }
                        ed.putString(k, v);
                        break;
                    case "b": ed.putBoolean(k, o.getBoolean("v")); break;
                    case "i": ed.putInt(k, o.getInt("v")); break;
                    case "l": ed.putLong(k, o.getLong("v")); break;
                    case "f": ed.putFloat(k, (float) o.getDouble("v")); break;
                    case "set":
                        Set<String> s = new HashSet<>();
                        JSONArray a = o.getJSONArray("v");
                        for (int j = 0; j < a.length(); j++) s.add(a.getString(j));
                        ed.putStringSet(k, s);
                        break;
                }
            }
        }
        ed.putBoolean("dockInit", true);
        ed.commit();
        Reminders.update(); // le scadenze sono quelle della copia
        return droppedSys;
    }

    private Backup() {}
}
