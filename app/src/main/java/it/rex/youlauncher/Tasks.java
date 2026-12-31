package it.rex.youlauncher;

import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Le attività da fare: un elenco solo, visto dalla pagina a sinistra e dal pannello dell'isola. Ogni modifica dice posizione e
 * testo: se nel frattempo l'altra parte ha cambiato l'elenco, si tocca comunque la voce giusta o nessuna.
 */
final class Tasks {
    private static final String KEY = "tasks";
    /** Le ultime eliminate, con il posto che avevano: si possono rimettere. */
    private static final List<Object[]> GONE = new ArrayList<>();

    private Tasks() {}

    static JSONArray all(SharedPreferences p) {
        try {
            return new JSONArray(p.getString(KEY, "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    private static void save(SharedPreferences p, JSONArray a) {
        p.edit().putString(KEY, a.toString()).apply();
    }

    static String text(JSONArray a, int i) {
        JSONObject o = a.optJSONObject(i);
        return o == null ? "" : o.optString("t");
    }

    static boolean done(JSONArray a, int i) {
        JSONObject o = a.optJSONObject(i);
        return o != null && o.optBoolean("d");
    }

    static int count(JSONArray a, boolean done) {
        int n = 0;
        for (int i = 0; i < a.length(); i++) if (a.optJSONObject(i) != null && done(a, i) == done) n++;
        return n;
    }

    /** L'ordine in cui si vedono: prima quelle da fare, in fondo quelle fatte. */
    static int[] order(JSONArray a) {
        int[] o = new int[count(a, false) + count(a, true)];
        int n = 0;
        for (int pass = 0; pass < 2; pass++)
            for (int i = 0; i < a.length(); i++) if (a.optJSONObject(i) != null && done(a, i) == (pass == 1)) o[n++] = i;
        return o;
    }

    /** Dov'è adesso la voce vista in quella posizione; -1 se non c'è più. */
    static int find(JSONArray a, int i, String text) {
        if (a.optJSONObject(i) != null && text(a, i).equals(text)) return i;
        for (int k = 0; k < a.length(); k++) if (a.optJSONObject(k) != null && text(a, k).equals(text)) return k;
        return -1;
    }

    static void add(SharedPreferences p, String text) {
        JSONArray a = all(p);
        a.put(entry(text));
        save(p, a);
    }

    private static JSONObject entry(String text) {
        JSONObject o = new JSONObject();
        put(o, "t", text);
        put(o, "d", false);
        return o;
    }

    private static void put(JSONObject o, String k, Object v) {
        try {
            o.put(k, v);
        } catch (org.json.JSONException ignored) { // solo per numeri non validi
        }
    }

    static void check(SharedPreferences p, int i, String text) {
        JSONArray a = all(p);
        int k = find(a, i, text);
        if (k < 0) return;
        put(a.optJSONObject(k), "d", !done(a, k));
        save(p, a);
    }

    static void rename(SharedPreferences p, int i, String text, String now) {
        JSONArray a = all(p);
        int k = find(a, i, text);
        if (k < 0) return;
        put(a.optJSONObject(k), "t", now);
        save(p, a);
    }

    static void remove(SharedPreferences p, int i, String text) {
        JSONArray a = all(p);
        int k = find(a, i, text);
        if (k < 0) return;
        GONE.clear();
        GONE.add(new Object[]{k, a.optJSONObject(k)});
        a.remove(k);
        save(p, a);
    }

    static void clearDone(SharedPreferences p) {
        JSONArray a = all(p), keep = new JSONArray();
        GONE.clear();
        for (int i = 0; i < a.length(); i++) {
            if (a.optJSONObject(i) == null) continue;
            if (done(a, i)) GONE.add(new Object[]{i, a.optJSONObject(i)});
            else keep.put(a.optJSONObject(i));
        }
        save(p, keep);
    }

    static boolean canUndo() {
        return !GONE.isEmpty();
    }

    static void forget() {
        GONE.clear();
    }

    /** Rimette le ultime eliminate dov'erano. */
    static void undo(SharedPreferences p) {
        List<Object> l = new ArrayList<>();
        JSONArray a = all(p), b = new JSONArray();
        for (int i = 0; i < a.length(); i++) l.add(a.opt(i));
        for (Object[] g : GONE) l.add(Math.min((Integer) g[0], l.size()), g[1]);
        for (Object o : l) b.put(o);
        GONE.clear();
        save(p, b);
    }
}
